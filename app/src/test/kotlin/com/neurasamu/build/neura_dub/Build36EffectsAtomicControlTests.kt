package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build36EffectsAtomicControlTests {

    @Test
    fun sceneFxSmoothBloomSubjectFxToggleOverlaysAndClearOpsWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "visual_effects": [
                { "id": "fx_sb", "type": "smooth_bloom", "start_ms": 0, "duration_ms": 1000, "intensity": 80, "lane_index": 2 },
                { "id": "fx_sub", "type": "subject_neon_outline", "start_ms": 0, "duration_ms": 1000, "intensity": 85, "color": "#00E5FF" }
              ],
              "subject_fx": { "enabled": true, "bg_blur": 0.6, "neon_outline": 0.7 },
              "overlay_layers": [
                { "id": "ov_1", "type": "smoke", "blend_mode": "add", "opacity": 0.65, "start_ms": 0, "duration_ms": 1500 }
              ],
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "visual_effects": [ { "id": "pfx1", "type": "glitch", "start_ms": 0, "duration_ms": 800, "intensity": 70 } ],
                  "overlay_layers": [ { "id": "pov1", "type": "film_burn", "blend_mode": "screen", "opacity": 0.8, "start_ms": 0, "duration_ms": 800 } ]
                }
              ]
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${r1.warnings}", r1.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 5_000L).updatedSnapshot
        val plan = s1.activeEffectsPlan!!

        assertEquals(2, plan.visualEffects.size)
        assertEquals("smooth_bloom", plan.visualEffects[0].type)
        assertEquals("scene", plan.visualEffects[0].scope)
        assertEquals(2, plan.visualEffects[0].laneIndex)
        assertEquals("subject", plan.visualEffects[1].scope)
        assertTrue(plan.subjectFx.enabled)

        // smooth_bloom actually evaluates non-zero bloom on GPU eval!
        val eval = EffectsMotionEngine.evaluate(plan, 500L)
        assertTrue("Expected smooth_bloom to evaluate bloom > 0.3, got ${eval.bloom}", eval.bloom > 0.3f)

        // Inspector preserves overlay blend_mode & opacity (no duplicate key overwrite!) and exposes scope/subject_fx
        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s1), 0L, setOf("effects", "pip"))
        assertTrue(insp.contains("\"blend_mode\": \"add\"") || insp.contains("\"blend_mode\":\"add\""))
        assertTrue(insp.contains("\"scope\": \"subject\"") || insp.contains("\"scope\":\"subject\""))
        assertTrue(insp.contains("\"subject_fx\""))
        assertEquals(1, s1.pipClips[0].effectsPlan!!.visualEffects.size)
        assertEquals(1, s1.pipClips[0].effectsPlan!!.overlayLayers.size)

        // Pass 2: Turn subject_fx OFF via enabled=false + clear visual_effects & overlay_layers in merge mode
        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "subject_fx": { "enabled": false },
              "timeline_ops": [
                { "op": "clear_visual_effects" },
                { "op": "clear_overlay_layers" }
              ],
              "pip_ops": [
                { "pip_id": "pip_1", "clear_visual_effects": true, "clear_overlay_layers": true }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertFalse(s2.activeEffectsPlan!!.subjectFx.enabled)
        assertTrue(s2.activeEffectsPlan!!.visualEffects.isEmpty())
        assertTrue(s2.activeEffectsPlan!!.overlayLayers.isEmpty())
        assertTrue(s2.pipClips[0].effectsPlan!!.visualEffects.isEmpty())
        assertTrue(s2.pipClips[0].effectsPlan!!.overlayLayers.isEmpty())
    }
}
