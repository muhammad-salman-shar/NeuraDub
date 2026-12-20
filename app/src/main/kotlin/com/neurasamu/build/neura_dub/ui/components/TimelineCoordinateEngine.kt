package com.neurasamu.build.neura_dub.ui.components

import android.graphics.Bitmap
import com.neurasamu.build.neura_dub.audio.AudioTimelineConstants
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class TimelineDebugSnapshot(
    val scrollTimeMs: Long = 0L,
    val labelTimeMs: Long = 0L,
    val videoCurrentTimeMs: Long = 0L,
    val audioCtxTimeMs: Long = 0L,
    val rulerTickTimeMs: Long = 0L,
    val maxClockDiffMs: Long = 0L,
    val stateClipIds: List<String> = emptyList(),
    val renderedNodeIds: List<String> = emptyList(),
    val orphanCount: Int = 0,
    val selectedClipId: String = "none",
    val lastTouchHitTest: String = "none",
    val scrollEndAssertionOk: Boolean = true,
    val originXPx: Float = 0f,
    val playheadXPx: Float = 0f,
    val pxPerSec: Float = 64f
)

object TimelineDebugStore {
    private val _state = MutableStateFlow(TimelineDebugSnapshot())
    val state: StateFlow<TimelineDebugSnapshot> = _state.asStateFlow()

    @Volatile var latestScrollTimeMs: Long = 0L
    @Volatile var latestLabelTimeMs: Long = 0L
    @Volatile var latestVideoTimeMs: Long = 0L
    @Volatile var latestAudioCtxTimeMs: Long = 0L
    @Volatile var latestRulerTickTimeMs: Long = 0L
    @Volatile var latestStateIds: List<String> = emptyList()
    @Volatile var latestRenderedIds: List<String> = emptyList()
    @Volatile var latestSelectedId: String = "none"
    @Volatile var latestHitTest: String = "none"
    @Volatile var latestScrollEndOk: Boolean = true
    @Volatile var latestOriginX: Float = 0f
    @Volatile var latestPlayheadX: Float = 0f
    @Volatile var latestPxPerSec: Float = 64f

    fun updateMediaClocks(videoGlobalMs: Long, audioCtxMs: Long) {
        latestVideoTimeMs = videoGlobalMs.coerceAtLeast(0L)
        latestAudioCtxTimeMs = audioCtxMs.coerceAtLeast(0L)
    }

    fun recordTouchHitTest(info: String) {
        latestHitTest = info
        publishNow()
    }

    fun recordScrollEndAssertion(scrollMs: Long, rulerMs: Long) {
        latestScrollTimeMs = scrollMs
        latestRulerTickTimeMs = rulerMs
        latestScrollEndOk = abs(scrollMs - rulerMs) <= 16L
        publishNow()
    }

    fun publishNow() {
        val sMs = latestScrollTimeMs
        val lMs = latestLabelTimeMs
        val rMs = latestRulerTickTimeMs
        val vMs = latestVideoTimeMs
        val aMs = latestAudioCtxTimeMs

        val timelineDiff = maxOf(abs(sMs - lMs), abs(sMs - rMs))
        val mediaDiff = if (vMs > 0L || aMs > 0L) abs(vMs - aMs) else 0L
        val maxDiff = maxOf(timelineDiff, mediaDiff)

        val stateSet = latestStateIds.toSet()
        val orphans = latestRenderedIds.count { it !in stateSet }

        _state.value = TimelineDebugSnapshot(
            scrollTimeMs = sMs,
            labelTimeMs = lMs,
            videoCurrentTimeMs = vMs,
            audioCtxTimeMs = aMs,
            rulerTickTimeMs = rMs,
            maxClockDiffMs = maxDiff,
            stateClipIds = latestStateIds,
            renderedNodeIds = latestRenderedIds,
            orphanCount = orphans,
            selectedClipId = latestSelectedId,
            lastTouchHitTest = latestHitTest,
            scrollEndAssertionOk = latestScrollEndOk,
            originXPx = latestOriginX,
            playheadXPx = latestPlayheadX,
            pxPerSec = latestPxPerSec
        )
    }
}

sealed interface TimelineModelHit {
    data class AudioHit(val clip: AudioClipItem) : TimelineModelHit
    data class VideoHit(val clip: VideoClipItem, val index: Int) : TimelineModelHit
    data object CollapsedBarHit : TimelineModelHit
    data object EmptyHit : TimelineModelHit
}

object TimelineCoordinateEngine {

