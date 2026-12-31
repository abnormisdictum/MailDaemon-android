package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.ApiException

/** Why a request was not carried out: a code for the launcher and a sentence for the assistant. */
class DoorError(val code: String, message: String) : Exception(message), Reply {
    companion object {
        const val OFF = "off"
        const val DECLINED = "declined"
        const val NO_ANSWER = "no_answer"
        const val EXPIRED = "expired"
        const val CHANGED = "changed"
        const val LOCKED = "locked"
        const val SIGNED_OUT = "signed_out"
        const val BAD_REQUEST = "bad_request"
        const val NOT_FOUND = "not_found"
        const val OFFLINE = "offline"
        const val FAILED = "failed"
        /** The connection was lost midway: it may have happened. */
        const val UNSURE = "unsure"

        fun of(e: ApiException) = DoorError(
            when (e.status) {
                0 -> OFFLINE
                401 -> SIGNED_OUT
                404 -> NOT_FOUND
                else -> FAILED
            },
            e.message ?: "The request failed.",
        )

        /** Said so that an assistant does not look for a way around it. */
        fun denied(title: String) =
            DoorError(OFF, "Access denied. The user has switched off “$title” in MailDaemon. Do not try again or look for another way. Tell the user.")
    }
}
