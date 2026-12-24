package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.MotionTrackingEngine
import com.neurasamu.build.neura_dub.media.ReframeSample
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

class MotionTrackingEngineTest {

    private fun makeSyntheticFrame(
        timeMs: Long,
        w: Int,
        h: Int,
        targetXNorm: Float,
        targetYNorm: Float
    ): MotionTrackingEngine.LumaFrame {
        val luma = FloatArray(w * h)
        val cx = targetXNorm * (w - 1)
        val cy = targetYNorm * (h - 1)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val bg = 0.15f + 0.06f * ((x % 7) / 7f) + 0.04f * ((y % 5) / 5f)
                val dx = x - cx
                val dy = y - cy
                val d2 = dx * dx + dy * dy
                // Distinctive high-contrast bullseye blob for unambiguous patch lock
                val blob = 0.78f * exp(-d2 / 24.0).toFloat() - 0.25f * exp(-d2 / 6.0).toFloat()
                luma[y * w + x] = (bg + blob).coerceIn(0f, 1f)
            }
        }
        return MotionTrackingEngine.LumaFrame(globalTimeMs = timeMs, width = w, height = h, luma = luma)
    }

    @Test
    fun bidirectionalZnccTrackerFollowsMovingTargetAndCompressesToKeyframes() {
        val w = 128
        val h = 96
        val frames = (0..16).map { i ->
            val u = i / 16f
            val tx = 0.22f + 0.56f * u
            val ty = 0.30f + 0.36f * u
            makeSyntheticFrame(i * 100L, w, h, tx, ty)
        }
        // Seed at mid-frame (800ms) so both forward & backward tracking paths are exercised
        val midX = 0.22f + 0.56f * 0.5f
        val midY = 0.30f + 0.36f * 0.5f
        val track = MotionTrackingEngine.trackPatchSequence(
            frames = frames,
            seedTimeMs = 800L,
            seedX = midX,
            seedY = midY,
            smoothSigma = 0.8f,
            rdpEpsilon = 0.008f,
            targetStartMs = 0L
        )

        assertEquals(17, track.rawSampleCount)
        assertTrue("RDP should compress straight-line track to compact keyframes, got ${track.keyframeCount}", track.keyframeCount in 2..8)

        // Check accuracy at start (backward tracked), mid (seed), and end (forward tracked)
        val startPt = track.points.first()
        val endPt = track.points.last()
        assertTrue("Start X drift too high: ${startPt.x}", abs(startPt.x - 0.22f) < 0.03f)
        assertTrue("Start Y drift too high: ${startPt.y}", abs(startPt.y - 0.30f) < 0.03f)
        assertTrue("End X drift too high: ${endPt.x}", abs(endPt.x - 0.78f) < 0.03f)
        assertTrue("End Y drift too high: ${endPt.y}", abs(endPt.y - 0.66f) < 0.03f)

        // Apply to PiP, Text, and Mask and verify UniversalKeyframeEngine resolution
        val baseSnap = EditSnapshot(
            pipClips = listOf(PipClipItem(id = "pip1", uriString = "content://p", startTimeMs = 0L, durationMs = 2000L)),
            textClips = listOf(TextClipItem(id = "txt1", text = "Locked", startMs = 0L, durationMs = 2000L)),
            activeEffectsPlan = CompiledEffectsPlan(
                maskLayers = listOf(EffectsMaskLayer(id = "m1", startMs = 0L, durationMs = 2000L))
            )
        )
        val withPip = MotionTrackingEngine.applyTrackToEditSnapshot(baseSnap, "pip", "pip1", track, offsetX = 0f, offsetY = -0.10f)
        val resolvedPipEnd = UniversalKeyframeEngine.resolvePipClipAt(withPip.pipClips[0], 1600L)
        assertTrue("PiP should track X to ~0.78, got ${resolvedPipEnd.x}", abs(resolvedPipEnd.x - 0.78f) < 0.04f)
        assertTrue("PiP should preserve -0.10 Y offset (~0.56), got ${resolvedPipEnd.y}", abs(resolvedPipEnd.y - 0.56f) < 0.04f)

        val withTxt = MotionTrackingEngine.applyTrackToEditSnapshot(withPip, "text", "txt1", track)
        val resolvedTxtEnd = UniversalKeyframeEngine.resolveTextClipAt(withTxt.textClips[0], 1600L)
        assertTrue("Text should track X to ~0.78, got ${resolvedTxtEnd.posX}", abs(resolvedTxtEnd.posX - 0.78f) < 0.04f)

        val withMask = MotionTrackingEngine.applyTrackToEditSnapshot(withTxt, "mask", "m1", track)
        val resolvedMaskEnd = UniversalKeyframeEngine.resolveMaskAt(withMask.activeEffectsPlan!!.maskLayers[0], 1600L)
        assertTrue("Mask should track X to ~0.78, got ${resolvedMaskEnd.x}", abs(resolvedMaskEnd.x - 0.78f) < 0.04f)
    }

    @Test
    fun autoReframeComputesZeroBlackBarClampedCameraPanAndAppliesIdempotently() {
        val ratio16x9 = 16f / 9f
        val samples = listOf(
            // Shot 1: Subject near right edge (x = 0.90) -> panX must be negative and clamped <= 1.0803
            ReframeSample(0L, 0.90f, 0.45f, ratio16x9, isCutBoundary = false, usedMlSubject = true),
            ReframeSample(500L, 0.92f, 0.45f, ratio16x9, isCutBoundary = false, usedMlSubject = true),
            // Shot 2 (hard cut): Subject near left edge (x = 0.12) -> panX must snap positive
            ReframeSample(1000L, 0.12f, 0.45f, ratio16x9, isCutBoundary = true, usedMlSubject = true),
            ReframeSample(1500L, 0.14f, 0.45f, ratio16x9, isCutBoundary = false, usedMlSubject = true)
        )
        val reframe = MotionTrackingEngine.buildAutoReframeKeyframes(samples, targetAspectRatio = "9:16", smoothStrength = 0.5f)
        assertEquals("9:16", reframe.targetAspectRatio)
        assertEquals(4, reframe.sampledFrames)
        assertEquals(4, reframe.subjectDetectedFrames)
        assertTrue(reframe.keyframes.size >= 3)

        val firstKf = reframe.keyframes.first()
        val lastKf = reframe.keyframes.last()
        val maxPan16to9 = (((16f / 9f) / (9f / 16f)) - 1f) * 0.5f // ~1.0802f
        assertTrue("Right subject must produce negative panX, got ${firstKf.panX}", firstKf.panX < -0.7f)
        assertTrue("Left subject must produce positive panX, got ${lastKf.panX}", lastKf.panX > 0.7f)
        for (kf in reframe.keyframes) {
            assertTrue("Zero-black-bar clamp exceeded: ${kf.panX}", abs(kf.panX) <= maxPan16to9 + 0.005f)
            assertEquals(0f, kf.panY, 0.001f)
        }

        val snap = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "v0", label = "Clip", durationMs = 2000L, width = 1920, height = 1080))
        )
        val applied = MotionTrackingEngine.applyAutoReframeToEditSnapshot(snap, reframe)
        assertEquals("9:16", applied.aspectRatio)
        assertEquals("fill", applied.canvasFitMode)
        assertEquals("fill", applied.videoClips[0].canvasFitMode)
        assertEquals(reframe.keyframes.size, applied.activeEffectsPlan?.cameraKeyframes?.size)
    }

    @Test
    fun sanitizerSupportsAutoReframeMotionTrackAndWideCameraPan() {
        val raw = """
            {
              "schema_version": 4,
              "timeline_ops": [
                { "op": "auto_reframe", "aspect_ratio": "9:16", "smooth": 0.7 },
                { "op": "motion_track", "target_type": "text", "target_id": "t0", "seed_x": 0.62, "seed_y": 0.35, "at_ms": 500 }
              ],
              "camera_keyframes": [
                { "time_ms": 0, "pan_x": -1.08, "pan_y": 0.0, "scale": 1.0 }
              ]
            }
        """.trimIndent()
        val res = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(res is SanitizeResult.Success)
        val spec = (res as SanitizeResult.Success).spec
        assertEquals(2, spec.timelineOps.size)
        assertEquals("auto_reframe", spec.timelineOps[0].op)
        assertEquals("9:16", spec.timelineOps[0].reframeAspectRatio)
        assertEquals("motion_track", spec.timelineOps[1].op)
        assertEquals("text", spec.timelineOps[1].trackTargetType)
        assertEquals(0.62f, spec.timelineOps[1].trackSeedX, 0.01f)
        assertEquals(-1.08f, spec.cameraKeyframes[0].panX, 0.01f)
        assertTrue(StudioContractRegistry.TIMELINE_OPS.contains("auto_reframe"))
        assertTrue(StudioContractRegistry.TIMELINE_OPS.contains("motion_track"))
    }
}