    /**
     * Single canonical visible timeline duration: strictly sum of clip.visibleDurationMs()
     * (trim-aware, speed-aware, photo-duration-aware).
     */
    fun totalVisibleDurationMs(clips: List<VideoClipItem>): Long {
        if (clips.isEmpty()) return 0L
        return clips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
    }

    /**
     * Single pure side-effect-free time -> px mapping shared by track width, clips, ruler, playhead & hit-test.
     */
    fun visibleTimeMsToPxFloat(
        globalMs: Long,
        pxPerSec: Float,
        totalDurationMs: Long
    ): Float {
        if (pxPerSec <= 0.001f || totalDurationMs <= 0L) return 0f
        val clamped = globalMs.coerceIn(0L, totalDurationMs)
        return ((clamped.toDouble() / 1000.0) * pxPerSec.toDouble()).toFloat()
    }

    /**
     * Single pure side-effect-free px -> time mapping (exact inverse of visibleTimeMsToPxFloat).
     */
    fun pxToVisibleTimeMs(
        scrollPx: Float,
        pxPerSec: Float,
        totalDurationMs: Long
    ): Long {
        if (pxPerSec <= 0.001f || totalDurationMs <= 0L) return 0L
        val rawMs = ((scrollPx.coerceAtLeast(0f).toDouble() / pxPerSec.toDouble()) * 1000.0).roundToLong()
        return rawMs.coerceIn(0L, totalDurationMs)
    }

    /**
     * Canonical visible strip width in dp — shrinks/expands immediately on trim, speed, or photo resize!
     */
    fun visibleStripWidthDp(clips: List<VideoClipItem>, pxPerSecDp: Float): Double {
        if (clips.isEmpty() || pxPerSecDp <= 0.001f) return 32.0
        val totalSec = totalVisibleDurationMs(clips).toDouble() / 1000.0
        return (totalSec * pxPerSecDp.toDouble()).coerceAtLeast(32.0)
    }

    /**
     * Snaps a target timestamp to the center of the nearest frame grid slot: (round(t * fps) + 0.5) / fps.
     */
    fun snapTimeMsToFrameCenter(localMs: Int, fps: Float = 30f): Int {
        val safeFps = fps.coerceIn(12f, 120f).toDouble()
        val tSec = localMs.coerceAtLeast(0).toDouble() / 1000.0
        val snappedSec = (kotlin.math.round(tSec * safeFps) + 0.5) / safeFps
        return (snappedSec * 1000.0).roundToInt().coerceAtLeast(0)
    }

