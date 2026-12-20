package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.ui.components.CoalescedSeekMachine
import com.neurasamu.build.neura_dub.ui.components.TimelineCoordinateEngine
import com.neurasamu.build.neura_dub.ui.components.TimelineModelHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TimelineCoordinateAndSeekTest {

    @Test
    fun roundTripTimePxWithinOnePixelForTrimmedSpedUpAndPhotoMultiClip() {
        val clips = listOf(
            // 27s video trimmed down to 21s (e.g. 2s..23s)
            VideoClipItem(
                id = "v_trim",
                label = "Trimmed.mp4",
                durationMs = 27_000L,
                trimStartRatio = 2f / 27f,
                trimEndRatio = 23f / 27f,
                speed = 1.0f
            ),
            // 10s video at 2.0x speed -> 5s visible
            VideoClipItem(
                id = "v_fast",
                label = "Fast.mp4",
                durationMs = 10_000L,
                trimStartRatio = 0f,
                trimEndRatio = 1f,
                speed = 2.0f
            ),
            // Photo resized to 5s
            VideoClipItem(
                id = "p_5s",
                label = "Photo.jpg",
                durationMs = 5_000L,
                isPhoto = true
            ),
            // 8s video at 0.5x slow-mo trimmed to half -> 8s visible
            VideoClipItem(
                id = "v_slow",
                label = "Slow.mp4",
                durationMs = 8_000L,
                trimStartRatio = 0.25f,
                trimEndRatio = 0.75f,
                speed = 0.5f
            )
        )

        val totalMs = TimelineCoordinateEngine.totalVisibleDurationMs(clips)
        assertEquals(39_000L, totalMs)

        val scales = listOf(12.8f, 64f, 160f, 384f) // 0.2x .. 6.0x zoom scales
        for (pxPerSec in scales) {
            val sampleTimes = listOf(0L, 500L, 10_500L, 21_000L, 23_500L, 26_000L, 28_500L, 31_000L, 35_000L, totalMs)
            for (t in sampleTimes) {
                val px = TimelineCoordinateEngine.visibleTimeMsToScrollPx(t, pxPerSec, clips)
                val roundTripMs = TimelineCoordinateEngine.scrollToVisibleTimeMs(
                    scrollLeftPx = px.toFloat(),
                    playheadXPx = 500f,
                    originXPx = 500f,
                    pxPerSec = pxPerSec,
                    clips = clips,
                    totalDurationMs = totalMs
                )
                val roundTripPx = TimelineCoordinateEngine.visibleTimeMsToPxFloat(roundTripMs, pxPerSec, totalMs)
                assertTrue(
                    "Round-trip drift > 1px at pxPerSec=$pxPerSec t=$t (px=$px rtPx=$roundTripPx)",
                    abs(roundTripPx - px.toFloat()) <= 1.0f
                )
            }
        }
    }

    @Test
    fun durationShrinkAndPhotoExpansionUpdateStripWidthAndHitTestImmediately() {
        val pxPerSecDp = 64f
        val video22s = VideoClipItem(
            id = "v1",
            label = "Clip.mp4",
            durationMs = 27_000L,
            trimStartRatio = 0f,
            trimEndRatio = 22f / 27f
        )
        val video21s = video22s.copy(trimEndRatio = 21f / 27f)

        val w22 = TimelineCoordinateEngine.visibleStripWidthDp(listOf(video22s), pxPerSecDp)
        val w21 = TimelineCoordinateEngine.visibleStripWidthDp(listOf(video21s), pxPerSecDp)
        assertEquals(22.0 * pxPerSecDp, w22, 0.5)
        assertEquals(21.0 * pxPerSecDp, w21, 0.5)

        val photo2s = VideoClipItem(id = "p1", label = "Img.jpg", durationMs = 2_000L, isPhoto = true)
        val photo5s = photo2s.copy(durationMs = 5_000L)
        assertEquals(2.0 * pxPerSecDp, TimelineCoordinateEngine.visibleStripWidthDp(listOf(photo2s), pxPerSecDp), 0.1)
        assertEquals(5.0 * pxPerSecDp, TimelineCoordinateEngine.visibleStripWidthDp(listOf(photo5s), pxPerSecDp), 0.1)

        // Hit-test lands cleanly on 2nd clip right after trimmed 1st clip ends (at 21.5s)
        val multi = listOf(video21s, photo5s)
        val hit = TimelineCoordinateEngine.hitTestModel(
            touchXPx = 500f,
            touchYPx = 120f,
            scrollLeftPx = 21.5f * 100f,
            originXPx = 500f,
            pxPerSec = 100f,
            showAudioLanes = false,
            audioViewportTopPx = 0f,
            audioViewportBottomPx = 0f,
            videoRowTopPx = 100f,
            videoRowBottomPx = 160f,
            visibleLanesTopToBottom = emptyList(),
            hasCollapsedBar = false,
            collapsedBarBottomPx = 0f,
            rowHeightPx = 40f,
            audioClips = emptyList(),
            videoClips = multi
        )
        assertTrue(hit is TimelineModelHit.VideoHit && hit.clip.id == "p1")
    }

    @Test
    fun extremePhotoDuration22000sRoundTripsWithoutOverflow() {
        val longPhoto = listOf(
            VideoClipItem(id = "p_huge", label = "Huge.jpg", durationMs = 22_000_000L, isPhoto = true)
        )
        val totalMs = TimelineCoordinateEngine.totalVisibleDurationMs(longPhoto)
        assertEquals(22_000_000L, totalMs)
        val pxPerSec = 0.05f // clamped safe scale
        val px = TimelineCoordinateEngine.visibleTimeMsToScrollPx(11_000_000L, pxPerSec, longPhoto)
        val backMs = TimelineCoordinateEngine.pxToVisibleTimeMs(px.toFloat(), pxPerSec, totalMs)
        val backPx = TimelineCoordinateEngine.visibleTimeMsToPxFloat(backMs, pxPerSec, totalMs)
        assertTrue(abs(backPx - px.toFloat()) <= 1.0f)
    }

    @Test
    fun coalescedSeekMachineNeverOverlapsDuringTwoSecondDragAndSettlesOnceExact() {
        val machine = CoalescedSeekMachine(watchdogMs = 800L)
        var now = 0L
        var activeSeeks = 0
        var completeAt = -1L

        // Simulate 2-second 60Hz drag (120 touch events), where each HW codec seek takes ~60ms
        for (i in 0 until 120) {
            now = i * 16L
            if (completeAt in 0L..now) {
                activeSeeks--
                val next = machine.onSeekComplete(now)
                if (next != null) {
                    assertFalse("During drag only SEEK_CLOSEST_SYNC allowed", next.exactFrame)
                    activeSeeks++
                    assertEquals("Strictly 1 in-flight seek!", 1, activeSeeks)
                    completeAt = now + 60L
                } else {
                    completeAt = -1L
                }
            }
            val targetMs = i * 80
            val cmd = machine.enqueueScrub(targetMs, now)
            if (cmd != null) {
                assertFalse(cmd.exactFrame)
                activeSeeks++
                assertEquals("Strictly 1 in-flight seek!", 1, activeSeeks)
                completeAt = now + 60L
            }
        }

        // Finger up while a seek may still be in-flight -> queued, NOT overlapping!
        val settleNow = 2_000L
        val settleCmd = machine.enqueueExactSettle(9_520, fps = 30f, nowMs = settleNow)
        if (activeSeeks == 1) {
            assertNull("Must wait for in-flight seek before issuing exact settle", settleCmd)
            val afterComplete = machine.onSeekComplete(settleNow + 40L)
            assertNotNull("Exact settle must fire on onSeekComplete", afterComplete)
            assertTrue(afterComplete!!.exactFrame)
            // Verify frame-grid snapping: (round(9.52 * 30) + 0.5) / 30 = 286.5 / 30 = 9550ms
            assertEquals(9_550, afterComplete.targetLocalMs)
            assertNull(machine.onSeekComplete(settleNow + 100L))
        } else {
            assertNotNull(settleCmd)
            assertTrue(settleCmd!!.exactFrame)
        }

        assertEquals(0, machine.overlapViolationCount)
        assertEquals(1, machine.issuedExactCount)
        assertTrue("Seeks in 2s drag must be bounded (< 40), got ${machine.issuedSyncCount}", machine.issuedSyncCount in 1..40)
        assertTrue("Events must coalesce while in-flight", machine.coalescedDropCount > 50)
    }

    @Test
    fun frameStepAndMmSsFfTimecodeAreExactAcrossFrameRates() {
        // 30fps: 12.5s = 00:12.15
        assertEquals("00:12.15", TimelineCoordinateEngine.formatMmSsFf(12_500L, 30f))
        assertEquals("01:05.00", TimelineCoordinateEngine.formatMmSsFf(65_000L, 30f))
        // 24fps: 10.5s = 00:10.12
        assertEquals("00:10.12", TimelineCoordinateEngine.formatMmSsFf(10_500L, 24f))

        // Step +1 frame and -1 frame at 30fps
        val stepFwd = TimelineCoordinateEngine.stepTimeMsByFrames(1_000L, +1, 30f, 10_000L)
        assertEquals(1_033L, stepFwd)
        val stepBack = TimelineCoordinateEngine.stepTimeMsByFrames(stepFwd, -1, 30f, 10_000L)
        assertEquals(1_000L, stepBack)

        // Clamps safely at 0 and totalDurationMs
        assertEquals(0L, TimelineCoordinateEngine.stepTimeMsByFrames(0L, -1, 30f, 10_000L))
        assertEquals(10_000L, TimelineCoordinateEngine.stepTimeMsByFrames(10_000L, +1, 30f, 10_000L))
    }
}
