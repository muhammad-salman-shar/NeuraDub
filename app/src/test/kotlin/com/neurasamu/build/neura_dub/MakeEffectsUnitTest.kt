package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.audio.AudioBeatDetector
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsPrompts
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MakeEffectsUnitTest {

    @Test
    fun sanitizerClampsOutOfRangeValuesAndSkipsUnknownEffectsSafely() {
        val raw = """
            ```json
            {
              "schema_version": 2,
              "name": "Phonk Test",
              "smooth_slow_mo": true,
              "visual_effects": [
                { "type": "shake", "start_ms": 0, "duration_ms": 500, "intensity": 500 },
                { "type": "future_hologram_99", "start_ms": 100, "duration_ms": 300, "intensity": 50 }
              ],
              "beat_sync": { "enabled": true, "shake_intensity": 250 }
            }
            ```
        """.trimIndent()

        val result = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(result is SanitizeResult.Success)
        val ok = result as SanitizeResult.Success
        assertTrue(ok.spec.smoothSlowMo)
        assertEquals(1, ok.spec.visualEffects.size)
        assertEquals(100f, ok.spec.visualEffects[0].intensity, 0.01f)
        assertEquals(100f, ok.spec.beatSync.shakeIntensity, 0.01f)
        assertTrue(ok.warnings.isNotEmpty())
    }

    @Test
    fun sanitizerParsesCapCutV2CollageCutoutAndMotionGraphics() {
        val raw = """
            {
              "schema_version": 2,
              "name": "CapCut Viral V2",
              "visual_effects": [
                { "type": "blur_in", "start_ms": 0, "duration_ms": 600, "intensity": 80 },
                { "type": "invert_flash", "start_ms": 1200, "duration_ms": 200, "intensity": 90 },
                { "type": "crt_bars", "start_ms": 2000, "duration_ms": 400, "intensity": 75 }
              ],
              "collage_layers": [
                { "start_ms": 500, "duration_ms": 2000, "frame_ms": 800, "x": 0.35, "y": 0.40 }
              ],
              "cutout_reveals": [
                { "start_ms": 2500, "duration_ms": 1800, "frame_ms": 2500, "silhouette_ms": 700 }
              ],
              "motion_graphics": [
                { "type": "dashed_ring", "start_ms": 3000, "duration_ms": 700 },
                { "type": "light_ribbon", "start_ms": 3600, "duration_ms": 600 }
              ]
            }
        """.trimIndent()

        val result = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(result is SanitizeResult.Success)
        val ok = result as SanitizeResult.Success
        assertEquals(3, ok.spec.visualEffects.size)
        assertEquals(1, ok.spec.collageLayers.size)
        assertEquals(1, ok.spec.cutoutReveals.size)
        assertEquals(2, ok.spec.motionGraphics.size)
    }

    @Test
    fun promptBuilderInjectsExactVideoDurationAndResolution() {
        val card = MakeEffectsPrompts.PROMPT_CARDS.first()
        val prompt = MakeEffectsPrompts.buildMasterPrompt(
            card = card,
            videoDurationMs = 20_900L,
            videoWidth = 1080,
            videoHeight = 1920,
            clipCount = 2
        )
        assertTrue(prompt.contains("20.9s (20900 ms)"))
        assertTrue(prompt.contains("Vertical (1080 x 1920)"))
        assertTrue(prompt.contains("Video Clips on Timeline: 2"))
    }

    @Test
    fun sanitizerReturnsCleanFailureOnBrokenJson() {
        val res = MakeEffectsSanitizer.parseAndSanitize("""{ "schema_version": 2, "name": """)
        assertTrue(res is SanitizeResult.Failure)
    }

    @Test
    fun beatDetectorFindsBassPeaksOnEnvelope() {
        val peaks = MutableList(120) { 0.12f }
        peaks[20] = 0.95f
        peaks[55] = 0.92f
        peaks[90] = 0.98f
        val beats = AudioBeatDetector.detectPeaksFromEnvelope(
            peaks = peaks,
            offsetStartMs = 0L,
            spanMs = 6000L,
            totalDurationMs = 6000L,
            threshold = 0.55f,
            minGapMs = 300L
        )
        assertTrue("Expected at least 3 beats, got $beats", beats.size >= 3)
    }

    @Test
    fun motionEngineInterpolatesCameraKeyframesSmoothly() {
        val plan = CompiledEffectsPlan(
            cameraKeyframes = listOf(
                EffectsCameraKeyframe(timeMs = 0L, scale = 1.0f, rotationDeg = 0f, easing = "linear"),
                EffectsCameraKeyframe(timeMs = 1000L, scale = 1.5f, rotationDeg = 20f, easing = "linear")
            )
        )
        val mid = EffectsMotionEngine.evaluate(plan, 500L)
        assertEquals(1.25f, mid.scale, 0.01f)
        assertEquals(10f, mid.rotationDeg, 0.1f)
    }
}
