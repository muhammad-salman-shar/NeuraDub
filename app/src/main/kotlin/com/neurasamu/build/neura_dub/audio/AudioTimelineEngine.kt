package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object AudioTimelineConstants {
    const val SNAP: Boolean = true
    const val SNAP_THRESHOLD_PX: Float = 6f
    const val LONG_PRESS_DRAG_MS: Long = 250L
    const val MIN_CLIP_DURATION_MS: Long = 100L
    const val MIN_SPLIT_EDGE_MS: Long = 100L
    const val MAX_AUDIO_TRACKS: Int = 5
    const val MAX_VISIBLE_TRACKS_BEFORE_SCROLL: Int = 3
    const val AUDIO_TRACK_HEIGHT_DP: Int = 42
    const val AUDIO_TRACK_SPACING_DP: Int = 4
    const val SPLIT_VISUAL_GAP_DP: Int = 2
    const val REANCHOR_AUDIO_ON_TRIM: Boolean = false
    const val RIPPLE_DELETE_AUDIO: Boolean = false
    const val WAVEFORM_CACHE_BINS: Int = 180
}

data class SnapResult(
    val timeMs: Long,
    val snapped: Boolean,
    val snappedToMs: Long? = null
)

data class AudioTrimResult(
    val clip: AudioClipItem,
    val snapped: Boolean,
    val blockedByNeighbor: Boolean
)

data class AudioMoveResult(
    val clip: AudioClipItem,
    val accepted: Boolean,
    val snapped: Boolean
)

data class AudioSplitResult(
    val clips: List<AudioClipItem>,
    val firstHalf: AudioClipItem,
    val secondHalf: AudioClipItem
)

data class AudioOpResult(
    val clips: List<AudioClipItem>,
    val selectedClipId: String?,
    val changed: Boolean,
    val message: String? = null
)

data class ExtractAudioResult(
    val snapshot: EditSnapshot,
    val extractedClip: AudioClipItem?
)

/**
 * Pure, deterministic state engine for all Audio Clip Timeline operations.
 * Kept Android-free so every operation can be unit-tested directly on JVM.
 */
object AudioTimelineEngine {

    fun collectSnapTargetsMs(
        audioClips: List<AudioClipItem>,
        excludeClipId: String?,
        playheadMs: Long,
        videoStartMs: Long = 0L,
        videoEndMs: Long
    ): List<Long> {
        val targets = LinkedHashSet<Long>()
        targets.add(videoStartMs.coerceAtLeast(0L))
        targets.add(videoEndMs.coerceAtLeast(0L))
        targets.add(playheadMs.coerceAtLeast(0L))
        for (c in audioClips) {
            if (c.id == excludeClipId) continue
            targets.add(c.startMs.coerceAtLeast(0L))
            targets.add(c.endMs().coerceAtLeast(0L))
        }
        return targets.toList()
    }

    fun applySnap(
        rawTimeMs: Long,
        pxPerSec: Float,
        snapTargetsMs: List<Long>,
        snapEnabled: Boolean = AudioTimelineConstants.SNAP,
        snapThresholdPx: Float = AudioTimelineConstants.SNAP_THRESHOLD_PX
    ): SnapResult {
        if (!snapEnabled || pxPerSec <= 0f || snapTargetsMs.isEmpty()) {
            return SnapResult(rawTimeMs, false, null)
        }
        val thresholdMs = ((snapThresholdPx / pxPerSec) * 1000f).roundToLong().coerceAtLeast(1L)
        var bestTarget: Long? = null
        var bestDist = Long.MAX_VALUE
        for (t in snapTargetsMs) {
            val d = abs(rawTimeMs - t)
            if (d <= thresholdMs && d < bestDist) {
                bestDist = d
                bestTarget = t
            }
        }
        return if (bestTarget != null) {
            SnapResult(bestTarget, true, bestTarget)
        } else {
            SnapResult(rawTimeMs, false, null)
        }
    }

