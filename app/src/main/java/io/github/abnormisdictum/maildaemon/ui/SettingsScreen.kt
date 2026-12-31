package io.github.abnormisdictum.maildaemon.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.abnormisdictum.maildaemon.BuildConfig
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.DeleteChoice
import io.github.abnormisdictum.maildaemon.data.Prefs
import io.github.abnormisdictum.maildaemon.data.PushStatus
import io.github.abnormisdictum.maildaemon.data.prefs
import io.github.abnormisdictum.maildaemon.data.pushStatus
import io.github.abnormisdictum.maildaemon.data.savePrefs
import io.github.abnormisdictum.maildaemon.push.Notifications
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(m: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val push by m.push.state.collectAsState()
    var server by remember { mutableStateOf<PushStatus?>(null) }
    var prefs by remember { mutableStateOf<Prefs?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    var deleteChoice by remember { mutableStateOf(DeleteChoice.fromKey(m.store.notificationDelete)) }
    var testing by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(Notifications.allowed(context)) }
    LaunchedEffect(push) { allowed = Notifications.allowed(context) }

    LaunchedEffect(Unit) {
        try {
            server = m.api.pushStatus()
        } catch (e: ApiException) {
            server = PushStatus(reason = e.message ?: "")
        }
        try {
            prefs = m.api.prefs()
        } catch (e: ApiException) {
            // only the AI switch needs it
        }
    }

    fun enable(distributor: String?) {
        val activity = context as? Activity ?: return
        scope.launch { m.push.enable(activity, distributor) }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = Notifications.allowed(context)
        if (ok) {
            val list = m.push.distributors()
            if (list.size > 1) choosing = true else enable(null)
        }
    }

    fun turnOn() {
        if (Build.VERSION.SDK_INT >= 33 && !Notifications.allowed(context)) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val list = m.push.distributors()
        if (list.size > 1 && push.distributor.isEmpty()) choosing = true else enable(null)
    }

    fun sendTest() {
        testing = true
        scope.launch {
            try {
                m.push.test()
                m.notice = "A test notification is on its way."
            } catch (e: ApiException) {
                m.notice = e.message
            } finally {
                testing = false
            }
        }
    }

    fun saveAutoTag(old: Prefs, on: Boolean) {
        prefs = old.copy(aiAutoTag = on)
        scope.launch {
            try {
                m.api.savePrefs(old.copy(aiAutoTag = on))
            } catch (e: ApiException) {
                prefs = old
                m.notice = e.message
            }
        }
    }

    Scaffold(topBar = { BackBar("Settings", onBack = { m.back() }) }) { pad ->
        Page(pad) {
            GroupTitle("Account")
            Group {
                AccountRow(m)
                ActionRow("Open the web app", "Mail accounts, security and organization settings are there.", Icons.AutoMirrored.Outlined.OpenInNew) { openCustomTab(context, m.store.serverUrl) }
                ActionRow("Sign out", icon = Icons.AutoMirrored.Outlined.Logout, danger = true) { signingOut = true }
            }

            GroupTitle("Notifications")
            val s = server
            Group {
                when {
                    s == null -> Box(Modifier.padding(16.dp)) { SmallSpinner() }
                    !s.available -> SettingRow(
                        "Not available", icon = Icons.Outlined.NotificationsOff,
                        help = s.reason.ifBlank { "Your organization has not turned on phone notifications. An administrator can do so in the web app." },
                    )
                    else -> {
                        SwitchRow("New mail", "Encrypted for this phone, and delivered by a UnifiedPush app such as ntfy.", push.wanted) { on ->
                            if (on) turnOn() else scope.launch { m.push.disable() }
                        }
                        if (push.wanted) {
                            SwitchRow("Only important mail", "Starred messages and those marked important.", push.onlyImportant) { scope.launch { m.push.setOnlyImportant(it) } }
                            ChoiceRow(
                                "Delete button", deleteChoice, DeleteChoice.entries, { it.title }, Modifier.testTag("delete-choice-setting"),
                                "What Delete in a notification does, without opening the app.",
                            ) {
                                deleteChoice = it
                                m.store.notificationDelete = it.key
                            }
                        }
                        if (push.registered) ActionRow("Send a test notification", icon = Icons.Outlined.NotificationsActive, enabled = !testing) { sendTest() }
                    }
                }
            }
            if (s != null && s.available && (push.wanted || push.problem.isNotBlank())) {
                GroupTitle("Delivery to this phone")
                PushChecks(
                    p = push,
                    allowed = allowed,
                    distributors = m.push.distributors(),
                    topics = s.topics,
                    onChoose = { choosing = true },
                    onRetry = { activity -> scope.launch { m.push.retry(activity) } },
                    onOpenDistributor = { activity -> m.push.openDistributor(activity) },
                    onNotice = { m.notice = it },
                )
            }

            val p = prefs
            if (m.ai.available && m.ai.permissions.autoTag && p != null) {
                GroupTitle("AI")
                Group { SwitchRow("Tag new mail automatically", "The AI adds tags to messages as they arrive.", p.aiAutoTag) { saveAutoTag(p, it) } }
            }

            DoorSettings(m.doorSwitches) { m.navigate(Screen.Deeds) }

            GroupTitle("Appearance")
            AppearanceSettings(m.theme) { m.changeTheme(it) }

            GroupTitle("Swiping a message")
            SwipeSettingsGroup(m.swipe) { m.changeSwipe(it) }

            UpdateSettings(m)

            GroupTitle("About")
            Group {
                SettingRow("MailDaemon for Android", help = "Version ${BuildConfig.VERSION_NAME}")
                SettingRow("Server", help = m.store.serverUrl)
            }
        }
    }

    if (signingOut) {
        ConfirmDialog("Sign out?", "Notifications on this phone stop until you sign in again.", "Sign out", onDismiss = { signingOut = false }) {
            signingOut = false
            m.signOut()
        }
    }
    if (choosing) {
        val list = m.push.distributors()
        ChoiceDialog("Distributor app", list, { m.push.label(it) }, confirm = "Use", onDismiss = { choosing = false }) {
            choosing = false
            enable(it)
        }
    }
}

/** Who is signed in, and where. */
@Composable
private fun AccountRow(m: AppModel) {
    val u = m.me.user
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Avatar(u.name.ifBlank { u.email })
        Column(Modifier.weight(1f)) {
            Text(u.name.ifBlank { u.email }, style = MaterialTheme.typography.titleMedium)
            Text(listOf(u.email, u.tenantName).filter { it.isNotBlank() }.joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
