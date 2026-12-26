package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Build31CutoutAndBodyFxTests {

    @Test
    fun personFirstFastPathAppliesToVideosOnlyAndKeepsDualAiForPhotos() {
        assertTrue(SubjectCutoutEngine.shouldUsePersonFirstFastVideoPath(isPhoto = false))
        assertFalse(SubjectCutoutEngine.shouldUsePersonFirstFastVideoPath(isPhoto = true))
    }

    @Test
    fun temporalMatteEmaSmoothsSmallJitterAndReactsFastToLargeMotion() {
        val prev = floatArrayOf(0.50f, 0.05f, 0.90f)
        val curr = floatArrayOf(0.58f, 0.95f, 0.88f)
        val out = SubjectCutoutEngine.applyTemporalMatteEma(curr, prev, blendCurrent = 0.72f)
        // Small delta (0.08) -> EMA smoothed (~0.5576)
        assertTrue(out[0] in 0.54f..0.57f)
        // Sharp jump (0.90) -> fast reaction (0.88 * 0.95 + 0.12 * 0.05 = 0.842)
        assertTrue(out[1] > 0.82f)
        // Stable foreground
        assertTrue(out[2] in 0.87f..0.90f)
    }

    @Test
    fun bodyFxTimelineResolverMapsMultiClipTrimAndSpeedAccurately() {
        val c1 = VideoClipItem(
            id = "c1", uriString = "file:///1.mp4", label = "Clip 1",
            durationMs = 10_000L, trimStartRatio = 0.2f, trimEndRatio = 0.6f, speed = 1.0f // visDur = 4000ms, src 2000..6000
        )
        val c2 = VideoClipItem(
            id = "c2", uriString = "file:///2.mp4", label = "Clip 2",
            durationMs = 12_000L, trimStartRatio = 0.0f, trimEndRatio = 1.0f, speed = 2.0f // visDur = 6000ms, src 0..12000
        )
        val t1 = OfflineCharacterFxEngine.resolveClipSampleAtGlobalTime(listOf(c1, c2), 1_500L)
        assertNotNull(t1)
        assertEquals(0, t1!!.clipIndex)
        assertEquals(3_500L, t1.sourceTimeMs)

        val t2 = OfflineCharacterFxEngine.resolveClipSampleAtGlobalTime(listOf(c1, c2), 5_500L)
        assertNotNull(t2)
        assertEquals(1, t2!!.clipIndex)
        assertEquals(3_000L, t2.sourceTimeMs)
    }

    @Test
    fun progressiveBodyFxSequenceTokenReturnsNullPastPartialTail() {
        val partialToken = "seq:/tmp/fake_dir|100|10|partial"
        // Frame 5 (500ms) is covered
        assertNotNull(OfflineCharacterFxEngine.resolveMaskFrameFilePath(partialToken, 500L))
        // Frame 15 (1500ms) is beyond current 10-frame partial chunk -> null (no frozen frame!)
        assertNull(OfflineCharacterFxEngine.resolveMaskFrameFilePath(partialToken, 1500L))

        val finalToken = "seq:/tmp/fake_dir|100|10"
        assertNotNull(OfflineCharacterFxEngine.resolveMaskFrameFilePath(finalToken, 1500L))
    }
}
