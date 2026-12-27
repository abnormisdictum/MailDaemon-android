package io.github.abnormisdictum.maildaemon.update

import io.github.abnormisdictum.maildaemon.data.AppStore
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Keeps this app new: [github] asks and downloads, [releases] reads the answer, [installer] hands the file to Android. */
class Updates(private val store: AppStore, private val scope: CoroutineScope, private val releases: Releases, private val github: GitHub, private val installer: Installer) {
    private val shown = MutableStateFlow<Offer?>(null)

    /** The newer version that the user is asked about. */
    val offer: StateFlow<Offer?> = shown
    private var work: Job? = null

    /** Looks when it is time to, as often as the user chose. Without a connection it is tried again within the hour, and nothing is said. */
    fun lookWhenDue() {
        val wait = store.lookEvery * MINUTE_MS
        if (wait == 0L || shown.value != null || store.nextLook - System.currentTimeMillis() in 1..maxOf(wait, DAY_MS)) return
        rest(minOf(wait, HOUR_MS))
        scope.launch { try { if (!look()) rest(wait) } catch (_: UpdateProblem) { } }
    }

    /** Asks GitHub for a newer version, and offers it if there is one. */
    suspend fun look(): Boolean {
        val file = installer.fileFor("newest.json")
        github.fetch(releases.link, file)
        shown.value = read(file)?.let { Offer(it) }
        return shown.value != null
    }

    private fun read(answer: File) = try {
        releases.newer(answer.readText())
    } catch (e: UpdateProblem) {
        throw e
    } catch (e: Exception) {
        throw UpdateProblem("GitHub's answer makes no sense. Try again later.", e)
    }

    /** Downloads the version that is offered and installs it. What goes wrong is shown in the same place. */
    fun take() {
        val release = shown.value?.release ?: return
        shown.value = Offer(release, percent = 0)
        work = scope.launch {
            try {
                val apk = installer.fileFor("${release.version}.apk")
                github.fetch(release.link, apk) { shown.value = Offer(release, percent = (100 * it / release.bytes).toInt().coerceAtMost(100)) }
                installer.install(apk, release)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                shown.value = Offer(release, problem = (e as? UpdateProblem)?.message ?: "Android could not install the update.")
            }
        }
    }

    /** Not now: stops a download, and asks again in a day. */
    fun later() {
        scope.launch {
            work?.cancel()
            work?.join()
            shown.value = null
            rest(DAY_MS)
        }
    }

    private fun rest(time: Long) {
        store.nextLook = System.currentTimeMillis() + time
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
    }
}
