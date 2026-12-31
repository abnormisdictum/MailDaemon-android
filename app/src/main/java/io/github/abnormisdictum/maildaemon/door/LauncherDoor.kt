package io.github.abnormisdictum.maildaemon.door

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import io.github.abnormisdictum.maildaemon.BuildConfig
import io.github.abnormisdictum.maildaemon.MailDaemonApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * The door through which Alfodr Launcher, and no other app, can use the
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
            throw SecurityException("Only Alfodr Launcher may use this.")
        }
        if (method != MCP) return Bundle.EMPTY
        return runBlocking { answer(startedApp(), extras?.getString(MESSAGE).orEmpty()) }
    }

    private suspend fun answer(app: MailDaemonApp, message: String): Bundle {
        val answer = McpDoor(BuildConfig.VERSION_NAME, app.doorSwitches.on, { app.launcherLine.listening }, { app.launcherLine.listening = it }, app.doorDesk::answer).answer(message)
        return Bundle().apply {
            answer.message?.let { putString(MESSAGE, it) }
            if (answer.files.isNotEmpty()) putParcelableArrayList(FILES, ArrayList(answer.files))
        }
    }

    /** A call can arrive while the app is still starting; its main thread is free only once it has. */
    private suspend fun startedApp(): MailDaemonApp = withContext(Dispatchers.Main) { MailDaemonApp.from(phone) }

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
