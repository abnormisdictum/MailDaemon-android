package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import io.github.abnormisdictum.maildaemon.door.Asked
import io.github.abnormisdictum.maildaemon.door.Consent
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorAnswer
import io.github.abnormisdictum.maildaemon.door.DoorError
import io.github.abnormisdictum.maildaemon.door.Listening
import io.github.abnormisdictum.maildaemon.door.MailTool
import io.github.abnormisdictum.maildaemon.door.McpDoor
import io.github.abnormisdictum.maildaemon.door.Question
import io.github.abnormisdictum.maildaemon.door.Reply
import io.github.abnormisdictum.maildaemon.door.Said
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The messages between the launcher and the app: MCP, version 2026-07-28, from app to app. */
class McpDoorTest {
    private val all = DoorAbility.entries.toSet()
    private val meta = """"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}"""
    private val yes = ""","io.github.abnormisdictum/requestId":"r1""""
    private val calls = mutableListOf<String>()
    private var listening: Listening? = null

    private fun send(message: String, on: Set<DoorAbility> = all, work: suspend (Asked) -> Reply = { DoorAnswer(jsonOf("state" to "done")) }): JsonObject {
        val answer = checkNotNull(given(message, on, work))
        assertTrue("${answer.length} characters", answer.length <= McpDoor.MAX_MESSAGE)
        return Json.parseToJsonElement(answer).jsonObject
    }

    private fun given(message: String, on: Set<DoorAbility> = all, work: suspend (Asked) -> Reply = { DoorAnswer(jsonOf()) }): String? = runBlocking {
        McpDoor("1.0", on, { listening }, { listening = it }) { asked ->
            calls += "${asked.tool.key} ${(asked.consent as? Consent.Given)?.once ?: asked.consent}"
            work(asked)
        }.answer(message).message
    }

    private fun request(method: String, params: String = "", more: String = "") = """{"jsonrpc":"2.0","id":7,"method":"$method","params":{$params"_meta":{$meta$more}}}"""

    private fun call(tool: String, arguments: String, more: String = yes) = request("tools/call", """"name":"$tool","arguments":$arguments,""", more)

    private fun JsonObject.result() = getValue("result").jsonObject
    private fun JsonObject.errorCode() = getValue("error").jsonObject.str("code")
    private fun JsonObject.failure() = result().also { assertEquals("true", it.str("isError")) }.getValue("_meta").jsonObject.str("io.github.abnormisdictum/error")
    private fun names(answer: JsonObject) = answer.result().getValue("tools").jsonArray.map { it.jsonObject.str("name") }

    @Test
    fun theAppSaysWhatItSpeaks() {
        val answer = send(request("server/discover"))
        assertEquals("2.0", answer.str("jsonrpc"))
        assertEquals("7", answer.str("id"))
        assertEquals("complete", answer.result().str("resultType"))
        assertEquals("private", answer.result().str("cacheScope"))
        assertEquals("""["2026-07-28"]""", answer.result()["supportedVersions"].toString())
        assertEquals("""{"tools":{"listChanged":true}}""", answer.result()["capabilities"].toString())
        assertEquals("MailDaemon", answer.result().getValue("_meta").jsonObject.getValue("io.modelcontextprotocol/serverInfo").jsonObject.str("name"))
    }

    @Test
    fun onlyToolsSwitchedOnAreOffered() {
        assertEquals(
            listOf(
                "accounts", "folders", "search", "read", "picture", "send", "move", "delete",
                "mail_accounts", "mail_folders", "search_mail", "read_mail", "see_mail", "send_mail", "reply_to_mail", "move_mail", "delete_mail",
            ),
            names(send(request("tools/list"))),
        )
        assertEquals(listOf("accounts", "folders", "send", "mail_accounts", "mail_folders", "send_mail", "reply_to_mail"), names(send(request("tools/list"), setOf(DoorAbility.Send))))
        assertEquals(emptyList<String>(), names(send(request("tools/list"), emptySet())))
    }

