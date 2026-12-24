package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.GpuBlendModeEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuBlendModeEngineTest {

    @Test
    fun normalizeAndShaderIdsCoverAllEightBlendModesAndAliases() {
        val expectedModes = listOf(
            "normal" to 0,
            "screen" to 1,
            "add" to 2,
            "multiply" to 3,
            "overlay" to 4,
            "soft_light" to 5,
            "lighten" to 6,
            "darken" to 7,
            "difference" to 8
        )
        for ((mode, shaderId) in expectedModes) {
            assertEquals(mode, GpuBlendModeEngine.normalize(mode))
            assertEquals(shaderId, GpuBlendModeEngine.toShaderModeInt(mode))
            assertEquals(mode != "normal", GpuBlendModeEngine.isTrueBlend(mode))
        }
        assertEquals("add", GpuBlendModeEngine.normalize("linear_dodge"))
        assertEquals("add", GpuBlendModeEngine.normalize("PLUS"))
        assertEquals("soft_light", GpuBlendModeEngine.normalize("Soft Light"))
        assertEquals("soft_light", GpuBlendModeEngine.normalize("soft-light"))
        assertEquals("multiply", GpuBlendModeEngine.normalize("mul"))
        assertFalse(GpuBlendModeEngine.isTrueBlend(""))
        assertFalse(GpuBlendModeEngine.isTrueBlend(null))
        assertEquals(8, GpuBlendModeEngine.UI_BLEND_MODES.size)
        assertTrue(GpuBlendModeEngine.BLEND_FRAGMENT_SHADER.contains("blendSoftLight"))
        assertTrue(GpuBlendModeEngine.BLEND_FRAGMENT_SHADER.contains("uBlendMode == 8"))
    }

    @Test
    fun sanitizerAndCompilerSupportSoftLightDarkenAndLinearDodgeAcrossPipAndOverlays() {
        val raw = """
            {
              "schema_version": 4,
              "overlay_layers": [
                { "id": "ov_sl", "type": "smoke", "blend_mode": "Soft Light", "start_ms": 0, "duration_ms": 2000, "opacity": 0.8 },
                { "id": "ov_ld", "type": "flash_flare", "blend_mode": "linear_dodge", "start_ms": 200, "duration_ms": 1000, "opacity": 0.9 }
              ],
              "pip_ops": [
                { "pip_index": 0, "blend_mode": "soft_light" },
                { "pip_index": 1, "blend_mode": "darken" }
              ]
            }
        """.trimIndent()

        val res = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(res is SanitizeResult.Success)
        val spec = (res as SanitizeResult.Success).spec

        assertEquals("soft_light", spec.overlayLayers[0].blendMode)
        assertEquals("add", spec.overlayLayers[1].blendMode)
        assertEquals("soft_light", spec.pipKeyframes[0].blendMode)
        assertEquals("darken", spec.pipKeyframes[1].blendMode)

        val baseState = EditSnapshot(
            pipClips = listOf(
                PipClipItem(id = "p0", uriString = "content://test/0", durationMs = 3000L),
                PipClipItem(id = "p1", uriString = "content://test/1", durationMs = 3000L)
            )
        )
        val compiled = MakeEffectsCompiler.compile(
            current = baseState,
            spec = spec,
            rawJson = raw,
            detectedBeatsMs = emptyList(),
            totalDurationMs = 5000L
        )
        assertEquals("soft_light", compiled.updatedSnapshot.pipClips[0].blendMode)
        assertEquals("darken", compiled.updatedSnapshot.pipClips[1].blendMode)
        assertTrue(StudioContractRegistry.BLEND_MODES.contains("soft_light"))
        assertTrue(StudioContractRegistry.buildAutoContractAddendum().contains("soft_light"))
    }
}
