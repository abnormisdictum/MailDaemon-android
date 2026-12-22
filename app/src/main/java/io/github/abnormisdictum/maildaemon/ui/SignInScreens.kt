package io.github.abnormisdictum.maildaemon.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
private fun SignInFrame(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.padding(top = 40.dp, bottom = 24.dp)) {
            Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(16.dp).size(32.dp))
        }
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            content()
        }
    }
}

/** The title of a sign-in step and a line about it, in the middle. */
@Composable
private fun StepTitle(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** The one button that moves a step on; it keeps its size while it works. */
@Composable
private fun MainButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled && !busy) { if (busy) SmallSpinner() else Text(text) }
}

@Composable
private fun PasswordField(value: String, onDone: () -> Unit, onChange: (String) -> Unit) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange,
        label = { Text("Password") },
        singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { shown = !shown }) {
                Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = if (shown) "Hide what I type" else "Show what I type")
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onDone() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun ServerScreen(m: AppModel) {
    var url by rememberSaveable { mutableStateOf(m.store.serverUrl) }
    var allowHttp by rememberSaveable { mutableStateOf(m.store.allowHttp) }
    SignInFrame {
        StepTitle("Connect to MailDaemon", "Enter the address of your server, as you open it in a browser.")
        OutlinedTextField(
            url, { url = it },
            label = { Text("Server address") },
            placeholder = { Text("https://mail.example.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { m.setServer(url, allowHttp) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            SwitchRow("Allow unencrypted http", "Only on your own network: others on the way could read your password and mail.", allowHttp) { allowHttp = it }
        }
        ErrorText(m.error)
        MainButton("Continue", m.busy, url.isNotBlank()) { m.setServer(url, allowHttp) }
    }
}

/**
 * Opens a page in the phone's browser (a Custom Tab where the browser
 * offers them). Returns false when the phone has no browser.
 */
fun openCustomTab(context: Context, url: String): Boolean {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(url))
        return true
    } catch (e: android.content.ActivityNotFoundException) {
        // No browser with Custom Tabs: any browser.
    }
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: android.content.ActivityNotFoundException) {
        false
    }
}

@Composable
fun LoginScreen(m: AppModel) {
    val context = LocalContext.current
    var email by rememberSaveable { mutableStateOf(m.store.lastEmail) }
    var password by rememberSaveable { mutableStateOf("") }
    val step = m.mfaStep
    SignInFrame {
        StepTitle(m.bootstrap.instanceName.ifBlank { "MailDaemon" }, m.store.serverUrl)
        if (step != null) {
            MfaForm(m, step.methods)
            return@SignInFrame
        }
        OutlinedTextField(
            email, { email = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        PasswordField(password, onDone = { m.login(email, password) }) { password = it }
        ErrorText(m.error)
        MainButton("Sign in", m.busy, email.isNotBlank() && password.isNotEmpty()) { m.login(email, password) }
        if (m.bootstrap.sso) {
            OutlinedButton(
                onClick = {
                    m.startSso(email) { url ->
                        if (!openCustomTab(context, url)) m.error = "Single sign-on needs a web browser, and this phone has none."
                    }
                },
                enabled = !m.busy && email.contains('@'),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Use single sign-on") }
            Text(
                "Opens your organization's sign-in page and comes back here. Enter your email first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { m.changeServer() }, modifier = Modifier.fillMaxWidth()) { Text("Use another server") }
    }
}

@Composable
private fun MfaForm(m: AppModel, methods: Map<String, Boolean>) {
    var recovery by rememberSaveable { mutableStateOf(methods["totp"] != true) }
    var code by rememberSaveable { mutableStateOf("") }
    Text("Two-step sign-in", style = MaterialTheme.typography.titleMedium)
    if (methods["totp"] != true && methods["recovery"] != true) {
        Text("Your account only has a passkey as its second step. Sign in with it in the web app, or add an authenticator app there.")
        TextButton(onClick = { m.cancelMfa() }) { Text("Back") }
        return
    }
    Text(
        if (recovery) "Enter one of your recovery codes." else "Enter the 6-digit code from your authenticator app.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        code, { code = it },
        label = { Text(if (recovery) "Recovery code" else "Code") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (recovery) KeyboardType.Ascii else KeyboardType.NumberPassword,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { m.loginMfa(code, recovery) }),
        modifier = Modifier.fillMaxWidth(),
    )
    ErrorText(m.error)
    MainButton("Continue", m.busy, code.isNotBlank()) { m.loginMfa(code, recovery) }
    if (methods["totp"] == true && methods["recovery"] == true) {
        TextButton(onClick = { recovery = !recovery; code = "" }, modifier = Modifier.fillMaxWidth()) {
            Text(if (recovery) "Use the authenticator app" else "Use a recovery code")
        }
    }
    TextButton(onClick = { m.cancelMfa() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
}

@Composable
fun BlockedScreen(m: AppModel, reason: String) {
    val context = LocalContext.current
    SignInFrame {
        StepTitle("Almost there", reason)
        MainButton("Open the web app", busy = false, enabled = true) { openCustomTab(context, m.store.serverUrl) }
        OutlinedButton(onClick = { m.retry() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("I have done it") }
        TextButton(onClick = { m.signOut() }, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
    }
}
