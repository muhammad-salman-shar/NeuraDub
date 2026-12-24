package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.parseAspectRatioOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TrackPointSample(
    val globalTimeMs: Long,
    val x: Float,
    val y: Float,
    val confidence: Float = 1.0f
)

data class MotionTrackResult(
    val points: List<TrackPointSample>,
    val posXChannel: KeyframeChannel,
    val posYChannel: KeyframeChannel,
    val rawSampleCount: Int,
    val keyframeCount: Int
)

data class ReframeSample(
    val globalTimeMs: Long,
    val subjectX: Float,
    val subjectY: Float,
    val clipRatio: Float,
    val isCutBoundary: Boolean = false,
    val usedMlSubject: Boolean = false
)

data class AutoReframeResult(
    val targetAspectRatio: String,
    val targetRatioFloat: Float,
    val keyframes: List<EffectsCameraKeyframe>,
    val sampledFrames: Int,
    val subjectDetectedFrames: Int
)

/**
 * Build 18: Lightweight On-Device Motion Tracking & 1-Tap Auto-Reframe Engine (0 MB extra SDKs).
 *
 * 1. Bidirectional Coarse-to-Fine ZNCC Patch Tracker:
 *    - Tracks any user-selected point/object forward & backward across the timeline.
 *    - Compresses smooth trajectories via Gaussian filtering + Ramer-Douglas-Peucker into
 *      standard KeyframeChannels (POS_X / POS_Y or MASK_POS_X / MASK_POS_Y) for 1:1 preview & export.
 *
 * 2. 1-Tap Auto-Reframe (e.g., 16:9 -> 9:16, 4:5, 1:1):
 *    - Uses bundled offline ML Kit Selfie Segmentation + gradient/motion saliency fallback.
 *    - Scene-cut aware smoothing with exact zero-black-bar clamped camera_keyframes matching
 *      StudioMediaPlayer & StudioExportEngine 1:1.
 */
object MotionTrackingEngine {

    private const val TRACK_MAX_DIM = 160
    private const val REFRAME_MAX_DIM = 192

    data class LumaFrame(
        val globalTimeMs: Long,
        val width: Int,
        val height: Int,
        val luma: FloatArray,
        val clipIndex: Int = 0,
        val clipRatio: Float = 16f / 9f
    )

    // ------------------------------------------------------------------
    // 1. PURE ALGORITHMIC CORE (Unit-Testable on JVM without Android)
    // ------------------------------------------------------------------

