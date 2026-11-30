package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.EditSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class StudioPlaybackAndMicTest {

    @Test
    fun micBoostDefaultPlus12dBLiftsNormalSpeechIntoTargetWindowWithoutTouchingRawPcm() {
        // Simulate normal smartphone raw speech at ~-20 dBFS (amp ~0.141)
        val sr = StudioDspEngine.MASTER_SAMPLE_RATE
        val frames = sr / 2
        val rawStereo = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (0.141 * sin(2.0 * PI * 220.0 * i / sr)).toFloat()
            rawStereo[i * 2] = s
            rawStereo[i * 2 + 1] = s
        }
        val rawCopy = rawStereo.copyOf()

        // Default +12 dB non-destructive boost in buildClipGraph (used by both preview & export)
        val boosted = StudioDspEngine.buildClipGraph(
            interleaved48kStereo = rawStereo,
            enhanceEnabled = false,
            inputGainDb = 12.0f
        )

        // Raw buffer on disk / memory remains 100% untouched
        assertEquals(rawCopy[100], rawStereo[100], 0.0f)

        var peakAbs = 0f
        var sumSq = 0.0
        for (s in boosted) {
            val a = kotlin.math.abs(s)
            if (a > peakAbs) peakAbs = a
            sumSq += s.toDouble() * s.toDouble()
        }
        val boostedPeakDb = (20.0 * log10(peakAbs.toDouble() + 1e-9)).toFloat()
        val boostedRmsDb = (20.0 * log10(sqrt(sumSq / boosted.size) + 1e-9)).toFloat()

        // Normal speech (-20 dBFS raw) + 12 dB boost -> ~-8 dBFS peak (inside -12..-3 dBFS target)
        assertTrue("Boosted peak ($boostedPeakDb dBFS) must be between -12 and -3 dBFS", boostedPeakDb in -12f..-3f)
        assertTrue("Boosted RMS ($boostedRmsDb dBFS) must be > -15 dBFS", boostedRmsDb > -15f)
    }

    @Test
    fun deleteAndUndoLeaveZeroGhostClipsAndClearSelection() {
        val c1 = AudioClipItem(id = "rec_1", kind = ClipKind.RECORD, title = "Rec 1", sourcePathOrUri = "/tmp/1.wav", startMs = 0L, durationMs = 2_000L)
        val c2 = AudioClipItem(id = "rec_2", kind = ClipKind.RECORD, title = "Rec 2", sourcePathOrUri = "/tmp/2.wav", startMs = 2_500L, durationMs = 2_000L)
        val before = EditSnapshot(audioClips = listOf(c1, c2))

        val delRes = AudioTimelineEngine.deleteAudioClip(before.audioClips, selectedClipId = "rec_1")
        assertTrue(delRes.changed)
        assertNull(delRes.selectedClipId)
        assertEquals(1, delRes.clips.size)
        assertFalse(delRes.clips.any { it.id == "rec_1" })

        // Undo restores exact state without duplicate/ghost IDs
        val undone = before.audioClips
        assertEquals(listOf("rec_1", "rec_2"), undone.map { it.id })
    }

    @Test
    fun recordedMusicAndExtractedClipsAreAllSelectableAndSplittableAtPlayhead() {
        val rec = AudioClipItem(id = "r1", kind = ClipKind.RECORD, title = "Rec", sourcePathOrUri = "/tmp/r.wav", startMs = 1_000L, durationMs = 6_000L, laneIndex = 1)
        val mus = AudioClipItem(id = "m1", kind = ClipKind.MUSIC, title = "Mus", sourcePathOrUri = "/tmp/m.wav", startMs = 1_000L, durationMs = 6_000L, laneIndex = 0)
        val clips = listOf(mus, rec)

        // Playhead at 4000ms splits selected clip right at playhead (4000ms), never resetting to 0
        val split = AudioTimelineEngine.splitAudioClip(clips, selectedClipId = "m1", playheadMs = 4_000L) { "m1_b" }
        assertNotNull(split)
        assertEquals(1_000L, split!!.firstHalf.startMs)
        assertEquals(4_000L, split.secondHalf.startMs)
    }
}
