package io.github.abnormisdictum.maildaemon.door

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Tells the launcher when its tools here have changed, and keeps the door open only while there are any. The app never waits for the launcher. */
class DoorNews(private val context: Context, private val scope: CoroutineScope, private val on: () -> Set<DoorAbility>, private val line: LauncherLine, private val send: (String) -> Unit = line::send) {
    private val oneByOne = Dispatchers.IO.limitedParallelism(1)

    /** The switches may be others now. The door opens before the launcher is told, and shuts after it: nothing works behind it meanwhile. */
    fun settled() {
        scope.launch(oneByOne) {
            val abilities = on()
            if (abilities.isNotEmpty()) openDoor(true)
            tell(abilities)
            if (abilities.isEmpty()) openDoor(false)
        }
    }

    private fun tell(abilities: Set<DoorAbility>) {
        if (!line.isOther(McpDoor.offer(abilities))) return
        val listening = line.listening?.takeIf { it.ofTools } ?: return
        try {
            send(McpDoor.toolsChanged(listening))
        } catch (e: RuntimeException) {
            // Whatever goes wrong with the launcher is no matter of the user's; it asks again by itself.
            Log.w("MailDaemon", "The launcher could not be told", e)
        }
    }

    private fun openDoor(open: Boolean) {
        val state = if (open) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(ComponentName(context, LauncherDoor::class.java), state, PackageManager.DONT_KILL_APP)
    }
}
