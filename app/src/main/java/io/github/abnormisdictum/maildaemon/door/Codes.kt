package io.github.abnormisdictum.maildaemon.door

import android.os.SystemClock
import kotlinx.serialization.json.JsonObject
import java.util.UUID

/**
 * Keeps the questions that wait for the user's yes, each under a code that
 * works once and not for long. They are only in memory, so after a restart no
 * code works.
 */
class Codes(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private class Waiting(val tool: MailTool, val values: JsonObject, val question: String, val since: Long)

    private val waiting = LinkedHashMap<String, Waiting>()

    /** The new code for the [question] whether [tool] may be done with [values]. */
    @Synchronized
    fun make(tool: MailTool, values: JsonObject, question: String): String {
        val code = UUID.randomUUID().toString()
        waiting[code] = Waiting(tool, values, question, now())
        if (waiting.size > MOST) waiting.remove(waiting.keys.first())
        return code
    }

    /** Uses up [code], whatever comes of it. Gives its question, or null when the code is not one for [tool] with [values] now. */
    @Synchronized
    fun take(code: String, tool: MailTool, values: JsonObject): String? =
        waiting.remove(code)?.takeIf { it.tool == tool && it.values == values && now() - it.since <= LIFE_MS }?.question

    companion object {
        const val LIFE_MS = 5 * 60 * 1000L
        const val MOST = 20
    }
}
