package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.data.AiKeystoreVault
import com.neurasamu.build.neura_dub.media.ai.AiProviderClient
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderBuild20Test {

    @Test
    fun urlNormalizationAndEndpointBuildingAcrossAllProviders() {
        assertEquals(
            "https://openrouter.ai/api/v1/models",
            AiProviderClient.buildModelsEndpointUrl("openrouter.ai/api/v1/", AiProviderType.OPENAI_COMPATIBLE)
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100",
            AiProviderClient.buildModelsEndpointUrl("https://generativelanguage.googleapis.com", AiProviderType.GEMINI_NATIVE)
        )
        assertEquals(
            "https://api.anthropic.com/v1/models?limit=100",
            AiProviderClient.buildModelsEndpointUrl("https://api.anthropic.com/", AiProviderType.ANTHROPIC_NATIVE)
        )
        assertTrue(AiProviderClient.isOpenRouterUrl("https://openrouter.ai/api/v1"))
        assertEquals("sk-1…99zz", AiKeystoreVault.maskApiKey("sk-1234567899zz"))
    }

    @Test
    fun parsesOpenAiAndOpenRouterModelCatalogWithCapabilitiesAndFreeTier() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "google/gemini-2.5-flash:free",
                  "name": "Gemini 2.5 Flash (Free)",
                  "context_length": 1048576,
                  "architecture": { "input_modalities": ["text", "image", "video"] },
                  "supported_parameters": ["tools", "tool_choice", "temperature"],
                  "pricing": { "prompt": "0", "completion": "0" }
                },
                {
                  "id": "text-embedding-3-large",
                  "name": "Embedding Model"
                },
                {
                  "id": "openai/gpt-4o",
                  "name": "GPT-4o",
                  "context_length": 128000,
                  "architecture": { "input_modalities": ["text", "image"] },
                  "supported_parameters": ["tools"],
                  "pricing": { "prompt": "0.0000025", "completion": "0.00001" }
                }
              ]
            }
        """.trimIndent()

        val models = AiProviderClient.parseOpenAiCompatibleModels(sampleJson)
        assertEquals(2, models.size) // embedding filtered out
        val freeGemini = models.first { it.id == "google/gemini-2.5-flash:free" }
        assertTrue(freeGemini.supportsVision)
        assertTrue(freeGemini.supportsVideoInput)
        assertTrue(freeGemini.supportsTools)
        assertTrue(freeGemini.isFreeTier)
        assertEquals(1_048_576, freeGemini.contextWindowTokens)

        val gpt = models.first { it.id == "openai/gpt-4o" }
        assertTrue(gpt.supportsVision)
        assertFalse(gpt.isFreeTier)
        assertEquals("$2.50/1M in", gpt.pricingSummary)
    }

    @Test
    fun parsesGeminiAndAnthropicNativeCatalogs() {
        val geminiJson = """
            {
              "models": [
                {
                  "name": "models/gemini-2.5-pro",
                  "displayName": "Gemini 2.5 Pro",
                  "inputTokenLimit": 2000000,
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                },
                {
                  "name": "models/text-embedding-004",
                  "displayName": "Embedding 004",
                  "supportedGenerationMethods": ["embedContent"]
                }
              ]
            }
        """.trimIndent()
        val gemModels = AiProviderClient.parseGeminiNativeModels(geminiJson)
        assertEquals(1, gemModels.size)
        assertEquals("gemini-2.5-pro", gemModels[0].id)
        assertTrue(gemModels[0].supportsVideoInput)
        assertTrue(gemModels[0].supportsVision)
        assertTrue(gemModels[0].supportsTools)

        val anthropicJson = """
            {
              "data": [
                { "id": "claude-sonnet-4-20250514", "display_name": "Claude Sonnet 4" }
              ]
            }
        """.trimIndent()
        val claudeModels = AiProviderClient.parseAnthropicNativeModels(anthropicJson)
        assertEquals(1, claudeModels.size)
        assertEquals("Claude Sonnet 4", claudeModels[0].displayName)
        assertTrue(claudeModels[0].supportsVision)
        assertTrue(claudeModels[0].supportsTools)
    }

    @Test
    fun parsesOpenRouterKeyCreditsAndClassifiesRealHttpQuotaErrors() {
        val keyJson = """
            {
              "data": {
                "limit": 10.0,
                "usage": 10.0,
                "limit_remaining": 0.0,
                "is_free_tier": false
              }
            }
        """.trimIndent()
        val quota = AiProviderClient.parseOpenRouterKeyQuota(keyJson)
        assertNotNull(quota)
        assertTrue(quota!!.isQuotaExhausted)
        assertEquals(0.0, quota.creditRemainingUsd!!, 0.0001)

        val (k401, msg401, _) = AiProviderClient.classifyHttpFailure(
            401,
            """{"error":{"message":"Incorrect API key provided"}}""",
            emptyMap()
        )
        assertEquals(AiErrorKind.AUTH_INVALID_KEY, k401)
        assertTrue(msg401.contains("Invalid API key"))

        val (k402, _, q402) = AiProviderClient.classifyHttpFailure(
            402,
            """{"error":{"message":"Insufficient credits"}}""",
            emptyMap()
        )
        assertEquals(AiErrorKind.INSUFFICIENT_CREDITS, k402)
        assertTrue(q402!!.isQuotaExhausted)

        val (k429, msg429, q429) = AiProviderClient.classifyHttpFailure(
            429,
            """{"error":{"message":"You exceeded your current quota, please check your plan and billing"}}""",
            mapOf("retry-after" to "45", "x-ratelimit-remaining-requests" to "0")
        )
        assertEquals(AiErrorKind.QUOTA_OR_RATE_LIMITED, k429)
        assertTrue(msg429.contains("Quota Exceeded"))
        assertTrue(msg429.contains("45s"))
        assertTrue(q429!!.isQuotaExhausted)
        assertEquals("0", q429.remainingRequests)
    }
}
