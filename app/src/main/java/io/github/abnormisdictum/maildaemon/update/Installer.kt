package io.github.abnormisdictum.maildaemon.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

/** Has Android put a newer version in this app's place. Android itself refuses every APK that isn't this app, or isn't signed with this app's key. */
class Installer(private val context: Context) {
    private val installer get() = context.packageManager.packageInstaller
    private val folder = File(context.cacheDir, "update")

    /** Where the file called [name] goes. Only one is kept, so that what an earlier version left is gone. */
    fun fileFor(name: String): File {
        folder.mkdirs()
        folder.listFiles()?.filter { it.name != name }?.forEach(File::delete)
        return File(folder, name)
    }

    /** Installs [apk], which has to be [release] to the last byte. When that works, Android closes this app and nothing after this happens. */
    suspend fun install(apk: File, release: Release) = withContext(Dispatchers.IO) {
        val id = installer.createSession(wishes())
        try {
            installer.openSession(id).use { session ->
                if (copy(apk, session) != release.print) throw UpdateProblem("The file is not what GitHub promised, so it was deleted. Please try again.").also { apk.delete() }
                commit(session, id)
            }
        } finally {
            // Whatever is left of it. Android has forgotten one that came to its end.
            runCatching { installer.abandonSession(id) }
        }
    }

    private fun wishes() = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
    }

    /** Gives [apk] to Android, and the fingerprint of exactly what was given. */
    private fun copy(apk: File, session: PackageInstaller.Session): String {
        val digest = MessageDigest.getInstance("SHA-256")
        session.openWrite("app", 0, apk.length()).use { to ->
            DigestInputStream(apk.inputStream(), digest).use { it.copyTo(to) }
            session.fsync(to)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Has Android install what [session] holds, and waits for what comes of it. */
    private suspend fun commit(session: PackageInstaller.Session, id: Int) {
        val answers = Channel<Intent>(Channel.UNLIMITED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, answer: Intent) { answers.trySend(answer) }
        }
        val action = "${context.packageName}.UPDATED"
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            // Android fills in its answer, so this has to be open to change.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, id, Intent(action).setPackage(context.packageName), flags).intentSender)
            for (answer in answers) if (isDone(answer)) return
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    /** Whether [answer] is Android's last word. When Android has a question for the user first, this opens it. */
    private fun isDone(answer: Intent): Boolean = when (val status = answer.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
        PackageInstaller.STATUS_SUCCESS -> true
        PackageInstaller.STATUS_PENDING_USER_ACTION -> false.also { context.startActivity(IntentCompat.getParcelableExtra(answer, Intent.EXTRA_INTENT, Intent::class.java)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        else -> throw UpdateProblem(reason(status))
    }
}

/** Why Android did not install it, in words for the user. */
internal fun reason(status: Int) = when (status) {
    PackageInstaller.STATUS_FAILURE_ABORTED -> "The update was not installed. You can try again."
    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Your phone blocked the update."
    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Android refused the update, because it does not fit the app on this phone. If you did not install this app from GitHub, it is signed with another key."
    PackageInstaller.STATUS_FAILURE_STORAGE -> "There is not enough free space on your phone."
    else -> "Android could not install the update."
}