    @Test
    fun aToolIsDescribed() {
        val old = setOf("accounts", "folders", "search", "read", "picture", "send", "move", "delete")
        assertEquals("true", send(request("tools/list")).result().getValue("_meta").jsonObject.str("io.github.abnormisdictum/asks"))
        for (tool in send(request("tools/list")).result().getValue("tools").jsonArray.map { it.jsonObject }) {
            val name = tool.str("name")
            assertEquals(name, if (name in old) "launcher" else "", tool.getValue("_meta").jsonObject.str("io.github.abnormisdictum/use"))
            assertTrue(name, tool.str("description").split(" ").size < 12)
            val input = tool.getValue("inputSchema").jsonObject
            assertEquals(name, "false", input.str("additionalProperties"))
            assertTrue(name, input.getValue("properties").jsonObject.keys.containsAll(input.getValue("required").jsonArray.map { it.toString().trim('"') }))
            val changes = listOf("send", "reply", "move", "delete").any(name::startsWith)
            assertEquals(name, (!changes).toString(), tool.getValue("annotations").jsonObject.str("readOnlyHint"))
        }
    }

    @Test
    fun anAnswerHasASentenceAndTheData() {
        val result = send(call("move", """{"id":"m1","folder":"b3"}""")).result()
        assertEquals("""[{"type":"text","text":"The mail is moved."}]""", result["content"].toString())
        assertEquals("""{"state":"done"}""", result["structuredContent"].toString())
        assertNull(result["isError"])
        assertEquals(listOf("move r1"), calls)
    }

    @Test
    fun aFailureIsASentenceAndACode() {
        val answer = send(call("send", "{}")) { DoorError(DoorError.UNSURE, "Look in the Sent folder.") }
        assertEquals("unsure", answer.failure())
        assertTrue(answer.toString().contains("Look in the Sent folder."))
    }

    @Test
    fun aChangeNeedsAYesOrALauncherThatCanAsk() {
        for (tool in MailTool.entries) {
            val answer = send(call(tool.key, "{}", more = "")) { DoorError(DoorError.FAILED, "") }
            assertEquals(tool.key, if (tool.readOnly) null else "-32021", (answer["error"] as? JsonObject)?.str("code"))
        }
        assertEquals(MailTool.entries.filter { it.readOnly }.map { "${it.key} " }, calls)
    }

    /** What a launcher sends that passes questions on. */
    private fun new(message: String) = message.replace(""""io.modelcontextprotocol/clientCapabilities":{}""", """"io.modelcontextprotocol/clientCapabilities":{"elicitation":{"form":{}}}""")

    @Test
    fun aQuestionGoesOutUnderItsCode() {
        val result = send(new(call("send_mail", "{}"))) { Question("c1", "Send it?") }.result()
        assertEquals("input_required", result.str("resultType"))
        assertEquals("""{"c1":{"method":"elicitation/create","params":{"mode":"form","message":"Send it?","requestedSchema":{"type":"object","properties":{}}}}}""", result["inputRequests"].toString())
        assertEquals("an old mark is no yes", listOf("send_mail ${Consent.Missing}"), calls)
        assertEquals("bad_request", send(new(call("send_mail", "{}"))) { Question("c1", "x".repeat(McpDoor.MAX_MESSAGE)) }.failure())
    }

    @Test
    fun theUsersAnswerComesBackUnderTheCode() {
        for ((action, said) in mapOf("accept" to Said.Yes, "decline" to Said.No, "cancel" to Said.Nothing, "sure" to Said.Nothing)) {
            send(new(request("tools/call", """"name":"send_mail","arguments":{},"inputResponses":{"c1":{"action":"$action","content":{}}},""")))
            assertEquals("send_mail ${Consent.Answered("c1", said)}", calls.last())
        }
        assertEquals("-32602", send(new(request("tools/call", """"name":"send_mail","arguments":{},"inputResponses":{},"""))).errorCode())
        send(new(call("send_mail", """{"inputResponses":{"c1":{"action":"accept"}}}""")))
        assertEquals("one among the values is no answer", "send_mail ${Consent.Missing}", calls.last())
    }

