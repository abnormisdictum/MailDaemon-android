package io.github.abnormisdictum.maildaemon.door

import android.app.KeyguardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import io.github.abnormisdictum.maildaemon.BuildConfig
import io.github.abnormisdictum.maildaemon.MailDaemonApp
import io.github.abnormisdictum.maildaemon.data.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * The door through which LocalAI Launcher, and no other app, can use the
 * mail. It is closed until the user turns on a switch in Settings (see
 * [DoorSwitches]), and answers only [call]: one message in the format of MCP,
 * with one message back (see [McpDoor]). Only an app on this phone can call it.
 */
class LauncherDoor : ContentProvider() {
    /** The provider's context, which Android has set before any call. */
    private val phone: Context get() = checkNotNull(context)

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (!CallerCheck(phone.packageManager).accepts(callingPackage, Binder.getCallingUid())) {
            throw SecurityException("Only LocalAI Launcher may use this.")
        }
        return runBlocking {
            val app = startedApp()
            if (method == MCP) answer(app, extras?.getString(MESSAGE).orEmpty())
            else OldCommands { command, values, requestId -> run(app, command, values, requestId) }.answer(method, extras)
        }
    }

    private suspend fun answer(app: MailDaemonApp, message: String): Bundle {
        val answer = McpDoor(BuildConfig.VERSION_NAME, app.doorSwitches.on) { tool, values, requestId -> run(app, tool, values, requestId) }.answer(message)
        return Bundle().apply {
            putString(MESSAGE, answer.message)
            if (answer.files.isNotEmpty()) putParcelableArrayList(FILES, ArrayList(answer.files))
        }
    }

    /** A call can arrive while the app is still starting; its main thread is free only once it has. */
    private suspend fun startedApp(): MailDaemonApp = withContext(Dispatchers.Main) { MailDaemonApp.from(phone) }

    private suspend fun run(app: MailDaemonApp, command: String, values: DoorRequest, requestId: String): DoorAnswer = try {
        checkUnlocked()
        checkSignedIn(app)
        app.doorCommands.run(command, values, app.doorSwitches.on, requestId)
    } catch (e: ApiException) {
        throw DoorError.of(e)
    }

    private fun checkUnlocked() {
        if (phone.getSystemService(KeyguardManager::class.java).isDeviceLocked) {
            throw DoorError(DoorError.LOCKED, "Unlock the phone first.")
        }
    }

    private fun checkSignedIn(app: MailDaemonApp) {
        if (app.store.session == null) throw DoorError(DoorError.SIGNED_OUT, "You are signed out. Open MailDaemon to sign in.")
    }

    // There is no table to read or write behind this door.
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        const val MCP = "mcp"
        const val MESSAGE = "message"
        const val FILES = "files"
    }
}
