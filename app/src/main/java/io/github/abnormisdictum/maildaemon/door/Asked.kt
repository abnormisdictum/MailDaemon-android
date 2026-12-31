package io.github.abnormisdictum.maildaemon.door

import kotlinx.serialization.json.JsonObject

/** What the user answered when they were asked. */
enum class Said { Yes, No, Nothing }

/** How far the user's yes to a call of a tool is. */
sealed interface Consent {
    /** The launcher asked the user itself, as it did before this app could. [once] marks that yes; it is empty for a tool that only reads. */
    data class Given(val once: String) : Consent

    /** Nobody was asked yet. The launcher can pass a question on. */
    data object Missing : Consent

    /** What the user [said] to the question with this [code]. */
    data class Answered(val code: String, val said: Said) : Consent
}

/** The launcher wants [tool] done with [values]. [chat] marks the chat it comes from, if the launcher says so. */
class Asked(val tool: MailTool, val values: JsonObject, val consent: Consent, val chat: String = "")

/** What the launcher gets for something [Asked]: a [DoorAnswer], a [Question] or a [DoorError]. */
sealed interface Reply

/** The launcher is to put this [text] to the user. Their answer comes back under the [code]. */
class Question(val code: String, val text: String) : Reply

/**
 * What a tool will do, looked up and checked, but not done before [act].
 * [question] asks the user for it. [about] tells in a few words which mail it
 * is about, for the list of what was done.
 */
class Plan(val question: String, val about: String = "", val act: suspend () -> DoorAnswer)
