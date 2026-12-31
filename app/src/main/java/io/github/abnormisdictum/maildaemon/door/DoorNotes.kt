package io.github.abnormisdictum.maildaemon.door

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Notes in "What it did" what the launcher asked, what the user answered, and what came of it. */
class DoorNotes(private val diary: Diary) {
    suspend fun note(asked: Asked, about: String, reply: Reply) = withContext(Dispatchers.IO) {
        try {
            if (reply is Question) diary.note("Asked you, ${short(reply.code)}", reply.text.take(MOST_LETTERS)) else diary.note(titled(asked.tool, about), result(asked, reply))
        } catch (e: IOException) {
            // What was done is done. The launcher must hear so, even when no note of it could be kept.
            Log.w("MailDaemon", "A deed could not be noted", e)
        }
        Unit
    }

    private fun titled(tool: MailTool, about: String) = if (about.isEmpty()) tool.title else "${tool.title}: $about".take(MOST_LETTERS)

    /** As the user reads it: the sentences for the assistant are not always for them. */
    private fun result(asked: Asked, reply: Reply): String {
        val code = (asked.consent as? Consent.Answered)?.let { short(it.code) }
        val yes = when {
            code != null -> "You said yes, $code. "
            asked.consent is Consent.Given && !asked.tool.readOnly -> "After your yes: "
            else -> ""
        }
        return when ((reply as? DoorError)?.code) {
            null -> yes + "Done."
            DoorError.DECLINED -> "You said no, $code. Nothing was done."
            DoorError.NO_ANSWER -> "You didn’t answer, $code. Nothing was done."
            DoorError.EXPIRED -> "The code $code isn’t valid any more. Nothing was done."
            DoorError.OFF -> "Refused: it is switched off."
            DoorError.UNSURE -> yes + reply.message
            else -> yes + "Not done: ${reply.message}".take(MOST_LETTERS)
        }
    }

    /** As much of a code as is enough to find it again in the launcher's log. */
    private fun short(code: String) = code.take(8)

    private companion object {
        const val MOST_LETTERS = 300
    }
}
