package com.neurasamu.build.neura_dub.media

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
import android.os.Bundle
import android.view.Surface
import com.neurasamu.build.neura_dub.model.VideoSourceMetadata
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PreviewProxyTranscoder {

    const val PROXY_SHORT_SIDE_PX = 540
    const val PROXY_HIGH_TIER_SHORT_SIDE_PX = 720
    const val PROXY_CFR_FPS = 30
    const val PROXY_SYNC_EVERY_N_FRAMES = 8 // ~267ms GOP at 30fps
    const val PROXY_KEYFRAME_INTERVAL_SEC = 0.25f
    const val PROXY_MAX_VERIFIED_GOP_MS = 340L
    const val SOURCE_MAX_DIRECT_GOP_MS = 500L
    const val PROXY_BITRATE_BPS = 2_800_000
    const val PROXY_HIGH_TIER_BITRATE_BPS = 3_800_000
    const val PROXY_CACHE_MAX_BYTES = 350L * 1024L * 1024L // 350 MB LRU cap
    private const val TIMEOUT_US = 10_000L

    fun isStrongDevice(): Boolean = Runtime.getRuntime().availableProcessors() >= 8

    fun proxyDir(context: Context): File = File(context.cacheDir, "preview_proxies").apply { mkdirs() }

    fun proxyCacheSizeMb(context: Context): Float {
        val dir = proxyDir(context)
        val bytes = dir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
        return bytes / (1024f * 1024f)
    }

    fun clearAllProxies(context: Context): Int {
        val dir = proxyDir(context)
        var deleted = 0
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.delete()) deleted++
        }
        return deleted
    }

    fun enforceLruCacheCap(context: Context, maxBytes: Long = PROXY_CACHE_MAX_BYTES) {
        val dir = proxyDir(context)
        val files = dir.listFiles()?.filter { it.isFile && !it.name.startsWith("tmp_") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= maxBytes) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    /**
     * Zero-decode sync-sample GOP measurement via MediaExtractor (reads max gap between keyframes in ms).
     */
    fun measureMaxGopMsFromFile(file: File, maxSamples: Int = 360): Long {
        if (!file.exists()) return 0L
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(file.absolutePath)
            var vTrack = -1
            for (i in 0 until ex.trackCount) {
                val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) { vTrack = i; break }
            }
            if (vTrack < 0) return 0L
            ex.selectTrack(vTrack)
            var prevSyncUs = -1L
            var firstPtsUs = -1L
            var lastPtsUs = 0L
            var maxGapUs = 0L
            var syncCount = 0
            var count = 0
            while (count < maxSamples) {
                val t = ex.sampleTime
                if (t < 0L) break
                if (firstPtsUs < 0L) firstPtsUs = t
                lastPtsUs = t
                val isSync = (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                if (isSync) {
                    syncCount++
                    if (prevSyncUs >= 0L) {
                        val gap = (t - prevSyncUs).coerceAtLeast(0L)
                        if (gap > maxGapUs) maxGapUs = gap
                    }
                    prevSyncUs = t
                }
                count++
                if (!ex.advance()) break
            }
            if (syncCount <= 1 && firstPtsUs >= 0L) {
                maxGapUs = maxOf(maxGapUs, (lastPtsUs - firstPtsUs).coerceAtLeast(0L))
            }
            maxGapUs / 1000L
        } catch (_: Exception) {
            0L
        } finally {
            try { ex.release() } catch (_: Exception) {}
        }
    }

    /**
     * Inspects video track metadata and measures sample timestamp deltas to detect VFR vs CFR.
     */
    fun inspectVideoMetadata(context: Context, uri: Uri): VideoSourceMetadata {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        var codec = "video/avc"
        var width = 0
        var height = 0
        var fps = 30f
        var bitrateMbps = 0f
        var isVfr = false
        var durationMs = 0L
        var maxGopMs = 0L

        try {
            retriever.setDataSource(context, uri)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot % 180 != 0) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val br = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            bitrateMbps = (br / 1_000_000f)
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    codec = mime
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat().coerceIn(1f, 240f)
                    }
                    extractor.selectTrack(i)
                    val ptsList = ArrayList<Long>(64)
                    var prevSyncUs = -1L
                    var firstSampleUs = -1L
                    var lastSampleUs = 0L
                    var maxSyncGapUs = 0L
                    var syncCount = 0
                    var scanned = 0
                    // Cheap zero-decode scan (up to 360 samples / ~12s) for both VFR and real keyframe GOP spacing
                    while (scanned < 360) {
                        val t = extractor.sampleTime
                        if (t < 0L) break
                        if (firstSampleUs < 0L) firstSampleUs = t
                        lastSampleUs = t
                        if (ptsList.size < 64) ptsList.add(t)
                        val isSync = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        if (isSync) {
                            syncCount++
                            if (prevSyncUs >= 0L) {
                                val gap = (t - prevSyncUs).coerceAtLeast(0L)
                                if (gap > maxSyncGapUs) maxSyncGapUs = gap
                            }
                            prevSyncUs = t
                        }
                        scanned++
                        if (lastSampleUs - firstSampleUs > 12_000_000L && ptsList.size >= 64) break
                        if (!extractor.advance()) break
                    }
                    if (syncCount <= 1 && firstSampleUs >= 0L) {
                        maxSyncGapUs = maxOf(maxSyncGapUs, (lastSampleUs - firstSampleUs).coerceAtLeast(0L))
                    }
                    maxGopMs = maxSyncGapUs / 1000L
                    ptsList.sort()
                    if (ptsList.size >= 10) {
                        val deltas = mutableListOf<Long>()
                        for (k in 1 until ptsList.size) {
                            val d = ptsList[k] - ptsList[k - 1]
                            if (d > 1_000L) deltas.add(d)
                        }
                        if (deltas.size >= 5) {
                            val avgDelta = deltas.average()
                            if (avgDelta > 0.0) {
                                fps = (1_000_000.0 / avgDelta).toFloat().coerceIn(1f, 240f)
                                val maxDev = deltas.maxOf { abs(it - avgDelta) / avgDelta }
                                isVfr = maxDev > 0.18
                            }
                        }
                    }
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }

        return VideoSourceMetadata(
            codec = codec,
            width = width.coerceAtLeast(16),
            height = height.coerceAtLeast(16),
            fps = fps,
            bitrateMbps = bitrateMbps,
            isVfr = isVfr,
            durationMs = durationMs,
            maxGopMs = maxGopMs
        )
    }

    /**
     * Transcodes a fast CFR 30fps, max 960p, H.264, 0.5s GOP, ~2.5Mbps Preview Proxy using
     * native hardware MediaCodec + OpenGL ES so scrubbing & clock sync never stall.
     * Returns null if video is already lightweight CFR <= 960p or if transcode falls back safely.
     */
    suspend fun getOrBuildPreviewProxy(
        context: Context,
        sourceUri: Uri,
        meta: VideoSourceMetadata,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        // If file is already local cache proxy, return directly
        if (sourceUri.scheme == "file") {
            val f = File(sourceUri.path ?: "")
            if (f.exists() && f.name.startsWith("proxy_")) {
                onProgress(1f)
                return@withContext f
            }
        }

        val pDir = proxyDir(context)
        enforceLruCacheCap(context)
        val strong = isStrongDevice()
        val targetShortSide = if (strong) PROXY_HIGH_TIER_SHORT_SIDE_PX else PROXY_SHORT_SIDE_PX
        val targetBitrate = if (strong) PROXY_HIGH_TIER_BITRATE_BPS else PROXY_BITRATE_BPS
        val sig = abs("${sourceUri}_${meta.width}x${meta.height}_${meta.durationMs}_sgop2".hashCode())
        val proxyFile = File(pDir, "proxy_${sig}_${targetShortSide}p30.mp4")
        if (proxyFile.exists() && proxyFile.length() > 16_384L) {
            proxyFile.setLastModified(System.currentTimeMillis())
            onProgress(1f)
            return@withContext proxyFile
        }

        val shortSide = minOf(meta.width, meta.height).coerceAtLeast(1)
        val scale = if (shortSide > targetShortSide) {
            targetShortSide.toFloat() / shortSide.toFloat()
        } else {
            1.0f
        }
        val outH = ((((meta.height * scale).roundToInt() + 8) / 16) * 16).coerceIn(128, 1280)
        val outW = ((((meta.width * scale).roundToInt() + 8) / 16) * 16).coerceIn(128, 1280)

        // Pass 1: Short-GOP (sync frame forced every 8 frames = ~267ms, no B-frames, CFR 30fps).
        // Pass 2 (auto fallback only if verified GOP > 340ms): All-Intra (sync frame every frame)!
        val firstPass = transcodeShortGopProxyPass(context, sourceUri, meta, pDir, sig, outW, outH, targetBitrate, allIntra = false, onProgress = onProgress)
        if (firstPass != null && firstPass.exists()) {
            val verifiedGopMs = measureMaxGopMsFromFile(firstPass)
            if (verifiedGopMs in 1L..PROXY_MAX_VERIFIED_GOP_MS) {
                firstPass.renameTo(proxyFile)
                proxyFile.setLastModified(System.currentTimeMillis())
                enforceLruCacheCap(context)
                onProgress(1f)
                return@withContext proxyFile
            }
            // Encoder ignored fractional GOP -> retry with strict All-Intra!
            val allIntraPass = transcodeShortGopProxyPass(context, sourceUri, meta, pDir, sig, outW, outH, (targetBitrate * 1.25f).toInt(), allIntra = true, onProgress = onProgress)
            if (allIntraPass != null && allIntraPass.exists()) {
                firstPass.delete()
                allIntraPass.renameTo(proxyFile)
                proxyFile.setLastModified(System.currentTimeMillis())
                enforceLruCacheCap(context)
                onProgress(1f)
                return@withContext proxyFile
            }
            firstPass.renameTo(proxyFile)
            proxyFile.setLastModified(System.currentTimeMillis())
            enforceLruCacheCap(context)
            onProgress(1f)
            return@withContext proxyFile
        }
        return@withContext null
    }

    private suspend fun transcodeShortGopProxyPass(
        context: Context,
        sourceUri: Uri,
        meta: VideoSourceMetadata,
        proxyDir: File,
        sig: Int,
        outW: Int,
        outH: Int,
        targetBitrate: Int,
        allIntra: Boolean,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val tempFile = File(proxyDir, "tmp_proxy_${sig}_${if (allIntra) "intra" else "sgop"}.mp4")
        if (tempFile.exists()) tempFile.delete()

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var eglHelper: ProxyEglHelper? = null
        var decOutSurface: Surface? = null
        var st: SurfaceTexture? = null

        try {
            extractor.setDataSource(context, sourceUri, null)
            var videoTrack = -1
            var inFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    videoTrack = i
                    inFormat = fmt
                    break
                }
            }
            if (videoTrack < 0 || inFormat == null) return@withContext null

            extractor.selectTrack(videoTrack)
            val totalDurUs = max(1_000_000L, meta.durationMs * 1000L)

            val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, PROXY_CFR_FPS)
                // Disable B-frames so frame-grid seek & scrub decode without reordering latency
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                }
                if (allIntra) {
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 0)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    setFloat(MediaFormat.KEY_I_FRAME_INTERVAL, PROXY_KEYFRAME_INTERVAL_SEC)
                } else {
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            eglHelper = ProxyEglHelper(inputSurface, outW, outH)
            eglHelper.makeCurrent()
            val renderer = ProxyOesRenderer()
            val surfaceTexture = SurfaceTexture(renderer.textureId)
            st = surfaceTexture

            val lock = ReentrantLock()
            val cond = lock.newCondition()
            var frameReady = false
            surfaceTexture.setOnFrameAvailableListener {
                lock.withLock {
                    frameReady = true
                    cond.signalAll()
                }
            }
            decOutSurface = Surface(surfaceTexture)

            val inMime = inFormat.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
            decoder = MediaCodec.createDecoderByType(inMime)
            decoder.configure(inFormat, decOutSurface, null, 0)
            decoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxVideoTrack = -1

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var decInDone = false
            var decOutDone = false
            var encDone = false

            // Enforce strict CFR 30fps timeline output (33,333 us per frame) + explicit sync-frame injection
            val cfrStepUs = 1_000_000L / PROXY_CFR_FPS
            var nextCfrPtsUs = 0L
            var emittedFrameCount = 0L
            val syncReqBundle = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
            }

            while (!encDone) {
                currentCoroutineContext().ensureActive()

                if (!decInDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sz = extractor.readSampleData(inBuf, 0)
                            val pts = extractor.sampleTime
                            if (sz < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                decInDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                if (!decOutDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (outIdx >= 0) {
                        val eos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val hasFrame = decInfo.size > 0
                        lock.withLock { frameReady = false }
                        decoder.releaseOutputBuffer(outIdx, hasFrame)

                        if (hasFrame) {
                            lock.withLock {
                                var spins = 0
                                while (!frameReady && spins < 5) {
                                    cond.await(40L, TimeUnit.MILLISECONDS)
                                    spins++
                                }
                            }
                            surfaceTexture.updateTexImage()
                            val mat = FloatArray(16)
                            surfaceTexture.getTransformMatrix(mat)

                            val srcPtsUs = decInfo.presentationTimeUs.coerceAtLeast(0L)
                            // Emit CFR 30fps frames (drop excess if 60/120fps, duplicate if VFR dip)
                            if (srcPtsUs + (cfrStepUs / 2) >= nextCfrPtsUs) {
                                do {
                                    if (allIntra || (emittedFrameCount % PROXY_SYNC_EVERY_N_FRAMES == 0L)) {
                                        try { encoder.setParameters(syncReqBundle) } catch (_: Exception) {}
                                    }
                                    renderer.draw(mat)
                                    eglHelper.setPresentationTime(nextCfrPtsUs * 1000L)
                                    eglHelper.swapBuffers()
                                    emittedFrameCount++
                                    nextCfrPtsUs += cfrStepUs
                                } while (nextCfrPtsUs <= srcPtsUs)
                            }

                            onProgress((srcPtsUs.toFloat() / totalDurUs.toFloat()).coerceIn(0.02f, 0.96f))
                        }

                        if (eos) {
                            decOutDone = true
                            encoder.signalEndOfInputStream()
                        }
                    }
                }

                val eIdx = encoder.dequeueOutputBuffer(encInfo, TIMEOUT_US)
                if (eIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        muxVideoTrack = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                } else if (eIdx >= 0) {
                    val outBuf = encoder.getOutputBuffer(eIdx)
                    if (outBuf != null && encInfo.size > 0 && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        if (muxerStarted && muxVideoTrack >= 0) {
                            outBuf.position(encInfo.offset)
                            outBuf.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(muxVideoTrack, outBuf, encInfo)
                        }
                    }
                    encoder.releaseOutputBuffer(eIdx, false)
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        encDone = true
                    }
                }
            }

            if (muxerStarted) {
                muxer.stop()
                muxerStarted = false
            }
            if (tempFile.exists() && tempFile.length() > 8_192L) {
                return@withContext tempFile
            }
            null
        } catch (_: Exception) {
            if (tempFile.exists()) tempFile.delete()
            null
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { decOutSurface?.release() } catch (_: Exception) {}
            try { st?.release() } catch (_: Exception) {}
            try { eglHelper?.release() } catch (_: Exception) {}
            if (muxerStarted) {
                try { muxer?.stop() } catch (_: Exception) {}
            }
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private class ProxyEglHelper(
        private val surface: Surface,
        private val width: Int,
        private val height: Int
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val ver = IntArray(2)
            EGL14.eglInitialize(eglDisplay, ver, 0, ver, 1)
            val cfgAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            EGL14.eglChooseConfig(eglDisplay, cfgAttribs, 0, configs, 0, 1, num, 0)
            eglContext = EGL14.eglCreateContext(
                eglDisplay,
                configs[0],
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0
            )
            eglSurface = EGL14.eglCreateWindowSurface(
                eglDisplay,
                configs[0],
                surface,
                intArrayOf(EGL14.EGL_NONE),
                0
            )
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
            surface.release()
        }
    }

    private class ProxyOesRenderer {
        val textureId: Int
        private val programId: Int
        private val vb: FloatBuffer

        init {
            val quad = floatArrayOf(
                -1f, -1f, 0f, 0f,
                 1f, -1f, 1f, 0f,
                -1f,  1f, 0f, 1f,
                 1f,  1f, 1f, 1f
            )
            vb = ByteBuffer.allocateDirect(quad.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(quad); position(0) }

            val vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER).also {
                GLES20.glShaderSource(it, """
                    attribute vec4 aPos;
                    attribute vec4 aTex;
                    uniform mat4 uMat;
                    varying vec2 vTex;
                    void main() {
                        gl_Position = aPos;
                        vTex = (uMat * aTex).xy;
                    }
                """.trimIndent())
                GLES20.glCompileShader(it)
            }
            val fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER).also {
                GLES20.glShaderSource(it, """
                    #extension GL_OES_EGL_image_external : require
                    precision mediump float;
                    varying vec2 vTex;
                    uniform samplerExternalOES sTex;
                    void main() {
                        gl_FragColor = texture2D(sTex, vTex);
                    }
                """.trimIndent())
                GLES20.glCompileShader(it)
            }
            programId = GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, vs)
                GLES20.glAttachShader(it, fs)
                GLES20.glLinkProgram(it)
            }
            val t = IntArray(1)
            GLES20.glGenTextures(1, t, 0)
            textureId = t[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        }

        fun draw(stMatrix: FloatArray) {
            GLES20.glUseProgram(programId)
            val aPos = GLES20.glGetAttribLocation(programId, "aPos")
            val aTex = GLES20.glGetAttribLocation(programId, "aTex")
            val uMat = GLES20.glGetUniformLocation(programId, "uMat")

            vb.position(0)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vb)
            GLES20.glEnableVertexAttribArray(aPos)

            vb.position(2)
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, vb)
            GLES20.glEnableVertexAttribArray(aTex)

            GLES20.glUniformMatrix4fv(uMat, 1, false, stMatrix, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
    }

    data class PlaybackProbeResult(
        val droppedPercent: Float,
        val needsProxy: Boolean,
        val hasHardwareAvcEncoder: Boolean,
        val reason: String
    )

    fun hasHardwareH264Encoder(): Boolean {
        return try {
            val list = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                info.isEncoder &&
                    info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) } &&
                    (if (android.os.Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated else !info.name.startsWith("OMX.google."))
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Runs a silent <=2.0s decode timing probe to measure dropped-frame % before building a proxy.
     * If dropped frames < 3% and video is lightweight (<=720p H.264 CFR), no proxy is needed.
     */
    suspend fun runTwoSecondDropFrameProbe(
        context: Context,
        sourceUri: Uri,
        meta: VideoSourceMetadata
    ): PlaybackProbeResult = withContext(Dispatchers.IO) {
        val hwEnc = hasHardwareH264Encoder()
        val shortSide = minOf(meta.width, meta.height)
        val isHevcOrHeavyCodec = meta.codec.contains("hevc", ignoreCase = true) ||
            meta.codec.contains("265", ignoreCase = true) ||
            meta.codec.contains("vp9", ignoreCase = true) ||
            meta.codec.contains("av01", ignoreCase = true)
        val isHighRes = shortSide > 720
        val isHighBitrate = meta.bitrateMbps > 12.0f

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            var trackIdx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val m = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (m.startsWith("video/")) {
                    trackIdx = i
                    fmt = f
                    break
                }
            }
            if (trackIdx < 0 || fmt == null) {
                return@withContext PlaybackProbeResult(0f, false, hwEnc, "No video track")
            }
            extractor.selectTrack(trackIdx)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(fmt, null, null, 0)
            decoder.start()

            val info = MediaCodec.BufferInfo()
            var totalDecoded = 0
            var lateFrames = 0
            val probeStartNs = System.nanoTime()
            var firstPtsUs = -1L

            while (true) {
                val elapsedWallUs = (System.nanoTime() - probeStartNs) / 1000L
                if (elapsedWallUs > 1_800_000L) break // cap silent probe at 1.8s wall-time
                val inIdx = decoder.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val buf = decoder.getInputBuffer(inIdx) ?: continue
                    val sz = extractor.readSampleData(buf, 0)
                    val pts = extractor.sampleTime
                    if (sz < 0 || pts > 2_000_000L) {
                        decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        decoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                        extractor.advance()
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    if (info.size > 0) {
                        if (firstPtsUs < 0L) firstPtsUs = info.presentationTimeUs
                        val mediaElapsedUs = (info.presentationTimeUs - firstPtsUs).coerceAtLeast(0L)
                        val wallNowUs = (System.nanoTime() - probeStartNs) / 1000L
                        totalDecoded++
                        // Frame falls behind real-time 1x budget by > 16.6ms -> counted as dropped
                        if (wallNowUs > mediaElapsedUs + 16_667L) {
                            lateFrames++
                        }
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }

            val dropPct = if (totalDecoded > 0) (lateFrames * 100f) / totalDecoded.toFloat() else 0f
            val isLongGop = meta.maxGopMs > SOURCE_MAX_DIRECT_GOP_MS
            val needsProxy = isLongGop || dropPct >= 3.0f || isHevcOrHeavyCodec || isHighRes || meta.isVfr || isHighBitrate
            val reason = when {
                isLongGop -> "Long-GOP source (${meta.maxGopMs}ms > ${SOURCE_MAX_DIRECT_GOP_MS}ms)"
                dropPct >= 3.0f -> String.format("Probe dropped %.1f%% >= 3%%", dropPct)
                isHevcOrHeavyCodec -> "Heavy codec (${meta.codec.substringAfter('/')})"
                isHighRes -> "Resolution >720p (${meta.width}x${meta.height})"
                meta.isVfr -> "Variable Frame Rate (VFR)"
                isHighBitrate -> String.format("High bitrate (%.1f Mbps)", meta.bitrateMbps)
                else -> String.format("Short-GOP original (%dms, %.1f%% drops)", meta.maxGopMs, dropPct)
            }
            PlaybackProbeResult(dropPct, needsProxy, hwEnc, reason)
        } catch (_: Exception) {
            val fallbackNeed = isHevcOrHeavyCodec || isHighRes || meta.isVfr
            PlaybackProbeResult(if (fallbackNeed) 5f else 0f, fallbackNeed, hwEnc, "Probe fallback")
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

}
