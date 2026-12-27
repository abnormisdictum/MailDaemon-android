package io.github.abnormisdictum.maildaemon.door

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Shortens an answer that is too long for a message, and says so in it. */
object Shorten {
    /** Halves the longest list or text in [words] until what [write] makes of them has at most [limit] characters. */
    fun toFit(words: JsonObject, limit: Int, write: (JsonObject) -> String): String {
        var now = words
        while (true) {
            val text = write(now)
            if (text.length <= limit) return text
            now = halved(now)
        }
    }

    private fun halved(words: JsonObject): JsonObject {
        val (key, longest) = words.entries.maxBy { it.value.toString().length }
        return JsonObject(words + (key to half(longest)) + ("cut" to JsonPrimitive(true)))
    }

    private fun half(value: JsonElement): JsonElement = when {
        value is JsonArray && value.isNotEmpty() -> JsonArray(value.take(value.size / 2))
        value is JsonPrimitive && value.isString && value.content.isNotEmpty() -> JsonPrimitive(value.content.take(value.content.length / 2))
        else -> error("An answer cannot be made short enough.")
    }
}
