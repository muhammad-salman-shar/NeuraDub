package com.neurasamu.build.neura_dub.media.reverse

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.view.Surface
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Modular On-Device Reverse Clip Engine.
 * Reverses either a full VideoClipItem or its active trimmed segment (trimStartRatio to trimEndRatio)
 * into a hardware-encoded H.264 MP4 cached on-device for butter-smooth preview & export.
 */
object ReverseClipEngine {

    private const val TARGET_FPS = 24
    private const val MAX_LONG_EDGE = 720
    private const val MAX_EOS_RETRIES = 80

    data class ReverseResult(
        val outputPath: String,
        val durationMs: Long,
        val width: Int,
        val height: Int
    )

    suspend fun reverseClipToMp4(
        context: Context,
        clip: VideoClipItem,
        onProgress: (Float) -> Unit = {}
    ): ReverseResult? = withContext(Dispatchers.IO) {
        if (clip.isPhoto) return@withContext null
        val src = clip.playbackSourceString() ?: return@withContext null

        val outDir = File(context.cacheDir, "reversed_clips").apply { mkdirs() }
        val sig = "${src}_${clip.trimStartRatio}_${clip.trimEndRatio}_${clip.isReversed}".hashCode().toUInt().toString(16)
        val outFile = File(outDir, "rev_${clip.id.take(10)}_$sig.mp4")

        val retriever = MediaMetadataRetriever()
        try {
            setDataSourceCompat(context, retriever, src)
            val metaDurMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: clip.durationMs.coerceAtLeast(300L)
            val startMs = (metaDurMs * clip.trimStartRatio.coerceIn(0f, 0.98f)).toLong().coerceIn(0L, metaDurMs)
            val endMs = (metaDurMs * clip.trimEndRatio.coerceIn(0.02f, 1f)).toLong().coerceIn(startMs + 120L, metaDurMs)
            val segDurMs = (endMs - startMs).coerceAtLeast(150L)

            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: clip.width.coerceAtLeast(360)
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: clip.height.coerceAtLeast(360)
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (effW, effH) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH

            val scale = (MAX_LONG_EDGE.toFloat() / maxOf(effW, effH).coerceAtLeast(1)).coerceAtMost(1f)
            val encW = (((effW * scale).roundToInt() / 16) * 16).coerceAtLeast(160)
            val encH = (((effH * scale).roundToInt() / 16) * 16).coerceAtLeast(160)

            // Cache hit fast path
            if (outFile.exists() && outFile.length() > 4096L) {
                onProgress(1f)
                return@withContext ReverseResult(outFile.absolutePath, segDurMs, encW, encH)
            }

            val totalFrames = ((segDurMs / 1000.0) * TARGET_FPS).roundToInt().coerceIn(4, 900)
            val frameStepUs = ((segDurMs * 1000L) / totalFrames.coerceAtLeast(1)).coerceAtLeast(16_666L)
            val tempFile = File(outDir, "tmp_${System.nanoTime()}.mp4")

            var encoder: MediaCodec? = null
            var inputSurface: Surface? = null
            var muxer: MediaMuxer? = null
            var muxerStarted = false
            var trackIndex = -1
            var emittedFrames = 0L

            try {
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, (encW * encH * 5).coerceIn(1_200_000, 4_500_000))
                    setInteger(MediaFormat.KEY_FRAME_RATE, TARGET_FPS)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = encoder.createInputSurface()
                encoder.start()

                muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val bufInfo = MediaCodec.BufferInfo()
                val writeInfo = MediaCodec.BufferInfo()
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                val dstRect = Rect(0, 0, encW, encH)

                fun drainEncoder(endOfStream: Boolean) {
                    val enc = encoder ?: return
                    val mux = muxer ?: return
                    if (endOfStream) enc.signalEndOfInputStream()
                    var eosRetries = 0
                    while (true) {
                        val outIdx = enc.dequeueOutputBuffer(bufInfo, if (endOfStream) 10_000L else 0L)
                        when {
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (!endOfStream) break
                                eosRetries++
                                if (eosRetries >= MAX_EOS_RETRIES) break
                            }
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (!muxerStarted) {
                                    trackIndex = mux.addTrack(enc.outputFormat)
                                    mux.start()
                                    muxerStarted = true
                                }
                            }
                            outIdx >= 0 -> {
                                eosRetries = 0
                                val outBuf = enc.getOutputBuffer(outIdx)
                                if (outBuf != null && (bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufInfo.size > 0 && muxerStarted) {
                                    outBuf.position(bufInfo.offset)
                                    outBuf.limit(bufInfo.offset + bufInfo.size)
                                    val syntheticPtsUs = emittedFrames * frameStepUs
                                    writeInfo.set(bufInfo.offset, bufInfo.size, syntheticPtsUs, bufInfo.flags)
                                    mux.writeSampleData(trackIndex, outBuf, writeInfo)
                                    emittedFrames++
                                }
                                enc.releaseOutputBuffer(outIdx, false)
                                if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                            }
                        }
                    }
                }

                var lastGoodBmp: Bitmap? = null
                val surf = inputSurface
                for (i in 0 until totalFrames) {
                    val frac = if (totalFrames <= 1) 0f else i.toFloat() / (totalFrames - 1).toFloat()
                    // Reverse order: endMs -> startMs
                    val sampleMs = (endMs - (segDurMs * frac).toLong()).coerceIn(startMs, endMs)
                    val sampleUs = sampleMs * 1000L

                    val bmp = extractFrameSafe(retriever, sampleUs, encW, encH)
                    if (bmp != null) {
                        lastGoodBmp?.recycle()
                        lastGoodBmp = bmp
                    }
                    val drawBmp = lastGoodBmp
                    val canvas: Canvas = surf.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.BLACK)
                        if (drawBmp != null) {
                            canvas.drawBitmap(drawBmp, null, dstRect, paint)
                        }
                    } finally {
                        surf.unlockCanvasAndPost(canvas)
                    }

                    drainEncoder(false)
                    onProgress((i + 1).toFloat() / totalFrames.toFloat())
                }
                lastGoodBmp?.recycle()
                drainEncoder(true)
            } finally {
                try { encoder?.stop() } catch (_: Exception) {}
                try { encoder?.release() } catch (_: Exception) {}
                try { inputSurface?.release() } catch (_: Exception) {}
                try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
                try { muxer?.release() } catch (_: Exception) {}
            }

            if (tempFile.exists() && tempFile.length() > 2048L && emittedFrames > 0L) {
                if (outFile.exists()) outFile.delete()
                if (!tempFile.renameTo(outFile)) {
                    tempFile.copyTo(outFile, overwrite = true)
                    tempFile.delete()
                }
                ReverseResult(outFile.absolutePath, segDurMs, encW, encH)
            } else {
                tempFile.delete()
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun extractFrameSafe(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST,
                    reqW,
                    reqH
                ) ?: retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    reqW,
                    reqH
                )
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun setDataSourceCompat(context: Context, retriever: MediaMetadataRetriever, src: String) {
        if (src.startsWith("content://") || src.startsWith("file://")) {
            retriever.setDataSource(context, Uri.parse(src))
        } else {
            retriever.setDataSource(src)
        }
    }
}
