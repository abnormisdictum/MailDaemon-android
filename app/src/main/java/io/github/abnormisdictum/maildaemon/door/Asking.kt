package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.MailAccount
import io.github.abnormisdictum.maildaemon.data.Mailbox
import io.github.abnormisdictum.maildaemon.data.MessageDetail
import io.github.abnormisdictum.maildaemon.data.SendRequest
import io.github.abnormisdictum.maildaemon.util.Format

/** A mail that is to be sent: [from] which account, to whom, and which mail it [answers], if any. */
class Outgoing(val from: MailAccount, val to: List<String>, val cc: List<String>, val bcc: List<String>, val subject: String, val text: String, val answers: MessageDetail? = null) {
    val request: SendRequest
        get() = SendRequest(
            accountId = from.id, to = to.joinToString(", "), cc = cc.joinToString(", "), bcc = bcc.joinToString(", "), subject = subject, body = text,
            inReplyTo = answers?.messageId.orEmpty(), references = answers?.let { "${it.references} ${it.messageId}".trim() }.orEmpty(),
        )
}

/**
 * Words the questions the user answers with yes or no. The first line is the
 * whole question, as it is said aloud. They tell what will really happen: they
 * are made of what the app found, not of what the assistant called it.
 */
object Asking {
    private const val FIRST_LINE = 200
    private const val MOST_NAMED = 3

    // Reading.

    fun readAll() = "Let the assistant read your mail, accounts and folders in this chat?"
    fun accounts() = "Let the assistant see your mail accounts?"
    fun folders() = "Let the assistant see your mail folders?"
    fun read(mail: MessageDetail) = "Let the assistant read the mail ${named(mail)}?" + known(mail)
    fun see(mail: MessageDetail) = "Let the assistant see pictures of the mail ${named(mail)}?" + known(mail)

    fun search(words: String, from: String): String {
        val what = (if (words.isBlank()) "" else " for ${short(words)}") + (if (from.isBlank()) "" else ", from ${short(from)}")
        return "Let the assistant search your mail$what?"
    }

    // Changing.

    fun move(mail: MessageDetail, to: Mailbox) = "Move the mail ${named(mail)} to the folder ${short(nameOf(to))}?" + known(mail)

    fun delete(mail: MessageDetail, everywhere: Boolean) = "Delete the mail ${named(mail)}, ${if (everywhere) "on the mail server too" else "only in MailDaemon"}?" + known(mail)

    fun send(mail: Outgoing): String {
        val what = mail.answers?.let { "Reply to the mail ${named(it)}, " } ?: "Send a mail with the subject ${short(mail.subject.ifBlank { "(no subject)" })}, "
        val fits = mail.text.length <= FIRST_LINE && mail.text.none { it == '\n' || it == '\r' }
        val words = if (fits) "saying ${quoted(mail.text)}?" else "with the message below?"
        val all = listOf("From" to listOf("${mail.from.name} ${mail.from.email}"), "To" to mail.to, "Cc" to mail.cc, "Bcc" to mail.bcc, "Subject" to listOf(mail.subject))
        val lines = all.filter { (_, values) -> values.any(String::isNotBlank) }.joinToString("") { (title, values) -> "\n$title: ${values.joinToString(transform = ::plain)}" }
        return what + receivers(mail) + words + lines + if (fits) "" else "\nMessage:\n${quoted(mail.text, lines = true)}"
    }

    /** Everyone who gets the mail, also those the others don't see. */
    private fun receivers(mail: Outgoing): String {
        val count = mail.to.size + mail.cc.size + mail.bcc.size
        if (count > MOST_NAMED) return "to the $count people below, "
        fun some(before: String, who: List<String>) = if (who.isEmpty()) "" else "$before ${who.joinToString(" and ", transform = ::plain)}, "
        return some("to", mail.to) + some("with a copy to", mail.cc) + some("with a hidden copy to", mail.bcc)
    }

    // Naming.

    fun named(mail: MessageDetail) = "${short(mail.subjectText)} from ${short(mail.sender)}"

    /** What tells a mail from another one that looks the same, and its sender from someone who only took the name. */
    private fun known(mail: MessageDetail) = listOf("Address" to mail.fromAddress, "Date" to Format.longDate(mail.date)).filter { it.second.isNotBlank() }.joinToString("") { (title, value) -> "\n$title: ${plain(value)}" }

    private fun nameOf(folder: Mailbox) = if (folder.role == "inbox") folder.label else folder.name

    private fun short(text: String) = quoted(if (text.length > FIRST_LINE) text.take(FIRST_LINE) + "…" else text)

    /** What others wrote, so that it can't look like a part of the question. Only a long text keeps its [lines]. */
    private fun quoted(text: String, lines: Boolean = false) = "“" + plain(text, lines).replace('“', '\'').replace('”', '\'') + "”"

    /** [text] without the signs that nobody sees, but that change how the rest is shown. */
    private fun plain(text: String) = plain(text, lines = false)

    private fun plain(text: String, lines: Boolean) = text.map { if (it == '\n' && lines || !isHidden(it)) it else ' ' }.joinToString("").trim()

    private fun isHidden(sign: Char) = sign.isISOControl() || sign in '\u2028'..'\u202e' || sign in '\u2066'..'\u2069'
}
