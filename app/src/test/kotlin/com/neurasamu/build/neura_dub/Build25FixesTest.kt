package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.ui.components.SpeedCurvePlaybackHelper
import com.neurasamu.build.neura_dub.ui.components.StripLaneCollisionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build25FixesTest {

    @Test
    fun unlimitedScrollableLanesAndBottomUpDragPreventLayoutJump() {
        // At rest with 1 used lane (lane 0), dragging adds only 1 lane (2 total, never jumps to 4)
        assertEquals(1, StripLaneCollisionEngine.computeEffectiveLaneCount(maxUsedLane = 0, isDragging = false))
        assertEquals(2, StripLaneCollisionEngine.computeEffectiveLaneCount(maxUsedLane = 0, isDragging = true))

        // 8 lanes stack cleanly while visible viewport caps at 4 rows
        assertEquals(8, StripLaneCollisionEngine.computeEffectiveLaneCount(maxUsedLane = 7, isDragging = false))
        assertEquals(4, StripLaneCollisionEngine.computeVisibleRows(8))

        // Bottom-up drag: negative dy (dragging UP) increments laneIndex; positive dy (dragging DOWN) decrements
        assertEquals(2, StripLaneCollisionEngine.computeBottomUpTargetLane(originLane = 1, accumDyPx = -96f, rowHeightPx = 96f, laneCount = 4))
        assertEquals(0, StripLaneCollisionEngine.computeBottomUpTargetLane(originLane = 1, accumDyPx = 96f, rowHeightPx = 96f, laneCount = 4))

        // PiP unlimited lanes auto-assignment
        val pips = (0 until 6).map { i ->
            PipClipItem(id = "p$i", uriString = "u$i", startTimeMs = 0L, durationMs = 2000L, laneIndex = i)
        }
        val spans = pips.map { StripLaneCollisionEngine.Span(it.id, it.startTimeMs, it.durationMs, it.laneIndex) }
        assertEquals(6, StripLaneCollisionEngine.findFirstFreeLane(spans, startMs = 500L, durationMs = 1000L))
    }

    @Test
    fun speedCurveSmooths1xTo01xWithoutSuddenStepPauseStutter() {
        // Default hardware playback stays active all the way down to 0.1x
        assertFalse(
            SpeedCurvePlaybackHelper.shouldUseSoftwareStepSlowMo(
                desiredSpeed = 0.1f,
                hwMinSupportedSpeed = SpeedCurvePlaybackHelper.DEFAULT_HW_MIN_SPEED,
                playbackParamsUnsupported = false
            )
        )
        // Only falls back to software step if device raises hwMinSupportedSpeed to 0.5f
        assertTrue(
            SpeedCurvePlaybackHelper.shouldUseSoftwareStepSlowMo(
                desiredSpeed = 0.1f,
                hwMinSupportedSpeed = SpeedCurvePlaybackHelper.FALLBACK_HW_MIN_SPEED,
                playbackParamsUnsupported = false
            )
        )
        // Smooth exponential glide from 1.0x -> 0.1x over multiple 16ms frames
        var spd = 1.0f
        spd = SpeedCurvePlaybackHelper.smoothTransitionSpeed(spd, 0.1f, dtMs = 16L)
        assertTrue("Expected smooth intermediate speed, got $spd", spd in 0.72f..0.92f)
        repeat(20) {
            spd = SpeedCurvePlaybackHelper.smoothTransitionSpeed(spd, 0.1f, dtMs = 16L)
        }
        assertEquals(0.1f, spd, 0.02f)

        // Fallback seek cadence never spams 33ms SEEK_CLOSEST
        assertTrue(SpeedCurvePlaybackHelper.stepSeekIntervalMs(0.1f) >= 120L)
    }
}
