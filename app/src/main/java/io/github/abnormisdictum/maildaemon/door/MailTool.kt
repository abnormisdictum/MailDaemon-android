package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

private typealias Shape = Map<String, Any>

private fun text(about: String): Shape = mapOf("type" to "string", "description" to about)
private fun flag(about: String): Shape = mapOf("type" to "boolean", "description" to about)
private fun number(about: String): Shape = mapOf("type" to "integer", "description" to about)
private fun list(about: String, of: Shape = mapOf("type" to "string")): Shape = mapOf("type" to "array", "description" to about, "items" to of)
private fun thing(vararg fields: Pair<String, Shape>): Shape = mapOf("type" to "object", "properties" to mapOf(*fields), "required" to fields.map { it.first })

private val cut = "cut" to flag("something was left out for its length")

private val mail = arrayOf(
    "id" to text("the mail"), "account" to text("the account's id"), "from" to text("the sender's name, or empty"),
    "fromAddress" to text("the sender's address"), "subject" to text("the subject"),
    "at" to number("when it came, in milliseconds since 1970; 0 if not known"),
    "unread" to flag("not read yet"), "hasFiles" to flag("has attachments"),
)

private val state = thing("state" to text("done"))

private val yesOrNo = listOf("yes", "no")
private fun choice(about: String): Shape = mapOf("type" to "string", "description" to about, "enum" to yesOrNo)

/**
 * The tools the launcher is offered: how each is described, and the sentence
 * that goes with an answer. [DoorCommands] plans their work. The first eight
 * are for launchers that ask the user themselves ([forLauncher]); the others
 * are for the assistant.
 */
