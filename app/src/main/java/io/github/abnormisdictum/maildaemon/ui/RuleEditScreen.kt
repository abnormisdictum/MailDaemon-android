package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.Condition
import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.Rule
import io.github.abnormisdictum.maildaemon.data.RulePreview
import io.github.abnormisdictum.maildaemon.data.isSpamRule
import io.github.abnormisdictum.maildaemon.data.previewRule
import io.github.abnormisdictum.maildaemon.data.saveRule
import kotlinx.coroutines.launch

private val fieldNames = linkedMapOf(
    "from" to "Sender", "to" to "Recipients", "subject" to "Subject", "body" to "Text", "any" to "Anywhere",
    "tag" to "Tag", "has_attachment" to "Attachments", "starred" to "Star", "importance" to "Importance",
    "folder" to "Folder", "size_kb" to "Size in KB",
)
private val textOps = listOf("contains", "not_contains", "is", "is_not", "starts_with", "ends_with")
private val fieldOps = mapOf(
    "tag" to listOf("is", "is_not"), "has_attachment" to listOf("is"), "starred" to listOf("is"),
    "importance" to listOf("is"), "folder" to listOf("is", "is_not"), "size_kb" to listOf("greater", "less"),
)
private val opNames = mapOf(
    "contains" to "contains", "not_contains" to "does not contain", "is" to "is", "is_not" to "is not",
    "starts_with" to "starts with", "ends_with" to "ends with", "greater" to "is more than", "less" to "is less than",
)
private val actionNames = linkedMapOf(
    "tag" to "Add tags", "untag" to "Remove tags", "move" to "Move to a folder", "star" to "Star", "unstar" to "Remove the star",
    "importance" to "Set importance", "seen" to "Mark as read", "unseen" to "Mark as unread", "delete" to "Delete",
)
private val importanceNames = linkedMapOf(1 to "High", 0 to "Normal", -1 to "Low")

/** A name for a rule nobody named, from its first condition: "Sender contains news@". */
internal fun suggestedName(r: Rule): String {
    val c = r.conditions.firstOrNull() ?: return "Rule"
    val field = fieldNames[c.field] ?: c.field
    val readable = c.field !in setOf("folder", "has_attachment", "starred", "importance")
    return (if (readable && c.value.isNotBlank()) "$field ${opNames[c.op] ?: c.op} ${c.value}" else "$field rule").take(100)
}

/** The folders a rule can name, and what they are called. */
private class Folders(private val mail: MailModel, accountId: String) {
    val ids: List<String> = mail.mailboxes.filter { accountId.isEmpty() || it.accountId == accountId }.map { it.id }

    fun label(id: String): String {
        val b = mail.mailbox(id) ?: return "Choose a folder"
        val account = mail.account(b.accountId)?.name.orEmpty()
        return if (account.isBlank() || mail.accounts.size < 2) b.label else "$account / ${b.label}"
    }
}

@Composable
fun RuleEditScreen(m: AppModel, mail: MailModel, initial: Rule) {
    val scope = rememberCoroutineScope()
    var rule by remember(initial) { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<RulePreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    val accountId = rule.accountId.orEmpty()
    val folders = Folders(mail, accountId)
    val named = rule.copy(name = rule.name.ifBlank { suggestedName(rule) })

    fun run(block: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: ApiException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        topBar = { BackBar(if (rule.id.isNotEmpty()) "Edit rule" else if (rule.isSpamRule) "New spam rule" else "New rule", onBack = { m.back() }) },
        bottomBar = {
            BottomActions(error) {
                OutlinedButton(onClick = { run { preview = m.api.previewRule(named) } }, enabled = !busy, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.weight(1f)) { ButtonLabel("Preview") }
                Button(onClick = { run { m.api.saveRule(named); m.back() } }, enabled = !busy, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.weight(1f)) { ButtonLabel("Save") }
            }
        },
    ) { pad ->
        Page(pad) {
            GroupTitle("When mail matches")
            FormGroup {
                Segments(rule.matchAll, listOf(true to "All of these", false to "Any of these")) { rule = rule.copy(matchAll = it) }
                rule.conditions.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    ConditionFields(
                        c, folders,
                        onRemove = if (rule.conditions.size > 1) ({ rule = rule.copy(conditions = rule.conditions.without(i)) }) else null,
                    ) { rule = rule.copy(conditions = rule.conditions.replaced(i, it)) }
                }
                AddButton("Add condition") { rule = rule.copy(conditions = rule.conditions + Condition()) }
            }

            GroupTitle("Then")
            FormGroup {
                if (rule.isSpamRule) {
                    val type = rule.actions.first().type
                    Segments(type, listOf("spam" to "It is spam", "not_spam" to "Never spam")) { rule = rule.copy(actions = listOf(MailAction(it))) }
                    Text(
                        if (type == "spam") "It goes where your spam settings say." else "The spam filter leaves it alone.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    rule.actions.forEachIndexed { i, a ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        ActionFields(
                            a, folders, canMove = accountId.isNotEmpty(),
                            onRemove = if (rule.actions.size > 1) ({ rule = rule.copy(actions = rule.actions.without(i)) }) else null,
                        ) { rule = rule.copy(actions = rule.actions.replaced(i, it)) }
                    }
                    AddButton("Add action") { rule = rule.copy(actions = rule.actions + MailAction("star")) }
                }
            }

            GroupTitle("About this rule")
            FormGroup {
                OutlinedTextField(
                    rule.name, { rule = rule.copy(name = it.take(100)) }, label = { Text("Name (optional)") }, singleLine = true,
                    placeholder = { Text(named.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingText = if (rule.name.isBlank()) ({ Text("Without one it is called “${named.name}”.") }) else null, modifier = Modifier.fillMaxWidth(),
                )
                DropdownField("For mail in", accountId, listOf("") + mail.accounts.map { it.id }, { id -> if (id.isEmpty()) "Every account" else mail.account(id)?.email ?: id }) {
                    rule = rule.copy(accountId = it)
                }
            }
            Group(Modifier.padding(top = 8.dp)) {
                SwitchRow("Rule is on", "", rule.enabled) { rule = rule.copy(enabled = it) }
                if (!rule.isSpamRule) SwitchRow("Stop here", "Later rules do not see mail that matches.", rule.stop) { rule = rule.copy(stop = it) }
            }
        }
    }
    preview?.let { PreviewDialog(it) { preview = null } }
}

private fun <T> List<T>.without(i: Int) = filterIndexed { j, _ -> j != i }
private fun <T> List<T>.replaced(i: Int, x: T) = mapIndexed { j, old -> if (j == i) x else old }

/** A group that holds form fields, with even space between them. */
@Composable
private fun FormGroup(content: @Composable ColumnScope.() -> Unit) {
    Group { Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
}

@Composable
private fun AddButton(text: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) { ButtonLabel(text, Icons.Filled.Add) }
}

/** A dropdown with a button beside it that removes the whole entry, when there are others. */
@Composable
private fun <T> RemovableDropdown(label: String, value: T, options: List<T>, name: (T) -> String, what: String, onRemove: (() -> Unit)?, onPick: (T) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DropdownField(label, value, options, name, Modifier.weight(1f), onPick)
        if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, contentDescription = "Remove this $what") }
    }
}

