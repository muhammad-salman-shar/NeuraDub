package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.TextClipRenderer
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.ui.components.computeCurveMinGapNorm
import com.neurasamu.build.neura_dub.ui.components.safeClampCurveNodeX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build23FixesTest {

    @Test
    fun speedCurveClampNeverCrashesOnTightNeighborDotsAndSupports01x() {
        val clamped = safeClampCurveNodeX(
            rawX = 0.099f,
            prevX = 0.05117971f,
            nextX = 0.14834699f,
            minGapNorm = 0.06f
        )
        assertEquals(0.09976335f, clamped, 0.001f)

        val gap28s = computeCurveMinGapNorm(28_400L)
        assertTrue(gap28s < 0.01f)

        val spd = EffectsMotionEngine.sampleSpeedRamp(
            ramps = listOf(
                EffectsSpeedRampPoint(timeMs = 0L, speed = 0.1f),
                EffectsSpeedRampPoint(timeMs = 1000L, speed = 0.1f)
            ),
            timeMs = 500L
        )
        assertEquals(0.1f, spd, 0.005f)
    }

    @Test
    fun watermarkRollRevealLoopsCleanlyEvery5Seconds() {
        assertEquals(1f, TextClipRenderer.evaluateWatermarkRollReveal(0L), 0.001f)
        assertEquals(1f, TextClipRenderer.evaluateWatermarkRollReveal(2500L), 0.001f)
        val midClose = TextClipRenderer.evaluateWatermarkRollReveal(4025L)
        assertTrue(midClose in 0.2f..0.8f)
        assertEquals(0f, TextClipRenderer.evaluateWatermarkRollReveal(4375L), 0.001f)
        val midOpen = TextClipRenderer.evaluateWatermarkRollReveal(4725L)
        assertTrue(midOpen in 0.2f..0.8f)
        assertEquals(1f, TextClipRenderer.evaluateWatermarkRollReveal(5000L), 0.001f)
        assertEquals(0f, TextClipRenderer.evaluateWatermarkRollReveal(9375L), 0.001f)
    }

    @Test
    fun offScreenWallHidingBoundsAndCanvasMirrorToggleWork() {
        val snap = EditSnapshot()
        assertFalse(snap.canvasMirrorEdges)
        assertTrue(snap.copy(canvasMirrorEdges = true).canvasMirrorEdges)

        val hiddenText = TextClipItem(
            id = "t1",
            text = "HIDE",
            startMs = 0L,
            durationMs = 2000L,
            posX = -1.0f,
            posY = 1.9f,
            keyframeChannels = mapOf(
                AnimatableProperty.POS_X to KeyframeChannel(AnimatableProperty.POS_X, listOf(Keyframe("k1", 0L, -1.0f))),
                AnimatableProperty.POS_Y to KeyframeChannel(AnimatableProperty.POS_Y, listOf(Keyframe("k2", 0L, 1.9f)))
            )
        )
        val rText = UniversalKeyframeEngine.resolveTextClipAt(hiddenText, 500L)
        assertEquals(-1.0f, rText.posX, 0.001f)
        assertEquals(1.9f, rText.posY, 0.001f)

        val hiddenPip = PipClipItem(
            id = "p1",
            uriString = "content://test/1",
            startTimeMs = 0L,
            durationMs = 2000L,
            x = -1.3f,
            y = 2.2f,
            keyframeChannels = mapOf(
                AnimatableProperty.POS_X to KeyframeChannel(AnimatableProperty.POS_X, listOf(Keyframe("k3", 0L, -1.3f))),
                AnimatableProperty.POS_Y to KeyframeChannel(AnimatableProperty.POS_Y, listOf(Keyframe("k4", 0L, 2.2f)))
            )
        )
        val rPip = UniversalKeyframeEngine.resolvePipClipAt(hiddenPip, 500L)
        assertEquals(-1.3f, rPip.x, 0.001f)
        assertEquals(2.2f, rPip.y, 0.001f)
    }
}
