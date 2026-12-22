package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.SpamFilter
import io.github.abnormisdictum.maildaemon.data.forgetSpam
import io.github.abnormisdictum.maildaemon.data.saveSpam
import io.github.abnormisdictum.maildaemon.data.spam
import io.github.abnormisdictum.maildaemon.data.strictness
import kotlinx.coroutines.launch

private val spamActions = linkedMapOf(
    "junk" to "Move it to the Junk folder",
    "keep" to "Leave it, marked as spam",
    "delete" to "Delete it, also on the server",
)

/** The spam filter's settings. Every change is saved at once. */
@Composable
fun SpamSettingsCard(m: AppModel) {
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf<SpamFilter?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }

    fun run(block: suspend () -> SpamFilter) {
        scope.launch {
            try {
                s = block()
            } catch (e: ApiException) {
                m.notice = e.message
            }
        }
    }
    fun save(field: String, value: Any) = run { m.api.saveSpam(field, value) }

    LaunchedEffect(Unit) {
        try {
            s = m.api.spam()
        } catch (e: ApiException) {
            error = e.message
        }
    }

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            val f = s
            if (f == null) {
                if (error != null) ErrorText(error) else SmallSpinner()
                return@Column
            }
            SwitchRow("Filter new mail for spam", if (f.enabled) "" else "Spam rules still apply.", f.enabled) { save("enabled", it) }
            if (!f.enabled) return@Column
            StrictnessSlider(f.threshold) { save("threshold", it) }
            Text("What to do with spam", Modifier.padding(top = 8.dp))
            ActionPicker(f.action) { if (it == "delete") confirmDelete = true else save("action", it) }
            SwitchRow("Mark spam as read", "", f.markRead) { save("mark_read", it) }
            SwitchRow("Trust people I wrote to", "Unless the sender's address looks forged.", f.trustKnown) { save("trust_known", it) }
            SwitchRow("Learn from my folders", "From mail in Junk, and from mail you read and kept, after two days. It always learns from what you mark.", f.learnFolders) { save("learn_folders", it) }
            SwitchRow(
                "Ask the AI model when unsure",
                if (f.aiAvailable) "Those messages and their notifications can take up to half a minute longer." else "AI is not available to you. The filter works without it.",
                f.useAi && f.aiAvailable, enabled = f.aiAvailable,
            ) { save("use_ai", it) }
            Learned(f) { confirmForget = true }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            "Delete spam at once?",
            "Mail the filter takes for spam, and mail you mark as spam, is deleted for good, here and on the mail server. A mistake cannot be undone.",
            "Delete spam", onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            save("action", "delete")
        }
    }
    if (confirmForget) {
        ConfirmDialog("Forget everything it learned?", "The filter starts over. Your settings and spam rules stay.", "Forget", onDismiss = { confirmForget = false }) {
            confirmForget = false
            run {
                m.api.forgetSpam()
                m.api.spam()
            }
        }
    }
}

/** From careful to strict; the server's threshold runs the other way. */
@Composable
private fun StrictnessSlider(threshold: Int, onChange: (Int) -> Unit) {
    var position by remember(threshold) { mutableFloatStateOf(149f - threshold) }
    val value = 149 - position.toInt()
    Text("How strict", Modifier.padding(top = 8.dp))
    Slider(
        position, { position = it }, valueRange = 50f..99f, onValueChangeFinished = { onChange(value) },
        modifier = Modifier.semantics { contentDescription = "How strict the filter is" },
    )
    Text("${strictness(value)}: mail with a spam score of $value or more (of 100) is spam.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ActionPicker(action: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(spamActions[action] ?: action) }
        DropdownMenu(open, { open = false }) {
            for ((key, label) in spamActions) DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(key) })
        }
    }
}

@Composable
private fun Learned(f: SpamFilter, onForget: () -> Unit) {
    val n = f.learned
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Learned from ${n.spam} spam and ${n.good} good messages." + if (minOf(n.spam, n.good) < 10) " It judges by words once it knows 10 of each." else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onForget, enabled = n.spam + n.good > 0) { Text("Forget") }
    }
}
