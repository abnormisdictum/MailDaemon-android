package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorAnswer
import io.github.abnormisdictum.maildaemon.door.DoorError
import io.github.abnormisdictum.maildaemon.door.DoorRequest
import io.github.abnormisdictum.maildaemon.door.MailTool
import io.github.abnormisdictum.maildaemon.door.McpDoor
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The messages between the launcher and the app: MCP, version 2026-07-28, from app to app. */
class McpDoorTest {
    private val all = DoorAbility.entries.toSet()
    private val meta = """"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}"""
    private val yes = ""","io.github.abnormisdictum/requestId":"r1""""
    private val calls = mutableListOf<String>()

    private fun send(message: String, on: Set<DoorAbility> = all, work: suspend (String, DoorRequest) -> DoorAnswer = { _, _ -> DoorAnswer(jsonOf("state" to "done")) }): JsonObject {
        val answer = runBlocking { McpDoor("1.0", on) { tool, values, id -> calls += "$tool $id"; work(tool, values) }.answer(message) }
        assertTrue("${answer.message.length} characters", answer.message.length <= McpDoor.MAX_MESSAGE)
        return Json.parseToJsonElement(answer.message).jsonObject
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
        assertEquals("""{"tools":{}}""", answer.result()["capabilities"].toString())
        assertEquals("MailDaemon", answer.result().getValue("_meta").jsonObject.getValue("io.modelcontextprotocol/serverInfo").jsonObject.str("name"))
    }

    @Test
    fun onlyToolsSwitchedOnAreOffered() {
        assertEquals(listOf("accounts", "folders", "search", "read", "picture", "send", "move", "delete"), names(send(request("tools/list"))))
        assertEquals(listOf("accounts", "folders", "send"), names(send(request("tools/list"), setOf(DoorAbility.Send))))
        assertEquals(emptyList<String>(), names(send(request("tools/list"), emptySet())))
    }

    @Test
    fun aToolIsDescribedForTheLauncherOnly() {
        for (tool in send(request("tools/list")).result().getValue("tools").jsonArray.map { it.jsonObject }) {
            val name = tool.str("name")
            assertEquals(name, "launcher", tool.getValue("_meta").jsonObject.str("io.github.abnormisdictum/use"))
            assertTrue(name, tool.str("description").split(" ").size < 12)
            val input = tool.getValue("inputSchema").jsonObject
            assertEquals(name, "false", input.str("additionalProperties"))
            assertTrue(name, input.getValue("properties").jsonObject.keys.containsAll(input.getValue("required").jsonArray.map { it.toString().trim('"') }))
            val changes = name in setOf("send", "move", "delete")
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
        val answer = send(call("send", "{}")) { _, _ -> throw DoorError(DoorError.UNSURE, "Look in the Sent folder.") }
        assertEquals("unsure", answer.failure())
        assertTrue(answer.toString().contains("Look in the Sent folder."))
    }

    @Test
    fun aValueTheToolDoesNotHaveIsRefused() {
        assertEquals("bad_request", send(call("read", """{"id":"m1","password":"x"}""")).failure())
        assertTrue(calls.isEmpty())
    }

    @Test
    fun aChangeNeedsAnIdOfItsYes() {
        for (tool in MailTool.entries) {
            val answer = send(call(tool.key, "{}", more = "")) { _, _ -> throw DoorError(DoorError.FAILED, "") }
            assertEquals(tool.key, tool.readOnly, answer["error"] == null)
        }
        assertFalse(calls.any { it.startsWith("send") || it.startsWith("move") || it.startsWith("delete") })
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
        assertEquals("-32603", send(call("read", "{}")) { _, _ -> error("a fault") }.errorCode())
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
        val text = send(call("read", """{"id":"m1"}""")) { _, _ -> DoorAnswer(jsonOf("subject" to "Hello", "text" to "\"".repeat(70_000), "cut" to false)) }.result().getValue("structuredContent").jsonObject
        assertEquals("true", text.str("cut"))
        assertEquals("Hello", text.str("subject"))
        assertEquals(35_000, text.str("text").length)
        val list = send(call("folders", "{}")) { _, _ -> DoorAnswer(jsonOf("folders" to List(5000) { mapOf("id" to "folder-$it", "name" to "Name") })) }.result().getValue("structuredContent").jsonObject
        assertEquals("true", list.str("cut"))
        assertEquals("folder-0", list.getValue("folders").jsonArray.first().jsonObject.str("id"))
    }
}
