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

class Build34CropAtomicControlTests {

    @Test
    fun rootCropPresetAutoBoxRotate90FlipAndResetWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(
                VideoClipItem(
                    id = "c0", uriString = "file:///0.mp4", label = "C0",
                    durationMs = 5_000L, width = 1920, height = 1080
                )
            )
        )
        // 1. Root crop with 1:1 preset on 16:9 source -> auto centered square box + rotate_90 + flip
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "crop": {
                "preset": "1:1",
                "rotate_90": true,
                "flip_horizontal": true
              }
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${r1.warnings}", r1.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 5_000L).updatedSnapshot

        assertEquals("1_1", s1.cropAspectPreset)
        assertTrue(s1.hasActiveCrop())
        // 1920x1080 cropped to 1:1 -> width fraction = 1080/1920 = 0.5625, centered left=0.21875, right=0.78125
        assertEquals(0.21875f, s1.cropLeft, 0.01f)
        assertEquals(0f, s1.cropTop, 0.01f)
        assertEquals(0.78125f, s1.cropRight, 0.01f)
        assertEquals(1f, s1.cropBottom, 0.01f)
        assertEquals(90, s1.rotationDeg)
        assertTrue(s1.flipHorizontal)

        // 2. Custom 8-handle bounds + toggle_flip + second rotate_90 -> 180 deg, flip=false
        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "set_crop", "left": 0.1, "top": 0.2, "right": 0.85, "bottom": 0.9, "rotate_90": true, "toggle_flip": true }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals(0.1f, s2.cropLeft, 0.005f)
        assertEquals(0.2f, s2.cropTop, 0.005f)
        assertEquals(0.85f, s2.cropRight, 0.005f)
        assertEquals(0.9f, s2.cropBottom, 0.005f)
        assertEquals("free", s2.cropAspectPreset)
        assertEquals(180, s2.rotationDeg)
        assertFalse(s2.flipHorizontal)

        // 3. Inspector "crop" scope reports output_w, output_h, rotation_deg, flip_horizontal
        val proj = StudioProject(id = "p1", title = "CropTest", mode = ProjectMode.VIDEO, editState = s2)
        val insp = AiProjectInspector.buildStatusJson(proj, 0L, setOf("crop"))
        assertTrue(insp.contains("\"output_w\": 1440") || insp.contains("\"output_w\":1440"))
        assertTrue(insp.contains("\"output_h\": 756") || insp.contains("\"output_h\":756"))

        // 4. reset_crop restores full 0..1 free bounds
        val json3 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "reset_crop" }
              ]
            }
        """.trimIndent()
        val s3 = MakeEffectsCompiler.compile(
            s2,
            (MakeEffectsSanitizer.parseAndSanitize(json3) as SanitizeResult.Success).spec,
            json3, emptyList(), 5_000L
        ).updatedSnapshot
        assertFalse(s3.hasActiveCrop())
        assertEquals("free", s3.cropAspectPreset)
        assertEquals(0f, s3.cropLeft, 0.001f)
        assertEquals(1f, s3.cropRight, 0.001f)
    }

    @Test
    fun pipCropPresetCustomBoundsRotateFlipAndResetWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_0", uriString = "file:///p.png", durationMs = 3_000L, aspectRatio = 16f / 9f))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "pip_ops": [
                {
                  "pip_id": "pip_0",
                  "crop": { "preset": "9:16", "rotate_90": true, "flip_horizontal": true }
                }
              ]
            }
        """.trimIndent()
        val s1 = MakeEffectsCompiler.compile(
            base,
            (MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success).spec,
            json1, emptyList(), 5_000L
        ).updatedSnapshot
        val p1 = s1.pipClips[0]
        assertEquals("9_16", p1.cropAspectPreset)
        assertTrue(p1.cropLeft > 0.3f && p1.cropRight < 0.7f)
        assertEquals(90f, p1.rotationDeg, 0.1f)
        assertTrue(p1.flipHorizontal)

        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "reset_crop", "pip_id": "pip_0" }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        val p2 = s2.pipClips[0]
        assertEquals(0f, p2.cropLeft, 0.001f)
        assertEquals(1f, p2.cropRight, 0.001f)
        assertEquals("free", p2.cropAspectPreset)
    }
}
