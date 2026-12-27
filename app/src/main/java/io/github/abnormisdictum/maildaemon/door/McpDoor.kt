package io.github.abnormisdictum.maildaemon.door

import android.os.ParcelFileDescriptor
import io.github.abnormisdictum.maildaemon.data.jsonOf
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The answer to one message: its text, and open files that travel beside it. */
class McpAnswer(val message: String, val files: List<ParcelFileDescriptor> = emptyList())

/**
 * Answers messages in the format of MCP, handed from app to app on this
 * phone. It only reads and writes messages: [run] does the work of a tool.
 */
class McpDoor(
    private val appVersion: String,
    private val on: Set<DoorAbility>,
    private val run: suspend (tool: String, values: DoorRequest, requestId: String) -> DoorAnswer,
) {
    suspend fun answer(message: String): McpAnswer {
        var asked: JsonElement? = null
        return try {
            if (message.length > MAX_MESSAGE) throw McpError(McpError.NOT_A_REQUEST, "The message is too long.")
            asked = McpRequest.json(message)
            result(asked, McpRequest.of(asked))
        } catch (e: McpError) {
            error(asked, e)
        } catch (e: RuntimeException) {
            error(asked, McpError(McpError.FAULT, "MailDaemon had a fault."))
        }
    }

    private suspend fun result(asked: JsonElement, request: McpRequest): McpAnswer {
        request.checkVersion()
        return when (request.method) {
            "server/discover" -> McpAnswer(reply(asked, discovered))
            "tools/list" -> McpAnswer(reply(asked, listed()))
            "tools/call" -> called(asked, request)
            else -> throw McpError(McpError.UNKNOWN_METHOD, "MailDaemon does not know the request \"${request.method}\".")
        }
    }

    private val notKept = mapOf("ttlMs" to 0, "cacheScope" to "private")

    private val discovered = mapOf("supportedVersions" to listOf(McpRequest.VERSION), "capabilities" to mapOf("tools" to emptyMap<String, Any>())) + notKept

    private fun listed() = mapOf("tools" to MailTool.entries.filter { it.isOn(on) }.map { it.described() }) + notKept

    private suspend fun called(asked: JsonElement, request: McpRequest): McpAnswer {
        val tool = MailTool.named(request.toolName) ?: throw McpError(McpError.BAD_PARAMS, "MailDaemon has no tool \"${request.toolName}\".")
        if (!tool.readOnly && request.requestId.isEmpty()) throw McpError(McpError.BAD_PARAMS, "The request id is missing in \"_meta\".")
        return try {
            tool.check(request.arguments)
            val answer = run(tool.key, DoorRequest(request.arguments), request.requestId)
            McpAnswer(succeeded(asked, tool, answer), answer.pictures)
        } catch (e: DoorError) {
            McpAnswer(reply(asked, failed(e)))
        }
    }

    private fun succeeded(asked: JsonElement, tool: MailTool, answer: DoorAnswer): String = Shorten.toFit(answer.words, MAX_MESSAGE) { words ->
        reply(asked, mapOf("content" to listOf(sentence(tool.say(words))) + answer.pictures.indices.map(::picture), "structuredContent" to words))
    }

    private fun failed(e: DoorError) =
        mapOf("isError" to true, "content" to listOf(sentence(e.message.orEmpty())), "_meta" to mapOf("io.github.abnormisdictum/error" to e.code))

    private fun sentence(text: String) = mapOf("type" to "text", "text" to text)

    /** The pictures themselves are beside the message, in this order. */
    private fun picture(place: Int) = mapOf("type" to "resource_link", "uri" to "fd:$place", "name" to "mail-${place + 1}.jpg", "mimeType" to "image/jpeg")

    private fun reply(asked: JsonElement, result: Map<String, Any?>): String {
        val server = mapOf("io.modelcontextprotocol/serverInfo" to mapOf("name" to "MailDaemon", "version" to appVersion))
        val meta = server + (result["_meta"] as? Map<*, *>).orEmpty()
        return message(asked, "result" to mapOf("resultType" to "complete") + result + ("_meta" to meta))
    }

    private fun error(asked: JsonElement?, e: McpError): McpAnswer =
        McpAnswer(message(asked, "error" to mapOf("code" to e.code, "message" to e.message) + if (e.data != null) mapOf("data" to e.data) else emptyMap()))

    private fun message(asked: JsonElement?, body: Pair<String, Any?>): String {
        val id = asked?.let(McpRequest::id)
        val head: JsonObject = if (id != null) jsonOf("jsonrpc" to "2.0", "id" to id) else jsonOf("jsonrpc" to "2.0")
        return JsonObject(head + jsonOf(body)).toString()
    }

    companion object {
        /** Both ways: a call between apps holds under 1 MB, for all that are under way together. */
        const val MAX_MESSAGE = 100_000
    }
}
