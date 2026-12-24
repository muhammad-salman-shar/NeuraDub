package com.neurasamu.build.neura_dub.media.ai

import com.neurasamu.build.neura_dub.model.AiDiscoveryResult
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiQuotaSnapshot
import com.neurasamu.build.neura_dub.model.DiscoveredAiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Build 20: Real Multi-Provider HTTP Client, Live Model Discovery & Quota/Rate-Limit Engine.
 * Supports OpenAI-Compatible (OpenAI, OpenRouter, DeepSeek, Groq, Custom), Gemini Native, and Anthropic Native.
 * Zero simulation: every model list, credit balance, and error/quota state comes from live HTTP responses.
 */
object AiProviderClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val ANTHROPIC_VERSION = "2023-06-01"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    data class HttpRawResponse(
        val statusCode: Int,
        val body: String,
        val headers: Map<String, String>,
        val latencyMs: Long
    )

    // ------------------------------------------------------------------
    // 1. URL NORMALIZATION (Pure Kotlin, Unit-Testable)
    // ------------------------------------------------------------------

    fun normalizeBaseUrl(rawUrl: String, providerType: AiProviderType): String {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (cleaned.isEmpty()) {
            return when (providerType) {
                AiProviderType.OPENAI_COMPATIBLE -> "https://api.openai.com/v1"
                AiProviderType.GEMINI_NATIVE -> "https://generativelanguage.googleapis.com"
                AiProviderType.ANTHROPIC_NATIVE -> "https://api.anthropic.com"
            }
        }
        val withScheme = if (cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        ) cleaned else "https://$cleaned"
        return withScheme.trimEnd('/')
    }

    fun buildModelsEndpointUrl(baseUrl: String, providerType: AiProviderType): String {
        val norm = normalizeBaseUrl(baseUrl, providerType)
        val lower = norm.lowercase(Locale.US)
        return when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                if (lower.endsWith("/models")) norm else "$norm/models"
            }
            AiProviderType.GEMINI_NATIVE -> {
                when {
                    lower.endsWith("/models") -> "$norm?pageSize=100"
                    lower.endsWith("/v1beta") || lower.endsWith("/v1") -> "$norm/models?pageSize=100"
                    else -> "$norm/v1beta/models?pageSize=100"
                }
            }
            AiProviderType.ANTHROPIC_NATIVE -> {
                when {
                    lower.endsWith("/models") -> "$norm?limit=100"
                    lower.endsWith("/v1") -> "$norm/models?limit=100"
                    else -> "$norm/v1/models?limit=100"
                }
            }
        }
    }

    fun isOpenRouterUrl(baseUrl: String): Boolean =
        baseUrl.lowercase(Locale.US).contains("openrouter.ai")

    // ------------------------------------------------------------------
    // 2. LIVE DISCOVERY EXECUTION (Real Network Calls on Dispatchers.IO)
    // ------------------------------------------------------------------

    suspend fun discoverLiveModels(
        providerType: AiProviderType,
        baseUrl: String,
        apiKey: String
    ): AiDiscoveryResult = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val normBase = normalizeBaseUrl(baseUrl, providerType)
        if (key.isEmpty()) {
            return@withContext AiDiscoveryResult(
                success = false,
                errorKind = AiErrorKind.MISSING_KEY_OR_URL,
                message = "Enter your API key first."
            )
        }
        if (normBase.isEmpty()) {
            return@withContext AiDiscoveryResult(
                success = false,
                errorKind = AiErrorKind.MISSING_KEY_OR_URL,
                message = "Enter a valid API Base URL."
            )
        }

        val modelsUrl = buildModelsEndpointUrl(normBase, providerType)
        val reqHeaders = buildAuthHeaders(providerType, key, normBase)

        val resp = try {
            executeGet(modelsUrl, reqHeaders)
        } catch (t: Throwable) {
            return@withContext AiDiscoveryResult(
                success = false,
                errorKind = AiErrorKind.NETWORK_ERROR,
                message = "Network error: ${t.message?.take(120) ?: t.javaClass.simpleName}"
            )
        }

        if (resp.statusCode !in 200..299) {
            val (kind, msg, quota) = classifyHttpFailure(resp.statusCode, resp.body, resp.headers)
            return@withContext AiDiscoveryResult(
                success = false,
                httpStatus = resp.statusCode,
                errorKind = kind,
                message = msg,
                quota = quota,
                latencyMs = resp.latencyMs
            )
        }

        val parsedModels = try {
            when (providerType) {
                AiProviderType.OPENAI_COMPATIBLE -> parseOpenAiCompatibleModels(resp.body)
                AiProviderType.GEMINI_NATIVE -> parseGeminiNativeModels(resp.body)
                AiProviderType.ANTHROPIC_NATIVE -> parseAnthropicNativeModels(resp.body)
            }
        } catch (t: Throwable) {
            return@withContext AiDiscoveryResult(
                success = false,
                httpStatus = resp.statusCode,
                errorKind = AiErrorKind.PARSE_ERROR,
                message = "Invalid model catalog JSON from endpoint: ${t.message?.take(90) ?: "parse error"}",
                latencyMs = resp.latencyMs
            )
        }

        var quota = extractQuotaFromHeaders(resp.headers, providerType.displayLabel)

        // Real OpenRouter key credit & rate-limit probe (official /api/v1/key endpoint)
        if (providerType == AiProviderType.OPENAI_COMPATIBLE && isOpenRouterUrl(normBase)) {
            runCatching {
                val keyUrl = normBase.removeSuffix("/models") + "/key"
                val keyResp = executeGet(keyUrl, reqHeaders)
                if (keyResp.statusCode in 200..299) {
                    parseOpenRouterKeyQuota(keyResp.body)?.let { quota = it }
                } else if (keyResp.statusCode == 401 || keyResp.statusCode == 402) {
                    val (kErr, kMsg, kQuota) = classifyHttpFailure(keyResp.statusCode, keyResp.body, keyResp.headers)
                    return@withContext AiDiscoveryResult(
                        success = false,
                        httpStatus = keyResp.statusCode,
                        errorKind = kErr,
                        message = kMsg,
                        quota = kQuota,
                        latencyMs = resp.latencyMs + keyResp.latencyMs
                    )
                }
            }
        }

        if (parsedModels.isEmpty()) {
            return@withContext AiDiscoveryResult(
                success = false,
                httpStatus = resp.statusCode,
                errorKind = AiErrorKind.PARSE_ERROR,
                message = "Connected (${resp.statusCode}), but endpoint returned 0 compatible chat models.",
                quota = quota,
                latencyMs = resp.latencyMs
            )
        }

        val quotaExhausted = quota?.isQuotaExhausted == true
        val statusMsg = buildString {
            append("Connected · ${parsedModels.size} live model(s) · ${resp.latencyMs}ms")
            if (quotaExhausted) append(" · Credits/Quota exhausted")
        }

        AiDiscoveryResult(
            success = true,
            httpStatus = resp.statusCode,
            errorKind = if (quotaExhausted) AiErrorKind.INSUFFICIENT_CREDITS else AiErrorKind.NONE,
            message = statusMsg,
            models = parsedModels,
            quota = quota,
            latencyMs = resp.latencyMs
        )
    }

    fun buildAuthHeaders(providerType: AiProviderType, apiKey: String, baseUrl: String): Map<String, String> {
        val map = linkedMapOf(
            "Accept" to "application/json",
            "User-Agent" to "NeuraDub-Android-MCP/1.0"
        )
        when (providerType) {
            AiProviderType.OPENAI_COMPATIBLE -> {
                map["Authorization"] = "Bearer $apiKey"
                if (isOpenRouterUrl(baseUrl)) {
                    map["HTTP-Referer"] = "https://neurasamu.com"
                    map["X-Title"] = "NeuraDub AI Edit MCP"
                }
            }
            AiProviderType.GEMINI_NATIVE -> {
                map["x-goog-api-key"] = apiKey
            }
            AiProviderType.ANTHROPIC_NATIVE -> {
                map["x-api-key"] = apiKey
                map["anthropic-version"] = ANTHROPIC_VERSION
            }
        }
        return map
    }

    private fun executeGet(urlStr: String, headers: Map<String, String>): HttpRawResponse {
        val t0 = System.currentTimeMillis()
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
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
            HttpRawResponse(
                statusCode = code,
                body = body,
                headers = hdrs,
                latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            )
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------
    // 3. PURE-KOTLIN CATALOG PARSERS (Unit-Testable on JVM)
    // ------------------------------------------------------------------

    fun parseOpenAiCompatibleModels(body: String): List<DiscoveredAiModel> {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val data = (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray) ?: return emptyList()
        val out = ArrayList<DiscoveredAiModel>(data.size)

        for (el in data) {
            val obj = el as? JsonObject ?: continue
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (id.isEmpty()) continue
            if (isNonChatUtilityModel(id)) continue

            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.ifBlank { id } ?: id
            val ctxLen = (obj["context_length"] as? JsonPrimitive)?.intOrNull
                ?: (obj["top_provider"] as? JsonObject)?.get("context_length")?.let { (it as? JsonPrimitive)?.intOrNull }
                ?: 0

            val arch = obj["architecture"] as? JsonObject
            val modalities = (arch?.get("input_modalities") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US) }
                .orEmpty()
            val supportedParams = (obj["supported_parameters"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase(Locale.US) }
                .orEmpty()

            val supportsVision = when {
                modalities.isNotEmpty() -> "image" in modalities
                else -> inferVisionSupportById(id)
            }
            val supportsVideo = "video" in modalities || id.lowercase(Locale.US).contains("gemini")
            val supportsTools = when {
                supportedParams.isNotEmpty() -> "tools" in supportedParams || "tool_choice" in supportedParams
                else -> !id.lowercase(Locale.US).contains("o1-mini")
            }

            val pricingObj = obj["pricing"] as? JsonObject
            val promptPrice = (pricingObj?.get("prompt") as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
            val compPrice = (pricingObj?.get("completion") as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
            val isFree = id.endsWith(":free", ignoreCase = true) ||
                (promptPrice != null && compPrice != null && promptPrice <= 0.0 && compPrice <= 0.0)
            val pricingSummary = when {
                isFree -> "Free"
                promptPrice != null && promptPrice > 0.0 -> {
                    val perM = promptPrice * 1_000_000.0
                    String.format(Locale.US, "$%.2f/1M in", perM)
                }
                else -> ""
            }

            out += DiscoveredAiModel(
                id = id,
                displayName = name,
                providerType = AiProviderType.OPENAI_COMPATIBLE,
                contextWindowTokens = ctxLen,
                supportsVision = supportsVision,
                supportsTools = supportsTools,
                supportsVideoInput = supportsVideo,
                isFreeTier = isFree,
                pricingSummary = pricingSummary
            )
        }
        return out.sortedWith(
            compareByDescending<DiscoveredAiModel> { it.supportsVision && it.supportsTools }
                .thenByDescending { it.isFreeTier }
                .thenBy { it.id.lowercase(Locale.US) }
        )
    }

    fun parseGeminiNativeModels(body: String): List<DiscoveredAiModel> {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val arr = root["models"] as? JsonArray ?: return emptyList()
        val out = ArrayList<DiscoveredAiModel>(arr.size)

        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val rawName = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (rawName.isEmpty()) continue
            val methods = (obj["supportedGenerationMethods"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .orEmpty()
            if (methods.isNotEmpty() && "generateContent" !in methods) continue

            val cleanId = rawName.removePrefix("models/")
            if (isNonChatUtilityModel(cleanId)) continue
            val dispName = (obj["displayName"] as? JsonPrimitive)?.contentOrNull?.trim()?.ifBlank { cleanId } ?: cleanId
            val inLimit = (obj["inputTokenLimit"] as? JsonPrimitive)?.intOrNull ?: 0
            val lower = cleanId.lowercase(Locale.US)
            val isGemini = lower.contains("gemini")

            out += DiscoveredAiModel(
                id = cleanId,
                displayName = dispName,
                providerType = AiProviderType.GEMINI_NATIVE,
                contextWindowTokens = inLimit,
                supportsVision = isGemini || lower.contains("vision"),
                supportsTools = isGemini,
                supportsVideoInput = isGemini && !lower.contains("1.0"),
                isFreeTier = false,
                pricingSummary = if (inLimit >= 1_000_000) "1M+ ctx" else ""
            )
        }
        return out.sortedWith(
            compareByDescending<DiscoveredAiModel> { it.supportsVideoInput }
                .thenByDescending { it.contextWindowTokens }
                .thenBy { it.id.lowercase(Locale.US) }
        )
    }

    fun parseAnthropicNativeModels(body: String): List<DiscoveredAiModel> {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val arr = root["data"] as? JsonArray ?: return emptyList()
        val out = ArrayList<DiscoveredAiModel>(arr.size)

        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (id.isEmpty()) continue
            val disp = (obj["display_name"] as? JsonPrimitive)?.contentOrNull?.trim()?.ifBlank { id } ?: id
            val lower = id.lowercase(Locale.US)
            val isClaude3Plus = lower.contains("claude-3") || lower.contains("claude-4") ||
                lower.contains("sonnet") || lower.contains("opus") || lower.contains("haiku")
            out += DiscoveredAiModel(
                id = id,
                displayName = disp,
                providerType = AiProviderType.ANTHROPIC_NATIVE,
                contextWindowTokens = 200_000,
                supportsVision = isClaude3Plus,
                supportsTools = isClaude3Plus,
                supportsVideoInput = false,
                isFreeTier = false
            )
        }
        return out
    }

    fun parseOpenRouterKeyQuota(body: String): AiQuotaSnapshot? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val data = root["data"] as? JsonObject ?: return null
        val limit = (data["limit"] as? JsonPrimitive)?.doubleOrNull
        val usage = (data["usage"] as? JsonPrimitive)?.doubleOrNull
        val remaining = (data["limit_remaining"] as? JsonPrimitive)?.doubleOrNull
            ?: if (limit != null && usage != null) (limit - usage).coerceAtLeast(0.0) else null
        val isFreeTier = (data["is_free_tier"] as? JsonPrimitive)?.contentOrNull?.equals("true", ignoreCase = true) == true
        val exhausted = remaining != null && remaining <= 0.0001
        val note = when {
            exhausted -> "OpenRouter credit limit reached"
            isFreeTier && limit == null -> "OpenRouter free tier key active"
            else -> ""
        }
        return AiQuotaSnapshot(
            source = "OpenRouter /key",
            isQuotaExhausted = exhausted,
            creditLimitUsd = limit,
            creditUsageUsd = usage,
            creditRemainingUsd = remaining,
            rawMessage = note
        )
    }

    // ------------------------------------------------------------------
    // 4. REAL HTTP ERROR & QUOTA/RATE-LIMIT CLASSIFIER
    // ------------------------------------------------------------------

    fun extractQuotaFromHeaders(headers: Map<String, String>, sourceLabel: String): AiQuotaSnapshot? {
        val remReq = headers["x-ratelimit-remaining-requests"]
            ?: headers["anthropic-ratelimit-requests-remaining"]
            ?: ""
        val remTok = headers["x-ratelimit-remaining-tokens"]
            ?: headers["anthropic-ratelimit-tokens-remaining"]
            ?: ""
        val reset = headers["retry-after"]?.let { "${it}s" }
            ?: headers["x-ratelimit-reset-requests"]
            ?: headers["anthropic-ratelimit-requests-reset"]
            ?: ""
        if (remReq.isBlank() && remTok.isBlank() && reset.isBlank()) return null
        val exhausted = remReq.trim() == "0" || remTok.trim() == "0"
        return AiQuotaSnapshot(
            source = sourceLabel,
            isQuotaExhausted = exhausted,
            remainingRequests = remReq.trim(),
            remainingTokens = remTok.trim(),
            resetHint = reset.trim()
        )
    }

    fun classifyHttpFailure(
        statusCode: Int,
        body: String,
        headers: Map<String, String>
    ): Triple<AiErrorKind, String, AiQuotaSnapshot?> {
        val apiMsg = extractErrorMessageFromBody(body)
        val lower = (apiMsg + " " + body).lowercase(Locale.US)
        val headerQuota = extractQuotaFromHeaders(headers, "HTTP $statusCode")

        return when (statusCode) {
            401 -> Triple(
                AiErrorKind.AUTH_INVALID_KEY,
                "401 Unauthorized — Invalid API key. ${apiMsg.take(110)}".trim(),
                headerQuota
            )
            402 -> Triple(
                AiErrorKind.INSUFFICIENT_CREDITS,
                "402 Insufficient Credits — Account balance/quota finished. ${apiMsg.take(110)}".trim(),
                (headerQuota ?: AiQuotaSnapshot(source = "HTTP 402")).copy(
                    isQuotaExhausted = true,
                    rawMessage = apiMsg.ifBlank { "Insufficient credits / billing required" }
                )
            )
            403 -> Triple(
                AiErrorKind.FORBIDDEN,
                "403 Forbidden — Key lacks permission or region blocked. ${apiMsg.take(110)}".trim(),
                headerQuota
            )
            404 -> Triple(
                AiErrorKind.ENDPOINT_NOT_FOUND,
                "404 Not Found — Check Base URL or Provider Type. ${apiMsg.take(100)}".trim(),
                headerQuota
            )
            429 -> {
                val isHardQuota = lower.contains("insufficient_quota") ||
                    lower.contains("quota") ||
                    lower.contains("billing") ||
                    lower.contains("exceeded your current") ||
                    lower.contains("resource_exhausted")
                val retry = headers["retry-after"]?.let { " Retry after ${it}s." } ?: ""
                val headline = if (isHardQuota) {
                    "429 Quota Exceeded — API quota/credits exhausted.$retry"
                } else {
                    "429 Rate Limited — Too many requests.$retry"
                }
                val q = (headerQuota ?: AiQuotaSnapshot(source = "HTTP 429")).copy(
                    isQuotaExhausted = true,
                    rawMessage = apiMsg.ifBlank { headline }
                )
                Triple(
                    AiErrorKind.QUOTA_OR_RATE_LIMITED,
                    "$headline ${apiMsg.take(100)}".trim(),
                    q
                )
            }
            in 500..599 -> Triple(
                AiErrorKind.SERVER_ERROR,
                "HTTP $statusCode Provider Server Error. ${apiMsg.take(100)}".trim(),
                headerQuota
            )
            else -> Triple(
                AiErrorKind.NETWORK_ERROR,
                "HTTP $statusCode Error. ${apiMsg.take(110)}".trim(),
                headerQuota
            )
        }
    }

    private fun extractErrorMessageFromBody(body: String): String {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return trimmed.take(140)
        return runCatching {
            val root = json.parseToJsonElement(trimmed) as? JsonObject ?: return ""
            val errObj = root["error"] as? JsonObject
            (errObj?.get("message") as? JsonPrimitive)?.contentOrNull
                ?: (root["message"] as? JsonPrimitive)?.contentOrNull
                ?: (root["detail"] as? JsonPrimitive)?.contentOrNull
                ?: ""
        }.getOrDefault("")
    }

    private fun isNonChatUtilityModel(id: String): Boolean {
        val l = id.lowercase(Locale.US)
        val blocked = listOf(
            "embedding", "embed-", "text-embedding", "whisper", "tts-", "dall-e",
            "moderation", "aqa", "imagen", "veo-", "babbage", "davinci", "realtime-preview",
            "transcribe", "audio-preview", "omni-moderation"
        )
        return blocked.any { l.contains(it) }
    }

    private fun inferVisionSupportById(id: String): Boolean {
        val l = id.lowercase(Locale.US)
        return listOf(
            "gpt-4o", "gpt-4.1", "gpt-4.5", "gpt-5", "o3", "o4",
            "gemini", "claude-3", "claude-4", "claude-sonnet", "claude-opus", "claude-haiku",
            "vision", "-vl", "pixtral", "llava", "qwen2.5-vl", "qwen-vl", "llama-4"
        ).any { l.contains(it) }
    }
}
