package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.Api
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.MailAccount
import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.Mailbox
import io.github.abnormisdictum.maildaemon.data.MessageDetail
import io.github.abnormisdictum.maildaemon.data.Target
import io.github.abnormisdictum.maildaemon.data.accounts
import io.github.abnormisdictum.maildaemon.data.bulk
import io.github.abnormisdictum.maildaemon.data.deleteMessage
import io.github.abnormisdictum.maildaemon.data.mailboxes
import io.github.abnormisdictum.maildaemon.data.message
import io.github.abnormisdictum.maildaemon.data.messageHtml
import io.github.abnormisdictum.maildaemon.data.messages
import io.github.abnormisdictum.maildaemon.data.sendMail
import io.github.abnormisdictum.maildaemon.util.Drafts
import io.github.abnormisdictum.maildaemon.web.mailPage
import kotlinx.serialization.json.JsonObject
import java.net.ConnectException
import java.net.UnknownHostException

/**
 * What the launcher can ask for, through the app's own connection to its
 * server. Each tool gets a [Plan]: what it needs is looked up and checked, and
 * nothing is done yet.
 */
class DoorCommands(private val api: Api, private val drawing: MailPictures, private val mailChanged: () -> Unit) {
    suspend fun plan(tool: MailTool, r: DoorRequest, on: Set<DoorAbility>): Plan = when (tool) {
        MailTool.Accounts -> Plan(Asking.accounts()) { DoorAnswer(DoorAnswers.accounts(api.accounts())) }
        MailTool.Folders -> folders(r.text("account"))
        MailTool.Search -> search(r, r.text("account"), r.flag("unreadOnly"), r.text("since"))
        MailTool.Read -> read(r)
        MailTool.Picture -> picture(r, remote = DoorAbility.RemotePictures in on)
        MailTool.Send -> send(outgoing(r))
        MailTool.Move -> move(r)
        MailTool.Delete -> delete(r, everywhere = r.flag("alsoOnServer"))

        MailTool.MailAccounts -> Plan(Asking.accounts()) { DoorAnswer(DoorAnswers.forAgent(DoorAnswers.accounts(api.accounts()))) }
        MailTool.MailFolders -> forAgent(folders(accountNamed(r)?.id.orEmpty()))
        MailTool.SearchMail -> forAgent(search(r, accountNamed(r)?.id.orEmpty(), r.yes("unread"), r.day("since")))
        MailTool.ReadMail -> forAgent(read(r))
        MailTool.SeeMail -> see(r, remote = DoorAbility.RemotePictures in on)
        MailTool.SendMail -> send(newMail(r))
        MailTool.ReplyToMail -> send(reply(r))
        MailTool.MoveMail -> move(r)
        MailTool.DeleteMail -> delete(r, everywhere = r.yes("everywhere"))
    }

    private fun forAgent(plan: Plan) = Plan(plan.question, plan.about) { DoorAnswer(DoorAnswers.forAgent(plan.act().words)) }

    // ---- reading ----

    private fun folders(account: String) =
        Plan(Asking.folders()) { DoorAnswer(DoorAnswers.folders(api.mailboxes().filter { account.isEmpty() || it.accountId == account })) }

    private fun search(r: DoorRequest, account: String, unread: Boolean, since: String): Plan {
        val filter = mapOf(
            "account" to account, "mailbox" to r.text("folder"), "q" to r.text("words"), "from" to r.text("from"),
            "unread" to if (unread) "1" else "", "since" to since, "until" to r.text("until"),
            "limit" to (r.number("limit") ?: MAX_FOUND).coerceIn(1, MAX_FOUND).toString(),
        )
        val about = listOf(r.text("words"), r.text("from")).filter(String::isNotBlank).joinToString(", ")
        return Plan(Asking.search(r.text("words"), r.text("from")), about) { DoorAnswer(DoorAnswers.mails(api.messages(filter))) }
    }

    private suspend fun read(r: DoorRequest): Plan {
        val mail = api.message(r.id("id"))
        return Plan(Asking.read(mail), Asking.named(mail)) { DoorAnswer(DoorAnswers.mail(withWords(mail), mail.htmlOnly)) }
    }

    /** Some mails carry a blank plain text beside their HTML: then the words come from the HTML. */
    private suspend fun withWords(mail: MessageDetail): MessageDetail =
        if (mail.textBody.isBlank() && mail.view.format == "html") mail.copy(textBody = HtmlWords.of(api.messageHtml(mail.id))) else mail

    /** Only for a mail with HTML; the server has no page for another. */
    private suspend fun picture(r: DoorRequest, remote: Boolean): Plan {
        val mail = api.message(r.id("id"))
        if (mail.view.format != "html") throw DoorError(DoorError.BAD_REQUEST, "This mail has only text.")
        return Plan(Asking.see(mail), Asking.named(mail)) { DoorAnswers.pictures(drawing.of(mailPage(mail.id, remote, scrolls = false))) }
    }

