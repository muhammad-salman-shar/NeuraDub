package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Build42ReferenceClonerPromptTests {

    @Test
    fun referenceClonerPromptEmphasizesFullAppControlZeroPresetsAndAllV4Tools() {
        assertEquals("Reference Cloner", MakeEffectsPrompts.REFERENCE_CLONER_CARD.title)
        val prompt = MakeEffectsPrompts.buildReferenceClonerPrompt(
            videoDurationMs = 12_500L,
            videoWidth = 1080,
            videoHeight = 1920,
            clipCount = 2
        )
        val required = listOf(
            "100% COMPLETE, ATOMIC CONTROL OVER THE ENTIRE NEURADUB APP",
            "ZERO-PRESET PROCEDURAL CRAFT",
            "custom_anim_in",
            "custom_transitions",
            "set_clip_stabilize",
            "split_pip",
            "set_crop",
            "smooth_bloom",
            "curve_master",
            "12.5s (12500 ms)"
        )
        for (tok in required) {
            assertTrue("Reference Cloner prompt missing '$tok'", prompt.contains(tok))
        }
    }
}