    /**
     * Left-edge curtain trim/reveal WITHOUT reanchor:
     * Formula: left source delta dtMs -> in += dtMs, start += dtMs / speed.
     * Stops at left neighbor's end edge (no overlap) and source 0 / min clip duration.
     */
    fun trimAudioClipLeft(
        clip: AudioClipItem,
        requestedTimelineDeltaMs: Long,
        allClips: List<AudioClipItem>,
        playheadMs: Long,
        videoEndMs: Long,
        pxPerSec: Float,
        snapEnabled: Boolean = AudioTimelineConstants.SNAP
    ): AudioTrimResult {
        val spd = clip.speed.coerceIn(0.1f, 4.0f)
        val srcDur = clip.durationMs.coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)
        val currentEndMs = clip.endMs()
        val currentInMs = clip.trimStartRatio * srcDur
        val currentOutMs = clip.trimEndRatio * srcDur

        val rawNewStartMs = (clip.startMs + requestedTimelineDeltaMs).coerceAtLeast(0L)
        val targets = collectSnapTargetsMs(allClips, clip.id, playheadMs, 0L, videoEndMs)
        val snap = applySnap(rawNewStartMs, pxPerSec, targets, snapEnabled)
        var targetStartMs = snap.timeMs

        // Neighbor bound on same track: cannot cross left neighbor's end
        val leftNeighborEndMs = allClips
            .filter { it.id != clip.id && it.laneIndex == clip.laneIndex && it.endMs() <= clip.startMs }
            .maxOfOrNull { it.endMs() } ?: 0L

        var blocked = false
        if (targetStartMs < leftNeighborEndMs) {
            targetStartMs = leftNeighborEndMs
            blocked = true
        }

        // Source-start bound (cannot reveal before source in = 0)
        val minStartBySourceMs = (clip.startMs - (currentInMs / spd).roundToLong()).coerceAtLeast(0L)
        if (targetStartMs < minStartBySourceMs) {
            targetStartMs = minStartBySourceMs
        }

        // Minimum visible clip duration bound
        val maxStartByMinDurMs = (currentEndMs - AudioTimelineConstants.MIN_CLIP_DURATION_MS).coerceAtLeast(0L)
        if (targetStartMs > maxStartByMinDurMs) {
            targetStartMs = maxStartByMinDurMs
        }

        val actualTimelineDeltaMs = targetStartMs - clip.startMs
        val sourceDeltaMs = actualTimelineDeltaMs * spd
        val newInMs = (currentInMs + sourceDeltaMs).coerceIn(0f, (currentOutMs - AudioTimelineConstants.MIN_CLIP_DURATION_MS * spd).coerceAtLeast(0f))
        val newTrimStartRatio = (newInMs / srcDur.toFloat()).coerceIn(0f, (clip.trimEndRatio - 0.005f).coerceAtLeast(0f))
        val clampedStartMs = (clip.startMs + ((newInMs - currentInMs) / spd).roundToLong()).coerceAtLeast(leftNeighborEndMs)

        val newClip = clip.copy(
            startMs = clampedStartMs,
            trimStartRatio = newTrimStartRatio
        ).clampFadesToHalfDuration()

