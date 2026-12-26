package io.github.abnormisdictum.maildaemon.door

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** The values of a request. One that is missing or of the wrong kind is refused, not guessed. */
class DoorRequest(private val values: JsonObject) {
    fun text(key: String): String = one(key)?.contentOrNull.orEmpty()

    fun needed(key: String): String = text(key).ifBlank { throw bad("\"$key\" is missing.") }

    fun flag(key: String): Boolean = one(key)?.let { it.booleanOrNull ?: throw bad("\"$key\" must be true or false.") } ?: false

    fun number(key: String): Int? = one(key)?.let { it.intOrNull ?: throw bad("\"$key\" must be a number.") }

    fun texts(key: String): List<String> = when (val v = values[key]) {
        null -> emptyList()
        is JsonArray -> v.map { (it as? JsonPrimitive)?.contentOrNull ?: throw bad("\"$key\" must be a list of texts.") }
        else -> throw bad("\"$key\" must be a list of texts.")
    }

    /** An id becomes part of an address on the server, so it may hold nothing but letters, digits and dashes. */
    fun id(key: String): String = needed(key).also { if (!ID.matches(it)) throw bad("\"$key\" is not an id.") }

    private fun one(key: String): JsonPrimitive? = values[key]?.let { it as? JsonPrimitive ?: throw bad("\"$key\" must be a single value.") }

    companion object {
        private val ID = Regex("[A-Za-z0-9-]+")

        fun parse(text: String): DoorRequest = try {
            DoorRequest(Json.parseToJsonElement(text) as JsonObject)
        } catch (e: RuntimeException) {
            throw bad("The request is not a JSON object.")
        }

        private fun bad(message: String) = DoorError(DoorError.BAD_REQUEST, message)
    }
}
