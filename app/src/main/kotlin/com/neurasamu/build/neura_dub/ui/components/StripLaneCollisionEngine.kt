package com.neurasamu.build.neura_dub.ui.components

/**
 * Build 24: Pure-Kotlin 4-Lane Collision & Placement Engine for Animation, Effects, and Adjust strips.
 * Enforces strict non-overlap per lane across 4 stacked lanes (0..3):
 * - During drag: detects collision in real time so UI turns RED and blocks merge.
 * - On drop: rejects overlapping drops (snap-back to original startMs + laneIndex).
 * - On Add/Duplicate: auto-picks the first non-overlapping lane in 0..3.
 */
object StripLaneCollisionEngine {
    const val MAX_STRIP_LANES = 4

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
        preferredLane: Int = 0
    ): Int? {
        val pref = preferredLane.coerceIn(0, MAX_STRIP_LANES - 1)
        if (!hasOverlap(spans, pref, startMs, durationMs, excludeId)) return pref
        for (lane in 0 until MAX_STRIP_LANES) {
            if (lane != pref && !hasOverlap(spans, lane, startMs, durationMs, excludeId)) {
                return lane
            }
        }
        return null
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
