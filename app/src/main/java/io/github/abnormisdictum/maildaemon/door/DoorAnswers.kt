package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.Address
import io.github.abnormisdictum.maildaemon.data.MailAccount
import io.github.abnormisdictum.maildaemon.data.Mailbox
import io.github.abnormisdictum.maildaemon.data.MessageDetail
import io.github.abnormisdictum.maildaemon.data.MessageList
import io.github.abnormisdictum.maildaemon.data.MessageSummary
import io.github.abnormisdictum.maildaemon.data.SendResult
import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The answers the launcher gets, made from what the server said. */
object DoorAnswers {
    /** Longer texts are cut: an answer between apps must stay well under 1 MB. */
    const val MAX_TEXT = 20_000

    val done: JsonObject = jsonOf("state" to "done")

    fun sent(r: SendResult): JsonObject = jsonOf("state" to "sent", "note" to r.warning)

    fun pictures(p: Pictures): DoorAnswer = DoorAnswer(jsonOf("count" to p.files.size, "cut" to p.cut), p.files)

    fun accounts(list: List<MailAccount>): JsonObject =
        jsonOf("accounts" to list.map { mapOf("id" to it.id, "name" to it.name, "address" to it.email) })

    fun folders(list: List<Mailbox>): JsonObject =
        jsonOf("folders" to list.map { mapOf("id" to it.id, "account" to it.accountId, "name" to it.name, "role" to it.role) })

    fun mails(list: MessageList): JsonObject = jsonOf("mails" to list.messages.map { mail(it) }, "more" to list.next.isNotEmpty())

    private fun mail(m: MessageSummary) = mapOf(
        "id" to m.id, "account" to m.accountId, "from" to m.fromName, "fromAddress" to m.fromAddress, "subject" to m.subject,
        "at" to millis(m.date), "unread" to !m.seen, "hasFiles" to m.hasAttachments, "start" to m.snippet,
    )

    fun mail(m: MessageDetail, htmlOnly: Boolean = false): JsonObject = jsonOf(
        "id" to m.id, "account" to m.accountId, "from" to m.fromName, "fromAddress" to m.fromAddress, "subject" to m.subject,
        "at" to millis(m.date), "unread" to !m.seen, "hasFiles" to m.attachments.isNotEmpty(),
        "to" to m.addresses("to").map { it.address }, "cc" to m.addresses("cc").map { it.address }, "replyAddress" to replyAddress(m),
        "text" to m.textBody.take(MAX_TEXT), "cut" to (m.textBody.length > MAX_TEXT), "htmlOnly" to htmlOnly,
        "files" to m.attachments.map { mapOf("name" to it.filename, "size" to it.size) },
    )

    fun replyAddress(m: MessageDetail): String =
        m.addresses("reply-to").map(Address::address).firstOrNull { it.isNotBlank() } ?: m.fromAddress

    /** The same for an assistant: without login codes and empty fields, and with times it can read. */
    fun forAgent(words: JsonObject): JsonObject = JsonObject(
        HideCodes.inMail(words).filterValues { it !is JsonPrimitive || it.content.isNotEmpty() }.map { (key, value) ->
            when {
                key == "at" -> "time" to JsonPrimitive(readable(words.str(key).toLong()))
                value is JsonArray -> key to JsonArray(value.map { if (it is JsonObject) forAgent(it) else it })
                else -> key to value
            }
        }.toMap(),
    )

    private fun readable(millis: Long): String =
        if (millis == 0L) "unknown" else OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).truncatedTo(ChronoUnit.SECONDS).toString()

    private fun millis(date: String): Long = try {
        OffsetDateTime.parse(date).toInstant().toEpochMilli()
    } catch (e: DateTimeException) {
        0
    }
}
