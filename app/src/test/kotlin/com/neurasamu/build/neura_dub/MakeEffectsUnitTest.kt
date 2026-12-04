package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.audio.AudioBeatDetector
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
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
              "schema_version": 1,
              "name": "Phonk Test",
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
        assertEquals(1, ok.spec.visualEffects.size)
        assertEquals(100f, ok.spec.visualEffects[0].intensity, 0.01f)
        assertEquals(100f, ok.spec.beatSync.shakeIntensity, 0.01f)
        assertTrue(ok.warnings.isNotEmpty())
    }

    @Test
    fun sanitizerReturnsCleanFailureOnBrokenJson() {
        val res = MakeEffectsSanitizer.parseAndSanitize("""{ "schema_version": 1, "name": """)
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
