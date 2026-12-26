package io.github.abnormisdictum.maildaemon.door

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.abnormisdictum.maildaemon.data.AppStore

/** The user's switches for the launcher. While all are off, Android itself keeps the door shut for every app. */
class DoorSwitches(private val context: Context, private val store: AppStore) {
    val on: Set<DoorAbility> get() = DoorAbility.fromKeys(store.launcherAbilities)

    fun set(ability: DoorAbility, allowed: Boolean) = save(if (allowed) on + ability else on - ability)

    fun allOff() = save(emptySet())

    private fun save(wanted: Set<DoorAbility>) {
        val abilities = DoorAbility.met(wanted)
        store.launcherAbilities = abilities.map { it.key }.toSet()
        openDoor(abilities.isNotEmpty())
    }

    private fun openDoor(open: Boolean) {
        val state = if (open) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(ComponentName(context, LauncherDoor::class.java), state, PackageManager.DONT_KILL_APP)
    }

    companion object {
        /** Older Androids cannot check who signed the caller; the launcher does not run on them either. */
        val supported: Boolean get() = Build.VERSION.SDK_INT >= 28
    }
}