@Composable
private fun ConditionFields(c: Condition, folders: Folders, onRemove: (() -> Unit)?, onChange: (Condition) -> Unit) {
    val ops = fieldOps[c.field] ?: textOps
    RemovableDropdown("Look at", c.field, fieldNames.keys.toList(), { fieldNames[it] ?: it }, "condition", onRemove) { f ->
        val value = when (f) {
            "has_attachment", "starred" -> "true"
            "importance" -> "1"
            else -> if (f in fieldOps) "" else c.value
        }
        onChange(Condition(f, (fieldOps[f] ?: textOps).first(), value))
    }
    if (ops.size > 1) DropdownField("Match", c.op, ops, { opNames[it] ?: it }) { onChange(c.copy(op = it)) }
    when (c.field) {
        "has_attachment" -> Segments(c.value, listOf("true" to "Has some", "false" to "Has none")) { onChange(c.copy(value = it)) }
        "starred" -> Segments(c.value, listOf("true" to "Starred", "false" to "Not starred")) { onChange(c.copy(value = it)) }
        "importance" -> Segments(c.value, importanceNames.map { "${it.key}" to it.value }) { onChange(c.copy(value = it)) }
        "folder" -> DropdownField("Folder", c.value, folders.ids, folders::label) { onChange(c.copy(value = it)) }
        else -> OutlinedTextField(
            c.value, { onChange(c.copy(value = it)) },
            label = { Text(if (c.field == "size_kb") "Kilobytes" else if (c.field == "tag") "Tag" else "Text to look for") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = when (c.field) { "size_kb" -> KeyboardType.Number; "from", "to" -> KeyboardType.Email; else -> KeyboardType.Text }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ActionFields(a: MailAction, folders: Folders, canMove: Boolean, onRemove: (() -> Unit)?, onChange: (MailAction) -> Unit) {
    RemovableDropdown("Do this", a.type, actionNames.keys.toList(), { actionNames[it] ?: it }, "action", onRemove) { t ->
        onChange(
            when (t) {
                "tag", "untag" -> MailAction(t, tags = emptyList())
                "importance" -> MailAction(t, importance = 1)
                "delete" -> MailAction(t, fromServer = false)
                else -> MailAction(t)
            },
        )
    }
    when (a.type) {
        "tag", "untag" -> TagsField(a.tags.orEmpty()) { onChange(a.copy(tags = it)) }
        "importance" -> Segments(a.importance ?: 0, importanceNames.toList()) { onChange(a.copy(importance = it)) }
        "move" -> if (canMove) {
            DropdownField("Folder", a.mailboxId.orEmpty(), folders.ids, folders::label) { onChange(a.copy(mailboxId = it)) }
        } else {
            Text("Choose one account under “For mail in” first: mail can only move within its account.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        "delete" -> Segments(a.fromServer == true, listOf(false to "Only here", true to "On server too")) { onChange(a.copy(fromServer = it)) }
    }
}

/** Tags as typed: the text is kept, so that a comma or a space can be typed too. */
@Composable
private fun TagsField(tags: List<String>, onChange: (List<String>) -> Unit) {
    var text by remember { mutableStateOf(tags.joinToString(", ")) }
    OutlinedTextField(
        text,
        { s ->
            text = s
            onChange(s.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() })
        },
        label = { Text("Tags") }, supportingText = { Text("Separate tags with commas") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PreviewDialog(p: RulePreview, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (p.matched == 1) "Matches 1 message" else "Matches ${p.matched} messages") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${p.description} Checked your ${p.scanned} most recent messages; nothing was changed.")
                p.examples.take(5).forEach {
                    Column {
                        Text(it.subject.ifBlank { "(no subject)" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(it.from, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}
