package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

/** Something the launcher did here: when, what, and what came of it. */
data class Deed(val at: Long, val what: String, val result: String)

/** The list of what the launcher did here, kept for [DAYS] days in a [file] of this app. */
class Diary(private val file: File, private val now: () -> Long = System::currentTimeMillis) {
    @Synchronized
    fun note(what: String, result: String) = write((read() + Deed(now(), what, result)).takeLast(MOST))

    /** The deeds of the last days, the oldest first. */
    @Synchronized
    fun read(): List<Deed> = if (!file.exists()) emptyList() else file.readLines().filter(String::isNotBlank).map(::deed).filter { it.at > now() - KEPT_MS }

    @Synchronized
    fun clear() {
        file.delete()
    }

    private fun write(deeds: List<Deed>) = file.writeText(deeds.joinToString("\n") { jsonOf("at" to it.at, "what" to it.what, "result" to it.result).toString() })

    private fun deed(line: String) = Json.parseToJsonElement(line).jsonObject.let { Deed(it.str("at").toLong(), it.str("what"), it.str("result")) }

    companion object {
        const val DAYS = 30
        const val MOST = 500
        private const val KEPT_MS = DAYS * 24 * 60 * 60 * 1000L
    }
}
