package com.neurasamu.build.neura_dub.media.slowmo

import android.content.Context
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
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Build 29: Hardware-Accelerated GPU Optical-Flow Smooth Slow-Mo Baker.
 * Decodes trimmed clip via HW MediaCodec -> SurfaceTexture -> OpticalFlowGlPipeline
 * -> synthesizes motion-compensated intermediate frames -> encodes smooth CFR MP4
 * so preview playback runs at native 1.0x hardware speed locked to stretched 48kHz audio.
 */
object SmoothSlowMoBakeEngine {

    private const val MAX_LONG_EDGE = 960
    private const val TIMEOUT_US = 10_000L
    private const val TARGET_FPS = 120

    data class BakeResult(
        val outputPath: String,
        val bakedSpeed: Float,
        val durationMs: Long
    )

    suspend fun bakeSmoothSlowMoMp4(
        context: Context,
        clip: VideoClipItem,
        targetFps: Int = TARGET_FPS,
        onProgress: (Float) -> Unit = {}
    ): BakeResult? = withContext(Dispatchers.IO) {
        if (clip.isPhoto) return@withContext null
        val speed = clip.speed.coerceIn(0.1f, 0.98f)
        val src = clip.uriString?.takeIf { it.isNotBlank() }
            ?: clip.playbackSourceString()
            ?: return@withContext null

        val outDir = File(context.cacheDir, "slowmo_clips").apply { mkdirs() }
        val trimStart = clip.trimStartRatio.coerceIn(0f, 0.98f)
        val trimEnd = clip.trimEndRatio.coerceIn(trimStart + 0.01f, 1f)
        val spdKey = (speed * 100f).roundToInt()
        val reqFps = targetFps.coerceIn(30, 120)
        val sig = "sm47_${src}_${trimStart}_${trimEnd}_${spdKey}_${reqFps}".hashCode().toUInt().toString(16)
        val outFile = File(outDir, "sm_${clip.id.take(10)}_$sig.mp4")

        val targetOutDurMs = clip.visibleDurationMs().coerceAtLeast(250L)
        if (outFile.exists() && outFile.length() > 8_192L) {
            onProgress(1f)
            return@withContext BakeResult(outFile.absolutePath, speed, targetOutDurMs)
        }

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var eglHelper: SlowMoEglHelper? = null
        var opticalFlow: OpticalFlowGlPipeline? = null
        var blitter: Texture2dBlitter? = null
        var surfaceTexture: SurfaceTexture? = null
        var decoderSurface: Surface? = null
        var callbackThread: HandlerThread? = null

        try {
            setExtractorSource(context, extractor, src)
            var videoTrackIdx = -1
            var inFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    videoTrackIdx = i
                    inFormat = fmt
                    break
                }
            }
            if (videoTrackIdx < 0 || inFormat == null) return@withContext null
            extractor.selectTrack(videoTrackIdx)

            val rawW = if (inFormat.containsKey(MediaFormat.KEY_WIDTH)) inFormat.getInteger(MediaFormat.KEY_WIDTH) else clip.width.coerceAtLeast(360)
            val rawH = if (inFormat.containsKey(MediaFormat.KEY_HEIGHT)) inFormat.getInteger(MediaFormat.KEY_HEIGHT) else clip.height.coerceAtLeast(360)
            val rot = resolveRotation(context, src, inFormat)
            val (effW, effH) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH

            val scale = minOf(1f, MAX_LONG_EDGE.toFloat() / max(effW, effH).coerceAtLeast(1).toFloat())
            val outW = (((effW * scale).roundToInt() / 16).coerceAtLeast(8)) * 16
            val outH = (((effH * scale).roundToInt() / 16).coerceAtLeast(8)) * 16

            val totalSrcUs = if (inFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                clip.durationMs.coerceAtLeast(500L) * 1000L
            }
            val startUs = (totalSrcUs * trimStart).toLong().coerceAtLeast(0L)
            val endUs = (totalSrcUs * trimEnd).toLong().coerceAtLeast(startUs + 100_000L)
            val spanUs = (endUs - startUs).coerceAtLeast(100_000L)

