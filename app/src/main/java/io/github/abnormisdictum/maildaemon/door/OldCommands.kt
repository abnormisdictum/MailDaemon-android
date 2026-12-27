package io.github.abnormisdictum.maildaemon.door

import android.os.Bundle
import java.util.UUID

/**
 * How launchers from before the MCP format ask: the command as the method,
 * its values as JSON in the extras. To be removed once no such launcher is
 * in use, with its one line in [LauncherDoor].
 */
class OldCommands(private val run: suspend (command: String, values: DoorRequest, requestId: String) -> DoorAnswer) {
    suspend fun answer(command: String, extras: Bundle?): Bundle {
        val answer = try {
            val values = DoorRequest.parse(extras?.getString("request") ?: "{}")
            run(command, values, if (command == "send") values.needed("requestId") else UUID.randomUUID().toString())
        } catch (e: DoorError) {
            DoorAnswer(e.answer())
        }
        return Bundle().apply {
            putString("answer", answer.words.toString())
            if (answer.pictures.isNotEmpty()) putParcelableArrayList("pictures", ArrayList(answer.pictures))
        }
    }
}
