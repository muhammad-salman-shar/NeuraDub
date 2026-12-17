package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalKeyframeEngineTest {

    @Test
    fun textClipAutoKeyframesPositionZoomAndRotation() {
        var text = TextClipItem(id = "t1", text = "Hello", startMs = 1000L, durationMs = 2000L, posX = 0.2f, scale = 1.0f)
        // Tap diamond at start (local 0ms)
        val (ch1, added) = UniversalKeyframeEngine.toggleKeyframeBundle(
            text.keyframeChannels,
            localTimeMs = 0L,
            propertiesWithCurrentValues = mapOf(
                AnimatableProperty.POS_X to text.posX,
                AnimatableProperty.SCALE_X to text.scale
            ),
            defaultEasing = EasingCurve.LINEAR
        )
        assertTrue(added)
        text = text.copy(keyframeChannels = ch1)

        // Move playhead to 2000ms (local 1000ms) and drag/zoom -> auto-records keyframe!
        val ch2 = UniversalKeyframeEngine.autoRecordIfKeyframed(
            text.keyframeChannels,
            localTimeMs = 1000L,
            updates = mapOf(
                AnimatableProperty.POS_X to 0.8f,
                AnimatableProperty.SCALE_X to 2.0f
            ),
            defaultEasing = EasingCurve.LINEAR
        )
        text = text.copy(keyframeChannels = ch2)

        // Midpoint (global 1500ms -> local 500ms) must interpolate smoothly
        val mid = UniversalKeyframeEngine.resolveTextClipAt(text, 1500L)
        assertEquals(0.5f, mid.posX, 0.01f)
        assertEquals(1.5f, mid.scale, 0.01f)
    }

    @Test
    fun maskAndPipAndFxAnimateAcrossPlaybackTime() {
        var mask = EffectsMaskLayer(id = "m1", shape = "linear", startMs = 0L, durationMs = 2000L, x = 0.2f, y = 0.2f, rotationDeg = 0f)
        val (mCh1, _) = UniversalKeyframeEngine.toggleKeyframeBundle(
            mask.keyframeChannels, 0L,
            mapOf(AnimatableProperty.MASK_POS_Y to 0.2f, AnimatableProperty.MASK_ROTATION to 0f),
            EasingCurve.LINEAR
        )
        val mCh2 = UniversalKeyframeEngine.autoRecordIfKeyframed(
            mCh1, 1000L,
            mapOf(AnimatableProperty.MASK_POS_Y to 0.8f, AnimatableProperty.MASK_ROTATION to 90f),
            defaultEasing = EasingCurve.LINEAR
        )
        mask = mask.copy(keyframeChannels = mCh2)
        val mMid = UniversalKeyframeEngine.resolveMaskAt(mask, 500L)
        assertEquals(0.5f, mMid.y, 0.01f)
        assertEquals(45f, mMid.rotationDeg, 0.5f)

        var pip = PipClipItem(id = "p1", uriString = "file://a.png", startTimeMs = 500L, durationMs = 2000L, blurRadius = 0f)
        val (pCh1, _) = UniversalKeyframeEngine.toggleKeyframeBundle(
            pip.keyframeChannels, 0L, mapOf(AnimatableProperty.BLUR_RADIUS to 0f), EasingCurve.LINEAR
        )
        val pCh2 = UniversalKeyframeEngine.autoRecordIfKeyframed(
            pCh1, 1000L, mapOf(AnimatableProperty.BLUR_RADIUS to 60f), defaultEasing = EasingCurve.LINEAR
        )
        pip = pip.copy(keyframeChannels = pCh2)
        val pMid = UniversalKeyframeEngine.resolvePipClipAt(pip, 1000L) // local 500ms
        assertEquals(30f, pMid.blurRadius, 0.5f)

        var fx = EffectsVisualItem(id = "f1", type = "bloom", startMs = 0L, durationMs = 1000L, intensity = 10f)
        val (fCh1, _) = UniversalKeyframeEngine.toggleKeyframeBundle(
            fx.keyframeChannels, 0L, mapOf(AnimatableProperty.FX_INTENSITY to 10f), EasingCurve.LINEAR
        )
        val fCh2 = UniversalKeyframeEngine.autoRecordIfKeyframed(
            fCh1, 1000L, mapOf(AnimatableProperty.FX_INTENSITY to 90f), defaultEasing = EasingCurve.LINEAR
        )
        fx = fx.copy(keyframeChannels = fCh2)
        assertEquals(50f, UniversalKeyframeEngine.resolveVisualFxIntensity(fx, 500L), 0.5f)

        // Bounce 2 curve works through EffectsMotionEngine.ease()
        val maxB2 = (1..99).maxOf { EffectsMotionEngine.ease(it / 100f, "bounce_2") }
        assertTrue("Expected bounce_2 overshoot > 1.02, got $maxB2", maxB2 > 1.02f)

        // Toggle again at 0ms removes keyframe cleanly
        val (mRemoved, addedAgain) = UniversalKeyframeEngine.toggleKeyframeBundle(
            mCh1, 0L, mapOf(AnimatableProperty.MASK_POS_Y to 0.2f, AnimatableProperty.MASK_ROTATION to 0f)
        )
        assertFalse(addedAgain)
        assertFalse(UniversalKeyframeEngine.hasAnyKeyframes(mRemoved))
    }
}
