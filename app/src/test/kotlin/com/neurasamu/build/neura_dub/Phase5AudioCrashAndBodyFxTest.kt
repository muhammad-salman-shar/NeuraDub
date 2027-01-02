package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5AudioCrashAndBodyFxTest {

    @Test
    fun chamferSdfStrictlySeparatesInteriorAndExteriorContours() {
        val w = 32
        val h = 32
        val alpha = ByteArray(w * h)
        for (y in 8..23) {
            for (x in 10..21) {
                alpha[y * w + x] = 255.toByte()
            }
        }
        val (outerDist, innerDist) = OfflineCharacterFxEngine.computeChamferDistanceFields(alpha, w, h, maxDistPx = 12)

        assertEquals(0, outerDist[15 * w + 15].toInt() and 0xFF)
        assertTrue("Interior center must have positive innerDist", (innerDist[15 * w + 15].toInt() and 0xFF) > 60)

        val nearOut = outerDist[15 * w + 23].toInt() and 0xFF
        val farOut = outerDist[15 * w + 30].toInt() and 0xFF
        assertEquals(0, innerDist[15 * w + 23].toInt() and 0xFF)
        assertTrue("Expected monotonic SDF outward growth: near=$nearOut < far=$farOut", nearOut in 1 until farOut)

        val (cx, cy) = OfflineCharacterFxEngine.extractOrderedContourPoints(outerDist, innerDist, w, h, maxPoints = 48)
        assertTrue("Contour sampler must extract boundary vertices, got ${cx.size}", cx.size >= 16)
        assertEquals(cx.size, cy.size)
    }

    @Test
    fun spatialMatteRefinementRemovesIsolatedNoiseAndSmoothsEdges() {
        val w = 16
        val h = 16
        val noisy = FloatArray(w * h) { 0f }
        noisy[3 * w + 3] = 1.0f
        for (y in 8..13) for (x in 8..13) noisy[y * w + x] = 1.0f

        val refined = OfflineCharacterFxEngine.refineAlphaConfidenceMask(noisy, w, h)
        assertEquals("Isolated 1px background noise must be suppressed to 0", 0f, refined[3 * w + 3], 0.001f)
        assertEquals("Solid foreground interior must stay 1.0", 1f, refined[10 * w + 10], 0.001f)
    }

    @Test
    fun aiJsonControlsAllCustomBodyFxParametersAndAliases() {
        val json = """
        {
          "schema_version": 4,
          "mode": "merge",
          "visual_effects": [
            {
              "id": "ai_fire_1",
              "type": "fire_aura",
              "start_ms": 500,
              "duration_ms": 2500,
              "intensity": 92,
              "speed": 1.6,
              "color": "#00E5FF",
              "secondary_color": "#FFFFFF",
              "thickness": 1.8,
              "turbulence": 2.1,
              "glow_radius": 1.5,
              "placement": "outer"
            },
            {
              "id": "ai_clone_1",
              "type": "color_clone",
              "start_ms": 1000,
              "duration_ms": 2000,
              "intensity": 80,
              "color": "#FF2E63",
              "secondary_color": "#00E5FF",
              "clone_count": 4,
              "spread": 1.75,
              "angle_deg": 15
            },
            {
              "id": "ai_bling_1",
              "type": "bling",
              "start_ms": 0,
              "duration_ms": 1500
            },
            {
              "id": "ai_doodle_1",
              "type": "doodle",
              "start_ms": 0,
              "duration_ms": 1500
            }
          ]
        }
        """.trimIndent()

        val rawRes = MakeEffectsSanitizer.parseAndSanitize(json)
        assertTrue("Expected sanitized spec: $rawRes", rawRes is SanitizeResult.Success)
        val vfx = (rawRes as SanitizeResult.Success).spec.visualEffects
        assertEquals(4, vfx.size)

        val fire = vfx[0]
        assertEquals("subject_fire_aura", fire.type)
        assertEquals("subject", fire.scope)
        assertEquals(0xFF00E5FFL, fire.colorHex)
        assertEquals(0xFFFFFFFFL, fire.secondaryColorHex)
        assertEquals(1.8f, fire.thickness, 0.01f)
        assertEquals(2.1f, fire.turbulence, 0.01f)
        assertEquals(1.5f, fire.glowRadius, 0.01f)

        val clone = vfx[1]
        assertEquals("subject_clone_echo", clone.type)
        assertEquals(4, clone.cloneCount)
        assertEquals(1.75f, clone.spread, 0.01f)

        assertEquals("subject_bling_sparkle", vfx[2].type)
        assertEquals("subject_doodle_sketch", vfx[3].type)
    }

    @Test
    fun aiPromptsEnforce120fpsAlightCapCutQuality() {
        val contract = StudioContractRegistry.buildAutoContractAddendum()
        assertTrue(contract.contains("120FPS CAPCUT / ALIGHT MOTION"))
        assertTrue(contract.contains("smooth_slow_mo"))
        assertTrue(contract.contains("auto_motion_blur"))
        assertTrue(contract.contains("subject_fire_aura"))
    }
}
