package io.github.abnormisdictum.maildaemon.push

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.abnormisdictum.maildaemon.MailDaemonApp
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.deleteMessage
import io.github.abnormisdictum.maildaemon.data.markSpam
import io.github.abnormisdictum.maildaemon.data.setSeen
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.IOException

/**
 * The buttons of a mail notification that work without opening the app: mark
 * as read, mark as spam, and delete in MailDaemon or on the mail server too.
 * They use the app's own session and talk only to the MailDaemon server.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val verb = intent.getStringExtra(Notifications.EXTRA_VERB) ?: return
        val note = Notifications.MailNote.from(intent) ?: return
        val what = failures[verb] ?: return
        // Android guards its own buttons; SPAM, which may delete, is guarded here.
        if (verb == Notifications.VERB_SPAM && context.getSystemService(KeyguardManager::class.java).isDeviceLocked) {
            Notifications.status(context, "Could not $what", "Unlock the phone first.")
            return
        }
        val pending = goAsync()
        MailDaemonApp.from(context).scope.launch {
            try {
                perform(context, verb, note, what)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun perform(context: Context, verb: String, note: Notifications.MailNote, what: String) {
        val app = MailDaemonApp.from(context)
        val removes = verb != Notifications.VERB_READ
        if (removes) Notifications.post(context, note, Notifications.State.Working, quiet = true)
        try {
            // A broadcast has a few seconds before Android gives up on it.
            withTimeout(TIMEOUT_MS) {
                when (verb) {
                    Notifications.VERB_READ -> app.api.setSeen(note.id, true)
                    Notifications.VERB_SPAM -> app.api.markSpam(note.id)
                    else -> app.api.deleteMessage(note.id, fromServer = verb == Notifications.VERB_DELETE_EVERYWHERE)
                }
            }
        } catch (e: Exception) {
            if (removes) Notifications.post(context, note, quiet = true) // the buttons come back
            Notifications.status(context, "Could not $what", reason(e))
            return
        }
        Notifications.done(context, note.id)
        // An open list updates its counts.
        app.mailArrived.tryEmit(Unit)
    }

    private fun reason(e: Exception): String = when {
        e is ApiException && e.status == 401 -> "You are signed out. Open MailDaemon to sign in."
        e is ApiException -> e.message ?: "The server refused."
        e is TimeoutCancellationException -> "The server did not answer in time."
        e is IOException -> "No connection to the MailDaemon server."
        else -> e.message ?: "Something went wrong."
    }

    private companion object {
        const val TIMEOUT_MS = 8_000L

        /** What each button does, for the message when it fails. */
        val failures = mapOf(
            Notifications.VERB_READ to "mark the message as read",
            Notifications.VERB_SPAM to "mark the message as spam",
            Notifications.VERB_DELETE_HERE to "delete the message",
            Notifications.VERB_DELETE_EVERYWHERE to "delete the message",
        )
    }
}
