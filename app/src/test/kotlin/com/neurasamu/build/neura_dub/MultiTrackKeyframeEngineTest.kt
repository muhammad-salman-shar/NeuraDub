package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.KeyframeEvaluator
import com.neurasamu.build.neura_dub.media.MultiTrackTimelineManager
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EasingPreset
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.LayerBlendMode
import com.neurasamu.build.neura_dub.model.MaskConfig
import com.neurasamu.build.neura_dub.model.MaskShapeType
import com.neurasamu.build.neura_dub.model.MaskSpace
import com.neurasamu.build.neura_dub.model.MediaType
import com.neurasamu.build.neura_dub.model.TimelineProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTrackKeyframeEngineTest {

    @Test
    fun allEasingCurvesHitExactBoundaryEndpointsAndBounceOvershoots() {
        for (preset in EasingPreset.entries) {
            val curve = EasingCurve.fromPreset(preset)
            assertEquals("f(0) for $preset", 0f, KeyframeEvaluator.evaluateEasing(curve, 0f), 0.001f)
            assertEquals("f(1) for $preset", 1f, KeyframeEvaluator.evaluateEasing(curve, 1f), 0.001f)
        }
        // Ease Out 2 must advance faster than linear at t=0.25
        val eo2 = KeyframeEvaluator.evaluateEasing(EasingCurve.EASE_OUT_2, 0.25f)
        assertTrue("EASE_OUT_2 at 0.25 should exceed 0.5, got $eo2", eo2 > 0.5f)

        // Bounce 2 must overshoot > 1.0 somewhere in mid-flight
        val maxBounce = (1..99).maxOf { KeyframeEvaluator.evaluateEasing(EasingCurve.BOUNCE_2, it / 100f) }
        assertTrue("BOUNCE_2 should overshoot > 1.0, got $maxBounce", maxBounce > 1.03f)

        // Custom linear Bezier (0,0,1,1) matches identity
        val linBez = KeyframeEvaluator.evaluateEasing(EasingCurve.customBezier(0f, 0f, 1f, 1f), 0.37f)
        assertEquals(0.37f, linBez, 0.005f)
    }

    @Test
    fun channelEvaluatorClampsBoundsAndBinarySearchesDeterministically() {
        val ch = KeyframeChannel(
            property = AnimatableProperty.POS_X,
            keyframes = listOf(
                Keyframe("k1", 500L, 0.2f, EasingCurve.LINEAR),
                Keyframe("k2", 1500L, 0.8f, EasingCurve.EASE_OUT_1),
                Keyframe("k3", 2500L, 1.0f, EasingCurve.LINEAR)
            )
        )
        assertEquals(0.2f, KeyframeEvaluator.evaluateChannel(ch, 0L), 0.001f)
        assertEquals(0.5f, KeyframeEvaluator.evaluateChannel(ch, 1000L), 0.001f)
        assertEquals(1.0f, KeyframeEvaluator.evaluateChannel(ch, 5000L), 0.001f)
    }

    @Test
    fun splitDuplicateToTrackBelowAndReplaceMediaPreserveKeyframesAndMasks() {
        var res = MultiTrackTimelineManager.addOverlayClipAsNewTrack(
            tracks = emptyList(),
            mediaUri = "content://media/card_1.png",
            mediaType = MediaType.IMAGE,
            label = "Card 1",
            playheadMs = 1000L,
            durationMs = 3000L
        )
        val origClipId = res.affectedClipId!!

        // Enable World-Space Screen-Locked Mask + Lighten Blend + Auto-Keyframed POS_Y + BLUR
        res = MultiTrackTimelineManager.updateClipBlendMode(res.tracks, origClipId, LayerBlendMode.LIGHTEN)
        res = MultiTrackTimelineManager.updateClipMask(res.tracks, origClipId) {
            MaskConfig(shape = MaskShapeType.LINEAR, space = MaskSpace.WORLD, posY = 0.65f, feather = 0.08f)
        }
        // Toggle first keyframe at start, then auto-keyframe at end without manual toggle!
        res = MultiTrackTimelineManager.toggleKeyframeAt(res.tracks, origClipId, AnimatableProperty.POS_Y, 1000L, explicitValue = 0.9f)
        res = MultiTrackTimelineManager.setOrAutoKeyframeProperty(res.tracks, origClipId, AnimatableProperty.POS_Y, 3000L, newValue = 0.3f)
        res = MultiTrackTimelineManager.toggleKeyframeAt(res.tracks, origClipId, AnimatableProperty.BLUR_RADIUS, 1000L, explicitValue = 35f)
        res = MultiTrackTimelineManager.setOrAutoKeyframeProperty(res.tracks, origClipId, AnimatableProperty.BLUR_RADIUS, 2000L, newValue = 0f)

        val clipBeforeSplit = MultiTrackTimelineManager.findClip(res.tracks, origClipId)!!.second
        assertEquals(2, clipBeforeSplit.keyframeChannels[AnimatableProperty.POS_Y]?.keyframes?.size)
        val valAtSplitBefore = KeyframeEvaluator.evaluateClipAt(clipBeforeSplit, 2000L).posY

        // 1. Split at 2000ms and verify continuous evaluation across split boundary
        val splitRes = MultiTrackTimelineManager.splitClipAt(res.tracks, origClipId, 2000L)
        val rightId = splitRes.affectedClipId!!
        val rightClip = MultiTrackTimelineManager.findClip(splitRes.tracks, rightId)!!.second
        val valAtSplitRight = KeyframeEvaluator.evaluateClipAt(rightClip, 2000L).posY
        assertEquals(valAtSplitBefore, valAtSplitRight, 0.002f)

        // 2. Duplicate to Track Below with +150ms stagger -> must allocate a 2nd track below
        val dupRes = MultiTrackTimelineManager.duplicateClipToTrackBelow(splitRes.tracks, rightId, staggerOffsetMs = 150L)
        assertEquals(2, dupRes.tracks.size)
        val dupId = dupRes.affectedClipId!!
        val dupClip = MultiTrackTimelineManager.findClip(dupRes.tracks, dupId)!!.second
        assertEquals(2150L, dupClip.timelineStartMs)
        assertEquals(LayerBlendMode.LIGHTEN, dupClip.blendMode)
        assertEquals(MaskSpace.WORLD, dupClip.maskConfig.space)
        assertEquals(rightClip.keyframeChannels[AnimatableProperty.POS_Y]?.keyframes?.size, dupClip.keyframeChannels[AnimatableProperty.POS_Y]?.keyframes?.size)

        // 3. Replace Media -> keeps 100% of keyframes, mask, blend mode intact
        val repRes = MultiTrackTimelineManager.replaceClipMedia(
            tracks = dupRes.tracks,
            clipId = dupId,
            newMediaUri = "content://media/card_2.png",
            newMediaType = MediaType.IMAGE,
            newLabel = "Card 2"
        )
        val replaced = MultiTrackTimelineManager.findClip(repRes.tracks, dupId)!!.second
        assertEquals("content://media/card_2.png", replaced.mediaUri)
        assertEquals(LayerBlendMode.LIGHTEN, replaced.blendMode)
        assertEquals(MaskSpace.WORLD, replaced.maskConfig.space)
        assertEquals(2150L, replaced.timelineStartMs)
        assertTrue(replaced.hasAnyKeyframes())

        // 4. JSON round-trip serialization check
        val project = TimelineProject(masterClockMs = 2200L, fps = 60, tracks = repRes.tracks)
        val json = MultiTrackTimelineManager.serializeProject(project)
        val restored = MultiTrackTimelineManager.deserializeProject(json)
        assertNotNull(restored)
        assertEquals(2, restored!!.tracks.size)
        assertEquals("content://media/card_2.png", restored.tracks[1].clips[0].mediaUri)
    }
}
