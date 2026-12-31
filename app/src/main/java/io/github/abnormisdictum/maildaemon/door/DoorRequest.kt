package io.github.abnormisdictum.maildaemon.door

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate
import java.time.format.DateTimeParseException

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

    /** Yes or no, as an assistant writes it; no when it is left out. */
    fun yes(key: String): Boolean = when (text(key).lowercase()) {
        "yes" -> true
        "no", "" -> false
        else -> throw bad("\"$key\" must be yes or no.")
    }

    /** A day as 2026-12-31, or empty. */
    fun day(key: String): String = when (val said = text(key).lowercase()) {
        "" -> ""
        "today" -> LocalDate.now().toString()
        "yesterday" -> LocalDate.now().minusDays(1).toString()
        else -> try { LocalDate.parse(said).toString() } catch (e: DateTimeParseException) { throw bad("\"$key\" must look like 2026-12-31.") }
    }

    /** Addresses with commas between them. A name is refused: only the address says who gets the mail. */
    fun addresses(key: String): List<String> = text(key).split(',', ';').map(String::trim).filter(String::isNotEmpty)
        .onEach { if (!ADDRESS.matches(it)) throw bad("\"$key\" must hold email addresses, not names. Look them up first.") }

    private fun one(key: String): JsonPrimitive? = values[key]?.let { it as? JsonPrimitive ?: throw bad("\"$key\" must be a single value.") }

    companion object {
        private val ID = Regex("[A-Za-z0-9-]+")
        private val ADDRESS = Regex("[^\\s\\p{C}@,;:<>()\"“”]+@[^\\s\\p{C}@,;:<>()\"“”]+")

        fun parse(text: String): DoorRequest = try {
            DoorRequest(Json.parseToJsonElement(text) as JsonObject)
        } catch (e: RuntimeException) {
            throw bad("The request is not a JSON object.")
        }

        private fun bad(message: String) = DoorError(DoorError.BAD_REQUEST, message)
    }
}
