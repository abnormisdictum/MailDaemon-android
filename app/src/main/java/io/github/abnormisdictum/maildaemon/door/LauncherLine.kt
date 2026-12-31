package io.github.abnormisdictum.maildaemon.door

import android.content.Context
import android.net.Uri
import android.os.Bundle

/** That the launcher wants to hear when the tools change ([ofTools]). [id] is the mark it gave this, as JSON. */
data class Listening(val id: String, val ofTools: Boolean)

/** Remembers that the launcher listens, also after a restart, and hands messages in at its door. */
class LauncherLine(private val context: Context) {
    private val prefs = context.getSharedPreferences("launcher_line", Context.MODE_PRIVATE)

    var listening: Listening?
        get() = prefs.getString("id", null)?.let { Listening(it, prefs.getBoolean("of_tools", false)) }
        set(v) = prefs.edit().putString("id", v?.id).putBoolean("of_tools", v?.ofTools ?: false).apply()

    /** Whether the tools on [offer] are others than the last time. The first offer of all is nothing new. */
    @Synchronized
    fun isOther(offer: String): Boolean {
        val before = prefs.getString("offer", null)
        if (before != offer) prefs.edit().putString("offer", offer).apply()
        return before != null && before != offer
    }

    /** The launcher takes the [message] and answers nothing. An app that only took its door's name gets nothing. */
    fun send(message: String) {
        if (!CallerCheck(context.packageManager).owns(DOOR)) return
        context.contentResolver.call(Uri.parse("content://$DOOR"), LauncherDoor.MCP, null, Bundle().apply { putString(LauncherDoor.MESSAGE, message) })
    }

    private companion object {
        const val DOOR = "app.locallauncher.events"
    }
}