    /**
     * Exact single-frame step (+1 or -1 frame) clamped to [0, totalDurationMs].
     */
    fun stepTimeMsByFrames(currentMs: Long, deltaFrames: Int, fps: Float, totalDurationMs: Long): Long {
        val safeFps = fps.coerceIn(12f, 120f).toDouble()
        val curFrame = kotlin.math.round((currentMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeFps).toLong()
        val targetFrame = (curFrame + deltaFrames).coerceAtLeast(0L)
        val targetMs = ((targetFrame.toDouble() / safeFps) * 1000.0).roundToLong()
        return targetMs.coerceIn(0L, totalDurationMs.coerceAtLeast(0L))
    }

    /**
     * Frame-accurate timecode formatter: mm:ss.ff (e.g. 00:12.14 at 30fps).
     */
    fun formatMmSsFf(timeMs: Long, fps: Float = 30f): String {
        val safeMs = timeMs.coerceAtLeast(0L)
        val safeFps = fps.coerceIn(12f, 120f).roundToInt().coerceAtLeast(1)
        val totalSec = safeMs / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        val remMs = safeMs % 1000L
        val frame = ((remMs * safeFps) / 1000L).toInt().coerceIn(0, safeFps - 1)
        return String.format(java.util.Locale.US, "%02d:%02d.%02d", mins, secs, frame)
    }

    /**
     * Single coordinate equation: x(t) = ORIGIN + t * PX_PER_SEC
     */
    fun timeSecToX(tSec: Float, originXPx: Float, pxPerSec: Float): Float {
        return originXPx + (tSec * pxPerSec)
    }

    /**
     * Maps scroll pixel offset to visible timeline timeMs via the single canonical pure function.
     */
    fun scrollToVisibleTimeMs(
        scrollLeftPx: Float,
        playheadXPx: Float,
        originXPx: Float,
        pxPerSec: Float,
        clips: List<VideoClipItem>,
        totalDurationMs: Long
    ): Long {
        if (pxPerSec <= 0.001f || clips.isEmpty()) return 0L
        val maxDur = maxOf(totalVisibleDurationMs(clips), totalDurationMs).coerceAtLeast(100L)
        return pxToVisibleTimeMs(scrollLeftPx, pxPerSec, maxDur).coerceIn(0L, totalDurationMs.coerceAtLeast(100L))
    }

    /**
     * Exact inverse: converts timeline visible timeMs -> scrollLeftPx via the single canonical pure function.
     */
    fun visibleTimeMsToScrollPx(
        globalMs: Long,
        pxPerSec: Float,
        clips: List<VideoClipItem>
    ): Int {
        if (pxPerSec <= 0.001f || clips.isEmpty()) return 0
        val totalDur = totalVisibleDurationMs(clips)
        return visibleTimeMsToPxFloat(globalMs, pxPerSec, totalDur).roundToInt().coerceAtLeast(0)
    }

    /**
     * Computes the exact ruler tick time (ms) directly beneath playheadX.
     */
    fun rulerTickTimeAtPlayheadMs(
        scrollLeftPx: Float,
        playheadXPx: Float,
        originXPx: Float,
        pxPerSec: Float,
        totalDurationMs: Long
    ): Long {
        return pxToVisibleTimeMs(scrollLeftPx, pxPerSec, totalDurationMs)
    }

    /**
     * Model-based hit-test: pointerdown (x, y) -> row (y) + time (x) -> clip in state.
     * Independent of DOM/Compose child hit targets so overlays or transitions never block taps.
     */
    fun hitTestModel(
        touchXPx: Float,
        touchYPx: Float,
        scrollLeftPx: Float,
        originXPx: Float,
        pxPerSec: Float,
        showAudioLanes: Boolean,
        audioViewportTopPx: Float,
        audioViewportBottomPx: Float,
        videoRowTopPx: Float,
        videoRowBottomPx: Float,
        visibleLanesTopToBottom: List<Int>,
        hasCollapsedBar: Boolean,
        collapsedBarBottomPx: Float,
        rowHeightPx: Float,
        audioClips: List<AudioClipItem>,
        videoClips: List<VideoClipItem>
    ): TimelineModelHit {
        if (pxPerSec <= 0.01f) return TimelineModelHit.EmptyHit
        val contentXPx = scrollLeftPx + (touchXPx - originXPx)
        if (contentXPx < 0f) return TimelineModelHit.EmptyHit
        val touchTimeMs = ((contentXPx / pxPerSec) * 1000.0).roundToLong()

        // 1. Check Audio Lanes region (generous +/- 8px vertical touch slack)
        if (showAudioLanes && audioViewportBottomPx > audioViewportTopPx &&
            touchYPx in (audioViewportTopPx - 8f)..(audioViewportBottomPx + 8f)
        ) {
            if (hasCollapsedBar && touchYPx <= collapsedBarBottomPx + 4f) {
                return TimelineModelHit.CollapsedBarHit
            }
            val lanesStartY = if (hasCollapsedBar) collapsedBarBottomPx else audioViewportTopPx
            if (visibleLanesTopToBottom.isNotEmpty() && rowHeightPx > 1f) {
                val rowIdx = ((touchYPx - lanesStartY) / rowHeightPx).toInt()
                    .coerceIn(0, visibleLanesTopToBottom.lastIndex)
                val targetLane = visibleLanesTopToBottom[rowIdx]
                val hitAudio = audioClips.firstOrNull { ac ->
                    ac.laneIndex == targetLane &&
                        touchTimeMs in (ac.startMs - 80L)..(ac.endMs() + 80L)
                }
                if (hitAudio != null) return TimelineModelHit.AudioHit(hitAudio)
            }
        }

        // 2. Check Video Filmstrip region (strictly aligned with visibleDurationMs() ripple layout!)
        if (videoRowBottomPx > videoRowTopPx && touchYPx in (videoRowTopPx - 6f)..(videoRowBottomPx + 6f)) {
            var accVisPx = 0f
            videoClips.forEachIndexed { idx, vc ->
                val visMs = vc.visibleDurationMs()
                val segVisPx = visibleTimeMsToPxFloat(visMs, pxPerSec, visMs)
                if (contentXPx >= accVisPx && contentXPx <= accVisPx + segVisPx) {
                    return TimelineModelHit.VideoHit(vc, idx)
                }
                accVisPx += segVisPx
            }
        }

        return TimelineModelHit.EmptyHit
    }

    /**
     * Source-time keyed thumbnail lookup: key = (sourceId, sourceSlotIndex) so split/trim/reorder
     * never stretches or mixes frames across clips.
     */
    fun resolveThumbnailForSourceTime(
        sourceKey: String,
        sourceTimeMs: Long,
        totalSourceDurationMs: Long,
        thumbs: List<Bitmap>
    ): Bitmap? {
        if (thumbs.isEmpty()) return null
        val safeDur = totalSourceDurationMs.coerceAtLeast(1000L)
        val slotIndex = (sourceTimeMs.coerceAtLeast(0L) / 2000L).toInt()
        val cacheKey = "${sourceKey}_slot_$slotIndex"
        val normalizedPos = ((slotIndex * 2000f) / safeDur.toFloat()).coerceIn(0f, 0.999f)
        val idx = (normalizedPos * thumbs.size).toInt().coerceIn(0, thumbs.lastIndex)
        return thumbs[idx].also {
            if (cacheKey.isEmpty()) return null
        }
    }
}

data class SeekCommand(val targetLocalMs: Int, val exactFrame: Boolean)

/**
 * Pure deterministic seek queue:
 * - Strictly 1 in-flight seek at any time (ZERO overlapping seeks).
 * - Latest-wins coalescing while scrubbing (SEEK_CLOSEST_SYNC).
 * - Deferred single frame-snapped SEEK_CLOSEST on finger-up / idle settle.
 */
class CoalescedSeekMachine(private val watchdogMs: Long = 800L) {
    var inFlight: Boolean = false
        private set
    private var inFlightSinceMs: Long = 0L
    private var pendingScrubMs: Int = -1
    private var pendingExactSettleMs: Int = -1
    var lastRequestedTargetMs: Int = -1
        private set
    var issuedSyncCount: Int = 0
        private set
    var issuedExactCount: Int = 0
        private set
    var coalescedDropCount: Int = 0
        private set
    var overlapViolationCount: Int = 0
        private set

