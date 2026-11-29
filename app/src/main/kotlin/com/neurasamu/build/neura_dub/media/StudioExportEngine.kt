package com.neurasamu.build.neura_dub.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SurfaceTexture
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
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.neurasamu.build.neura_dub.audio.StudioDspEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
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
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object StudioExportEngine {

    private const val SAMPLE_RATE = 44100
    private const val TIMEOUT_US = 10_000L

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

        onProgress(0.04f, "Preparing multi-track audio mix & studio DSP...")
        currentCoroutineContext().ensureActive()

        val mixedPcm = buildMixedPcmTrack(
            context = context,
            project = project,
            state = state,
            onSubProgress = { p -> onProgress(0.04f + p * 0.24f, "Mixing BGM & stacked voice lanes...") }
        )
        currentCoroutineContext().ensureActive()

        if (settings.format.isAudioOutput) {
            if (settings.format == ExportFormat.VIDEO_TO_AUDIO_WAV || settings.format == ExportFormat.AUDIO_WAV) {
                onProgress(0.55f, "Writing lossless 16-bit PCM WAV...")
                writePcmToWavFile(tempOutFile, mixedPcm, SAMPLE_RATE)
                onProgress(0.88f, "Publishing WAV to Music/SaMuDub...")
            } else {
                onProgress(0.45f, "Encoding hardware AAC (M4A)...")
                encodePcmToAacM4a(tempOutFile, mixedPcm, SAMPLE_RATE) { p ->
                    onProgress(0.45f + p * 0.43f, "Encoding hardware AAC (${(p * 100).roundToInt()}%)...")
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
            val durationMs = ((mixedPcm.size.toLong() * 1000L) / SAMPLE_RATE).coerceAtLeast(1000L)
            return@withContext ExportResult(
                outputUriString = savedUri.toString(),
                fileName = finalFileName,
                displayLocation = "Music/SaMuDub/$finalFileName",
                format = settings.format,
                resolutionLabel = "44.1kHz Studio Audio",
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

            onProgress(0.30f, "Initializing hardware H.264 encoder (${outWidth}x${outHeight} @ ${targetFps}fps)...")

            val primaryVideoUri = project.effectiveVideoClips().firstOrNull { !it.uriString.isNullOrBlank() }?.uriString
                ?: project.mediaUri

            if (!primaryVideoUri.isNullOrBlank()) {
                transcodeGalleryVideoWithAudio(
                    context = context,
                    sourceUri = Uri.parse(primaryVideoUri),
                    project = project,
                    state = state,
                    mixedPcm = mixedPcm,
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
                    mixedPcm = mixedPcm,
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
            val totalDurMs = (project.effectiveTotalDurationMs() / state.playbackSpeed).toLong().coerceAtLeast(1000L)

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

    private suspend fun buildMixedPcmTrack(
        context: Context,
        project: StudioProject,
        state: EditSnapshot,
        onSubProgress: (Float) -> Unit
    ): ShortArray {
        val totalDurationSec = ((project.effectiveTotalDurationMs() / 1000f) / state.playbackSpeed)
            .coerceIn(1f, 300f)
        val targetSamples = (totalDurationSec * SAMPLE_RATE).toInt().coerceAtLeast(SAMPLE_RATE)

        // Decode original audio across all joined video clips honoring each clip's Volume & Mute
        val baseSegments = mutableListOf<ShortArray>()
        for (clip in project.effectiveVideoClips()) {
            val uriStr = clip.uriString ?: continue
            try {
                val seg = decodeUriAudioToMono44k(
                    context = context,
                    uri = Uri.parse(uriStr),
                    trimStartRatio = clip.trimStartRatio,
                    trimEndRatio = clip.trimEndRatio,
                    totalDurationMs = clip.durationMs,
                    playbackSpeed = state.playbackSpeed,
                    onProgress = { p -> onSubProgress(p * 0.55f) }
                )
                if (seg != null && seg.isNotEmpty()) {
                    val clipGain = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 2f)
                    val scaledSeg = ShortArray(seg.size) { idx ->
                        (seg[idx] * clipGain).roundToInt().coerceIn(-32767, 32767).toShort()
                    }
                    baseSegments.add(scaledSeg)
                }
            } catch (_: Exception) {
            }
        }
        val basePcm: ShortArray? = if (baseSegments.isNotEmpty()) {
            val combined = ShortArray(baseSegments.sumOf { it.size })
            var cursor = 0
            for (seg in baseSegments) {
                System.arraycopy(seg, 0, combined, cursor, seg.size)
                cursor += seg.size
            }
            combined
        } else {
            null
        }
        onSubProgress(0.60f)

        // Build mixed voice buffer from all stacked AudioClipItems
        var maxEndSample = max(targetSamples, basePcm?.size ?: 0)
        val renderedClips = mutableListOf<Triple<Int, Float, ShortArray>>()

        for (ac in state.audioClips) {
            val startSample = ((ac.startMs / 1000.0) * SAMPLE_RATE).toInt().coerceAtLeast(0)
            val pcm: ShortArray? = if (ac.isUri) {
                try {
                    decodeUriAudioToMono44k(
                        context = context,
                        uri = Uri.parse(ac.sourcePathOrUri),
                        trimStartRatio = 0f,
                        trimEndRatio = 1f,
                        totalDurationMs = ac.durationMs,
                        playbackSpeed = 1f,
                        onProgress = {}
                    )
                } catch (_: Exception) {
                    null
                }
            } else {
                val clipSnapshot = state.copy(
                    enhanceEngineEnabled = ac.enhanceEngineEnabled,
                    noiseGate = ac.noiseGate,
                    deReverb = ac.deReverb,
                    eqBass = ac.eqBass,
                    eqPresence = ac.eqPresence,
                    eqAir = ac.eqPresence,
                    compressorDrive = ac.compressorDrive,
                    pitchSemitones = ac.pitchSemitones
                )
                val processedWav = StudioDspEngine.renderProcessedWav(context, ac.sourcePathOrUri, clipSnapshot)
                if (processedWav != null && processedWav.exists() && processedWav.length() > 44L) {
                    readWavFileToMono44k(processedWav)
                } else {
                    null
                }
            }
            if (pcm != null && pcm.isNotEmpty()) {
                val effClipGain = if (ac.isMuted) 0f else ac.volume.coerceIn(0f, 2f)
                renderedClips.add(Triple(startSample, effClipGain, pcm))
                maxEndSample = max(maxEndSample, startSample + pcm.size)
            }
        }

        val voiceMixFloat = FloatArray(maxEndSample)
        for ((startIdx, gain, pcm) in renderedClips) {
            for (j in pcm.indices) {
                val dst = startIdx + j
                if (dst < voiceMixFloat.size) {
                    voiceMixFloat[dst] += pcm[j].toFloat() * gain
                }
            }
        }
        onSubProgress(0.85f)

        val mixed = ShortArray(maxEndSample)
        val baseSuppression = (state.vocalSuppression * 0.65f).coerceIn(0f, 0.90f)
        val duckStrength = state.autoDucking.coerceIn(0f, 1f)
        var voiceEnv = 0f

        for (i in 0 until maxEndSample) {
            val rawVoice = voiceMixFloat[i]
            val absNorm = abs(rawVoice) / 32768f

            voiceEnv = if (absNorm > voiceEnv) {
                voiceEnv + 0.015f * (absNorm - voiceEnv)
            } else {
                voiceEnv + 0.0004f * (absNorm - voiceEnv)
            }

            val speechActivity = ((voiceEnv - 0.018f) * 9f).coerceIn(0f, 1f)
            val dynamicDuck = speechActivity * duckStrength * 0.85f
            val bgGain = ((1f - baseSuppression) * (1f - dynamicDuck)).coerceIn(0.04f, 1f)

            val bgSample = if (basePcm != null && i < basePcm.size) basePcm[i] * bgGain else 0f
            val sum = (bgSample + rawVoice).roundToInt().coerceIn(-32767, 32767)
            mixed[i] = sum.toShort()
        }
        onSubProgress(1.0f)
        return mixed
    }

    private fun decodeUriAudioToMono44k(
        context: Context,
        uri: Uri,
        trimStartRatio: Float,
        trimEndRatio: Float,
        totalDurationMs: Long,
        playbackSpeed: Float,
        onProgress: (Float) -> Unit
    ): ShortArray? {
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
            val srcSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                SAMPLE_RATE
            }
            val srcChannels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            val startUs = (trimStartRatio * totalDurationMs * 1000L).toLong().coerceAtLeast(0L)
            val endUs = (trimEndRatio * totalDurationMs * 1000L).toLong().coerceAtLeast(startUs + 500_000L)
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

            while (!outputDone && safetyCycles < 25_000) {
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
                if (outIdx >= 0) {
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
            if (rawBytes.size < 4) return null

            val totalFrames = rawBytes.size / (2 * srcChannels)
            val monoSrc = ShortArray(totalFrames)
            for (f in 0 until totalFrames) {
                var acc = 0
                for (c in 0 until srcChannels) {
                    val byteIdx = (f * srcChannels + c) * 2
                    val lo = rawBytes[byteIdx].toInt() and 0xFF
                    val hi = rawBytes[byteIdx + 1].toInt()
                    acc += ((hi shl 8) or lo).toShort().toInt()
                }
                monoSrc[f] = (acc / srcChannels).toShort()
            }

            val effectiveRate = srcSampleRate * playbackSpeed.coerceIn(0.25f, 4.0f)
            val ratio = effectiveRate / SAMPLE_RATE.toFloat()
            val outLen = (monoSrc.size / ratio).toInt().coerceAtLeast(1)
            return ShortArray(outLen) { idx ->
                val srcPos = (idx * ratio).toInt().coerceIn(0, monoSrc.size - 1)
                monoSrc[srcPos]
            }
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

    private fun readWavFileToMono44k(wavFile: File): ShortArray? {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return null
        val srcSampleRate = ((bytes[24].toInt() and 0xFF) or
            ((bytes[25].toInt() and 0xFF) shl 8) or
            ((bytes[26].toInt() and 0xFF) shl 16) or
            ((bytes[27].toInt() and 0xFF) shl 24)).takeIf { it in 8000..96000 } ?: SAMPLE_RATE
        val sampleCount = (bytes.size - 44) / 2
        val raw = ShortArray(sampleCount) { i ->
            val base = 44 + i * 2
            val lo = bytes[base].toInt() and 0xFF
            val hi = bytes[base + 1].toInt()
            ((hi shl 8) or lo).toShort()
        }
        if (srcSampleRate == SAMPLE_RATE) return raw
        val ratio = srcSampleRate.toFloat() / SAMPLE_RATE.toFloat()
        val outLen = (raw.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            raw[(i * ratio).toInt().coerceIn(0, raw.size - 1)]
        }
    }

    private fun writePcmToWavFile(outFile: File, pcm: ShortArray, sampleRate: Int) {
        val audioByteLen = pcm.size * 2L
        val totalDataLen = audioByteLen + 36L
        val byteRate = sampleRate * 2L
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
        header[16] = 16; header[20] = 1; header[22] = 1
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = 2; header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (audioByteLen and 0xff).toByte()
        header[41] = ((audioByteLen shr 8) and 0xff).toByte()
        header[42] = ((audioByteLen shr 16) and 0xff).toByte()
        header[43] = ((audioByteLen shr 24) and 0xff).toByte()

        val pcmBytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            pcmBytes[i * 2] = (s and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
            fos.flush()
        }
    }

    private fun encodePcmToAacM4a(
        outFile: File,
        pcm: ShortArray,
        sampleRate: Int,
        onProgress: (Float) -> Unit
    ) {
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var encoder: MediaCodec? = null
        var muxerStarted = false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var audioTrackIndex = -1
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false
            val chunkSamples = 1024

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            if (sampleCursor >= pcm.size) {
                                val ptsUs = (sampleCursor.toLong() * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val count = min(chunkSamples, pcm.size - sampleCursor)
                                val ptsUs = (sampleCursor.toLong() * 1_000_000L) / sampleRate
                                for (i in 0 until count) {
                                    val s = pcm[sampleCursor + i].toInt()
                                    inBuf.put((s and 0xFF).toByte())
                                    inBuf.put(((s shr 8) and 0xFF).toByte())
                                }
                                sampleCursor += count
                                encoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                                onProgress((sampleCursor.toFloat() / max(1, pcm.size)).coerceIn(0f, 1f))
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
        mixedPcm: ShortArray,
        outFile: File,
        outWidth: Int,
        outHeight: Int,
        targetFps: Int,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var videoDecoder: MediaCodec? = null
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var eglHelper: EglInputSurfaceHelper? = null
        var decoderOutputSurface: Surface? = null
        var surfaceTexture: SurfaceTexture? = null
        var oesRenderer: OesVideoGlRenderer? = null

        try {
            extractor.setDataSource(context, sourceUri, null)
            var videoTrackIdx = -1
            var inVideoFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    videoTrackIdx = i
                    inVideoFormat = fmt
                    break
                }
            }
            if (videoTrackIdx < 0 || inVideoFormat == null) {
                renderStudioStageToMp4(project, state, mixedPcm, outFile, outWidth, outHeight, targetFps, onProgress)
                return
            }

            extractor.selectTrack(videoTrackIdx)
            val totalDurationUs = (project.durationMs * 1000L).coerceAtLeast(1_000_000L)
            val startUs = (state.trimStartRatio * totalDurationUs).toLong().coerceAtLeast(0L)
            val endUs = (state.trimEndRatio * totalDurationUs).toLong().coerceAtLeast(startUs + 500_000L)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val bitrate = (outWidth * outHeight * targetFps * 0.14f).toInt().coerceIn(250_000, 28_000_000)
            val outVideoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder.configure(outVideoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val encoderInputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            val firstClip = project.effectiveVideoClips().firstOrNull()
            val srcVideoRatio = firstClip?.nativeAspectRatio() ?: (16f / 9f)
            eglHelper = EglInputSurfaceHelper(encoderInputSurface, outWidth, outHeight)
            eglHelper.makeCurrent()
            val renderer = OesVideoGlRenderer(state, outWidth, outHeight, srcVideoRatio)
            oesRenderer = renderer
            val st = SurfaceTexture(renderer.textureId)
            surfaceTexture = st

            val frameLock = ReentrantLock()
            val frameCondition = frameLock.newCondition()
            var frameAvailable = false
            st.setOnFrameAvailableListener {
                frameLock.withLock {
                    frameAvailable = true
                    frameCondition.signalAll()
                }
            }
            decoderOutputSurface = Surface(st)

            val inMime = inVideoFormat.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
            videoDecoder = MediaCodec.createDecoderByType(inMime)
            videoDecoder.configure(inVideoFormat, decoderOutputSurface, null, 0)
            videoDecoder.start()

            val outAudioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(outAudioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            var pendingVideoFormat: MediaFormat? = null
            var pendingAudioFormat: MediaFormat? = null

            val decInfo = MediaCodec.BufferInfo()
            val vidEncInfo = MediaCodec.BufferInfo()
            val audEncInfo = MediaCodec.BufferInfo()

            var decInputDone = false
            var decOutputDone = false
            var vidEncDone = false
            var audInputDone = false
            var audEncDone = false
            var audioSampleCursor = 0
            var lastVideoPtsUs = -1L
            val speed = state.playbackSpeed.coerceIn(0.25f, 4.0f)
            val minFrameStepUs = (1_000_000L / targetFps).coerceAtLeast(8_000L)

            while (!vidEncDone || !audEncDone) {
                if (!decInputDone) {
                    val inIdx = videoDecoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = videoDecoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sz = extractor.readSampleData(inBuf, 0)
                            val pts = extractor.sampleTime
                            if (sz < 0 || pts > endUs) {
                                videoDecoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                decInputDone = true
                            } else {
                                videoDecoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                if (!decOutputDone) {
                    val outIdx = videoDecoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (outIdx >= 0) {
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val shouldRender = decInfo.size > 0 && decInfo.presentationTimeUs >= startUs
                        frameLock.withLock {
                            frameAvailable = false
                        }
                        videoDecoder.releaseOutputBuffer(outIdx, shouldRender)

                        if (shouldRender) {
                            frameLock.withLock {
                                var spins = 0
                                while (!frameAvailable && spins < 5) {
                                    frameCondition.await(50L, TimeUnit.MILLISECONDS)
                                    spins++
                                }
                            }
                            st.updateTexImage()
                            val stMatrix = FloatArray(16)
                            st.getTransformMatrix(stMatrix)
                            renderer.drawFrame(stMatrix)

                            val scaledPtsUs = (((decInfo.presentationTimeUs - startUs).coerceAtLeast(0L)) / speed).toLong()
                            val finalPtsUs = if (lastVideoPtsUs < 0L) {
                                0L
                            } else {
                                max(scaledPtsUs, lastVideoPtsUs + minFrameStepUs)
                            }
                            lastVideoPtsUs = finalPtsUs
                            eglHelper.setPresentationTime(finalPtsUs * 1000L)
                            eglHelper.swapBuffers()

                            val span = max(1L, endUs - startUs)
                            val frac = ((decInfo.presentationTimeUs - startUs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                            onProgress(frac)
                        }

                        if (isEos) {
                            decOutputDone = true
                            videoEncoder.signalEndOfInputStream()
                        }
                    }
                }

                if (!audInputDone) {
                    val inIdx = audioEncoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = audioEncoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            if (audioSampleCursor >= mixedPcm.size) {
                                val ptsUs = (audioSampleCursor.toLong() * 1_000_000L) / SAMPLE_RATE
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audInputDone = true
                            } else {
                                val count = min(1024, mixedPcm.size - audioSampleCursor)
                                val ptsUs = (audioSampleCursor.toLong() * 1_000_000L) / SAMPLE_RATE
                                for (i in 0 until count) {
                                    val s = mixedPcm[audioSampleCursor + i].toInt()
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
        } finally {
            try {
                oesRenderer?.release()
            } catch (_: Exception) {
            }
            try {
                videoDecoder?.stop()
            } catch (_: Exception) {
            }
            try {
                videoDecoder?.release()
            } catch (_: Exception) {
            }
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
                decoderOutputSurface?.release()
            } catch (_: Exception) {
            }
            try {
                surfaceTexture?.release()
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
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun renderStudioStageToMp4(
        project: StudioProject,
        state: EditSnapshot,
        mixedPcm: ShortArray,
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

            val outAudioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(outAudioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            var pendingVideoFormat: MediaFormat? = null
            var pendingAudioFormat: MediaFormat? = null

            val totalSec = (mixedPcm.size.toFloat() / SAMPLE_RATE.toFloat()).coerceIn(1f, 120f)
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
                            if (audioSampleCursor >= mixedPcm.size) {
                                val ptsUs = (audioSampleCursor.toLong() * 1_000_000L) / SAMPLE_RATE
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audInputDone = true
                            } else {
                                val count = min(1024, mixedPcm.size - audioSampleCursor)
                                val ptsUs = (audioSampleCursor.toLong() * 1_000_000L) / SAMPLE_RATE
                                for (i in 0 until count) {
                                    val s = mixedPcm[audioSampleCursor + i].toInt()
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

    private fun computeAlignedDimensions(canvasRatio: Float, targetHeight: Int): Pair<Int, Int> {
        val h = (((targetHeight.coerceIn(120, 1440) + 8) / 16) * 16).coerceAtLeast(128)
        val rawW = (h * canvasRatio.coerceIn(0.25f, 4.0f)).roundToInt()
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
        private val state: EditSnapshot,
        width: Int,
        height: Int,
        sourceVideoRatio: Float
    ) {
        val textureId: Int
        private val programId: Int
        private val vertexBuffer: FloatBuffer

        private var overlayTextureId: Int = 0
        private var overlayProgramId: Int = 0
        private var overlayVertexBuffer: FloatBuffer? = null

        init {
            val flipX = if (state.flipHorizontal) -1f else 1f
            val rot = ((state.rotationDeg % 360) + 360) % 360
            val outRatio = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4.0f)
            val safeVidRatio = sourceVideoRatio.coerceIn(0.25f, 4.0f)

            // Zero-stretch center-crop + user Canvas Zoom & Pan (Black outside when zoomed out!)
            val fillScaleX = if (safeVidRatio > outRatio) (safeVidRatio / outRatio) else 1.0f
            val fillScaleY = if (safeVidRatio < outRatio) (outRatio / safeVidRatio) else 1.0f
            val userZoom = state.canvasZoom.coerceIn(0.25f, 4.0f)
            val sx = fillScaleX * userZoom
            val sy = fillScaleY * userZoom
            val tx = (state.canvasPanX.coerceIn(-1.2f, 1.2f) * 2f)
            val ty = (-state.canvasPanY.coerceIn(-1.2f, 1.2f) * 2f)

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
                varying vec2 vTex;
                void main() {
                    gl_Position = aPos;
                    vTex = (uTexMatrix * aTex).xy;
                }
            """.trimIndent()

            val fShader = """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                varying vec2 vTex;
                uniform samplerExternalOES sTex;
                uniform float uBrightness;
                uniform float uContrast;
                uniform float uSaturation;
                void main() {
                    vec4 c = texture2D(sTex, vTex);
                    vec3 rgb = (c.rgb - 0.5) * uContrast + 0.5 + uBrightness;
                    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = mix(vec3(luma), rgb, uSaturation);
                    gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
                }
            """.trimIndent()

            programId = buildProgram(vShader, fShader)
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            textureId = tex[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)

            if (state.captionText.isNotBlank() || state.pipEnabled) {
                initOverlayTexture(width, height)
            }
        }

        private fun initOverlayTexture(width: Int, height: Int) {
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.TRANSPARENT)

            if (state.pipEnabled) {
                val pad = max(12f, width * 0.025f)
                val pipW = width * 0.22f
                val pipH = height * 0.16f
                val rect = RectF(width - pad - pipW, pad, width - pad, pad + pipH)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(175, 25, 33, 46)
                }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, width * 0.004f)
                    color = Color.parseColor("#FFB300")
                }
                val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FFB300")
                    textSize = max(11f, pipH * 0.26f)
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                val corner = max(8f, width * 0.015f)
                canvas.drawRoundRect(rect, corner, corner, bgPaint)
                canvas.drawRoundRect(rect, corner, corner, strokePaint)
                canvas.drawText("PIP STUDIO", rect.centerX(), rect.centerY() + labelPaint.textSize * 0.35f, labelPaint)
            }

            if (state.captionText.isNotBlank()) {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = max(16f, height * 0.048f)
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                val textWidth = textPaint.measureText(state.captionText).coerceAtMost(width * 0.88f)
                val boxPadX = max(18f, width * 0.03f)
                val boxPadY = max(10f, height * 0.018f)
                val centerY = height * 0.89f
                val rect = RectF(
                    (width / 2f) - (textWidth / 2f) - boxPadX,
                    centerY - textPaint.textSize - boxPadY * 0.6f,
                    (width / 2f) + (textWidth / 2f) + boxPadX,
                    centerY + boxPadY
                )
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(205, 10, 14, 20)
                }
                val corner = max(10f, height * 0.02f)
                canvas.drawRoundRect(rect, corner, corner, pillPaint)
                canvas.drawText(state.captionText, width / 2f, centerY, textPaint)
            }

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
            bmp.recycle()
        }

        fun drawFrame(stMatrix: FloatArray) {
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(programId)

            val aPos = GLES20.glGetAttribLocation(programId, "aPos")
            val aTex = GLES20.glGetAttribLocation(programId, "aTex")
            val uMat = GLES20.glGetUniformLocation(programId, "uTexMatrix")
            val uBri = GLES20.glGetUniformLocation(programId, "uBrightness")
            val uCon = GLES20.glGetUniformLocation(programId, "uContrast")
            val uSat = GLES20.glGetUniformLocation(programId, "uSaturation")

            vertexBuffer.position(0)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
            GLES20.glEnableVertexAttribArray(aPos)

            vertexBuffer.position(2)
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
            GLES20.glEnableVertexAttribArray(aTex)

            GLES20.glUniformMatrix4fv(uMat, 1, false, stMatrix, 0)
            GLES20.glUniform1f(uBri, state.brightness.coerceIn(-0.5f, 0.5f))
            GLES20.glUniform1f(uCon, state.contrast.coerceIn(0.5f, 1.8f))
            GLES20.glUniform1f(uSat, state.saturation.coerceIn(0f, 2f))

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            val ovBuf = overlayVertexBuffer
            if (overlayTextureId != 0 && overlayProgramId != 0 && ovBuf != null) {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glUseProgram(overlayProgramId)

                val ovPos = GLES20.glGetAttribLocation(overlayProgramId, "aPos")
                val ovTex = GLES20.glGetAttribLocation(overlayProgramId, "aTex")

                ovBuf.position(0)
                GLES20.glVertexAttribPointer(ovPos, 2, GLES20.GL_FLOAT, false, 16, ovBuf)
                GLES20.glEnableVertexAttribArray(ovPos)

                ovBuf.position(2)
                GLES20.glVertexAttribPointer(ovTex, 2, GLES20.GL_FLOAT, false, 16, ovBuf)
                GLES20.glEnableVertexAttribArray(ovTex)

                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
        }

        fun release() {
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
