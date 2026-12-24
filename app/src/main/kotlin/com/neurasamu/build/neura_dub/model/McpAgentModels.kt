package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable

@Serializable
data class McpToolParamSpec(
    val name: String,
    val type: String = "string",
    val description: String,
    val required: Boolean = false,
    val enumValues: List<String> = emptyList()
)

@Serializable
data class McpToolSpec(
    val name: String,
    val description: String,
    val params: List<McpToolParamSpec> = emptyList()
)

@Serializable
data class McpToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

data class McpToolImageAttachment(
    val mimeType: String = "image/jpeg",
    val base64Data: String,
    val caption: String = ""
)

data class McpToolExecutionResult(
    val toolCallId: String,
    val toolName: String,
    val success: Boolean,
    val outputJson: String,
    val summary: String,
    val images: List<McpToolImageAttachment> = emptyList(),
    val elapsedMs: Long = 0L
)

@Serializable
enum class McpChatRole {
    USER,
    ASSISTANT,
    SYSTEM_ERROR
}

@Serializable
data class McpStepRecord(
    val id: String,
    val toolName: String,
    val summary: String,
    val success: Boolean,
    val elapsedMs: Long = 0L
)

@Serializable
data class McpChatMessage(
    val id: String,
    val role: McpChatRole,
    val text: String,
    val steps: List<McpStepRecord> = emptyList(),
    val errorKind: AiErrorKind = AiErrorKind.NONE,
    val timestampMs: Long = System.currentTimeMillis()
)

data class McpAgentUiState(
    val messages: List<McpChatMessage> = emptyList(),
    val isRunning: Boolean = false,
    val activeStepStatus: String = "",
    val currentStepIndex: Int = 0,
    val maxSteps: Int = 12,
    val liveSteps: List<McpStepRecord> = emptyList(),
    val lastQuota: AiQuotaSnapshot? = null,
    val lastError: String? = null
)
