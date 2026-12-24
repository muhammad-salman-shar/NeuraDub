package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.ai.AiChatCompletionClient
import com.neurasamu.build.neura_dub.media.ai.AiHttpPostTransport
import com.neurasamu.build.neura_dub.media.ai.AiProviderClient
import com.neurasamu.build.neura_dub.media.ai.McpAgentRunner
import com.neurasamu.build.neura_dub.media.ai.McpToolRegistry
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.McpToolExecutionResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpAgentBuild21Test {

    @Test
    fun mcpRegistryExportsValidSchemasForAllProviders() {
        assertEquals(8, McpToolRegistry.ALL_TOOLS.size)
        assertEquals(8, McpToolRegistry.toOpenAiToolsJson().size)
        assertEquals(8, McpToolRegistry.toGeminiFunctionDeclarationsJson().size)
        assertEquals(8, McpToolRegistry.toAnthropicToolsJson().size)
        val mcpObj = McpToolRegistry.toMcpListToolsJson()
        assertEquals(8, (mcpObj["tools"] as JsonArray).size)
    }

    @Test
    fun parsesToolCallsAcrossOpenAiGeminiAndAnthropic() {
        val openAiResp = AiChatCompletionClient.parseOpenAiResponse(
            """
            {
              "choices": [{
                "message": {
                  "content": "",
                  "tool_calls": [{
                    "id": "call_abc",
                    "type": "function",
                    "function": { "name": "storage_list", "arguments": "{\"folder\":\"all\"}" }
                  }]
                }
              }]
            }
            """.trimIndent()
        )
        assertTrue(openAiResp.success)
        assertEquals(1, openAiResp.toolCalls.size)
        assertEquals("storage_list", openAiResp.toolCalls[0].name)

        val geminiResp = AiChatCompletionClient.parseGeminiResponse(
            """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "functionCall": { "name": "reference_analyze", "args": { "storage_uri": "storage://reference/ref.mp4" } }
                  }]
                }
              }]
            }
            """.trimIndent()
        )
        assertTrue(geminiResp.success)
        assertEquals(1, geminiResp.toolCalls.size)
        assertEquals("reference_analyze", geminiResp.toolCalls[0].name)
        assertTrue(geminiResp.toolCalls[0].argumentsJson.contains("storage://reference/ref.mp4"))

        val anthResp = AiChatCompletionClient.parseAnthropicResponse(
            """
            {
              "content": [
                { "type": "text", "text": "Checking workspace..." },
                { "type": "tool_use", "id": "toolu_1", "name": "project_inspect", "input": { "scope": "timeline" } }
              ]
            }
            """.trimIndent()
        )
        assertTrue(anthResp.success)
        assertEquals("Checking workspace...", anthResp.assistantText)
        assertEquals(1, anthResp.toolCalls.size)
        assertEquals("project_inspect", anthResp.toolCalls[0].name)
    }

    @Test
    fun agentLoopExecutesRealToolCallsThenFinishesAndEnforcesMaxStepsAnd429() = runBlocking {
        // 1. Two-step successful tool execution loop
        var callCount = 0
        val mockTransport = AiHttpPostTransport { _, _, _ ->
            callCount++
            if (callCount == 1) {
                AiProviderClient.HttpRawResponse(
                    statusCode = 200,
                    body = """
                    {
                      "choices": [{
                        "message": {
                          "content": null,
                          "tool_calls": [{
                            "id": "call_1",
                            "type": "function",
                            "function": { "name": "storage_list", "arguments": "{\"folder\":\"all\"}" }
                          }]
                        }
                      }]
                    }
                    """.trimIndent(),
                    headers = mapOf("x-ratelimit-remaining-requests" to "42"),
                    latencyMs = 25L
                )
            } else {
                AiProviderClient.HttpRawResponse(
                    statusCode = 200,
                    body = """{"choices":[{"message":{"content":"Found 2 clips in My Folder. How may I help you?"}}]}""",
                    headers = mapOf("x-ratelimit-remaining-requests" to "41"),
                    latencyMs = 20L
                )
            }
        }

        val runRes = McpAgentRunner.runAgentTurn(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "sk-test",
            modelId = "openai/gpt-4o",
            allowVisionImages = true,
            workspaceHint = "My Folder: 2 items",
            priorHistory = emptyList(),
            userMessage = "Check my workspace",
            maxSteps = 5,
            transport = mockTransport
        ) { tc ->
            McpToolExecutionResult(
                toolCallId = tc.id,
                toolName = tc.name,
                success = true,
                outputJson = """{"ok":true,"count":2}""",
                summary = "Listed 2 files"
            )
        }

        assertTrue(runRes.success)
        assertEquals(1, runRes.steps.size)
        assertEquals("storage_list", runRes.steps[0].toolName)
        assertTrue(runRes.finalText.contains("How may I help you?"))
        assertEquals("41", runRes.lastQuota?.remainingRequests)

        // 2. Max steps cap protects credits against infinite tool loops
        val infiniteToolTransport = AiHttpPostTransport { _, _, _ ->
            AiProviderClient.HttpRawResponse(
                statusCode = 200,
                body = """{"choices":[{"message":{"tool_calls":[{"id":"c","type":"function","function":{"name":"project_inspect","arguments":"{}"}}]}}]}""",
                headers = emptyMap(),
                latencyMs = 10L
            )
        }
        val capped = McpAgentRunner.runAgentTurn(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            apiKey = "sk-test",
            modelId = "gpt-4o",
            allowVisionImages = false,
            workspaceHint = "",
            priorHistory = emptyList(),
            userMessage = "Loop test",
            maxSteps = 2,
            transport = infiniteToolTransport
        ) { tc ->
            McpToolExecutionResult(tc.id, tc.name, true, """{"ok":true}""", "Inspected")
        }
        assertEquals(2, capped.steps.size)
        assertTrue(capped.finalText.contains("max step limit"))

        // 3. Real HTTP 429 quota error propagates cleanly
        val quotaTransport = AiHttpPostTransport { _, _, _ ->
            AiProviderClient.HttpRawResponse(
                statusCode = 429,
                body = """{"error":{"message":"You exceeded your current quota"}}""",
                headers = mapOf("retry-after" to "30"),
                latencyMs = 12L
            )
        }
        val errRes = McpAgentRunner.runAgentTurn(
            providerType = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            apiKey = "sk-test",
            modelId = "gpt-4o",
            allowVisionImages = false,
            workspaceHint = "",
            priorHistory = emptyList(),
            userMessage = "Edit",
            transport = quotaTransport
        ) { tc ->
            McpToolExecutionResult(tc.id, tc.name, true, "{}", "")
        }
        assertFalse(errRes.success)
        assertEquals(AiErrorKind.QUOTA_OR_RATE_LIMITED, errRes.errorKind)
        assertTrue(errRes.lastQuota?.isQuotaExhausted == true)
    }
}
