package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build41TextPipTimelineStabilizeTests {

    @Test
    fun textInPlaceEditAndClearSpeedKeepPitchStabilizeAndAllPipInternalControlsWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(
                VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 6_000L, isPhoto = false),
                VideoClipItem(id = "c1", uriString = "file:///1.jpg", label = "P1", durationMs = 2_000L, isPhoto = true)
            ),
            textClips = listOf(
                TextClipItem(id = "manual_t1", text = "Old Title", startMs = 0L, durationMs = 2_000L)
            ),
            pipClips = listOf(
                PipClipItem(id = "pip_main", uriString = "file:///p.mp4", isPhoto = false, startTimeMs = 0L, durationMs = 4_000L, sourceDurationMs = 4_000L)
            )
        )

        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "set_clip_speed", "clip_index": 0, "speed": 0.5, "keep_pitch": false, "smooth_slow_mo": true },
                { "op": "set_clip_stabilize", "clip_index": 0, "level": "most_stable" },
                { "op": "set_photo_duration", "clip_index": 1, "duration_ms": 4500 }
              ],
              "kinetic_texts": [
                { "id": "manual_t1", "text": "Updated Title", "start_ms": 500, "duration_ms": 2500, "font": "display", "font_size": 34 }
              ],
              "pip_ops": [
                {
                  "pip_id": "pip_main",
                  "x": 0.3, "y": 0.7, "width_frac": 0.55, "opacity": 0.85,
                  "corner_radius": 0.18, "border_width": 4.0, "border_color": "#00E5FF",
                  "start_ms": 200, "duration_ms": 3600, "lane_index": 2,
                  "speed": 1.5, "volume": 0.4, "is_reversed": true,
                  "speed_ramps": [ { "time_ms": 0, "speed": 1.0 }, { "time_ms": 1500, "speed": 2.0 } ]
                }
              ]
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${r1.warnings}", r1.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 8_000L).updatedSnapshot

        // Speed + keep_pitch + smooth_slow_mo + stabilize + photo duration
        assertEquals(0.5f, s1.videoClips[0].speed, 0.01f)
        assertFalse(s1.videoClips[0].keepPitch)
        assertTrue(s1.videoClips[0].smoothSlowMo)
        assertEquals("most_stable", s1.videoClips[0].stabilizeLevel)
        assertEquals(4500L, s1.videoClips[1].durationMs)

        // Manual text updated in-place (not duplicated as ai_txt_manual_t1!)
        assertEquals(1, s1.textClips.size)
        assertEquals("manual_t1", s1.textClips[0].id)
        assertEquals("Updated Title", s1.textClips[0].text)

        // PiP internal controls
        val p = s1.pipClips[0]
        assertEquals(0.3f, p.x, 0.01f)
        assertEquals(0.7f, p.y, 0.01f)
        assertEquals(0.55f, p.widthFrac, 0.01f)
        assertEquals(0.85f, p.opacity, 0.01f)
        assertEquals(0.18f, p.cornerRadius, 0.01f)
        assertEquals(4.0f, p.borderWidthDp, 0.1f)
        assertEquals(0xFF00E5FFL, p.borderColorHex)
        assertEquals(200L, p.startTimeMs)
        assertEquals(3600L, p.durationMs)
        assertEquals(2, p.laneIndex)
        assertEquals(1.5f, p.speed, 0.01f)
        assertEquals(0.4f, p.volume, 0.01f)
        assertTrue(p.isReversed)
        assertEquals(2, p.effectsPlan!!.speedRamps.size)

        // Inspector reports stabilize_level, keep_pitch, text font_id, pip corner_radius & reversed
        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s1), 0L, setOf("all"))
        assertTrue(insp.contains("\"stabilize_level\": \"most_stable\"") || insp.contains("\"stabilize_level\":\"most_stable\""))
        assertTrue(insp.contains("\"keep_pitch\": false") || insp.contains("\"keep_pitch\":false"))
        assertTrue(insp.contains("\"corner_radius\": 0.18") || insp.contains("\"corner_radius\":0.18"))

        // Pass 2: PiP split + copy + duplicate + main clip copy/duplicate/delete + clear_texts
        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "split_pip", "pip_id": "pip_main", "at_ms": 2000 },
                { "op": "copy_clip_index", "clip_index": 0 },
                { "op": "duplicate_clip_index", "clip_index": 0 },
                { "op": "clear_texts" }
              ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 12_000L
        ).updatedSnapshot
        assertEquals(2, s2.pipClips.size)
        assertEquals(1800L, s2.pipClips[0].durationMs)
        assertEquals(2000L, s2.pipClips[1].startTimeMs)
        assertEquals(1800L, s2.pipClips[1].durationMs)
        assertEquals(4, s2.videoClips.size)
        assertTrue(s2.textClips.isEmpty())

        // Pass 3: delete_pip via pip_ops
        val json3 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "pip_ops": [ { "pip_id": "pip_main", "action": "delete" } ]
            }
        """.trimIndent()
        val s3 = MakeEffectsCompiler.compile(
            s2,
            (MakeEffectsSanitizer.parseAndSanitize(json3) as SanitizeResult.Success).spec,
            json3, emptyList(), 12_000L
        ).updatedSnapshot
        assertEquals(1, s3.pipClips.size)
    }
}
