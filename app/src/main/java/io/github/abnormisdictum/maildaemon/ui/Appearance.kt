package io.github.abnormisdictum.maildaemon.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Settings → Appearance: light, dark or system, and the accent colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettings(t: ThemeSettings, onChange: (ThemeSettings) -> Unit) {
    val dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val wallpaper = dynamic && t.wallpaper
    Group {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Theme", style = MaterialTheme.typography.bodyLarge)
            Segments(t.mode, listOf("system" to "System", "light" to "Light", "dark" to "Dark")) { onChange(t.copy(mode = it)) }
        }
        if (dynamic) SwitchRow("Colours from the wallpaper", "The colours Android picks from your wallpaper.", t.wallpaper) { onChange(t.copy(wallpaper = it)) }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Accent colour", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (wallpaper) "Choosing one turns the wallpaper's colours off." else accentNamed(t.accent).name,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp),
            )
            FlowRow(maxItemsInEachRow = if (windowSize().width < 600.dp) 5 else 10, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                for (a in Accents) AccentDot(a, chosen = !wallpaper && a.name == t.accent) { onChange(t.copy(accent = a.name, wallpaper = false)) }
            }
        }
    }
}

/** A colour to choose: a dot of 40 dp in a touch area of 48. */
@Composable
private fun AccentDot(a: Accent, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).selectable(chosen, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = a.name },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(if (chosen) 44.dp else 36.dp).clip(CircleShape).background(a.color), contentAlignment = Alignment.Center) {
            if (chosen) Icon(Icons.Filled.Check, contentDescription = null, tint = if (a.color.luminance() > 0.4f) Color.Black else Color.White)
        }
    }
}
