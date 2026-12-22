package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// The building blocks of every screen, so that spacing, alignment and touch
// areas are the same everywhere: pages, titled groups of rows, form fields
// and the buttons at the bottom. Sizes follow Material 3: 16 dp margins, rows
// of at least 56 dp, touch areas of 48 dp.

/** Fills what a Scaffold leaves free, above the keyboard. */
fun Modifier.fit(pad: PaddingValues) = padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()

/** A scrolling page whose content stays a readable width on tablets. */
@Composable
fun Page(pad: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fit(pad).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 24.dp), content = content)
    }
}

/** The title above a [Group], in line with the text in it. */
@Composable
fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** Rows that belong together, on one rounded surface. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) { Column(Modifier.padding(vertical = 4.dp), content = content) }
}

/** One row: an icon, a title with a line of help, and something at its end. */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    help: String = "",
    icon: ImageVector? = null,
    color: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp).alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = if (color == MaterialTheme.colorScheme.onSurface) MaterialTheme.colorScheme.onSurfaceVariant else color)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
            if (help.isNotBlank()) Text(help, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

/** A setting that is on or off; the whole row switches it. */
@Composable
fun SwitchRow(title: String, help: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    SettingRow(
        title, Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange), help, enabled = enabled,
    ) { Switch(checked, onCheckedChange = null, enabled = enabled) }
}

/** A row that does something when it is pressed. */
@Composable
fun ActionRow(title: String, help: String = "", icon: ImageVector? = null, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    SettingRow(
        title, Modifier.clickable(enabled = enabled, onClick = onClick), help, icon,
        color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, enabled = enabled,
    )
}

/** A setting with a few choices: the row shows the current one, and pressing it lists them all. */
@Composable
fun <T> ChoiceRow(title: String, value: T, options: List<T>, label: (T) -> String, modifier: Modifier = Modifier, help: String = "", onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, modifier.clickable { open = true }, label(value)) {
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) PickDialog(title, help, value, options, label, onDismiss = { open = false }) {
        open = false
        onPick(it)
    }
}

/** Lists choices; picking one is the answer, so there is no OK button. */
@Composable
private fun <T> PickDialog(title: String, help: String, value: T, options: List<T>, label: (T) -> String, onDismiss: () -> Unit, onPick: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (help.isNotBlank()) Text(help, Modifier.padding(bottom = 8.dp))
                for (o in options) RadioRow(label(o), o == value) { onPick(o) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One choice of a list; the whole row picks it. */
@Composable
fun RadioRow(label: String, selected: Boolean, modifier: Modifier = Modifier, help: String = "", onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (help.isNotBlank()) Text(help, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A form field that offers a list, as wide as the text fields around it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(label: String, value: T, options: List<T>, name: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            name(value), {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(open, { open = false }) {
            for (o in options) {
                DropdownMenuItem(
                    text = { Text(name(o), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onPick(o) },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

/** Two or three short choices side by side, all equally wide and on one line; below each other where that is too narrow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segments(value: T, options: List<Pair<T, String>>, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    if (isTight()) {
        Column(modifier) { for ((option, label) in options) RadioRow(label, option == value) { onPick(option) } }
        return
    }
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().testTag("segments")) {
        options.forEachIndexed { i, (option, label) ->
            SegmentedButton(option == value, { onPick(option) }, SegmentedButtonDefaults.itemShape(i, options.size)) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What a page is for, on a bar that stays at the bottom, above the keyboard; away while typing on a screen with no room for both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BottomActions(error: String? = null, buttons: @Composable RowScope.() -> Unit) {
    if (isShort(windowSize()) && WindowInsets.isImeVisible) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).wrapContentWidth().widthIn(max = 640.dp).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            ErrorText(error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = buttons)
        }
    }
}

/** Whether the text is so large, or the screen so narrow, that words need the room of anything beside them. */
@Composable
fun isTight() = LocalDensity.current.fontScale > 1.15f || windowSize().width < 340.dp

/** An icon and a short label for a button, on one line. */
@Composable
fun ButtonLabel(text: String, icon: ImageVector? = null) {
    if (icon != null && !isTight()) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, maxLines = 1, softWrap = false)
}

/** Says something about the page, with one thing to do about it: beside a short text, under a long one. */
@Composable
fun Banner(icon: ImageVector, title: String, text: String, action: String, container: Color, content: Color, onAction: () -> Unit) {
    @Composable
    fun act(modifier: Modifier = Modifier) = TextButton(onAction, modifier, colors = ButtonDefaults.textButtonColors(contentColor = content)) { ButtonLabel(action) }
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
            Row(Modifier.heightIn(min = 40.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (text.isBlank()) act()
            }
            if (text.isNotBlank()) {
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 36.dp, end = 8.dp))
                act(Modifier.align(Alignment.End))
            }
        }
    }
}
