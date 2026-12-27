package io.github.abnormisdictum.maildaemon.update

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * The app's only way to anything but the MailDaemon server. It is used for new
 * versions of this app, when the user asks for them, and knows nothing of the
 * server or its session. [allowed] says which addresses it may open.
 */
class GitHub(private val allowed: (HttpUrl) -> Boolean = { it.isHttps && it.host in HOSTS }) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        // Every request on the wire is checked, redirects included.
        .addNetworkInterceptor { chain ->
            if (!allowed(chain.request().url)) throw IOException("Blocked: updates come from GitHub only.")
            chain.proceed(chain.request())
        }
        .build()

    /** Downloads [link] into [to]; [onBytes] hears how much of it is here. */
    suspend fun fetch(link: String, to: File, onBytes: (Long) -> Unit = {}) = withContext(Dispatchers.IO) {
        val call = client.newCall(Request.Builder().url(link).header("User-Agent", "MailDaemon").build())
        try {
            whileWanted(call) { call.execute().use { save(it, to, onBytes) } }
        } catch (e: IOException) {
            throw UpdateProblem("GitHub cannot be reached, or the connection was lost. Try again later.", e)
        }
    }

    private fun save(answer: Response, to: File, onBytes: (Long) -> Unit) {
        if (!answer.isSuccessful) throw UpdateProblem(if (answer.code == 404) "There is no release on GitHub." else "GitHub answered with an error (HTTP ${answer.code}). Try again later.")
        var bytes = 0L
        to.outputStream().use { file ->
            val piece = ByteArray(1 shl 16)
            val source = answer.body.byteStream()
            while (true) {
                val more = source.read(piece)
                if (more < 0) break
                file.write(piece, 0, more)
                bytes += more
                onBytes(bytes)
            }
        }
    }

    /** Runs [work], and ends [call] the moment it is cancelled: a blocked read notices nothing else. */
    private suspend fun whileWanted(call: Call, work: () -> Unit) = coroutineScope {
        val closer = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { call.cancel() } }
        try {
            work()
        } catch (e: IOException) {
            ensureActive() // closed because it is no longer wanted: that is no failure
            throw e
        } finally {
            closer.cancel()
        }
    }

    private companion object {
        /** GitHub itself, and where it keeps the files of releases. */
        val HOSTS = setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
    }
}
