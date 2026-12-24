package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiQuotaSnapshot
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.model.McpChatMessage
import com.neurasamu.build.neura_dub.model.McpChatRole
import com.neurasamu.build.neura_dub.model.McpStepRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpWorkspaceBuild22Test {

    @Test
    fun mcpUiStateTracksLiveStepsAndQuotaSummaryCleanly() {
        val step = McpStepRecord(
            id = "s1",
            toolName = "apply_edit_patch",
            summary = "Applied 9:16 Auto-Reframe",
            success = true,
            elapsedMs = 140L
        )
        val quota = AiQuotaSnapshot(
            source = "OpenRouter /key",
            isQuotaExhausted = false,
            creditRemainingUsd = 4.25,
            remainingRequests = "88"
        )
        val state = McpAgentUiState(
            messages = listOf(
                McpChatMessage(id = "m1", role = McpChatRole.USER, text = "Match reference video"),
                McpChatMessage(id = "m2", role = McpChatRole.ASSISTANT, text = "Done!", steps = listOf(step))
            ),
            isRunning = false,
            maxSteps = 12,
            lastQuota = quota
        )

        assertEquals(2, state.messages.size)
        assertEquals(1, state.messages[1].steps.size)
        assertFalse(state.isRunning)
        val formatted = state.lastQuota!!.formatSummary()
        assertTrue(formatted.contains("$4.250"))
        assertTrue(formatted.contains("Req left: 88"))

        val errMsg = McpChatMessage(
            id = "e1",
            role = McpChatRole.SYSTEM_ERROR,
            text = "429 Quota Exceeded",
            errorKind = AiErrorKind.QUOTA_OR_RATE_LIMITED
        )
        assertEquals(AiErrorKind.QUOTA_OR_RATE_LIMITED, errMsg.errorKind)
    }
}
