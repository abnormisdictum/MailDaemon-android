package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.abnormisdictum.maildaemon.door.AskToRead
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorSwitches

/** Settings → Alfodr Launcher: what that app and its assistant may do with the mail, one switch each. */
@Composable
fun DoorSettings(switches: DoorSwitches, onDeeds: () -> Unit) {
    if (!DoorSwitches.supported) return
    var forAi by remember { mutableStateOf(switches.forAi) }
    var chosen by remember { mutableStateOf(switches.chosen) }
    var asking by remember { mutableStateOf(switches.askToRead) }
    GroupTitle("Alfodr Launcher")
    Group {
        SwitchRow("Let AI use your mail", "One switch for everything here. Only Alfodr Launcher can use this, and only while the phone is unlocked.", forAi) {
            switches.forAi = it
            forAi = it
        }
        DoorAbility.entries.forEach { ability ->
            SwitchRow(ability.title, ability.help, ability in chosen, enabled = forAi && ability.possible(chosen)) {
                switches.set(ability, it)
                chosen = switches.chosen
            }
        }
        ChoiceRow(
            "Ask me before the assistant reads", asking, AskToRead.entries, { it.title },
            help = "Before it sends, moves or deletes something, you are always asked.",
        ) {
            switches.askToRead = it
            asking = it
        }
        ActionRow("What it did", "What was asked, what you answered and what came of it.", onClick = onDeeds)
    }
}
