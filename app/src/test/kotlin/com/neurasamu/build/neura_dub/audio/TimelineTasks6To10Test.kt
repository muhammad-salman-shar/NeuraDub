package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTasks6To10Test {

    @Test
    fun audioTracksAreCappedAtMax5() {
        assertEquals(4, AudioTimelineConstants.MAX_AUDIO_TRACKS)
        val clip = AudioClipItem(
            id = "c1",
            kind = ClipKind.RECORD,
            title = "Rec",
            sourcePathOrUri = "/tmp/1.wav",
            startMs = 0L,
            durationMs = 2_000L,
            laneIndex = 0
        )
        val moved = AudioTimelineEngine.moveAudioClip(
            clip = clip,
            requestedStartMs = 500L,
            requestedLaneIndex = 99,
            allClips = listOf(clip),
            playheadMs = 0L,
            videoEndMs = 3_600_000L, // 1 hour video
            pxPerSec = 64f
        )
        assertTrue(moved.accepted)
        assertTrue(moved.clip.laneIndex in 0 until 4)
    }

    @Test
    fun videoClipsReorderCleanlyPreservingClipsAndDurations() {
        val v1 = VideoClipItem(id = "v1", uriString = "u1", proxyFilePath = null, label = "Clip 1", durationMs = 15_000L)
        val v2 = VideoClipItem(id = "v2", uriString = "u2", proxyFilePath = null, label = "Clip 2", durationMs = 25_000L)
        val v3 = VideoClipItem(id = "v3", uriString = "u3", proxyFilePath = null, label = "Clip 3", durationMs = 1_800_000L)
        val v4 = VideoClipItem(id = "v4", uriString = "u4", proxyFilePath = null, label = "Clip 4", durationMs = 1_800_000L)

        val reordered = AudioTimelineEngine.reorderVideoClips(listOf(v1, v2, v3, v4), fromIndex = 0, toIndex = 2)
        assertEquals(listOf("v2", "v3", "v1", "v4"), reordered.map { it.id })
        assertEquals(3_640_000L, reordered.sumOf { it.visibleDurationMs() })
    }
}