            var chosenFps = reqFps
            val fpsCandidates = listOf(reqFps, 60, 30).distinct().filter { it <= reqFps }
            var configuredEncoder: MediaCodec? = null
            for (fpsTry in fpsCandidates) {
                val brScale = (fpsTry / 30f).coerceIn(1f, 4f)
                val outFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, ((outW * outH * 4.5f * brScale).toInt()).coerceIn(3_000_000, 28_000_000))
                    setInteger(MediaFormat.KEY_FRAME_RATE, fpsTry)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }
                val candidate = try {
                    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                        configure(outFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    }
                } catch (_: Throwable) {
                    null
                }
                if (candidate != null) {
                    chosenFps = fpsTry
                    configuredEncoder = candidate
                    break
                }
            }
            encoder = configuredEncoder ?: return@withContext null
            val encSurface = encoder.createInputSurface()
            encoder.start()

            val tmpFile = File(outDir, "tmp_${outFile.name}")
            if (tmpFile.exists()) tmpFile.delete()
            muxer = MediaMuxer(tmpFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            eglHelper = SlowMoEglHelper(encSurface, outW, outH).also { it.makeCurrent() }
            opticalFlow = OpticalFlowGlPipeline(outW, outH)
            blitter = Texture2dBlitter(rot)

            val oesIds = IntArray(1)
            GLES20.glGenTextures(1, oesIds, 0)
            val oesTexId = oesIds[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            surfaceTexture = SurfaceTexture(oesTexId)
            callbackThread = HandlerThread("SlowMoBakeSt").apply { start() }
            val frameLock = ReentrantLock()
            val frameCond = frameLock.newCondition()
            var frameAvail = false
            surfaceTexture.setOnFrameAvailableListener({
                frameLock.withLock {
                    frameAvail = true
                    frameCond.signalAll()
                }
            }, Handler(callbackThread.looper))
            decoderSurface = Surface(surfaceTexture)

            val mime = inFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inFormat, decoderSurface, null, 0)
            decoder.start()

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            val stMatrix = FloatArray(16)
            val frameStepUs = 1_000_000L / chosenFps
            val totalOutUs = (spanUs.toDouble() / speed.toDouble()).toLong().coerceAtLeast(frameStepUs)
            val totalOutFrames = ceil(totalOutUs.toDouble() / frameStepUs.toDouble()).toInt().coerceAtLeast(2)

            fun drainEncoder(eos: Boolean) {
                val enc = encoder ?: return
                val mx = muxer ?: return
                if (eos) {
                    try { enc.signalEndOfInputStream() } catch (_: Exception) {}
                }
                var retries = 0
                while (retries < 120) {
                    val outIdx = enc.dequeueOutputBuffer(encInfo, if (eos) TIMEOUT_US else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!eos) return
                            retries++
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = mx.addTrack(enc.outputFormat)
                                mx.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val buf = enc.getOutputBuffer(outIdx)
                            if (buf != null && encInfo.size > 0 && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                                buf.position(encInfo.offset)
                                buf.limit(encInfo.offset + encInfo.size)
                                mx.writeSampleData(trackIndex, buf, encInfo)
                            }
                            val finished = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            enc.releaseOutputBuffer(outIdx, false)
                            if (finished) return
                        }
                    }
                }
            }

            var inputDone = false
            var outputDone = false
            var prevOutPtsUs = -1L
            var currOutPtsUs = -1L
            var nextEmitFrameIdx = 0
            var safetyCycles = 0

            while (!outputDone && safetyCycles < 360_000) {
                currentCoroutineContext().ensureActive()
                safetyCycles++
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sz = extractor.readSampleData(inBuf, 0)
                            val pts = extractor.sampleTime
                            if (sz < 0 || pts > endUs + 250_000L) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                if (outIdx >= 0) {
                    val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val ptsUs = decInfo.presentationTimeUs
                    val inRange = decInfo.size > 0 && ptsUs >= startUs - 40_000L && ptsUs <= endUs + 60_000L

                    if (inRange) {
                        frameLock.withLock { frameAvail = false }
                        decoder.releaseOutputBuffer(outIdx, true)
                        val gotFrame = frameLock.withLock {
                            if (!frameAvail) {
                                frameCond.await(450L, TimeUnit.MILLISECONDS)
                            }
                            frameAvail
                        }
                        if (gotFrame) {
                            surfaceTexture.updateTexImage()
                            surfaceTexture.getTransformMatrix(stMatrix)
                            opticalFlow.pushDecodedOesFrame(oesTexId, stMatrix)

                            val mappedOutUs = (((ptsUs - startUs).coerceAtLeast(0L)).toDouble() / speed.toDouble()).toLong()
                            if (currOutPtsUs < 0L) {
                                prevOutPtsUs = 0L
                                currOutPtsUs = mappedOutUs.coerceAtLeast(0L)
                            } else {
                                prevOutPtsUs = currOutPtsUs
                                currOutPtsUs = max(mappedOutUs, prevOutPtsUs + 1_000L)
                            }

                            while (nextEmitFrameIdx < totalOutFrames) {
                                val emitPtsUs = nextEmitFrameIdx * frameStepUs
                                if (emitPtsUs > currOutPtsUs) break
                                val alpha = if (currOutPtsUs > prevOutPtsUs) {
                                    ((emitPtsUs - prevOutPtsUs).toFloat() / (currOutPtsUs - prevOutPtsUs).toFloat()).coerceIn(0f, 1f)
                                } else 1f
                                val texId = if (opticalFlow.canInterpolate() && alpha > 0.02f && alpha < 0.98f) {
                                    opticalFlow.synthesizeFrame(alpha)
                                } else if (alpha <= 0.5f && opticalFlow.canInterpolate()) {
                                    opticalFlow.previousFrameTexId()
                                } else {
                                    opticalFlow.currentFrameTexId()
                                }
                                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                                GLES20.glViewport(0, 0, outW, outH)
                                blitter.draw(texId)
                                eglHelper.setPresentationTime(emitPtsUs * 1000L)
                                eglHelper.swapBuffers()
                                drainEncoder(false)
                                nextEmitFrameIdx++
                            }
                            onProgress((nextEmitFrameIdx.toFloat() / totalOutFrames.toFloat()).coerceIn(0.02f, 0.97f))
                        }
                    } else {
                        decoder.releaseOutputBuffer(outIdx, false)
                    }
                    if (isEos) outputDone = true
                }
            }

            // Emit any remaining tail frames up to exact targetOutDurMs
            if (currOutPtsUs >= 0L) {
                val tailTex = opticalFlow.currentFrameTexId()
                while (nextEmitFrameIdx < totalOutFrames) {
                    currentCoroutineContext().ensureActive()
                    val emitPtsUs = nextEmitFrameIdx * frameStepUs
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                    GLES20.glViewport(0, 0, outW, outH)
                    blitter.draw(tailTex)
                    eglHelper.setPresentationTime(emitPtsUs * 1000L)
                    eglHelper.swapBuffers()
                    drainEncoder(false)
                    nextEmitFrameIdx++
                }
            }

            drainEncoder(true)
            if (muxerStarted) {
                try { muxer.stop() } catch (_: Exception) {}
            }
            try { muxer.release() } catch (_: Exception) {}
            muxer = null

            if (nextEmitFrameIdx >= 2 && tmpFile.exists() && tmpFile.length() > 4_096L) {
                if (outFile.exists()) outFile.delete()
                tmpFile.renameTo(outFile)
                onProgress(1f)
                BakeResult(outFile.absolutePath, speed, targetOutDurMs)
            } else {
                if (tmpFile.exists()) tmpFile.delete()
                null
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { opticalFlow?.release() } catch (_: Exception) {}
            try { blitter?.release() } catch (_: Exception) {}
            try { decoderSurface?.release() } catch (_: Exception) {}
            try { surfaceTexture?.release() } catch (_: Exception) {}
            try { callbackThread?.quitSafely() } catch (_: Exception) {}
            try { eglHelper?.release() } catch (_: Exception) {}
        }
    }

    private fun setExtractorSource(context: Context, extractor: MediaExtractor, src: String) {
        if (src.startsWith("content://") || src.startsWith("file://")) {
            extractor.setDataSource(context, Uri.parse(src), null)
        } else {
            extractor.setDataSource(src)
        }
    }

    private fun resolveRotation(context: Context, src: String, format: MediaFormat): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && format.containsKey(MediaFormat.KEY_ROTATION)) {
            return format.getInteger(MediaFormat.KEY_ROTATION)
        }
        val r = MediaMetadataRetriever()
        return try {
            if (src.startsWith("content://") || src.startsWith("file://")) r.setDataSource(context, Uri.parse(src))
            else r.setDataSource(src)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Throwable) {
            0
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    private class SlowMoEglHelper(surface: Surface, val width: Int, val height: Int) {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val vers = IntArray(2)
            EGL14.eglInitialize(display, vers, 0, vers, 1)
            val attribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1, // EGL_RECORDABLE_ANDROID
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0)
            context = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        }

        fun makeCurrent() {
            EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)
        }

        fun setPresentationTime(nsecs: Long) {
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, nsecs)
        }

        fun swapBuffers() {
            EGL14.eglSwapBuffers(display, eglSurface)
        }

        fun release() {
            if (display !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(display, eglSurface)
                EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
        }
    }

    private class Texture2dBlitter(rotationDeg: Int) {
        private val program: Int
        private val vb: FloatBuffer

        init {
            val vs = """
                attribute vec2 aPos;
                attribute vec2 aUv;
                varying vec2 vUv;
                void main() {
                    vUv = aUv;
                    gl_Position = vec4(aPos, 0.0, 1.0);
                }
            """.trimIndent()
            val fs = """
                precision mediump float;
                varying vec2 vUv;
                uniform sampler2D uTex;
                void main() {
                    gl_FragColor = texture2D(uTex, vUv);
                }
            """.trimIndent()
            val vsh = compile(GLES20.GL_VERTEX_SHADER, vs)
            val fsh = compile(GLES20.GL_FRAGMENT_SHADER, fs)
            program = GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, vsh)
                GLES20.glAttachShader(it, fsh)
                GLES20.glLinkProgram(it)
                GLES20.glDeleteShader(vsh)
                GLES20.glDeleteShader(fsh)
            }
            fun rot(x: Float, y: Float): Pair<Float, Float> = when (((rotationDeg % 360) + 360) % 360) {
                90 -> y to -x
                180 -> -x to -y
                270 -> -y to x
                else -> x to y
            }
            val p0 = rot(-1f, -1f)
            val p1 = rot(1f, -1f)
            val p2 = rot(-1f, 1f)
            val p3 = rot(1f, 1f)
            val verts = floatArrayOf(
                p0.first, p0.second, 0f, 0f,
                p1.first, p1.second, 1f, 0f,
                p2.first, p2.second, 0f, 1f,
                p3.first, p3.second, 1f, 1f
            )
            vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(verts)
                position(0)
            }
        }

        fun draw(texId: Int) {
            GLES20.glUseProgram(program)
            val posLoc = GLES20.glGetAttribLocation(program, "aPos")
            val uvLoc = GLES20.glGetAttribLocation(program, "aUv")
            vb.position(0)
            GLES20.glEnableVertexAttribArray(posLoc)
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, vb)
            vb.position(2)
            GLES20.glEnableVertexAttribArray(uvLoc)
            GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 16, vb)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun release() {
            if (program != 0) GLES20.glDeleteProgram(program)
        }

        private fun compile(type: Int, src: String): Int =
            GLES20.glCreateShader(type).also {
                GLES20.glShaderSource(it, src)
                GLES20.glCompileShader(it)
            }
    }
}
