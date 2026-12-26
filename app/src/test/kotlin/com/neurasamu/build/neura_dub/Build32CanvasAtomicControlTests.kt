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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build32CanvasAtomicControlTests {

    private fun baseProject(): StudioProject {
        val c0 = VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "Clip 0", durationMs = 4_000L, width = 1920, height = 1080)
        val c1 = VideoClipItem(id = "c1", uriString = "file:///1.mp4", label = "Clip 1", durationMs = 4_000L, width = 1080, height = 1920)
        return StudioProject(
            id = "p_canvas",
            title = "CanvasTest",
            mode = ProjectMode.VIDEO,
            durationMs = 8_000L,
            editState = EditSnapshot(videoClips = listOf(c0, c1))
        )
    }

    @Test
    fun canvasPerClipFramingZoomSliderAlignAndApplyAllWork100Percent() {
        val proj = baseProject()
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "canvas_ops": {
                "preset_id": "tiktok_9_16",
                "clip_index": 0,
                "zoom_slider": 50,
                "align": "top",
                "mirror_edges": true,
                "bg_mode": "gradient",
                "bg_color": "#112233",
                "bg_gradient_end": "#445566",
                "watermark": { "enabled": false, "x": 0.8, "y": 0.1, "scale": 1.4, "opacity": 0.5 }
              }
            }
        """.trimIndent()

        val parsed = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        val s1 = MakeEffectsCompiler.compile(proj.editState, parsed.spec, json1, emptyList(), 8_000L).updatedSnapshot

        assertEquals("tiktok_9_16", s1.canvasPresetId)
        assertEquals("9:16", s1.aspectRatio)
        assertEquals("gradient", s1.canvasBgMode)
        assertEquals(0xFF112233L, s1.canvasBgColorHex)
        assertEquals(0xFF445566L, s1.canvasBgGradientEndHex)
        assertTrue(s1.canvasMirrorEdges)
        assertFalse(s1.watermarkEnabled)
        assertEquals(0.8f, s1.watermarkX, 0.01f)
        // Clip 0 got zoom_slider=50 -> zoom=2.0f and top edge-align panY != 0; Clip 1 stayed untouched at 1.0f!
        assertEquals(2.0f, s1.videoClips[0].canvasZoom, 0.01f)
        assertTrue(s1.videoClips[0].canvasPanY != 0f)
        assertEquals(1.0f, s1.videoClips[1].canvasZoom, 0.01f)

        // Pass 2: Turn mirror_edges OFF + apply_canvas_to_all from clip 0 -> clip 1!
        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "canvas_ops": { "mirror_edges": false, "clear_bg": true },
              "timeline_ops": [{ "op": "apply_canvas_to_all", "clip_index": 0 }]
            }
        """.trimIndent()
        val parsed2 = MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success
        val s2 = MakeEffectsCompiler.compile(s1, parsed2.spec, json2, emptyList(), 8_000L).updatedSnapshot
        assertFalse(s2.canvasMirrorEdges)
        assertFalse(s2.activeEffectsPlan?.motionTile == true)
        assertEquals("black", s2.canvasBgMode)
        assertEquals(2.0f, s2.videoClips[1].canvasZoom, 0.01f)
        assertEquals(s2.videoClips[0].canvasPanY, s2.videoClips[1].canvasPanY, 0.001f)

        // Pass 3: Reset canvas framing on all clips
        val json3 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [{ "op": "reset_canvas_framing", "clip_index": -1 }]
            }
        """.trimIndent()
        val parsed3 = MakeEffectsSanitizer.parseAndSanitize(json3) as SanitizeResult.Success
        val s3 = MakeEffectsCompiler.compile(s2, parsed3.spec, json3, emptyList(), 8_000L).updatedSnapshot
        assertEquals(1.0f, s3.videoClips[0].canvasZoom, 0.001f)
        assertEquals(0f, s3.videoClips[0].canvasPanY, 0.001f)
        assertEquals(1.0f, s3.videoClips[1].canvasZoom, 0.001f)

        // Inspector exposes full atomic Canvas + Watermark + per-clip framing state
        val inspectOut = AiProjectInspector.buildStatusJson(proj.copy(editState = s1), 0L, setOf("canvas", "timeline"))
        assertTrue(inspectOut.contains("\"preset_id\": \"tiktok_9_16\""))
        assertTrue(inspectOut.contains("\"mirror_edges\": true"))
        assertTrue(inspectOut.contains("\"watermark\""))
        assertTrue(inspectOut.contains("\"zoom_slider\""))
    }
}
