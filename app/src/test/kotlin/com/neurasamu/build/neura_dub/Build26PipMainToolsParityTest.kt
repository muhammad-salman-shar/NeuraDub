package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.PipEffectsRuntime
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.PipClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build26PipMainToolsParityTest {

    @Test
    fun pipSpeedCurveAndReverseComputeAccurateSourceTimestamps() {
        val base = PipClipItem(
            id = "p1",
            uriString = "file:///test.mp4",
            isPhoto = false,
            startTimeMs = 1000L,
            durationMs = 4000L,
            sourceDurationMs = 10000L,
            speed = 2.0f
        )
        assertEquals(3000L, PipEffectsRuntime.computePipSourceTimeMs(base, 2500L))

        val curved = base.copy(
            speed = 1.0f,
            effectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                name = "Curve",
                speedRamps = listOf(
                    EffectsSpeedRampPoint(timeMs = 0L, speed = 1.0f),
                    EffectsSpeedRampPoint(timeMs = 2000L, speed = 0.1f)
                )
            )
        )
        val curvedSrcMs = PipEffectsRuntime.computePipSourceTimeMs(curved, 3000L)
        assertTrue("Expected slowed integrated time ~1100ms, got $curvedSrcMs", curvedSrcMs in 950L..1250L)

        val rev = base.copy(speed = 1.0f, isReversed = true)
        assertTrue(PipEffectsRuntime.computePipSourceTimeMs(rev, 1000L) >= 9900L)
        assertTrue(PipEffectsRuntime.computePipSourceTimeMs(rev, 5000L) <= 6100L)
    }

    @Test
    fun hardwareVsCanvasRoutingRespectsScopedMainToolEdits() {
        val plainVideoPip = PipClipItem(id = "v1", uriString = "file:///a.mp4", isPhoto = false)
        assertTrue(PipEffectsRuntime.shouldUseHardwareVideoPip(plainVideoPip, apiLevel = 34))

        val animPip = plainVideoPip.copy(
            effectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                comboAnimations = listOf(EffectsComboAnim(id = "a1", startMs = 0L, durationMs = 1000L))
            )
        )
        assertTrue(PipEffectsRuntime.shouldUseHardwareVideoPip(animPip, apiLevel = 34))
        assertTrue(PipEffectsRuntime.hasScopedToolEdits(animPip, "animation"))

        val adjPip = plainVideoPip.copy(
            effectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                adjustmentLayers = listOf(EffectsAdjustmentLayer(id = "adj1", brightness = 0.25f))
            )
        )
        // Build 30: PiP Adjustment Layers now run on 60fps Hardware TextureView GPU ColorMatrix/RenderEffect!
        assertTrue(PipEffectsRuntime.shouldUseHardwareVideoPip(adjPip, apiLevel = 34))
        assertTrue(PipEffectsRuntime.hasScopedToolEdits(adjPip, "adjust"))

        val fxPip = plainVideoPip.copy(
            effectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                visualEffects = listOf(EffectsVisualItem(id = "fx1", type = "glitch"))
            )
        )
        assertFalse(PipEffectsRuntime.shouldUseHardwareVideoPip(fxPip, apiLevel = 34))
        assertTrue(PipEffectsRuntime.hasScopedToolEdits(fxPip, "effects"))

        val maskPip = plainVideoPip.copy(
            effectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                maskLayers = listOf(EffectsMaskLayer(id = "m1", shape = "heart"))
            )
        )
        assertFalse(PipEffectsRuntime.shouldUseHardwareVideoPip(maskPip, apiLevel = 34))
        assertTrue(PipEffectsRuntime.hasScopedToolEdits(maskPip, "mask"))
    }
}
