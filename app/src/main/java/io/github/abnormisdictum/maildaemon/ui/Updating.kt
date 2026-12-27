package io.github.abnormisdictum.maildaemon.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.abnormisdictum.maildaemon.update.Offer
import io.github.abnormisdictum.maildaemon.update.UpdateProblem
import io.github.abnormisdictum.maildaemon.update.Updates
import kotlinx.coroutines.launch

/** Settings → Updates: whether the app looks for newer versions of itself. */
@Composable
fun UpdateSettings(m: AppModel) {
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(m.store.updates) }
    var looking by remember { mutableStateOf(false) }
    GroupTitle("Updates")
    Group {
        SwitchRow("Look for new versions", "Once a day, on GitHub: the only connection besides your server. Nothing is downloaded until you say so.", on) {
            on = it
            m.store.updates = it
        }
        ActionRow("Look now", icon = Icons.Outlined.SystemUpdate, enabled = !looking) {
            looking = true
            scope.launch {
                try {
                    if (!m.updates.look()) m.notice = "You have the newest version."
                } catch (e: UpdateProblem) {
                    m.notice = e.message
                } finally {
                    looking = false
                }
            }
        }
    }
}

/** Asks above everything else whether to take a newer version. */
@Composable
fun UpdateDialog(updates: Updates) {
    val offer by updates.offer.collectAsState()
    offer?.let { UpdateQuestion(it, updates::take, updates::later) }
}

@Composable
private fun UpdateQuestion(offer: Offer, onTake: () -> Unit, onLater: () -> Unit) = AlertDialog(
    onDismissRequest = onLater,
    properties = DialogProperties(dismissOnClickOutside = false),
    title = { Text("Version ${offer.release.version} is here") },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) { UpdateState(offer) } },
    confirmButton = { if (offer.percent == null) TextButton(onTake) { Text(if (offer.problem.isEmpty()) "Update" else "Try again") } },
    dismissButton = { TextButton(onLater) { Text(if (offer.percent == null) "Not today" else "Stop") } },
)

@Composable
private fun UpdateState(offer: Offer) {
    val percent = offer.percent
    when {
        percent != null -> {
            Text(if (percent < 100) "Downloading, $percent%" else "Installing")
            LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
        }
        offer.problem.isNotEmpty() -> Text(offer.problem, color = MaterialTheme.colorScheme.error)
        else -> Text("The download is ${Formatter.formatShortFileSize(LocalContext.current, offer.release.bytes)}. MailDaemon closes when Android installs it; open it again afterwards. The first time, Android asks whether MailDaemon may install updates.")
    }
}
