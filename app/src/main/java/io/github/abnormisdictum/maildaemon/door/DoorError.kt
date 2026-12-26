package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.jsonOf
import kotlinx.serialization.json.JsonObject

/** Why a request was not carried out: a code for the launcher and a sentence for the user. */
class DoorError(val code: String, message: String) : Exception(message) {
    fun answer(): JsonObject = jsonOf("error" to code, "message" to message)

    companion object {
        const val OFF = "off"
        const val LOCKED = "locked"
        const val SIGNED_OUT = "signed_out"
        const val BAD_REQUEST = "bad_request"
        const val NOT_FOUND = "not_found"
        const val OFFLINE = "offline"
        const val FAILED = "failed"
        /** The connection was lost while sending: the mail may have gone out. */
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
    }
}
