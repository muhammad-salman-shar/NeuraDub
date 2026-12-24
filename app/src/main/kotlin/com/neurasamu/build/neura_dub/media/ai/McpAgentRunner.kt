package com.neurasamu.build.neura_dub.media.ai

import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiQuotaSnapshot
import com.neurasamu.build.neura_dub.model.McpStepRecord
import com.neurasamu.build.neura_dub.model.McpToolCall
import com.neurasamu.build.neura_dub.model.McpToolExecutionResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

data class McpAgentRunResult(
    val success: Boolean,
    val finalText: String,
    val steps: List<McpStepRecord>,
    val updatedHistory: List<AgentConversationTurn>,
    val errorKind: AiErrorKind = AiErrorKind.NONE,
    val lastQuota: AiQuotaSnapshot? = null
)

/**
 * Build 21: Real Multi-Step MCP Agent Execution Loop.
 * Calls live LLM APIs with tool schemas, executes real NeuraDub editing tools, streams step progress,
 * respects Stop cancellation, and enforces maxSteps to protect user API credits.
 */
object McpAgentRunner {

    fun buildAgentSystemPrompt(workspaceHint: String): String = """
You are NeuraDub AI Edit MCP — a real, autonomous Android video editing agent with live tool access.
RULES:
1. NEVER simulate or pretend you executed an edit. Always invoke the real tools (`storage_list`, `reference_analyze`, `project_inspect`, `create_project_from_storage`, `apply_edit_patch`, `storage_peek_image`, `capture_preview_sheet`, `undo_last_step`).
2. Before editing, check Virtual Storage (`storage_list`) and live project state (`project_inspect`).
3. If no project is currently open and user wants to edit files from My Folder, call `create_project_from_storage` first.
4. If the user provided a reference video in Reference Folder, call `reference_analyze` to read its real pacing, beats, scene cuts, and contact sheet before matching the edit.
5. Apply edits in clean passes using `apply_edit_patch` with valid NeuraDub v4 JSON (`"schema_version": 4`, `"mode": "merge"`).
6. Keep final answers concise and factual: summarize exact changes applied or ask a brief clarifying question when user intent is open-ended (e.g., "How may I help you edit these clips?").

LIVE WORKSPACE CONTEXT:
$workspaceHint

${StudioContractRegistry.buildAutoContractAddendum()}
""".trimIndent()

    suspend fun runAgentTurn(
        providerType: AiProviderType,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        allowVisionImages: Boolean,
        workspaceHint: String,
        priorHistory: List<AgentConversationTurn>,
        userMessage: String,
        maxSteps: Int = 12,
        transport: AiHttpPostTransport = AiChatCompletionClient.defaultTransport,
        onStatusUpdate: (stepIndex: Int, status: String) -> Unit = { _, _ -> },
        onStepRecorded: (McpStepRecord) -> Unit = {},
        toolExecutor: suspend (McpToolCall) -> McpToolExecutionResult
    ): McpAgentRunResult {
        val safeMaxSteps = maxSteps.coerceIn(1, 25)
        val systemPrompt = buildAgentSystemPrompt(workspaceHint)
        val history = priorHistory.toMutableList()
        history += AgentConversationTurn(role = "user", text = userMessage.trim())

        val recordedSteps = mutableListOf<McpStepRecord>()
        var latestQuota: AiQuotaSnapshot? = null
        var stepIdx = 0

        while (stepIdx < safeMaxSteps && currentCoroutineContext().isActive) {
            stepIdx++
            onStatusUpdate(stepIdx, "Thinking (Step $stepIdx/$safeMaxSteps)...")

            val resp = AiChatCompletionClient.sendChatTurn(
                providerType = providerType,
                baseUrl = baseUrl,
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                tools = McpToolRegistry.ALL_TOOLS,
                allowVisionImages = allowVisionImages,
                transport = transport
            )
            if (resp.quota != null) latestQuota = resp.quota

            if (!resp.success) {
                return McpAgentRunResult(
                    success = false,
                    finalText = resp.errorMessage.ifBlank { "AI request failed (HTTP ${resp.httpStatus})." },
                    steps = recordedSteps,
                    updatedHistory = history,
                    errorKind = resp.errorKind,
                    lastQuota = latestQuota
                )
            }

            if (resp.toolCalls.isEmpty()) {
                val finalMsg = resp.assistantText.ifBlank { "Done." }
                history += AgentConversationTurn(role = "assistant", text = finalMsg)
                return McpAgentRunResult(
                    success = true,
                    finalText = finalMsg,
                    steps = recordedSteps,
                    updatedHistory = history,
                    errorKind = AiErrorKind.NONE,
                    lastQuota = latestQuota
                )
            }

            // Record assistant tool-call intent
            history += AgentConversationTurn(
                role = "assistant",
                text = resp.assistantText,
                toolCalls = resp.toolCalls
            )

            // Execute each tool call sequentially so timeline edits stay deterministic & live-visible
            for (tc in resp.toolCalls) {
                if (!currentCoroutineContext().isActive) {
                    return McpAgentRunResult(
                        success = false,
                        finalText = "Stopped by user.",
                        steps = recordedSteps,
                        updatedHistory = history,
                        errorKind = AiErrorKind.NONE,
                        lastQuota = latestQuota
                    )
                }
                onStatusUpdate(stepIdx, "Running ${tc.name}...")
                val t0 = System.currentTimeMillis()
                val exec = try {
                    toolExecutor(tc)
                } catch (t: Throwable) {
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = false,
                        outputJson = """{"ok":false,"error":"${(t.message ?: "tool crash").replace("\"", "'")}"}""",
                        summary = "${tc.name} failed: ${t.message?.take(80) ?: "error"}",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                }
                val stepRec = McpStepRecord(
                    id = "${tc.id}_$stepIdx",
                    toolName = tc.name,
                    summary = exec.summary,
                    success = exec.success,
                    elapsedMs = exec.elapsedMs
                )
                recordedSteps += stepRec
                onStepRecorded(stepRec)

                history += AgentConversationTurn(
                    role = "tool",
                    text = exec.outputJson,
                    toolCallId = tc.id,
                    toolName = tc.name,
                    images = if (allowVisionImages) exec.images else emptyList()
                )
            }
        }

        val capMsg = "Stopped at max step limit ($safeMaxSteps steps) to protect API credits. Send another message to continue."
        history += AgentConversationTurn(role = "assistant", text = capMsg)
        return McpAgentRunResult(
            success = true,
            finalText = capMsg,
            steps = recordedSteps,
            updatedHistory = history,
            errorKind = AiErrorKind.NONE,
            lastQuota = latestQuota
        )
    }
}
