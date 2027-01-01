package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2TimelineAndBeatsTest {

    @Test
    fun customTransitionsWithAtMsAreMaterializedAndReportedByInspector() {
        val snap = EditSnapshot(
            videoClips = listOf(
                VideoClipItem(id = "v0", uriString = "file:///0.mp4", label = "C0", durationMs = 4000L),
                VideoClipItem(id = "v1", uriString = "file:///1.mp4", label = "C1", durationMs = 4000L)
            )
        )
        val raw = """
            {
              "mode": "merge",
              "custom_transitions": [
                {
                  "id": "tr_whip_flash",
                  "name": "Whip Flash",
                  "at_ms": 4000,
                  "duration_ms": 380,
                  "intensity": 0.9,
                  "base_style": "whip_pan",
                  "flash_strength": 0.7
                }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(raw) as SanitizeResult.Success
        assertEquals(1, parsed.spec.transitions.size)
        val compiled = MakeEffectsCompiler.compile(snap, parsed.spec, raw, emptyList(), 8000L)
        assertEquals(1, compiled.updatedSnapshot.activeEffectsPlan?.transitions?.size)

        val insp = AiProjectInspector.buildStatusJson(
            StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = compiled.updatedSnapshot),
            0L,
            setOf("effects")
        )
        assertTrue("Expected transitions_count=1 in inspector: $insp", insp.contains("\"transitions_count\":1") || insp.contains("\"transitions_count\": 1"))
    }

    @Test
    fun clipIndexZeroPreservesExplicitTimestampsForCombosAndAdjustments() {
        val snap = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "v0", uriString = "file:///0.mp4", label = "C0", durationMs = 8000L))
        )
        val raw = """
            {
              "mode": "replace",
              "combo_animations": [
                { "id": "cb1", "type": "zoom_punch", "clip_index": 0, "start_ms": 3230, "duration_ms": 450 },
                { "id": "cb2", "type": "shake_hit", "clip_index": 0, "start_ms": 4180, "duration_ms": 400 }
              ],
              "adjustment_layers": [
                { "id": "adj1", "label": "Intro High-Contrast Silhouette Look", "clip_index": 0, "start_ms": 0, "duration_ms": 2280, "contrast": 0.4 },
                { "id": "adj2", "label": "Mid Warm Glow", "clip_index": 0, "start_ms": 2280, "duration_ms": 950, "temperature": 0.3 }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(raw) as SanitizeResult.Success
        val compiled = MakeEffectsCompiler.compile(snap, parsed.spec, raw, emptyList(), 8000L)
        val plan = compiled.updatedSnapshot.activeEffectsPlan!!

        val combos = plan.comboAnimations.associateBy { it.id }
        assertEquals(3230L, combos["cb1"]!!.startMs)
        assertEquals(450L, combos["cb1"]!!.durationMs)
        assertEquals(4180L, combos["cb2"]!!.startMs)
        assertEquals(400L, combos["cb2"]!!.durationMs)

        val adjs = plan.adjustmentLayers.associateBy { it.id }
        assertEquals(0L, adjs["adj1"]!!.startMs)
        assertEquals(2280L, adjs["adj1"]!!.durationMs)
        assertEquals("Intro High-Contrast Silhouette Look", adjs["adj1"]!!.label)
        assertEquals(2280L, adjs["adj2"]!!.startMs)
        assertEquals(950L, adjs["adj2"]!!.durationMs)
    }

    @Test
    fun replaceModePreservesPerClipFlipExactTextIdsAndInspectorPrecision() {
        val snap = EditSnapshot(
            videoClips = listOf(
                VideoClipItem(id = "v0", uriString = "file:///0.mp4", label = "C0", durationMs = 5000L, flipX = true, canvasPanX = 0.025f)
            )
        )
        val raw = """
            {
              "mode": "replace",
              "reset_timeline": false,
              "canvas_ops": { "aspect_ratio": "9:16", "fit_mode": "fill" },
              "kinetic_texts": [
                { "id": "txt_s1_oye", "text": "OYE!", "start_ms": 500, "duration_ms": 1200, "x": 0.175, "y": 0.5 }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(raw) as SanitizeResult.Success
        val compiled = MakeEffectsCompiler.compile(snap, parsed.spec, raw, emptyList(), 5000L)
        val out = compiled.updatedSnapshot

        assertTrue("Per-clip flipX must survive mode=replace when reset_timeline=false", out.videoClips[0].flipX)
        assertEquals("txt_s1_oye", out.textClips[0].id)

        val insp = AiProjectInspector.buildStatusJson(
            StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = out),
            0L,
            setOf("timeline", "text")
        )
        assertTrue("Expected 0.025 preserved in inspector: $insp", insp.contains("0.025"))
        assertTrue("Expected 0.175 preserved in inspector: $insp", insp.contains("0.175"))
    }
}