enum class MailTool(
    val key: String, val title: String, private val help: String, private val fields: Map<String, Shape>, private val needed: List<String>,
    private val answer: Shape?, private val ability: DoorAbility?, val readOnly: Boolean, private val overwrites: Boolean, val say: (JsonObject) -> String,
    private val forLauncher: Boolean = true,
) {
    Accounts(
        "accounts", "Mail accounts", "Lists the mail accounts.", emptyMap(), emptyList(),
        thing("accounts" to list("the accounts", thing("id" to text("the account"), "name" to text("its name"), "address" to text("its address")))),
        ability = null, readOnly = true, overwrites = false, { "Mail accounts: ${count(it, "accounts")}." },
    ),
    Folders(
        "folders", "Mail folders", "Lists the folders of one or all accounts.",
        mapOf("account" to text("account id, empty for all")), emptyList(),
        thing(
            "folders" to list(
                "the folders",
                thing("id" to text("the folder"), "account" to text("the account's id"), "name" to text("its name"), "role" to text("such as inbox or trash, or empty")),
            ),
        ),
        ability = null, readOnly = true, overwrites = false, { "Folders: ${count(it, "folders")}." },
    ),
    Search(
        "search", "Search mail", "Finds mails, the newest first.",
        mapOf(
            "account" to text("account id"), "folder" to text("folder id"), "words" to text("words in the mail"), "from" to text("the sender"),
            "unreadOnly" to flag("only unread mail"), "since" to text("first day, as 2026-12-27"), "until" to text("last day, as 2026-12-27"),
            "limit" to number("how many, 20 at most"),
        ),
        emptyList(), thing("mails" to list("the mails", thing(*mail, "start" to text("how it begins"))), "more" to flag("there are more")),
        DoorAbility.Read, readOnly = true, overwrites = false, { "Mails found: ${count(it, "mails")}${if (it.str("more") == "true") ", and there are more" else ""}." },
    ),
    Read(
        "read", "Read a mail", "Gives a mail's text.", mapOf("id" to text("id from search")), listOf("id"),
        thing(
            *mail, "to" to list("addresses"), "cc" to list("addresses"), "replyAddress" to text("where an answer goes"), "text" to text("the mail's text"), cut,
            "htmlOnly" to flag("has no plain text of its own, so picture shows it better"),
            "files" to list("the attachments", thing("name" to text("its name"), "size" to number("in bytes"))),
        ),
        DoorAbility.Read, readOnly = true, overwrites = false, { "Mail from ${it.str("from").ifEmpty { it.str("fromAddress") }}: ${it.str("subject")}" },
    ),
    Picture(
        "picture", "See a mail", "Draws a mail as pictures, from top to bottom.", mapOf("id" to text("id from search")), listOf("id"),
        thing("count" to number("how many pictures"), cut),
        DoorAbility.Pictures, readOnly = true, overwrites = false, { "Pictures of the mail: ${it.str("count")}." },
    ),
    Send(
        "send", "Send a mail", "Sends a mail.",
        mapOf(
            "account" to text("id of the account to send from"), "to" to list("addresses"), "cc" to list("addresses"), "bcc" to list("addresses"),
            "subject" to text("the subject"), "text" to text("the mail's text"), "replyTo" to text("id of the mail this answers"),
        ),
        listOf("account", "to", "subject", "text"), thing("state" to text("sent"), "note" to text("a warning, or empty")),
        DoorAbility.Send, readOnly = false, overwrites = false, { "The mail is sent. ${it.str("note")}".trim() },
    ),
    Move(
        "move", "Move a mail", "Moves a mail to another folder.", mapOf("id" to text("id from search"), "folder" to text("id from folders")), listOf("id", "folder"),
        state, DoorAbility.Move, readOnly = false, overwrites = false, { "The mail is moved." },
    ),
    Delete(
        "delete", "Delete a mail", "Deletes a mail.",
        mapOf("id" to text("id from search"), "alsoOnServer" to flag("on the mail server too, not only in MailDaemon")), listOf("id"),
        state, DoorAbility.Delete, readOnly = false, overwrites = true, { "The mail is deleted." },
    ),

    MailAccounts("mail_accounts", "See your mail accounts", "Lists the mail accounts.", emptyMap(), emptyList(), null, null, true, false, Accounts.say, false),
    MailFolders(
        "mail_folders", "See your mail folders", "Lists the mail folders.", mapOf("account" to text("id or address, only if named")), emptyList(),
        null, null, true, false, Folders.say, false,
    ),
    SearchMail(
        "search_mail", "Search your mail", "List or search mail, newest first. Then use read_mail.",
        mapOf(
            "words" to text("words in the mail"), "from" to text("the sender"), "account" to text("id or address, only if named"),
            "unread" to choice("yes for unread only"), "since" to text("first day, as 2026-12-27 or yesterday"),
        ),
        emptyList(), null, DoorAbility.Read, true, false, Search.say, false,
    ),
    ReadMail("read_mail", "Read a mail", "Read a whole mail.", mapOf("id" to text("id from search_mail")), listOf("id"), null, DoorAbility.Read, true, false, Read.say, false),
    SeeMail(
        "see_mail", "See pictures of a mail", "See how a mail looks, if read_mail says htmlOnly.", mapOf("id" to text("id from search_mail")), listOf("id"),
        null, DoorAbility.Pictures, true, false, Picture.say, false,
    ),
    SendMail(
        "send_mail", "Send a mail", "Send an email.",
        mapOf(
            "to" to text("email addresses, with commas"), "subject" to text("the subject"), "message" to text("exact words"),
            "cc" to text("email addresses"), "bcc" to text("email addresses"), "account" to text("to send from, only if named"),
        ),
        listOf("to", "subject", "message"), null, DoorAbility.Send, false, false, Send.say, false,
    ),
    ReplyToMail(
        "reply_to_mail", "Reply to a mail", "Reply to the sender of a mail.", mapOf("id" to text("id from search_mail"), "message" to text("exact words")),
        listOf("id", "message"), null, DoorAbility.Send, false, false, Send.say, false,
    ),
    MoveMail(
        "move_mail", "Move a mail", "Move a mail to a folder.", mapOf("id" to text("id from search_mail"), "folder" to text("name or id from mail_folders")),
        listOf("id", "folder"), null, DoorAbility.Move, false, false, Move.say, false,
    ),
    DeleteMail(
        "delete_mail", "Delete a mail", "Delete a mail.", mapOf("id" to text("id from search_mail"), "everywhere" to choice("yes to delete it on the server too")),
        listOf("id"), null, DoorAbility.Delete, false, true, Delete.say, false,
    ),
    ;

    /** Accounts and folders are needed by all abilities, so any switch will do. */
    fun isOn(on: Set<DoorAbility>): Boolean = if (ability == null) on.isNotEmpty() else ability in on

    /** Refuses values the tool does not have; [DoorRequest] checks the others. */
    fun check(values: JsonObject) {
        val unknown = values.keys - fields.keys
        if (unknown.isNotEmpty()) throw DoorError(DoorError.BAD_REQUEST, "\"${unknown.first()}\" is not a value of \"$key\".")
    }

    fun described(): JsonObject = JsonObject(
        jsonOf(
            "name" to key, "title" to title, "description" to help,
            "inputSchema" to mapOf("type" to "object", "properties" to fields, "required" to needed, "additionalProperties" to false),
            "annotations" to mapOf("readOnlyHint" to readOnly, "destructiveHint" to overwrites, "openWorldHint" to (ability == DoorAbility.Send)),
            "_meta" to mapOf("io.github.abnormisdictum/part" to "mail") + if (forLauncher) mapOf("io.github.abnormisdictum/use" to "launcher") else emptyMap(),
        ) + if (answer != null) jsonOf("outputSchema" to answer) else emptyMap(),
    )

    companion object {
        fun named(key: String): MailTool? = entries.firstOrNull { it.key == key }
    }
}

private fun count(words: JsonObject, key: String): Int = (words[key] as JsonArray).size
