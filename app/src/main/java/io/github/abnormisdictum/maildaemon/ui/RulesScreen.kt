package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.Condition
import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.Rule
import io.github.abnormisdictum.maildaemon.data.RulePreview
import io.github.abnormisdictum.maildaemon.data.deleteRule
import io.github.abnormisdictum.maildaemon.data.isSpamRule
import io.github.abnormisdictum.maildaemon.data.previewRule
import io.github.abnormisdictum.maildaemon.data.rules
import io.github.abnormisdictum.maildaemon.data.runRule
import io.github.abnormisdictum.maildaemon.data.saveRule
import kotlinx.coroutines.launch

@Composable
fun RulesScreen(m: AppModel) {
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf<List<Rule>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf<Rule?>(null) }
    var deleting by remember { mutableStateOf<Rule?>(null) }

    suspend fun load() {
        try {
            rules = m.api.rules()
            error = null
        } catch (e: ApiException) {
            error = e.message
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: ApiException) {
                m.notice = e.message
            }
        }
    }
    LaunchedEffect(Unit) { load() }

    fun new(action: MailAction) = m.navigate(Screen.RuleEdit(Rule(conditions = listOf(Condition()), actions = listOf(action))))

    @Composable
    fun RuleRows(list: List<Rule>) {
        if (list.isEmpty()) return
        Group {
            for (r in list) {
                RuleRow(
                    r, onOpen = { m.navigate(Screen.RuleEdit(r)) }, onRun = { running = r }, onDelete = { deleting = r },
                    onToggle = { on -> act { m.api.saveRule(r.copy(enabled = on)); load() } },
                )
            }
        }
    }

    Scaffold(topBar = { BackBar("Rules", onBack = { m.back() }) }) { pad ->
        val list = rules
        when {
            list == null && error != null -> Centered(error!!, Modifier.padding(pad))
            list == null -> Loading(Modifier.padding(pad))
            else -> Page(pad) {
                RulesHeading("Mail rules", "They sort new mail as it arrives: tag it, move it, star it and more.") { new(MailAction("tag", tags = emptyList())) }
                RuleRows(list.filter { !it.isSpamRule })
                RulesHeading("Spam", "Your spam rules come before the filter. The first that matches decides.") { new(MailAction("spam")) }
                RuleRows(list.filter { it.isSpamRule })
                GroupTitle("Spam filter")
                SpamSettingsGroup(m)
            }
        }
    }

    running?.let { r ->
        var preview by remember(r.id) { mutableStateOf<RulePreview?>(null) }
        LaunchedEffect(r.id) {
            try {
                preview = m.api.previewRule(r)
            } catch (e: ApiException) {
                running = null
                m.notice = e.message
            }
        }
        ConfirmDialog(
            "Run “${r.name}”?",
            preview?.let { "It matches ${it.matched} of the ${it.scanned} messages checked, and changes them now." } ?: "Checking which messages match…",
            "Run",
            onDismiss = { running = null },
        ) {
            running = null
            act {
                val o = m.api.runRule(r.id)
                m.notice = "${o.changed} of ${o.matched} matching messages changed."
                m.mail?.refresh()
            }
        }
    }
    deleting?.let { r ->
        ConfirmDialog("Delete “${r.name}”?", "Mail it already sorted stays as it is.", "Delete", danger = true, onDismiss = { deleting = null }) {
            deleting = null
            act { m.api.deleteRule(r.id); load() }
        }
    }
}

/** The heading of one kind of rules, with a button to add one. */
@Composable
private fun RulesHeading(title: String, help: String, onNew: () -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
            FilledTonalButton(onClick = onNew, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) { ButtonLabel("New rule", Icons.Filled.Add) }
        }
        Text(help, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RuleRow(r: Rule, onOpen: () -> Unit, onToggle: (Boolean) -> Unit, onRun: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(r.name, style = MaterialTheme.typography.bodyLarge)
            if (r.description.isNotBlank()) Text(r.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.createdBy == "ai") Text("Created by the AI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
        Switch(r.enabled, onToggle, Modifier.semantics { contentDescription = "${r.name} is on" })
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Actions for ${r.name}") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Run on existing mail…") }, leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) }, onClick = { menu = false; onRun() })
                DropdownMenuItem(text = { Text("Delete…") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}
