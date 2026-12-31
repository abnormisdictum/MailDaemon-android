package io.github.abnormisdictum.maildaemon.door

import android.os.Build
import io.github.abnormisdictum.maildaemon.data.AppStore

/** The user's choices for the launcher. [changed] is told after each change. */
class DoorSwitches(private val store: AppStore, private val changed: () -> Unit) {
    /** The switches as the user set them. */
    val chosen: Set<DoorAbility> get() = DoorAbility.fromKeys(store.launcherAbilities)

    /** What the launcher may do now: nothing while the one switch for everything is off. */
    val on: Set<DoorAbility> get() = if (forAi) chosen else emptySet()

    /** One switch for everything here. The others keep their positions. */
    var forAi: Boolean
        get() = store.launcherAllowed
        set(v) {
            store.launcherAllowed = v
            changed()
        }

    var askToRead: AskToRead
        get() = AskToRead.fromKey(store.launcherAskToRead)
        set(v) {
            store.launcherAskToRead = v.key
        }

    fun set(ability: DoorAbility, allowed: Boolean) = save(if (allowed) chosen + ability else chosen - ability)

    fun allOff() = save(emptySet())

    private fun save(wanted: Set<DoorAbility>) {
        store.launcherAbilities = DoorAbility.met(wanted).map { it.key }.toSet()
        changed()
    }

    companion object {
        /** Older Androids cannot check who signed the caller; the launcher does not run on them either. */
        val supported: Boolean get() = Build.VERSION.SDK_INT >= 28
    }
}