    fun trackPatchSequence(
        frames: List<LumaFrame>,
        seedTimeMs: Long,
        seedX: Float,
        seedY: Float,
        patchRadiusFrac: Float = 0.065f,
        searchRadiusFrac: Float = 0.16f,
        smoothSigma: Float = 1.4f,
        rdpEpsilon: Float = 0.007f,
        maxKeyframes: Int = 60,
        targetStartMs: Long = frames.firstOrNull()?.globalTimeMs ?: 0L,
        propX: AnimatableProperty = AnimatableProperty.POS_X,
        propY: AnimatableProperty = AnimatableProperty.POS_Y
    ): MotionTrackResult {
        if (frames.isEmpty()) {
            return MotionTrackResult(
                points = emptyList(),
                posXChannel = KeyframeChannel(propX),
                posYChannel = KeyframeChannel(propY),
                rawSampleCount = 0,
                keyframeCount = 0
            )
        }
        val clampedSeedX = seedX.coerceIn(0.02f, 0.98f)
        val clampedSeedY = seedY.coerceIn(0.02f, 0.98f)
        if (frames.size == 1) {
            val pt = TrackPointSample(frames[0].globalTimeMs, clampedSeedX, clampedSeedY, 1f)
            val off = (pt.globalTimeMs - targetStartMs).coerceAtLeast(0L)
            return MotionTrackResult(
                points = listOf(pt),
                posXChannel = KeyframeChannel(propX, listOf(Keyframe("trk_x_0", off, clampedSeedX))),
                posYChannel = KeyframeChannel(propY, listOf(Keyframe("trk_y_0", off, clampedSeedY))),
                rawSampleCount = 1,
                keyframeCount = 1
            )
        }

        val seedIdx = frames.indices.minByOrNull { abs(frames[it].globalTimeMs - seedTimeMs) } ?: 0
        val ref = frames[seedIdx]
        val halfR = (min(ref.width, ref.height) * patchRadiusFrac).roundToInt().coerceIn(4, 16)
        val searchR = (min(ref.width, ref.height) * searchRadiusFrac).roundToInt().coerceIn(12, 36)

        val seedPxX = clampedSeedX * (ref.width - 1).coerceAtLeast(1)
        val seedPxY = clampedSeedY * (ref.height - 1).coerceAtLeast(1)
        val seedPatch = extractPatch(ref.luma, ref.width, ref.height, seedPxX, seedPxY, halfR)

        val rawPoints = arrayOfNulls<TrackPointSample>(frames.size)
        rawPoints[seedIdx] = TrackPointSample(ref.globalTimeMs, clampedSeedX, clampedSeedY, 1.0f)

        // Track forward from seedIdx -> end
        if (seedIdx < frames.lastIndex) {
            var curX = seedPxX
            var curY = seedPxY
            var velX = 0f
            var velY = 0f
            val curTemplate = seedPatch.copyOf()
            for (i in (seedIdx + 1)..frames.lastIndex) {
                val f = frames[i]
                val scaleX = f.width.toFloat() / frames[i - 1].width.coerceAtLeast(1).toFloat()
                val scaleY = f.height.toFloat() / frames[i - 1].height.coerceAtLeast(1).toFloat()
                val predX = (curX * scaleX + velX * 0.65f).coerceIn(halfR.toFloat(), (f.width - 1 - halfR).coerceAtLeast(halfR).toFloat())
                val predY = (curY * scaleY + velY * 0.65f).coerceIn(halfR.toFloat(), (f.height - 1 - halfR).coerceAtLeast(halfR).toFloat())
                val match = matchPatchZncc(f.luma, f.width, f.height, curTemplate, halfR, predX, predY, searchR)
                val nextX: Float
                val nextY: Float
                if (match.score >= 0.35f) {
                    nextX = match.x
                    nextY = match.y
                    velX = (nextX - curX * scaleX).coerceIn(-searchR.toFloat(), searchR.toFloat())
                    velY = (nextY - curY * scaleY).coerceIn(-searchR.toFloat(), searchR.toFloat())
                    if (match.score >= 0.72f) {
                        val fresh = extractPatch(f.luma, f.width, f.height, nextX, nextY, halfR)
                        for (k in curTemplate.indices) {
                            curTemplate[k] = curTemplate[k] * 0.85f + fresh[k] * 0.15f
                        }
                    }
                } else {
                    nextX = (curX * scaleX + velX * 0.35f).coerceIn(0f, (f.width - 1).coerceAtLeast(1).toFloat())
                    nextY = (curY * scaleY + velY * 0.35f).coerceIn(0f, (f.height - 1).coerceAtLeast(1).toFloat())
                    velX *= 0.5f
                    velY *= 0.5f
                }
                curX = nextX
                curY = nextY
                rawPoints[i] = TrackPointSample(
                    globalTimeMs = f.globalTimeMs,
                    x = (curX / (f.width - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                    y = (curY / (f.height - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                    confidence = match.score.coerceIn(0f, 1f)
                )
            }
        }

        // Track backward from seedIdx -> 0
        if (seedIdx > 0) {
            var curX = seedPxX
            var curY = seedPxY
            var velX = 0f
            var velY = 0f
            val curTemplate = seedPatch.copyOf()
            for (i in (seedIdx - 1) downTo 0) {
                val f = frames[i]
                val scaleX = f.width.toFloat() / frames[i + 1].width.coerceAtLeast(1).toFloat()
                val scaleY = f.height.toFloat() / frames[i + 1].height.coerceAtLeast(1).toFloat()
                val predX = (curX * scaleX + velX * 0.65f).coerceIn(halfR.toFloat(), (f.width - 1 - halfR).coerceAtLeast(halfR).toFloat())
                val predY = (curY * scaleY + velY * 0.65f).coerceIn(halfR.toFloat(), (f.height - 1 - halfR).coerceAtLeast(halfR).toFloat())
                val match = matchPatchZncc(f.luma, f.width, f.height, curTemplate, halfR, predX, predY, searchR)
                val nextX: Float
                val nextY: Float
                if (match.score >= 0.35f) {
                    nextX = match.x
                    nextY = match.y
                    velX = (nextX - curX * scaleX).coerceIn(-searchR.toFloat(), searchR.toFloat())
                    velY = (nextY - curY * scaleY).coerceIn(-searchR.toFloat(), searchR.toFloat())
                    if (match.score >= 0.72f) {
                        val fresh = extractPatch(f.luma, f.width, f.height, nextX, nextY, halfR)
                        for (k in curTemplate.indices) {
                            curTemplate[k] = curTemplate[k] * 0.85f + fresh[k] * 0.15f
                        }
                    }
                } else {
                    nextX = (curX * scaleX + velX * 0.35f).coerceIn(0f, (f.width - 1).coerceAtLeast(1).toFloat())
                    nextY = (curY * scaleY + velY * 0.35f).coerceIn(0f, (f.height - 1).coerceAtLeast(1).toFloat())
                    velX *= 0.5f
                    velY *= 0.5f
                }
                curX = nextX
                curY = nextY
                rawPoints[i] = TrackPointSample(
                    globalTimeMs = f.globalTimeMs,
                    x = (curX / (f.width - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                    y = (curY / (f.height - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                    confidence = match.score.coerceIn(0f, 1f)
                )
            }
        }

        val ordered = rawPoints.filterNotNull()
        val xs = gaussianSmooth1D(FloatArray(ordered.size) { ordered[it].x }, smoothSigma)
        val ys = gaussianSmooth1D(FloatArray(ordered.size) { ordered[it].y }, smoothSigma)
        val smoothed = ordered.mapIndexed { idx, s ->
            s.copy(x = xs[idx].coerceIn(0f, 1f), y = ys[idx].coerceIn(0f, 1f))
        }

        val keepIndices = rdpSimplify2D(smoothed, rdpEpsilon, maxKeyframes)
        val kfsX = ArrayList<Keyframe>(keepIndices.size)
        val kfsY = ArrayList<Keyframe>(keepIndices.size)
        keepIndices.forEachIndexed { kIdx, srcIdx ->
            val pt = smoothed[srcIdx]
            val localMs = (pt.globalTimeMs - targetStartMs).coerceAtLeast(0L)
            kfsX += Keyframe(
                id = "trk_x_$kIdx",
                timeOffsetMs = localMs,
                value = pt.x.coerceIn(propX.minValue, propX.maxValue),
                easingOut = EasingCurve.LINEAR
            )
            kfsY += Keyframe(
                id = "trk_y_$kIdx",
                timeOffsetMs = localMs,
                value = pt.y.coerceIn(propY.minValue, propY.maxValue),
                easingOut = EasingCurve.LINEAR
            )
        }

        return MotionTrackResult(
            points = smoothed,
            posXChannel = KeyframeChannel(propX, kfsX).sorted(),
            posYChannel = KeyframeChannel(propY, kfsY).sorted(),
            rawSampleCount = ordered.size,
            keyframeCount = keepIndices.size
        )
    }

    /**
     * Converts subject center samples into zero-black-bar clamped camera_keyframes for Auto-Reframe.
     * Matches StudioMediaPlayer & StudioExportEngine fill-mode transform math 1:1.
     */
    fun buildAutoReframeKeyframes(
        samples: List<ReframeSample>,
        targetAspectRatio: String = "9:16",
        smoothStrength: Float = 0.65f,
        maxKeyframes: Int = 48
    ): AutoReframeResult {
        val targetRatio = parseAspectRatioOrNull(targetAspectRatio) ?: (9f / 16f)
        if (samples.isEmpty()) {
            return AutoReframeResult(
                targetAspectRatio = targetAspectRatio,
                targetRatioFloat = targetRatio,
                keyframes = listOf(EffectsCameraKeyframe(id = "reframe_0", timeMs = 0L, scale = 1f, panX = 0f, panY = 0f)),
                sampledFrames = 0,
                subjectDetectedFrames = 0
            )
        }

        val sigma = (0.8f + smoothStrength.coerceIn(0f, 1f) * 2.8f)
        val deadzone = 0.018f + smoothStrength.coerceIn(0f, 1f) * 0.022f

        // Split samples into continuous shot segments at cut boundaries so camera snaps cleanly across cuts
        val segments = mutableListOf<MutableList<Int>>()
        for (i in samples.indices) {
            if (i == 0 || samples[i].isCutBoundary) {
                segments += mutableListOf(i)
            } else {
                segments.last() += i
            }
        }

        val panXArr = FloatArray(samples.size)
        val panYArr = FloatArray(samples.size)

        for (seg in segments) {
            val rawX = FloatArray(seg.size) { samples[seg[it]].subjectX.coerceIn(0.05f, 0.95f) }
            val rawY = FloatArray(seg.size) { samples[seg[it]].subjectY.coerceIn(0.05f, 0.95f) }
            val smX = gaussianSmooth1D(rawX, sigma)
            val smY = gaussianSmooth1D(rawY, sigma)

            // Apply gentle gimbal deadzone within each shot
            var anchorX = smX[0]
            var anchorY = smY[0]
            for (k in seg.indices) {
                val idx = seg[k]
                if (abs(smX[k] - anchorX) > deadzone) anchorX = smX[k]
                if (abs(smY[k] - anchorY) > deadzone) anchorY = smY[k]
                val clipRatio = samples[idx].clipRatio.coerceIn(0.2f, 4.0f)
                val fillScaleX = if (clipRatio > targetRatio) (clipRatio / targetRatio) else 1.0f
                val fillScaleY = if (clipRatio < targetRatio) (targetRatio / clipRatio) else 1.0f
                val maxPanX = ((fillScaleX - 1.0f) * 0.5f).coerceIn(0f, 1.55f)
                val maxPanY = ((fillScaleY - 1.0f) * 0.5f).coerceIn(0f, 1.55f)
                // Positive panX translates video right, bringing left subject toward center;
                // negative panX translates video left, bringing right subject toward center.
                panXArr[idx] = ((0.5f - anchorX) * fillScaleX).coerceIn(-maxPanX, maxPanX)
                panYArr[idx] = ((0.5f - anchorY) * fillScaleY).coerceIn(-maxPanY, maxPanY)
            }
        }

        val outKeyframes = mutableListOf<EffectsCameraKeyframe>()
        val perSegBudget = max(3, maxKeyframes / segments.size.coerceAtLeast(1))
        var kfCounter = 0
        for (seg in segments) {
            val segTrack = seg.map { idx ->
                TrackPointSample(samples[idx].globalTimeMs, panXArr[idx], panYArr[idx], 1f)
            }
            val keepLocal = rdpSimplify2D(segTrack, epsilon = 0.015f, maxPoints = perSegBudget)
            for (localIdx in keepLocal) {
                val gIdx = seg[localIdx]
                val s = samples[gIdx]
                val isCutStart = (localIdx == 0 && s.isCutBoundary)
                outKeyframes += EffectsCameraKeyframe(
                    id = "reframe_${kfCounter++}",
                    timeMs = s.globalTimeMs.coerceAtLeast(0L),
                    scale = 1.0f,
                    panX = panXArr[gIdx],
                    panY = panYArr[gIdx],
                    easing = if (isCutStart) "linear" else "ease_in_out"
                )
            }
        }

        val deduped = outKeyframes
            .sortedBy { it.timeMs }
            .fold(mutableListOf<EffectsCameraKeyframe>()) { acc, kf ->
                if (acc.isNotEmpty() && acc.last().timeMs == kf.timeMs) {
                    acc[acc.lastIndex] = kf
                } else {
                    acc += kf
                }
                acc
            }

        return AutoReframeResult(
            targetAspectRatio = targetAspectRatio,
            targetRatioFloat = targetRatio,
            keyframes = deduped,
            sampledFrames = samples.size,
            subjectDetectedFrames = samples.count { it.usedMlSubject }
        )
    }

    /**
     * Attaches tracked KeyframeChannels onto a PiP, Text, or Mask layer with optional relative offset.
     */
    fun applyTrackToEditSnapshot(
        snapshot: EditSnapshot,
        targetType: String,
        targetId: String,
        trackResult: MotionTrackResult,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): EditSnapshot {
        if (trackResult.posXChannel.keyframes.isEmpty() || trackResult.posYChannel.keyframes.isEmpty()) {
            return snapshot
        }
        val normType = targetType.trim().lowercase()
        val propX = if (normType == "mask") AnimatableProperty.MASK_POS_X else AnimatableProperty.POS_X
        val propY = if (normType == "mask") AnimatableProperty.MASK_POS_Y else AnimatableProperty.POS_Y

        val chX = KeyframeChannel(
            property = propX,
            keyframes = trackResult.posXChannel.keyframes.map { kf ->
                kf.copy(value = (kf.value + offsetX).coerceIn(propX.minValue, propX.maxValue))
            }
        ).sorted()
        val chY = KeyframeChannel(
            property = propY,
            keyframes = trackResult.posYChannel.keyframes.map { kf ->
                kf.copy(value = (kf.value + offsetY).coerceIn(propY.minValue, propY.maxValue))
            }
        ).sorted()

        return when (normType) {
            "pip" -> {
                val idx = snapshot.pipClips.indexOfFirst { it.id == targetId }
                    .let { if (it >= 0) it else if (targetId.isBlank() && snapshot.pipClips.isNotEmpty()) 0 else -1 }
                if (idx < 0) return snapshot
                val updated = snapshot.pipClips.toMutableList()
                val prev = updated[idx]
                val nextCh = prev.keyframeChannels.toMutableMap().apply {
                    put(AnimatableProperty.POS_X, chX)
                    put(AnimatableProperty.POS_Y, chY)
                }
                updated[idx] = prev.copy(
                    x = chX.keyframes.first().value.coerceIn(-0.5f, 1.5f),
                    y = chY.keyframes.first().value.coerceIn(-0.5f, 1.5f),
                    keyframeChannels = nextCh
                )
                snapshot.copy(pipClips = updated)
            }
            "text" -> {
                val idx = snapshot.textClips.indexOfFirst { it.id == targetId }
                    .let { if (it >= 0) it else if (targetId.isBlank() && snapshot.textClips.isNotEmpty()) 0 else -1 }
                if (idx < 0) return snapshot
                val updated = snapshot.textClips.toMutableList()
                val prev = updated[idx]
                val nextCh = prev.keyframeChannels.toMutableMap().apply {
                    put(AnimatableProperty.POS_X, chX)
                    put(AnimatableProperty.POS_Y, chY)
                }
                updated[idx] = prev.copy(
                    posX = chX.keyframes.first().value.coerceIn(-0.5f, 1.5f),
                    posY = chY.keyframes.first().value.coerceIn(-0.5f, 1.5f),
                    keyframeChannels = nextCh
                )
                snapshot.copy(textClips = updated)
            }
            "mask" -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                val idx = plan.maskLayers.indexOfFirst { it.id == targetId }
                    .let { if (it >= 0) it else if (targetId.isBlank() && plan.maskLayers.isNotEmpty()) 0 else -1 }
                if (idx < 0) return snapshot
                val updatedMasks = plan.maskLayers.toMutableList()
                val prev = updatedMasks[idx]
                val nextCh = prev.keyframeChannels.toMutableMap().apply {
                    put(AnimatableProperty.MASK_POS_X, chX)
                    put(AnimatableProperty.MASK_POS_Y, chY)
                }
                updatedMasks[idx] = prev.copy(
                    x = chX.keyframes.first().value.coerceIn(-0.3f, 1.3f),
                    y = chY.keyframes.first().value.coerceIn(-0.3f, 1.3f),
                    keyframeChannels = nextCh
                )
                snapshot.copy(activeEffectsPlan = plan.copy(maskLayers = updatedMasks))
            }
            else -> snapshot
        }
    }

    /**
     * Applies Auto-Reframe aspect ratio, fill framing, and camera keyframes idempotently.
     */
    fun applyAutoReframeToEditSnapshot(
        snapshot: EditSnapshot,
        reframe: AutoReframeResult
    ): EditSnapshot {
        val ratioLabel = reframe.targetAspectRatio
        val presetId = ratioLabel.lowercase().replace(':', '_')
        val updatedClips = snapshot.videoClips.map { clip ->
            clip.copy(
                canvasFitMode = "fill",
                canvasPanX = 0f,
                canvasPanY = 0f
            )
        }
        val basePlan = snapshot.activeEffectsPlan ?: CompiledEffectsPlan(name = "Auto-Reframe $ratioLabel")
        val keptManualKfs = basePlan.cameraKeyframes.filterNot { it.id.startsWith("reframe_") }
        val finalKfs = if (reframe.keyframes.isNotEmpty()) reframe.keyframes else keptManualKfs
        return snapshot.copy(
            videoClips = updatedClips,
            aspectRatio = ratioLabel,
            canvasPresetId = presetId,
            canvasFitMode = "fill",
            canvasPanX = 0f,
            canvasPanY = 0f,
            activeEffectsPlan = basePlan.copy(cameraKeyframes = finalKfs)
        )
    }

    // ------------------------------------------------------------------
    // 2. ON-DEVICE ANDROID VIDEO FRAME EXTRACTORS & ML SUBJECT TRACKING
    // ------------------------------------------------------------------

    suspend fun trackPointAcrossTimeline(
        context: Context,
        clips: List<VideoClipItem>,
        windowStartMs: Long,
        windowEndMs: Long,
        seedTimeMs: Long,
        seedX: Float,
        seedY: Float,
        sampleFps: Int = 10,
        targetStartMs: Long = windowStartMs,
        propX: AnimatableProperty = AnimatableProperty.POS_X,
        propY: AnimatableProperty = AnimatableProperty.POS_Y,
        onProgress: (Float) -> Unit = {}
    ): MotionTrackResult? = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) return@withContext null
        val safeStart = windowStartMs.coerceAtLeast(0L)
        val safeEnd = windowEndMs.coerceAtLeast(safeStart + 100L)
        val stepMs = (1000L / sampleFps.coerceIn(4, 20)).coerceAtLeast(50L)

        val timestamps = mutableListOf<Long>()
        var t = safeStart
        while (t < safeEnd && timestamps.size < 220) {
            timestamps += t
            t += stepMs
        }
        if (timestamps.isEmpty() || timestamps.last() < safeEnd - 25L) {
            timestamps += safeEnd
        }

        val frames = extractLumaFramesAtTimestamps(
            context = context,
            clips = clips,
            timestampsMs = timestamps,
            maxDim = TRACK_MAX_DIM,
            onProgress = { p -> onProgress((p * 0.80f).coerceIn(0f, 0.80f)) }
        )
        if (frames.isEmpty()) return@withContext null

        val result = trackPatchSequence(
            frames = frames,
            seedTimeMs = seedTimeMs.coerceIn(safeStart, safeEnd),
            seedX = seedX,
            seedY = seedY,
            targetStartMs = targetStartMs,
            propX = propX,
            propY = propY
        )
        onProgress(1f)
        result
    }

    suspend fun computeAutoReframeForTimeline(
        context: Context,
        clips: List<VideoClipItem>,
        targetAspectRatio: String = "9:16",
        smoothStrength: Float = 0.65f,
        sampleFps: Int = 4,
        onProgress: (Float) -> Unit = {}
    ): AutoReframeResult? = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) return@withContext null
        val totalDurMs = clips.sumOf { it.visibleDurationMs() }.coerceAtLeast(200L)
        val stepMs = (1000L / sampleFps.coerceIn(2, 8)).coerceAtLeast(125L)

        val timestamps = mutableListOf<Long>()
        var t = 0L
        while (t < totalDurMs && timestamps.size < 160) {
            timestamps += t
            t += stepMs
        }
        if (timestamps.isEmpty() || timestamps.last() < totalDurMs - 40L) {
            timestamps += totalDurMs
        }

        val segmenter = try {
            val opts = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
            Segmentation.getClient(opts)
        } catch (_: Throwable) {
            null
        }

        val retrieverCache = HashMap<String, MediaMetadataRetriever>()
        val samples = ArrayList<ReframeSample>(timestamps.size)
        var prevLuma: FloatArray? = null
        var prevClipIdx = -1

        try {
            for (idx in timestamps.indices) {
                val gMs = timestamps[idx]
                val resolved = resolveClipAtGlobalTime(clips, gMs) ?: continue
                val (clipIdx, clip, localSrcMs) = resolved
                val bmp = decodeClipFrameBitmap(context, clip, localSrcMs, REFRAME_MAX_DIM, retrieverCache) ?: continue
                val luma = bitmapToLumaFloat(bmp)
                val lumaDiff = computeMeanAbsDiff(prevLuma, luma)
                val isCut = (idx > 0 && clipIdx != prevClipIdx) || (lumaDiff > 0.22f)

                val mlCenter = if (segmenter != null) {
                    detectSelfieCentroid(segmenter, bmp)
                } else null

                val (sx, sy, usedMl) = if (mlCenter != null) {
                    Triple(mlCenter.first, mlCenter.second, true)
                } else {
                    val sal = computeSaliencyCentroid(luma, prevLuma, bmp.width, bmp.height, isCut)
                    Triple(sal.first, sal.second, false)
                }

                samples += ReframeSample(
                    globalTimeMs = gMs,
                    subjectX = sx,
                    subjectY = sy,
                    clipRatio = clip.nativeAspectRatio(),
                    isCutBoundary = isCut,
                    usedMlSubject = usedMl
                )
                prevLuma = luma
                prevClipIdx = clipIdx
                if (!bmp.isRecycled) bmp.recycle()
                onProgress(((idx + 1).toFloat() / timestamps.size.coerceAtLeast(1).toFloat()) * 0.94f)
            }
        } finally {
            retrieverCache.values.forEach { runCatching { it.release() } }
            runCatching { segmenter?.close() }
        }

        if (samples.isEmpty()) return@withContext null
        val res = buildAutoReframeKeyframes(
            samples = samples,
            targetAspectRatio = targetAspectRatio,
            smoothStrength = smoothStrength
        )
        onProgress(1f)
        res
    }

    // ------------------------------------------------------------------
    // 3. INTERNAL MATH & DECODER HELPERS
    // ------------------------------------------------------------------

    private data class PatchMatch(val x: Float, val y: Float, val score: Float)

    private fun extractPatch(luma: FloatArray, w: Int, h: Int, cx: Float, cy: Float, halfR: Int): FloatArray {
        val side = halfR * 2 + 1
        val out = FloatArray(side * side)
        var k = 0
        for (dy in -halfR..halfR) {
            val py = (cy + dy).coerceIn(0f, (h - 1).toFloat())
            for (dx in -halfR..halfR) {
                val px = (cx + dx).coerceIn(0f, (w - 1).toFloat())
                out[k++] = sampleBilinear(luma, w, h, px, py)
            }
        }
        return out
    }

    private fun matchPatchZncc(
        luma: FloatArray,
        w: Int,
        h: Int,
        template: FloatArray,
        halfR: Int,
        predX: Float,
        predY: Float,
        searchR: Int
    ): PatchMatch {
        val side = halfR * 2 + 1
        val n = template.size
        var tMean = 0f
        for (v in template) tMean += v
        tMean /= n.coerceAtLeast(1)
        var tVar = 0f
        for (v in template) {
            val d = v - tMean
            tVar += d * d
        }
        val useZncc = tVar > 1e-4f
        val tNorm = sqrt(tVar.coerceAtLeast(1e-6f))

        val minX = max(halfR, (predX - searchR).roundToInt())
        val maxX = min(w - 1 - halfR, (predX + searchR).roundToInt())
        val minY = max(halfR, (predY - searchR).roundToInt())
        val maxY = min(h - 1 - halfR, (predY + searchR).roundToInt())
        if (minX > maxX || minY > maxY) {
            return PatchMatch(predX.coerceIn(0f, (w - 1).toFloat()), predY.coerceIn(0f, (h - 1).toFloat()), 0f)
        }

        fun scoreAt(cx: Int, cy: Int): Float {
            if (!useZncc) {
                var sad = 0f
                var k = 0
                for (dy in -halfR..halfR) {
                    val row = (cy + dy) * w
                    for (dx in -halfR..halfR) {
                        sad += abs(luma[row + cx + dx] - template[k++])
                    }
                }
                return (1f - (sad / n) * 2.5f).coerceIn(0f, 1f)
            }
            var iMean = 0f
            for (dy in -halfR..halfR) {
                val row = (cy + dy) * w
                for (dx in -halfR..halfR) {
                    iMean += luma[row + cx + dx]
                }
            }
            iMean /= n
            var num = 0f
            var iVar = 0f
            var k = 0
            for (dy in -halfR..halfR) {
                val row = (cy + dy) * w
                for (dx in -halfR..halfR) {
                    val di = luma[row + cx + dx] - iMean
                    val dt = template[k++] - tMean
                    num += di * dt
                    iVar += di * di
                }
            }
            if (iVar <= 1e-6f) return 0f
            val corr = num / (tNorm * sqrt(iVar))
            // Mild spatial proximity bias prevents snapping to identical far-away repeating textures
            val dist = hypot((cx - predX).toDouble(), (cy - predY).toDouble()).toFloat()
            val distPenalty = (dist / (searchR.coerceAtLeast(1) * 8f)).coerceIn(0f, 0.08f)
            return (corr - distPenalty).coerceIn(-1f, 1f)
        }

        // Stage 1: Coarse stride-2 search
        var bestX = predX.roundToInt().coerceIn(minX, maxX)
        var bestY = predY.roundToInt().coerceIn(minY, maxY)
        var bestScore = -2f
        var y = minY
        while (y <= maxY) {
            var x = minX
            while (x <= maxX) {
                val sc = scoreAt(x, y)
                if (sc > bestScore) {
                    bestScore = sc
                    bestX = x
                    bestY = y
                }
                x += 2
            }
            y += 2
        }

        // Stage 2: Fine 1px refinement around coarse winner
        val fMinX = max(minX, bestX - 2)
        val fMaxX = min(maxX, bestX + 2)
        val fMinY = max(minY, bestY - 2)
        val fMaxY = min(maxY, bestY + 2)
        for (fy in fMinY..fMaxY) {
            for (fx in fMinX..fMaxX) {
                val sc = scoreAt(fx, fy)
                if (sc > bestScore) {
                    bestScore = sc
                    bestX = fx
                    bestY = fy
                }
            }
        }

        // Stage 3: Parabolic sub-pixel interpolation
        var subX = bestX.toFloat()
        var subY = bestY.toFloat()
        if (bestX > minX && bestX < maxX) {
            val sL = scoreAt(bestX - 1, bestY)
            val sR = scoreAt(bestX + 1, bestY)
            val denom = (sL - 2f * bestScore + sR)
            if (abs(denom) > 1e-5f) {
                subX += (0.5f * (sL - sR) / denom).coerceIn(-0.5f, 0.5f)
            }
        }
        if (bestY > minY && bestY < maxY) {
            val sU = scoreAt(bestX, bestY - 1)
            val sD = scoreAt(bestX, bestY + 1)
            val denom = (sU - 2f * bestScore + sD)
            if (abs(denom) > 1e-5f) {
                subY += (0.5f * (sU - sD) / denom).coerceIn(-0.5f, 0.5f)
            }
        }

        return PatchMatch(subX, subY, bestScore.coerceIn(0f, 1f))
    }

    private fun sampleBilinear(img: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
        val x0 = x.toInt().coerceIn(0, w - 1)
        val y0 = y.toInt().coerceIn(0, h - 1)
        val x1 = (x0 + 1).coerceAtMost(w - 1)
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        val fx = (x - x0).coerceIn(0f, 1f)
        val fy = (y - y0).coerceIn(0f, 1f)
        val v00 = img[y0 * w + x0]
        val v10 = img[y0 * w + x1]
        val v01 = img[y1 * w + x0]
        val v11 = img[y1 * w + x1]
        val top = v00 + (v10 - v00) * fx
        val bot = v01 + (v11 - v01) * fx
        return top + (bot - top) * fy
    }

    fun gaussianSmooth1D(src: FloatArray, sigma: Float): FloatArray {
        val n = src.size
        if (n <= 2 || sigma <= 0.1f) return src.copyOf()
        val radius = (sigma * 2.5f).roundToInt().coerceIn(1, 12)
        val kernel = FloatArray(radius * 2 + 1)
        var kSum = 0f
        for (i in -radius..radius) {
            val w = exp(-(i * i) / (2.0 * sigma * sigma)).toFloat()
            kernel[i + radius] = w
            kSum += w
        }
        val out = FloatArray(n)
        for (i in 0 until n) {
            var acc = 0f
            for (k in -radius..radius) {
                val idx = (i + k).coerceIn(0, n - 1)
                acc += src[idx] * kernel[k + radius]
            }
            out[i] = acc / kSum
        }
        return out
    }

    fun rdpSimplify2D(points: List<TrackPointSample>, epsilon: Float, maxPoints: Int): List<Int> {
        val n = points.size
        if (n <= 2) return (0 until n).toList()

        val keep = BooleanArray(n)
        keep[0] = true
        keep[n - 1] = true

        fun recurse(s: Int, e: Int) {
            if (e <= s + 1) return
            val pA = points[s]
            val pB = points[e]
            val dt = (pB.globalTimeMs - pA.globalTimeMs).coerceAtLeast(1L).toFloat()
            var maxDist = -1f
            var splitIdx = -1
            for (i in (s + 1) until e) {
                val p = points[i]
                val u = ((p.globalTimeMs - pA.globalTimeMs).toFloat() / dt).coerceIn(0f, 1f)
                val ix = pA.x + (pB.x - pA.x) * u
                val iy = pA.y + (pB.y - pA.y) * u
                val d = hypot((p.x - ix).toDouble(), (p.y - iy).toDouble()).toFloat()
                if (d > maxDist) {
                    maxDist = d
                    splitIdx = i
                }
            }
            if (maxDist > epsilon && splitIdx in (s + 1) until e) {
                keep[splitIdx] = true
                recurse(s, splitIdx)
                recurse(splitIdx, e)
            }
        }

        recurse(0, n - 1)
        val result = (0 until n).filter { keep[it] }
        if (result.size <= maxPoints) return result

        // Uniform decimation if dense jitter exceeds maxPoints budget
        val step = (result.size - 1).toFloat() / (maxPoints - 1).coerceAtLeast(1).toFloat()
        return (0 until maxPoints).map { k ->
            val rIdx = (k * step).roundToInt().coerceIn(0, result.lastIndex)
            result[rIdx]
        }.distinct()
    }

    private fun computeMeanAbsDiff(a: FloatArray?, b: FloatArray): Float {
        if (a == null || a.size != b.size || b.isEmpty()) return 0f
        var acc = 0f
        val step = if (b.size > 8000) 4 else 1
        var cnt = 0
        var i = 0
        while (i < b.size) {
            acc += abs(a[i] - b[i])
            cnt++
            i += step
        }
        return if (cnt > 0) acc / cnt else 0f
    }

    /**
     * Pure-Kotlin gradient + inter-frame motion saliency centroid fallback for non-human subjects.
     */
    fun computeSaliencyCentroid(
        curLuma: FloatArray,
        prevLuma: FloatArray?,
        w: Int,
        h: Int,
        isCut: Boolean
    ): Pair<Float, Float> {
        if (w < 4 || h < 4 || curLuma.size < w * h) return 0.5f to 0.5f
        val hasMotion = !isCut && prevLuma != null && prevLuma.size == curLuma.size
        var sumW = 0.0
        var sumX = 0.0
        var sumY = 0.0
        for (y in 1 until (h - 1)) {
            val row = y * w
            val ny = y.toFloat() / h
            // Gentle center prior avoids locking onto corner watermarks
            val wy = 1.0f - 0.35f * abs(ny - 0.45f)
            for (x in 1 until (w - 1)) {
                val gx = abs(curLuma[row + x + 1] - curLuma[row + x - 1])
                val gy = abs(curLuma[row + w + x] - curLuma[row - w + x])
                val edge = gx + gy
                val mot = if (hasMotion) abs(curLuma[row + x] - prevLuma!![row + x]) * 2.2f else 0f
                val energy = (edge + mot) * wy
                if (energy > 0.10f) {
                    val weight = (energy * energy).toDouble()
                    sumW += weight
                    sumX += weight * (x.toDouble() / w)
                    sumY += weight * (y.toDouble() / h)
                }
            }
        }
        if (sumW < 1e-4) return 0.5f to 0.5f
        return Pair(
            (sumX / sumW).toFloat().coerceIn(0.08f, 0.92f),
            (sumY / sumW).toFloat().coerceIn(0.08f, 0.92f)
        )
    }

    private suspend fun detectSelfieCentroid(
        segmenter: com.google.mlkit.vision.segmentation.Segmenter,
        bmp: Bitmap
    ): Pair<Float, Float>? {
        val mask = withTimeoutOrNull(900L) {
            suspendCancellableCoroutine<com.google.mlkit.vision.segmentation.SegmentationMask?> { cont ->
                try {
                    val input = InputImage.fromBitmap(bmp, 0)
                    segmenter.process(input)
                        .addOnSuccessListener { m -> if (cont.isActive) cont.resume(m) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } ?: return null

        val mw = mask.width
        val mh = mask.height
        if (mw <= 2 || mh <= 2) return null
        val buf = mask.buffer
        buf.rewind()
        var sumW = 0.0
        var sumX = 0.0
        var sumY = 0.0
        var count = 0
        for (y in 0 until mh) {
            for (x in 0 until mw) {
                val conf = buf.float
                if (conf > 0.55f) {
                    val w = conf.toDouble()
                    sumW += w
                    sumX += w * (x.toDouble() / mw)
                    sumY += w * (y.toDouble() / mh)
                    count++
                }
            }
        }
        val minPixels = max(18, (mw * mh * 0.015f).toInt())
        if (count < minPixels || sumW <= 0.0) return null
        // Slightly bias vertical anchor upward toward face/head region
        val cx = (sumX / sumW).toFloat().coerceIn(0.06f, 0.94f)
        val cy = ((sumY / sumW).toFloat() - 0.05f).coerceIn(0.08f, 0.92f)
        return cx to cy
    }

    private fun resolveClipAtGlobalTime(
        clips: List<VideoClipItem>,
        globalTimeMs: Long
    ): Triple<Int, VideoClipItem, Long>? {
        var cursor = 0L
        for (idx in clips.indices) {
            val c = clips[idx]
            val vis = c.visibleDurationMs().coerceAtLeast(100L)
            if (globalTimeMs <= cursor + vis || idx == clips.lastIndex) {
                val localVis = (globalTimeMs - cursor).coerceIn(0L, vis)
                val srcStart = (c.trimStartRatio * c.durationMs).toLong().coerceAtLeast(0L)
                val srcMs = (srcStart + (localVis * c.speed.coerceIn(0.1f, 4f)).toLong())
                    .coerceIn(0L, (c.durationMs - 20L).coerceAtLeast(0L))
                return Triple(idx, c, srcMs)
            }
            cursor += vis
        }
        return null
    }

    private fun extractLumaFramesAtTimestamps(
        context: Context,
        clips: List<VideoClipItem>,
        timestampsMs: List<Long>,
        maxDim: Int,
        onProgress: (Float) -> Unit
    ): List<LumaFrame> {
        val retrieverCache = HashMap<String, MediaMetadataRetriever>()
        val out = ArrayList<LumaFrame>(timestampsMs.size)
        try {
            for (i in timestampsMs.indices) {
                val gMs = timestampsMs[i]
                val resolved = resolveClipAtGlobalTime(clips, gMs) ?: continue
                val (clipIdx, clip, srcMs) = resolved
                val bmp = decodeClipFrameBitmap(context, clip, srcMs, maxDim, retrieverCache) ?: continue
                val luma = bitmapToLumaFloat(bmp)
                out += LumaFrame(
                    globalTimeMs = gMs,
                    width = bmp.width,
                    height = bmp.height,
                    luma = luma,
                    clipIndex = clipIdx,
                    clipRatio = clip.nativeAspectRatio()
                )
                if (!bmp.isRecycled) bmp.recycle()
                onProgress((i + 1).toFloat() / timestampsMs.size.coerceAtLeast(1).toFloat())
            }
        } finally {
            retrieverCache.values.forEach { runCatching { it.release() } }
        }
        return out
    }

    private fun decodeClipFrameBitmap(
        context: Context,
        clip: VideoClipItem,
        srcTimeMs: Long,
        maxDim: Int,
        retrieverCache: MutableMap<String, MediaMetadataRetriever>
    ): Bitmap? {
        val src = clip.playbackSourceString() ?: clip.exportSourceString() ?: return null
        if (clip.isPhoto) {
            val raw = SubjectCutoutEngine.loadBackgroundBitmap(context, src) ?: return null
            return scaleBitmapMaxDim(raw, maxDim, recycleOriginal = false)
        }
        return try {
            val retriever = retrieverCache.getOrPut(src) {
                MediaMetadataRetriever().apply {
                    if (src.startsWith("content://") || src.startsWith("file://")) {
                        setDataSource(context, Uri.parse(src))
                    } else {
                        setDataSource(src)
                    }
                }
            }
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, maxDim, maxDim)
                    ?: retriever.getScaledFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxDim, maxDim)
            } else {
                retriever.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return null
            scaleBitmapMaxDim(raw, maxDim, recycleOriginal = true)
        } catch (_: Throwable) {
            null
        }
    }

    private fun scaleBitmapMaxDim(raw: Bitmap, maxDim: Int, recycleOriginal: Boolean): Bitmap {
        val longest = max(raw.width, raw.height).coerceAtLeast(1)
        if (longest <= maxDim) return raw
        val scale = maxDim.toFloat() / longest.toFloat()
        val dw = (raw.width * scale).roundToInt().coerceAtLeast(16)
        val dh = (raw.height * scale).roundToInt().coerceAtLeast(16)
        val scaled = Bitmap.createScaledBitmap(raw, dw, dh, true)
        if (recycleOriginal && scaled !== raw && !raw.isRecycled) raw.recycle()
        return scaled
    }

    private fun bitmapToLumaFloat(bmp: Bitmap): FloatArray {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val luma = FloatArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        return luma
    }
}
