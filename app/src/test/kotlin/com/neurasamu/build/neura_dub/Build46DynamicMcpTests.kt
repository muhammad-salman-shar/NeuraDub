package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.ai.AiHttpPostTransport
import com.neurasamu.build.neura_dub.media.ai.AiProviderClient
import com.neurasamu.build.neura_dub.media.ai.McpAgentRunner
import com.neurasamu.build.neura_dub.media.ai.McpToolRegistry
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.model.McpToolExecutionResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build46DynamicMcpTests {

    @Test
    fun mcpSystemPromptIncludesFullReferenceClonerDnaAndDynamicPlanning() {
        val prompt = McpAgentRunner.buildAgentSystemPrompt("Active Project: Demo")
        assertTrue(prompt.contains("SECOND-BY-SECOND REFERENCE BREAKDOWN"))
        assertTrue(prompt.contains("NO Built-In Presets"))
        assertTrue(prompt.contains("IF THE USER HAS NOT PROVIDED CLIPS YET"))
        assertTrue(prompt.contains("Auto-pick from Virtual Storage"))
        assertTrue(prompt.contains("bake_and_reload"))
        assertTrue(prompt.contains("add_audio_from_storage"))
        assertTrue(prompt.contains("report_edit_plan"))
        assertTrue(prompt.contains("step_title"))
        assertTrue(prompt.contains("No Limits"))
        assertFalse("System prompt should not hardcode a 12-step limit", prompt.contains("12 steps"))
    }

    @Test
    fun defaultUiStateUsesDynamicZeroMaxStepsAndRegistryExposesReportPlanAndAudioStorage() {
        assertEquals(0, McpAgentUiState().maxSteps)
        val names = McpToolRegistry.ALL_TOOLS.map { it.name }
        assertTrue(McpToolRegistry.TOOL_REPORT_PLAN in names)
        val storageTool = McpToolRegistry.ALL_TOOLS.first { it.name == McpToolRegistry.TOOL_STORAGE_LIST }
        assertTrue("audio" in storageTool.params.first().enumValues)
        val patchTool = McpToolRegistry.ALL_TOOLS.first { it.name == McpToolRegistry.TOOL_APPLY_EDIT_PATCH }
        assertTrue(patchTool.params.any { it.name == "step_title" })
    }

    @Test
    fun dynamicLoopStreamsStepTitlesWithoutHardcoded12StepCap() = runBlocking {
        var calls = 0
        val statuses = mutableListOf<String>()
        val res = McpAgentRunner.runAgentTurn(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            apiKey = "sk-test",
            modelId = "gpt-4o",
            allowVisionImages = false,
            workspaceHint = "Active Project: Test",
            priorHistory = emptyList(),
            userMessage = "Match the reference beat drop",
            transport = AiHttpPostTransport { _, _, _ ->
                calls++
                val body = when (calls) {
                    1 -> """{"choices":[{"message":{"content":"","tool_calls":[{"id":"c1","type":"function","function":{"name":"report_edit_plan","arguments":"{\"complexity\":\"Hard\",\"steps_json\":\"[\\\"Cut on beat\\\",\\\"Add 3D zoom\\\"]\",\"active_step\":1}"}}]}}]}"""
                    2 -> """{"choices":[{"message":{"content":"","tool_calls":[{"id":"c2","type":"function","function":{"name":"apply_edit_patch","arguments":"{\"step_title\":\"Cut on beat\",\"patch_json\":\"{\\\"schema_version\\\":4,\\\"mode\\\":\\\"merge\\\"}\"}"}}]}}]}"""
                    else -> """{"choices":[{"message":{"content":"All custom steps completed."}}]}"""
                }
                AiProviderClient.HttpRawResponse(statusCode = 200, body = body, headers = emptyMap(), latencyMs = 10L)
            },
            onStatusUpdate = { _, st -> statuses += st },
            toolExecutor = { tc ->
                McpToolExecutionResult(
                    toolCallId = tc.id,
                    toolName = tc.name,
                    success = true,
                    outputJson = """{"ok":true}""",
                    summary = "Applied ${tc.name}",
                    elapsedMs = 5L
                )
            }
        )
        assertTrue(res.success)
        assertEquals(2, res.steps.size)
        assertEquals("Cut on beat", res.steps[1].stepTitle)
        assertTrue("Status should never display '/12'", statuses.none { it.contains("/12") })
        assertTrue("Live status should stream custom step title", statuses.any { it == "Cut on beat" })
    }
}
