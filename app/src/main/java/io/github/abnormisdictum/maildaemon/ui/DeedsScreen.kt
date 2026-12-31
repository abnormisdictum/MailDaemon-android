package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.abnormisdictum.maildaemon.door.Deed
import io.github.abnormisdictum.maildaemon.door.Diary
import io.github.abnormisdictum.maildaemon.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings → Alfodr Launcher → What it did, the latest first. */
@Composable
fun DeedsScreen(m: AppModel) {
    var deeds by remember { mutableStateOf(emptyList<Deed>()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { deeds = withContext(Dispatchers.IO) { m.diary.read().asReversed() } }

    fun clear() {
        scope.launch {
            withContext(Dispatchers.IO) { m.diary.clear() }
            deeds = emptyList()
        }
    }

    Scaffold(
        topBar = {
            BackBar("What it did", onBack = { m.back() }) {
                if (deeds.isNotEmpty()) IconButton(onClick = ::clear) { Icon(Icons.Outlined.Delete, contentDescription = "Clear this list") }
            }
        },
    ) { pad ->
        Page(pad) {
            GroupTitle("The last ${Diary.DAYS} days, on this phone only")
            Group {
                if (deeds.isEmpty()) SettingRow("Nothing yet")
                deeds.forEach { SettingRow(it.what, help = "${Format.moment(it.at)}\n${it.result}") }
            }
        }
    }
}
