package com.neurasamu.build.neura_dub.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.graphics.BitmapFactory
import android.opengl.GLUtils
import android.os.Build
import com.neurasamu.build.neura_dub.media.slowmo.OpticalFlowGlPipeline
import android.os.HandlerThread
import android.os.Handler
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.neurasamu.build.neura_dub.audio.StudioDspEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportResult
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

data class PipExportAudioTrim(
    val trimStartRatio: Float,
    val trimEndRatio: Float,
    val effSpeed: Float
)

object StudioExportEngine {

    /**
     * Phase 4: Pure-Kotlin 1:1 PiP export audio trim & speed resolver.
     * Supports 0.1x..4.0x slow-mo/speed, speed-curve integrated span, and exact reversed source windows.
     */
    fun computePipExportAudioTrim(clip: PipClipItem): PipExportAudioTrim {
        val srcDur = clip.sourceDurationMs.coerceAtLeast(500L)
        val baseSpeed = clip.speed.coerceIn(0.1f, 4.0f)
        val safeDurMs = clip.durationMs.coerceAtLeast(100L)
        val ramps = clip.effectsPlan?.speedRamps.orEmpty()
        val trimSpanMs = if (ramps.size >= 2) {
            val fwdClip = clip.copy(isReversed = false)
            val startFwd = PipEffectsRuntime.computePipSourceTimeMs(fwdClip, clip.startTimeMs)
            val endFwd = PipEffectsRuntime.computePipSourceTimeMs(fwdClip, clip.startTimeMs + safeDurMs)
            (endFwd - startFwd).coerceAtLeast(100L)
        } else {
            (safeDurMs.toDouble() * baseSpeed.toDouble()).toLong().coerceAtLeast(100L)
        }
        val effSpeed = if (ramps.size >= 2) {
            (trimSpanMs.toDouble() / safeDurMs.toDouble()).toFloat().coerceIn(0.1f, 4.0f)
        } else {
            baseSpeed
        }
        val rawStartMs = clip.trimStartMs.coerceIn(0L, (srcDur - 50L).coerceAtLeast(0L))
        val rawEndMs = (rawStartMs + trimSpanMs).coerceIn(rawStartMs + 50L, srcDur)
        return if (clip.isReversed) {
            val revStartMs = (srcDur - rawEndMs).coerceIn(0L, (srcDur - 50L).coerceAtLeast(0L))
            val revEndMs = (srcDur - rawStartMs).coerceIn(revStartMs + 50L, srcDur)
            val rStart = (revStartMs.toFloat() / srcDur.toFloat()).coerceIn(0f, 0.98f)
            val rEnd = (revEndMs.toFloat() / srcDur.toFloat()).coerceIn(rStart + 0.005f, 1f)
            PipExportAudioTrim(rStart, rEnd, effSpeed)
        } else {
            val rStart = (rawStartMs.toFloat() / srcDur.toFloat()).coerceIn(0f, 0.98f)
            val rEnd = (rawEndMs.toFloat() / srcDur.toFloat()).coerceIn(rStart + 0.005f, 1f)
            PipExportAudioTrim(rStart, rEnd, effSpeed)
        }
    }

    /**
     * Phase 4: Shared export overlay cache key using half-open PiP windows, accurate source clock,
     * and scoped PiP effectsPlan invalidation.
     */
    fun buildOverlayCacheSignature(state: EditSnapshot, hasEffectsPlan: Boolean, globalTimeMs: Long): String {
        if (hasEffectsPlan) return "fx_$globalTimeMs"
        val sb = StringBuilder(64)
        for (tc in state.textClips) {
            val endMs = tc.endMs()
            if (globalTimeMs >= tc.startMs && globalTimeMs < endMs.coerceAtLeast(tc.startMs + 1L)) {
                sb.append('T').append(tc.id)
                val isAnim = (tc.animIn != "none" && globalTimeMs - tc.startMs <= tc.animInDurationMs + 50L) ||
                    (tc.animOut != "none" && endMs - globalTimeMs <= tc.animOutDurationMs + 50L) ||
                    tc.keyframeChannels.isNotEmpty()
                if (isAnim) sb.append('@').append(globalTimeMs)
            }
        }
        for (sc in state.stickyClips) {
            val endMs = sc.endMs()
            if (globalTimeMs >= sc.startMs && globalTimeMs < endMs.coerceAtLeast(sc.startMs + 1L)) {
                sb.append('S').append(sc.id)
                val isAnim = sc.loopAnim != "none" || sc.kind == "gif" ||
                    (sc.animIn != "none" && globalTimeMs - sc.startMs <= sc.animInDurationMs + 50L) ||
                    (sc.animOut != "none" && endMs - globalTimeMs <= sc.animOutDurationMs + 50L) ||
                    sc.keyframeChannels.isNotEmpty()
                if (isAnim) sb.append('@').append(globalTimeMs)
            }
        }
        for (pc in state.pipClips) {
            if (PipEffectsRuntime.isPipActiveAt(pc, globalTimeMs)) {
                val endMs = pc.startTimeMs + pc.durationMs
                sb.append('P').append(pc.id)
                if (!pc.isPhoto || !pc.cutoutPath.isNullOrBlank()) {
                    val srcBucket = PipEffectsRuntime.computePipSourceTimeMs(pc, globalTimeMs) / 33L
                    sb.append('#').append(srcBucket)
                }
                val isAnim = (pc.animationIn != "none" && globalTimeMs - pc.startTimeMs <= 460L) ||
                    (pc.animationOut != "none" && endMs - globalTimeMs <= 460L) ||
                    pc.keyframeChannels.isNotEmpty() ||
                    pc.effectsPlan != null
                if (isAnim) sb.append('@').append(globalTimeMs)
            }
        }
        return sb.toString()
    }

    // Master Export Audio Format: 48,000 Hz Stereo (2 channels)
    private const val MASTER_SAMPLE_RATE = 48000
    private const val MASTER_CHANNELS = 2
    private const val TIMEOUT_US = 10_000L

    /**
     * Calculates accurate estimated output file size in bytes for live UI preview.
     */
    fun estimateOutputFileSizeBytes(
        project: StudioProject,
        settings: ExportSettings
    ): Long {
        val durSec = (project.effectiveTotalDurationMs() / 1000.0) /
            project.editState.playbackSpeed.coerceIn(0.1f, 4.0f)
        val safeSec = durSec.coerceAtLeast(0.5)

        if (settings.format.isAudioOutput) {
            return if (settings.format == ExportFormat.VIDEO_TO_AUDIO_WAV || settings.format == ExportFormat.AUDIO_WAV) {
                // 48kHz * 2 channels * 2 bytes/sample = 192,000 bytes/sec
                (safeSec * MASTER_SAMPLE_RATE * MASTER_CHANNELS * 2).toLong() + 44L
            } else {
                // 192 kbps AAC = 24,000 bytes/sec
                (safeSec * 24_000.0).toLong() + 4096L
            }
        }

        val (w, h) = computeAlignedDimensions(
            canvasRatio = project.resolvedCanvasAspectRatio(),
            targetHeight = settings.resolutionHeight
        )
        val targetFps = settings.fps.coerceIn(24, 120)
        val videoBitrate = computeSmartVideoBitrate(w, h, targetFps).toLong()
        val audioBitrate = 192_000L
        val totalBitsPerSec = videoBitrate + audioBitrate
        return ((safeSec * totalBitsPerSec) / 8.0).toLong() + 16_384L
    }

    suspend fun exportProject(
        context: Context,
        project: StudioProject,
        settings: ExportSettings,
        onProgress: (Float, String) -> Unit
    ): ExportResult = withContext(Dispatchers.IO) {
        val state = project.editState
        val safeBaseName = project.title
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .trim('_')
            .ifBlank { "SaMuDub_Master" }
        val timestamp = System.currentTimeMillis()
        val finalFileName = "${safeBaseName}_${timestamp}.${settings.format.extension}"

        val exportWorkDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempOutFile = File(exportWorkDir, finalFileName)
        if (tempOutFile.exists()) tempOutFile.delete()

        onProgress(0.04f, "Rendering 48kHz stereo float32 master audio...")
        currentCoroutineContext().ensureActive()

        // Interleaved 48kHz Stereo 16-bit PCM (length = frames * 2)
        val interleavedStereoPcm = buildMixedStereo48kPcm(
            context = context,
            project = project,
            state = state,
            onSubProgress = { p -> onProgress(0.04f + p * 0.24f, "Mixing original + dubbed tracks (48kHz)...") }
        )
        currentCoroutineContext().ensureActive()

        if (settings.format.isAudioOutput) {
            if (settings.format == ExportFormat.VIDEO_TO_AUDIO_WAV || settings.format == ExportFormat.AUDIO_WAV) {
                onProgress(0.55f, "Writing 48kHz Stereo 16-bit WAV...")
                writeStereoPcmToWavFile(tempOutFile, interleavedStereoPcm, MASTER_SAMPLE_RATE, MASTER_CHANNELS)
                onProgress(0.88f, "Publishing WAV to Music/SaMuDub...")
            } else {
                onProgress(0.45f, "Encoding 48kHz Stereo AAC (M4A)...")
                encodeStereoPcmToAacM4a(tempOutFile, interleavedStereoPcm, MASTER_SAMPLE_RATE, MASTER_CHANNELS) { p ->
                    onProgress(0.45f + p * 0.43f, "Encoding AAC (${(p * 100).roundToInt()}%)...")
                }
                onProgress(0.90f, "Publishing M4A to Music/SaMuDub...")
            }

            val savedUri = publishToMediaStore(
                context = context,
                sourceFile = tempOutFile,
                fileName = finalFileName,
                mimeType = settings.format.mimeType,
                isVideo = false
            )
            onProgress(1.0f, "Export complete!")
            val totalFrames = interleavedStereoPcm.size / MASTER_CHANNELS
            val durationMs = ((totalFrames.toLong() * 1000L) / MASTER_SAMPLE_RATE).coerceAtLeast(500L)
            return@withContext ExportResult(
                outputUriString = savedUri.toString(),
                fileName = finalFileName,
                displayLocation = "Music/SaMuDub/$finalFileName",
                format = settings.format,
                resolutionLabel = "48kHz Stereo Studio Audio",
                fps = 0,
                fileSizeBytes = tempOutFile.length(),
                durationMs = durationMs,
                localCachePath = tempOutFile.absolutePath
            )
        } else {
            val (outWidth, outHeight) = computeAlignedDimensions(
                canvasRatio = project.resolvedCanvasAspectRatio(),
                targetHeight = settings.resolutionHeight
            )
            val targetFps = settings.fps.coerceIn(24, 120)

            onProgress(0.30f, "Encoding H.264 + 48kHz Stereo AAC (${outWidth}x${outHeight})...")

            val primaryVideoUri = project.effectiveVideoClips().firstOrNull { !it.uriString.isNullOrBlank() }?.uriString
                ?: project.mediaUri

            if (!primaryVideoUri.isNullOrBlank()) {
                transcodeGalleryVideoWithAudio(
                    context = context,
                    sourceUri = Uri.parse(primaryVideoUri),
                    project = project,
                    state = state,
                    interleavedPcm = interleavedStereoPcm,
                    outFile = tempOutFile,
                    outWidth = outWidth,
                    outHeight = outHeight,
                    targetFps = targetFps,
                    onProgress = { p ->
                        onProgress(
                            0.30f + p * 0.60f,
                            "Hardware encoding MP4 (${(p * 100).roundToInt()}%)..."
                        )
                    }
                )
            } else {
                renderStudioStageToMp4(
                    project = project,
                    state = state,
                    interleavedPcm = interleavedStereoPcm,
                    outFile = tempOutFile,
                    outWidth = outWidth,
                    outHeight = outHeight,
                    targetFps = targetFps,
                    onProgress = { p ->
                        onProgress(
                            0.30f + p * 0.60f,
                            "Rendering studio master (${(p * 100).roundToInt()}%)..."
                        )
                    }
                )
            }

            onProgress(0.93f, "Saving MP4 to Gallery (Movies/SaMuDub)...")
            val savedUri = publishToMediaStore(
                context = context,
                sourceFile = tempOutFile,
                fileName = finalFileName,
                mimeType = "video/mp4",
                isVideo = true
            )
            onProgress(1.0f, "Export complete!")

            val resLabel = if (settings.resolutionHeight >= 1440) "2K (1440p)" else "${settings.resolutionHeight}p"
            val totalDurMs = (project.effectiveTotalDurationMs() / state.playbackSpeed).toLong().coerceAtLeast(500L)

            return@withContext ExportResult(
                outputUriString = savedUri.toString(),
                fileName = finalFileName,
                displayLocation = "Movies/SaMuDub/$finalFileName",
                format = settings.format,
                resolutionLabel = "$resLabel (${outWidth}x${outHeight})",
                fps = targetFps,
                fileSizeBytes = tempOutFile.length(),
                durationMs = totalDurMs,
                localCachePath = tempOutFile.absolutePath
            )
        }
    }

    data class InternalBakeResult(
        val filePath: String,
        val width: Int,
        val height: Int,
        val fps: Int,
        val durationMs: Long,
        val galleryUriString: String? = null
    )

    suspend fun bakeProjectToInternalMp4(
        context: Context,
        project: StudioProject,
        settings: ExportSettings = ExportSettings(ExportFormat.MP4_VIDEO, 1080, 60),
        saveToGallery: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): InternalBakeResult = withContext(Dispatchers.IO) {
        val state = project.editState
        val safeBaseName = project.title
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .trim('_')
            .ifBlank { "NeuraDub_Precomp" }
        val timestamp = System.currentTimeMillis()
        val finalFileName = "baked_${safeBaseName}_${timestamp}.mp4"

        val bakeDir = File(context.filesDir, "baked_precomps").apply { mkdirs() }
        val outFile = File(bakeDir, finalFileName)
        if (outFile.exists()) outFile.delete()

        onProgress(0.05f, "Mixing pre-comp audio (48kHz)...")
        currentCoroutineContext().ensureActive()

        val interleavedStereoPcm = buildMixedStereo48kPcm(
            context = context,
            project = project,
            state = state,
            onSubProgress = { p -> onProgress(0.05f + p * 0.22f, "Mixing audio (${(p * 100).roundToInt()}%)...") }
        )
        currentCoroutineContext().ensureActive()

        val (outWidth, outHeight) = computeAlignedDimensions(
            canvasRatio = project.resolvedCanvasAspectRatio(),
            targetHeight = settings.resolutionHeight.coerceIn(480, 2160)
        )
        val targetFps = settings.fps.coerceIn(24, 120)

        val primaryVideoUri = project.effectiveVideoClips().firstOrNull { !it.uriString.isNullOrBlank() }?.uriString
            ?: project.mediaUri

        if (!primaryVideoUri.isNullOrBlank()) {
            transcodeGalleryVideoWithAudio(
                context = context,
                sourceUri = Uri.parse(primaryVideoUri),
                project = project,
                state = state,
                interleavedPcm = interleavedStereoPcm,
                outFile = outFile,
                outWidth = outWidth,
                outHeight = outHeight,
                targetFps = targetFps,
                onProgress = { p ->
                    onProgress(0.28f + p * 0.64f, "Baking pre-comp MP4 (${(p * 100).roundToInt()}%)...")
                }
            )
        } else {
            renderStudioStageToMp4(
                project = project,
                state = state,
                interleavedPcm = interleavedStereoPcm,
                outFile = outFile,
                outWidth = outWidth,
                outHeight = outHeight,
                targetFps = targetFps,
                onProgress = { p ->
                    onProgress(0.28f + p * 0.64f, "Baking studio stage (${(p * 100).roundToInt()}%)...")
                }
            )
        }

        if (!outFile.exists() || outFile.length() <= 0L) {
            throw IllegalStateException("Baked pre-comp MP4 was empty or not written.")
        }

        var probedW = outWidth
        var probedH = outHeight
        var probedDurMs = (project.effectiveTotalDurationMs() / state.playbackSpeed.coerceAtLeast(0.1f))
            .toLong().coerceAtLeast(500L)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(outFile.absolutePath)
            val rw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val rh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (rw != null && rh != null && rw > 0 && rh > 0) {
                if (rot == 90 || rot == 270) {
                    probedW = rh
                    probedH = rw
                } else {
                    probedW = rw
                    probedH = rh
                }
            }
            if (dur != null && dur >= 100L) {
                probedDurMs = dur
            }
        } catch (_: Exception) {
            // Keep computed dimensions/duration as safe fallback
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }

        var galleryUriStr: String? = null
        if (saveToGallery) {
            onProgress(0.95f, "Publishing pre-comp to Gallery...")
            galleryUriStr = runCatching {
                publishToMediaStore(
                    context = context,
                    sourceFile = outFile,
                    fileName = finalFileName,
                    mimeType = "video/mp4",
                    isVideo = true
                ).toString()
            }.getOrNull()
        }

