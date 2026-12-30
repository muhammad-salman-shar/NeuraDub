package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiProviderType(val displayLabel: String) {
    OPENAI_COMPATIBLE("OpenAI-Compatible"),
    GEMINI_NATIVE("Gemini Native"),
    ANTHROPIC_NATIVE("Anthropic Native")
}

data class AiProviderPreset(
    val id: String,
    val label: String,
    val providerType: AiProviderType,
    val defaultBaseUrl: String,
    val hint: String
)

object AiProviderPresets {
    val ALL: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "openrouter",
            label = "OpenRouter",
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://openrouter.ai/api/v1",
            hint = "100+ models + live credit check"
        ),
        AiProviderPreset(
            id = "gemini",
            label = "Gemini AI Studio",
            providerType = AiProviderType.GEMINI_NATIVE,
            defaultBaseUrl = "https://generativelanguage.googleapis.com",
            hint = "Native multimodal video/vision + tools"
        ),
        AiProviderPreset(
            id = "openai",
            label = "OpenAI",
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.openai.com/v1",
            hint = "GPT vision & tool-calling models"
        ),
        AiProviderPreset(
            id = "anthropic",
            label = "Anthropic",
            providerType = AiProviderType.ANTHROPIC_NATIVE,
            defaultBaseUrl = "https://api.anthropic.com",
            hint = "Claude native Messages API"
        ),
        AiProviderPreset(
            id = "deepseek",
            label = "DeepSeek",
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.deepseek.com/v1",
            hint = "DeepSeek Chat & Reasoner"
        ),
        AiProviderPreset(
            id = "groq",
            label = "Groq",
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.groq.com/openai/v1",
            hint = "Ultra-fast OpenAI-compatible inference"
        ),
        AiProviderPreset(
            id = "samu_local",
            label = "SaMu Lab / Local",
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "http://127.0.0.1:8080/v1",
            hint = "Local HTTP server (SaMu Lab, Ollama, LM Studio) · API key optional"
        ),
        AiProviderPreset(
            id = "custom",
            label = "Custom URL",
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "",
            hint = "Any OpenAI-compatible proxy or local HTTP/HTTPS server"
        )
    )
}

@Serializable
data class AiProviderProfile(
    val id: String,
    val name: String,
    val providerType: AiProviderType,
    val baseUrl: String,
    val selectedModelId: String = "",
    val apiKeyMask: String = "",
    val maxToolSteps: Int = 12,
    val lastVerifiedAtMs: Long = 0L,
    val lastModelCount: Int = 0
)

@Serializable
data class AiProviderStoreManifest(
    val version: Int = 1,
    val activeProfileId: String = "",
    val profiles: List<AiProviderProfile> = emptyList()
)

@Serializable
data class DiscoveredAiModel(
    val id: String,
    val displayName: String,
    val providerType: AiProviderType,
    val contextWindowTokens: Int = 0,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = true,
    val supportsVideoInput: Boolean = false,
    val isFreeTier: Boolean = false,
    val pricingSummary: String = ""
)

@Serializable
enum class AiErrorKind {
    NONE,
    MISSING_KEY_OR_URL,
    AUTH_INVALID_KEY,
    FORBIDDEN,
    INSUFFICIENT_CREDITS,
    QUOTA_OR_RATE_LIMITED,
    ENDPOINT_NOT_FOUND,
    SERVER_ERROR,
    NETWORK_ERROR,
    PARSE_ERROR
}

@Serializable
data class AiQuotaSnapshot(
    val source: String = "",
    val isQuotaExhausted: Boolean = false,
    val remainingRequests: String = "",
    val remainingTokens: String = "",
    val resetHint: String = "",
    val creditLimitUsd: Double? = null,
    val creditUsageUsd: Double? = null,
    val creditRemainingUsd: Double? = null,
    val rawMessage: String = ""
) {
    fun formatSummary(): String {
        val parts = mutableListOf<String>()
        if (creditRemainingUsd != null) {
            parts += String.format(java.util.Locale.US, "Credits left: $%.3f", creditRemainingUsd)
        } else if (creditUsageUsd != null) {
            parts += String.format(java.util.Locale.US, "Used: $%.3f", creditUsageUsd)
        }
        if (remainingRequests.isNotBlank()) parts += "Req left: $remainingRequests"
        if (remainingTokens.isNotBlank()) parts += "Tok left: $remainingTokens"
        if (resetHint.isNotBlank()) parts += "Reset: $resetHint"
        if (parts.isEmpty() && rawMessage.isNotBlank()) parts += rawMessage
        return parts.joinToString(" · ")
    }
}

data class AiDiscoveryResult(
    val success: Boolean,
    val httpStatus: Int = 0,
    val errorKind: AiErrorKind = AiErrorKind.NONE,
    val message: String = "",
    val models: List<DiscoveredAiModel> = emptyList(),
    val quota: AiQuotaSnapshot? = null,
    val latencyMs: Long = 0L
)

data class AiProviderUiState(
    val profiles: List<AiProviderProfile> = emptyList(),
    val activeProfileId: String = "",
    val discoveredModels: List<DiscoveredAiModel> = emptyList(),
    val isDiscovering: Boolean = false,
    val lastDiscovery: AiDiscoveryResult? = null,
    val liveQuota: AiQuotaSnapshot? = null
) {
    val activeProfile: AiProviderProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
}
