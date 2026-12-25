package com.neurasamu.build.neura_dub.ui.components

import kotlin.math.roundToInt

/**
 * Build 25: Pure-Kotlin Unlimited Multi-Lane Collision & Layout Engine for
 * Animation, Effects, Adjust, and PiP strips.
 * - Supports unlimited stacked lanes (up to 64), showing up to 4 visible rows with smooth vertical scroll.
 * - Bottom-up lane indexing (lane 0 anchored right above the video track) prevents layout jumps on drag start.
 * - Strict non-overlap per lane: live RED feedback during drag + snap-back on drop.
 */
object StripLaneCollisionEngine {
    const val MAX_VISIBLE_STRIP_LANES = 4
    const val MAX_STRIP_LANES = 64

    data class Span(
        val id: String,
        val startMs: Long,
        val durationMs: Long,
        val laneIndex: Int
    ) {
        val endMs: Long get() = startMs + durationMs.coerceAtLeast(1L)
    }

    fun hasOverlap(
        spans: List<Span>,
        laneIndex: Int,
        startMs: Long,
        durationMs: Long,
        excludeId: String? = null
    ): Boolean {
        val lane = laneIndex.coerceIn(0, MAX_STRIP_LANES - 1)
        val reqStart = startMs.coerceAtLeast(0L)
        val reqEnd = reqStart + durationMs.coerceAtLeast(1L)
        return spans.any { other ->
            other.id != excludeId &&
                other.laneIndex.coerceIn(0, MAX_STRIP_LANES - 1) == lane &&
                reqStart < other.endMs &&
                reqEnd > other.startMs
        }
    }

    fun findFirstFreeLane(
        spans: List<Span>,
        startMs: Long,
        durationMs: Long,
        excludeId: String? = null,
        preferredLane: Int = 0,
        maxLanes: Int = MAX_STRIP_LANES
    ): Int? {
        val limit = maxLanes.coerceIn(1, MAX_STRIP_LANES)
        val pref = preferredLane.coerceIn(0, limit - 1)
        if (!hasOverlap(spans, pref, startMs, durationMs, excludeId)) return pref
        for (lane in 0 until limit) {
            if (lane != pref && !hasOverlap(spans, lane, startMs, durationMs, excludeId)) {
                return lane
            }
        }
        return null
    }

    /**
     * Adds exactly 1 extra drop-target lane above existing lanes while dragging (never jumps 1->4).
     */
    fun computeEffectiveLaneCount(maxUsedLane: Int, isDragging: Boolean): Int {
        val base = (maxUsedLane.coerceAtLeast(0) + 1).coerceIn(1, MAX_STRIP_LANES)
        return if (isDragging) (base + 1).coerceAtMost(MAX_STRIP_LANES) else base
    }

    /** Caps visible viewport rows at 4; 5+ lanes scroll smoothly inside the viewport. */
    fun computeVisibleRows(laneCount: Int): Int =
        laneCount.coerceIn(1, MAX_VISIBLE_STRIP_LANES)

    /**
     * Bottom-up lane drag mapping:
     * Dragging UP (negative dy) moves to a higher lane (+1); dragging DOWN (positive dy) moves to a lower lane (-1).
     */
    fun computeBottomUpTargetLane(
        originLane: Int,
        accumDyPx: Float,
        rowHeightPx: Float,
        laneCount: Int
    ): Int {
        val step = rowHeightPx.coerceAtLeast(1f)
        val laneDelta = (-accumDyPx / step).roundToInt()
        val maxIdx = (laneCount - 1).coerceIn(0, MAX_STRIP_LANES - 1)
        return (originLane + laneDelta).coerceIn(0, maxIdx)
    }

    fun clampLeftTrimNoOverlap(
        spans: List<Span>,
        clipId: String,
        laneIndex: Int,
        requestedStartMs: Long,
        fixedEndMs: Long,
        minDurationMs: Long
    ): Long {
        val lane = laneIndex.coerceIn(0, MAX_STRIP_LANES - 1)
        val maxStart = (fixedEndMs - minDurationMs).coerceAtLeast(0L)
        val leftNeighborEnd = spans
            .filter { it.id != clipId && it.laneIndex.coerceIn(0, MAX_STRIP_LANES - 1) == lane && it.endMs <= fixedEndMs }
            .filter { it.startMs < fixedEndMs && it.endMs <= (fixedEndMs - minDurationMs) + 1L }
            .maxOfOrNull { it.endMs } ?: 0L
        val minAllowed = leftNeighborEnd.coerceAtMost(maxStart)
        return requestedStartMs.coerceIn(minAllowed, maxStart)
    }

    fun clampRightTrimNoOverlap(
        spans: List<Span>,
        clipId: String,
        laneIndex: Int,
        fixedStartMs: Long,
        requestedDurationMs: Long,
        projectMaxDurationMs: Long,
        minDurationMs: Long
    ): Long {
        val lane = laneIndex.coerceIn(0, MAX_STRIP_LANES - 1)
        val rightNeighborStart = spans
            .filter { it.id != clipId && it.laneIndex.coerceIn(0, MAX_STRIP_LANES - 1) == lane && it.startMs >= fixedStartMs + minDurationMs }
            .minOfOrNull { it.startMs } ?: projectMaxDurationMs
        val hardEnd = minOf(projectMaxDurationMs, rightNeighborStart)
        val maxDur = (hardEnd - fixedStartMs).coerceAtLeast(minDurationMs)
        return requestedDurationMs.coerceIn(minDurationMs, maxDur)
    }

    fun <T> moveItemInDraft(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (list.size < 2) return list
        val from = fromIndex.coerceIn(0, list.lastIndex)
        val to = toIndex.coerceIn(0, list.lastIndex)
        if (from == to) return list
        val copy = list.toMutableList()
        val item = copy.removeAt(from)
        copy.add(to, item)
        return copy
    }
}
