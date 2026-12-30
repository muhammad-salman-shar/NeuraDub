package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.AiProjectInspector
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

class Build43Phase1StabilityAndHonestyTests {

    @Test
    fun pipOpsAndPipKeyframesBothApplyTogetherWithoutDroppingPipOps() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 8_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p1.png", isPhoto = true, startTimeMs = 3040L, durationMs = 3000L, laneIndex = 0, x = 0.5f, y = 0.5f, widthFrac = 0.4f))
        )
        val json = """
            {
              "schema_version": 4,
              "mode": "merge",
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "start_ms": 1200,
                  "duration_ms": 1800,
                  "lane_index": 2,
                  "x": 0.25,
                  "y": 0.72,
                  "width_frac": 0.65,
                  "visual_effects": [ { "id": "pfx_1", "type": "glow", "start_ms": 0, "duration_ms": 1800, "intensity": 70 } ]
                }
              ],
              "pip_keyframes": [
                {
                  "pip_id": "pip_1",
                  "keyframes": [
                    { "property": "pos_x", "time_ms": 0, "value": 0.2 },
                    { "property": "pos_x", "time_ms": 900, "value": 0.5 }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(json) as SanitizeResult.Success
        val res = MakeEffectsCompiler.compile(base, parsed.spec, json, emptyList(), 8_000L)
        val pip = res.updatedSnapshot.pipClips[0]
        assertEquals(1200L, pip.startTimeMs)
        assertEquals(1800L, pip.durationMs)
        assertEquals(2, pip.laneIndex)
        assertEquals(0.25f, pip.x, 0.01f)
        assertEquals(0.72f, pip.y, 0.01f)
        assertEquals(0.65f, pip.widthFrac, 0.01f)
        assertEquals(1, pip.effectsPlan!!.visualEffects.size)
        assertTrue(pip.keyframeChannels.isNotEmpty())

        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = res.updatedSnapshot), 0L, setOf("pip"))
        assertTrue(insp.contains("\"transform_keyframes_count\": 2") || insp.contains("\"transform_keyframes_count\":2"))
        assertTrue(insp.contains("\"pfx_1\""))
    }

    @Test
    fun mergeModeCanvasOpsPreservesExistingPerClipCameraAndFlips() {
        val c0 = VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 4_000L, canvasZoom = 1.6f, canvasPanY = -0.25f, flipX = true)
        val c1 = VideoClipItem(id = "c1", uriString = "file:///1.mp4", label = "C1", durationMs = 4_000L, canvasZoom = 1.0f, canvasPanY = 0f, flipX = false)
        val base = EditSnapshot(videoClips = listOf(c0, c1))
        val json = """
            {
              "schema_version": 4,
              "mode": "merge",
              "canvas_ops": { "aspect_ratio": "9:16", "zoom": 1.0, "pan_y": 0.0, "flip_horizontal": false }
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(json) as SanitizeResult.Success
        val res = MakeEffectsCompiler.compile(base, parsed.spec, json, emptyList(), 8_000L)
        assertEquals(1.6f, res.updatedSnapshot.videoClips[0].canvasZoom, 0.01f)
        assertEquals(-0.25f, res.updatedSnapshot.videoClips[0].canvasPanY, 0.01f)
        assertTrue(res.updatedSnapshot.videoClips[0].flipX)
        assertTrue(res.warnings.any { it.contains("preserved custom per-clip camera/flip") })
    }

    @Test
    fun overlaySmartBlendZeroFlashFadeFrameAccurateDurAndFullInspector() {
        val vfxEntries = (0 until 37).joinToString(",") { i ->
            """{ "id": "fx_$i", "type": "shake", "start_ms": ${i * 100}, "duration_ms": 50, "intensity": 40 }"""
        }
        val json = """
            {
              "schema_version": 4,
              "mode": "replace",
              "visual_effects": [ $vfxEntries ],
              "transitions": [ { "id": "tr_1", "type": "whip_pan", "at_ms": 2000, "duration_ms": 300 } ],
              "adjustment_layers": [
                { "id": "adj_1", "start_ms": 0, "duration_ms": 1500, "contrast": 0.4, "sharpen": 0.6, "vignette": 0.35 }
              ],
              "overlay_layers": [
                { "id": "ov_flash", "type": "solid_color", "color": "#FFFFFF", "start_ms": 500, "duration_ms": 17, "width_frac": 0.5, "height_frac": 1.0 },
                { "id": "ov_black", "type": "solid_color", "color": "#000000", "start_ms": 800, "duration_ms": 600 }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(json) as SanitizeResult.Success
        val snap = MakeEffectsCompiler.compile(
            EditSnapshot(videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 6_000L))),
            parsed.spec, json, emptyList(), 6_000L
        ).updatedSnapshot

        val plan = snap.activeEffectsPlan!!
        assertEquals(37, plan.visualEffects.size)
        val flash = plan.overlayLayers.first { it.id == "ov_flash" }
        assertEquals(17L, flash.durationMs)
        assertEquals(0L, flash.fadeInMs)
        assertEquals(0L, flash.fadeOutMs)
        assertEquals("normal", flash.blendMode)
        val black = plan.overlayLayers.first { it.id == "ov_black" }
        assertEquals("normal", black.blendMode)
        assertEquals(0L, black.fadeInMs)

        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = snap), 0L, setOf("all"))
        assertTrue("Inspector must not truncate FX #36", insp.contains("\"fx_36\""))
        assertTrue("Inspector must report transitions", insp.contains("\"transitions_count\": 1") || insp.contains("\"transitions_count\":1"))
        assertTrue("Inspector must report tr_1", insp.contains("\"tr_1\""))
        assertTrue("Inspector must report adjustment contrast", insp.contains("\"contrast\": 0.4") || insp.contains("\"contrast\":0.4"))
        assertTrue("Inspector must report adjustment sharpen", insp.contains("\"sharpen\": 0.6") || insp.contains("\"sharpen\":0.6"))
        assertTrue("Inspector must report overlay fade_in_ms", insp.contains("\"fade_in_ms\": 0") || insp.contains("\"fade_in_ms\":0"))
    }
}
