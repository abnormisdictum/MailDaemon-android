package io.github.abnormisdictum.maildaemon.door

import io.github.abnormisdictum.maildaemon.data.jsonOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** A message that could not be understood: one of the error codes of JSON-RPC or MCP. */
class McpError(val code: Int, message: String, val data: JsonObject? = null) : Exception(message) {
    companion object {
        const val NOT_JSON = -32700
        const val NOT_A_REQUEST = -32600
        const val UNKNOWN_METHOD = -32601
        const val BAD_PARAMS = -32602
        const val FAULT = -32603
        const val OTHER_VERSION = -32022

        /** The client cannot pass a question on to the user. */
        const val CANNOT_ASK = -32021
    }
}

/** One request in the message format of MCP. */
class McpRequest(val method: String, private val params: JsonObject) {
    private val meta: JsonObject = params["_meta"] as? JsonObject ?: JsonObject(emptyMap())

    /** Marks one yes of the user, so that a repeated message changes nothing twice. */
    val requestId: String get() = text(meta, REQUEST_ID)

    /** Whether it only lets this app know something, and gets no answer. */
    val isNotice: Boolean get() = method.startsWith(NOTICE)

    /** Whether the launcher can pass a question on to the user. An empty elicitation means a form too. */
    val canAsk: Boolean
        get() = ((meta[CAPABILITIES] as? JsonObject)?.get("elicitation") as? JsonObject)?.let { it.isEmpty() || "form" in it } == true

    /** What the user answered to an earlier question, or null when this is not about one. */
    val answered: Consent.Answered?
        get() {
            val answers = params["inputResponses"] ?: return null
            val (code, answer) = (answers as? JsonObject)?.entries?.singleOrNull() ?: throw McpError(McpError.BAD_PARAMS, "There must be one answer in \"inputResponses\".")
            val said = when ((answer as? JsonObject)?.let { text(it, "action") }) {
                "accept" -> Said.Yes
                "decline" -> Said.No
                else -> Said.Nothing
            }
            return Consent.Answered(code, said)
        }

    /** Marks the chat a call comes from. */
    val chat: String get() = text(meta, "io.github.abnormisdictum/chat")

    /** Whether the launcher wants to hear when the tools change. */
    val wantsTools: Boolean
        get() {
            val wanted = params["notifications"] as? JsonObject ?: throw McpError(McpError.BAD_PARAMS, "\"notifications\" is missing.")
            return (wanted["toolsListChanged"] as? JsonPrimitive)?.booleanOrNull == true
        }

    /** The id of an earlier request that is taken back, as JSON. */
    val takenBack: String get() = params["requestId"]?.toString().orEmpty()

    val toolName: String get() = text(params, "name").ifEmpty { throw McpError(McpError.BAD_PARAMS, "The tool's name is missing.") }

    val arguments: JsonObject
        get() = when (val a = params["arguments"]) {
            null -> JsonObject(emptyMap())
            is JsonObject -> a
            else -> throw McpError(McpError.BAD_PARAMS, "\"arguments\" must be an object.")
        }

    fun checkVersion() {
        val asked = text(meta, "io.modelcontextprotocol/protocolVersion")
        if (asked.isEmpty() || meta[CAPABILITIES] !is JsonObject) {
            throw McpError(McpError.BAD_PARAMS, "The MCP version or the client's capabilities are missing in \"_meta\".")
        }
        if (asked != VERSION) {
            throw McpError(McpError.OTHER_VERSION, "Unsupported protocol version", jsonOf("supported" to listOf(VERSION), "requested" to asked))
        }
    }

    companion object {
        const val VERSION = "2026-07-28"
        private const val CAPABILITIES = "io.modelcontextprotocol/clientCapabilities"
        private const val NOTICE = "notifications/"
        const val REQUEST_ID = "io.github.abnormisdictum/requestId"

        fun json(message: String): JsonElement = try {
            Json.parseToJsonElement(message)
        } catch (e: SerializationException) {
            throw McpError(McpError.NOT_JSON, "The message is not JSON.")
        }

        /** The id to answer to, or null when the message has none. */
        fun id(message: JsonElement): JsonPrimitive? =
            ((message as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it !is JsonNull && (it.isString || it.content.toLongOrNull() != null) }

        fun of(message: JsonElement): McpRequest {
            val request = message as? JsonObject
            val params = request?.get("params") ?: JsonObject(emptyMap())
            if (request == null || text(request, "jsonrpc") != "2.0" || text(request, "method").isEmpty() || id(request) == null && !text(request, "method").startsWith(NOTICE) || params !is JsonObject) {
                throw McpError(McpError.NOT_A_REQUEST, "The message is not a request.")
            }
            return McpRequest(text(request, "method"), params)
        }

        private fun text(from: JsonObject, key: String): String = (from[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
    }
}