        return AudioTrimResult(
            clip = newClip,
            snapped = snap.snapped && !blocked && clampedStartMs == snap.timeMs,
            blockedByNeighbor = blocked
        )
    }

    /**
     * Right-edge curtain trim/reveal WITHOUT reanchor:
     * Only out (trimEndRatio) changes; startMs stays fixed.
     * Stops at right neighbor's start edge (no overlap) and source end / min clip duration.
     */
    fun trimAudioClipRight(
        clip: AudioClipItem,
        requestedTimelineDeltaMs: Long,
        allClips: List<AudioClipItem>,
        playheadMs: Long,
        videoEndMs: Long,
        pxPerSec: Float,
        snapEnabled: Boolean = AudioTimelineConstants.SNAP
    ): AudioTrimResult {
        val spd = clip.speed.coerceIn(0.1f, 4.0f)
        val srcDur = clip.durationMs.coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)
        val currentEndMs = clip.endMs()
        val currentInMs = clip.trimStartRatio * srcDur

        val rawNewEndMs = (currentEndMs + requestedTimelineDeltaMs).coerceAtLeast(clip.startMs + AudioTimelineConstants.MIN_CLIP_DURATION_MS)
        val targets = collectSnapTargetsMs(allClips, clip.id, playheadMs, 0L, videoEndMs)
        val snap = applySnap(rawNewEndMs, pxPerSec, targets, snapEnabled)
        var targetEndMs = snap.timeMs

        // Neighbor bound on same track: cannot cross right neighbor's start
        val rightNeighborStartMs = allClips
            .filter { it.id != clip.id && it.laneIndex == clip.laneIndex && it.startMs >= currentEndMs }
            .minOfOrNull { it.startMs }

        var blocked = false
        if (rightNeighborStartMs != null && targetEndMs > rightNeighborStartMs) {
            targetEndMs = rightNeighborStartMs
            blocked = true
        }

        // Source-end bound (cannot reveal past source duration)
        val maxEndBySourceMs = clip.startMs + ((srcDur - currentInMs) / spd).roundToLong()
        if (targetEndMs > maxEndBySourceMs) {
            targetEndMs = maxEndBySourceMs
        }

        val minEndMs = clip.startMs + AudioTimelineConstants.MIN_CLIP_DURATION_MS
        if (targetEndMs < minEndMs) {
            targetEndMs = minEndMs
        }

        val newVisibleDurMs = (targetEndMs - clip.startMs).coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)
        val newOutMs = (currentInMs + newVisibleDurMs * spd).coerceIn(currentInMs + 1f, srcDur.toFloat())
        val newTrimEndRatio = (newOutMs / srcDur.toFloat()).coerceIn((clip.trimStartRatio + 0.005f).coerceAtMost(1f), 1f)

        val newClip = clip.copy(trimEndRatio = newTrimEndRatio).clampFadesToHalfDuration()
        return AudioTrimResult(
            clip = newClip,
            snapped = snap.snapped && !blocked && targetEndMs == snap.timeMs,
            blockedByNeighbor = blocked
        )
    }

    /**
     * Long-press + drag move across time and tracks (0..MAX_AUDIO_TRACKS-1).
     * Snaps start/end to playhead, other clip edges, and video start/end.
     * On overlap: resolves to nearest non-overlapping free spot on targetLane, or rejects back to original.
     */
    fun moveAudioClip(
        clip: AudioClipItem,
        requestedStartMs: Long,
        requestedLaneIndex: Int,
        allClips: List<AudioClipItem>,
        playheadMs: Long,
        videoEndMs: Long,
        pxPerSec: Float,
        snapEnabled: Boolean = AudioTimelineConstants.SNAP
    ): AudioMoveResult {
        val targetLane = requestedLaneIndex.coerceIn(0, AudioTimelineConstants.MAX_AUDIO_TRACKS - 1)
        val dur = clip.effectiveDurationMs()
        val rawStart = requestedStartMs.coerceAtLeast(0L)
        val targets = collectSnapTargetsMs(allClips, clip.id, playheadMs, 0L, videoEndMs)

        // Snap either start edge or end edge
        val startSnap = applySnap(rawStart, pxPerSec, targets, snapEnabled)
        val endSnap = applySnap(rawStart + dur, pxPerSec, targets, snapEnabled)
        val (snappedStart, didSnap) = when {
            startSnap.snapped && endSnap.snapped -> {
                if (abs(startSnap.timeMs - rawStart) <= abs(endSnap.timeMs - (rawStart + dur))) {
                    startSnap.timeMs to true
                } else {
                    (endSnap.timeMs - dur).coerceAtLeast(0L) to true
                }
            }
            startSnap.snapped -> startSnap.timeMs to true
            endSnap.snapped -> (endSnap.timeMs - dur).coerceAtLeast(0L) to true
            else -> rawStart to false
        }

        val othersInLane = allClips
            .filter { it.id != clip.id && it.laneIndex == targetLane }
            .sortedBy { it.startMs }

        if (!hasOverlap(othersInLane, snappedStart, dur)) {
            return AudioMoveResult(
                clip = clip.copy(startMs = snappedStart, laneIndex = targetLane),
                accepted = true,
                snapped = didSnap
            )
        }

        // Find nearest free spot on targetLane (checking gaps before/between/after existing clips)
        val candidates = mutableListOf<Long>()
        if (othersInLane.first().startMs >= dur) {
            candidates.add((othersInLane.first().startMs - dur).coerceAtLeast(0L))
        }
        for (i in othersInLane.indices) {
            val gapStart = othersInLane[i].endMs()
            val gapEnd = if (i + 1 < othersInLane.size) othersInLane[i + 1].startMs else Long.MAX_VALUE
            if (gapEnd - gapStart >= dur) {
                val clamped = snappedStart.coerceIn(gapStart, if (gapEnd == Long.MAX_VALUE) maxOf(gapStart, snappedStart) else gapEnd - dur)
                candidates.add(clamped)
                candidates.add(gapStart)
                if (gapEnd != Long.MAX_VALUE) {
                    candidates.add(gapEnd - dur)
                }
            }
        }

        val nearestFree = candidates
            .filter { it >= 0L && !hasOverlap(othersInLane, it, dur) }
            .minByOrNull { abs(it - snappedStart) }

        return if (nearestFree != null) {
            AudioMoveResult(
                clip = clip.copy(startMs = nearestFree, laneIndex = targetLane),
                accepted = true,
                snapped = false
            )
        } else {
            AudioMoveResult(clip = clip, accepted = false, snapped = false)
        }
    }

    /**
     * Resolves split target: selected clip if present, else top-most clip under playhead.
     * Returns null if playhead is within MIN_SPLIT_EDGE_MS (0.1s) of either edge.
     */
    fun resolveSplittableClip(
        audioClips: List<AudioClipItem>,
        selectedClipId: String?,
        playheadMs: Long
    ): AudioClipItem? {
        val candidate = if (selectedClipId != null) {
            audioClips.find { it.id == selectedClipId }
        } else {
            audioClips
                .filter { playheadMs > it.startMs && playheadMs < it.endMs() }
                .maxByOrNull { it.laneIndex }
        } ?: return null

        val effDur = candidate.effectiveDurationMs()
        val rel = playheadMs - candidate.startMs
        if (rel < AudioTimelineConstants.MIN_SPLIT_EDGE_MS || rel > effDur - AudioTimelineConstants.MIN_SPLIT_EDGE_MS) {
            return null
        }
        return candidate
    }

    fun splitAudioClip(
        audioClips: List<AudioClipItem>,
        selectedClipId: String?,
        playheadMs: Long,
        newIdProvider: () -> String = { UUID.randomUUID().toString() }
    ): AudioSplitResult? {
        val target = resolveSplittableClip(audioClips, selectedClipId, playheadMs) ?: return null
        val spd = target.speed.coerceIn(0.25f, 4.0f)
        val relOffsetMs = playheadMs - target.startMs
        val srcRelMs = relOffsetMs * spd
        val splitRatio = (target.trimStartRatio + (srcRelMs / target.durationMs.toFloat()))
            .coerceIn(target.trimStartRatio + 0.005f, target.trimEndRatio - 0.005f)

        val firstHalf = target.copy(
            trimEndRatio = splitRatio
        ).clampFadesToHalfDuration()

        val secondHalf = target.copy(
            id = newIdProvider(),
            startMs = playheadMs,
            trimStartRatio = splitRatio,
            laneIndex = target.laneIndex
        ).clampFadesToHalfDuration()

        val newList = audioClips.flatMap { ac ->
            if (ac.id == target.id) listOf(firstHalf, secondHalf) else listOf(ac)
        }
        return AudioSplitResult(clips = newList, firstHalf = firstHalf, secondHalf = secondHalf)
    }

    /**
     * Deletes selected audio clip without rippling other clips (gap stays).
     */
    fun deleteAudioClip(
        audioClips: List<AudioClipItem>,
        selectedClipId: String?
    ): AudioOpResult {
        if (selectedClipId == null) {
            return AudioOpResult(audioClips, null, false, "Select an audio clip to delete")
        }
        val filtered = audioClips.filterNot { it.id == selectedClipId }
        if (filtered.size == audioClips.size) {
            return AudioOpResult(audioClips, selectedClipId, false)
        }
        return AudioOpResult(filtered, null, true, "Audio clip deleted")
    }

    /**
     * COPY: places an independent copy ONE track UP at the same startMs.
     * If that track overlaps, climbs upward until a free track is found (max 8 tracks: lanes 0..7).
     */
    fun copyAudioClipUp(
        audioClips: List<AudioClipItem>,
        selectedClipId: String?,
        newIdProvider: () -> String = { UUID.randomUUID().toString() }
    ): AudioOpResult {
        val target = audioClips.find { it.id == selectedClipId }
            ?: return AudioOpResult(audioClips, selectedClipId, false, "Select an audio clip to copy")
        val dur = target.effectiveDurationMs()

        var candidateLane = target.laneIndex + 1
        var chosenLane: Int? = null
        while (candidateLane < AudioTimelineConstants.MAX_AUDIO_TRACKS) {
            val laneClips = audioClips.filter { it.laneIndex == candidateLane }
            if (!hasOverlap(laneClips, target.startMs, dur)) {
                chosenLane = candidateLane
                break
            }
            candidateLane++
        }

        if (chosenLane == null) {
            return AudioOpResult(
                clips = audioClips,
                selectedClipId = selectedClipId,
                changed = false,
                message = "Max ${AudioTimelineConstants.MAX_AUDIO_TRACKS} audio tracks reached"
            )
        }

        val clone = target.copy(
            id = newIdProvider(),
            laneIndex = chosenLane,
            eqBands = target.eqBands.toList(),
            waveformPeaks = target.waveformPeaks.toList(),
            takes = target.takes.toList()
        )
        return AudioOpResult(
            clips = audioClips + clone,
            selectedClipId = clone.id,
            changed = true,
            message = "Copied '${target.title}' to Track ${chosenLane + 1}"
        )
    }

    /**
     * DUPLICATE: places an independent copy to the RIGHT at original.endMs on the same track.
     * If occupied, advances past each blocking clip's endMs until a full-duration free slot is found.
     */
    fun duplicateAudioClipRight(
        audioClips: List<AudioClipItem>,
        selectedClipId: String?,
        newIdProvider: () -> String = { UUID.randomUUID().toString() }
    ): AudioOpResult {
        val target = audioClips.find { it.id == selectedClipId }
            ?: return AudioOpResult(audioClips, selectedClipId, false, "Select an audio clip to duplicate")
        val dur = target.effectiveDurationMs()
        val laneClips = audioClips
            .filter { it.laneIndex == target.laneIndex }
            .sortedBy { it.startMs }

        var candidateStart = target.endMs()
        var progressed = true
        while (progressed) {
            progressed = false
            for (other in laneClips) {
                val otherStart = other.startMs
                val otherEnd = other.endMs()
                if (candidateStart < otherEnd && candidateStart + dur > otherStart) {
                    candidateStart = otherEnd
                    progressed = true
                    break
                }
            }
        }

        val clone = target.copy(
            id = newIdProvider(),
            startMs = candidateStart,
            laneIndex = target.laneIndex,
            eqBands = target.eqBands.toList(),
            waveformPeaks = target.waveformPeaks.toList(),
            takes = target.takes.toList()
        )
        return AudioOpResult(
            clips = audioClips + clone,
            selectedClipId = clone.id,
            changed = true,
            message = "Duplicated '${target.title}'"
        )
    }

    fun findFirstFreeAudioLane(
        audioClips: List<AudioClipItem>,
        startMs: Long,
        durationMs: Long
    ): Int? {
        val dur = durationMs.coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)
        for (lane in 0 until AudioTimelineConstants.MAX_AUDIO_TRACKS) {
            val laneClips = audioClips.filter { it.laneIndex == lane }
            if (!hasOverlap(laneClips, startMs, dur)) return lane
        }
        return null
    }

    /**
     * EXTRACT AUDIO from a VideoClipItem:
     * - Creates a standalone AudioClipItem on a free track at the video clip's timeline startMs
     *   with identical in/out/speed.
     * - Permanently locks original video clip's volume to 0 and isAudioExtracted = true.
     */
    fun extractAudioFromVideoClip(
        snapshot: EditSnapshot,
        videoClipId: String,
        extractedAudioPath: String,
        isUri: Boolean,
        waveformPeaks: List<Float>,
        newIdProvider: () -> String = { UUID.randomUUID().toString() }
    ): ExtractAudioResult {
        val vClips = snapshot.videoClips
        val idx = vClips.indexOfFirst { it.id == videoClipId }
        if (idx < 0) return ExtractAudioResult(snapshot, null)
        val vClip = vClips[idx]
        if (vClip.isAudioExtracted) return ExtractAudioResult(snapshot, null)

        var videoStartMs = 0L
        for (i in 0 until idx) {
            videoStartMs += vClips[i].visibleDurationMs()
        }
        val visDurMs = vClip.visibleDurationMs()
        val freeLane = findFirstFreeAudioLane(snapshot.audioClips, videoStartMs, visDurMs)
            ?: return ExtractAudioResult(snapshot, null)

        val newAudioClip = AudioClipItem(
            id = newIdProvider(),
            kind = ClipKind.MUSIC,
            title = "${vClip.label} (Audio)",
            sourcePathOrUri = extractedAudioPath,
            isUri = isUri,
            startMs = videoStartMs,
            durationMs = vClip.durationMs.coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS),
            trimStartRatio = vClip.trimStartRatio,
            trimEndRatio = vClip.trimEndRatio,
            speed = vClip.speed,
            keepPitch = vClip.keepPitch,
            laneIndex = freeLane,
            volume = vClip.volume.coerceIn(0f, 2f).takeIf { it > 0.01f } ?: 1.0f,
            isMuted = false,
            fadeInSec = vClip.fadeInSec,
            fadeOutSec = vClip.fadeOutSec,
            enhanceEngineEnabled = false,
            eqBands = vClip.eqBands.toList(),
            pitchSemitones = vClip.pitchSemitones,
            waveformPeaks = waveformPeaks
        ).clampFadesToHalfDuration()

        val updatedVideoClips = vClips.mapIndexed { i, vc ->
            if (i == idx) {
                vc.copy(
                    volume = 0f,
                    isMuted = true,
                    isAudioExtracted = true,
                    extractedAudioWavPath = if (!isUri) extractedAudioPath else vc.extractedAudioWavPath
                )
            } else {
                vc
            }
        }

        val updatedSnapshot = snapshot.copy(
            videoClips = updatedVideoClips,
            audioClips = snapshot.audioClips + newAudioClip
        )
        return ExtractAudioResult(updatedSnapshot, newAudioClip)
    }

    fun hasOverlap(laneClips: List<AudioClipItem>, startMs: Long, durationMs: Long): Boolean {
        val endMs = startMs + durationMs.coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)
        return laneClips.any { c ->
            val cStart = c.startMs
            val cEnd = c.endMs()
            startMs < cEnd && endMs > cStart
        }
    }

    fun maxFadeSecForClip(clip: AudioClipItem): Float {
        return (clip.effectiveDurationMs() / 2000f).coerceAtLeast(0f)
    }

    fun AudioClipItem.clampFadesToHalfDuration(): AudioClipItem {
        val maxFade = (effectiveDurationMs() / 2000f).coerceAtLeast(0f)
        val fi = fadeInSec.coerceIn(0f, maxFade)
        val fo = fadeOutSec.coerceIn(0f, maxFade)
        return if (fi == fadeInSec && fo == fadeOutSec) this else copy(fadeInSec = fi, fadeOutSec = fo)
    }
}

/**
 * Pure Edit Sheet session helper: tracks pre-edit EditSnapshot so
 * Confirm (✓) commits to undo stack, and Back discards all live edits cleanly.
 */
class AudioEditSheetSession(
    val clipId: String,
    val initialSnapshot: EditSnapshot
) {
    fun buildCommitUndoSnapshot(currentSnapshot: EditSnapshot): EditSnapshot? {
        return if (currentSnapshot != initialSnapshot) initialSnapshot else null
    }

    fun discardSnapshot(): EditSnapshot = initialSnapshot

    fun reorderVideoClips(
        clips: List<VideoClipItem>,
        fromIndex: Int,
        toIndex: Int
    ): List<VideoClipItem> {
        if (fromIndex !in clips.indices || toIndex !in clips.indices || fromIndex == toIndex) {
            return clips
        }
        val mutable = clips.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

}
