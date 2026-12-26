package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorSwitches

/** Settings → LocalAI Launcher: what that app may do with the mail, one switch each. */
@Composable
fun DoorSettings(switches: DoorSwitches) {
    if (!DoorSwitches.supported) return
    var on by remember { mutableStateOf(switches.on) }
    GroupTitle("LocalAI Launcher")
    Group {
        SettingRow(
            "Let the launcher use your mail",
            help = "All off until you choose. Only LocalAI Launcher can use this, and only while the phone is unlocked.",
        )
        DoorAbility.entries.forEach { ability ->
            SwitchRow(ability.title, ability.help, ability in on, enabled = ability.possible(on)) {
                switches.set(ability, it)
                on = switches.on
            }
        }
    }
}
