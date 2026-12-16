package io.github.abnormisdictum.maildaemon.push

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.abnormisdictum.maildaemon.MailDaemonApp
import io.github.abnormisdictum.maildaemon.ui.DeleteDialog
import io.github.abnormisdictum.maildaemon.ui.MailDaemonTheme
import io.github.abnormisdictum.maildaemon.ui.ThemeSettings

/**
 * The question behind a notification's Delete button: the same dialog as in
 * the app, over whatever is on screen, without opening the app. The answer
 * goes to [NotificationActionReceiver]; cancelling brings the notification back.
 */
class DeleteDialogActivity : ComponentActivity() {
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val note = Notifications.MailNote.from(intent) ?: return finish()
        val store = MailDaemonApp.from(this).store
        val theme = ThemeSettings(store.themeMode, store.accent.ifEmpty { "Blue" }, store.wallpaperColors)
        setContent {
            MailDaemonTheme(theme) {
                DeleteDialog(count = 1, onDismiss = { finish() }, onConfirm = { fromServer ->
                    answered = true
                    val verb = if (fromServer) Notifications.VERB_DELETE_EVERYWHERE else Notifications.VERB_DELETE_HERE
                    sendBroadcast(Notifications.actionIntent(this, note, verb))
                    finish()
                })
            }
        }
    }

    override fun onDestroy() {
        // Tapping Delete removed the notification: a refusal puts it back.
        if (!answered) Notifications.MailNote.from(intent)?.let { Notifications.post(this, it, quiet = true) }
        super.onDestroy()
    }
}
