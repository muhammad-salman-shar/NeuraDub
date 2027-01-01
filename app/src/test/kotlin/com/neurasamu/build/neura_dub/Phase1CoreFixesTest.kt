package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1CoreFixesTest {

    @Test
    fun pipOpsSupportsExplicitStaticCutoutEnableAndDisableWithoutAnimation() {
        val pip = PipClipItem(id = "pip_1", uriString = "content://media/1", label = "Hero", durationMs = 3000L, isPhoto = true)
        val snap = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "v0", uriString = "content://v/0", label = "Bg", durationMs = 5000L)),
            pipClips = listOf(pip)
        )

        val enableJson = """
            {
              "mode": "merge",
              "pip_ops": [
                { "pip_id": "pip_1", "has_cutout": true, "cutout_mode": "person" }
              ]
            }
        """.trimIndent()
        val parsedEnable = MakeEffectsSanitizer.parseAndSanitize(enableJson) as SanitizeResult.Success
        assertEquals(1, parsedEnable.spec.pipKeyframes.size)
        assertTrue(parsedEnable.spec.pipKeyframes[0].enableCutout)
        assertFalse(parsedEnable.spec.pipKeyframes[0].clearCutout)
        assertEquals("person", parsedEnable.spec.pipKeyframes[0].cutoutMode)

        val compiledEnable = MakeEffectsCompiler.compile(snap, parsedEnable.spec, enableJson, emptyList(), 5000L)
        assertEquals(listOf("pip_1" to "person"), compiledEnable.pendingPipCutouts)
        assertTrue(compiledEnable.updatedSnapshot.activeEffectsPlan?.cutoutReveals.orEmpty().isEmpty())

        val disableJson = """
            {
              "mode": "merge",
              "pip_ops": [
                { "pip_id": "pip_1", "has_cutout": false }
              ]
            }
        """.trimIndent()
        val parsedDisable = MakeEffectsSanitizer.parseAndSanitize(disableJson) as SanitizeResult.Success
        assertTrue(parsedDisable.spec.pipKeyframes[0].clearCutout)
        assertFalse(parsedDisable.spec.pipKeyframes[0].enableCutout)
    }

    @Test
    fun timelineOpsEnableCutoutAndStaticCutoutRevealNeverForceStretchBlurAnimation() {
        val snap = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "v0", uriString = "content://v/0", label = "Shot1", durationMs = 4000L))
        )
        val json = """
            {
              "mode": "merge",
              "timeline_ops": [
                { "op": "enable_cutout", "clip_index": 0, "style": "person" }
              ],
              "cutout_reveals": [
                { "id": "c_static", "clip_index": 0, "start_ms": 0, "duration_ms": 4000, "static": true }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(json) as SanitizeResult.Success
        assertEquals("clean_person", parsed.spec.cutoutReveals[0].revealStyle)

        val compiled = MakeEffectsCompiler.compile(snap, parsed.spec, json, emptyList(), 4000L)
        assertEquals(listOf(0 to "person"), compiled.pendingClipCutouts)
    }
}
