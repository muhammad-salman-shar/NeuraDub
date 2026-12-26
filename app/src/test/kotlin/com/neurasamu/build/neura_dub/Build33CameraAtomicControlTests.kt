package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build33CameraAtomicControlTests {

    @Test
    fun cameraFullZoomRangeAutoBlurToggleResetAndClearKeyframesWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(
                VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)
            )
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "auto_motion_blur": true,
              "shutter_angle": 270,
              "perspective_fov": 65,
              "timeline_ops": [
                { "op": "set_clip_camera", "clip_index": 0, "pan_x": 0.4, "pan_y": -0.3, "zoom": 4.2, "rotation_deg": -45 }
              ],
              "camera_keyframes": [
                { "id": "kf_a", "time_ms": 0, "scale": 0.25, "pan_x": -0.5, "rotation": 15, "rotate_x": 20, "rotate_y": -15 },
                { "id": "kf_b", "time_ms": 2000, "scale": 4.5, "pan_x": 0.5, "rotation": -30 }
              ]
            }
        """.trimIndent()

        val s1 = MakeEffectsCompiler.compile(
            base,
            (MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success).spec,
            json1, emptyList(), 5_000L
        ).updatedSnapshot

        assertEquals(4.2f, s1.videoClips[0].canvasZoom, 0.01f)
        assertEquals(-45f, s1.videoClips[0].canvasRotationDeg, 0.1f)
        assertTrue(s1.activeEffectsPlan!!.autoMotionBlur)
        assertEquals(270f, s1.activeEffectsPlan!!.shutterAngle, 0.1f)
        assertEquals(65f, s1.activeEffectsPlan!!.perspectiveFov, 0.1f)
        assertEquals(2, s1.activeEffectsPlan!!.cameraKeyframes.size)
        // Full 0.1..5.0 scale range preserved in both sanitizer and evaluator
        assertEquals(0.25f, EffectsMotionEngine.evaluate(s1.activeEffectsPlan!!, 0L).scale, 0.02f)
        assertEquals(4.5f, EffectsMotionEngine.evaluate(s1.activeEffectsPlan!!, 2000L).scale, 0.02f)

        // Pass 2: Turn auto_motion_blur OFF, reset_clip_camera, clear_camera_keyframes
        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "auto_motion_blur": false,
              "timeline_ops": [
                { "op": "reset_clip_camera", "clip_index": 0 },
                { "op": "clear_camera_keyframes" }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot

        assertFalse(s2.activeEffectsPlan!!.autoMotionBlur)
        assertEquals(1.0f, s2.videoClips[0].canvasZoom, 0.01f)
        assertEquals(0f, s2.videoClips[0].canvasPanX, 0.01f)
        assertEquals(0f, s2.videoClips[0].canvasRotationDeg, 0.01f)
        assertTrue(s2.activeEffectsPlan!!.cameraKeyframes.isEmpty())
    }

    @Test
    fun pipCameraAndInspectorPerspectiveFovWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L))
        )
        val json = """
            {
              "schema_version": 4,
              "mode": "merge",
              "perspective_fov": 72,
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "camera": {
                    "pan_x": 0.25,
                    "pan_y": -0.15,
                    "zoom": 2.4,
                    "rotation_deg": 35,
                    "camera_keyframes": [
                      { "id": "pk1", "time_ms": 0, "scale": 1.0 },
                      { "id": "pk2", "time_ms": 1500, "scale": 3.5 }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val res = MakeEffectsSanitizer.parseAndSanitize(json) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${res.warnings}", res.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, res.spec, json, emptyList(), 5_000L).updatedSnapshot
        val pip = s1.pipClips[0]
        assertEquals(0.25f, pip.canvasPanX, 0.01f)
        assertEquals(-0.15f, pip.canvasPanY, 0.01f)
        assertEquals(2.4f, pip.canvasZoom, 0.01f)
        assertEquals(35f, pip.canvasRotationDeg, 0.1f)
        assertEquals(2, pip.effectsPlan!!.cameraKeyframes.size)

        val proj = StudioProject(id = "p1", title = "Test", mode = ProjectMode.VIDEO, editState = s1)
        val insp = AiProjectInspector.buildStatusJson(proj, 0L, setOf("camera"))
        assertTrue(insp.contains("\"perspective_fov\": 72.0") || insp.contains("\"perspective_fov\":72.0"))
        assertTrue(insp.contains("\"keyframes_count\": 2") || insp.contains("\"keyframes_count\":2"))

        val jsonReset = """
            {
              "schema_version": 4,
              "mode": "merge",
              "pip_ops": [
                { "pip_id": "pip_1", "reset_camera": true, "clear_camera_keyframes": true }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(jsonReset) as SanitizeResult.Success).spec,
            jsonReset, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals(1.0f, s2.pipClips[0].canvasZoom, 0.01f)
        assertEquals(0f, s2.pipClips[0].canvasPanX, 0.01f)
        assertTrue(s2.pipClips[0].effectsPlan!!.cameraKeyframes.isEmpty())
    }
}
