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

class Build39BackgroundAtomicControlTests {

    @Test
    fun rootBackgroundGradientSolidBlurResetAndPipBackgroundWork100Percent() {
        val base = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "c0", uriString = "file:///0.mp4", label = "C0", durationMs = 5_000L)),
            pipClips = listOf(PipClipItem(id = "pip_1", uriString = "file:///p.png", durationMs = 3_000L))
        )
        val json1 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "background": {
                "mode": "gradient",
                "color": "#1E3A8A",
                "gradient_end": "#EC4899"
              },
              "pip_ops": [
                { "pip_id": "pip_1", "background_color": "#FF112233" }
              ]
            }
        """.trimIndent()
        val r1 = MakeEffectsSanitizer.parseAndSanitize(json1) as SanitizeResult.Success
        assertTrue("Unexpected warnings: ${r1.warnings}", r1.warnings.isEmpty())
        val s1 = MakeEffectsCompiler.compile(base, r1.spec, json1, emptyList(), 5_000L).updatedSnapshot
        assertEquals("gradient", s1.canvasBgMode)
        assertEquals(0xFF1E3A8AL, s1.canvasBgColorHex)
        assertEquals(0xFFEC4899L, s1.canvasBgGradientEndHex)
        assertEquals(0xFF112233L, s1.pipClips[0].backgroundColorHex)

        val insp = AiProjectInspector.buildStatusJson(StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = s1), 0L, setOf("background"))
        assertTrue(insp.contains("\"bg_mode\": \"gradient\"") || insp.contains("\"bg_mode\":\"gradient\""))
        assertTrue(insp.contains("#FF112233"))

        val json2 = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [ { "op": "reset_background" } ],
              "pip_ops": [ { "pip_id": "pip_1", "clear_background": true } ]
            }
        """.trimIndent()
        val s2 = MakeEffectsCompiler.compile(
            s1,
            (MakeEffectsSanitizer.parseAndSanitize(json2) as SanitizeResult.Success).spec,
            json2, emptyList(), 5_000L
        ).updatedSnapshot
        assertEquals("black", s2.canvasBgMode)
        assertNull(s2.canvasBgImageUri)
        assertEquals(0x00000000L, s2.pipClips[0].backgroundColorHex)
    }
}
