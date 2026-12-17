package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MakeEffectsKeyframeJsonTest {

    @Test
    fun aiJsonControlsVideoTextMaskEffectsAndPipKeyframes() {
        val rawJson = """
        {
          "name": "Pro CapCut Keyframe Edit",
          "camera_keyframes": [
            { "time_ms": 0, "scale": 1.0, "pan_x": 0.0, "easing": "linear" },
            { "time_ms": 1000, "scale": 1.5, "pan_x": 0.2, "easing": "bounce_2" }
          ],
          "kinetic_texts": [
            {
              "id": "title_1",
              "text": "BOOM",
              "start_ms": 500,
              "duration_ms": 2000,
              "keyframes": [
                { "time_offset_ms": 0, "x": 0.2, "y": 0.8, "scale": 0.8, "rotation_deg": -10, "easing": "linear" },
                { "time_offset_ms": 1000, "x": 0.8, "y": 0.2, "scale": 1.6, "rotation_deg": 10 }
              ]
            }
          ],
          "mask_layers": [
            {
              "id": "m_wipe",
              "shape": "linear",
              "start_ms": 0,
              "duration_ms": 2000,
              "mask_space": "world",
              "keyframes": [
                { "time_offset_ms": 0, "x": 0.1, "y": 0.5, "rotation_deg": 0, "feather": 0.0, "easing": "linear" },
                { "time_offset_ms": 1000, "x": 0.9, "y": 0.5, "rotation_deg": 90, "feather": 0.6 }
              ]
            }
          ],
          "visual_effects": [
            {
              "id": "fx_bloom",
              "type": "bloom",
              "start_ms": 0,
              "duration_ms": 1000,
              "intensity": 20,
              "keyframes": [
                { "time_offset_ms": 0, "intensity": 10, "easing": "linear" },
                { "time_offset_ms": 1000, "intensity": 90 }
              ]
            }
          ],
          "pip_keyframes": [
            {
              "pip_index": 0,
              "blend_mode": "screen",
              "keyframes": [
                { "time_offset_ms": 0, "x": 0.2, "blur_radius": 0, "easing": "linear" },
                { "time_offset_ms": 1000, "x": 0.8, "blur_radius": 40 }
              ]
            }
          ]
        }
        """.trimIndent()

        val result = MakeEffectsSanitizer.parseAndSanitize(rawJson)
        assertTrue("Expected SanitizeResult.Success, got $result", result is SanitizeResult.Success)
        val spec = (result as SanitizeResult.Success).spec

        // 1. Camera keyframes with bounce_2 preserved
        assertEquals(2, spec.cameraKeyframes.size)
        assertEquals("bounce_2", spec.cameraKeyframes[1].easing)

        // 2. Text keyframes evaluate smoothly at midpoint (global 1000ms = local 500ms)
        val kt = spec.kineticTexts.single()
        val textClip = TextClipItem(
            id = kt.id,
            text = kt.text,
            startMs = kt.startMs,
            durationMs = kt.durationMs,
            keyframeChannels = kt.keyframeChannels
        )
        val evalText = UniversalKeyframeEngine.resolveTextClipAt(textClip, 1000L)
        assertEquals(0.5f, evalText.posX, 0.02f)
        assertEquals(0.5f, evalText.posY, 0.02f)
        assertEquals(1.2f, evalText.scale, 0.02f)
        assertEquals(0f, evalText.rotationDeg, 0.5f)

        // 3. Mask keyframes evaluate smoothly at midpoint (500ms)
        val mask = spec.maskLayers.single()
        assertEquals("world", mask.maskSpace)
        val evalMask = UniversalKeyframeEngine.resolveMaskAt(mask, 500L)
        assertEquals(0.5f, evalMask.x, 0.02f)
        assertEquals(45f, evalMask.rotationDeg, 0.5f)
        assertEquals(0.3f, evalMask.feather, 0.02f)

        // 4. Visual FX keyframed intensity evaluates at midpoint (500ms -> 50f)
        val fx = spec.visualEffects.single()
        assertEquals(50f, UniversalKeyframeEngine.resolveVisualFxIntensity(fx, 500L), 0.5f)

        // 5. PIP keyframes + blend mode evaluate smoothly
        val pk = spec.pipKeyframes.single()
        assertEquals("screen", pk.blendMode)
        val pip = PipClipItem(
            id = "p0",
            uriString = "file://overlay.png",
            startTimeMs = 0L,
            durationMs = 2000L,
            blendMode = pk.blendMode,
            keyframeChannels = pk.keyframeChannels
        )
        val evalPip = UniversalKeyframeEngine.resolvePipClipAt(pip, 500L)
        assertEquals(0.5f, evalPip.x, 0.02f)
        assertEquals(20f, evalPip.blurRadius, 0.5f)
        assertTrue(pk.keyframeChannels.containsKey(AnimatableProperty.BLUR_RADIUS))
    }
}
