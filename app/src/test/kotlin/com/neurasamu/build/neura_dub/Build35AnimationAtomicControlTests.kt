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
import org.junit.Assert.assertTrue
import org.junit.Test

class Build35AnimationAtomicControlTests {

    @Test
    fun animationIntensityUiScalePhaseOutAndClearWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "combo_animations": [
                { "id": "a_in", "type": "zoom_burst", "phase": "in", "start_ms": 0, "duration_ms": 600, "intensity": 80, "lane_index": 1 },
                { "id": "a_out", "type": "zoom_burst", "phase": "out", "start_ms": 2000, "duration_ms": 600, "intensity": 0.9 }
              ],
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "animation_in": "pop",
                  "animation_out": "fade",
                  "combo_animations": [
                    { "id": "pa1", "type": "spin", "phase": "combo", "start_ms": 100, "duration_ms": 500, "intensity": 75 }
                  ]
                }
              ]
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 5_000L).updatedSnapshot
        val plan = s1.activeEffectsPlan!!

        assertEquals(2, plan.comboAnimations.size)
        // Stored on UI 0..100 scale (both 80 and 0.9 -> 90 normalized cleanly!)
        assertEquals(80f, plan.comboAnimations[0].intensity, 0.1f)
        assertEquals(1, plan.comboAnimations[0].laneIndex)
        assertEquals(90f, plan.comboAnimations[1].intensity, 0.1f)
        assertEquals("out", plan.comboAnimations[1].phase)

        // Phase IN peaks near start and settles near end; Phase OUT starts settled and peaks near end!
        val inStart = EffectsMotionEngine.evaluate(plan, 20L).scale
        val inEnd = EffectsMotionEngine.evaluate(plan, 580L).scale
        assertTrue("Expected IN zoom_burst to peak at start ($inStart > $inEnd)", inStart > inEnd + 0.1f)

        val outStart = EffectsMotionEngine.evaluate(plan, 2020L).scale
        val outEnd = EffectsMotionEngine.evaluate(plan, 2580L).scale
        assertTrue("Expected OUT zoom_burst to peak at exit ($outEnd > $outStart)", outEnd > outStart + 0.1f)

        // PiP animations parity
        assertEquals("pop", s1.pipClips[0].animationIn)
        assertEquals("fade", s1.pipClips[0].animationOut)
        assertEquals(1, s1.pipClips[0].effectsPlan!!.comboAnimations.size)

        // Inspector animation scope exposes phase, intensity, lane_index
        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s1), 0L, setOf("animation"))
        assertTrue(insp.contains("\"phase\": \"out\"") || insp.contains("\"phase\":\"out\""))
        assertTrue(insp.contains("\"intensity\": 80.0") || insp.contains("\"intensity\":80.0"))

        // Clear animations in merge mode
        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [ { "op": "clear_combo_animations" } ],
              "pip_ops": [ { "pip_id": "pip_1", "clear_combo_animations": true } ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertTrue(s2.activeEffectsPlan!!.comboAnimations.isEmpty())
        assertTrue(s2.pipClips[0].effectsPlan!!.comboAnimations.isEmpty())
    }
}
