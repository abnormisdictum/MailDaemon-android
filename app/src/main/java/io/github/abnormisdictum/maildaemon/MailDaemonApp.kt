package io.github.abnormisdictum.maildaemon

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import io.github.abnormisdictum.maildaemon.data.Api
import io.github.abnormisdictum.maildaemon.data.AppStore
import io.github.abnormisdictum.maildaemon.door.Codes
import io.github.abnormisdictum.maildaemon.door.Diary
import io.github.abnormisdictum.maildaemon.door.DoorCommands
import io.github.abnormisdictum.maildaemon.door.DoorDesk
import io.github.abnormisdictum.maildaemon.door.DoorNews
import io.github.abnormisdictum.maildaemon.door.DoorNotes
import io.github.abnormisdictum.maildaemon.door.DoorSwitches
import io.github.abnormisdictum.maildaemon.door.LauncherLine
import io.github.abnormisdictum.maildaemon.door.MailPictures
import io.github.abnormisdictum.maildaemon.door.Readers
import io.github.abnormisdictum.maildaemon.push.Notifications
import io.github.abnormisdictum.maildaemon.push.Push
import io.github.abnormisdictum.maildaemon.update.GitHub
import io.github.abnormisdictum.maildaemon.update.Installer
import io.github.abnormisdictum.maildaemon.update.Releases
import io.github.abnormisdictum.maildaemon.update.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.io.File

/** Holds the app's single store, API client, push registration, door for the launcher and updates. */
class MailDaemonApp : Application() {
    lateinit var store: AppStore
        private set
    lateinit var api: Api
        private set
    lateinit var push: Push
        private set
    lateinit var doorSwitches: DoorSwitches
        private set
    lateinit var doorDesk: DoorDesk
        private set
    lateinit var launcherLine: LauncherLine
        private set
    lateinit var diary: Diary
        private set
    private val readers = Readers()
    lateinit var updates: Updates
        internal set // the tests put another GitHub in its place

    /** New mail was notified, or the launcher changed something; the open list updates its counts. */
    val mailArrived = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** For work that outlives a screen, such as registering for notifications. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        store = AppStore(this)
        api = Api(store)
        push = Push(this, store, api)
        openDoorForLauncher()
        updates = Updates(store, scope, Releases(BuildConfig.VERSION_NAME), GitHub(), Installer(this))
        Notifications.createChannels(this)
        // Attachments opened earlier are not kept between runs.
        File(cacheDir, ATTACHMENTS).deleteRecursively()
    }

    private fun openDoorForLauncher() {
        launcherLine = LauncherLine(this)
        diary = Diary(File(filesDir, "launcher-deeds.jsonl"))
        val news = DoorNews(this, scope, { doorSwitches.on }, launcherLine)
        doorSwitches = DoorSwitches(store, news::settled)
        val commands = DoorCommands(api, MailPictures(this, api, store)) { mailArrived.tryEmit(Unit) }
        val isLocked = { getSystemService(KeyguardManager::class.java).isDeviceLocked }
        doorDesk = DoorDesk(scope + Dispatchers.IO, commands, doorSwitches, Codes(), readers, DoorNotes(diary), isLocked) { store.session != null }
        news.settled()
    }

    /** Another user or server: the launcher starts from nothing. */
    fun forgetLauncher() {
        doorSwitches.allOff()
        readers.forget()
        scope.launch(Dispatchers.IO) { diary.clear() }
    }

    companion object {
        const val ATTACHMENTS = "attachments"

        fun from(context: Context): MailDaemonApp = context.applicationContext as MailDaemonApp
    }
}
