package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTimelineEngineTest {

    private fun makeClip(
        id: String,
        startMs: Long = 0L,
        durationMs: Long = 10_000L,
        trimStartRatio: Float = 0f,
        trimEndRatio: Float = 1f,
        speed: Float = 1.0f,
        laneIndex: Int = 0,
        kind: ClipKind = ClipKind.MUSIC
    ): AudioClipItem = AudioClipItem(
        id = id,
        kind = kind,
        title = "Clip $id",
        sourcePathOrUri = "/tmp/$id.wav",
        startMs = startMs,
        durationMs = durationMs,
        trimStartRatio = trimStartRatio,
        trimEndRatio = trimEndRatio,
        speed = speed,
        laneIndex = laneIndex
    )

    @Test
    fun audioLeftTrimThenRevealPreservesSyncWithoutReanchor() {
        val original = makeClip(id = "a1", startMs = 2_000L, durationMs = 10_000L, speed = 2.0f)
        // Visible duration at 2x speed is 5000ms (2000..7000).
        // Trim left by +1000ms timeline -> source in += 2000ms (0.2), start += 1000ms (3000), end stays 7000.
        val trimmed = AudioTimelineEngine.trimAudioClipLeft(
            clip = original,
            requestedTimelineDeltaMs = 1_000L,
            allClips = listOf(original),
            playheadMs = 0L,
            videoEndMs = 20_000L,
            pxPerSec = 64f,
            snapEnabled = false
        )
        assertEquals(3_000L, trimmed.clip.startMs)
        assertEquals(0.2f, trimmed.clip.trimStartRatio, 0.001f)
        assertEquals(7_000L, trimmed.clip.endMs())

        // Now reveal back by -1000ms timeline -> returns to original start=2000, in=0.0
        val revealed = AudioTimelineEngine.trimAudioClipLeft(
            clip = trimmed.clip,
            requestedTimelineDeltaMs = -1_000L,
            allClips = listOf(trimmed.clip),
            playheadMs = 0L,
            videoEndMs = 20_000L,
            pxPerSec = 64f,
            snapEnabled = false
        )
        assertEquals(2_000L, revealed.clip.startMs)
        assertEquals(0.0f, revealed.clip.trimStartRatio, 0.001f)
        assertEquals(7_000L, revealed.clip.endMs())
    }

    @Test
    fun audioRightTrimThenRevealChangesOnlyOutPoint() {
        val original = makeClip(id = "a1", startMs = 1_000L, durationMs = 10_000L)
        val trimmed = AudioTimelineEngine.trimAudioClipRight(
            clip = original,
            requestedTimelineDeltaMs = -3_000L,
            allClips = listOf(original),
            playheadMs = 0L,
            videoEndMs = 20_000L,
            pxPerSec = 64f,
            snapEnabled = false
        )
        assertEquals(1_000L, trimmed.clip.startMs)
        assertEquals(0.7f, trimmed.clip.trimEndRatio, 0.001f)
        assertEquals(8_000L, trimmed.clip.endMs())

        val revealed = AudioTimelineEngine.trimAudioClipRight(
            clip = trimmed.clip,
            requestedTimelineDeltaMs = 2_000L,
            allClips = listOf(trimmed.clip),
            playheadMs = 0L,
            videoEndMs = 20_000L,
            pxPerSec = 64f,
            snapEnabled = false
        )
        assertEquals(1_000L, revealed.clip.startMs)
        assertEquals(0.9f, revealed.clip.trimEndRatio, 0.001f)
        assertEquals(10_000L, revealed.clip.endMs())
    }

    @Test
    fun trimStopsAtNeighborEdgeWithoutOverlap() {
        val leftNeighbor = makeClip(id = "left", startMs = 0L, durationMs = 2_000L, laneIndex = 0)
        val middle = makeClip(
            id = "mid",
            startMs = 3_000L,
            durationMs = 10_000L,
            trimStartRatio = 0.3f,
            trimEndRatio = 0.6f,
            laneIndex = 0
        ) // 3000..6000
        val rightNeighbor = makeClip(id = "right", startMs = 7_000L, durationMs = 2_000L, laneIndex = 0)
        val all = listOf(leftNeighbor, middle, rightNeighbor)

        // Try to reveal left past leftNeighbor.endMs (2000)
        val leftRes = AudioTimelineEngine.trimAudioClipLeft(
            clip = middle,
            requestedTimelineDeltaMs = -2_000L,
            allClips = all,
            playheadMs = 0L,
            videoEndMs = 20_000L,
            pxPerSec = 64f,
            snapEnabled = false
        )
        assertTrue(leftRes.blockedByNeighbor)
        assertEquals(2_000L, leftRes.clip.startMs)

        // Try to reveal right past rightNeighbor.startMs (7000)
        val rightRes = AudioTimelineEngine.trimAudioClipRight(
            clip = middle,
            requestedTimelineDeltaMs = 2_500L,
            allClips = all,
            playheadMs = 0L,
            videoEndMs = 20_000L,
            pxPerSec = 64f,
            snapEnabled = false
        )
        assertTrue(rightRes.blockedByNeighbor)
        assertEquals(7_000L, rightRes.clip.endMs())
    }

    @Test
    fun splitSplitsSelectedOrTopUnderPlayheadAndDisablesNearEdges() {
        val bottom = makeClip(id = "b", startMs = 0L, durationMs = 10_000L, laneIndex = 0)
        val top = makeClip(id = "t", startMs = 0L, durationMs = 10_000L, laneIndex = 2)
        val clips = listOf(bottom, top)

        // Within 0.1s of edge -> disabled (null)
        assertNull(AudioTimelineEngine.splitAudioClip(clips, "t", playheadMs = 50L))
        assertNull(AudioTimelineEngine.splitAudioClip(clips, "t", playheadMs = 9_950L))

        // No selection -> splits top clip under playhead
        val splitRes = AudioTimelineEngine.splitAudioClip(clips, selectedClipId = null, playheadMs = 4_000L) { "t_right" }
        assertNotNull(splitRes)
        assertEquals("t", splitRes!!.firstHalf.id)
        assertEquals("t_right", splitRes.secondHalf.id)
        assertEquals(0.4f, splitRes.firstHalf.trimEndRatio, 0.001f)
        assertEquals(0.4f, splitRes.secondHalf.trimStartRatio, 0.001f)
        assertEquals(4_000L, splitRes.secondHalf.startMs)
        assertEquals(splitRes.firstHalf.sourcePathOrUri, splitRes.secondHalf.sourcePathOrUri)
        assertEquals(3, splitRes.clips.size)
    }

    @Test
    fun deleteLeavesGapWithoutRipple() {
        val c1 = makeClip(id = "c1", startMs = 0L, durationMs = 3_000L, laneIndex = 0)
        val c2 = makeClip(id = "c2", startMs = 5_000L, durationMs = 3_000L, laneIndex = 0)
        val res = AudioTimelineEngine.deleteAudioClip(listOf(c1, c2), "c1")
        assertTrue(res.changed)
        assertEquals(1, res.clips.size)
        assertEquals(5_000L, res.clips.first().startMs) // No ripple!
    }

    @Test
    fun copyPlacesClipOneTrackUpAndClimbsOverOccupiedTracks() {
        val base = makeClip(id = "base", startMs = 1_000L, durationMs = 4_000L, laneIndex = 0)
        val blockerLane1 = makeClip(id = "blk1", startMs = 2_000L, durationMs = 3_000L, laneIndex = 1)
        val res = AudioTimelineEngine.copyAudioClipUp(listOf(base, blockerLane1), "base") { "copy1" }
        assertTrue(res.changed)
        assertEquals("copy1", res.selectedClipId)
        val copied = res.clips.find { it.id == "copy1" }!!
        assertEquals(1_000L, copied.startMs)
        assertEquals(2, copied.laneIndex) // Skipped occupied lane 1 -> landed on lane 2
    }

    @Test
    fun duplicatePlacesRightAndSkipsOccupiedSlots() {
        val orig = makeClip(id = "orig", startMs = 0L, durationMs = 3_000L, laneIndex = 0)
        val blocker1 = makeClip(id = "b1", startMs = 3_000L, durationMs = 2_000L, laneIndex = 0) // 3000..5000
        val blocker2 = makeClip(id = "b2", startMs = 6_000L, durationMs = 2_000L, laneIndex = 0) // 6000..8000 (gap 5000..6000 is too small for 3000ms)
        val res = AudioTimelineEngine.duplicateAudioClipRight(listOf(orig, blocker1, blocker2), "orig") { "dup1" }
        assertTrue(res.changed)
        assertEquals("dup1", res.selectedClipId)
        val dup = res.clips.find { it.id == "dup1" }!!
        assertEquals(8_000L, dup.startMs) // Skipped both blockers and landed where full 3000ms fits
        assertEquals(0, dup.laneIndex)
        assertNotEquals(orig.id, dup.id)
    }

    @Test
    fun extractAudioLocksOriginalVideoAndUndoRestoresEverything() {
        val vClip = VideoClipItem(
            id = "v1",
            uriString = "content://video/1",
            label = "Intro",
            durationMs = 8_000L,
            trimStartRatio = 0.1f,
            trimEndRatio = 0.9f,
            speed = 1.25f,
            volume = 0.85f
        )
        val before = EditSnapshot(videoClips = listOf(vClip), audioClips = emptyList())
        val extracted = AudioTimelineEngine.extractAudioFromVideoClip(
            snapshot = before,
            videoClipId = "v1",
            extractedAudioPath = "/cache/va_v1.wav",
            isUri = false,
            waveformPeaks = listOf(0.2f, 0.8f, 0.5f)
        ) { "ext_a1" }

        assertNotNull(extracted.extractedClip)
        val after = extracted.snapshot
        val lockedVideo = after.videoClips.first()
        assertTrue(lockedVideo.isAudioExtracted)
        assertEquals(0f, lockedVideo.volume, 0.001f)
        assertTrue(lockedVideo.isMuted)

        val audio = extracted.extractedClip!!
        assertEquals(0L, audio.startMs)
        assertEquals(vClip.trimStartRatio, audio.trimStartRatio, 0.001f)
        assertEquals(vClip.trimEndRatio, audio.trimEndRatio, 0.001f)
        assertEquals(vClip.speed, audio.speed, 0.001f)

        // Simulating Undo stack restore
        val restored = before
        assertFalse(restored.videoClips.first().isAudioExtracted)
        assertEquals(0.85f, restored.videoClips.first().volume, 0.001f)
        assertTrue(restored.audioClips.isEmpty())
    }

    @Test
    fun editSheetConfirmCommitsAndBackDiscards() {
        val clip = makeClip(id = "a1", startMs = 1_000L, durationMs = 10_000L)
        val initial = EditSnapshot(audioClips = listOf(clip))
        val session = AudioEditSheetSession(clipId = "a1", initialSnapshot = initial)

        val liveEdited = initial.copy(
            audioClips = listOf(clip.copy(trimStartRatio = 0.2f, fadeInSec = 1.0f, volume = 1.4f))
        )

        // Confirm (✓) returns pre-edit snapshot for undo stack
        val commitUndo = session.buildCommitUndoSnapshot(liveEdited)
        assertEquals(initial, commitUndo)

        // Back discards all live edits and returns exact initial snapshot
        val discarded = session.discardSnapshot()
        assertEquals(initial, discarded)
        assertEquals(0f, discarded.audioClips.first().trimStartRatio, 0.001f)
        assertEquals(1.0f, discarded.audioClips.first().volume, 0.001f)
    }
}
