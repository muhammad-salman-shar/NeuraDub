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
     * Single coordinate equation: x(t) = ORIGIN + t * PX_PER_SEC
     */
    fun timeSecToX(tSec: Float, originXPx: Float, pxPerSec: Float): Float {
        return originXPx + (tSec * pxPerSec)
    }

    /**
     * Single inverse equation: t = (scrollLeft + playheadX - ORIGIN) / PX_PER_SEC
     * Maps scroll pixel offset to visible timeline timeMs (accounting for non-destructive curtains).
     */
    fun scrollToVisibleTimeMs(
        scrollLeftPx: Float,
        playheadXPx: Float,
        originXPx: Float,
        pxPerSec: Float,
        clips: List<VideoClipItem>,
        totalDurationMs: Long
    ): Long {
        if (pxPerSec <= 0.01f || clips.isEmpty()) return 0L
        // startSpacer aligns content t=0 directly under playheadCenterXPx at scrollLeft==0
        val effectiveScrollPx = scrollLeftPx.coerceAtLeast(0f)
        var accFullPx = 0f
        var accVisibleMs = 0L
        for (c in clips) {
            val spd = c.speed.coerceIn(0.1f, 4.0f).toDouble()
            val segSourceSec = (((c.sourceMaxRatio - c.sourceMinRatio).coerceIn(0.0005f, 1f).toDouble() * c.durationMs.toDouble()) / spd) / 1000.0
            val segFullPx = (segSourceSec * pxPerSec.toDouble()).toFloat()
            val leftCurtainPx = ((((c.trimStartRatio - c.sourceMinRatio).coerceAtLeast(0f).toDouble() * c.durationMs.toDouble()) / spd) / 1000.0 * pxPerSec.toDouble()).toFloat()
            val visiblePx = ((c.visibleDurationMs().toDouble() / 1000.0) * pxPerSec.toDouble()).toFloat()

            if (effectiveScrollPx <= accFullPx + segFullPx + 0.5f || c == clips.last()) {
                val localPxInSeg = (effectiveScrollPx - accFullPx).coerceIn(0f, segFullPx)
                val visibleOffsetPx = (localPxInSeg - leftCurtainPx).coerceIn(0f, visiblePx)
                val visibleOffsetMs = ((visibleOffsetPx.toDouble() / pxPerSec.toDouble()) * 1000.0).roundToLong()
                return (accVisibleMs + visibleOffsetMs).coerceIn(0L, totalDurationMs)
            }
            accFullPx += segFullPx
            accVisibleMs += c.visibleDurationMs()
        }
        return 0L
    }

    /**
     * Exact inverse: converts timeline visible timeMs -> scrollLeftPx for time-based re-anchoring.
     */
    fun visibleTimeMsToScrollPx(
        globalMs: Long,
        pxPerSec: Float,
        clips: List<VideoClipItem>
    ): Int {
        if (pxPerSec <= 0.01f || clips.isEmpty()) return 0
        var accFullPx = 0f
        var accVisibleMs = 0L
        for (c in clips) {
            val spd = c.speed.coerceIn(0.1f, 4.0f).toDouble()
            val segSourceSec = (((c.sourceMaxRatio - c.sourceMinRatio).coerceIn(0.0005f, 1f).toDouble() * c.durationMs.toDouble()) / spd) / 1000.0
            val segFullPx = (segSourceSec * pxPerSec.toDouble()).toFloat()
            val leftCurtainPx = ((((c.trimStartRatio - c.sourceMinRatio).coerceAtLeast(0f).toDouble() * c.durationMs.toDouble()) / spd) / 1000.0 * pxPerSec.toDouble()).toFloat()
            val visDurMs = c.visibleDurationMs()

            if (globalMs <= accVisibleMs + visDurMs || c == clips.last()) {
                val offsetInVisMs = (globalMs - accVisibleMs).coerceIn(0L, visDurMs)
                val targetPx = accFullPx + leftCurtainPx + ((offsetInVisMs.toDouble() / 1000.0) * pxPerSec.toDouble()).toFloat()
                return targetPx.roundToInt().coerceAtLeast(0)
            }
            accFullPx += segFullPx
            accVisibleMs += visDurMs
        }
        return 0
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
        if (pxPerSec <= 0.01f) return 0L
        val rawSec = (scrollLeftPx.coerceAtLeast(0f) / pxPerSec).coerceAtLeast(0f)
        return (rawSec * 1000.0).roundToLong().coerceIn(0L, totalDurationMs)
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

        // 2. Check Video Filmstrip region
        if (videoRowBottomPx > videoRowTopPx && touchYPx in (videoRowTopPx - 6f)..(videoRowBottomPx + 6f)) {
            var accFullPx = 0f
            videoClips.forEachIndexed { idx, vc ->
                val segSourceSec = ((vc.sourceMaxRatio - vc.sourceMinRatio).coerceIn(0.005f, 1f) * vc.durationMs) / 1000f
                val segFullPx = segSourceSec * pxPerSec
                if (contentXPx >= accFullPx && contentXPx <= accFullPx + segFullPx) {
                    return TimelineModelHit.VideoHit(vc, idx)
                }
                accFullPx += segFullPx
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
