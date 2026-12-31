package io.github.abnormisdictum.maildaemon

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.pm.PackageManager
import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import io.github.abnormisdictum.maildaemon.door.AskToRead
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorNews
import io.github.abnormisdictum.maildaemon.door.LauncherDoor
import io.github.abnormisdictum.maildaemon.door.LauncherLine
import io.github.abnormisdictum.maildaemon.door.Listening
import io.github.abnormisdictum.maildaemon.door.McpDoor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** The whole way from the launcher's message to the mail server and back, with the app's own question in between. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 36], application = MailDaemonApp::class)
class PermissionTest {
    private val app = RuntimeEnvironment.getApplication() as MailDaemonApp
    private val server = MockWebServer()
    private val changes = CopyOnWriteArrayList<String>()
    private var subject = "Invoice 12"
    private var accounts = """{"id":"a1","name":"Work","email":"work@x.test"}"""
    private val delete = """{"id":"m1"}"""

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = answer(request, request.url.encodedPath.removePrefix("/api/v1"))
        }
        server.start()
        app.store.serverUrl = "http://127.0.0.1:${server.port}"
        app.store.allowHttp = true
        app.store.session = "s1"
        DoorAbility.entries.forEach { app.doorSwitches.set(it, true) }
    }

    @After
    fun stop() = server.close()

    private fun answer(request: RecordedRequest, path: String): MockResponse {
        if (request.method != "GET") changes += "${request.method} $path?${request.url.encodedQuery.orEmpty()} ${request.body?.utf8().orEmpty()}"
        val mail = """"id":"m1","account_id":"a1","subject":"$subject","from_name":"Lena Berg","from_address":"lena@x.test","date":"2026-12-07T10:00:00Z""""
        val body = when {
            path == "/mail/accounts" -> "[$accounts]"
            path == "/mail/mailboxes" -> """[{"id":"b1","account_id":"a1","name":"INBOX","role":"inbox"},{"id":"b3","account_id":"a1","name":"Archive"},{"id":"b4","account_id":"a2","name":"Bills"}]"""
            path == "/mail/messages" -> """{"messages":[{$mail,"snippet":"Your login code is 481516"}]}"""
            path == "/mail/messages/m1" -> """{$mail,"message_id":"<1@x>","text_body":"Please pay.","addresses":[{"field":"reply-to","address":"office@x.test"}]}"""
            path == "/mail/messages/m5" -> """{"id":"m5","subject":"Your login code","text_body":"481516","view":{"format":"html"}}"""
            path == "/mail/messages/bulk" -> """{"done":1}"""
            path == "/mail/send" -> "{}"
            else -> return MockResponse.Builder().code(404).body("""{"status":404,"title":"Not found"}""").build()
        }
        return MockResponse.Builder().code(200).setHeader("Content-Type", "application/json").body(body).build()
    }

    // What the launcher sends.

    private suspend fun send(tool: String, values: String, answers: JsonObject? = null, chat: String = "", canAsk: Boolean = true, once: String = ""): JsonObject {
        val meta = mapOf(
            "io.modelcontextprotocol/protocolVersion" to "2026-07-28",
            "io.modelcontextprotocol/clientCapabilities" to if (canAsk) mapOf("elicitation" to mapOf("form" to emptyMap<String, Any>())) else emptyMap(),
            "io.github.abnormisdictum/chat" to chat, "io.github.abnormisdictum/requestId" to once,
        )
        val params = jsonOf("name" to tool, "arguments" to Json.parseToJsonElement(values), "_meta" to meta) + if (answers == null) emptyMap() else mapOf("inputResponses" to answers)
        val message = jsonOf("jsonrpc" to "2.0", "id" to 1, "method" to "tools/call", "params" to params).toString()
        return Json.parseToJsonElement(McpDoor("1", app.doorSwitches.on, { null }, {}, app.doorDesk::answer).answer(message).message!!).jsonObject
    }

    private fun ask(tool: String, values: String, answers: JsonObject? = null, chat: String = "", canAsk: Boolean = true, once: String = "") =
        runBlocking(Dispatchers.IO) { send(tool, values, answers, chat, canAsk, once) }

    private fun answer(code: String, action: String = "accept") = jsonOf(code to mapOf("action" to action, "content" to emptyMap<String, Any>()))
    private fun JsonObject.result() = checkNotNull(this["result"]) { "$this" }.jsonObject
    private fun JsonObject.isQuestion() = result().str("resultType") == "input_required"
    private fun JsonObject.code() = checkNotNull(result()["inputRequests"]) { "$this" }.jsonObject.keys.single()
    private fun JsonObject.question() = result().getValue("inputRequests").jsonObject.values.single().jsonObject.getValue("params").jsonObject.str("message")
    private fun JsonObject.why() = result()["_meta"]!!.jsonObject.str("io.github.abnormisdictum/error")
    private fun JsonObject.text() = result().getValue("content").jsonArray.first().jsonObject.str("text")
    private fun yes(tool: String, values: String) = ask(tool, values, answer(ask(tool, values).code()))

    // Changing something.

    @Test
    fun nothingIsDoneBeforeTheYesAndItIsDoneOnceAfterIt() {
        val asked = ask("delete_mail", delete)
        assertTrue(asked.question(), asked.question().startsWith("Delete the mail “Invoice 12” from “Lena Berg”, only in MailDaemon?\nAddress: lena@x.test\nDate: "))
        assertTrue(changes.isEmpty())
        val code = asked.code()
        assertEquals("The mail is deleted.", ask("delete_mail", delete, answer(code)).text())
        val again = ask("delete_mail", delete, answer(code))
        assertEquals("expired" to "That yes is no longer valid. Nothing was done now. Tell the user.", again.why() to again.text())
        assertEquals(listOf("DELETE /mail/messages/m1?from=maildaemon "), changes)
        val short = code.take(8)
        assertEquals(
            listOf("Asked you, $short", "Delete a mail: “Invoice 12” from “Lena Berg”", "Delete a mail"), app.diary.read().map { it.what },
        )
        assertEquals(listOf("You said yes, $short. Done.", "The code $short isn’t valid any more. Nothing was done."), app.diary.read().drop(1).map { it.result })
    }

    @Test
    fun noAndNoAnswerDoNothingAndUseUpTheCode() {
        for ((action, why) in mapOf("decline" to "declined", "cancel" to "no_answer", "yes" to "no_answer")) {
            val code = ask("delete_mail", delete).code()
            assertEquals(why, ask("delete_mail", delete, answer(code, action)).why())
            assertEquals("expired", ask("delete_mail", delete, answer(code)).why())
        }
        assertTrue(changes.isEmpty())
    }

    @Test
    fun aYesIsForThatActionAlone() {
        val code = ask("delete_mail", delete).code()
        assertEquals("expired", ask("delete_mail", """{"id":"m1","everywhere":"yes"}""", answer(code)).why())
        assertEquals("expired", ask("delete_mail", delete, answer(code)).why())
        val other = ask("delete_mail", delete).code()
        subject = "Something else"
        assertEquals("changed", ask("delete_mail", delete, answer(other)).why())
        assertTrue(changes.isEmpty())
    }

    @Test
    fun twoAnswersAtOnceDoItOnce() {
        val code = ask("delete_mail", delete).code()
        val all = runBlocking(Dispatchers.IO) { List(4) { async { send("delete_mail", delete, answer(code)).why() } }.awaitAll() }
        assertEquals(listOf("", "expired", "expired", "expired"), all.sorted())
        assertEquals(1, changes.size)
    }

    @Test
    fun aMailIsShownAsItWillBeSent() {
        val short = ask("send_mail", """{"to":"sam@x.test","bcc":"boss@x.test","subject":"Late","message":"I am late."}""")
        assertEquals(
            "Send a mail with the subject “Late”, to sam@x.test, with a hidden copy to boss@x.test, saying “I am late.”?\nFrom: Work work@x.test\nTo: sam@x.test\nBcc: boss@x.test\nSubject: Late",
            short.question(),
        )
        val long = ask("send_mail", """{"to":"a@x.test,b@x.test,c@x.test,d@x.test","subject":"Hi”?","message":"One\nTwo “three”"}""").question()
        assertEquals("Send a mail with the subject “Hi'?”, to the 4 people below, with the message below?", long.lines().first())
        assertTrue(long, long.endsWith("To: a@x.test, b@x.test, c@x.test, d@x.test\nSubject: Hi”?\nMessage:\n“One\nTwo 'three'”"))
        assertTrue(changes.isEmpty())
        yes("send_mail", """{"to":"sam@x.test","subject":"Late","message":"I am late."}""")
        assertTrue("$changes", changes.single().contains(""""account_id":"a1","to":"sam@x.test""""))
    }

    @Test
    fun aReplyGoesWhereTheMailWantsItAndSaysSo() {
        val values = """{"id":"m1","message":"Paid."}"""
        assertEquals("Reply to the mail “Invoice 12” from “Lena Berg”, to office@x.test, saying “Paid.”?", ask("reply_to_mail", values).question().lines().first())
        assertEquals("The mail is sent.", yes("reply_to_mail", values).text())
        for (part in listOf(""""to":"office@x.test"""", """"subject":"Re: Invoice 12"""", """"in_reply_to":"<1@x>"""")) assertTrue("$changes", changes.single().contains(part))
    }

    @Test
    fun aMailIsMovedToAFolderOfItsOwnAccount() {
        assertEquals("Move the mail “Invoice 12” from “Lena Berg” to the folder “Archive”?", ask("move_mail", """{"id":"m1","folder":"archive"}""").question().lines().first())
        yes("move_mail", """{"id":"m1","folder":"archive"}""")
        assertTrue("$changes", changes.single().contains(""""mailbox_id":"b3""""))
        val other = ask("move_mail", """{"id":"m1","folder":"Bills"}""")
        assertEquals("not_found", other.why())
        assertFalse("other folders are not told", other.text().contains("Archive"))
    }

    @Test
    fun theUserIsNotAskedAboutWhatCannotWork() {
        assertEquals("not_found", ask("delete_mail", """{"id":"m9"}""").why())
        assertEquals("bad_request", ask("delete_mail", """{"id":"m1","sure":"yes"}""").why())
        assertEquals("bad_request", ask("send_mail", """{"to":"Sam","subject":"","message":"x"}""").why())
        accounts += """,{"id":"a2","name":"Home","email":"home@x.test"}"""
        val which = ask("send_mail", """{"to":"sam@x.test","subject":"","message":"x"}""")
        assertEquals("bad_request", which.why())
        assertFalse(which.text().contains("Home"))
        assertTrue(ask("send_mail", """{"to":"sam@x.test","subject":"","message":"x","account":"home"}""").question().contains("From: Home home@x.test"))
    }

    // Switched off.

    @Test
    fun whatIsSwitchedOffIsDeniedBeforeAnythingElseIsSaid() {
        app.doorSwitches.set(DoorAbility.Delete, false)
        val denied = ask("delete_mail", """{"wrong":1}""")
        assertEquals("off" to "Access denied. The user has switched off “Delete a mail” in MailDaemon. Do not try again or look for another way. Tell the user.", denied.why() to denied.text())
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(true)
        assertEquals("off", ask("delete_mail", delete).why())
        assertEquals("locked", ask("read_mail", """{"wrong":1}""").why())
    }

    @Test
    fun aYesDoesNotHelpWhenItWasSwitchedOffMeanwhile() {
        val code = ask("delete_mail", delete).code()
        app.doorSwitches.forAi = false
        assertEquals("off", ask("delete_mail", delete, answer(code)).why())
        assertEquals("the switches keep their positions", DoorAbility.entries.toSet(), app.doorSwitches.chosen)
        assertTrue(changes.isEmpty())
    }

    // Reading.

    private fun search(chat: String, answers: JsonObject? = null) = ask("search_mail", """{"words":"invoice"}""", answers, chat)

    @Test
    fun oneYesToReadingIsForOneChat() {
        val asked = search("a")
        assertEquals("Let the assistant read your mail, accounts and folders in this chat?", asked.question())
        assertEquals("declined", search("a", answer(asked.code(), "decline")).why())
        assertTrue(search("a", answer(search("a").code())).toString().contains("Invoice 12"))
        assertFalse(search("a").isQuestion() || ask("read_mail", delete, chat = "a").isQuestion())
        assertTrue(search("b").isQuestion())
        assertEquals("Let the assistant search your mail for “invoice”?", search("").question())
        assertTrue("changing still needs a yes", ask("delete_mail", delete, chat = "a").isQuestion())
    }

    @Test
    fun theUserCanBeAskedEveryTimeOrNever() {
        app.doorSwitches.askToRead = AskToRead.EachTime
        repeat(2) { assertEquals("", search("a", answer(search("a").code())).why()) }
        app.doorSwitches.askToRead = AskToRead.Never
        assertFalse(search("a").isQuestion())
        assertTrue(ask("delete_mail", delete, chat = "a").isQuestion())
    }

    @Test
    fun loginCodesStayHere() {
        app.doorSwitches.askToRead = AskToRead.Never
        val found = search("a").toString()
        assertTrue(found, found.contains("[code hidden]") && !found.contains("481516"))
        assertEquals("failed", ask("see_mail", """{"id":"m5"}""").why())
    }

    // Launchers from before.

    @Test
    fun aLauncherThatAskedTheUserItselfGetsItDoneOnce() {
        repeat(2) { assertEquals("", ask("delete", delete, canAsk = false, once = "u1").why()) }
        assertEquals(1, changes.size)
        assertFalse(ask("search", "{}", canAsk = false).isQuestion())
        assertEquals("-32021", ask("delete", delete, canAsk = false).getValue("error").jsonObject.str("code"))
        assertTrue("an old name is no way around the question", ask("delete", delete, once = "u2").isQuestion())
        assertEquals(1, changes.size)
        assertEquals("After your yes: Done.", app.diary.read().first().result)
    }

    // News of changed settings.

    private fun soon(what: String, isSo: () -> Boolean) {
        repeat(100) { if (isSo()) return else Thread.sleep(50) }
        throw AssertionError(what)
    }

    @Test
    fun eachChangeOfTheToolsIsToldOnceAndTheDoorFollows() {
        val told = CopyOnWriteArrayList<String>()
        val line = LauncherLine(app)
        fun door() = app.packageManager.getComponentEnabledSetting(ComponentName(app, LauncherDoor::class.java))
        var on = setOf(DoorAbility.Read)
        val news = DoorNews(app, CoroutineScope(Dispatchers.IO), { on }, line) { told += it }
        soon("the app has settled") { door() == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        news.settled()
        Thread.sleep(200)
        line.listening = Listening("\"launcher-news\"", ofTools = true)
        told.clear()
        news.settled()
        on = on + DoorAbility.Send
        news.settled()
        soon("one more") { told.size == 1 }
        assertEquals(McpDoor.toolsChanged(Listening("\"launcher-news\"", true)), told.single())
        on = emptySet()
        news.settled()
        soon("shut") { door() == PackageManager.COMPONENT_ENABLED_STATE_DISABLED }
        assertEquals("told before the door shuts", 2, told.size)
        assertEquals("it still listens", "\"launcher-news\"", LauncherLine(app).listening?.id)
        on = setOf(DoorAbility.Read)
        news.settled()
        soon("open again") { told.size == 3 && door() == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
    }
}
