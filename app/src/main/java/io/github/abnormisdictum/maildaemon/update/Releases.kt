package io.github.abnormisdictum.maildaemon.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Reads what GitHub answers at [link] about the newest release, for the app in
 * version [current]. Its APK has to be somewhere under [files].
 */
class Releases(private val current: String, val link: String = "https://api.github.com/repos/$REPOSITORY/releases/latest", private val files: String = "https://github.com/$REPOSITORY/releases/download/") {

    /** The release in [answer]; null when it is not newer than this app. */
    fun newer(answer: String): Release? {
        val newest = Json.parseToJsonElement(answer).jsonObject
        val version = newest.text("tag_name").removePrefix("v")
        return if (isNewer(version, current)) release(version, newest["assets"]?.jsonArray ?: JsonArray(emptyList())) else null
    }

    private fun release(version: String, assets: JsonArray): Release {
        val file = assets.map { it.jsonObject }.find { it.text("name") == "maildaemon-$version.apk" } ?: throw UpdateProblem("Version $version is out, but it has no file for this app yet.")
        val link = file.text("browser_download_url")
        val print = file.text("digest").removePrefix("sha256:")
        if (!link.startsWith(files, ignoreCase = true) || !PRINT.matches(print)) throw UpdateProblem("Version $version cannot be checked, so it is not offered.")
        return Release(version, link, file.text("size").toLong(), print)
    }

    private fun JsonObject.text(name: String) = get(name)?.jsonPrimitive?.contentOrNull.orEmpty()

    private companion object {
        /** Where new versions of this app come from. */
        const val REPOSITORY = "abnormisdictum/maildaemon-android"
        val PRINT = Regex("[0-9a-f]{64}")
    }
}

/** Whether version [one] comes after [other], number by number: 0.2.10 comes after 0.2.9. */
internal fun isNewer(one: String, other: String): Boolean {
    val (first, second) = numbers(one) to numbers(other)
    val at = (0 until maxOf(first.size, second.size)).find { first.getOrElse(it) { 0 } != second.getOrElse(it) { 0 } } ?: return false
    return first.getOrElse(at) { 0 } > second.getOrElse(at) { 0 }
}

private fun numbers(version: String) = version.split('.').map { it.toIntOrNull() ?: 0 }