        onProgress(1.0f, "Pre-comp baked!")
        InternalBakeResult(
            filePath = outFile.absolutePath,
            width = probedW,
            height = probedH,
            fps = targetFps,
            durationMs = probedDurMs,
            galleryUriString = galleryUriStr
        )
    }

    fun extractMiniThumbnail(context: Context, result: ExportResult): Bitmap? {
        if (result.format.isAudioOutput) return null
        val retriever = MediaMetadataRetriever()
        return try {
            val cacheFile = result.localCachePath?.let { File(it) }
            if (cacheFile != null && cacheFile.exists() && cacheFile.length() > 0L) {
                retriever.setDataSource(cacheFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(result.outputUriString))
            }
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Master 48,000 Hz Stereo Float32 Mixing Pipeline:
     * - Properly handles both ENCODING_PCM_16BIT and ENCODING_PCM_FLOAT from MediaCodec
     * - Linearly resamples any source sample rate (44.1k, 48k, 22.05k) to 48kHz stereo
     * - Applies non-destructive clip trims, per-clip gains, smart auto-ducking & tanh limiter
     */
    data class ExportVideoAudioPlacement(
        val clipIndex: Int,
        val clipId: String,
        val startMs: Long,
        val durationMs: Long,
        val startFrame: Int,
        val durationFrames: Int,
        val hasBuiltInAudio: Boolean
    )

    /**
     * Pure-Kotlin timeline audio placement solver for video/photo/screenshot clips.
     * Guarantees silent gaps for Screenshot/Photo clips while keeping Part 1 and Part 2 audio locked to their exact timestamps.
     */
    fun computeExportVideoAudioPlacements(
        clips: List<VideoClipItem>,
        sampleRate: Int = MASTER_SAMPLE_RATE
    ): List<ExportVideoAudioPlacement> {
        val out = ArrayList<ExportVideoAudioPlacement>(clips.size)
        var cursorMs = 0L
        for (i in clips.indices) {
            val c = clips[i]
            val visMs = c.visibleDurationMs().coerceAtLeast(1L)
            val startFrame = ((cursorMs / 1000.0) * sampleRate).toInt().coerceAtLeast(0)
            val durFrames = ((visMs / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
            val hasAudio = !c.isPhoto && !c.isAudioExtracted && !c.isMuted && c.volume > 0.001f
            out += ExportVideoAudioPlacement(
                clipIndex = i,
                clipId = c.id,
                startMs = cursorMs,
                durationMs = visMs,
                startFrame = startFrame,
                durationFrames = durFrames,
                hasBuiltInAudio = hasAudio
            )
            cursorMs += visMs
        }
        return out
    }

    private suspend fun buildMixedStereo48kPcm(
        context: Context,
        project: StudioProject,
        state: EditSnapshot,
        onSubProgress: (Float) -> Unit
    ): ShortArray {
        val totalDurationSec = (project.effectiveTotalDurationMs() / 1000f).coerceIn(0.5f, 3600f)
        val targetFrames = (totalDurationSec * MASTER_SAMPLE_RATE).toInt().coerceAtLeast(MASTER_SAMPLE_RATE / 2)

        // 1. Original video clips placed at exact timeline cursorMs (1:1 with MasterAudioMixerEngine!).
        // Photo & Screenshot clips occupy silent gap frames so Part 2 audio NEVER shifts onto Screenshot frames!
        val videoClips = project.effectiveVideoClips()
        val activeRamps = state.activeEffectsPlan?.speedRamps.orEmpty()
        val placements = computeExportVideoAudioPlacements(videoClips, MASTER_SAMPLE_RATE)
        val totalTimelineVideoFrames = placements.maxOfOrNull { it.startFrame + it.durationFrames } ?: targetFrames
        val baseStereoFloat = FloatArray(max(targetFrames, totalTimelineVideoFrames) * MASTER_CHANNELS)
        var hasAnyBaseAudio = false

        placements.forEachIndexed { idx, pl ->
            val clip = videoClips[pl.clipIndex]
            if (pl.hasBuiltInAudio) {
                val segStereoFloat = StudioDspEngine.getOrRenderVideoClipAudio48kStereo(
                    context = context,
                    clip = clip,
                    globalSpeed = state.playbackSpeed,
                    speedRamps = activeRamps,
                    clipStartGlobalMs = pl.startMs
                )
                if (segStereoFloat != null && segStereoFloat.isNotEmpty()) {
                    val clipGain = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 4f)
                    val segFrames = segStereoFloat.size / MASTER_CHANNELS
                    val copyFrames = min(segFrames, pl.durationFrames)
                    for (f in 0 until copyFrames) {
                        val dstBase = (pl.startFrame + f) * MASTER_CHANNELS
                        val srcBase = f * MASTER_CHANNELS
                        if (dstBase + 1 < baseStereoFloat.size) {
                            baseStereoFloat[dstBase] += segStereoFloat[srcBase] * clipGain
                            baseStereoFloat[dstBase + 1] += segStereoFloat[srcBase + 1] * clipGain
                        }
                    }
                    hasAnyBaseAudio = true
                }
            }
            onSubProgress(0.50f * ((idx + 1).toFloat() / max(1, placements.size)))
        }
        val finalBaseStereoFloat: FloatArray? = if (hasAnyBaseAudio) baseStereoFloat else null
        onSubProgress(0.55f)

        // 2. All Music & Recorded Dub clips rendered through the EXACT SAME StudioDspEngine.buildClipGraph() & Cache
        var maxEndFrame = max(targetFrames, (finalBaseStereoFloat?.size ?: 0) / MASTER_CHANNELS)
        val renderedClips = mutableListOf<Triple<Int, Float, FloatArray>>()

        state.audioClips.forEachIndexed { idx, ac ->
            val offsetStartMs = (ac.startMs + state.micLatencyOffsetMs).coerceAtLeast(0L)
            val startFrame = ((offsetStartMs / 1000.0) * MASTER_SAMPLE_RATE).toInt().coerceAtLeast(0)
            val stereoFloat = StudioDspEngine.getOrRenderAudioClip48kStereo(
                context = context,
                clip = ac,
                globalSnapshot = state
            )
            if (stereoFloat != null && stereoFloat.isNotEmpty()) {
                val effGain = if (ac.isMuted) 0f else ac.volume.coerceIn(0f, 4f)
                renderedClips.add(Triple(startFrame, effGain, stereoFloat))
                val clipFrames = stereoFloat.size / MASTER_CHANNELS
                maxEndFrame = max(maxEndFrame, startFrame + clipFrames)
            }
            onSubProgress(0.55f + 0.30f * ((idx + 1).toFloat() / max(1, state.audioClips.size)))
        }

        // Mix audio from video PIP clips into final MP4 export (1:1 with preview: 0.1x..4x, reverse, speed curves!)
        for (pClip in state.pipClips) {
            if (pClip.isPhoto || pClip.uriString.isBlank() || pClip.volume <= 0.001f) continue
            val srcDur = pClip.sourceDurationMs.coerceAtLeast(500L)
            val pipTrim = computePipExportAudioTrim(pClip)
            val syntheticPipVideo = VideoClipItem(
                id = "pip_audio_${pClip.id}",
                uriString = pClip.uriString,
                label = pClip.label,
                durationMs = srcDur,
                trimStartRatio = pipTrim.trimStartRatio,
                trimEndRatio = pipTrim.trimEndRatio,
                speed = pipTrim.effSpeed,
                isReversed = pClip.isReversed,
                volume = pClip.volume.coerceIn(0f, 2f)
            )
            val pipAudio = StudioDspEngine.getOrRenderVideoClipAudio48kStereo(
                context = context,
                clip = syntheticPipVideo,
                globalSpeed = 1.0f
            )
            if (pipAudio != null && pipAudio.isNotEmpty()) {
                val startFrame = ((pClip.startTimeMs / 1000.0) * MASTER_SAMPLE_RATE).toInt().coerceAtLeast(0)
                renderedClips.add(Triple(startFrame, pClip.volume.coerceIn(0f, 2f), pipAudio))
                maxEndFrame = max(maxEndFrame, startFrame + (pipAudio.size / MASTER_CHANNELS))
            }
        }

        val voiceMixStereo = FloatArray(maxEndFrame * MASTER_CHANNELS)
        for ((startFrame, gain, buf) in renderedClips) {
            val clipFrames = buf.size / MASTER_CHANNELS
            for (f in 0 until clipFrames) {
                val dstBase = (startFrame + f) * MASTER_CHANNELS
                val srcBase = f * MASTER_CHANNELS
                if (dstBase + 1 < voiceMixStereo.size) {
                    voiceMixStereo[dstBase] += buf[srcBase] * gain
                    voiceMixStereo[dstBase + 1] += buf[srcBase + 1] * gain
                }
            }
        }
        onSubProgress(0.85f)

        // 3. Final Headroom Mix + Smart Auto-Ducking + Soft Limiter -> Interleaved 16-bit Stereo PCM
        val interleavedOut = ShortArray(maxEndFrame * MASTER_CHANNELS)
        val baseSuppression = (state.vocalSuppression * 0.65f).coerceIn(0f, 0.90f)
        val duckStrength = state.autoDucking.coerceIn(0f, 1f)
        var voiceEnv = 0f
        val automations = state.activeEffectsPlan?.audioAutomations ?: emptyList()
        val autoFilter = com.neurasamu.build.neura_dub.audio.AudioAutomationProcessor.FilterState()
        var autoEval = com.neurasamu.build.neura_dub.audio.AudioAutomationProcessor.EvalPoint()

        for (f in 0 until maxEndFrame) {
            val idxL = f * 2
            val idxR = idxL + 1
            val vL = voiceMixStereo[idxL]
            val vR = voiceMixStereo[idxR]
            val absNorm = max(abs(vL), abs(vR))

            voiceEnv = if (absNorm > voiceEnv) {
                voiceEnv + 0.015f * (absNorm - voiceEnv)
            } else {
                voiceEnv + 0.0004f * (absNorm - voiceEnv)
            }

            val speechActivity = ((voiceEnv - 0.018f) * 9f).coerceIn(0f, 1f)
            val dynamicDuck = speechActivity * duckStrength * 0.85f
            val bgGain = ((1f - baseSuppression) * (1f - dynamicDuck)).coerceIn(0.04f, 1f)

            val bgL = if (finalBaseStereoFloat != null && idxL < finalBaseStereoFloat.size) finalBaseStereoFloat[idxL] * bgGain else 0f
            val bgR = if (finalBaseStereoFloat != null && idxR < finalBaseStereoFloat.size) finalBaseStereoFloat[idxR] * bgGain else 0f

            var mixL = bgL + vL
            var mixR = bgR + vR
            if (automations.isNotEmpty()) {
                if ((f and 63) == 0) {
                    val tMs = (f.toLong() * 1000L) / MASTER_SAMPLE_RATE.toLong()
                    autoEval = com.neurasamu.build.neura_dub.audio.AudioAutomationProcessor.evaluateAt(automations, tMs)
                }
                com.neurasamu.build.neura_dub.audio.AudioAutomationProcessor.processStereoSample(
                    inL = mixL,
                    inR = mixR,
                    eval = autoEval,
                    sampleRate = MASTER_SAMPLE_RATE,
                    state = autoFilter
                )
                mixL = autoFilter.outL
                mixR = autoFilter.outR
            }

            val outL = tanh(mixL * 0.92f).coerceIn(-0.99f, 0.99f)
            val outR = tanh(mixR * 0.92f).coerceIn(-0.99f, 0.99f)

            interleavedOut[idxL] = (outL * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
            interleavedOut[idxR] = (outR * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        onSubProgress(1.0f)
        return interleavedOut
    }

    private fun decodeUriAudioToStereo48kFloat(
        context: Context,
        uri: Uri,
        trimStartRatio: Float,
        trimEndRatio: Float,
        totalDurationMs: Long,
        playbackSpeed: Float,
        onProgress: (Float) -> Unit
    ): FloatArray? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            var srcSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                MASTER_SAMPLE_RATE
            }
            var srcChannels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            val startUs = (trimStartRatio * totalDurationMs * 1000L).toLong().coerceAtLeast(0L)
            val endUs = (trimEndRatio * totalDurationMs * 1000L).toLong().coerceAtLeast(startUs + 100_000L)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(trackFormat, null, null, 0)
            decoder.start()

            val pcmOut = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var safetyCycles = 0

            while (!outputDone && safetyCycles < 30_000) {
                safetyCycles++
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val sampleTime = extractor.sampleTime
                            if (sampleSize < 0 || sampleTime > endUs) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                                extractor.advance()
                                val span = max(1L, endUs - startUs)
                                onProgress(((sampleTime - startUs).toFloat() / span.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                } else if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 && bufferInfo.presentationTimeUs >= startUs) {
                        val chunk = ByteArray(bufferInfo.size)
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        outBuf.get(chunk)
                        pcmOut.write(chunk)
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            val rawBytes = pcmOut.toByteArray()
            if (rawBytes.size < 8) return null

            val isFloatPcm = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT)
            val bytesPerSample = if (isFloatPcm) 4 else 2
            val totalFrames = rawBytes.size / (bytesPerSample * srcChannels)
            if (totalFrames <= 1) return null

            val srcLeft = FloatArray(totalFrames)
            val srcRight = FloatArray(totalFrames)

            if (isFloatPcm) {
                val fb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                for (f in 0 until totalFrames) {
                    val base = f * srcChannels
                    val l = fb.get(base).coerceIn(-1f, 1f)
                    val r = if (srcChannels > 1) fb.get(base + 1).coerceIn(-1f, 1f) else l
                    srcLeft[f] = l
                    srcRight[f] = r
                }
            } else {
                for (f in 0 until totalFrames) {
                    val baseL = (f * srcChannels) * 2
                    val loL = rawBytes[baseL].toInt() and 0xFF
                    val hiL = rawBytes[baseL + 1].toInt()
                    val l = (((hiL shl 8) or loL).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)

                    val r = if (srcChannels > 1) {
                        val baseR = baseL + 2
                        val loR = rawBytes[baseR].toInt() and 0xFF
                        val hiR = rawBytes[baseR + 1].toInt()
                        (((hiR shl 8) or loR).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
                    } else {
                        l
                    }
                    srcLeft[f] = l
                    srcRight[f] = r
                }
            }

            // Linearly resample to 48,000 Hz Stereo
            val effectiveRate = srcSampleRate * playbackSpeed.coerceIn(0.1f, 4.0f)
            val step = effectiveRate / MASTER_SAMPLE_RATE.toFloat()
            val outFrames = (totalFrames / step).toInt().coerceAtLeast(1)
            val stereo48k = FloatArray(outFrames * MASTER_CHANNELS)

            for (i in 0 until outFrames) {
                val exactPos = i * step
                val idx0 = exactPos.toInt().coerceIn(0, totalFrames - 1)
                val idx1 = (idx0 + 1).coerceIn(0, totalFrames - 1)
                val frac = exactPos - idx0
                stereo48k[i * 2] = srcLeft[idx0] + frac * (srcLeft[idx1] - srcLeft[idx0])
                stereo48k[i * 2 + 1] = srcRight[idx0] + frac * (srcRight[idx1] - srcRight[idx0])
            }
            return stereo48k
        } finally {
            try {
                decoder?.stop()
            } catch (_: Exception) {
            }
            try {
                decoder?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun readWavFileToStereo48kFloat(
        wavFile: File,
        trimStartRatio: Float,
        trimEndRatio: Float
    ): FloatArray? {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return null
        val srcSampleRate = ((bytes[24].toInt() and 0xFF) or
            ((bytes[25].toInt() and 0xFF) shl 8) or
            ((bytes[26].toInt() and 0xFF) shl 16) or
            ((bytes[27].toInt() and 0xFF) shl 24)).takeIf { it in 8000..96000 } ?: 44100
        val srcChannels = ((bytes[22].toInt() and 0xFF) or ((bytes[23].toInt() and 0xFF) shl 8))
            .coerceIn(1, 2)

        val totalFrames = (bytes.size - 44) / (2 * srcChannels)
        if (totalFrames <= 1) return null

        val startFrame = (trimStartRatio.coerceIn(0f, 0.99f) * totalFrames).toInt()
        val endFrame = (trimEndRatio.coerceIn(0.01f, 1f) * totalFrames).toInt().coerceAtLeast(startFrame + 1)
        val spanFrames = endFrame - startFrame

        val srcMonoOrL = FloatArray(spanFrames)
        val srcR = FloatArray(spanFrames)
        for (i in 0 until spanFrames) {
            val f = startFrame + i
            val base = 44 + f * 2 * srcChannels
            val lo = bytes[base].toInt() and 0xFF
            val hi = bytes[base + 1].toInt()
            val l = (((hi shl 8) or lo).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
            val r = if (srcChannels > 1 && base + 3 < bytes.size) {
                val loR = bytes[base + 2].toInt() and 0xFF
                val hiR = bytes[base + 3].toInt()
                (((hiR shl 8) or loR).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
            } else {
                l
            }
            srcMonoOrL[i] = l
            srcR[i] = r
        }

        val step = srcSampleRate.toFloat() / MASTER_SAMPLE_RATE.toFloat()
        val outFrames = (spanFrames / step).toInt().coerceAtLeast(1)
        val stereo48k = FloatArray(outFrames * MASTER_CHANNELS)
        for (i in 0 until outFrames) {
            val exactPos = i * step
            val idx0 = exactPos.toInt().coerceIn(0, spanFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, spanFrames - 1)
            val frac = exactPos - idx0
            stereo48k[i * 2] = srcMonoOrL[idx0] + frac * (srcMonoOrL[idx1] - srcMonoOrL[idx0])
            stereo48k[i * 2 + 1] = srcR[idx0] + frac * (srcR[idx1] - srcR[idx0])
        }
        return stereo48k
    }

    private fun writeStereoPcmToWavFile(
        outFile: File,
        interleavedPcm: ShortArray,
        sampleRate: Int,
        channels: Int
    ) {
        val audioByteLen = interleavedPcm.size * 2L
        val totalDataLen = audioByteLen + 36L
        val blockAlign = channels * 2
        val byteRate = sampleRate.toLong() * blockAlign
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[20] = 1
        header[22] = (channels and 0xff).toByte()
        header[23] = ((channels shr 8) and 0xff).toByte()
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (blockAlign and 0xff).toByte()
        header[33] = ((blockAlign shr 8) and 0xff).toByte()
        header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (audioByteLen and 0xff).toByte()
        header[41] = ((audioByteLen shr 8) and 0xff).toByte()
        header[42] = ((audioByteLen shr 16) and 0xff).toByte()
        header[43] = ((audioByteLen shr 24) and 0xff).toByte()

        val pcmBytes = ByteArray(interleavedPcm.size * 2)
        for (i in interleavedPcm.indices) {
            val s = interleavedPcm[i].toInt()
            pcmBytes[i * 2] = (s and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
            fos.flush()
        }
    }

    private fun encodeStereoPcmToAacM4a(
        outFile: File,
        interleavedPcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        onProgress: (Float) -> Unit
    ) {
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var encoder: MediaCodec? = null
        var muxerStarted = false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var audioTrackIndex = -1
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false
            val chunkSamples = 2048

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val framePos = sampleCursor / channels
                            val ptsUs = (framePos.toLong() * 1_000_000L) / sampleRate
                            if (sampleCursor >= interleavedPcm.size) {
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val count = min(chunkSamples, interleavedPcm.size - sampleCursor)
                                for (i in 0 until count) {
                                    val s = interleavedPcm[sampleCursor + i].toInt()
                                    inBuf.put((s and 0xFF).toByte())
                                    inBuf.put(((s shr 8) and 0xFF).toByte())
                                }
                                sampleCursor += count
                                encoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                                onProgress((sampleCursor.toFloat() / max(1, interleavedPcm.size)).coerceIn(0f, 1f))
                            }
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        audioTrackIndex = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                } else if (outIdx >= 0) {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        if (muxerStarted && audioTrackIndex >= 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(audioTrackIndex, outBuf, bufferInfo)
                        }
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        } finally {
            try {
                encoder?.stop()
            } catch (_: Exception) {
            }
            try {
                encoder?.release()
            } catch (_: Exception) {
            }
            if (muxerStarted) {
                try {
                    muxer.stop()
                } catch (_: Exception) {
                }
            }
            try {
                muxer.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun transcodeGalleryVideoWithAudio(
        context: Context,
        sourceUri: Uri,
        project: StudioProject,
        state: EditSnapshot,
        interleavedPcm: ShortArray,
        outFile: File,
        outWidth: Int,
        outHeight: Int,
        targetFps: Int,
        onProgress: (Float) -> Unit
    ) {
        val rawClips = project.effectiveVideoClips().ifEmpty {
            listOf(
                com.neurasamu.build.neura_dub.model.VideoClipItem(
                    id = "fallback_clip",
                    uriString = sourceUri.toString(),
                    label = project.title,
                    durationMs = project.durationMs.coerceAtLeast(1000L)
                )
            )
        }
        val mergedPlan = EffectsMotionEngine.mergeClipTransitions(state.activeEffectsPlan, rawClips)
        val exportState = if (mergedPlan != null) state.copy(activeEffectsPlan = mergedPlan) else state
        val totalTimelineUs = rawClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(500L) * 1000L

        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var eglHelper: EglInputSurfaceHelper? = null
        var decoderOutputSurface: Surface? = null
        var surfaceTexture: SurfaceTexture? = null
        var oesRenderer: OesVideoGlRenderer? = null
        var opticalFlow: OpticalFlowGlPipeline? = null
        var stCallbackThread: HandlerThread? = null

        try {
            val bitrate = computeSmartVideoBitrate(outWidth, outHeight, targetFps)
            // I-frame interval 2s frees ~18% more bitrate budget for razor-sharp P-frames at compact file size!
            val baseVideoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                }
            }
            val avcLevel = when {
                outWidth * outHeight > 1920 * 1080 || (outWidth * outHeight >= 1920 * 1080 && targetFps > 60) ->
                    MediaCodecInfo.CodecProfileLevel.AVCLevel51
                outWidth * outHeight >= 1920 * 1080 || (outWidth * outHeight >= 1280 * 720 && targetFps > 60) ->
                    MediaCodecInfo.CodecProfileLevel.AVCLevel42
                outWidth * outHeight >= 1280 * 720 ->
                    MediaCodecInfo.CodecProfileLevel.AVCLevel4
                else ->
                    MediaCodecInfo.CodecProfileLevel.AVCLevel31
            }
            val highProfileFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                }
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                setInteger(MediaFormat.KEY_LEVEL, avcLevel)
            }

            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            try {
                videoEncoder.configure(highProfileFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            } catch (_: Exception) {
                videoEncoder.reset()
                videoEncoder.configure(baseVideoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val encoderInputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            val firstSrcRatio = rawClips.firstOrNull()?.nativeAspectRatio() ?: (16f / 9f)
            eglHelper = EglInputSurfaceHelper(encoderInputSurface, outWidth, outHeight)
            eglHelper.makeCurrent()
            val renderer = OesVideoGlRenderer(context, exportState, outWidth, outHeight, firstSrcRatio)
            oesRenderer = renderer
            val needsOpticalFlow = exportState.smoothSlowMoEnabled ||
                (exportState.activeEffectsPlan?.smoothSlowMo == true) ||
                rawClips.any { it.smoothSlowMo } ||
                (exportState.activeEffectsPlan?.speedRamps?.any { it.speed < 0.95f } == true)
            if (needsOpticalFlow) {
                opticalFlow = OpticalFlowGlPipeline(outWidth, outHeight)
            }
            val st = SurfaceTexture(renderer.textureId)
            surfaceTexture = st

            stCallbackThread = HandlerThread("SaMuDubExportSt").apply { start() }
            val stHandler = Handler(stCallbackThread!!.looper)
            val frameLock = ReentrantLock()
            val frameCondition = frameLock.newCondition()
            var frameAvailable = false
            st.setOnFrameAvailableListener({
                frameLock.withLock {
                    frameAvailable = true
                    frameCondition.signalAll()
                }
            }, stHandler)
            decoderOutputSurface = Surface(st)

            val outAudioFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                MASTER_SAMPLE_RATE,
                MASTER_CHANNELS
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(outAudioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            var pendingVideoFormat: MediaFormat? = null
            var pendingAudioFormat: MediaFormat? = null

            val vidEncInfo = MediaCodec.BufferInfo()
            val audEncInfo = MediaCodec.BufferInfo()
            var vidEncDone = false
            var audInputDone = false
            var audEncDone = false
            var audioSampleCursor = 0
            var lastVideoPtsUs = -1L
            var clipBasePtsUs = 0L
            val minFrameStepUs = (1_000_000L / targetFps).coerceAtLeast(4_000L)
            val photoFlipMatrix = floatArrayOf(
                1f, 0f, 0f, 0f,
                0f, -1f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0f, 1f, 0f, 1f
            )

            fun pumpEncodersAndAudio(nonBlocking: Boolean) {
                val timeout = if (nonBlocking) 0L else TIMEOUT_US
                val vEnc = videoEncoder ?: return
                val aEnc = audioEncoder ?: return
                val mx = muxer ?: return

                if (!audInputDone) {
                    var feeds = 0
                    while (!audInputDone && feeds < 16) {
                        feeds++
                        val inIdx = aEnc.dequeueInputBuffer(0L)
                        if (inIdx < 0) break
                        val inBuf = aEnc.getInputBuffer(inIdx) ?: break
                        inBuf.clear()
                        val framePos = audioSampleCursor / MASTER_CHANNELS
                        val ptsUs = (framePos.toLong() * 1_000_000L) / MASTER_SAMPLE_RATE
                        if (audioSampleCursor >= interleavedPcm.size) {
                            aEnc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            audInputDone = true
                        } else {
                            val count = min(2048, interleavedPcm.size - audioSampleCursor)
                            for (i in 0 until count) {
                                val s = interleavedPcm[audioSampleCursor + i].toInt()
                                inBuf.put((s and 0xFF).toByte())
                                inBuf.put(((s shr 8) and 0xFF).toByte())
                            }
                            audioSampleCursor += count
                            aEnc.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                        }
                    }
                }

                if (!vidEncDone) {
                    var drains = 0
                    while (!vidEncDone && drains < 24) {
                        drains++
                        val vIdx = vEnc.dequeueOutputBuffer(vidEncInfo, if (drains == 1) timeout else 0L)
                        if (vIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            pendingVideoFormat = vEnc.outputFormat
                            if (!muxerStarted && pendingVideoFormat != null && pendingAudioFormat != null) {
                                muxVideoTrack = mx.addTrack(pendingVideoFormat!!)
                                muxAudioTrack = mx.addTrack(pendingAudioFormat!!)
                                mx.start()
                                muxerStarted = true
                            }
                        } else if (vIdx >= 0) {
                            val outBuf = vEnc.getOutputBuffer(vIdx)
                            if (outBuf != null && vidEncInfo.size > 0 && (vidEncInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                if (muxerStarted && muxVideoTrack >= 0) {
                                    outBuf.position(vidEncInfo.offset)
                                    outBuf.limit(vidEncInfo.offset + vidEncInfo.size)
                                    mx.writeSampleData(muxVideoTrack, outBuf, vidEncInfo)
                                }
                            }
                            vEnc.releaseOutputBuffer(vIdx, false)
                            if ((vidEncInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                vidEncDone = true
                            }
                        } else {
                            break
                        }
                    }
                }

                if (!audEncDone) {
                    var drains = 0
                    while (!audEncDone && drains < 24) {
                        drains++
                        val aIdx = aEnc.dequeueOutputBuffer(audEncInfo, if (drains == 1) timeout else 0L)
                        if (aIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            pendingAudioFormat = aEnc.outputFormat
                            if (!muxerStarted && pendingVideoFormat != null && pendingAudioFormat != null) {
                                muxVideoTrack = mx.addTrack(pendingVideoFormat!!)
                                muxAudioTrack = mx.addTrack(pendingAudioFormat!!)
                                mx.start()
                                muxerStarted = true
                            }
                        } else if (aIdx >= 0) {
                            val outBuf = aEnc.getOutputBuffer(aIdx)
                            if (outBuf != null && audEncInfo.size > 0 && (audEncInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                if (muxerStarted && muxAudioTrack >= 0) {
                                    outBuf.position(audEncInfo.offset)
                                    outBuf.limit(audEncInfo.offset + audEncInfo.size)
                                    mx.writeSampleData(muxAudioTrack, outBuf, audEncInfo)
                                }
                            }
                            aEnc.releaseOutputBuffer(aIdx, false)
                            if ((audEncInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                audEncDone = true
                            }
                        } else {
                            break
                        }
                    }
                }
            }

            // Pre-open sequential hardware decoders for any video PIP clips (10x-30x faster export!)
            if (exportState.pipClips.any { !it.isPhoto }) {
                PipLayerRenderer.beginExportSession(context, exportState.pipClips)
            }

            // Render every clip sequentially (Videos + Photos) into continuous H.264 stream
            for (clip in rawClips) {
                val clipVisDurMs = clip.visibleDurationMs().coerceAtLeast(100L)
                val clipVisDurUs = clipVisDurMs * 1000L
                val clipUriStr = clip.uriString ?: sourceUri.toString()

                if (clip.isPhoto) {
                    val photoBmp = try {
                        val localPhoto = if (clipUriStr.startsWith("file://")) {
                            File(Uri.parse(clipUriStr).path ?: clipUriStr)
                        } else {
                            File(clipUriStr)
                        }
                        val rawBmp = if (localPhoto.exists() && localPhoto.isFile) {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(localPhoto.absolutePath, bounds)
                            val longest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                            val targetMax = max(outWidth, outHeight).coerceAtLeast(1080)
                            val opts = BitmapFactory.Options().apply { inSampleSize = (longest / targetMax).coerceAtLeast(1) }
                            BitmapFactory.decodeFile(localPhoto.absolutePath, opts)
                        } else {
                            val uri = Uri.parse(clipUriStr)
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, bounds)
                            }
                            val longest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                            val targetMax = max(outWidth, outHeight).coerceAtLeast(1080)
                            val opts = BitmapFactory.Options().apply { inSampleSize = (longest / targetMax).coerceAtLeast(1) }
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it, null, opts)
                            }
                        }
                        if (rawBmp != null) {
                            val exifOri = try {
                                val exif = if (localPhoto.exists() && localPhoto.isFile) {
                                    android.media.ExifInterface(localPhoto.absolutePath)
                                } else {
                                    context.contentResolver.openInputStream(Uri.parse(clipUriStr))?.use {
                                        android.media.ExifInterface(it)
                                    }
                                }
                                exif?.getAttributeInt(
                                    android.media.ExifInterface.TAG_ORIENTATION,
                                    android.media.ExifInterface.ORIENTATION_NORMAL
                                ) ?: android.media.ExifInterface.ORIENTATION_NORMAL
                            } catch (_: Exception) {
                                android.media.ExifInterface.ORIENTATION_NORMAL
                            }
                            val deg = when (exifOri) {
                                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                else -> 0f
                            }
                            if (deg != 0f) {
                                val m = android.graphics.Matrix().apply { postRotate(deg) }
                                val rot = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true)
                                if (rot !== rawBmp) rawBmp.recycle()
                                rot
                            } else rawBmp
                        } else null
                    } catch (_: Exception) {
                        null
                    }

                    if (photoBmp != null) {
                        val photoRatio = (photoBmp.width.toFloat() / photoBmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 4.0f)
                        renderer.updateSourceAspectRatio(photoRatio, clip)
                        val frameCount = max(1L, ((clipVisDurMs * targetFps.toLong()) + 500L) / 1000L)
                        var f = 0L
                        while (f < frameCount) {
                            val localUs = (f * 1_000_000L) / targetFps.toLong()
                            val targetPtsUs = clipBasePtsUs + localUs
                            val finalPtsUs = if (lastVideoPtsUs < 0L) 0L else max(targetPtsUs, lastVideoPtsUs + 1_000L)
                            lastVideoPtsUs = finalPtsUs
                            renderer.drawFrame(photoFlipMatrix, finalPtsUs / 1000L, photoBmp)
                            eglHelper.setPresentationTime(finalPtsUs * 1000L)
                            eglHelper.swapBuffers()
                            pumpEncodersAndAudio(nonBlocking = true)
                            onProgress((finalPtsUs.toFloat() / totalTimelineUs.toFloat()).coerceIn(0f, 0.99f))
                            f++
                        }
                        if (!photoBmp.isRecycled) photoBmp.recycle()
                    }
                    clipBasePtsUs = max(clipBasePtsUs + clipVisDurUs, lastVideoPtsUs + minFrameStepUs)
                    continue
                }

                // Video Clip decode -> GL render -> Encoder
                renderer.updateSourceAspectRatio(clip.nativeAspectRatio(), clip)
                val clipExtractor = MediaExtractor()
                var clipDecoder: MediaCodec? = null
                try {
                    val srcPath = clip.exportSourceString() ?: clipUriStr
                    val localFile = File(srcPath)
                    if (localFile.exists() && localFile.isFile) {
                        clipExtractor.setDataSource(localFile.absolutePath)
                    } else {
                        clipExtractor.setDataSource(context, Uri.parse(srcPath), null)
                    }

                    var videoTrackIdx = -1
                    var inVideoFormat: MediaFormat? = null
                    for (i in 0 until clipExtractor.trackCount) {
                        val fmt = clipExtractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("video/")) {
                            videoTrackIdx = i
                            inVideoFormat = fmt
                            break
                        }
                    }

                    if (videoTrackIdx >= 0 && inVideoFormat != null) {
                        clipExtractor.selectTrack(videoTrackIdx)
                        val clipTotalUs = (clip.durationMs * 1000L).coerceAtLeast(500_000L)
                        val startUs = (clip.trimStartRatio * clipTotalUs).toLong().coerceAtLeast(0L)
                        val endUs = (clip.trimEndRatio * clipTotalUs).toLong().coerceAtLeast(startUs + 100_000L)
                        if (startUs > 0L) {
                            clipExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        }

                        val inMime = inVideoFormat.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
                        clipDecoder = MediaCodec.createDecoderByType(inMime)
                        clipDecoder.configure(inVideoFormat, decoderOutputSurface, null, 0)
                        clipDecoder.start()

                        val decInfo = MediaCodec.BufferInfo()
                        var decInputDone = false
                        var decOutputDone = false
                        val clipSpeed = (clip.speed * exportState.playbackSpeed).coerceIn(0.1f, 10.0f)
                        val hasSpeedCurve = exportState.activeEffectsPlan?.speedRamps?.size ?: 0 >= 2
                        val clipOpticalFlowActive = opticalFlow != null && (clipSpeed < 0.95f || hasSpeedCurve) && (
                            clip.smoothSlowMo ||
                                exportState.smoothSlowMoEnabled ||
                                (exportState.activeEffectsPlan?.smoothSlowMo == true) ||
                                hasSpeedCurve
                            )
                        var prevSourcePtsUs = -1L
                        var accumCurveLocalUs = 0L
                        opticalFlow?.resetClip()
                        val identityMat = floatArrayOf(
                            1f, 0f, 0f, 0f,
                            0f, 1f, 0f, 0f,
                            0f, 0f, 1f, 0f,
                            0f, 0f, 0f, 1f
                        )
                        // TRUE MASTER-FPS COMPOSITOR ENGINE (24 / 30 / 60 / 120 FPS):
                        // Decouples Master Output Timeline Clock from Source Video Decoder Clock!
                        // - Source video preserves its authentic cadence (zero stretch on 24fps, zero artificial warp on 60/120fps)
                        // - ALL app effects, combo animations, keyframes, speed curves, text & PIP render at TRUE targetFps!
                        val clipTargetFrames = max(1L, ((clipVisDurMs * targetFps.toLong()) + 500L) / 1000L)
                        var clipOutFrameIdx = 0L
                        var prevScaledPtsUs = -1L
                        var hasHeldFrame = false
                        val heldStMatrix = FloatArray(16)
                        var heldStab = StabilizeFrameTransform.IDENTITY
                        var safetySpins = 0

                        fun nextMasterTickUs(): Long =
                            clipBasePtsUs + ((clipOutFrameIdx * 1_000_000L) / targetFps.toLong())

                        fun emitMasterTick(
                            mat: FloatArray,
                            extTexId: Int,
                            stabTf: StabilizeFrameTransform
                        ) {
                            val tickUs = nextMasterTickUs()
                            val safePtsUs = if (lastVideoPtsUs < 0L) 0L else max(tickUs, lastVideoPtsUs + 1_000L)
                            lastVideoPtsUs = safePtsUs
                            clipOutFrameIdx++
                            renderer.drawFrame(mat, safePtsUs / 1000L, null, external2dTexId = extTexId, stab = stabTf)
                            eglHelper.setPresentationTime(safePtsUs * 1000L)
                            eglHelper.swapBuffers()
                            pumpEncodersAndAudio(nonBlocking = true)
                            onProgress((safePtsUs.toFloat() / totalTimelineUs.toFloat()).coerceIn(0f, 0.99f))
                        }

                        while (!decOutputDone && safetySpins < 600_000) {
                            safetySpins++
                            if (!decInputDone) {
                                val inIdx = clipDecoder.dequeueInputBuffer(TIMEOUT_US)
                                if (inIdx >= 0) {
                                    val inBuf = clipDecoder.getInputBuffer(inIdx)
                                    if (inBuf != null) {
                                        val sz = clipExtractor.readSampleData(inBuf, 0)
                                        val pts = clipExtractor.sampleTime
                                        if (sz < 0 || pts > endUs) {
                                            clipDecoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                            decInputDone = true
                                        } else {
                                            clipDecoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                                            clipExtractor.advance()
                                        }
                                    }
                                }
                            }

                            val outIdx = clipDecoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                            if (outIdx >= 0) {
                                val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                                val shouldRender = decInfo.size > 0 && decInfo.presentationTimeUs >= startUs && clipOutFrameIdx < clipTargetFrames

                                if (shouldRender) {
                                    val rawSrcUs = (decInfo.presentationTimeUs - startUs).coerceAtLeast(0L)
                                    val curGlobalApproxMs = (clipBasePtsUs + accumCurveLocalUs) / 1000L
                                    val curveMul = if (hasSpeedCurve) {
                                        EffectsMotionEngine.evaluateSpeedCurveMultiplier(exportState.activeEffectsPlan, curGlobalApproxMs)
                                    } else 1.0f
                                    val effFrameSpeed = (clipSpeed * curveMul).coerceIn(0.15f, 10.0f)
                                    val localScaledUs = if (hasSpeedCurve) {
                                        if (prevSourcePtsUs >= 0L) {
                                            val deltaSrcUs = (rawSrcUs - prevSourcePtsUs).coerceIn(0L, 250_000L)
                                            accumCurveLocalUs += (deltaSrcUs / effFrameSpeed).toLong()
                                        }
                                        prevSourcePtsUs = rawSrcUs
                                        accumCurveLocalUs
                                    } else {
                                        (rawSrcUs / clipSpeed).toLong()
                                    }
                                    val targetPtsUs = clipBasePtsUs + localScaledUs
                                    val curStab = VideoStabilizerEngine.sampleTransformAt(clip, decInfo.presentationTimeUs / 1000L)

                                    if (clipOpticalFlowActive && opticalFlow != null) {
                                        frameLock.withLock { frameAvailable = false }
                                        clipDecoder.releaseOutputBuffer(outIdx, true)
                                        frameLock.withLock {
                                            var spins = 0
                                            while (!frameAvailable && spins < 5) {
                                                frameCondition.await(50L, TimeUnit.MILLISECONDS)
                                                spins++
                                            }
                                        }
                                        st.updateTexImage()
                                        st.getTransformMatrix(heldStMatrix)

                                        val flow = opticalFlow!!
                                        flow.pushDecodedOesFrame(renderer.textureId, heldStMatrix)
                                        if (prevScaledPtsUs >= 0L && flow.canInterpolate() && targetPtsUs > prevScaledPtsUs) {
                                            val spanUs = (targetPtsUs - prevScaledPtsUs).coerceAtLeast(1L)
                                            while (clipOutFrameIdx < clipTargetFrames && nextMasterTickUs() < targetPtsUs) {
                                                val alpha = ((nextMasterTickUs() - prevScaledPtsUs).toFloat() / spanUs.toFloat()).coerceIn(0.02f, 0.98f)
                                                val interpTex = flow.synthesizeFrame(alpha)
                                                emitMasterTick(identityMat, interpTex, curStab)
                                            }
                                        }
                                        while (clipOutFrameIdx < clipTargetFrames && nextMasterTickUs() <= targetPtsUs) {
                                            emitMasterTick(identityMat, flow.currentFrameTexId(), curStab)
                                        }
                                        prevScaledPtsUs = targetPtsUs
                                        heldStab = curStab
                                        hasHeldFrame = true
                                    } else {
                                        // Causal Sample-and-Hold on exact Master-FPS Grid:
                                        // Flush ALL Master-FPS ticks (24/30/60/120Hz) covered by the currently bound OES frame BEFORE updating it!
                                        if (hasHeldFrame) {
                                            while (clipOutFrameIdx < clipTargetFrames && nextMasterTickUs() < targetPtsUs) {
                                                emitMasterTick(heldStMatrix, 0, heldStab)
                                            }
                                        }
                                        frameLock.withLock { frameAvailable = false }
                                        clipDecoder.releaseOutputBuffer(outIdx, true)
                                        frameLock.withLock {
                                            var spins = 0
                                            while (!frameAvailable && spins < 5) {
                                                frameCondition.await(50L, TimeUnit.MILLISECONDS)
                                                spins++
                                            }
                                        }
                                        st.updateTexImage()
                                        st.getTransformMatrix(heldStMatrix)
                                        heldStab = curStab
                                        prevScaledPtsUs = targetPtsUs
                                        hasHeldFrame = true
                                    }
                                } else {
                                    clipDecoder.releaseOutputBuffer(outIdx, false)
                                }

                                if (isEos) {
                                    decOutputDone = true
                                }
                            }
                            pumpEncodersAndAudio(nonBlocking = true)
                        }

                        // Flush remaining Master-FPS ticks for this clip using the final held frame (zero duration/A-V drift!)
                        if (hasHeldFrame) {
                            val tailTex = if (clipOpticalFlowActive && opticalFlow != null) opticalFlow!!.currentFrameTexId() else 0
                            val tailMat = if (tailTex != 0) identityMat else heldStMatrix
                            while (clipOutFrameIdx < clipTargetFrames) {
                                emitMasterTick(tailMat, tailTex, heldStab)
                            }
                        }
                    }
                } finally {
                    try { clipDecoder?.stop() } catch (_: Exception) {}
                    try { clipDecoder?.release() } catch (_: Exception) {}
                    try { clipExtractor.release() } catch (_: Exception) {}
                }
                clipBasePtsUs = max(clipBasePtsUs + clipVisDurUs, lastVideoPtsUs + minFrameStepUs)
            }

            // Signal end of video stream and drain all remaining encoded video + audio buffers
            videoEncoder.signalEndOfInputStream()
            var drainCycles = 0
            while ((!vidEncDone || !audEncDone) && drainCycles < 40_000) {
                drainCycles++
                pumpEncodersAndAudio(nonBlocking = false)
            }
            onProgress(1f)
        } finally {
            try { PipLayerRenderer.endExportSession() } catch (_: Exception) {}
            try { opticalFlow?.release() } catch (_: Exception) {}
            try { oesRenderer?.release() } catch (_: Exception) {}
            try { stCallbackThread?.quitSafely() } catch (_: Exception) {}
            try { videoEncoder?.stop() } catch (_: Exception) {}
            try { videoEncoder?.release() } catch (_: Exception) {}
            try { audioEncoder?.stop() } catch (_: Exception) {}
            try { audioEncoder?.release() } catch (_: Exception) {}
            try { decoderOutputSurface?.release() } catch (_: Exception) {}
            try { surfaceTexture?.release() } catch (_: Exception) {}
            try { eglHelper?.release() } catch (_: Exception) {}
            if (muxerStarted) {
                try { muxer?.stop() } catch (_: Exception) {}
            }
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun renderStudioStageToMp4(
        project: StudioProject,
        state: EditSnapshot,
        interleavedPcm: ShortArray,
        outFile: File,
        outWidth: Int,
        outHeight: Int,
        targetFps: Int,
        onProgress: (Float) -> Unit
    ) {
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var eglHelper: EglInputSurfaceHelper? = null

        try {
            val bitrate = (outWidth * outHeight * targetFps * 0.12f).toInt().coerceIn(250_000, 24_000_000)
            val outVideoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder.configure(outVideoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            eglHelper = EglInputSurfaceHelper(inputSurface, outWidth, outHeight)
            eglHelper.makeCurrent()
            val bmpRenderer = BitmapFrameGlRenderer()

            val outAudioFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                MASTER_SAMPLE_RATE,
                MASTER_CHANNELS
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(outAudioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            var pendingVideoFormat: MediaFormat? = null
            var pendingAudioFormat: MediaFormat? = null

            val totalFramesAudio = interleavedPcm.size / MASTER_CHANNELS
            val totalSec = (totalFramesAudio.toFloat() / MASTER_SAMPLE_RATE.toFloat()).coerceIn(0.5f, 120f)
            val totalFrames = (totalSec * targetFps).toInt().coerceAtLeast(targetFps)
            val frameBmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frameBmp)
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = Paint.Cap.ROUND
                strokeWidth = max(3f, outWidth / 70f)
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = max(16f, outHeight / 22f)
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }

            val vidEncInfo = MediaCodec.BufferInfo()
            val audEncInfo = MediaCodec.BufferInfo()
            var frameCursor = 0
            var vidInputDone = false
            var vidEncDone = false
            var audioSampleCursor = 0
            var audInputDone = false
            var audEncDone = false

            while (!vidEncDone || !audEncDone) {
                if (!vidInputDone) {
                    if (frameCursor >= totalFrames) {
                        videoEncoder.signalEndOfInputStream()
                        vidInputDone = true
                    } else {
                        val ratio = frameCursor.toFloat() / max(1, totalFrames)
                        canvas.drawColor(Color.parseColor("#0B1018"))
                        val bars = 36
                        val gap = outWidth.toFloat() / bars
                        val cy = outHeight / 2f
                        for (b in 0 until bars) {
                            val norm = b.toFloat() / bars
                            val amp = abs(sin((norm * 12f) + (ratio * 18f)))
                            val h = outHeight * (0.08f + 0.36f * amp)
                            barPaint.color = if (norm <= ratio) Color.parseColor("#00E5FF") else Color.parseColor("#2A364B")
                            val x = b * gap + gap * 0.5f
                            canvas.drawLine(x, cy - h, x, cy + h, barPaint)
                        }
                        val label = state.captionText.ifBlank { project.title }
                        canvas.drawText(label, outWidth / 2f, outHeight * 0.84f, textPaint)

                        bmpRenderer.drawBitmap(frameBmp)
                        val ptsUs = (frameCursor.toLong() * 1_000_000L) / targetFps
                        eglHelper.setPresentationTime(ptsUs * 1000L)
                        eglHelper.swapBuffers()
                        frameCursor++
                        onProgress((frameCursor.toFloat() / totalFrames).coerceIn(0f, 1f))
                    }
                }

                if (!audInputDone) {
                    val inIdx = audioEncoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = audioEncoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val framePos = audioSampleCursor / MASTER_CHANNELS
                            val ptsUs = (framePos.toLong() * 1_000_000L) / MASTER_SAMPLE_RATE
                            if (audioSampleCursor >= interleavedPcm.size) {
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audInputDone = true
                            } else {
                                val count = min(2048, interleavedPcm.size - audioSampleCursor)
                                for (i in 0 until count) {
                                    val s = interleavedPcm[audioSampleCursor + i].toInt()
                                    inBuf.put((s and 0xFF).toByte())
                                    inBuf.put(((s shr 8) and 0xFF).toByte())
                                }
                                audioSampleCursor += count
                                audioEncoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                            }
                        }
                    }
                }

                if (!vidEncDone) {
                    val vIdx = videoEncoder.dequeueOutputBuffer(vidEncInfo, TIMEOUT_US)
                    if (vIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        pendingVideoFormat = videoEncoder.outputFormat
                        if (!muxerStarted && pendingVideoFormat != null && pendingAudioFormat != null) {
                            muxVideoTrack = muxer.addTrack(pendingVideoFormat!!)
                            muxAudioTrack = muxer.addTrack(pendingAudioFormat!!)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (vIdx >= 0) {
                        val outBuf = videoEncoder.getOutputBuffer(vIdx)
                        if (outBuf != null && vidEncInfo.size > 0 && (vidEncInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (muxerStarted && muxVideoTrack >= 0) {
                                outBuf.position(vidEncInfo.offset)
                                outBuf.limit(vidEncInfo.offset + vidEncInfo.size)
                                muxer.writeSampleData(muxVideoTrack, outBuf, vidEncInfo)
                            }
                        }
                        videoEncoder.releaseOutputBuffer(vIdx, false)
                        if ((vidEncInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            vidEncDone = true
                        }
                    }
                }

                if (!audEncDone) {
                    val aIdx = audioEncoder.dequeueOutputBuffer(audEncInfo, TIMEOUT_US)
                    if (aIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        pendingAudioFormat = audioEncoder.outputFormat
                        if (!muxerStarted && pendingVideoFormat != null && pendingAudioFormat != null) {
                            muxVideoTrack = muxer.addTrack(pendingVideoFormat!!)
                            muxAudioTrack = muxer.addTrack(pendingAudioFormat!!)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (aIdx >= 0) {
                        val outBuf = audioEncoder.getOutputBuffer(aIdx)
                        if (outBuf != null && audEncInfo.size > 0 && (audEncInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (muxerStarted && muxAudioTrack >= 0) {
                                outBuf.position(audEncInfo.offset)
                                outBuf.limit(audEncInfo.offset + audEncInfo.size)
                                muxer.writeSampleData(muxAudioTrack, outBuf, audEncInfo)
                            }
                        }
                        audioEncoder.releaseOutputBuffer(aIdx, false)
                        if ((audEncInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            audEncDone = true
                        }
                    }
                }
            }
            frameBmp.recycle()
        } finally {
            try {
                videoEncoder?.stop()
            } catch (_: Exception) {
            }
            try {
                videoEncoder?.release()
            } catch (_: Exception) {
            }
            try {
                audioEncoder?.stop()
            } catch (_: Exception) {
            }
            try {
                audioEncoder?.release()
            } catch (_: Exception) {
            }
            try {
                eglHelper?.release()
            } catch (_: Exception) {
            }
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (_: Exception) {
                }
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Perceptually tuned H.264 High Profile VBR bitrate curve:
     * Gives lower resolutions (360p/480p/720p) higher bits-per-pixel so they look crisp & blur-free
     * while keeping 1080p/1440p compact and upload-friendly.
     */
    private fun computeSmartVideoBitrate(width: Int, height: Int, fps: Int): Int {
        val pixels = (width.toLong() * height.toLong()).coerceAtLeast(160L * 120L)
        // High-efficiency perceptual bitrate curve: compact file size with ample high-frequency budget for Tier+1 CAS sharpness!
        val fpsScale = (fps.coerceIn(24, 120) / 30.0).let { r -> Math.pow(r, 0.72) }
        val base30FpsBps = when {
            pixels <= 640L * 360L -> 2_200_000.0
            pixels <= 854L * 480L -> 3_900_000.0   // Compact 480p size, 720p-class crisp edges
            pixels <= 1280L * 720L -> 7_200_000.0  // Compact 720p size, 1080p-class crisp edges
            pixels <= 1920L * 1080L -> 13_500_000.0 // Compact 1080p size, 2K-class crisp edges
            else -> 22_500_000.0                    // Compact 2K size, 4K-class crisp edges
        }
        return (base30FpsBps * fpsScale).toInt().coerceIn(1_600_000, 38_000_000)
    }

    private fun computeAlignedDimensions(canvasRatio: Float, targetHeight: Int): Pair<Int, Int> {
        val h = (((targetHeight.coerceIn(120, 1440) + 8) / 16) * 16).coerceAtLeast(128)
        val rawW = (h * canvasRatio.coerceIn(0.1f, 4.0f)).roundToInt()
        val w = (((rawW + 8) / 16) * 16).coerceAtLeast(128)
        return w to h
    }

    private fun publishToMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String,
        isVideo: Boolean
    ): Uri {
        val resolver = context.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relDir = if (isVideo) {
                "${Environment.DIRECTORY_MOVIES}/SaMuDub"
            } else {
                "${Environment.DIRECTORY_MUSIC}/SaMuDub"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collection, values) ?: return Uri.fromFile(sourceFile)
            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            itemUri
        } else {
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
            )
            val subDir = File(baseDir, "SaMuDub").apply { mkdirs() }
            val destFile = File(subDir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out)
                }
            }
            Uri.fromFile(destFile)
        }
    }

    private class EglInputSurfaceHelper(
        private val surface: Surface,
        private val width: Int,
        private val height: Int
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(eglDisplay, version, 0, version, 1)
            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfAttribs, 0)
        }

        fun makeCurrent() {
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
            GLES20.glViewport(0, 0, width, height)
        }

        fun setPresentationTime(nsecs: Long) {
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, nsecs)
        }

        fun swapBuffers() {
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }

        fun release() {
            if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(eglDisplay)
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
            surface.release()
        }
    }

    private class OesVideoGlRenderer(
        private val context: Context,
        private val state: EditSnapshot,
        private val width: Int,
        private val height: Int,
        sourceVideoRatio: Float
    ) {
        val textureId: Int
        private val programId: Int
        private val photoProgramId: Int
        private val photoTexId: Int
        private var lastUploadedPhoto: Bitmap? = null
        private var currentClip: VideoClipItem? = null
        private var bgTextureId: Int = 0
        private val texelW: Float = 1f / width.coerceAtLeast(1)
        private val texelH: Float = 1f / height.coerceAtLeast(1)
        private var vertexBuffer: FloatBuffer
        private val fullScreenVertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(16 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(
                    floatArrayOf(
                        -1f, -1f, 0f, 0f,
                         1f, -1f, 1f, 0f,
                        -1f,  1f, 0f, 1f,
                         1f,  1f, 1f, 1f
                    )
                )
                position(0)
            }
        private var clipScaleX: Float = 1f
        private var clipScaleY: Float = 1f
        private var mtClipPanX: Float = 0f
        private var mtClipPanY: Float = 0f
        private var clipRotCos: Float = 1f
        private var clipRotSin: Float = 0f

        private var overlayTextureId: Int = 0
        private var overlayProgramId: Int = 0
        private var overlayVertexBuffer: FloatBuffer? = null
        private var overlayBitmap: Bitmap? = null
        private var overlayCanvas: Canvas? = null
        private var watermarkLogo: Bitmap? = if (state.watermarkEnabled) {
            TextClipRenderer.loadAppWatermarkBitmap(context)
        } else null
        private val hasEffectsPlan: Boolean = state.activeEffectsPlan?.isEmpty() == false
        private val hasGpuBlendedLayers: Boolean =
            state.pipClips.any { GpuBlendModeEngine.isTrueBlend(it.blendMode) } ||
                (state.activeEffectsPlan?.overlayLayers?.any { GpuBlendModeEngine.isTrueBlend(it.blendMode) } == true) ||
                (state.activeEffectsPlan?.visualEffects?.any { fx -> fx.compoundOverlays.any { GpuBlendModeEngine.isTrueBlend(it.blendMode) } } == true)
        private val hasDynamicOverlay: Boolean = state.textClips.isNotEmpty() || state.stickyClips.isNotEmpty() || hasEffectsPlan || state.pipClips.isNotEmpty() || hasGpuBlendedLayers
        private var lastOverlaySig: String? = null
        private val uniformLocCache = HashMap<Int, HashMap<String, Int>>(4)
        private val cachedAdj = VideoAdjustEngine.resolve(state)
        private val hasTimeAdjustmentLayers: Boolean = state.activeEffectsPlan?.adjustmentLayers?.isNotEmpty() == true
        private var lutTexId: Int = 0
        private var lastUploadedLutPath: String? = null
        private var lastUploadedLutSize: Float = 0f
        private val blendFboIds = IntArray(2)
        private val blendFboTexIds = IntArray(2)
        private var blendProgramId: Int = 0
        private var blendFboReady: Boolean = false

        private fun uLoc(prog: Int, name: String): Int {
            val map = uniformLocCache.getOrPut(prog) { HashMap(64) }
            return map.getOrPut(name) { GLES20.glGetUniformLocation(prog, name) }
        }

        private fun computeOverlaySignature(globalTimeMs: Long): String =
            buildOverlayCacheSignature(state, hasEffectsPlan, globalTimeMs)

        init {
            val flipX = if (state.flipHorizontal) -1f else 1f
            val rot = ((state.rotationDeg % 360) + 360) % 360
            val outRatio = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 4.0f)
            val safeVidRatio = sourceVideoRatio.coerceIn(0.1f, 4.0f)

            val hasCrop = state.hasActiveCrop()
            val cw = if (hasCrop) (state.cropRight - state.cropLeft).coerceIn(0.05f, 1f) else 1f
            val ch = if (hasCrop) (state.cropBottom - state.cropTop).coerceIn(0.05f, 1f) else 1f
            val cx = if (hasCrop) ((state.cropLeft + state.cropRight) * 0.5f) - 0.5f else 0f
            val cy = if (hasCrop) ((state.cropTop + state.cropBottom) * 0.5f) - 0.5f else 0f
            val effVidRatio = (safeVidRatio * (cw / ch)).coerceIn(0.1f, 4.0f)

            val isFitMode = state.canvasFitMode == "fit"
            val fillScaleX = if (isFitMode) {
                if (effVidRatio < outRatio) (effVidRatio / outRatio) else 1.0f
            } else {
                if (effVidRatio > outRatio) (effVidRatio / outRatio) else 1.0f
            }
            val fillScaleY = if (isFitMode) {
                if (effVidRatio > outRatio) (outRatio / effVidRatio) else 1.0f
            } else {
                if (effVidRatio < outRatio) (outRatio / effVidRatio) else 1.0f
            }
            val userZoom = state.canvasZoom.coerceIn(0.1f, 4.0f)
            val sx = (fillScaleX * userZoom) / cw
            val sy = (fillScaleY * userZoom) / ch
            val tx = (state.canvasPanX.coerceIn(-1.2f, 1.2f) * 2f) + (-cx * 2f * sx * flipX)
            val ty = (-state.canvasPanY.coerceIn(-1.2f, 1.2f) * 2f) + (cy * 2f * sy)

            fun transformPos(rawX: Float, rawY: Float): Pair<Float, Float> {
                val fx = (rawX * flipX * sx) + tx
                val fy = (rawY * sy) + ty
                return when (rot) {
                    90 -> fy to -fx
                    180 -> -fx to -fy
                    270 -> -fy to fx
                    else -> fx to fy
                }
            }

            val initRotRad = Math.toRadians(rot.toDouble())
            clipScaleX = flipX * sx
            clipScaleY = sy
            mtClipPanX = tx
            mtClipPanY = ty
            clipRotCos = kotlin.math.cos(initRotRad).toFloat()
            clipRotSin = kotlin.math.sin(initRotRad).toFloat()

            val p0 = transformPos(-1f, -1f)
            val p1 = transformPos(1f, -1f)
            val p2 = transformPos(-1f, 1f)
            val p3 = transformPos(1f, 1f)

            val quad = floatArrayOf(
                p0.first, p0.second, 0f, 0f,
                p1.first, p1.second, 1f, 0f,
                p2.first, p2.second, 0f, 1f,
                p3.first, p3.second, 1f, 1f
            )
            vertexBuffer = ByteBuffer.allocateDirect(quad.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(quad)
                    position(0)
                }

            val vShader = """
                attribute vec4 aPos;
                attribute vec4 aTex;
                uniform mat4 uTexMatrix;
                uniform float uFxScale;
                uniform vec2 uFxPan;
                uniform float uFxRotCos;
                uniform float uFxRotSin;
                uniform float uAspect;
                uniform float uMotionTileVs;
                uniform float uTiltCos;
                uniform float uTiltSin;
                uniform float uRotYCos;
                uniform float uRotYSin;
                uniform float uPerspDist;
                varying vec2 vTex;
                varying vec2 vQuadUv;
                void main() {
                    float safeAspect = max(uAspect, 0.01);
                    float safeDist = max(uPerspDist, 0.25);
                    if (uMotionTileVs > 0.5) {
                        float x0 = aPos.x * safeAspect;
                        float y0 = -aPos.y;
                        float x1 = x0 * uRotYCos;
                        float z1 = -x0 * uRotYSin;
                        float y2 = y0 * uTiltCos - z1 * uTiltSin;
                        float z2 = y0 * uTiltSin + z1 * uTiltCos;
                        float w = max(0.15, 1.0 - z2 / safeDist);
                        gl_Position = vec4(x1 / safeAspect, -y2, 0.0, w);
                        vTex = aTex.xy;
                        vQuadUv = aTex.xy;
                    } else {
                        vec2 p = aPos.xy * uFxScale;
                        vec2 pa = vec2(p.x * safeAspect, p.y);
                        vec2 pr = vec2(pa.x * uFxRotCos - pa.y * uFxRotSin, pa.x * uFxRotSin + pa.y * uFxRotCos);
                        float x0 = pr.x;
                        float y0 = -pr.y;
                        float x1 = x0 * uRotYCos;
                        float z1 = -x0 * uRotYSin;
                        float y2 = y0 * uTiltCos - z1 * uTiltSin;
                        float z2 = y0 * uTiltSin + z1 * uTiltCos;
                        float w = max(0.15, 1.0 - z2 / safeDist);
                        gl_Position = vec4((x1 / safeAspect) + uFxPan.x * w, (-y2) + uFxPan.y * w, 0.0, w);
                        vTex = (uTexMatrix * aTex).xy;
                        vQuadUv = aTex.xy;
                    }
                }
            """.trimIndent()

            val fShader = """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                varying vec2 vTex;
                varying vec2 vQuadUv;
                uniform samplerExternalOES sTex;
                uniform vec2 uTexelSize;
                uniform float uTime;
                uniform float uBrightness;
                uniform float uContrast;
                uniform float uWarmth;
                uniform float uSaturation;
                uniform float uHighlight;
                uniform float uShadow;
                uniform float uVignette;
                uniform float uSharpen;
                uniform float uCasStrength;
                uniform float uCasRadius;
                uniform float uMicroContrast;
                uniform vec4 uHslH0;
                uniform vec4 uHslH1;
                uniform vec4 uHslS0;
                uniform vec4 uHslS1;
                uniform vec4 uHslL0;
                uniform vec4 uHslL1;
                uniform float uCurvesEnabled;
                uniform vec4 uCurveM;
                uniform vec4 uCurveR;
                uniform vec4 uCurveG;
                uniform vec4 uCurveB;
                uniform vec4 uCurveEnd;
                uniform sampler2D uLutTex;
                uniform float uLutSize;
                uniform float uLutStrength;

                float evalCurve5(float x, vec4 c03, float c4) {
                    float cx = clamp(x, 0.0, 1.0) * 4.0;
                    float t = fract(cx);
                    float t2 = t * t;
                    float t3 = t2 * t;
                    float p0; float p1; float m0; float m1;
                    if (cx < 1.0) {
                        p0 = c03.x; p1 = c03.y;
                        m0 = (c03.y - c03.x);
                        m1 = 0.5 * (c03.z - c03.x);
                    } else if (cx < 2.0) {
                        p0 = c03.y; p1 = c03.z;
                        m0 = 0.5 * (c03.z - c03.x);
                        m1 = 0.5 * (c03.w - c03.y);
                    } else if (cx < 3.0) {
                        p0 = c03.z; p1 = c03.w;
                        m0 = 0.5 * (c03.w - c03.y);
                        m1 = 0.5 * (c4 - c03.z);
                    } else {
                        p0 = c03.w; p1 = c4;
                        m0 = 0.5 * (c4 - c03.z);
                        m1 = (c4 - c03.w);
                    }
                    float h00 = 2.0 * t3 - 3.0 * t2 + 1.0;
                    float h10 = t3 - 2.0 * t2 + t;
                    float h01 = -2.0 * t3 + 3.0 * t2;
                    float h11 = t3 - t2;
                    return clamp(h00 * p0 + h10 * m0 + h01 * p1 + h11 * m1, 0.0, 1.0);
                }

                vec3 softRollOff(vec3 c, float boostAmt) {
                    vec3 safe = max(c, vec3(0.0));
                    if (boostAmt <= 0.005) {
                        return clamp(safe, 0.0, 1.0);
                    }
                    float knee = 0.85;
                    vec3 over = max(safe - vec3(knee), vec3(0.0));
                    vec3 rolled = vec3(knee) + 0.15 * (over / (over + vec3(0.15)));
                    vec3 comp = min(safe, vec3(knee)) + (rolled - vec3(knee));
                    return clamp(mix(clamp(safe, 0.0, 1.0), comp, clamp(boostAmt * 1.8, 0.0, 1.0)), 0.0, 1.0);
                }

                vec3 sampleLut3D(vec3 rgb, float n) {
                    float maxIdx = n - 1.0;
                    vec3 sc = clamp(rgb, 0.0, 1.0) * maxIdx;
                    float b0 = floor(sc.b);
                    float b1 = min(b0 + 1.0, maxIdx);
                    float fb = sc.b - b0;
                    float u0 = (b0 * n + sc.r + 0.5) / (n * n);
                    float u1 = (b1 * n + sc.r + 0.5) / (n * n);
                    float v = (sc.g + 0.5) / n;
                    vec3 c0 = texture2D(uLutTex, vec2(u0, v)).rgb;
                    vec3 c1 = texture2D(uLutTex, vec2(u1, v)).rgb;
                    return mix(c0, c1, fb);
                }
                uniform float uRgbSplit;
                uniform float uGlitch;
                uniform float uRadialBlur;
                uniform float uMotionBlur;
                uniform float uMotionBlurAngle;
                uniform float uGlitchSlice;
                uniform float uRgbOffset;
                uniform float uDefocus;
                uniform float uInvert;
                uniform float uGhostEcho;
                uniform float uStretch;
                uniform float uCrtBars;
                uniform float uToonShade;
                uniform float uBloom;
                uniform float uRipple;
                uniform float uFade;
                uniform float uGrain;
                uniform float uTint;
                uniform float uBgBlur;
                uniform float uSpotlight;
                uniform float uNeonOutline;
                uniform vec3 uNeonColor;
                uniform float uSubjectGlow;
                uniform float uHueShift;
                uniform float uSplitTone;
                uniform vec3 uShadowTint;
                uniform vec3 uHighlightTint;
                uniform float uChromaEnabled;
                uniform vec3 uChromaKeyRgb;
                uniform float uChromaStrength;
                uniform float uChromaFeather;
                uniform float uChromaShadow;
                uniform float uChromaSpill;
                uniform float uSpinBlur;
                uniform float uMtEnabled;
                uniform float uMtMirror;
                uniform mat4 uMtTexMatrix;
                uniform float uMtFxScale;
                uniform vec2 uMtFxPan;
                uniform float uMtFxRotCos;
                uniform float uMtFxRotSin;
                uniform float uMtAspect;
                uniform vec2 uClipScale;
                uniform vec2 uClipPan;
                uniform float uClipRotCos;
                uniform float uClipRotSin;

                vec2 foldTileUv(vec2 p) {
                    if (uMtMirror > 0.5) {
                        vec2 m = p - 2.0 * floor(p * 0.5);
                        return clamp(1.0 - abs(m - 1.0), vec2(0.001), vec2(0.999));
                    }
                    return clamp(fract(p), vec2(0.001), vec2(0.999));
                }

                vec2 sampleUvClamped(vec2 p) {
                    if (uMtEnabled > 0.5) {
                        return foldTileUv(p);
                    }
                    return clamp(p, vec2(0.001), vec2(0.999));
                }

                float hash12(vec2 p) {
                    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                    p3 += dot(p3, p3.yzx + 33.33);
                    return fract((p3.x + p3.y) * p3.z);
                }

                vec3 rgbToHsv(vec3 c) {
                    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
                    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
                    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
                    float d = q.x - min(q.w, q.y);
                    float e = 1.0e-5;
                    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
                }

                vec3 hsvToRgb(vec3 c) {
                    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
                    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
                    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
                }

                float hueWeight(float h, float center, float width) {
                    float d = abs(h - center);
                    d = min(d, 1.0 - d);
                    return clamp(1.0 - d / width, 0.0, 1.0);
                }

                void main() {
                    vec2 uv = vTex;
                    if (uMtEnabled > 0.5) {
                        vec2 ndc = vQuadUv * 2.0 - 1.0;
                        vec2 p0 = ndc - uMtFxPan;
                        vec2 p0a = vec2(p0.x * uMtAspect, p0.y);
                        vec2 p1a = vec2(p0a.x * uMtFxRotCos + p0a.y * uMtFxRotSin, -p0a.x * uMtFxRotSin + p0a.y * uMtFxRotCos);
                        vec2 clipPos = vec2(p1a.x / max(uMtAspect, 0.01), p1a.y) / max(uMtFxScale, 0.001);
                        vec2 c0 = clipPos - uClipPan;
                        vec2 c0a = vec2(c0.x * uMtAspect, c0.y);
                        vec2 lxy = vec2(c0a.x * uClipRotCos - c0a.y * uClipRotSin, c0a.x * uClipRotSin + c0a.y * uClipRotCos);
                        float safeSx = (abs(uClipScale.x) < 0.001) ? 0.001 : uClipScale.x;
                        float safeSy = (abs(uClipScale.y) < 0.001) ? 0.001 : uClipScale.y;
                        vec2 raw = vec2(lxy.x / (max(uMtAspect, 0.01) * safeSx), lxy.y / safeSy);
                        vec2 qUv = foldTileUv(raw * 0.5 + 0.5);
                        uv = (uMtTexMatrix * vec4(qUv, 0.0, 1.0)).xy;
                    }

                    if (uRipple > 0.005) {
                        vec2 d = vQuadUv - vec2(0.5, 0.5);
                        float dist = length(d);
                        float wave = sin(dist * 34.0 - uTime * 7.5) * uRipple * 0.015;
                        uv += normalize(d + vec2(0.0001)) * wave;
                    }

                    if (uGlitch > 0.005) {
                        float band = floor(vQuadUv.y * (22.0 / clamp(uGlitchSlice, 0.25, 4.0)) + floor(uTime * 18.0));
                        float rnd = hash12(vec2(band, floor(uTime * 24.0)));
                        if (rnd > (1.0 - uGlitch * 0.55)) {
                            uv.x += (rnd - 0.5) * 0.09 * uGlitch;
                        }
                    }

                    if (uStretch > 0.005) {
                        float sWave = sin(vQuadUv.y * 16.0 + uTime * 14.0) * uStretch * 0.065;
                        uv.x = mix(uv.x, 0.5 + (uv.x - 0.5) * (1.0 - uStretch * 0.35), uStretch) + sWave;
                    }

                    if (uCrtBars > 0.005) {
                        float col = floor(vQuadUv.x * 46.0);
                        float cr = hash12(vec2(col, floor(uTime * 20.0)));
                        if (cr > (1.0 - uCrtBars * 0.65)) {
                            uv.y += (cr - 0.5) * 0.14 * uCrtBars;
                        }
                    }

                    uv = clamp(uv, vec2(0.001), vec2(0.999));
                    vec4 c = texture2D(sTex, uv);
                    vec3 rgb = c.rgb;
                    float outAlpha = 1.0;

                    if (uChromaEnabled > 0.5) {
                        vec3 pixYcc = vec3(
                            0.299000 * rgb.r + 0.587000 * rgb.g + 0.114000 * rgb.b,
                           -0.168736 * rgb.r - 0.331264 * rgb.g + 0.500000 * rgb.b,
                            0.500000 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b
                        );
                        vec3 keyYcc = vec3(
                            0.299000 * uChromaKeyRgb.r + 0.587000 * uChromaKeyRgb.g + 0.114000 * uChromaKeyRgb.b,
                           -0.168736 * uChromaKeyRgb.r - 0.331264 * uChromaKeyRgb.g + 0.500000 * uChromaKeyRgb.b,
                            0.500000 * uChromaKeyRgb.r - 0.418688 * uChromaKeyRgb.g - 0.081312 * uChromaKeyRgb.b
                        );
                        float keySat = max(uChromaKeyRgb.r, max(uChromaKeyRgb.g, uChromaKeyRgb.b)) - min(uChromaKeyRgb.r, min(uChromaKeyRgb.g, uChromaKeyRgb.b));
                        float cDist = length(pixYcc.yz - keyYcc.yz);
                        float lDiff = abs(pixYcc.x - keyYcc.x) * mix(0.36, 0.04, clamp(uChromaShadow, 0.0, 1.0));
                        float dist = (keySat < 0.12) ? (length(rgb - uChromaKeyRgb) * 0.62) : sqrt(cDist * cDist + lDiff * lDiff);
                        float t0 = 0.025 + clamp(uChromaStrength, 0.0, 1.0) * 0.44;
                        float t1 = t0 + 0.02 + clamp(uChromaFeather, 0.0, 1.0) * 0.28;
                        outAlpha = smoothstep(t0, t1, dist);

                        if (uChromaSpill > 0.005 && outAlpha > 0.005 && keySat >= 0.12) {
                            float spillZone = 1.0 - smoothstep(t0, t1 + 0.26, dist);
                            float spillAmt = clamp(uChromaSpill, 0.0, 1.0) * (0.35 + 0.65 * spillZone);
                            float origY = pixYcc.x;
                            if (uChromaKeyRgb.g >= uChromaKeyRgb.r && uChromaKeyRgb.g >= uChromaKeyRgb.b) {
                                float lim = max(rgb.r, rgb.b);
                                if (rgb.g > lim) rgb.g = mix(rgb.g, lim, spillAmt);
                            } else if (uChromaKeyRgb.b >= uChromaKeyRgb.r && uChromaKeyRgb.b >= uChromaKeyRgb.g) {
                                float lim = max(rgb.r, rgb.g);
                                if (rgb.b > lim) rgb.b = mix(rgb.b, lim, spillAmt);
                            } else {
                                float lim = max(rgb.g, rgb.b);
                                if (rgb.r > lim) rgb.r = mix(rgb.r, lim, spillAmt);
                            }
                            float newY = 0.299 * rgb.r + 0.587 * rgb.g + 0.114 * rgb.b;
                            rgb = clamp(rgb + vec3(origY - newY) * 0.45, 0.0, 1.0);
                        }
                    }

                    if (uDefocus > 0.005) {
                        float rad = uDefocus * 0.016;
                        vec3 acc = rgb * 0.20;
                        acc += texture2D(sTex, clamp(uv + vec2(rad, 0.0), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv - vec2(rad, 0.0), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv + vec2(0.0, rad), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv - vec2(0.0, rad), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv + vec2(rad * 0.7, rad * 0.7), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv + vec2(-rad * 0.7, rad * 0.7), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv + vec2(rad * 0.7, -rad * 0.7), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        acc += texture2D(sTex, clamp(uv + vec2(-rad * 0.7, -rad * 0.7), vec2(0.0), vec2(1.0))).rgb * 0.10;
                        rgb = acc;
                    }

                    if (uGhostEcho > 0.005) {
                        vec2 gUv = vec2(0.5, 0.5) + (uv - vec2(0.5, 0.5)) * (1.0 - uGhostEcho * 0.16);
                        vec3 gRgb = texture2D(sTex, sampleUvClamped(gUv)).rgb;
                        rgb = mix(rgb, max(rgb, gRgb), uGhostEcho * 0.62);
                    }

                    if (uToonShade > 0.005) {
                        float levels = mix(10.0, 4.5, uToonShade);
                        vec3 poster = floor(rgb * levels + 0.5) / levels;
                        vec2 tStep = uTexelSize * 1.8;
                        vec3 tL = texture2D(sTex, clamp(uv - vec2(tStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                        vec3 tR = texture2D(sTex, clamp(uv + vec2(tStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                        vec3 tU = texture2D(sTex, clamp(uv - vec2(0.0, tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 tD = texture2D(sTex, clamp(uv + vec2(0.0, tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        float ink = smoothstep(0.18, 0.48, length(tR - tL) + length(tD - tU));
                        rgb = mix(rgb, poster * (1.0 - ink * 0.78), uToonShade);
                    }

                    if (uRgbSplit > 0.005 || uCrtBars > 0.05) {
                        float off = max(uRgbSplit, uCrtBars * 0.7) * 0.016 * clamp(uRgbOffset, 0.2, 3.0);
                        float rS = texture2D(sTex, clamp(uv + vec2(off, 0.0), vec2(0.0), vec2(1.0))).r;
                        float bS = texture2D(sTex, clamp(uv - vec2(off, 0.0), vec2(0.0), vec2(1.0))).b;
                        rgb = vec3(rS, rgb.g, bS);
                    }

                    if (uRadialBlur > 0.005) {
                        vec2 dir = (uv - vec2(0.5, 0.5)) * (uRadialBlur * 0.045);
                        vec3 acc = rgb;
                        acc += texture2D(sTex, sampleUvClamped(uv - dir)).rgb;
                        acc += texture2D(sTex, sampleUvClamped(uv - dir * 2.0)).rgb;
                        acc += texture2D(sTex, sampleUvClamped(uv + dir)).rgb;
                        rgb = acc * 0.25;
                    }

                    if (uMotionBlur > 0.005) {
                        vec2 mDir = vec2(cos(uMotionBlurAngle), sin(uMotionBlurAngle)) * (uMotionBlur * 0.022);
                        vec3 mAcc = rgb * 0.28;
                        mAcc += texture2D(sTex, sampleUvClamped(uv + mDir)).rgb * 0.20;
                        mAcc += texture2D(sTex, sampleUvClamped(uv - mDir)).rgb * 0.20;
                        mAcc += texture2D(sTex, sampleUvClamped(uv + mDir * 2.0)).rgb * 0.16;
                        mAcc += texture2D(sTex, sampleUvClamped(uv - mDir * 2.0)).rgb * 0.16;
                        rgb = mAcc;
                    }

                    if (uSpinBlur > 0.005) {
                        float ang = uSpinBlur * 0.12;
                        vec2 rel = uv - vec2(0.5, 0.5);
                        float c1 = cos(ang); float s1 = sin(ang);
                        float c2 = cos(ang * 0.5); float s2 = sin(ang * 0.5);
                        vec2 r1 = vec2(rel.x * c1 - rel.y * s1, rel.x * s1 + rel.y * c1) + vec2(0.5, 0.5);
                        vec2 r2 = vec2(rel.x * c1 + rel.y * s1, -rel.x * s1 + rel.y * c1) + vec2(0.5, 0.5);
                        vec2 r3 = vec2(rel.x * c2 - rel.y * s2, rel.x * s2 + rel.y * c2) + vec2(0.5, 0.5);
                        vec2 r4 = vec2(rel.x * c2 + rel.y * s2, -rel.x * s2 + rel.y * c2) + vec2(0.5, 0.5);
                        rgb = rgb * 0.28
                            + texture2D(sTex, sampleUvClamped(r3)).rgb * 0.20
                            + texture2D(sTex, sampleUvClamped(r4)).rgb * 0.20
                            + texture2D(sTex, sampleUvClamped(r1)).rgb * 0.16
                            + texture2D(sTex, sampleUvClamped(r2)).rgb * 0.16;
                    }

                    float centerDist = distance(vQuadUv, vec2(0.5, 0.46)) * 1.4142;
                    if (uBgBlur > 0.005) {
                        float mask = smoothstep(0.32, 0.92, centerDist) * uBgBlur;
                        if (mask > 0.01) {
                            vec2 stepUv = uTexelSize * (4.0 + mask * 8.0);
                            vec3 bCol = (
                                texture2D(sTex, clamp(uv + vec2(stepUv.x, 0.0), vec2(0.0), vec2(1.0))).rgb +
                                texture2D(sTex, clamp(uv - vec2(stepUv.x, 0.0), vec2(0.0), vec2(1.0))).rgb +
                                texture2D(sTex, clamp(uv + vec2(0.0, stepUv.y), vec2(0.0), vec2(1.0))).rgb +
                                texture2D(sTex, clamp(uv - vec2(0.0, stepUv.y), vec2(0.0), vec2(1.0))).rgb
                            ) * 0.25;
                            rgb = mix(rgb, bCol, clamp(mask, 0.0, 0.88));
                        }
                    }

                    // TIER+1 CONTRAST-ADAPTIVE SUPER-SHARPNESS (CAS + Anti-Ringing Detail Reconstruction):
                    // Elevates 480p->720p, 720p->1080p, 1080p->2K, 2K->4K perceived acuity without halos or noise bloat!
                    float totalCas = clamp(uCasStrength + uSharpen * 0.55, 0.0, 1.35);
                    if (totalCas > 0.005 || uMicroContrast > 0.002) {
                        vec2 tStep = uTexelSize * max(uCasRadius, 0.5);
                        vec3 cN = texture2D(sTex, clamp(uv - vec2(0.0, tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cS = texture2D(sTex, clamp(uv + vec2(0.0, tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cW = texture2D(sTex, clamp(uv - vec2(tStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cE = texture2D(sTex, clamp(uv + vec2(tStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cNW = texture2D(sTex, clamp(uv + vec2(-tStep.x, -tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cNE = texture2D(sTex, clamp(uv + vec2(tStep.x, -tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cSW = texture2D(sTex, clamp(uv + vec2(-tStep.x, tStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cSE = texture2D(sTex, clamp(uv + vec2(tStep.x, tStep.y), vec2(0.0), vec2(1.0))).rgb;

                        vec3 mnCross = min(min(min(cN, cS), min(cW, cE)), rgb);
                        vec3 mxCross = max(max(max(cN, cS), max(cW, cE)), rgb);
                        vec3 mnDiag = min(min(cNW, cNE), min(cSW, cSE));
                        vec3 mxDiag = max(max(cNW, cNE), max(cSW, cSE));
                        vec3 mnRGB = (mnCross + min(mnCross, mnDiag)) * 0.5;
                        vec3 mxRGB = (mxCross + max(mxCross, mxDiag)) * 0.5;

                        vec3 amp = sqrt(clamp(min(mnRGB, vec3(1.0) - mxRGB) / max(mxRGB, vec3(0.001)), 0.0, 1.0));
                        float peak = mix(-0.125, -0.22, clamp(totalCas, 0.0, 1.0));
                        vec3 w = amp * peak;
                        vec3 crossSum = cN + cS + cW + cE;
                        vec3 casRgb = (rgb + w * crossSum) / max(vec3(1.0) + 4.0 * w, vec3(0.001));
                        casRgb = clamp(casRgb, mnCross, mxCross);

                        vec3 localAvg = (crossSum * 2.0 + cNW + cNE + cSW + cSE) / 12.0;
                        vec3 detail = (rgb - localAvg) * (uMicroContrast + uSharpen * 0.85);
                        rgb = clamp(mix(rgb, casRgb, clamp(totalCas, 0.0, 1.0)) + detail, 0.0, 1.0);
                    }

                    if (uBloom > 0.005 || uSubjectGlow > 0.005) {
                        float gAmt = max(uBloom, uSubjectGlow * (1.0 - smoothstep(0.25, 0.85, centerDist)));
                        vec2 gStep = uTexelSize * 4.0;
                        vec3 gBlur = (
                            texture2D(sTex, clamp(uv + vec2(gStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb +
                            texture2D(sTex, clamp(uv - vec2(gStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb +
                            texture2D(sTex, clamp(uv + vec2(0.0, gStep.y), vec2(0.0), vec2(1.0))).rgb +
                            texture2D(sTex, clamp(uv - vec2(0.0, gStep.y), vec2(0.0), vec2(1.0))).rgb
                        ) * 0.25;
                        vec3 bright = max(gBlur - vec3(0.55), vec3(0.0));
                        rgb = clamp(rgb + bright * (gAmt * 1.35), 0.0, 1.0);
                    }

                    if (uNeonOutline > 0.005) {
                        vec2 eStep = uTexelSize * 2.2;
                        vec3 cL = texture2D(sTex, clamp(uv - vec2(eStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cR = texture2D(sTex, clamp(uv + vec2(eStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cU = texture2D(sTex, clamp(uv - vec2(0.0, eStep.y), vec2(0.0), vec2(1.0))).rgb;
                        vec3 cD = texture2D(sTex, clamp(uv + vec2(0.0, eStep.y), vec2(0.0), vec2(1.0))).rgb;
                        float edge = length(cR - cL) + length(cD - cU);
                        float subjMask = 1.0 - smoothstep(0.45, 1.05, centerDist);
                        float neon = smoothstep(0.22, 0.72, edge) * uNeonOutline * (0.45 + 0.55 * subjMask);
                        rgb = clamp(rgb + uNeonColor * neon * 1.15, 0.0, 1.0);
                    }

                    float liftAmt = max(0.0, uBrightness) + max(0.0, uContrast - 1.0) * 0.35 + max(0.0, uHighlight) * 0.6;
                    rgb = (rgb - 0.5) * uContrast + 0.5 + vec3(uBrightness * 1.15);

                    float luma0 = dot(clamp(rgb, 0.0, 1.0), vec3(0.2126, 0.7152, 0.0722));
                    if (abs(uHighlight) > 0.005) {
                        float hiMask = smoothstep(0.42, 0.98, luma0);
                        rgb += (rgb * 0.55 + 0.24) * (uHighlight * hiMask);
                    }
                    if (abs(uShadow) > 0.005) {
                        float shMask = 1.0 - smoothstep(0.02, 0.58, luma0);
                        if (uShadow > 0.0) {
                            rgb += vec3(uShadow * 0.36 * shMask);
                        } else {
                            rgb *= (1.0 + uShadow * 0.72 * shMask);
                        }
                    }
                    rgb = softRollOff(rgb, liftAmt);

                    if (abs(uWarmth) > 0.005) {
                        rgb.r += uWarmth * 0.22;
                        rgb.g += uWarmth * 0.05;
                        rgb.b -= uWarmth * 0.24;
                        rgb = clamp(rgb, 0.0, 1.0);
                    }
                    if (abs(uTint) > 0.005) {
                        rgb.g -= uTint * 0.14;
                        rgb.r += uTint * 0.07;
                        rgb.b += uTint * 0.07;
                        rgb = clamp(rgb, 0.0, 1.0);
                    }
                    if (abs(uHueShift) > 0.005) {
                        float hAng = uHueShift * 3.14159265;
                        float cH = cos(hAng);
                        float sH = sin(hAng);
                        vec3 k = vec3(0.57735, 0.57735, 0.57735);
                        rgb = clamp(rgb * cH + cross(k, rgb) * sH + k * dot(k, rgb) * (1.0 - cH), 0.0, 1.0);
                    }
                    if (uSplitTone > 0.005) {
                        float lumST = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                        float shW = (1.0 - smoothstep(0.08, 0.58, lumST)) * uSplitTone * 0.55;
                        float hiW = smoothstep(0.42, 0.92, lumST) * uSplitTone * 0.55;
                        if (dot(uShadowTint, vec3(1.0)) > 0.01) {
                            rgb = mix(rgb, rgb * (vec3(0.55) + uShadowTint * 0.90) + uShadowTint * 0.18, shW);
                        }
                        if (dot(uHighlightTint, vec3(1.0)) > 0.01) {
                            rgb = mix(rgb, rgb * (vec3(0.55) + uHighlightTint * 0.90) + uHighlightTint * 0.18, hiW);
                        }
                        rgb = clamp(rgb, 0.0, 1.0);
                    }

                    float luma1 = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = clamp(mix(vec3(luma1), rgb, uSaturation), 0.0, 1.0);

                    vec3 hsv = rgbToHsv(rgb);
                    float satGate = smoothstep(0.03, 0.16, hsv.y);
                    if (satGate > 0.001) {
                        float w0 = hueWeight(hsv.x, 0.000, 0.085);
                        float w1 = hueWeight(hsv.x, 0.083, 0.085);
                        float w2 = hueWeight(hsv.x, 0.167, 0.110);
                        float w3 = hueWeight(hsv.x, 0.333, 0.145);
                        float w4 = hueWeight(hsv.x, 0.500, 0.130);
                        float w5 = hueWeight(hsv.x, 0.667, 0.120);
                        float w6 = hueWeight(hsv.x, 0.778, 0.110);
                        float w7 = hueWeight(hsv.x, 0.889, 0.110);

                        float dH = w0 * uHslH0.x + w1 * uHslH0.y + w2 * uHslH0.z + w3 * uHslH0.w +
                                   w4 * uHslH1.x + w5 * uHslH1.y + w6 * uHslH1.z + w7 * uHslH1.w;
                        float dS = w0 * uHslS0.x + w1 * uHslS0.y + w2 * uHslS0.z + w3 * uHslS0.w +
                                   w4 * uHslS1.x + w5 * uHslS1.y + w6 * uHslS1.z + w7 * uHslS1.w;
                        float dL = w0 * uHslL0.x + w1 * uHslL0.y + w2 * uHslL0.z + w3 * uHslL0.w +
                                   w4 * uHslL1.x + w5 * uHslL1.y + w6 * uHslL1.z + w7 * uHslL1.w;

                        hsv.x = fract(hsv.x + dH * 0.14 * satGate);
                        hsv.y = clamp(hsv.y * (1.0 + dS * 0.95 * satGate), 0.0, 1.0);
                        hsv.z = clamp(hsv.z + dL * 0.42 * satGate, 0.0, 1.0);
                        rgb = hsvToRgb(hsv);
                    }

                    if (uCurvesEnabled > 0.5) {
                        rgb.r = evalCurve5(evalCurve5(rgb.r, uCurveM, uCurveEnd.x), uCurveR, uCurveEnd.y);
                        rgb.g = evalCurve5(evalCurve5(rgb.g, uCurveM, uCurveEnd.x), uCurveG, uCurveEnd.z);
                        rgb.b = evalCurve5(evalCurve5(rgb.b, uCurveM, uCurveEnd.x), uCurveB, uCurveEnd.w);
                    }

                    if (uLutStrength > 0.005 && uLutSize >= 2.0) {
                        vec3 lutRgb = sampleLut3D(rgb, uLutSize);
                        rgb = mix(rgb, lutRgb, clamp(uLutStrength, 0.0, 1.0));
                    }

                    if (uFade > 0.005) {
                        rgb = mix(rgb, vec3(0.14, 0.14, 0.16), uFade * 0.42);
                    }

                    float vigAmt = clamp(uVignette + uSpotlight * 0.85, 0.0, 1.3);
                    if (vigAmt > 0.005) {
                        float vig = smoothstep(0.32, 1.12, centerDist);
                        rgb *= (1.0 - vig * vigAmt * 0.85);
                    }

                    if (uGrain > 0.005) {
                        float n = (hash12(vQuadUv * 512.0 + vec2(uTime * 137.0, uTime * 71.0)) - 0.5) * uGrain * 0.22;
                        rgb = clamp(rgb + vec3(n), 0.0, 1.0);
                    }

                    if (uInvert > 0.005) {
                        rgb = mix(rgb, vec3(1.0) - rgb, uInvert);
                    }

                    gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), outAlpha);
                }
            """.trimIndent()

            programId = buildProgram(vShader, fShader)
            val photoFragShader = fShader
                .replace("#extension GL_OES_EGL_image_external : require", "")
                .replace("samplerExternalOES", "sampler2D")
            photoProgramId = buildProgram(vShader, photoFragShader)
            val pTex = IntArray(1)
            GLES20.glGenTextures(1, pTex, 0)
            photoTexId = pTex[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoTexId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val lTex = IntArray(1)
            GLES20.glGenTextures(1, lTex, 0)
            lutTexId = lTex[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, CubeLutEngine.neutralLutBitmap, 0)
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            textureId = tex[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)

            val needsOverlay = state.watermarkEnabled ||
                state.textClips.isNotEmpty() ||
                hasEffectsPlan ||
                state.captionText.isNotBlank() ||
                state.pipClips.isNotEmpty()
            if (needsOverlay) {
                initOverlayTexture(width, height)
            }
            if (hasGpuBlendedLayers && overlayTextureId != 0 && overlayBitmap != null && overlayCanvas != null) {
                initGpuBlendPipeline(width, height)
            }
        }

        private fun initGpuBlendPipeline(w: Int, h: Int) {
            if (w <= 0 || h <= 0) return
            blendProgramId = buildProgram(
                GpuBlendModeEngine.BLEND_VERTEX_SHADER,
                GpuBlendModeEngine.BLEND_FRAGMENT_SHADER
            )
            GLES20.glGenFramebuffers(2, blendFboIds, 0)
            GLES20.glGenTextures(2, blendFboTexIds, 0)
            var allOk = blendProgramId != 0
            for (i in 0 until 2) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blendFboTexIds[i])
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
                )
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blendFboIds[i])
                GLES20.glFramebufferTexture2D(
                    GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, blendFboTexIds[i], 0
                )
                if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                    allOk = false
                }
            }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            if (allOk) {
                blendFboReady = true
            } else {
                GLES20.glDeleteFramebuffers(2, blendFboIds, 0)
                GLES20.glDeleteTextures(2, blendFboTexIds, 0)
                blendFboIds[0] = 0; blendFboIds[1] = 0
                blendFboTexIds[0] = 0; blendFboTexIds[1] = 0
                blendFboReady = false
            }
        }

        private fun drawQuadWithTexture(texId: Int, vBuf: FloatBuffer, enablePremulBlend: Boolean) {
            if (enablePremulBlend) {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            } else {
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            GLES20.glUseProgram(overlayProgramId)
            val ovPos = GLES20.glGetAttribLocation(overlayProgramId, "aPos")
            val ovTex = GLES20.glGetAttribLocation(overlayProgramId, "aTex")
            vBuf.position(0)
            GLES20.glVertexAttribPointer(ovPos, 2, GLES20.GL_FLOAT, false, 16, vBuf)
            GLES20.glEnableVertexAttribArray(ovPos)
            vBuf.position(2)
            GLES20.glVertexAttribPointer(ovTex, 2, GLES20.GL_FLOAT, false, 16, vBuf)
            GLES20.glEnableVertexAttribArray(ovTex)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1i(uLoc(overlayProgramId, "sTex"), 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            if (enablePremulBlend) {
                GLES20.glDisable(GLES20.GL_BLEND)
            }
        }

        private fun runGpuBlendPass(baseTexId: Int, srcTexId: Int, targetFboId: Int, blendMode: String, opacity: Float = 1.0f) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, targetFboId)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glUseProgram(blendProgramId)
            val aPos = GLES20.glGetAttribLocation(blendProgramId, "aPos")
            val aTex = GLES20.glGetAttribLocation(blendProgramId, "aTex")
            fullScreenVertexBuffer.position(0)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, fullScreenVertexBuffer)
            GLES20.glEnableVertexAttribArray(aPos)
            fullScreenVertexBuffer.position(2)
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, fullScreenVertexBuffer)
            GLES20.glEnableVertexAttribArray(aTex)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, baseTexId)
            GLES20.glUniform1i(uLoc(blendProgramId, "uBaseTex"), 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTexId)
            GLES20.glUniform1i(uLoc(blendProgramId, "uSrcTex"), 1)
            GLES20.glUniform1i(uLoc(blendProgramId, "uBlendMode"), GpuBlendModeEngine.toShaderModeInt(blendMode))
            GLES20.glUniform1f(uLoc(blendProgramId, "uOpacity"), opacity.coerceIn(0f, 1f))
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }

        private var overlayBmpW: Int = 0
        private var overlayBmpH: Int = 0

        private fun initOverlayTexture(w: Int, h: Int) {
            // Supersample overlay & SaMuDub watermark canvas to >= 1080px long-edge so watermark & text stay 100% razor-sharp even on low-res video exports
            val longEdge = max(w, h).coerceAtLeast(1)
            val scaleFactor = when {
                longEdge < 1080 -> (1080f / longEdge.toFloat()).coerceAtMost(2.5f)
                longEdge > 2048 -> 2048f / longEdge.toFloat()
                else -> 1.0f
            }
            overlayBmpW = (w * scaleFactor).roundToInt().coerceIn(16, 2048)
            overlayBmpH = (h * scaleFactor).roundToInt().coerceIn(16, 2048)
            val bmp = Bitmap.createBitmap(overlayBmpW, overlayBmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            overlayBitmap = bmp
            overlayCanvas = canvas

            renderOverlayFrame(canvas, overlayBmpW, overlayBmpH, 0L)

            val overlayQuad = floatArrayOf(
                -1f, -1f, 0f, 1f,
                 1f, -1f, 1f, 1f,
                -1f,  1f, 0f, 0f,
                 1f,  1f, 1f, 0f
            )
            overlayVertexBuffer = ByteBuffer.allocateDirect(overlayQuad.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(overlayQuad)
                    position(0)
                }

            val ovVShader = """
                attribute vec4 aPos;
                attribute vec2 aTex;
                varying vec2 vTex;
                void main() {
                    gl_Position = aPos;
                    vTex = aTex;
                }
            """.trimIndent()
            val ovFShader = """
                precision mediump float;
                varying vec2 vTex;
                uniform sampler2D sTex;
                void main() {
                    gl_FragColor = texture2D(sTex, vTex);
                }
            """.trimIndent()
            overlayProgramId = buildProgram(ovVShader, ovFShader)

            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            overlayTextureId = tex[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)

            if (!hasDynamicOverlay) {
                bmp.recycle()
                overlayBitmap = null
                overlayCanvas = null
                watermarkLogo?.recycle()
                watermarkLogo = null
            }
        }

        private fun renderOverlayFrame(canvas: Canvas, w: Int, h: Int, globalTimeMs: Long) {
            renderEffectsBasePass(canvas, w, h, globalTimeMs, skipBlendedOverlays = false)
            if (state.pipClips.isNotEmpty()) {
                PipLayerRenderer.drawPipClips(
                    canvas = canvas,
                    context = context,
                    pipClips = state.pipClips,
                    globalTimeMs = globalTimeMs,
                    stageW = w.toFloat(),
                    stageH = h.toFloat()
                )
            }
            renderForegroundTextPass(canvas, w, h, globalTimeMs)
        }

        private fun renderEffectsBasePass(
            canvas: Canvas,
            w: Int,
            h: Int,
            globalTimeMs: Long,
            skipBlendedOverlays: Boolean
        ) {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            val activeCleanCutout = if (hasEffectsPlan) {
                state.activeEffectsPlan?.cutoutReveals?.lastOrNull { cut ->
                    (cut.revealStyle == "clean_person" || cut.revealStyle == "clean_background") &&
                        !cut.cachedCutoutPath.isNullOrBlank() &&
                        globalTimeMs in cut.startMs..(cut.startMs + cut.durationMs + 80L)
                }
            } else null
            if (activeCleanCutout != null) {
                // Draw chosen BG (black / solid / gradient / custom image) behind the HD cutout
                when (state.canvasBgMode) {
                    "solid_color" -> canvas.drawColor(state.canvasBgColorHex.toInt())
                    "gradient" -> {
                        val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = android.graphics.LinearGradient(
                                0f, 0f, w.toFloat(), h.toFloat(),
                                state.canvasBgColorHex.toInt(),
                                state.canvasBgGradientEndHex.toInt(),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                        }
                        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), gp)
                    }
                    "image" -> {
                        val bgBmp = SubjectCutoutEngine.loadBackgroundBitmap(context, state.canvasBgImageUri)
                        if (bgBmp != null && !bgBmp.isRecycled) {
                            val bgScale = maxOf(w.toFloat() / bgBmp.width.coerceAtLeast(1), h.toFloat() / bgBmp.height.coerceAtLeast(1))
                            val dw = bgBmp.width * bgScale
                            val dh = bgBmp.height * bgScale
                            val left = (w - dw) * 0.5f
                            val top = (h - dh) * 0.5f
                            canvas.drawBitmap(bgBmp, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
                        } else {
                            canvas.drawColor(Color.BLACK)
                        }
                    }
                    else -> canvas.drawColor(Color.BLACK)
                }
                val cutBmp = SubjectCutoutEngine.loadCutoutFrameAt(
                    activeCleanCutout.cachedCutoutPath,
                    (globalTimeMs - activeCleanCutout.startMs).coerceAtLeast(0L)
                )
                if (cutBmp != null && !cutBmp.isRecycled) {
                    val adj = VideoAdjustEngine.resolveAtTime(state, globalTimeMs)
                    val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        if (!adj.isNeutral()) {
                            colorFilter = android.graphics.ColorMatrixColorFilter(VideoAdjustEngine.buildFallbackColorMatrix(adj))
                        }
                    }
                    canvas.drawBitmap(cutBmp, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), cutPaint)
                }
            }
            val hasDepthCutouts = hasEffectsPlan && (state.activeEffectsPlan?.cutoutReveals?.isNotEmpty() == true)
            val behindTexts = if (hasDepthCutouts) {
                state.textClips.filter { it.zOrder == "behind_subject" }.sortedBy { it.laneIndex }
            } else {
                emptyList()
            }
            if (hasEffectsPlan) {
                val fxEval = EffectsMotionEngine.evaluate(state.activeEffectsPlan, globalTimeMs)
                EffectsMotionEngine.drawEffectsCanvasOverlay(
                    canvas = canvas,
                    eval = fxEval,
                    w = w.toFloat(),
                    h = h.toFloat(),
                    plan = state.activeEffectsPlan,
                    globalTimeMs = globalTimeMs,
                    behindTextClips = behindTexts,
                    skipBlendedOverlays = skipBlendedOverlays
                )
            }
        }

        private fun renderForegroundTextPass(canvas: Canvas, w: Int, h: Int, globalTimeMs: Long) {
            val hasDepthCutouts = hasEffectsPlan && (state.activeEffectsPlan?.cutoutReveals?.isNotEmpty() == true)
            if (state.captionText.isNotBlank()) {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = max(16f, h * 0.048f)
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                val textWidth = textPaint.measureText(state.captionText).coerceAtMost(w * 0.88f)
                val boxPadX = max(18f, w * 0.03f)
                val boxPadY = max(10f, h * 0.018f)
                val centerY = h * 0.89f
                val rect = RectF(
                    (w / 2f) - (textWidth / 2f) - boxPadX,
                    centerY - textPaint.textSize - boxPadY * 0.6f,
                    (w / 2f) + (textWidth / 2f) + boxPadX,
                    centerY + boxPadY
                )
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(205, 10, 14, 20)
                }
                val corner = max(10f, h * 0.02f)
                canvas.drawRoundRect(rect, corner, corner, pillPaint)
                canvas.drawText(state.captionText, w / 2f, centerY, textPaint)
            }

            if (state.textClips.isNotEmpty()) {
                val sorted = (if (hasDepthCutouts) state.textClips.filter { it.zOrder != "behind_subject" } else state.textClips)
                    .sortedBy { it.laneIndex }
                for (clip in sorted) {
                    TextClipRenderer.drawTextClip(
                        canvas = canvas,
                        clip = clip,
                        stageWidth = w.toFloat(),
                        stageHeight = h.toFloat(),
                        globalTimeMs = globalTimeMs
                    )
                }
            }

            if (state.stickyClips.isNotEmpty()) {
                for (sc in state.stickyClips.sortedBy { it.laneIndex }) {
                    StickyClipRenderer.drawStickyClip(
                        canvas = canvas,
                        clip = sc,
                        stageWidth = w.toFloat(),
                        stageHeight = h.toFloat(),
                        globalTimeMs = globalTimeMs
                    )
                }
            }

            if (state.watermarkEnabled) {
                TextClipRenderer.drawSaMuDubWatermark(
                    canvas = canvas,
                    state = state,
                    logoBitmap = null,
                    stageWidth = w.toFloat(),
                    stageHeight = h.toFloat(),
                    globalTimeMs = globalTimeMs
                )
            }
        }

        fun updateSourceAspectRatio(newRatio: Float, clip: VideoClipItem? = null) {
            currentClip = clip
            val flipX = if (state.flipHorizontal xor (clip?.flipX == true)) -1f else 1f
            val flipY = if (clip?.flipY == true) -1f else 1f
            val rot = ((state.rotationDeg % 360) + 360) % 360
            val outRatio = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 4.0f)
            val safeVidRatio = newRatio.coerceIn(0.1f, 4.0f)
            val hasCrop = state.hasActiveCrop()
            val cw = if (hasCrop) (state.cropRight - state.cropLeft).coerceIn(0.05f, 1f) else 1f
            val ch = if (hasCrop) (state.cropBottom - state.cropTop).coerceIn(0.05f, 1f) else 1f
            val cx = if (hasCrop) ((state.cropLeft + state.cropRight) * 0.5f) - 0.5f else 0f
            val cy = if (hasCrop) ((state.cropTop + state.cropBottom) * 0.5f) - 0.5f else 0f
            val effVidRatio = (safeVidRatio * (cw / ch)).coerceIn(0.1f, 4.0f)

            val clipFitMode = clip?.canvasFitMode ?: "fit"
            val clipZoom = clip?.canvasZoom ?: 1.0f
            val clipPanX = clip?.canvasPanX ?: 0f
            val clipPanY = clip?.canvasPanY ?: 0f
            val clipRotDeg = clip?.canvasRotationDeg ?: 0f

            val isFitMode = clipFitMode == "fit"
            val fillScaleX = if (isFitMode) {
                if (effVidRatio < outRatio) (effVidRatio / outRatio) else 1.0f
            } else {
                if (effVidRatio > outRatio) (effVidRatio / outRatio) else 1.0f
            }
            val fillScaleY = if (isFitMode) {
                if (effVidRatio > outRatio) (outRatio / effVidRatio) else 1.0f
            } else {
                if (effVidRatio < outRatio) (outRatio / effVidRatio) else 1.0f
            }
            val userZoom = clipZoom.coerceIn(0.1f, 5.0f)
            val sx = (fillScaleX * userZoom) / cw
            val sy = (fillScaleY * userZoom) / ch
            val tx = (clipPanX.coerceIn(-1.5f, 1.5f) * 2f) + (-cx * 2f * sx * flipX)
            val ty = (-clipPanY.coerceIn(-1.5f, 1.5f) * 2f) + (cy * 2f * sy)
            val totalRotRad = Math.toRadians((rot.toDouble() + clipRotDeg.toDouble()))
            val cosR = kotlin.math.cos(totalRotRad).toFloat()
            val sinR = kotlin.math.sin(totalRotRad).toFloat()

            fun tPos(rawX: Float, rawY: Float): Pair<Float, Float> {
                val lx = (rawX * flipX * sx) * outRatio
                val ly = (rawY * flipY * sy)
                val rx = (lx * cosR + ly * sinR) / outRatio
                val ry = (-lx * sinR + ly * cosR)
                return Pair(rx + tx, ry + ty)
            }
            clipScaleX = flipX * sx
            clipScaleY = flipY * sy
            mtClipPanX = tx
            mtClipPanY = ty
            clipRotCos = cosR
            clipRotSin = sinR

            val bl = tPos(-1f, -1f)
            val br = tPos(1f, -1f)
            val tl = tPos(-1f, 1f)
            val tr = tPos(1f, 1f)
            val verts = floatArrayOf(
                bl.first, bl.second, 0f, 0f,
                br.first, br.second, 1f, 0f,
                tl.first, tl.second, 0f, 1f,
                tr.first, tr.second, 1f, 1f
            )
            vertexBuffer = ByteBuffer.allocateDirect(verts.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(verts)
            vertexBuffer.position(0)
        }

        fun drawFrame(stMatrix: FloatArray, globalTimeMs: Long = 0L, photoBitmap: Bitmap? = null, external2dTexId: Int = 0, stab: StabilizeFrameTransform = StabilizeFrameTransform.IDENTITY) {
            val useGpuBlendFbo = blendFboReady && overlayBitmap != null && overlayCanvas != null && overlayVertexBuffer != null && overlayTextureId != 0
            if (useGpuBlendFbo) {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blendFboIds[0])
                GLES20.glViewport(0, 0, width, height)
            }
            if (state.canvasBgMode == "solid_color") {
                val c = state.canvasBgColorHex.toInt()
                GLES20.glClearColor(
                    android.graphics.Color.red(c) / 255f,
                    android.graphics.Color.green(c) / 255f,
                    android.graphics.Color.blue(c) / 255f,
                    1f
                )
            } else {
                GLES20.glClearColor(0f, 0f, 0f, 1f)
            }
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            val isPhotoFrame = photoBitmap != null
            val use2dShader = isPhotoFrame || external2dTexId != 0
            val activeProg = if (use2dShader) photoProgramId else programId
            GLES20.glUseProgram(activeProg)

            val aPos = GLES20.glGetAttribLocation(activeProg, "aPos")
            val aTex = GLES20.glGetAttribLocation(activeProg, "aTex")
            val uMat = GLES20.glGetUniformLocation(activeProg, "uTexMatrix")
            val adj = if (hasTimeAdjustmentLayers) VideoAdjustEngine.resolveAtTime(state, globalTimeMs) else cachedAdj

            val fxPre = if (hasEffectsPlan) EffectsMotionEngine.evaluate(state.activeEffectsPlan, globalTimeMs) else EffectsMotionEngine.NEUTRAL
            val activeVBuf = if (fxPre.motionTile || state.canvasMirrorEdges) fullScreenVertexBuffer else vertexBuffer

            activeVBuf.position(0)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, activeVBuf)
            GLES20.glEnableVertexAttribArray(aPos)

            activeVBuf.position(2)
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, activeVBuf)
            GLES20.glEnableVertexAttribArray(aTex)

            GLES20.glUniformMatrix4fv(uMat, 1, false, stMatrix, 0)
            GLES20.glUniform2f(uLoc(activeProg, "uTexelSize"), texelW, texelH)
            GLES20.glUniform1f(uLoc(activeProg, "uBrightness"), (adj.brightness + fxPre.adjBrightness).coerceIn(-0.8f, 0.8f))
            GLES20.glUniform1f(uLoc(activeProg, "uContrast"), (adj.contrast * fxPre.adjContrastMul).coerceIn(0.3f, 2.5f))
            GLES20.glUniform1f(uLoc(activeProg, "uWarmth"), (adj.warmth + fxPre.adjWarmth).coerceIn(-1f, 1f))
            GLES20.glUniform1f(uLoc(activeProg, "uSaturation"), (adj.saturation * fxPre.adjSaturationMul).coerceIn(0f, 2.6f))
            GLES20.glUniform1f(uLoc(activeProg, "uHighlight"), (adj.highlight + fxPre.adjHighlight).coerceIn(-1f, 1f))
            GLES20.glUniform1f(uLoc(activeProg, "uShadow"), (adj.shadow + fxPre.adjShadow).coerceIn(-1f, 1f))
            GLES20.glUniform1f(uLoc(activeProg, "uVignette"), max(adj.vignette, fxPre.adjVignette).coerceIn(0f, 1f))
            val minDim = min(width, height)
            val tierCasStrength = when {
                minDim <= 480 -> 0.82f   // 480p -> 720p perceived crispness
                minDim <= 720 -> 0.72f   // 720p -> 1080p perceived crispness
                minDim <= 1080 -> 0.62f  // 1080p -> 2K perceived crispness
                else -> 0.52f            // 2K -> 4K perceived crispness
            }
            val tierCasRadius = when {
                minDim <= 480 -> 0.90f
                minDim <= 720 -> 0.85f
                minDim <= 1080 -> 0.78f
                else -> 0.72f
            }
            val tierMicroContrast = when {
                minDim <= 480 -> 0.24f
                minDim <= 720 -> 0.20f
                minDim <= 1080 -> 0.17f
                else -> 0.14f
            }
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uSharpen"), max(adj.sharpness, fxPre.adjSharpen).coerceIn(0f, 1f))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uCasStrength"), tierCasStrength)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uCasRadius"), tierCasRadius)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uMicroContrast"), tierMicroContrast)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(activeProg, "uHslH0"), adj.hslH[0], adj.hslH[1], adj.hslH[2], adj.hslH[3])
            GLES20.glUniform4f(GLES20.glGetUniformLocation(activeProg, "uHslH1"), adj.hslH[4], adj.hslH[5], adj.hslH[6], adj.hslH[7])
            GLES20.glUniform4f(GLES20.glGetUniformLocation(activeProg, "uHslS0"), adj.hslS[0], adj.hslS[1], adj.hslS[2], adj.hslS[3])
            GLES20.glUniform4f(GLES20.glGetUniformLocation(activeProg, "uHslS1"), adj.hslS[4], adj.hslS[5], adj.hslS[6], adj.hslS[7])
            GLES20.glUniform4f(uLoc(activeProg, "uHslL0"), adj.hslL[0], adj.hslL[1], adj.hslL[2], adj.hslL[3])
            GLES20.glUniform4f(uLoc(activeProg, "uHslL1"), adj.hslL[4], adj.hslL[5], adj.hslL[6], adj.hslL[7])
            GLES20.glUniform1f(uLoc(activeProg, "uCurvesEnabled"), if (adj.hasCurves) 1f else 0f)
            GLES20.glUniform4f(uLoc(activeProg, "uCurveM"), adj.curveMaster[0], adj.curveMaster[1], adj.curveMaster[2], adj.curveMaster[3])
            GLES20.glUniform4f(uLoc(activeProg, "uCurveR"), adj.curveRed[0], adj.curveRed[1], adj.curveRed[2], adj.curveRed[3])
            GLES20.glUniform4f(uLoc(activeProg, "uCurveG"), adj.curveGreen[0], adj.curveGreen[1], adj.curveGreen[2], adj.curveGreen[3])
            GLES20.glUniform4f(uLoc(activeProg, "uCurveB"), adj.curveBlue[0], adj.curveBlue[1], adj.curveBlue[2], adj.curveBlue[3])
            GLES20.glUniform4f(uLoc(activeProg, "uCurveEnd"), adj.curveMaster[4], adj.curveRed[4], adj.curveGreen[4], adj.curveBlue[4])
            GLES20.glUniform1i(uLoc(activeProg, "sTex"), 0)
            GLES20.glUniform1i(uLoc(activeProg, "uLutTex"), 1)
            val reqLutPath = if (!adj.lutPath.isNullOrBlank() && adj.lutStrength > 0.005f) adj.lutPath else null
            if (reqLutPath != null) {
                if (reqLutPath != lastUploadedLutPath) {
                    val atlas = CubeLutEngine.loadLutAtlas(reqLutPath)
                    if (atlas != null && lutTexId != 0) {
                        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
                        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, atlas.bitmap, 0)
                        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                        lastUploadedLutPath = reqLutPath
                        lastUploadedLutSize = atlas.size.toFloat()
                    } else {
                        lastUploadedLutSize = 0f
                    }
                }
                GLES20.glUniform1f(uLoc(activeProg, "uLutSize"), lastUploadedLutSize)
                GLES20.glUniform1f(uLoc(activeProg, "uLutStrength"), if (lastUploadedLutSize >= 2f) adj.lutStrength.coerceIn(0f, 1f) else 0f)
            } else {
                GLES20.glUniform1f(uLoc(activeProg, "uLutSize"), 0f)
                GLES20.glUniform1f(uLoc(activeProg, "uLutStrength"), 0f)
            }

            val fx = fxPre
            val totalRotDeg = fx.rotationDeg + stab.rotDeg
            val fxRad = (-totalRotDeg * PI / 180.0)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uFxScale"), fx.scale * stab.scale)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(activeProg, "uFxPan"), (fx.panX + stab.panX) * 2f, -(fx.panY + stab.panY) * 2f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uFxRotCos"), cos(fxRad).toFloat())
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uFxRotSin"), sin(fxRad).toFloat())
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uAspect"), (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.2f, 4f))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uTime"), fx.timeSec)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uRgbSplit"), fx.rgbSplit)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uGlitch"), fx.glitch)
            // Smooth Slow-Mo now uses real GPU OpticalFlowGlPipeline frame synthesis (zero artificial blur!)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uRadialBlur"), fx.radialBlur)
            val fxAspect = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.2f, 4f)
            val fxSc = fx.scale * stab.scale
            val fxPx = (fx.panX + stab.panX) * 2f
            val fxPy = -(fx.panY + stab.panY) * 2f
            val fxCos = cos(fxRad).toFloat()
            val fxSin = sin(fxRad).toFloat()
            val tiltRad = fx.tiltDeg.coerceIn(-75f, 75f) * PI / 180.0
            val rotYRad = fx.rotateYDeg.coerceIn(-75f, 75f) * PI / 180.0
            val perspFovRad = fx.perspectiveFov.coerceIn(20f, 110f) * PI / 180.0
            val perspDist = (1.0 / kotlin.math.tan(perspFovRad * 0.5).coerceAtLeast(0.15)).toFloat()
            GLES20.glUniform1f(uLoc(activeProg, "uTiltCos"), cos(tiltRad).toFloat())
            GLES20.glUniform1f(uLoc(activeProg, "uTiltSin"), sin(tiltRad).toFloat())
            GLES20.glUniform1f(uLoc(activeProg, "uRotYCos"), cos(rotYRad).toFloat())
            GLES20.glUniform1f(uLoc(activeProg, "uRotYSin"), sin(rotYRad).toFloat())
            GLES20.glUniform1f(uLoc(activeProg, "uPerspDist"), perspDist)
            GLES20.glUniform1f(uLoc(activeProg, "uMotionTileVs"), if (fx.motionTile || state.canvasMirrorEdges) 1f else 0f)
            GLES20.glUniform1f(uLoc(activeProg, "uMtEnabled"), if (fx.motionTile || state.canvasMirrorEdges) 1f else 0f)
            GLES20.glUniform1f(uLoc(activeProg, "uMtMirror"), if (state.canvasMirrorEdges || fx.motionTileMirror) 1f else 0f)
            GLES20.glUniformMatrix4fv(uLoc(activeProg, "uMtTexMatrix"), 1, false, stMatrix, 0)
            GLES20.glUniform1f(uLoc(activeProg, "uMtFxScale"), fxSc)
            GLES20.glUniform2f(uLoc(activeProg, "uMtFxPan"), fxPx, fxPy)
            GLES20.glUniform1f(uLoc(activeProg, "uMtFxRotCos"), fxCos)
            GLES20.glUniform1f(uLoc(activeProg, "uMtFxRotSin"), fxSin)
            GLES20.glUniform1f(uLoc(activeProg, "uMtAspect"), fxAspect)
            GLES20.glUniform2f(uLoc(activeProg, "uClipScale"), clipScaleX, clipScaleY)
            GLES20.glUniform2f(uLoc(activeProg, "uClipPan"), mtClipPanX, mtClipPanY)
            GLES20.glUniform1f(uLoc(activeProg, "uClipRotCos"), clipRotCos)
            GLES20.glUniform1f(uLoc(activeProg, "uClipRotSin"), clipRotSin)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uMotionBlur"), fx.motionBlur)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uMotionBlurAngle"), fx.motionBlurAngleRad)
            GLES20.glUniform1f(uLoc(activeProg, "uSpinBlur"), fx.spinBlur)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uGlitchSlice"), fx.glitchSliceScale)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uRgbOffset"), fx.rgbOffsetMul)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uDefocus"), fx.defocus)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uInvert"), fx.invertFlash)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uGhostEcho"), fx.ghostEcho)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uStretch"), fx.stretchReveal)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uCrtBars"), fx.crtBars)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uToonShade"), fx.toonShade)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uBloom"), fx.bloom)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uRipple"), fx.ripple)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uFade"), fx.fade)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uGrain"), fx.grain)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uTint"), fx.tint)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uBgBlur"), fx.bgBlur)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uSpotlight"), fx.darkSpotlight)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uNeonOutline"), fx.neonOutline)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(activeProg, "uNeonColor"), fx.neonR, fx.neonG, fx.neonB)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uSubjectGlow"), fx.subjectGlow)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uHueShift"), fx.hueShift)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uSplitTone"), fx.splitToneStrength)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(activeProg, "uShadowTint"), fx.shadowTintR, fx.shadowTintG, fx.shadowTintB)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(activeProg, "uHighlightTint"), fx.highlightTintR, fx.highlightTintG, fx.highlightTintB)

            val clipChromaOn = currentClip?.chromaKeyEnabled == true
            val ckHex = (currentClip?.chromaKeyColorHex ?: 0xFF00FF00L).toInt()
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uChromaEnabled"), if (clipChromaOn) 1f else 0f)
            GLES20.glUniform3f(
                GLES20.glGetUniformLocation(activeProg, "uChromaKeyRgb"),
                android.graphics.Color.red(ckHex) / 255f,
                android.graphics.Color.green(ckHex) / 255f,
                android.graphics.Color.blue(ckHex) / 255f
            )
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uChromaStrength"), currentClip?.chromaKeyStrength ?: 0.36f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uChromaFeather"), currentClip?.chromaKeyFeather ?: 0.22f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uChromaShadow"), currentClip?.chromaKeyShadow ?: 0.35f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(activeProg, "uChromaSpill"), currentClip?.chromaKeySpill ?: 0.55f)

            // If Chroma Key is enabled with a Gradient or Custom Image BG, draw BG behind the keyed quad first!
            if (clipChromaOn && (state.canvasBgMode == "gradient" || state.canvasBgMode == "image") && overlayProgramId != 0 && overlayVertexBuffer != null) {
                if (bgTextureId == 0) {
                    val bgBmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
                    val bgCvs = Canvas(bgBmp)
                    if (state.canvasBgMode == "gradient") {
                        val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = android.graphics.LinearGradient(
                                0f, 0f, bgBmp.width.toFloat(), bgBmp.height.toFloat(),
                                state.canvasBgColorHex.toInt(), state.canvasBgGradientEndHex.toInt(),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                        }
                        bgCvs.drawRect(0f, 0f, bgBmp.width.toFloat(), bgBmp.height.toFloat(), gp)
                    } else {
                        val imgBmp = SubjectCutoutEngine.loadBackgroundBitmap(context, state.canvasBgImageUri)
                        if (imgBmp != null && !imgBmp.isRecycled) {
                            val sc = maxOf(bgBmp.width.toFloat() / imgBmp.width.coerceAtLeast(1), bgBmp.height.toFloat() / imgBmp.height.coerceAtLeast(1))
                            val dw = imgBmp.width * sc
                            val dh = imgBmp.height * sc
                            bgCvs.drawBitmap(imgBmp, null, RectF((bgBmp.width - dw) * 0.5f, (bgBmp.height - dh) * 0.5f, (bgBmp.width + dw) * 0.5f, (bgBmp.height + dh) * 0.5f), Paint(Paint.FILTER_BITMAP_FLAG))
                        } else {
                            bgCvs.drawColor(Color.BLACK)
                        }
                    }
                    val tArr = IntArray(1)
                    GLES20.glGenTextures(1, tArr, 0)
                    bgTextureId = tArr[0]
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTextureId)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bgBmp, 0)
                    bgBmp.recycle()
                }
                if (bgTextureId != 0) {
                    val ovBufBg = overlayVertexBuffer!!
                    GLES20.glUseProgram(overlayProgramId)
                    val bp = GLES20.glGetAttribLocation(overlayProgramId, "aPos")
                    val bt = GLES20.glGetAttribLocation(overlayProgramId, "aTex")
                    ovBufBg.position(0)
                    GLES20.glVertexAttribPointer(bp, 2, GLES20.GL_FLOAT, false, 16, ovBufBg)
                    GLES20.glEnableVertexAttribArray(bp)
                    ovBufBg.position(2)
                    GLES20.glVertexAttribPointer(bt, 2, GLES20.GL_FLOAT, false, 16, ovBufBg)
                    GLES20.glEnableVertexAttribArray(bt)
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTextureId)
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                    // Restore main video shader & vertex attribs
                    GLES20.glUseProgram(activeProg)
                    vertexBuffer.position(0)
                    GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
                    GLES20.glEnableVertexAttribArray(aPos)
                    vertexBuffer.position(2)
                    GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
                    GLES20.glEnableVertexAttribArray(aTex)
                }
            }
            if (clipChromaOn) {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            }

            if (lutTexId != 0) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
            }
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            if (external2dTexId != 0) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, external2dTexId)
            } else if (isPhotoFrame && photoBitmap != null) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoTexId)
                if (lastUploadedPhoto !== photoBitmap) {
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, photoBitmap, 0)
                    lastUploadedPhoto = photoBitmap
                }
            } else {
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            }
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            if (clipChromaOn) {
                GLES20.glDisable(GLES20.GL_BLEND)
            }

            val ovBuf = overlayVertexBuffer
            if (useGpuBlendFbo && ovBuf != null) {
                val bmp = overlayBitmap!!
                val cvs = overlayCanvas!!
                var curIdx = 0

                // Pass 1: Effects canvas layers excluding true-blended overlays
                if (hasEffectsPlan) {
                    renderEffectsBasePass(cvs, bmp.width, bmp.height, globalTimeMs, skipBlendedOverlays = true)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
                    GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blendFboIds[curIdx])
                    GLES20.glViewport(0, 0, width, height)
                    drawQuadWithTexture(overlayTextureId, ovBuf, enablePremulBlend = true)

                    // Pass 2: True GPU Shader Blend for each active blended overlay layer
                    val blendedOvs = EffectsMotionEngine.collectActiveBlendedOverlays(state.activeEffectsPlan, globalTimeMs)
                    if (blendedOvs.isNotEmpty()) {
                        val beatPulse = ProceduralOverlayRenderer.computeBeatPulseForPlan(state.activeEffectsPlan, globalTimeMs)
                        for (ov in blendedOvs) {
                            cvs.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                            val drew = ProceduralOverlayRenderer.drawSingleOverlayLayer(
                                canvas = cvs,
                                layer = ov,
                                beatPulse = beatPulse,
                                globalTimeMs = globalTimeMs,
                                w = bmp.width.toFloat(),
                                h = bmp.height.toFloat(),
                                forceNormalBlend = true
                            )
                            if (drew) {
                                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
                                GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
                                val nextIdx = 1 - curIdx
                                runGpuBlendPass(blendFboTexIds[curIdx], overlayTextureId, blendFboIds[nextIdx], ov.blendMode, 1.0f)
                                curIdx = nextIdx
                            }
                        }
                    }
                }

                // Pass 3: PiP clips in exact Z-order (True GPU Blend shader for non-normal modes, SRC_OVER for normal)
                for (pc in state.pipClips) {
                    if (!PipEffectsRuntime.isPipActiveAt(pc, globalTimeMs)) continue
                    cvs.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    val drew = PipLayerRenderer.drawSinglePipClip(
                        canvas = cvs,
                        context = context,
                        rawClip = pc,
                        globalTimeMs = globalTimeMs,
                        stageW = bmp.width.toFloat(),
                        stageH = bmp.height.toFloat(),
                        preferCachedVideoOnly = false,
                        forceNormalBlend = true
                    )
                    if (drew) {
                        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
                        GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
                        if (GpuBlendModeEngine.isTrueBlend(pc.blendMode)) {
                            val nextIdx = 1 - curIdx
                            runGpuBlendPass(blendFboTexIds[curIdx], overlayTextureId, blendFboIds[nextIdx], pc.blendMode, 1.0f)
                            curIdx = nextIdx
                        } else {
                            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blendFboIds[curIdx])
                            GLES20.glViewport(0, 0, width, height)
                            drawQuadWithTexture(overlayTextureId, ovBuf, enablePremulBlend = true)
                        }
                    }
                }

                // Pass 4: Foreground caption, text clips, and watermark
                val hasFg = state.captionText.isNotBlank() || state.textClips.isNotEmpty() || state.watermarkEnabled
                if (hasFg) {
                    cvs.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    renderForegroundTextPass(cvs, bmp.width, bmp.height, globalTimeMs)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
                    GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blendFboIds[curIdx])
                    GLES20.glViewport(0, 0, width, height)
                    drawQuadWithTexture(overlayTextureId, ovBuf, enablePremulBlend = true)
                }

                // Final Blit from composited FBO to output encoder surface
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                GLES20.glViewport(0, 0, width, height)
                drawQuadWithTexture(blendFboTexIds[curIdx], fullScreenVertexBuffer, enablePremulBlend = false)
            } else if (overlayTextureId != 0 && overlayProgramId != 0 && ovBuf != null) {
                if (hasDynamicOverlay) {
                    val bmp = overlayBitmap
                    val cvs = overlayCanvas
                    val ovSig = computeOverlaySignature(globalTimeMs)
                    if (bmp != null && cvs != null && !bmp.isRecycled && ovSig != lastOverlaySig) {
                        lastOverlaySig = ovSig
                        renderOverlayFrame(cvs, bmp.width, bmp.height, globalTimeMs)
                        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
                        GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
                    }
                }
                drawQuadWithTexture(overlayTextureId, ovBuf, enablePremulBlend = true)
            }
        }

        fun release() {
            overlayBitmap?.recycle()
            overlayBitmap = null
            overlayCanvas = null
            watermarkLogo?.recycle()
            watermarkLogo = null
            if (blendFboReady) {
                GLES20.glDeleteFramebuffers(2, blendFboIds, 0)
                GLES20.glDeleteTextures(2, blendFboTexIds, 0)
                blendFboIds[0] = 0; blendFboIds[1] = 0
                blendFboTexIds[0] = 0; blendFboTexIds[1] = 0
                blendFboReady = false
            }
            if (blendProgramId != 0) {
                GLES20.glDeleteProgram(blendProgramId)
                blendProgramId = 0
            }
            if (lutTexId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(lutTexId), 0)
                lutTexId = 0
            }
            if (overlayTextureId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(overlayTextureId), 0)
                overlayTextureId = 0
            }
            if (textureId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            }
        }
    }

    private class BitmapFrameGlRenderer {
        private val textureId: Int
        private val programId: Int
        private val vertexBuffer: FloatBuffer

        init {
            val quad = floatArrayOf(
                -1f, -1f, 0f, 1f,
                 1f, -1f, 1f, 1f,
                -1f,  1f, 0f, 0f,
                 1f,  1f, 1f, 0f
            )
            vertexBuffer = ByteBuffer.allocateDirect(quad.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(quad)
                    position(0)
                }

            val vShader = """
                attribute vec4 aPos;
                attribute vec2 aTex;
                varying vec2 vTex;
                void main() {
                    gl_Position = aPos;
                    vTex = aTex;
                }
            """.trimIndent()

            val fShader = """
                precision mediump float;
                varying vec2 vTex;
                uniform sampler2D sTex;
                void main() {
                    gl_FragColor = texture2D(sTex, vTex);
                }
            """.trimIndent()

            programId = buildProgram(vShader, fShader)
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            textureId = tex[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        }

        fun drawBitmap(bmp: Bitmap) {
            GLES20.glUseProgram(programId)
            val aPos = GLES20.glGetAttribLocation(programId, "aPos")
            val aTex = GLES20.glGetAttribLocation(programId, "aTex")

            vertexBuffer.position(0)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
            GLES20.glEnableVertexAttribArray(aPos)

            vertexBuffer.position(2)
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
            GLES20.glEnableVertexAttribArray(aTex)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
    }

    private fun buildProgram(vSrc: String, fSrc: String): Int {
        val vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER).also {
            GLES20.glShaderSource(it, vSrc)
            GLES20.glCompileShader(it)
        }
        val fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER).also {
            GLES20.glShaderSource(it, fSrc)
            GLES20.glCompileShader(it)
        }
        return GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
    }
}
