package com.neurasamu.build.neura_dub.media.ai

import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiQuotaSnapshot
import com.neurasamu.build.neura_dub.model.McpToolCall
import com.neurasamu.build.neura_dub.model.McpToolImageAttachment
import com.neurasamu.build.neura_dub.model.McpToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class AgentConversationTurn(
    val role: String, // "user" | "assistant" | "tool"
    val text: String = "",
    val toolCalls: List<McpToolCall> = emptyList(),
    val toolCallId: String = "",
    val toolName: String = "",
    val images: List<McpToolImageAttachment> = emptyList()
)

data class AiChatTurnResponse(
    val success: Boolean,
    val assistantText: String = "",
    val toolCalls: List<McpToolCall> = emptyList(),
    val httpStatus: Int = 0,
    val errorKind: AiErrorKind = AiErrorKind.NONE,
    val errorMessage: String = "",
    val quota: AiQuotaSnapshot? = null,
    val latencyMs: Long = 0L
)

fun interface AiHttpPostTransport {
    fun post(url: String, headers: Map<String, String>, bodyJson: String): AiProviderClient.HttpRawResponse
}

/**
 * Build 21: Real Multi-Provider Tool-Calling & Vision HTTP Client.
 * Executes live POST requests to OpenAI-Compatible, Gemini Native, and Anthropic Native APIs.
 */
object AiChatCompletionClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    val defaultTransport: AiHttpPostTransport = AiHttpPostTransport { urlStr, headers, bodyJson ->
        val t0 = System.currentTimeMillis()
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyJson)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""
            val hdrs = LinkedHashMap<String, String>()
            conn.headerFields.forEach { (k, vals) ->
                if (!k.isNullOrBlank() && !vals.isNullOrEmpty()) {
                    hdrs[k.lowercase(Locale.US)] = vals.joinToString(", ")
                }
            }
            AiProviderClient.HttpRawResponse(
                statusCode = code,
                body = body,
                headers = hdrs,
                latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            )
        } finally {
            conn.disconnect()
        }
    }

    fun buildChatEndpointUrl(baseUrl: String, providerType: AiProviderType, modelId: String): String {
        val norm = AiProviderClient.normalizeBaseUrl(baseUrl, providerType)
        val lower = norm.lowercase(Locale.US)
        val cleanModel = modelId.trim().removePrefix("models/")
        return when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                if (lower.endsWith("/chat/completions")) norm
                else norm.removeSuffix("/models") + "/chat/completions"
            }
            AiProviderType.GEMINI_NATIVE -> {
                val base = when {
                    lower.endsWith("/v1beta") || lower.endsWith("/v1") -> norm
                    else -> "$norm/v1beta"
                }
                "$base/models/$cleanModel:generateContent"
            }
            AiProviderType.ANTHROPIC_NATIVE -> {
                val base = if (lower.endsWith("/v1")) norm else "$norm/v1"
                "$base/messages"
            }
        }
    }

    suspend fun sendChatTurn(
        providerType: AiProviderType,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<AgentConversationTurn>,
        tools: List<McpToolSpec> = McpToolRegistry.ALL_TOOLS,
        allowVisionImages: Boolean = true,
        transport: AiHttpPostTransport = defaultTransport
    ): AiChatTurnResponse = withContext(Dispatchers.IO) {
        val isLocal = AiProviderClient.isLocalOrPrivateEndpoint(baseUrl)
        if ((apiKey.isBlank() && !isLocal) || modelId.isBlank()) {
            return@withContext AiChatTurnResponse(
                success = false,
                errorKind = AiErrorKind.MISSING_KEY_OR_URL,
                errorMessage = "Configure API settings and select a live model first."
            )
        }

        val endpointUrl = buildChatEndpointUrl(baseUrl, providerType, modelId)
        val headers = AiProviderClient.buildAuthHeaders(providerType, apiKey.trim(), baseUrl)
        val payload = when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> buildOpenAiRequestBody(modelId, systemPrompt, history, tools, allowVisionImages)
            AiProviderType.GEMINI_NATIVE -> buildGeminiRequestBody(systemPrompt, history, tools, allowVisionImages)
            AiProviderType.ANTHROPIC_NATIVE -> buildAnthropicRequestBody(modelId, systemPrompt, history, tools, allowVisionImages)
        }

        var resp = try {
            transport.post(endpointUrl, headers, payload)
        } catch (t: Throwable) {
            return@withContext AiChatTurnResponse(
                success = false,
                errorKind = AiErrorKind.NETWORK_ERROR,
                errorMessage = "Network error: ${t.message?.take(120) ?: t.javaClass.simpleName}"
            )
        }
        if (resp.statusCode == 404 && providerType == AiProviderType.OPENAI_COMPATIBLE && !endpointUrl.lowercase(Locale.US).contains("/v1/")) {
            val norm = AiProviderClient.normalizeBaseUrl(baseUrl, providerType).removeSuffix("/models")
            val altUrl = "$norm/v1/chat/completions"
            val altResp = runCatching { transport.post(altUrl, headers, payload) }.getOrNull()
            if (altResp != null && altResp.statusCode != 404) {
                resp = altResp
            }
        }

        val quota = AiProviderClient.extractQuotaFromHeaders(resp.headers, providerType.displayLabel)
        if (resp.statusCode !in 200..299) {
            val (kind, msg, errQuota) = AiProviderClient.classifyHttpFailure(resp.statusCode, resp.body, resp.headers)
            return@withContext AiChatTurnResponse(
                success = false,
                httpStatus = resp.statusCode,
                errorKind = kind,
                errorMessage = msg,
                quota = errQuota ?: quota,
                latencyMs = resp.latencyMs
            )
        }

        try {
            val parsed = when (providerType) {
                AiProviderType.OPENAI_COMPATIBLE -> parseOpenAiResponse(resp.body)
                AiProviderType.GEMINI_NATIVE -> parseGeminiResponse(resp.body)
                AiProviderType.ANTHROPIC_NATIVE -> parseAnthropicResponse(resp.body)
            }
            parsed.copy(
                httpStatus = resp.statusCode,
                quota = quota,
                latencyMs = resp.latencyMs
            )
        } catch (t: Throwable) {
            AiChatTurnResponse(
                success = false,
                httpStatus = resp.statusCode,
                errorKind = AiErrorKind.PARSE_ERROR,
                errorMessage = "Failed to parse model response: ${t.message?.take(100) ?: "parse error"}",
                quota = quota,
                latencyMs = resp.latencyMs
            )
        }
    }

    // ------------------------------------------------------------------
    // REQUEST BUILDERS (Pure Kotlin, Unit-Testable)
    // ------------------------------------------------------------------

    fun buildOpenAiRequestBody(
        modelId: String,
        systemPrompt: String,
        history: List<AgentConversationTurn>,
        tools: List<McpToolSpec>,
        allowVisionImages: Boolean
    ): String {
        val obj = buildJsonObject {
            put("model", modelId)
            put("temperature", 0.25)
            put("messages", buildJsonArray {
                if (systemPrompt.isNotBlank()) {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                }
                for (turn in history) {
                    when (turn.role) {
                        "user" -> {
                            add(buildJsonObject {
                                put("role", "user")
                                if (allowVisionImages && turn.images.isNotEmpty()) {
                                    put("content", buildJsonArray {
                                        if (turn.text.isNotBlank()) {
                                            add(buildJsonObject {
                                                put("type", "text")
                                                put("text", turn.text)
                                            })
                                        }
                                        for (img in turn.images) {
                                            add(buildJsonObject {
                                                put("type", "image_url")
                                                put("image_url", buildJsonObject {
                                                    put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                                })
                                            })
                                        }
                                    })
                                } else {
                                    put("content", turn.text)
                                }
                            })
                        }
                        "assistant" -> {
                            add(buildJsonObject {
                                put("role", "assistant")
                                if (turn.text.isNotBlank()) put("content", turn.text)
                                if (turn.toolCalls.isNotEmpty()) {
                                    put("tool_calls", buildJsonArray {
                                        for (tc in turn.toolCalls) {
                                            add(buildJsonObject {
                                                put("id", tc.id)
                                                put("type", "function")
                                                put("function", buildJsonObject {
                                                    put("name", tc.name)
                                                    put("arguments", tc.argumentsJson.ifBlank { "{}" })
                                                })
                                            })
                                        }
                                    })
                                }
                            })
                        }
                        "tool" -> {
                            add(buildJsonObject {
                                put("role", "tool")
                                put("tool_call_id", turn.toolCallId)
                                put("name", turn.toolName)
                                put("content", turn.text)
                            })
                            // OpenAI Chat Completions tool messages are text-only; attach vision image via follow-up user message
                            if (allowVisionImages && turn.images.isNotEmpty()) {
                                add(buildJsonObject {
                                    put("role", "user")
                                    put("content", buildJsonArray {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", "Visual output from ${turn.toolName}: ${turn.images.joinToString("; ") { it.caption }}")
                                        })
                                        for (img in turn.images) {
                                            add(buildJsonObject {
                                                put("type", "image_url")
                                                put("image_url", buildJsonObject {
                                                    put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                                })
                                            })
                                        }
                                    })
                                })
                            }
                        }
                    }
                }
            })
            if (tools.isNotEmpty()) {
                put("tools", McpToolRegistry.toOpenAiToolsJson(tools))
                put("tool_choice", "auto")
            }
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    fun buildGeminiRequestBody(
        systemPrompt: String,
        history: List<AgentConversationTurn>,
        tools: List<McpToolSpec>,
        allowVisionImages: Boolean
    ): String {
        val obj = buildJsonObject {
            if (systemPrompt.isNotBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", systemPrompt) })
                    })
                })
            }
            put("contents", buildJsonArray {
                for (turn in history) {
                    when (turn.role) {
                        "user" -> {
                            add(buildJsonObject {
                                put("role", "user")
                                put("parts", buildJsonArray {
                                    if (turn.text.isNotBlank()) {
                                        add(buildJsonObject { put("text", turn.text) })
                                    }
                                    if (allowVisionImages) {
                                        for (img in turn.images) {
                                            add(buildJsonObject {
                                                put("inlineData", buildJsonObject {
                                                    put("mimeType", img.mimeType)
                                                    put("data", img.base64Data)
                                                })
                                            })
                                        }
                                    }
                                })
                            })
                        }
                        "assistant" -> {
                            add(buildJsonObject {
                                put("role", "model")
                                put("parts", buildJsonArray {
                                    if (turn.text.isNotBlank()) {
                                        add(buildJsonObject { put("text", turn.text) })
                                    }
                                    for (tc in turn.toolCalls) {
                                        val argsObj = runCatching {
                                            json.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }) as? JsonObject
                                        }.getOrNull() ?: buildJsonObject {}
                                        add(buildJsonObject {
                                            put("functionCall", buildJsonObject {
                                                put("name", tc.name)
                                                put("args", argsObj)
                                            })
                                        })
                                    }
                                })
                            })
                        }
                        "tool" -> {
                            val respObj = runCatching {
                                json.parseToJsonElement(turn.text) as? JsonObject
                            }.getOrNull() ?: buildJsonObject { put("result", turn.text) }
                            add(buildJsonObject {
                                put("role", "user")
                                put("parts", buildJsonArray {
                                    add(buildJsonObject {
                                        put("functionResponse", buildJsonObject {
                                            put("name", turn.toolName)
                                            put("response", respObj)
                                        })
                                    })
                                    if (allowVisionImages) {
                                        for (img in turn.images) {
                                            add(buildJsonObject {
                                                put("inlineData", buildJsonObject {
                                                    put("mimeType", img.mimeType)
                                                    put("data", img.base64Data)
                                                })
                                            })
                                        }
                                    }
                                })
                            })
                        }
                    }
                }
            })
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", McpToolRegistry.toGeminiFunctionDeclarationsJson(tools))
                    })
                })
            }
            put("generationConfig", buildJsonObject {
                put("temperature", 0.25)
            })
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    fun buildAnthropicRequestBody(
        modelId: String,
        systemPrompt: String,
        history: List<AgentConversationTurn>,
        tools: List<McpToolSpec>,
        allowVisionImages: Boolean
    ): String {
        val obj = buildJsonObject {
            put("model", modelId)
            put("max_tokens", 2048)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put("messages", buildJsonArray {
                for (turn in history) {
                    when (turn.role) {
                        "user" -> {
                            add(buildJsonObject {
                                put("role", "user")
                                put("content", buildJsonArray {
                                    if (turn.text.isNotBlank()) {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", turn.text)
                                        })
                                    }
                                    if (allowVisionImages) {
                                        for (img in turn.images) {
                                            add(buildJsonObject {
                                                put("type", "image")
                                                put("source", buildJsonObject {
                                                    put("type", "base64")
                                                    put("media_type", img.mimeType)
                                                    put("data", img.base64Data)
                                                })
                                            })
                                        }
                                    }
                                })
                            })
                        }
                        "assistant" -> {
                            add(buildJsonObject {
                                put("role", "assistant")
                                put("content", buildJsonArray {
                                    if (turn.text.isNotBlank()) {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", turn.text)
                                        })
                                    }
                                    for (tc in turn.toolCalls) {
                                        val inputObj = runCatching {
                                            json.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }) as? JsonObject
                                        }.getOrNull() ?: buildJsonObject {}
                                        add(buildJsonObject {
                                            put("type", "tool_use")
                                            put("id", tc.id)
                                            put("name", tc.name)
                                            put("input", inputObj)
                                        })
                                    }
                                })
                            })
                        }
                        "tool" -> {
                            add(buildJsonObject {
                                put("role", "user")
                                put("content", buildJsonArray {
                                    add(buildJsonObject {
                                        put("type", "tool_result")
                                        put("tool_use_id", turn.toolCallId)
                                        put("content", buildJsonArray {
                                            add(buildJsonObject {
                                                put("type", "text")
                                                put("text", turn.text)
                                            })
                                            if (allowVisionImages) {
                                                for (img in turn.images) {
                                                    add(buildJsonObject {
                                                        put("type", "image")
                                                        put("source", buildJsonObject {
                                                            put("type", "base64")
                                                            put("media_type", img.mimeType)
                                                            put("data", img.base64Data)
                                                        })
                                                    })
                                                }
                                            }
                                        })
                                    })
                                })
                            })
                        }
                    }
                }
            })
            if (tools.isNotEmpty()) {
                put("tools", McpToolRegistry.toAnthropicToolsJson(tools))
            }
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    // ------------------------------------------------------------------
    // RESPONSE PARSERS (Pure Kotlin, Unit-Testable)
    // ------------------------------------------------------------------

    fun parseOpenAiResponse(body: String): AiChatTurnResponse {
        val root = json.parseToJsonElement(body) as JsonObject
        val choices = root["choices"] as? JsonArray ?: return AiChatTurnResponse(false, errorKind = AiErrorKind.PARSE_ERROR, errorMessage = "No choices in response")
        val first = choices.firstOrNull() as? JsonObject ?: return AiChatTurnResponse(false, errorKind = AiErrorKind.PARSE_ERROR, errorMessage = "Empty choices array")
        val msg = first["message"] as? JsonObject ?: return AiChatTurnResponse(false, errorKind = AiErrorKind.PARSE_ERROR, errorMessage = "Missing message object")

        val text = when (val c = msg["content"]) {
            is JsonPrimitive -> c.contentOrNull.orEmpty()
            is JsonArray -> c.mapNotNull { (it as? JsonObject)?.get("text")?.let { t -> (t as? JsonPrimitive)?.contentOrNull } }.joinToString("\n")
            else -> ""
        }
        val calls = mutableListOf<McpToolCall>()
        (msg["tool_calls"] as? JsonArray)?.forEachIndexed { idx, el ->
            val tc = el as? JsonObject ?: return@forEachIndexed
            val fn = tc["function"] as? JsonObject ?: return@forEachIndexed
            val id = (tc["id"] as? JsonPrimitive)?.contentOrNull?.ifBlank { "call_$idx" } ?: "call_$idx"
            val name = (fn["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val args = (fn["arguments"] as? JsonPrimitive)?.contentOrNull ?: "{}"
            if (name.isNotEmpty()) {
                calls += McpToolCall(id = id, name = name, argumentsJson = args)
            }
        }
        return AiChatTurnResponse(success = true, assistantText = text.trim(), toolCalls = calls)
    }

    fun parseGeminiResponse(body: String): AiChatTurnResponse {
        val root = json.parseToJsonElement(body) as JsonObject
        val candidates = root["candidates"] as? JsonArray ?: return AiChatTurnResponse(false, errorKind = AiErrorKind.PARSE_ERROR, errorMessage = "No candidates in Gemini response")
        val first = candidates.firstOrNull() as? JsonObject ?: return AiChatTurnResponse(false, errorKind = AiErrorKind.PARSE_ERROR, errorMessage = "Empty Gemini candidates")
        val content = first["content"] as? JsonObject
        val parts = content?.get("parts") as? JsonArray ?: return AiChatTurnResponse(true, assistantText = "")

        val textParts = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        parts.forEachIndexed { idx, el ->
            val p = el as? JsonObject ?: return@forEachIndexed
            (p["text"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { textParts += it }
            (p["functionCall"] as? JsonObject)?.let { fc ->
                val name = (fc["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val argsObj = fc["args"] as? JsonObject
                val argsStr = if (argsObj != null) json.encodeToString(JsonObject.serializer(), argsObj) else "{}"
                if (name.isNotEmpty()) {
                    calls += McpToolCall(id = "gem_call_$idx", name = name, argumentsJson = argsStr)
                }
            }
        }
        return AiChatTurnResponse(success = true, assistantText = textParts.joinToString("\n").trim(), toolCalls = calls)
    }

    fun parseAnthropicResponse(body: String): AiChatTurnResponse {
        val root = json.parseToJsonElement(body) as JsonObject
        val blocks = root["content"] as? JsonArray ?: return AiChatTurnResponse(false, errorKind = AiErrorKind.PARSE_ERROR, errorMessage = "Missing content blocks in Anthropic response")

        val textParts = mutableListOf<String>()
        val calls = mutableListOf<McpToolCall>()
        blocks.forEachIndexed { idx, el ->
            val blk = el as? JsonObject ?: return@forEachIndexed
            val type = (blk["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            when (type) {
                "text" -> (blk["text"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { textParts += it }
                "tool_use" -> {
                    val id = (blk["id"] as? JsonPrimitive)?.contentOrNull?.ifBlank { "anth_call_$idx" } ?: "anth_call_$idx"
                    val name = (blk["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val inputObj = blk["input"] as? JsonObject
                    val argsStr = if (inputObj != null) json.encodeToString(JsonObject.serializer(), inputObj) else "{}"
                    if (name.isNotEmpty()) {
                        calls += McpToolCall(id = id, name = name, argumentsJson = argsStr)
                    }
                }
            }
        }
        return AiChatTurnResponse(success = true, assistantText = textParts.joinToString("\n").trim(), toolCalls = calls)
    }
}
