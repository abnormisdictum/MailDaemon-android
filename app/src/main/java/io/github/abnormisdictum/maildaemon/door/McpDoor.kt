package io.github.abnormisdictum.maildaemon.door

import android.os.ParcelFileDescriptor
import io.github.abnormisdictum.maildaemon.data.jsonOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The answer to one message: its text, or null when it needs none, and open files that travel beside it. */
class McpAnswer(val message: String?, val files: List<ParcelFileDescriptor> = emptyList())

/**
 * Answers messages in the format of MCP, handed from app to app on this
 * phone. It only reads and writes messages: [run] does the work of a tool, or
 * says what the user must be asked first. [listen] is told who wants to hear
 * when the tools change; null is nobody any more.
 */
class McpDoor(
    private val appVersion: String,
    private val on: Set<DoorAbility>,
    private val listening: () -> Listening?,
    private val listen: (Listening?) -> Unit,
    private val run: suspend (Asked) -> Reply,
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
        if (request.isNotice) return heeded(request)
        request.checkVersion()
        return when (request.method) {
            "server/discover" -> McpAnswer(reply(asked, discovered))
            "tools/list" -> McpAnswer(reply(asked, listed()))
            "tools/call" -> called(asked, request)
            "subscriptions/listen" -> listened(asked, request)
            else -> throw McpError(McpError.UNKNOWN_METHOD, "MailDaemon does not know the request \"${request.method}\".")
        }
    }

    private val notKept = mapOf("ttlMs" to 0, "cacheScope" to "private")

    private val discovered = mapOf("supportedVersions" to listOf(McpRequest.VERSION), "capabilities" to mapOf("tools" to mapOf("listChanged" to true))) + notKept

    /** `asks` says that this app asks the user itself. */
    private fun listed() = mapOf("tools" to described(on), "_meta" to mapOf("$OURS/asks" to true)) + notKept

    private suspend fun called(asked: JsonElement, request: McpRequest): McpAnswer {
        val tool = MailTool.named(request.toolName) ?: throw McpError(McpError.BAD_PARAMS, "MailDaemon has no tool \"${request.toolName}\".")
        return when (val reply = run(Asked(tool, request.arguments, consent(tool, request), request.chat))) {
            is DoorAnswer -> McpAnswer(succeeded(asked, tool, reply), reply.pictures)
            is DoorError -> McpAnswer(reply(asked, failed(reply)))
            is Question -> McpAnswer(reply(asked, question(reply)).takeIf { it.length <= MAX_MESSAGE } ?: reply(asked, failed(DoorError(DoorError.BAD_REQUEST, "This is too long to ask the user about."))))
        }
    }

    /** A launcher that can't pass a question on has asked the user itself, and marks each yes. */
    private fun consent(tool: MailTool, request: McpRequest): Consent = when {
        request.canAsk -> request.answered ?: Consent.Missing
        tool.readOnly -> Consent.Given("")
        request.requestId.isNotEmpty() -> Consent.Given(request.requestId)
        else -> throw McpError(McpError.CANNOT_ASK, "${tool.key} needs the user's yes, so the client must support elicitation.", jsonOf("requiredCapabilities" to mapOf("elicitation" to mapOf("form" to emptyMap<String, Any>()))))
    }

    /** The code is the key of the question, and an empty form means that only yes or no is asked. */
    private fun question(q: Question): Map<String, Any> {
        val form = mapOf("mode" to "form", "message" to q.text, "requestedSchema" to mapOf("type" to "object", "properties" to emptyMap<String, Any>()))
        return mapOf("resultType" to "input_required", "inputRequests" to mapOf(q.code to mapOf("method" to "elicitation/create", "params" to form)))
    }

    /** Remembers that the launcher listens, and says for what. This takes the place of what it wanted before. */
    private fun listened(asked: JsonElement, request: McpRequest): McpAnswer {
        val now = Listening(McpRequest.id(asked).toString(), request.wantsTools)
        listen(now)
        return McpAnswer(notice(now, "subscriptions/acknowledged", "notifications" to mapOf("toolsListChanged" to now.ofTools)))
    }

    /** The launcher takes back that it listens. Nothing else it lets this app know matters here. */
    private fun heeded(request: McpRequest): McpAnswer {
        if (request.method == "notifications/cancelled" && request.takenBack == listening()?.id) listen(null)
        return McpAnswer(null)
    }

    private fun succeeded(asked: JsonElement, tool: MailTool, answer: DoorAnswer): String = Shorten.toFit(answer.words, MAX_MESSAGE) { words ->
        reply(asked, mapOf("content" to listOf(sentence(tool.say(words))) + answer.pictures.indices.map(::picture), "structuredContent" to words))
    }

    private fun failed(e: DoorError) =
        mapOf("isError" to true, "content" to listOf(sentence(e.message.orEmpty())), "_meta" to mapOf("$OURS/error" to e.code))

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
        private const val OURS = "io.github.abnormisdictum"

        private fun described(on: Set<DoorAbility>) = MailTool.entries.filter { it.isOn(on) }.map { it.described() }

        /** All the launcher can have done while [on], to be compared. */
        fun offer(on: Set<DoorAbility>): String = described(on).toString()

        /** The message that other tools can be had than before. */
        fun toolsChanged(to: Listening): String = notice(to, "tools/list_changed")

        private fun notice(to: Listening, what: String, vararg params: Pair<String, Any?>): String {
            val meta = mapOf("io.modelcontextprotocol/subscriptionId" to Json.parseToJsonElement(to.id))
            return jsonOf("jsonrpc" to "2.0", "method" to "notifications/$what", "params" to mapOf("_meta" to meta, *params)).toString()
        }
    }
}