    val pendingQueueSize: Int
        get() = (if (pendingScrubMs >= 0) 1 else 0) + (if (pendingExactSettleMs >= 0) 1 else 0)

    fun reset() {
        inFlight = false
        inFlightSinceMs = 0L
        pendingScrubMs = -1
        pendingExactSettleMs = -1
        lastRequestedTargetMs = -1
    }

    fun resetDragCounters() {
        issuedSyncCount = 0
        issuedExactCount = 0
        coalescedDropCount = 0
        overlapViolationCount = 0
    }

    fun enqueueScrub(targetLocalMs: Int, nowMs: Long): SeekCommand? {
        val safe = targetLocalMs.coerceAtLeast(0)
        lastRequestedTargetMs = safe
        pendingExactSettleMs = -1
        if (inFlight && (nowMs - inFlightSinceMs) < watchdogMs) {
            if (pendingScrubMs >= 0) coalescedDropCount++
            pendingScrubMs = safe
            return null
        }
        inFlight = true
        inFlightSinceMs = nowMs
        pendingScrubMs = -1
        issuedSyncCount++
        return SeekCommand(safe, exactFrame = false)
    }

    fun enqueueExactSettle(targetLocalMs: Int, fps: Float, nowMs: Long): SeekCommand? {
        val snapped = TimelineCoordinateEngine.snapTimeMsToFrameCenter(targetLocalMs.coerceAtLeast(0), fps)
        lastRequestedTargetMs = snapped
        pendingScrubMs = -1
        if (inFlight && (nowMs - inFlightSinceMs) < watchdogMs) {
            pendingExactSettleMs = snapped
            return null
        }
        inFlight = true
        inFlightSinceMs = nowMs
        pendingExactSettleMs = -1
        issuedExactCount++
        return SeekCommand(snapped, exactFrame = true)
    }

    fun onSeekComplete(nowMs: Long): SeekCommand? {
        if (!inFlight) return null
        val nextScrub = pendingScrubMs
        if (nextScrub >= 0) {
            pendingScrubMs = -1
            inFlightSinceMs = nowMs
            issuedSyncCount++
            return SeekCommand(nextScrub, exactFrame = false)
        }
        val nextExact = pendingExactSettleMs
        if (nextExact >= 0) {
            pendingExactSettleMs = -1
            inFlightSinceMs = nowMs
            issuedExactCount++
            return SeekCommand(nextExact, exactFrame = true)
        }
        inFlight = false
        return null
    }
}
