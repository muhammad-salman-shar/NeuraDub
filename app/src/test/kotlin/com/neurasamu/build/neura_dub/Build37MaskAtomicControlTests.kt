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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build37MaskAtomicControlTests {

    @Test
    fun mainAndPipMaskAllControlsResetClearAndInspectorWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "mask": {
                "id": "m_main",
                "shape": "rect",
                "x": 0.4,
                "y": 0.6,
                "width": 1.2,
                "height": 0.8,
                "rotation_deg": 25,
                "feather": 0.35,
                "corner_radius": 0.22,
                "invert": true,
                "mask_space": "world",
                "start_ms": 0,
                "duration_ms": 4000
              },
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "mask": { "shape": "heart", "feather": 0.2, "x": 0.45, "y": 0.55, "rotation_deg": -15, "space": "world" },
                  "mask_layers": [ { "id": "pm1", "shape": "star", "feather": 0.15, "start_ms": 0, "duration_ms": 2000 } ]
                }
              ]
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${r1.warnings}", r1.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 5_000L).updatedSnapshot

        val m = s1.activeEffectsPlan!!.maskLayers.single()
        assertEquals("rect", m.shape)
        assertEquals(1.2f, m.width, 0.01f)
        assertEquals(0.22f, m.cornerRadius, 0.01f)
        assertTrue(m.invert)
        assertEquals("world", m.maskSpace)

        val p1 = s1.pipClips[0]
        assertEquals("heart", p1.maskShape)
        assertEquals(0.2f, p1.maskFeather, 0.01f)
        assertEquals(-15f, p1.maskRotationDeg, 0.1f)
        assertEquals("world", p1.maskSpace)
        assertEquals(1, p1.effectsPlan!!.maskLayers.size)

        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s1), 0L, setOf("mask"))
        assertTrue(insp.contains("\"corner_radius\": 0.22") || insp.contains("\"corner_radius\":0.22"))
        assertTrue(insp.contains("\"invert\": true") || insp.contains("\"invert\":true"))
        assertTrue(insp.contains("\"shape\": \"heart\"") || insp.contains("\"shape\":\"heart\""))

        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [ { "op": "reset_mask" } ],
              "pip_ops": [ { "pip_id": "pip_1", "reset_mask": true, "clear_masks": true } ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals(0.5f, s2.activeEffectsPlan!!.maskLayers[0].x, 0.01f)
        assertFalse(s2.activeEffectsPlan!!.maskLayers[0].invert)
        assertEquals("none", s2.pipClips[0].maskShape)
        assertTrue(s2.pipClips[0].effectsPlan!!.maskLayers.isEmpty())

        val json3 = """{ "schema_version": 4, "mode": "merge", "mask": { "shape": "none" } }"""
        val s3 = MakeEffectsCompiler.compile(
            s2,
            (MakeEffectsSanitizer.parseAndSanitize(json3) as SanitizeResult.Success).spec,
            json3, emptyList(), 5_000L
        ).updatedSnapshot
        assertTrue(s3.activeEffectsPlan!!.maskLayers.isEmpty())
    }
}
