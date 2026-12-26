package io.github.abnormisdictum.maildaemon.door

import android.app.KeyguardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import io.github.abnormisdictum.maildaemon.MailDaemonApp
import io.github.abnormisdictum.maildaemon.data.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * The door through which LocalAI Launcher, and no other app, can use the
 * mail. It is closed until the user turns on a switch in Settings (see
 * [DoorSwitches]), and answers only [call]: a command and its values as JSON,
 * answered as JSON.
 */
class LauncherDoor : ContentProvider() {
    /** The provider's context, which Android has set before any call. */
    private val phone: Context get() = checkNotNull(context)

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (!CallerCheck(phone.packageManager).accepts(callingPackage, Binder.getCallingUid())) {
            throw SecurityException("Only LocalAI Launcher may use this.")
        }
        val answer = runBlocking { answer(startedApp(), method, extras?.getString(REQUEST) ?: "{}") }
        return Bundle().apply {
            putString(ANSWER, answer.words.toString())
            if (answer.pictures.isNotEmpty()) putParcelableArrayList(PICTURES, ArrayList(answer.pictures))
        }
    }

    /** A call can arrive while the app is still starting; its main thread is free only once it has. */
    private suspend fun startedApp(): MailDaemonApp = withContext(Dispatchers.Main) { MailDaemonApp.from(phone) }

    private suspend fun answer(app: MailDaemonApp, command: String, request: String): DoorAnswer = try {
        checkUnlocked()
        checkSignedIn(app)
        app.doorCommands.run(command, DoorRequest.parse(request), app.doorSwitches.on)
    } catch (e: DoorError) {
        DoorAnswer(e.answer())
    } catch (e: ApiException) {
        DoorAnswer(DoorError.of(e).answer())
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
        const val REQUEST = "request"
        const val ANSWER = "answer"
        const val PICTURES = "pictures"
    }
}
