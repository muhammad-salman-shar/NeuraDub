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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Build38CutoutAtomicControlTests {

    @Test
    fun chromaKeyPartialUpdatesResetCutoutClearAndPipParityWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L, cutoutPath = "/tmp/c.webp"))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "set_clip_chroma_key", "clip_index": 0, "enabled": true, "color": "#0000FF", "strength": 0.65, "feather": 0.40, "shadow": 0.50, "spill": 0.70 }
              ],
              "cutout_reveals": [
                { "id": "cut_0", "clip_index": 0, "start_ms": 0, "duration_ms": 3000, "reveal_style": "clean_person" }
              ],
              "pip_ops": [
                {
                  "pip_id": "pip_1",
                  "chroma_key": { "enabled": true, "color": "#00FF00", "strength": 0.55, "shadow": 0.45 }
                }
              ]
            }
        """.trimIndent()
        val s1 = MakeEffectsCompiler.compile(
            base,
            (MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success).spec,
            json1, emptyList(), 5_000L
        ).updatedSnapshot

        assertTrue(s1.videoClips[0].chromaKeyEnabled)
        assertEquals(0xFF0000FFL, s1.videoClips[0].chromaKeyColorHex)
        assertEquals(0.65f, s1.videoClips[0].chromaKeyStrength, 0.01f)
        assertEquals(0.50f, s1.videoClips[0].chromaKeyShadow, 0.01f)
        assertEquals(1, s1.activeEffectsPlan!!.cutoutReveals.size)
        assertTrue(s1.pipClips[0].chromaKeyEnabled)
        assertEquals(0.55f, s1.pipClips[0].chromaKeyStrength, 0.01f)

        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "set_clip_chroma_key", "clip_index": 0, "spill": 0.90 }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals(0xFF0000FFL, s2.videoClips[0].chromaKeyColorHex)
        assertEquals(0.65f, s2.videoClips[0].chromaKeyStrength, 0.01f)
        assertEquals(0.90f, s2.videoClips[0].chromaKeySpill, 0.01f)

        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s2), 0L, setOf("cutout"))
        assertTrue(insp.contains("\"shadow\": 0.5") || insp.contains("\"shadow\":0.5"))
        assertTrue(insp.contains("\"has_cutout\": true") || insp.contains("\"has_cutout\":true"))

        val json3 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "reset_clip_chroma_key", "clip_index": 0 },
                { "op": "clear_cutouts", "clip_index": 0 }
              ],
              "pip_ops": [
                { "pip_id": "pip_1", "reset_chroma_key": true, "clear_cutout": true }
              ]
            }
        """.trimIndent()
        val s3 = MakeEffectsCompiler.compile(
            s2,
            (MakeEffectsSanitizer.parseAndSanitize(json3) as SanitizeResult.Success).spec,
            json3, emptyList(), 5_000L
        ).updatedSnapshot
        assertFalse(s3.videoClips[0].chromaKeyEnabled)
        assertTrue(s3.activeEffectsPlan!!.cutoutReveals.isEmpty())
        assertFalse(s3.pipClips[0].chromaKeyEnabled)
        assertNull(s3.pipClips[0].cutoutPath)
    }
}