    @Test
    fun theLauncherSaysWhetherItListens() {
        val answer = send("""{"jsonrpc":"2.0","id":"launcher-news","method":"subscriptions/listen","params":{"_meta":{$meta},"notifications":{"toolsListChanged":true,"resourceSubscriptions":[]}}}""")
        assertEquals("notifications/subscriptions/acknowledged", answer.str("method"))
        assertEquals("""{"_meta":{"io.modelcontextprotocol/subscriptionId":"launcher-news"},"notifications":{"toolsListChanged":true}}""", answer["params"].toString())
        val now = checkNotNull(listening)
        assertEquals("""{"jsonrpc":"2.0","method":"notifications/tools/list_changed","params":{"_meta":{"io.modelcontextprotocol/subscriptionId":"launcher-news"}}}""", McpDoor.toolsChanged(now))
        assertNull(given("""{"jsonrpc":"2.0","method":"notifications/cancelled","params":{"requestId":"another"}}"""))
        assertEquals(now, listening)
        assertNull(given("""{"jsonrpc":"2.0","method":"notifications/cancelled","params":{"requestId":"launcher-news"}}"""))
        assertNull(listening)
        assertEquals("-32602", send(request("subscriptions/listen")).errorCode())
    }

    @Test
    fun brokenMessagesGetTheirCode() {
        assertEquals("-32700", send("{not json").errorCode())
        for (m in listOf("[]", "{}", """{"jsonrpc":"2.0","method":"tools/list"}""", """{"jsonrpc":"2.0","id":null,"method":"tools/list"}""", """{"jsonrpc":"2.0","id":1,"method":"tools/list","params":[]}""")) {
            assertEquals(m, "-32600", send(m).errorCode())
        }
        assertEquals("-32600", send(call("read", """{"id":"${"x".repeat(McpDoor.MAX_MESSAGE)}"}""")).errorCode())
        assertEquals("-32601", send(request("resources/list")).errorCode())
        assertEquals("-32602", send("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""").errorCode())
        assertEquals("-32602", send(call("forward", "{}")).errorCode())
        assertEquals("-32602", send(call("read", "[]")).errorCode())
        assertEquals("-32603", send(call("read", "{}")) { error("a fault") }.errorCode())
        assertTrue(calls.size == 1)
    }

    @Test
    fun anotherVersionLearnsWhichOneIsSpoken() {
        val answer = send(request("tools/list").replace("2026-07-28", "2025-11-25"))
        assertEquals("-32022", answer.errorCode())
        assertEquals("""{"supported":["2026-07-28"],"requested":"2025-11-25"}""", answer.getValue("error").jsonObject["data"].toString())
    }

    @Test
    fun aLongAnswerIsCutAndSaysSo() {
        // Quotes take two characters each in a message.
        val text = send(call("read", """{"id":"m1"}""")) { DoorAnswer(jsonOf("subject" to "Hello", "text" to "\"".repeat(70_000), "cut" to false)) }.result().getValue("structuredContent").jsonObject
        assertEquals("true", text.str("cut"))
        assertEquals("Hello", text.str("subject"))
        assertEquals(35_000, text.str("text").length)
        val list = send(call("folders", "{}")) { DoorAnswer(jsonOf("folders" to List(5000) { mapOf("id" to "folder-$it", "name" to "Name") })) }.result().getValue("structuredContent").jsonObject
        assertEquals("true", list.str("cut"))
        assertEquals("folder-0", list.getValue("folders").jsonArray.first().jsonObject.str("id"))
    }
}