    /** A login code can't be hidden in a picture, so the assistant gets none of a mail with one. */
    private suspend fun see(r: DoorRequest, remote: Boolean): Plan {
        val plan = picture(r, remote)
        return Plan(plan.question, plan.about) {
            val mail = withWords(api.message(r.id("id")))
            if (HideCodes.areIn("${mail.subject}\n${mail.textBody}")) throw DoorError(DoorError.FAILED, "This mail has a login code, so there are no pictures of it. Tell the user.")
            plan.act()
        }
    }

    // ---- sending ----

    private suspend fun send(mail: Outgoing) = Plan(Asking.send(mail), "to ${(mail.to + mail.cc + mail.bcc).joinToString()}") {
        changing("The connection was lost while sending. Look in the Sent folder before sending it again.") { DoorAnswers.sent(api.sendMail(mail.request)) }
    }

    /** As the launcher put it together itself. */
    private suspend fun outgoing(r: DoorRequest): Outgoing {
        val from = r.id("account")
        return Outgoing(
            from = api.accounts().firstOrNull { it.id == from } ?: throw DoorError(DoorError.NOT_FOUND, "There is no such mail account."),
            to = r.texts("to"), cc = r.texts("cc"), bcc = r.texts("bcc"), subject = r.text("subject"), text = r.needed("text"),
            answers = if (r.text("replyTo").isEmpty()) null else api.message(r.id("replyTo")),
        )
    }

    private suspend fun newMail(r: DoorRequest): Outgoing {
        val to = r.addresses("to").ifEmpty { throw DoorError(DoorError.BAD_REQUEST, "\"to\" is missing.") }
        return Outgoing(accountNamed(r) ?: onlyAccount(), to, r.addresses("cc"), r.addresses("bcc"), r.text("subject"), r.needed("message"))
    }

    /** Goes out from the account the mail came to. */
    private suspend fun reply(r: DoorRequest): Outgoing {
        val text = r.needed("message")
        val mail = api.message(r.id("id"))
        val to = DoorAnswers.replyAddress(mail).ifBlank { throw DoorError(DoorError.BAD_REQUEST, "This mail has no address to reply to.") }
        val from = api.accounts().firstOrNull { it.id == mail.accountId } ?: throw DoorError(DoorError.NOT_FOUND, "The account of this mail is gone.")
        return Outgoing(from, listOf(to), emptyList(), emptyList(), Drafts.replySubject(mail.subject), text, answers = mail)
    }

    // ---- moving and deleting ----

    private suspend fun move(r: DoorRequest): Plan {
        val said = r.needed("folder")
        val mail = api.message(r.id("id"))
        val folder = one(said, api.mailboxes().filter { it.accountId == mail.accountId }, "folder", "mail_folders") { f: Mailbox -> listOf(f.id, f.name, f.label, f.role) }
        return Plan(Asking.move(mail, folder), Asking.named(mail)) {
            changing("The connection was lost. The mail may have been moved.") {
                val result = api.bulk(Target.Ids(listOf(mail.id)), MailAction("move", mailboxId = folder.id))
                result.failed.firstOrNull()?.let { throw DoorError(DoorError.FAILED, it.reason) }
                DoorAnswers.done
            }
        }
    }

    private suspend fun delete(r: DoorRequest, everywhere: Boolean): Plan {
        val mail = api.message(r.id("id"))
        return Plan(Asking.delete(mail, everywhere), Asking.named(mail)) {
            changing("The connection was lost. The mail may have been deleted.") {
                api.deleteMessage(mail.id, fromServer = everywhere)
                DoorAnswers.done
            }
        }
    }

    /** A connection lost midway leaves open whether the change was made, which the user must know. */
    private suspend fun changing(ifUnsure: String, change: suspend () -> JsonObject): DoorAnswer = try {
        DoorAnswer(change()).also { mailChanged() }
    } catch (e: ApiException) {
        val neverLeft = e.status != 0 || e.cause is ConnectException || e.cause is UnknownHostException
        throw if (neverLeft) e else DoorError(DoorError.UNSURE, ifUnsure)
    }

    // ---- finding what the assistant named ----

    private suspend fun accountNamed(r: DoorRequest): MailAccount? {
        val said = r.text("account")
        return if (said.isBlank()) null else one(said, api.accounts(), "account", "mail_accounts") { a: MailAccount -> listOf(a.id, a.name, a.email) }
    }

    private suspend fun onlyAccount(): MailAccount =
        api.accounts().singleOrNull() ?: throw DoorError(DoorError.BAD_REQUEST, "Say which account to send from. mail_accounts lists them.")

    /** The names there are aren't told here, as reading them may need a yes. */
    private fun <T> one(said: String, all: List<T>, what: String, lister: String, names: (T) -> List<String>): T {
        val found = all.filter { names(it).any { name -> name.equals(said.trim(), ignoreCase = true) } }
        return found.singleOrNull() ?: throw DoorError(DoorError.NOT_FOUND, "${if (found.isEmpty()) "No" else "More than one"} $what fits that name. Take the id from $lister.")
    }

    private companion object {
        const val MAX_FOUND = 20
    }
}
