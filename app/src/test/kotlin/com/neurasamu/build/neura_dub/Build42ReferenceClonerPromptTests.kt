package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Build42ReferenceClonerPromptTests {

    @Test
    fun referenceClonerPromptCoversBreakdownPassesZeroPresetsStorageAndBakeReload() {
        assertEquals("Reference Cloner", MakeEffectsPrompts.REFERENCE_CLONER_CARD.title)
        val prompt = MakeEffectsPrompts.buildReferenceClonerPrompt(
            videoDurationMs = 12_500L,
            videoWidth = 1080,
            videoHeight = 1920,
            clipCount = 2
        )
        val required = listOf(
            "SECOND-BY-SECOND REFERENCE BREAKDOWN",
            "max 2 passes",
            "3 passes",
            "NO Built-In Presets",
            "Virtual Storage",
            "bake_and_reload",
            "These are just samples",
            "custom_transitions",
            "custom_anim_in",
            "12.5s (12500 ms)"
        )
        for (tok in required) {
            assertTrue("Reference Cloner prompt missing '$tok'", prompt.contains(tok))
        }
    }
}
