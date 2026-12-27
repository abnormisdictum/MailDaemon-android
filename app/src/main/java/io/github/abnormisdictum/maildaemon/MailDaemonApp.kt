package io.github.abnormisdictum.maildaemon

import android.app.Application
import android.content.Context
import io.github.abnormisdictum.maildaemon.data.Api
import io.github.abnormisdictum.maildaemon.data.AppStore
import io.github.abnormisdictum.maildaemon.door.DoorCommands
import io.github.abnormisdictum.maildaemon.door.DoorSwitches
import io.github.abnormisdictum.maildaemon.door.MailPictures
import io.github.abnormisdictum.maildaemon.push.Notifications
import io.github.abnormisdictum.maildaemon.push.Push
import io.github.abnormisdictum.maildaemon.update.GitHub
import io.github.abnormisdictum.maildaemon.update.Installer
import io.github.abnormisdictum.maildaemon.update.Releases
import io.github.abnormisdictum.maildaemon.update.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    lateinit var doorCommands: DoorCommands
        private set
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
        doorSwitches = DoorSwitches(this, store)
        doorCommands = DoorCommands(api, scope, MailPictures(this, api, store)) { mailArrived.tryEmit(Unit) }
        updates = Updates(store, scope, Releases(BuildConfig.VERSION_NAME), GitHub(), Installer(this))
        Notifications.createChannels(this)
        // Attachments opened earlier are not kept between runs.
        File(cacheDir, ATTACHMENTS).deleteRecursively()
    }

    companion object {
        const val ATTACHMENTS = "attachments"

        fun from(context: Context): MailDaemonApp = context.applicationContext as MailDaemonApp
    }
}
