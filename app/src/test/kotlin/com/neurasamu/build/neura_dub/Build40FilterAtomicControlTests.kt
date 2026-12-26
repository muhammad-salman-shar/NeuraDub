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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Build40FilterAtomicControlTests {

    @Test
    fun filterPresetPartialUpdateHsl8Curves5LutResetAndPipFilterWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "filter": {
                "preset": "cinematic",
                "filter_strength": 0.75,
                "brightness": 0.2,
                "hsl_hue": [0.1, -0.2, 0, 0, 0.3, 0, 0, 0],
                "curve_master": [0.0, 0.2, 0.55, 0.85, 1.0],
                "lut_path": "/data/luts/teal_orange.cube",
                "lut_name": "TealOrange",
                "lut_strength": 0.6
              },
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "filter_preset": "anime",
                  "adjustment_layers": [ { "id": "pa1", "contrast": 0.3, "start_ms": 0, "duration_ms": 2000 } ]
                }
              ]
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${r1.warnings}", r1.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 5_000L).updatedSnapshot

        assertEquals("cinematic", s1.filterPresetId)
        assertEquals(0.75f, s1.filterStrength, 0.01f)
        assertEquals(0.1f, s1.hslHue[0], 0.01f)
        assertEquals(-0.2f, s1.hslHue[1], 0.01f)
        assertEquals(0.55f, s1.curveMaster[2], 0.01f)
        assertEquals("/data/luts/teal_orange.cube", s1.lutPath)
        assertEquals(0.6f, s1.lutStrength, 0.01f)
        assertEquals("anime", s1.pipClips[0].filterPresetId)
        assertEquals(1, s1.pipClips[0].effectsPlan!!.adjustmentLayers.size)

        val json2 = """{ "schema_version": 4, "mode": "merge", "filter": { "vignette": 0.45 } }"""
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals("cinematic", s2.filterPresetId)
        assertEquals(0.45f, s2.vignette, 0.01f)
        assertEquals(0.55f, s2.curveMaster[2], 0.01f)
        assertEquals("/data/luts/teal_orange.cube", s2.lutPath)

        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s2), 0L, setOf("filter"))
        assertTrue(insp.contains("\"preset_id\": \"cinematic\"") || insp.contains("\"preset_id\":\"cinematic\""))
        assertTrue(insp.contains("\"curves_modified\": true") || insp.contains("\"curves_modified\":true"))
        assertTrue(insp.contains("TealOrange"))

        val json3 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [ { "op": "reset_filter" }, { "op": "clear_adjustment_layers" } ],
              "pip_ops": [ { "pip_id": "pip_1", "clear_adjustment_layers": true } ]
            }
        """.trimIndent()
        val s3 = MakeEffectsCompiler.compile(
            s2,
            (MakeEffectsSanitizer.parseAndSanitize(json3) as SanitizeResult.Success).spec,
            json3, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals("original", s3.filterPresetId)
        assertEquals(0f, s3.vignette, 0.001f)
        assertNull(s3.lutPath)
        assertEquals("original", s3.pipClips[0].filterPresetId)
        assertTrue(s3.pipClips[0].effectsPlan!!.adjustmentLayers.isEmpty())
    }
}
