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
enum class McpTokenMode(val shortLabel: String, val detail: String) {
    ECONOMY("Lite", "Text-only · Lowest token usage"),
    BALANCED("Balanced", "Smart context · Selective vision"),
    PRO_VISION("Pro Vision", "Full context · Direct vision frames");

    fun next(): McpTokenMode = when (this) {
        ECONOMY -> BALANCED
        BALANCED -> PRO_VISION
        PRO_VISION -> ECONOMY
    }
}

@Serializable
enum class McpChatRole {
    USER,
    ASSISTANT,
    SYSTEM_ERROR
}

@Serializable
enum class McpPlanStepStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED
}

@Serializable
data class McpPlannedStep(
    val index: Int,
    val title: String,
    val status: McpPlanStepStatus = McpPlanStepStatus.PENDING
)

@Serializable
data class McpStepRecord(
    val id: String,
    val toolName: String,
    val summary: String,
    val success: Boolean,
    val elapsedMs: Long = 0L,
    val stepTitle: String = ""
)

@Serializable
data class McpChatMessage(
    val id: String,
    val role: McpChatRole,
    val text: String,
    val steps: List<McpStepRecord> = emptyList(),
    val planSteps: List<McpPlannedStep> = emptyList(),
    val complexity: String = "",
    val attachedItemIds: List<String> = emptyList(),
    val errorKind: AiErrorKind = AiErrorKind.NONE,
    val timestampMs: Long = System.currentTimeMillis()
)

data class McpAgentUiState(
    val messages: List<McpChatMessage> = emptyList(),
    val isRunning: Boolean = false,
    val activeStepStatus: String = "",
    val currentStepIndex: Int = 0,
    val maxSteps: Int = 0, // 0 = Dynamic (AI plans its own steps, no hardcoded 12-step limit)
    val liveSteps: List<McpStepRecord> = emptyList(),
    val planSteps: List<McpPlannedStep> = emptyList(),
    val planComplexity: String = "",
    val tokenMode: McpTokenMode = McpTokenMode.BALANCED,
    val lastQuota: AiQuotaSnapshot? = null,
    val lastError: String? = null
)
