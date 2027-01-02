package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.media.TextClipRenderer
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6CanvasText3dAndScreenshotAudioTest {

    @Test
    fun screenshotClipCreatesExactSilentGapBetweenSplitPartsInExportAudio() {
        val part1 = VideoClipItem(
            id = "clip_left",
            label = "Part 1",
            uriString = "content://video/1",
            durationMs = 10_000L,
            trimStartRatio = 0f,
            trimEndRatio = 0.4f, // 4000ms
            isPhoto = false,
            volume = 1f
        )
        val screenshot = VideoClipItem(
            id = "clip_shot",
            label = "Screenshot",
            uriString = "file:///shot.png",
            durationMs = 2_000L, // 2000ms silent freeze frame
            isPhoto = true,
            volume = 0f,
            isMuted = true,
            isAudioExtracted = true
        )
        val part2 = VideoClipItem(
            id = "clip_right",
            label = "Part 2",
            uriString = "content://video/1",
            durationMs = 10_000L,
            trimStartRatio = 0.4f,
            trimEndRatio = 1.0f, // 6000ms
            isPhoto = false,
            volume = 1f
        )

        val placements = StudioExportEngine.computeExportVideoAudioPlacements(listOf(part1, screenshot, part2), sampleRate = 48_000)
        assertEquals(3, placements.size)

        // Part 1: 0..4000ms has built-in audio
        assertEquals(0L, placements[0].startMs)
        assertEquals(4_000L, placements[0].durationMs)
        assertEquals(0, placements[0].startFrame)
        assertTrue(placements[0].hasBuiltInAudio)

        // Screenshot: 4000..6000ms MUST be silent
        assertEquals(4_000L, placements[1].startMs)
        assertEquals(2_000L, placements[1].durationMs)
        assertFalse("Screenshot must NOT emit built-in video audio", placements[1].hasBuiltInAudio)

        // Part 2: MUST resume strictly at 6000ms (288,000 frames), never shifting onto 4000ms!
        assertEquals(6_000L, placements[2].startMs)
        assertEquals(6_000L, placements[2].durationMs)
        assertEquals(288_000, placements[2].startFrame)
        assertTrue(placements[2].hasBuiltInAudio)
    }

    @Test
    fun textFreeOverflowNeverMidWordWrapsAndSupportsGiantFullScreenEmojiAnd3dCameraAi() {
        val giantText = TextClipItem(
            id = "t1",
            text = "SaMuDub",
            fontSizeSp = 120f,
            scale = 8.5f,
            wrapEnabled = false
        )
        val mFree = TextClipRenderer.estimateNormalizedBounds(giantText, 1080f, 1920f)
        assertEquals("Free-overflow must keep single line without breaking mid-word", 1, mFree.estimatedLines)
        assertTrue("Giant text/emoji must exceed stage width when scaled up", mFree.widthFrac > 1.2f)

        val wrappedText = giantText.copy(wrapEnabled = true, maxWidthRatio = 0.7f)
        val mWrap = TextClipRenderer.estimateNormalizedBounds(wrappedText, 1080f, 1920f)
        assertTrue("Wrap Box mode must wrap wide text onto multiple lines", mWrap.estimatedLines > 1)

        val aiJson = """
        {
          "schema_version": 4,
          "mode": "merge",
          "kinetic_texts": [
            {
              "id": "emoji_3d",
              "text": "🔥",
              "start_ms": 0,
              "duration_ms": 3000,
              "size": 140,
              "scale": 10.5,
              "rotation_deg": 240,
              "rotate_x": 45,
              "rotate_y": -120,
              "perspective": 8,
              "wrap_enabled": false,
              "keyframes": [
                { "property": "rotate_y", "time_ms": 0, "value": 0, "easing": "linear" },
                { "property": "rotate_y", "time_ms": 3000, "value": 360, "easing": "linear" }
              ]
            }
          ]
        }
        """.trimIndent()

        val parsed = MakeEffectsSanitizer.parseAndSanitize(aiJson) as SanitizeResult.Success
        val compiled = MakeEffectsCompiler.compile(EditSnapshot(), parsed.spec, aiJson, emptyList(), 5_000L).updatedSnapshot
        val tc = compiled.textClips.first { it.id == "emoji_3d" }
        assertEquals(140f, tc.fontSizeSp, 0.01f)
        assertEquals(10.5f, tc.scale, 0.01f)
        assertEquals(45f, tc.rotateXDeg, 0.01f)
        assertEquals(-120f, tc.rotateYDeg, 0.01f)
        assertEquals(8f, tc.cameraPerspective, 0.01f)
        assertFalse(tc.wrapEnabled)
        assertTrue(tc.keyframeChannels.containsKey(AnimatableProperty.ROTATE_Y))

        val mid = UniversalKeyframeEngine.resolveTextClipAt(tc, 1500L)
        assertEquals(180f, mid.rotateYDeg, 2.0f)
    }
}
