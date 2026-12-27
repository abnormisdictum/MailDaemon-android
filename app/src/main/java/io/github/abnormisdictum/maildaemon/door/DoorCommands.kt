package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.Api
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.MessageDetail
import io.github.abnormisdictum.maildaemon.data.SendRequest
import io.github.abnormisdictum.maildaemon.data.Target
import io.github.abnormisdictum.maildaemon.data.accounts
import io.github.abnormisdictum.maildaemon.data.bulk
import io.github.abnormisdictum.maildaemon.data.deleteMessage
import io.github.abnormisdictum.maildaemon.data.mailboxes
import io.github.abnormisdictum.maildaemon.data.message
import io.github.abnormisdictum.maildaemon.data.messageHtml
import io.github.abnormisdictum.maildaemon.data.messages
import io.github.abnormisdictum.maildaemon.data.sendMail
import io.github.abnormisdictum.maildaemon.web.mailPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonObject
import java.net.ConnectException
import java.net.UnknownHostException

/** What the launcher can ask for. Each command does one thing, through the app's own connection to its server. */
class DoorCommands(private val api: Api, scope: CoroutineScope, private val drawing: MailPictures, private val mailChanged: () -> Unit) {
    private val once = Once<JsonObject>(scope)

    /**
     * Runs a command if its switch is on. Accounts and folders are needed by all of them, so any switch will do.
     * What changes something is done once for each [requestId].
     */
    suspend fun run(command: String, request: DoorRequest, on: Set<DoorAbility>, requestId: String): DoorAnswer = when (command) {
        "accounts" -> allowed(on.isNotEmpty()) { words(accounts()) }
        "folders" -> allowed(on.isNotEmpty()) { words(folders(request)) }
        "search" -> allowed(DoorAbility.Read in on) { words(search(request)) }
        "read" -> allowed(DoorAbility.Read in on) { words(read(request)) }
        "picture" -> allowed(DoorAbility.Pictures in on) { picture(request, remote = DoorAbility.RemotePictures in on) }
        "send" -> allowed(DoorAbility.Send in on) { words(once.run(requestId) { send(request) }) }
        "move" -> allowed(DoorAbility.Move in on) { words(once.run(requestId) { move(request) }) }
        "delete" -> allowed(DoorAbility.Delete in on) { words(once.run(requestId) { delete(request) }) }
        else -> throw DoorError(DoorError.BAD_REQUEST, "MailDaemon does not know the request \"$command\".")
    }

    private suspend fun allowed(yes: Boolean, work: suspend () -> DoorAnswer): DoorAnswer =
        if (yes) work() else throw DoorError(DoorError.OFF, "This is turned off in MailDaemon, under Settings, LocalAI Launcher.")

    private fun words(answer: JsonObject) = DoorAnswer(answer)

    private suspend fun accounts() = DoorAnswers.accounts(api.accounts())

    private suspend fun folders(r: DoorRequest): JsonObject {
        val account = r.text("account")
        return DoorAnswers.folders(api.mailboxes().filter { account.isEmpty() || it.accountId == account })
    }

    private suspend fun search(r: DoorRequest) = DoorAnswers.mails(
        api.messages(
            mapOf(
                "account" to r.text("account"), "mailbox" to r.text("folder"), "q" to r.text("words"), "from" to r.text("from"),
                "unread" to if (r.flag("unreadOnly")) "1" else "", "since" to r.text("since"), "until" to r.text("until"),
                "limit" to (r.number("limit") ?: MAX_FOUND).coerceIn(1, MAX_FOUND).toString(),
            ),
        ),
    )

    private suspend fun read(r: DoorRequest): JsonObject {
        val mail = api.message(r.id("id"))
        return DoorAnswers.mail(withWords(mail), mail.htmlOnly)
    }

    /** Some mails carry a blank plain text beside their HTML: then the words come from the HTML. */
    private suspend fun withWords(mail: MessageDetail): MessageDetail =
        if (mail.textBody.isBlank() && mail.view.format == "html") mail.copy(textBody = HtmlWords.of(api.messageHtml(mail.id))) else mail

    /** Only for a mail with HTML; the server has no page for another. */
    private suspend fun picture(r: DoorRequest, remote: Boolean): DoorAnswer {
        val mail = api.message(r.id("id"))
        if (mail.view.format != "html") throw DoorError(DoorError.BAD_REQUEST, "This mail has only text.")
        return DoorAnswers.pictures(drawing.of(mailPage(mail.id, remote, scrolls = false)))
    }

    private suspend fun send(r: DoorRequest): JsonObject {
        val mail = inThread(newMail(r), r)
        return DoorAnswers.sent(surely("The connection was lost while sending. Look in the Sent folder before sending it again.") { api.sendMail(mail) }).also { mailChanged() }
    }

    private fun newMail(r: DoorRequest) = SendRequest(
        accountId = r.id("account"), to = r.texts("to").joinToString(", "), cc = r.texts("cc").joinToString(", "),
        bcc = r.texts("bcc").joinToString(", "), subject = r.text("subject"), body = r.needed("text"),
    )

    /** Marks an answer as belonging to the mail it answers. Nothing else changes: the user agreed to exactly this mail. */
    private suspend fun inThread(mail: SendRequest, r: DoorRequest): SendRequest {
        if (r.text("replyTo").isEmpty()) return mail
        val original = api.message(r.id("replyTo"))
        return mail.copy(inReplyTo = original.messageId, references = "${original.references} ${original.messageId}".trim())
    }

    /** A connection lost midway leaves open whether the change was made, which the user must know. */
    private suspend fun <T> surely(ifUnsure: String, change: suspend () -> T): T = try {
        change()
    } catch (e: ApiException) {
        val neverLeft = e.status != 0 || e.cause is ConnectException || e.cause is UnknownHostException
        throw if (neverLeft) e else DoorError(DoorError.UNSURE, ifUnsure)
    }

    private suspend fun move(r: DoorRequest): JsonObject {
        val target = Target.Ids(listOf(r.id("id")))
        val action = MailAction("move", mailboxId = r.id("folder"))
        val result = surely("The connection was lost. The mail may have been moved.") { api.bulk(target, action) }
        result.failed.firstOrNull()?.let { throw DoorError(DoorError.FAILED, it.reason) }
        return DoorAnswers.done.also { mailChanged() }
    }

    private suspend fun delete(r: DoorRequest): JsonObject {
        val id = r.id("id")
        val everywhere = r.flag("alsoOnServer")
        surely("The connection was lost. The mail may have been deleted.") { api.deleteMessage(id, fromServer = everywhere) }
        return DoorAnswers.done.also { mailChanged() }
    }

    private companion object {
        const val MAX_FOUND = 20
    }
}
