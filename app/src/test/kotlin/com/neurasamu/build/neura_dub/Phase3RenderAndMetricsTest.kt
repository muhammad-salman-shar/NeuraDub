package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine
import com.neurasamu.build.neura_dub.media.PipEffectsRuntime
import com.neurasamu.build.neura_dub.media.TextClipRenderer
import com.neurasamu.build.neura_dub.media.VideoAdjustEngine
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxLayer
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3RenderAndMetricsTest {

    @Test
    fun agslShadersPreservePremultipliedAlphaAndUseTileAwareSampling() {
        val adjShader = VideoAdjustEngine.AGSL_ADJUST_SHADER
        assertTrue("AGSL_ADJUST_SHADER must unpremultiply source alpha", adjShader.contains("float3(src.rgb) / alpha"))
        assertTrue("AGSL_ADJUST_SHADER must re-premultiply output RGB by alpha", adjShader.contains("clamp(rgb, 0.0, 1.0) * alpha"))

        val proShader = EffectsMotionEngine.AGSL_PRO_EFFECTS_SHADER
        assertTrue("AGSL_PRO_EFFECTS_SHADER must define tile-aware sampleRgb", proShader.contains("float3 sampleRgb(float2 c, float2 res)"))
        assertTrue("AGSL_PRO_EFFECTS_SHADER must unpremultiply base RGB", proShader.contains("base.rgb / alpha"))
        assertTrue("AGSL_PRO_EFFECTS_SHADER must re-premultiply output RGB by alpha", proShader.contains("clamp(rgb, 0.0, 1.0) * alpha"))
    }

    @Test
    fun subjectFxUsesHalfOpenWindowAndSmoothFadeEnvelope() {
        assertEquals(0f, OfflineCharacterFxEngine.evaluateSubjectFxEnvelope(1000L, 2000L, 999L), 0.001f)
        assertEquals(0f, OfflineCharacterFxEngine.evaluateSubjectFxEnvelope(1000L, 2000L, 3000L), 0.001f)

        val midEnv = OfflineCharacterFxEngine.evaluateSubjectFxEnvelope(1000L, 2000L, 2000L)
        assertEquals(1f, midEnv, 0.001f)

        val fadeInEnv = OfflineCharacterFxEngine.evaluateSubjectFxEnvelope(1000L, 2000L, 1060L)
        assertTrue("Expected partial fade-in envelope at +60ms, got $fadeInEnv", fadeInEnv in 0.40f..0.60f)

        val plan = CompiledEffectsPlan(
            subjectFxLayers = listOf(
                EffectsSubjectFxLayer(id = "s1", startMs = 0L, durationMs = 2000L, bgBlur = 0.8f),
                EffectsSubjectFxLayer(id = "s2", startMs = 2000L, durationMs = 2000L, bgBlur = 0.2f)
            )
        )
        val atSplice = EffectsMotionEngine.evaluate(plan, 2000L)
        assertEquals("At exact splice 2000ms, only s2 (0.2f) should be active, not s1 (0.8f)", 0.2f, atSplice.bgBlur, 0.005f)
    }

    @Test
    fun pipClockClampsToDurationAndUsesHalfOpenActiveWindow() {
        val pip1 = PipClipItem(
            id = "p1",
            uriString = "file:///p1.mp4",
            label = "PiP 1",
            startTimeMs = 1000L,
            durationMs = 2000L,
            trimStartMs = 500L,
            sourceDurationMs = 10_000L,
            speed = 1.0f
        )
        val pip2 = pip1.copy(id = "p2", startTimeMs = 3000L)

        assertTrue(PipEffectsRuntime.isPipActiveAt(pip1, 1000L))
        assertTrue(PipEffectsRuntime.isPipActiveAt(pip1, 2999L))
        assertFalse(PipEffectsRuntime.isPipActiveAt(pip1, 3000L))
        assertTrue(PipEffectsRuntime.isPipActiveAt(pip2, 3000L))

        assertEquals(2500L, PipEffectsRuntime.computePipSourceTimeMs(pip1, 6000L))
        assertEquals(500L, PipEffectsRuntime.computePipSourceTimeMs(pip1, 200L))
    }

    @Test
    fun textMetricsAccountForStrokeOverhangSlantAndMultiLineWrapping() {
        val plain = TextClipItem(
            id = "t1",
            text = "HELLO WORLD",
            posX = 0.5f,
            posY = 0.5f,
            fontSizeSp = 32f,
            borderWidthDp = 0f,
            skewX = 0f,
            isItalic = false
        )
        val styled = plain.copy(borderWidthDp = 8f, skewX = -0.25f)

        val mPlain = TextClipRenderer.estimateNormalizedBounds(plain, 1080f, 1920f)
        val mStyled = TextClipRenderer.estimateNormalizedBounds(styled, 1080f, 1920f)

        assertTrue("Styled stroke+slant box must be wider than plain", mStyled.widthFrac > mPlain.widthFrac)
        assertTrue("Styled stroke box must be taller than plain", mStyled.heightFrac > mPlain.heightFrac)
        assertTrue("Stroke bleed must be positive", mStyled.strokeBleedPx > 10f)
        assertTrue("Slant bleed must be positive", mStyled.slantBleedPx > 5f)

        val longWrapped = plain.copy(
            text = "THIS IS A VERY LONG HEADLINE THAT MUST WRAP ACROSS MULTIPLE LINES",
            maxWidthRatio = 0.45f,
            wrapEnabled = true
        )
        val mWrap = TextClipRenderer.estimateNormalizedBounds(longWrapped, 1080f, 1920f)
        assertTrue("Expected multi-line wrap (>= 3 lines), got ${mWrap.estimatedLines}", mWrap.estimatedLines >= 3)
        assertTrue("Wrapped text height must exceed single-line height", mWrap.heightFrac > mPlain.heightFrac * 2f)
    }
}
