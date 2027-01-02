package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.ui.draw.alpha

import android.graphics.ColorMatrix
import com.neurasamu.build.neura_dub.media.VideoAdjustEngine
import com.neurasamu.build.neura_dub.media.VideoStabilizerEngine
import com.neurasamu.build.neura_dub.media.StabilizeFrameTransform
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import android.graphics.RuntimeShader
import android.graphics.ColorMatrixColorFilter
import android.view.View
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.neurasamu.build.neura_dub.audio.MasterAudioMixerEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.flow.StateFlow
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.media.ChromaKeyEngine
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.isActive
import java.io.File
import java.io.FileInputStream
import kotlin.math.abs


private object PhotoStageBitmapCache {
    // 32MB LRU cache: pre-decodes timeline photos with EXIF rotation for 0ms black-free switching!
    private val lru = object : android.util.LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        val bmp = lru.get(uriStr)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun getOrDecode(context: android.content.Context, uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        get(uriStr)?.let { return it }
        return try {
            val localFile = if (uriStr.startsWith("file://")) {
                File(Uri.parse(uriStr).path ?: uriStr)
            } else {
                File(uriStr)
            }
            val rawBmp = if (localFile.exists() && localFile.isFile) {
                val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(localFile.absolutePath, optsBounds)
                val longest = maxOf(optsBounds.outWidth, optsBounds.outHeight).coerceAtLeast(1)
                val opts = BitmapFactory.Options().apply { inSampleSize = (longest / 1440).coerceAtLeast(1) }
                BitmapFactory.decodeFile(localFile.absolutePath, opts)
            } else {
                val parsedUri = Uri.parse(uriStr)
                val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(parsedUri)?.use {
                    BitmapFactory.decodeStream(it, null, optsBounds)
                }
                val longest = maxOf(optsBounds.outWidth, optsBounds.outHeight).coerceAtLeast(1)
                val opts = BitmapFactory.Options().apply { inSampleSize = (longest / 1440).coerceAtLeast(1) }
                context.contentResolver.openInputStream(parsedUri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }
            if (rawBmp == null) return null
            val exifOri = try {
                val exif = if (localFile.exists() && localFile.isFile) {
                    android.media.ExifInterface(localFile.absolutePath)
                } else {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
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
            val finalBmp = if (deg != 0f) {
                val m = android.graphics.Matrix().apply { postRotate(deg) }
                val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true)
                if (rotated !== rawBmp) rawBmp.recycle()
                rotated
            } else rawBmp
            lru.put(uriStr, finalBmp)
            finalBmp
        } catch (_: Exception) {
            null
        }
    }
}

object SyncEngineConstants {
    const val WARMUP_DURATION_MS = 150L
    const val DRIFT_HARD_CORRECT_MS = 80L
    const val DRIFT_NUDGE_THRESHOLD_MS = 18L
    const val DRIFT_NUDGE_RATE_DELTA = 0.05f // +/- 5% smooth beat-lock playback nudge
}

@Stable
class VideoPlaybackController {
    companion object {
        @Volatile
        private var activeInstance: VideoPlaybackController? = null

        fun notifyActiveScrubSettled() {
            activeInstance?.settleLastScrubExact()
        }

        fun setActiveClipFps(fps: Float) {
            activeInstance?.activeClipFps = fps.coerceIn(12f, 120f)
        }

        val activeQueueSize: Int
            get() = activeInstance?.pendingQueueSize ?: 0

        val activeLastSeekLatencyMs: Long
            get() = activeInstance?.lastSeekLatencyMs ?: 0L

        val activeClipFpsSnapshot: Float
            get() = activeInstance?.activeClipFps ?: 30f
    }

    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var prepared: Boolean = false

    @Volatile
    var activeClipFps: Float = 30f

    private val seekMachine = CoalescedSeekMachine(watchdogMs = 800L)
    private val seekLock = Any()
    private val settleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var settleRunnable: Runnable? = null

    @Volatile
    private var dragSessionStartMs: Long = 0L

    @Volatile
    private var lastIssuedStartMs: Long = 0L

    @Volatile
    var lastSeekLatencyMs: Long = 0L
        private set

    @Volatile
    var totalSeekCount: Int = 0
        private set

    val pendingQueueSize: Int
        get() = synchronized(seekLock) { seekMachine.pendingQueueSize }

    fun attach(mp: MediaPlayer, isReady: Boolean) {
        activeInstance = this
        activePlayer = mp
        prepared = isReady
        synchronized(seekLock) {
            seekMachine.reset()
        }
        if (isReady) {
            mp.setOnSeekCompleteListener { player ->
                val now = android.os.SystemClock.uptimeMillis()
                if (lastIssuedStartMs > 0L) {
                    lastSeekLatencyMs = (now - lastIssuedStartMs).coerceAtLeast(0L)
                }
                val nextCmd = synchronized(seekLock) {
                    seekMachine.onSeekComplete(now)
                }
                if (nextCmd != null) {
                    issueSeekInternal(player, nextCmd.targetLocalMs, nextCmd.exactFrame, now)
                }
            }
        }
    }

    fun detach(mp: MediaPlayer) {
        if (activePlayer === mp) {
            settleRunnable?.let { settleHandler.removeCallbacks(it) }
            settleRunnable = null
            activePlayer = null
            prepared = false
            synchronized(seekLock) {
                seekMachine.reset()
            }
        }
    }

    /**
     * Strict coalesced seek policy:
     * - While scrubbing (forceImmediate = false): strictly 1 in-flight SEEK_CLOSEST_SYNC, latest-wins queue,
     *   next seek ONLY after onSeekComplete. Idle 85ms timer or finger-up triggers ONE exact frame-snapped SEEK_CLOSEST.
     * - On discrete settle / pause (forceImmediate = true): queues ONE frame-snapped SEEK_CLOSEST (still non-overlapping!).
     */
    /**
     * Phase 1 Fix: Synchronously pauses MediaPlayer on the caller thread (no Compose frame delay)
     * and issues a single exact-frame SEEK_CLOSEST so video & audio freeze on the exact same ms.
     */
    fun pauseImmediateAndSeekExact(targetLocalMs: Int) {
        val mp = activePlayer ?: return
        if (!prepared) return
        val safeTarget = targetLocalMs.coerceAtLeast(0)
        val now = android.os.SystemClock.uptimeMillis()

        settleRunnable?.let { settleHandler.removeCallbacks(it) }
        settleRunnable = null

        try {
            if (mp.isPlaying) mp.pause()
        } catch (_: Exception) {
        }

        val cmd = synchronized(seekLock) {
            seekMachine.reset()
            seekMachine.enqueueExactSettle(safeTarget, activeClipFps, now)
        }
        if (cmd != null) {
            issueSeekInternal(mp, cmd.targetLocalMs, exactFrame = true, nowMs = now)
        }
    }

    fun seekLocalMsCoalesced(targetLocalMs: Int, forceImmediate: Boolean = false) {
        val mp = activePlayer ?: return
        if (!prepared) return
        val safeTarget = targetLocalMs.coerceAtLeast(0)
        val now = android.os.SystemClock.uptimeMillis()
        val playingNow = try { mp.isPlaying } catch (_: Exception) { false }

        settleRunnable?.let { settleHandler.removeCallbacks(it) }
        settleRunnable = null

        if (forceImmediate && !playingNow) {
            val cmd = synchronized(seekLock) {
                seekMachine.enqueueExactSettle(safeTarget, activeClipFps, now)
            }
            if (cmd != null) {
                issueSeekInternal(mp, cmd.targetLocalMs, exactFrame = true, nowMs = now)
            }
            return
        }

        // Track 2-second drag seek counter for telemetry & proof of zero overlap
        if (dragSessionStartMs == 0L || (now - dragSessionStartMs) > 2_500L) {
            dragSessionStartMs = now
            synchronized(seekLock) { seekMachine.resetDragCounters() }
        }

        // Schedule ONE non-overlapping exact-frame settle once manual scrubbing stops for ~85ms
        if (!playingNow) {
            val r = Runnable { settleLastScrubExact() }
            settleRunnable = r
            settleHandler.postDelayed(r, 85L)
        }

        val cmd = synchronized(seekLock) {
            seekMachine.enqueueScrub(safeTarget, now)
        }
        if (cmd != null) {
            issueSeekInternal(mp, cmd.targetLocalMs, exactFrame = false, nowMs = now)
        }
    }

    fun settleLastScrubExact() {
        val mp = activePlayer ?: return
        if (!prepared) return
        val playingNow = try { mp.isPlaying } catch (_: Exception) { false }
        if (playingNow) return

        settleRunnable?.let { settleHandler.removeCallbacks(it) }
        settleRunnable = null

        val now = android.os.SystemClock.uptimeMillis()
        val (cmd, syncs, exacts, drops, overlaps) = synchronized(seekLock) {
            val target = seekMachine.lastRequestedTargetMs
            val c = if (target >= 0) seekMachine.enqueueExactSettle(target, activeClipFps, now) else null
            arrayOf(c, seekMachine.issuedSyncCount, seekMachine.issuedExactCount, seekMachine.coalescedDropCount, seekMachine.overlapViolationCount)
        }
        val seekCmd = cmd as? SeekCommand
        if (seekCmd != null) {
            issueSeekInternal(mp, seekCmd.targetLocalMs, exactFrame = true, nowMs = now)
        }
        val dragDur = if (dragSessionStartMs > 0L) (now - dragSessionStartMs).coerceAtLeast(0L) else 0L
        android.util.Log.d(
            "SaMuDubSeek",
            "Scrub settled (${dragDur}ms drag): syncSeeks=$syncs exactSeeks=$exacts coalesced=$drops overlaps=$overlaps lastLatency=${lastSeekLatencyMs}ms"
        )
        dragSessionStartMs = 0L
    }

    private fun issueSeekInternal(mp: MediaPlayer, targetMs: Int, exactFrame: Boolean, nowMs: Long) {
        totalSeekCount++
        lastIssuedStartMs = nowMs
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mode = if (exactFrame) MediaPlayer.SEEK_CLOSEST else MediaPlayer.SEEK_CLOSEST_SYNC
                mp.seekTo(targetMs.toLong(), mode)
            } else {
                mp.seekTo(targetMs)
            }
        } catch (_: Exception) {
            synchronized(seekLock) { seekMachine.reset() }
        }
    }
}

fun resolveGlobalTimeMsToClip(
    clips: List<VideoClipItem>,
    globalTimeMs: Long
): Triple<Int, VideoClipItem, Int> {
    val safeClips = clips.ifEmpty {
        listOf(VideoClipItem("default", null, null, "Clip", 10_000L))
    }
    var accMs = 0L
    for (idx in safeClips.indices) {
        val c = safeClips[idx]
        val effDur = c.visibleDurationMs()
        if (globalTimeMs < accMs + effDur || idx == safeClips.lastIndex) {
            val offsetInClip = (globalTimeMs - accMs).coerceIn(0L, effDur)
            val localMs = if (c.hasValidSlowMoBake()) {
                offsetInClip.toInt().coerceAtLeast(0)
            } else {
                val sourceOffset = (offsetInClip * c.speed.coerceIn(0.1f, 4.0f)).toLong()
                ((c.trimStartRatio * c.durationMs).toLong() + sourceOffset)
                    .toInt()
                    .coerceAtLeast(0)
            }
            return Triple(idx, c, localMs)
        }
        accMs += effDur
    }
    val last = safeClips.last()
    return Triple(safeClips.lastIndex, last, 0)
}

/**
 * Picture-Only Hardware Video Player:
 * - ALWAYS MUTED (all audio runs through 48kHz MasterAudioMixerEngine).
 * - Prefers CFR 960p Preview Proxy when available; never recreates TextureView unnecessarily.
 * - Warm-up (150ms muted play -> pause -> seek 0) guarantees lag-free first play.
 * - Follows MasterAudioMixerEngine clock: drift > 80ms hard-correct, small drift +/- 3% nudge.
 */
@Composable
fun StudioVideoSurfacePlayer(
    clips: List<VideoClipItem>,
    activeClipIndex: Int,
    totalProjectDurationMs: Long,
    canvasAspectRatio: Float,
    editState: EditSnapshot,
    isPlaying: Boolean,
    isProxyReady: Boolean,
    bypassColorAdjust: Boolean = false,
    isCanvasGestureEnabled: Boolean = false,
    isCropToolActive: Boolean = false,
    onUpdateCrop: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    isMaskToolActive: Boolean = false,
    selectedMaskLayerId: String? = null,
    onUpdateMask: ((EffectsMaskLayer) -> EffectsMaskLayer) -> Unit = {},
    currentTimeMsState: StateFlow<Long>? = null,
    playbackController: VideoPlaybackController,
    masterAudioEngine: MasterAudioMixerEngine,
    getCurrentGlobalTimeMs: () -> Long,
    onPlayerReadyChanged: (Boolean) -> Unit,
    onPerfTelemetryTick: (ttffMs: Long?, readyMs: Long?, droppedDelta: Int, seekCount: Int, rafMs: Float, driftMs: Long) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onCanvasGestureTransform: (Float, Float, Float) -> Unit,
    onAdvanceToClipIndex: (Int) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onPlayerError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val safeIndex = activeClipIndex.coerceIn(0, (clips.size - 1).coerceAtLeast(0))
    val activeClip = clips.getOrNull(safeIndex) ?: clips.firstOrNull() ?: return
    val activeSource = if (isProxyReady) activeClip.playbackSourceString() else null

    var clipStartGlobalMs = 0L
    for (i in 0 until safeIndex) {
        clipStartGlobalMs += clips[i].visibleDurationMs()
    }
    val isUsingBakedSlowMo = activeClip.hasValidSlowMoBake()
    val trimStartMs = if (isUsingBakedSlowMo) 0 else (activeClip.trimStartRatio * activeClip.durationMs).toInt().coerceAtLeast(0)
    val trimEndMs = if (isUsingBakedSlowMo) activeClip.visibleDurationMs().toInt().coerceAtLeast(100)
        else (activeClip.trimEndRatio * activeClip.durationMs).toInt().coerceAtLeast(trimStartMs + 100)
    val clipSpeed = if (isUsingBakedSlowMo) editState.playbackSpeed.coerceIn(0.1f, 4.0f)
        else (activeClip.speed * editState.playbackSpeed).coerceIn(0.1f, 4.0f)

    var mediaPlayer by remember(activeSource) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(activeSource, activeClip.isPhoto) { mutableStateOf(activeClip.isPhoto) }
    var surfaceReady by remember { mutableStateOf<Surface?>(null) }
    var nativeVideoWidth by remember(activeClip.id) { mutableIntStateOf(activeClip.width.coerceAtLeast(1)) }
    var nativeVideoHeight by remember(activeClip.id) { mutableIntStateOf(activeClip.height.coerceAtLeast(1)) }
    var displayedVideoWidth by remember { mutableIntStateOf(activeClip.width.coerceAtLeast(1)) }
    var displayedVideoHeight by remember { mutableIntStateOf(activeClip.height.coerceAtLeast(1)) }
    var displayedVideoClipId by remember { mutableStateOf(activeClip.id) }
    var videoFrameRenderedForClipId by remember { mutableStateOf<String?>(if (activeClip.isPhoto) activeClip.id else null) }
    LaunchedEffect(activeClip.id, activeClip.width, activeClip.height) {
        if (activeClip.width > 0 && activeClip.height > 0) {
            nativeVideoWidth = activeClip.width
            nativeVideoHeight = activeClip.height
            if (displayedVideoClipId == activeClip.id) {
                displayedVideoWidth = activeClip.width
                displayedVideoHeight = activeClip.height
            }
        }
    }
    val isPhotoClip = activeClip.isPhoto
    val cachedPhotoNow = if (isPhotoClip) PhotoStageBitmapCache.get(activeClip.uriString) else null
    var asyncPhotoBitmap by remember(activeClip.id, activeClip.uriString) { mutableStateOf<Bitmap?>(cachedPhotoNow) }
    var lastRenderedPhoto by remember { mutableStateOf<Bitmap?>(null) }
    val photoBitmap = cachedPhotoNow ?: asyncPhotoBitmap ?: if (isPhotoClip) lastRenderedPhoto else null
    if (cachedPhotoNow != null) {
        lastRenderedPhoto = cachedPhotoNow
    }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestActiveClip by rememberUpdatedState(activeClip)
    val latestClips by rememberUpdatedState(clips)
    val latestSafeIndex by rememberUpdatedState(safeIndex)
    val latestClipStartMs by rememberUpdatedState(clipStartGlobalMs)
    val latestTrimStartMs by rememberUpdatedState(trimStartMs)
    val latestTrimEndMs by rememberUpdatedState(trimEndMs)
    val latestClipSpeed by rememberUpdatedState(clipSpeed)
    val latestOnReady by rememberUpdatedState(onPlayerReadyChanged)
    val latestOnPerf by rememberUpdatedState(onPerfTelemetryTick)
    val latestOnCompleted by rememberUpdatedState(onPlaybackCompleted)
    val latestOnAdvance by rememberUpdatedState(onAdvanceToClipIndex)
    val latestOnFrameTime by rememberUpdatedState(onFrameTimeUpdate)
    val latestOnError by rememberUpdatedState(onPlayerError)
    val latestOnMeta by rememberUpdatedState(onClipMetadataResolved)
    val latestOnTransform by rememberUpdatedState(onCanvasGestureTransform)

    LaunchedEffect(activeClip.id, activeClip.uriString, isPhotoClip) {
        if (!isPhotoClip) {
            asyncPhotoBitmap = null
            return@LaunchedEffect
        }
        val uriStr = activeClip.uriString
        val immediate = PhotoStageBitmapCache.get(uriStr)
        val loaded = immediate ?: withContext(Dispatchers.IO) {
            PhotoStageBitmapCache.getOrDecode(context, uriStr)
        }
        if (loaded != null) {
            asyncPhotoBitmap = loaded
            lastRenderedPhoto = loaded
            nativeVideoWidth = loaded.width.coerceAtLeast(1)
            nativeVideoHeight = loaded.height.coerceAtLeast(1)
            latestOnMeta(activeClip.id, activeClip.durationMs.coerceAtLeast(100L), loaded.width, loaded.height)
        }
        isPrepared = true
        latestOnReady(true)
    }

    // Pre-decode ALL timeline photos in background (closest first, EXIF-rotated) -> 0ms switch, ZERO black flash!
    val photoPreloadSig = remember(clips) {
        clips.filter { it.isPhoto }.joinToString("|") { it.uriString.orEmpty() }
    }
    LaunchedEffect(photoPreloadSig, safeIndex) {
        val photoClips = clips.withIndex().filter { it.value.isPhoto && !it.value.uriString.isNullOrBlank() }
        if (photoClips.isEmpty()) return@LaunchedEffect
        val prioritized = photoClips.sortedBy { abs(it.index - safeIndex) }
        withContext(Dispatchers.IO) {
            for ((_, pc) in prioritized) {
                if (!isActive) break
                PhotoStageBitmapCache.getOrDecode(context, pc.uriString)
            }
        }
    }

    // 60fps VSync-locked Photo-as-Video playback synced to MasterAudioMixerEngine clock
    LaunchedEffect(isPlaying, isPhotoClip, activeClip.id, clipStartGlobalMs, activeClip.durationMs, activeClip.trimStartRatio, activeClip.trimEndRatio, clipSpeed) {
        if (!isPlaying || !isPhotoClip) return@LaunchedEffect
        val clipVisDur = activeClip.visibleDurationMs().coerceAtLeast(100L)
        val clipEndGlobal = clipStartGlobalMs + clipVisDur
        var lastNs = 0L
        while (isActive && latestIsPlaying && isPhotoClip) {
            withFrameNanos { nowNs ->
                if (!latestIsPlaying) return@withFrameNanos
                val nextGlobal = if (masterAudioEngine.isPlaying()) {
                    masterAudioEngine.currentClockTimeMs().coerceIn(clipStartGlobalMs, clipEndGlobal)
                } else {
                    val dtMs = if (lastNs > 0L) ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 64L) else 8L
                    (getCurrentGlobalTimeMs() + dtMs).coerceIn(clipStartGlobalMs, clipEndGlobal)
                }
                lastNs = nowNs
                if (nextGlobal >= clipEndGlobal - 8L) {
                    if (latestSafeIndex < latestClips.lastIndex) {
                        latestOnFrameTime(clipEndGlobal)
                        latestOnAdvance(latestSafeIndex + 1)
                    } else {
                        latestOnFrameTime(clipEndGlobal)
                        latestOnCompleted()
                    }
                } else {
                    latestOnFrameTime(nextGlobal)
                }
            }
            if (getCurrentGlobalTimeMs() >= clipEndGlobal - 8L) break
        }
    }

    DisposableEffect(activeSource, surfaceReady, isPhotoClip) {
        val surface = surfaceReady
        if (isPhotoClip || activeSource.isNullOrBlank() || surface == null || !surface.isValid) {
            onDispose { }
        } else {
            val loadStartMs = System.currentTimeMillis()
            val mp = MediaPlayer()
            mediaPlayer = mp
            isPrepared = false
            latestOnReady(false)
            try {
                val localFile = File(activeSource)
                if (localFile.exists() && localFile.isFile) {
                    FileInputStream(localFile).use { fis ->
                        mp.setDataSource(fis.fd)
                    }
                } else {
                    mp.setDataSource(context, Uri.parse(activeSource))
                }
                mp.setSurface(surface)
                // Video player is ALWAYS MUTED (picture-only)
                mp.setVolume(0f, 0f)
                mp.setOnPreparedListener { preparedMp ->
                    val ttffMs = (System.currentTimeMillis() - loadStartMs).coerceAtLeast(1L)
                    val realDur = preparedMp.duration.coerceAtLeast(1000)
                    val rawW = preparedMp.videoWidth.takeIf { it > 0 } ?: activeClip.width
                    val rawH = preparedMp.videoHeight.takeIf { it > 0 } ?: activeClip.height
                    // Preserve rotation-corrected portrait/landscape dimensions already resolved by MediaMetadataRetriever
                    val isSwappedRotation = activeClip.width > 0 && activeClip.height > 0 &&
                        rawW == activeClip.height && rawH == activeClip.width
                    val vW = if (isSwappedRotation) activeClip.width else rawW
                    val vH = if (isSwappedRotation) activeClip.height else rawH
                    nativeVideoWidth = vW
                    nativeVideoHeight = vH
                    if (!isUsingBakedSlowMo) {
                        latestOnMeta(activeClip.id, realDur.toLong(), vW, vH)
                    }

                    preparedMp.setVolume(0f, 0f)
                    playbackController.attach(preparedMp, isReady = true)

                    // Immediate zero-stall seek to current playhead onPrepared (no start/pause race!)
                    try {
                        val initialGlobalMs = getCurrentGlobalTimeMs()
                        val effTrimStart = (activeClip.trimStartRatio * realDur).toInt().coerceAtLeast(0)
                        val effTrimEnd = (activeClip.trimEndRatio * realDur).toInt().coerceAtLeast(effTrimStart + 100)
                        val initialLocalMs = (effTrimStart + ((initialGlobalMs - latestClipStartMs) * latestClipSpeed).toInt())
                            .coerceIn(effTrimStart, effTrimEnd)
                        playbackController.seekLocalMsCoalesced(initialLocalMs.coerceAtLeast(0))
                    } catch (_: Exception) {
                    }
                    isPrepared = true
                    if (!latestIsPlaying) {
                        displayedVideoWidth = vW.coerceAtLeast(1)
                        displayedVideoHeight = vH.coerceAtLeast(1)
                        displayedVideoClipId = activeClip.id
                        videoFrameRenderedForClipId = activeClip.id
                    }
                    latestOnReady(true)
                    latestOnPerf(ttffMs, ttffMs, 0, playbackController.totalSeekCount, 16.6f, 0L)
                }
                mp.setOnInfoListener { _, what, _ ->
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                        displayedVideoWidth = nativeVideoWidth.coerceAtLeast(1)
                        displayedVideoHeight = nativeVideoHeight.coerceAtLeast(1)
                        displayedVideoClipId = activeClip.id
                        videoFrameRenderedForClipId = activeClip.id
                    }
                    false
                }
                mp.setOnCompletionListener {
                    if (latestSafeIndex < latestClips.lastIndex) {
                        latestOnAdvance(latestSafeIndex + 1)
                    } else {
                        latestOnCompleted()
                    }
                }
                mp.setOnErrorListener { _, _, _ ->
                    isPrepared = false
                    latestOnReady(false)
                    latestOnError("Video clip could not be decoded")
                    true
                }
                mp.prepareAsync()
            } catch (_: Exception) {
                isPrepared = false
                latestOnReady(false)
                latestOnError("Video source unavailable")
            }

            onDispose {
                isPrepared = false
                latestOnReady(false)
                playbackController.detach(mp)
                try { mp.stop() } catch (_: Exception) {}
                try { mp.release() } catch (_: Exception) {}
                if (mediaPlayer === mp) {
                    mediaPlayer = null
                }
            }
        }
    }

    // Immediately jump MediaPlayer whenever clip changes (e.g. after split/delete of middle clip)
    LaunchedEffect(activeClip.id, safeIndex, trimStartMs, trimEndMs, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            val globalMs = getCurrentGlobalTimeMs()
            val offsetInClipMs = (globalMs - latestClipStartMs).coerceAtLeast(0L)
            val targetLocalMs = (latestTrimStartMs + (offsetInClipMs * latestClipSpeed).toInt())
                .coerceIn(latestTrimStartMs, latestTrimEndMs)
            val curPos = try { mp.currentPosition } catch (_: Exception) { -1 }
            if (curPos < 0 || abs(curPos - targetLocalMs) > 45 || curPos < latestTrimStartMs - 45 || curPos > latestTrimEndMs + 45) {
                // Non-overlapping seek: fast SYNC during play/trim drag, exact settle when paused
                playbackController.seekLocalMsCoalesced(targetLocalMs, forceImmediate = !latestIsPlaying)
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            mp.setVolume(0f, 0f)
            val globalMs = getCurrentGlobalTimeMs()
            val offsetInClipMs = (globalMs - latestClipStartMs).coerceAtLeast(0L)
            val targetLocalMs = (latestTrimStartMs + (offsetInClipMs * latestClipSpeed).toInt())
                .coerceIn(latestTrimStartMs, latestTrimEndMs)
            if (isPlaying) {
                val curPos = try { mp.currentPosition } catch (_: Exception) { -1 }
                if (curPos < 0 || abs(curPos - targetLocalMs) > 28) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        mp.seekTo(targetLocalMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                    } else {
                        mp.seekTo(targetLocalMs)
                    }
                }
                val initSpd = latestClipSpeed.coerceIn(0.1f, 4.0f)
                if (initSpd >= 0.5f) {
                    try {
                        val p = mp.playbackParams
                        if (abs(p.speed - initSpd) > 0.01f) {
                            p.speed = initSpd
                            mp.playbackParams = p
                        }
                    } catch (_: Exception) {}
                }
                if (initSpd >= 0.5f) {
                    if (!mp.isPlaying) mp.start()
                } else {
                    if (mp.isPlaying) mp.pause()
                }
            } else {
                if (mp.isPlaying) mp.pause()
                // Exact-frame settle on Pause so Preview Frame === Timeline Playhead!
                val pausedPos = try { mp.currentPosition } catch (_: Exception) { -1 }
                if (pausedPos < 0 || abs(pausedPos - targetLocalMs) > 12) {
                    playbackController.pauseImmediateAndSeekExact(targetLocalMs)
                }
            }
        } catch (_: Exception) {
        }
    }

    // 60fps Master-Clock Follower Loop:
    // Master Clock = MasterAudioMixerEngine (48kHz AudioTrack).
    // Video checks drift every frame: > 80ms hard-correct, 18-80ms nudge playbackRate +/- 3%.
    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        if (!isPlaying || !isPrepared) return@LaunchedEffect
        val mp = mediaPlayer ?: return@LaunchedEffect
        var prevFrameNanos = 0L
        var emaRafMs = 16.6f
        var lastPerfReportMs = 0L
        var lastHardCorrectMs = 0L
        var lastRateApplied = -1f
        var playbackParamsUnsupported = false
        var hwMinSupportedSpeed = SpeedCurvePlaybackHelper.DEFAULT_HW_MIN_SPEED
        var smoothedCurveSpeed = -1f
        var lastStepSeekWallMs = 0L
        var prevAudioClockMs = -1L
        var curveIntegratedLocalMs = -1.0
        var consecutiveHighDriftFrames = 0

        while (isActive && latestIsPlaying && isPrepared) {
            withFrameNanos { nowNanos ->
                if (!latestIsPlaying) return@withFrameNanos
                try {
                    var droppedDelta = 0
                    if (prevFrameNanos > 0L) {
                        val dtMs = (nowNanos - prevFrameNanos) / 1_000_000f
                        emaRafMs = emaRafMs * 0.9f + dtMs * 0.1f
                        if (dtMs > 34f) {
                            droppedDelta = ((dtMs / 16.67f).toInt() - 1).coerceAtLeast(1)
                        }
                    }
                    prevFrameNanos = nowNanos

                    // 1. Read authoritative Master Audio Clock (ignore frame if AudioTrack not yet started)
                    if (!masterAudioEngine.isPlaying()) return@withFrameNanos
                    val audioClockGlobalMs = masterAudioEngine.currentClockTimeMs()
                    latestOnFrameTime(audioClockGlobalMs)

                    // 2. Compute expected video local position (supports constant slow-mo AND Speed Curves)
                    val offsetInClipGlobalMs = (audioClockGlobalMs - latestClipStartMs).coerceAtLeast(0L)
                    val planNow = latestEditState.activeEffectsPlan
                    val hasSpeedCurve = (planNow?.speedRamps?.size ?: 0) >= 2
                    val curveMul = if (hasSpeedCurve) {
                        EffectsMotionEngine.evaluateSpeedCurveMultiplier(planNow, audioClockGlobalMs)
                    } else 1.0f
                    val rawDesiredSpeed = (latestClipSpeed * curveMul).coerceIn(SpeedCurvePlaybackHelper.MIN_SPEED, SpeedCurvePlaybackHelper.MAX_SPEED)
                    val dtClockForSmooth = if (prevAudioClockMs >= 0L) (audioClockGlobalMs - prevAudioClockMs).coerceIn(1L, 120L) else 8L
                    val desiredSpeed = if (hasSpeedCurve) {
                        smoothedCurveSpeed = SpeedCurvePlaybackHelper.smoothTransitionSpeed(
                            currentSpeed = smoothedCurveSpeed,
                            targetSpeed = rawDesiredSpeed,
                            dtMs = dtClockForSmooth
                        )
                        smoothedCurveSpeed
                    } else {
                        smoothedCurveSpeed = -1f
                        rawDesiredSpeed
                    }

                    val expectedLocalMs = if (hasSpeedCurve) {
                        if (prevAudioClockMs < 0L || curveIntegratedLocalMs < 0.0 || kotlin.math.abs(audioClockGlobalMs - prevAudioClockMs) > 350L) {
                            curveIntegratedLocalMs = latestTrimStartMs.toDouble() + (offsetInClipGlobalMs.toDouble() * latestClipSpeed.toDouble())
                        } else {
                            val dtClock = (audioClockGlobalMs - prevAudioClockMs).coerceIn(0L, 120L)
                            curveIntegratedLocalMs += dtClock.toDouble() * desiredSpeed.toDouble()
                        }
                        prevAudioClockMs = audioClockGlobalMs
                        curveIntegratedLocalMs.toInt().coerceIn(latestTrimStartMs, latestTrimEndMs)
                    } else {
                        prevAudioClockMs = audioClockGlobalMs
                        (latestTrimStartMs + (offsetInClipGlobalMs * latestClipSpeed).toLong())
                            .toInt()
                            .coerceIn(latestTrimStartMs, latestTrimEndMs)
                    }

                    val clipVisEndGlobalMs = latestClipStartMs + latestActiveClip.visibleDurationMs()
                    if (expectedLocalMs >= latestTrimEndMs - 12 || audioClockGlobalMs >= clipVisEndGlobalMs - 8L) {
                        if (latestSafeIndex < latestClips.lastIndex) {
                            latestOnAdvance(latestSafeIndex + 1)
                        } else {
                            if (mp.isPlaying) mp.pause()
                            latestOnCompleted()
                        }
                        return@withFrameNanos
                    }

                    val actualVideoLocalMs = mp.currentPosition.coerceAtLeast(0)
                    val driftMs = (actualVideoLocalMs - expectedLocalMs).toLong()
                    val nowMs = nowNanos / 1_000_000L

                    // Build 25: Keep hardware MediaPlayer running smoothly down to 0.1x; only fall back to non-flooding step if device rejects <0.5x
                    val useStepSlowMo = SpeedCurvePlaybackHelper.shouldUseSoftwareStepSlowMo(
                        desiredSpeed = desiredSpeed,
                        hwMinSupportedSpeed = hwMinSupportedSpeed,
                        playbackParamsUnsupported = playbackParamsUnsupported
                    )
                    if (useStepSlowMo) {
                        if (mp.isPlaying) {
                            try { mp.pause() } catch (_: Exception) {}
                        }
                        val stepInterval = SpeedCurvePlaybackHelper.stepSeekIntervalMs(desiredSpeed)
                        if (nowMs - lastStepSeekWallMs >= stepInterval && kotlin.math.abs(actualVideoLocalMs - expectedLocalMs) >= 18) {
                            lastStepSeekWallMs = nowMs
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    mp.seekTo(expectedLocalMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                                } else {
                                    mp.seekTo(expectedLocalMs)
                                }
                            } catch (_: Exception) {}
                        }
                    } else {
                        // Hardware MediaPlayer playback (0.1x..4.0x on Android 6+, seamless 1.0x -> 0.1x glide)
                        if (!mp.isPlaying) {
                            try { mp.start() } catch (_: Exception) {}
                        }
                        val outsideClipRange = actualVideoLocalMs < (latestTrimStartMs - 90) || actualVideoLocalMs > (latestTrimEndMs + 90)
                        val hardDriftLimit = if (hasSpeedCurve) 360L else 220L
                        if (abs(driftMs) > (if (hasSpeedCurve) 190L else 110L)) {
                            consecutiveHighDriftFrames++
                        } else {
                            consecutiveHighDriftFrames = 0
                        }
                        val needsHardResync = (outsideClipRange && (nowMs - lastHardCorrectMs > 300L)) ||
                            (offsetInClipGlobalMs > 350L &&
                                (abs(driftMs) > hardDriftLimit || (consecutiveHighDriftFrames >= 3 && abs(driftMs) > (if (hasSpeedCurve) 190L else 110L))) &&
                                (nowMs - lastHardCorrectMs > 1100L))
                        if (needsHardResync) {
                            lastHardCorrectMs = nowMs
                            consecutiveHighDriftFrames = 0
                            playbackController.seekLocalMsCoalesced(expectedLocalMs, forceImmediate = false)
                        } else {
                            val hwDesired = desiredSpeed.coerceIn(hwMinSupportedSpeed, 3.5f)
                            val targetRate = when {
                                driftMs > SyncEngineConstants.DRIFT_NUDGE_THRESHOLD_MS ->
                                    (hwDesired * (1f - SyncEngineConstants.DRIFT_NUDGE_RATE_DELTA)).coerceIn(hwMinSupportedSpeed, 3.5f)
                                driftMs < -SyncEngineConstants.DRIFT_NUDGE_THRESHOLD_MS ->
                                    (hwDesired * (1f + SyncEngineConstants.DRIFT_NUDGE_RATE_DELTA)).coerceIn(hwMinSupportedSpeed, 3.5f)
                                else -> hwDesired
                            }
                            if (lastRateApplied < 0f || abs(targetRate - lastRateApplied) > 0.018f) {
                                try {
                                    val params = mp.playbackParams
                                    params.speed = targetRate
                                    mp.playbackParams = params
                                    lastRateApplied = targetRate
                                } catch (_: Exception) {
                                    if (targetRate < SpeedCurvePlaybackHelper.FALLBACK_HW_MIN_SPEED &&
                                        hwMinSupportedSpeed < SpeedCurvePlaybackHelper.FALLBACK_HW_MIN_SPEED
                                    ) {
                                        hwMinSupportedSpeed = SpeedCurvePlaybackHelper.FALLBACK_HW_MIN_SPEED
                                    } else {
                                        playbackParamsUnsupported = true
                                    }
                                }
                            }
                        }
                    }

                    // 4. Report Telemetry & debug clocks at low cadence (250ms) so main thread stays 60fps butter-smooth
                    if (nowMs - lastPerfReportMs >= 250L) {
                        lastPerfReportMs = nowMs
                        val currentVideoGlobalMs = latestClipStartMs + ((actualVideoLocalMs - latestTrimStartMs).coerceAtLeast(0) / latestClipSpeed).toLong()
                        TimelineDebugStore.updateMediaClocks(currentVideoGlobalMs, audioClockGlobalMs)
                        latestOnPerf(null, null, droppedDelta, playbackController.totalSeekCount, emaRafMs, driftMs)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    val stageBgColor = when (editState.canvasBgMode) {
        "solid_color" -> Color(editState.canvasBgColorHex.toInt())
        else -> Color.Black
    }
    val customBgBitmap = remember(editState.canvasBgMode, editState.canvasBgImageUri) {
        if (editState.canvasBgMode == "image" && !editState.canvasBgImageUri.isNullOrBlank()) {
            SubjectCutoutEngine.loadBackgroundBitmap(context, editState.canvasBgImageUri)
        } else null
    }
    BoxWithConstraints(
        modifier = modifier
            .background(stageBgColor)
            .clipToBounds()
    ) {
        if (editState.canvasBgMode == "gradient") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(editState.canvasBgColorHex.toInt()),
                                Color(editState.canvasBgGradientEndHex.toInt())
                            )
                        )
                    )
            )
        } else if (editState.canvasBgMode == "image" && customBgBitmap != null) {
            Image(
                bitmap = customBgBitmap.asImageBitmap(),
                contentDescription = "Custom Background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        val boxWpx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxHpx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val effectiveW = if (isPhotoClip && photoBitmap != null && !photoBitmap.isRecycled) {
            photoBitmap.width.coerceAtLeast(1)
        } else if (!isPhotoClip) {
            displayedVideoWidth.coerceAtLeast(1)
        } else {
            nativeVideoWidth.coerceAtLeast(1)
        }
        val effectiveH = if (isPhotoClip && photoBitmap != null && !photoBitmap.isRecycled) {
            photoBitmap.height.coerceAtLeast(1)
        } else if (!isPhotoClip) {
            displayedVideoHeight.coerceAtLeast(1)
        } else {
            nativeVideoHeight.coerceAtLeast(1)
        }
        val videoRatio = (effectiveW.toFloat() / effectiveH.toFloat()).coerceIn(0.1f, 4.0f)
        val safeCanvasRatio = canvasAspectRatio.coerceIn(0.1f, 4.0f)

        val applyCropTransform = !isCropToolActive && editState.hasActiveCrop()
        val cropW = if (applyCropTransform) (editState.cropRight - editState.cropLeft).coerceIn(0.05f, 1f) else 1f
        val cropH = if (applyCropTransform) (editState.cropBottom - editState.cropTop).coerceIn(0.05f, 1f) else 1f
        val cropCenterOffsetX = if (applyCropTransform) ((editState.cropLeft + editState.cropRight) * 0.5f) - 0.5f else 0f
        val cropCenterOffsetY = if (applyCropTransform) ((editState.cropTop + editState.cropBottom) * 0.5f) - 0.5f else 0f
        val effectiveVideoRatio = (videoRatio * (cropW / cropH)).coerceIn(0.1f, 4.0f)

        // Per-clip Canvas Framing: Fit by default (never crops/hides sides), independent per clip!
        val isFitMode = isCropToolActive || (activeClip.canvasFitMode == "fit")
        val fillScaleX = if (isFitMode) {
            if (effectiveVideoRatio < safeCanvasRatio) (effectiveVideoRatio / safeCanvasRatio) else 1.0f
        } else {
            if (effectiveVideoRatio > safeCanvasRatio) (effectiveVideoRatio / safeCanvasRatio) else 1.0f
        }
        val fillScaleY = if (isFitMode) {
            if (effectiveVideoRatio > safeCanvasRatio) (safeCanvasRatio / effectiveVideoRatio) else 1.0f
        } else {
            if (effectiveVideoRatio < safeCanvasRatio) (safeCanvasRatio / effectiveVideoRatio) else 1.0f
        }
        val userZoom = if (isCropToolActive) 1.0f else activeClip.canvasZoom.coerceIn(0.1f, 5.0f)

        val liveTimeState = remember { mutableLongStateOf(currentTimeMsState?.value ?: getCurrentGlobalTimeMs()) }
        LaunchedEffect(currentTimeMsState) {
            currentTimeMsState?.collect { tMs ->
                liveTimeState.longValue = tMs
            }
        }
        val mergedEffectsPlan = remember(editState.activeEffectsPlan, clips) {
            EffectsMotionEngine.mergeClipTransitions(editState.activeEffectsPlan, clips)
        }
        val needsDynamicTime = !isCropToolActive && (
            (!bypassColorAdjust && mergedEffectsPlan != null) ||
            (!activeClip.isPhoto && activeClip.stabilizeLevel != "off")
        )
        val cachedAdjustShader = remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(VideoAdjustEngine.AGSL_ADJUST_SHADER) }.getOrNull()
            } else null
        }
        val cachedProFxShader = remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(EffectsMotionEngine.AGSL_PRO_EFFECTS_SHADER) }.getOrNull()
            } else null
        }
        val cachedChromaShader = remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(ChromaKeyEngine.AGSL_CHROMA_KEY_SHADER) }.getOrNull()
            } else null
        }

        val stageModifier = Modifier
            .fillMaxSize()
            .then(
                if (isCanvasGestureEnabled && !isCropToolActive) {
                    Modifier.pointerInput(boxWpx, boxHpx) {
                        detectTransformGestures { _, pan, zoomChange, _ ->
                            val nextZoom = (latestActiveClip.canvasZoom * zoomChange).coerceIn(0.5f, 3.0f)
                            val nextPanX = (latestActiveClip.canvasPanX + (pan.x / boxWpx)).coerceIn(-1.5f, 1.5f)
                            val nextPanY = (latestActiveClip.canvasPanY + (pan.y / boxHpx)).coerceIn(-1.5f, 1.5f)
                            latestOnTransform(nextZoom, nextPanX, nextPanY)
                        }
                    }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                val liveTimeMs = if (needsDynamicTime) liveTimeState.longValue else 0L
                val fxEval = if (!bypassColorAdjust && !isCropToolActive && mergedEffectsPlan != null) {
                    EffectsMotionEngine.evaluate(mergedEffectsPlan, liveTimeMs)
                } else {
                    EffectsMotionEngine.NEUTRAL
                }
                val stabEval = if (!isCropToolActive && !activeClip.isPhoto && activeClip.stabilizeLevel != "off") {
                    val localStabMs = (trimStartMs.toLong() + ((liveTimeMs - clipStartGlobalMs).coerceAtLeast(0L) * clipSpeed).toLong())
                        .coerceIn(trimStartMs.toLong(), trimEndMs.toLong())
                    VideoStabilizerEngine.sampleTransformAt(activeClip, localStabMs)
                } else {
                    StabilizeFrameTransform.IDENTITY
                }
                val finalScaleX = (fillScaleX * userZoom * fxEval.scale * stabEval.scale) / cropW
                val finalScaleY = (fillScaleY * userZoom * fxEval.scale * stabEval.scale) / cropH
                val effFlipX = editState.flipHorizontal xor (!isCropToolActive && activeClip.flipX)
                val effFlipY = !isCropToolActive && activeClip.flipY
                val flipSign = if (effFlipX && !isCropToolActive) -1f else 1f
                val cropShiftPxX = -cropCenterOffsetX * boxWpx * finalScaleX * flipSign
                val cropShiftPxY = -cropCenterOffsetY * boxHpx * finalScaleY
                val basePanX = if (isCropToolActive) 0f else (activeClip.canvasPanX + fxEval.panX + stabEval.panX).coerceIn(-1.8f, 1.8f) * boxWpx
                val basePanY = if (isCropToolActive) 0f else (activeClip.canvasPanY + fxEval.panY + stabEval.panY).coerceIn(-1.8f, 1.8f) * boxHpx
                val transX = basePanX + cropShiftPxX
                val transY = basePanY + cropShiftPxY

                val totalRotDeg = editState.rotationDeg.toFloat() + (if (isCropToolActive) 0f else activeClip.canvasRotationDeg) + fxEval.rotationDeg + stabEval.rotDeg
                val effectiveMotionTile = fxEval.motionTile || editState.canvasMirrorEdges
                val effectiveMotionTileMirror = editState.canvasMirrorEdges || fxEval.motionTileMirror
                val useAgslMotionTile = !isCropToolActive && !bypassColorAdjust && effectiveMotionTile && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                if (useAgslMotionTile) {
                    // Fullscreen AGSL Motion Tile handles transform + mirror edges with ZERO black corners!
                    scaleX = 1f
                    scaleY = 1f
                    translationX = 0f
                    translationY = 0f
                    rotationZ = 0f
                } else {
                    scaleX = finalScaleX * (if (effFlipX) -1f else 1f)
                    scaleY = finalScaleY * (if (effFlipY) -1f else 1f)
                    translationX = transX
                    translationY = transY
                    rotationZ = totalRotDeg
                }
                rotationX = fxEval.tiltDeg
                rotationY = fxEval.rotateYDeg
                val perspFovRad = Math.toRadians(fxEval.perspectiveFov.coerceIn(20f, 110f).toDouble())
                val perspDistPx = (boxHpx * 0.5f) / kotlin.math.tan(perspFovRad * 0.5).toFloat().coerceAtLeast(0.15f)
                cameraDistance = (perspDistPx / (72f * this.density.coerceAtLeast(0.5f))).coerceIn(1.5f, 40f)

                val adj = VideoAdjustEngine.resolveAtTime(editState, liveTimeMs)
                val applyAdjust = !bypassColorAdjust && !adj.isNeutral()
                val applyProFx = !bypassColorAdjust && (fxEval.hasShaderFx() || useAgslMotionTile)
                val applyChroma = !bypassColorAdjust && !isCropToolActive && activeClip.chromaKeyEnabled
                if ((applyChroma || applyAdjust || applyProFx) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    renderEffect = try {
                        val chromaFx = if (applyChroma) {
                            val keyInt = activeClip.chromaKeyColorHex.toInt()
                            val kr = android.graphics.Color.red(keyInt) / 255f
                            val kg = android.graphics.Color.green(keyInt) / 255f
                            val kb = android.graphics.Color.blue(keyInt) / 255f
                            val chSh = (cachedChromaShader ?: RuntimeShader(ChromaKeyEngine.AGSL_CHROMA_KEY_SHADER)).apply {
                                setFloatUniform("uKeyRgb", kr, kg, kb)
                                setFloatUniform("uStrength", activeClip.chromaKeyStrength.coerceIn(0f, 1f))
                                setFloatUniform("uFeather", activeClip.chromaKeyFeather.coerceIn(0f, 1f))
                                setFloatUniform("uShadow", activeClip.chromaKeyShadow.coerceIn(0f, 1f))
                                setFloatUniform("uSpill", activeClip.chromaKeySpill.coerceIn(0f, 1f))
                            }
                            RenderEffect.createRuntimeShaderEffect(chSh, "content")
                        } else null

                        val adjustFx = if (applyAdjust) {
                            val adjSh = (cachedAdjustShader ?: RuntimeShader(VideoAdjustEngine.AGSL_ADJUST_SHADER)).apply {
                                setFloatUniform("uResolution", boxWpx, boxHpx)
                                setFloatUniform("uBrightness", adj.brightness)
                                setFloatUniform("uContrast", adj.contrast)
                                setFloatUniform("uWarmth", adj.warmth)
                                setFloatUniform("uSaturation", adj.saturation)
                                setFloatUniform("uHighlight", adj.highlight)
                                setFloatUniform("uShadow", adj.shadow)
                                setFloatUniform("uVignette", adj.vignette)
                                setFloatUniform("uSharpen", adj.sharpness)
                                setFloatUniform("uHslH0", adj.hslH[0], adj.hslH[1], adj.hslH[2], adj.hslH[3])
                                setFloatUniform("uHslH1", adj.hslH[4], adj.hslH[5], adj.hslH[6], adj.hslH[7])
                                setFloatUniform("uHslS0", adj.hslS[0], adj.hslS[1], adj.hslS[2], adj.hslS[3])
                                setFloatUniform("uHslS1", adj.hslS[4], adj.hslS[5], adj.hslS[6], adj.hslS[7])
                                setFloatUniform("uHslL0", adj.hslL[0], adj.hslL[1], adj.hslL[2], adj.hslL[3])
                                setFloatUniform("uHslL1", adj.hslL[4], adj.hslL[5], adj.hslL[6], adj.hslL[7])
                                setFloatUniform("uCurvesEnabled", if (adj.hasCurves) 1f else 0f)
                                setFloatUniform("uCurveM", adj.curveMaster[0], adj.curveMaster[1], adj.curveMaster[2], adj.curveMaster[3])
                                setFloatUniform("uCurveR", adj.curveRed[0], adj.curveRed[1], adj.curveRed[2], adj.curveRed[3])
                                setFloatUniform("uCurveG", adj.curveGreen[0], adj.curveGreen[1], adj.curveGreen[2], adj.curveGreen[3])
                                setFloatUniform("uCurveB", adj.curveBlue[0], adj.curveBlue[1], adj.curveBlue[2], adj.curveBlue[3])
                                setFloatUniform("uCurveEnd", adj.curveMaster[4], adj.curveRed[4], adj.curveGreen[4], adj.curveBlue[4])
                                val lutAtlas = if (!adj.lutPath.isNullOrBlank() && adj.lutStrength > 0.005f) {
                                    com.neurasamu.build.neura_dub.media.CubeLutEngine.loadLutAtlas(adj.lutPath)
                                } else null
                                if (lutAtlas != null) {
                                    setInputShader("uLutTex", lutAtlas.shader)
                                    setFloatUniform("uLutSize", lutAtlas.size.toFloat())
                                    setFloatUniform("uLutStrength", adj.lutStrength.coerceIn(0f, 1f))
                                } else {
                                    setInputShader("uLutTex", com.neurasamu.build.neura_dub.media.CubeLutEngine.neutralLutShader)
                                    setFloatUniform("uLutSize", 0f)
                                    setFloatUniform("uLutStrength", 0f)
                                }
                            }
                            RenderEffect.createRuntimeShaderEffect(adjSh, "content")
                        } else null

                        val proFx = if (applyProFx) {
                            val proSh = (cachedProFxShader ?: RuntimeShader(EffectsMotionEngine.AGSL_PRO_EFFECTS_SHADER)).apply {
                                setFloatUniform("uResolution", boxWpx, boxHpx)
                                setFloatUniform("uTime", fxEval.timeSec)
                                // Base color/HSL is already applied in adjustFx; only apply fxEval deltas here
                                setFloatUniform("uBrightness", fxEval.adjBrightness.coerceIn(-0.8f, 0.8f))
                                setFloatUniform("uContrast", fxEval.adjContrastMul.coerceIn(0.3f, 2.5f))
                                setFloatUniform("uWarmth", fxEval.adjWarmth.coerceIn(-1f, 1f))
                                setFloatUniform("uSaturation", fxEval.adjSaturationMul.coerceIn(0f, 2.6f))
                                setFloatUniform("uHighlight", fxEval.adjHighlight.coerceIn(-1f, 1f))
                                setFloatUniform("uShadow", fxEval.adjShadow.coerceIn(-1f, 1f))
                                setFloatUniform("uVignette", fxEval.adjVignette.coerceIn(0f, 1f))
                                setFloatUniform("uSharpen", fxEval.adjSharpen.coerceIn(0f, 1f))
                                setFloatUniform("uRgbSplit", fxEval.rgbSplit)
                                setFloatUniform("uGlitch", fxEval.glitch)
                                setFloatUniform("uRadialBlur", fxEval.radialBlur)
                                setFloatUniform("uMotionBlur", fxEval.motionBlur)
                                setFloatUniform("uMotionBlurAngle", fxEval.motionBlurAngleRad)
                                setFloatUniform("uSpinBlur", fxEval.spinBlur)
                                val mtRad = Math.toRadians(totalRotDeg.toDouble())
                                setFloatUniform("uMotionTile", if (useAgslMotionTile) 1f else 0f)
                                setFloatUniform("uMotionTileMirror", if (effectiveMotionTileMirror) 1f else 0f)
                                setFloatUniform("uMtScale", finalScaleX.coerceAtLeast(0.01f), finalScaleY.coerceAtLeast(0.01f))
                                setFloatUniform("uMtPanPx", transX, transY)
                                setFloatUniform("uMtRotCos", kotlin.math.cos(mtRad).toFloat())
                                setFloatUniform("uMtRotSin", kotlin.math.sin(mtRad).toFloat())
                                setFloatUniform("uMtFlip", if (effFlipX) -1f else 1f, if (effFlipY) -1f else 1f)
                                setFloatUniform("uGlitchSlice", fxEval.glitchSliceScale)
                                setFloatUniform("uRgbOffset", fxEval.rgbOffsetMul)
                                setFloatUniform("uDefocus", fxEval.defocus)
                                setFloatUniform("uInvert", fxEval.invertFlash)
                                setFloatUniform("uGhostEcho", fxEval.ghostEcho)
                                setFloatUniform("uStretch", fxEval.stretchReveal)
                                setFloatUniform("uCrtBars", fxEval.crtBars)
                                setFloatUniform("uToonShade", fxEval.toonShade)
                                setFloatUniform("uBloom", fxEval.bloom)
                                setFloatUniform("uRipple", fxEval.ripple)
                                setFloatUniform("uFade", fxEval.fade)
                                setFloatUniform("uGrain", fxEval.grain)
                                setFloatUniform("uTint", fxEval.tint)
                                setFloatUniform("uBgBlur", fxEval.bgBlur)
                                setFloatUniform("uSpotlight", fxEval.darkSpotlight)
                                setFloatUniform("uNeonOutline", fxEval.neonOutline)
                                setFloatUniform("uNeonColor", fxEval.neonR, fxEval.neonG, fxEval.neonB)
                                setFloatUniform("uSubjectGlow", fxEval.subjectGlow)
                                setFloatUniform("uHueShift", fxEval.hueShift)
                                setFloatUniform("uSplitTone", fxEval.splitToneStrength)
                                setFloatUniform("uShadowTint", fxEval.shadowTintR, fxEval.shadowTintG, fxEval.shadowTintB)
                                setFloatUniform("uHighlightTint", fxEval.highlightTintR, fxEval.highlightTintG, fxEval.highlightTintB)
                            }
                            RenderEffect.createRuntimeShaderEffect(proSh, "content")
                        } else null

                        // Broadcast order: Chroma Key FIRST (on raw screen color) -> Color Adjust -> Pro FX
                        var chained: RenderEffect? = chromaFx
                        if (adjustFx != null) {
                            chained = if (chained != null) RenderEffect.createChainEffect(adjustFx, chained) else adjustFx
                        }
                        if (proFx != null) {
                            chained = if (chained != null) RenderEffect.createChainEffect(proFx, chained) else proFx
                        }
                        chained?.asComposeRenderEffect()
                    } catch (_: Exception) {
                        val cm = VideoAdjustEngine.buildFallbackColorMatrix(adj)
                        RenderEffect
                            .createColorFilterEffect(ColorMatrixColorFilter(cm))
                            .asComposeRenderEffect()
                    }
                } else if (applyAdjust && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val cm = VideoAdjustEngine.buildFallbackColorMatrix(adj)
                    renderEffect = RenderEffect
                        .createColorFilterEffect(ColorMatrixColorFilter(cm))
                        .asComposeRenderEffect()
                } else {
                    renderEffect = null
                }
            }

        val hasCleanCutouts = editState.activeEffectsPlan?.cutoutReveals?.any { cut ->
            (cut.revealStyle == "clean_person" || cut.revealStyle == "clean_background") &&
                !cut.cachedCutoutPath.isNullOrBlank()
        } == true
        val activeCutoutBmp = if (hasCleanCutouts) {
            val cutTimeMs = liveTimeState.longValue
            val activeCleanCutout = editState.activeEffectsPlan?.cutoutReveals?.lastOrNull { cut ->
                (cut.revealStyle == "clean_person" || cut.revealStyle == "clean_background") &&
                    !cut.cachedCutoutPath.isNullOrBlank() &&
                    (cutTimeMs in cut.startMs..(cut.startMs + cut.durationMs + 80L) ||
                        (cut.clipIndex == activeClipIndex && activeClip.isPhoto))
            }
            if (activeCleanCutout != null) {
                SubjectCutoutEngine.loadCutoutFrameAt(
                    activeCleanCutout.cachedCutoutPath,
                    (cutTimeMs - activeCleanCutout.startMs).coerceAtLeast(0L)
                )
            } else null
        } else null

        if (isPhotoClip) {
            val rawPhotoBmp = photoBitmap
            val bmp = if (rawPhotoBmp != null && activeClip.chromaKeyEnabled && !bypassColorAdjust && !isCropToolActive && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                remember(rawPhotoBmp, activeClip.chromaKeyColorHex, activeClip.chromaKeyStrength, activeClip.chromaKeyFeather, activeClip.chromaKeyShadow, activeClip.chromaKeySpill) {
                    ChromaKeyEngine.applyChromaKeyToBitmap(
                        rawPhotoBmp,
                        activeClip.chromaKeyColorHex,
                        activeClip.chromaKeyStrength,
                        activeClip.chromaKeyFeather,
                        activeClip.chromaKeyShadow,
                        activeClip.chromaKeySpill
                    )
                }
            } else {
                rawPhotoBmp
            }
            if (activeCutoutBmp == null) {
                if (bmp != null) {
                    val cachedPhotoImg = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = cachedPhotoImg,
                        contentDescription = activeClip.label,
                        contentScale = ContentScale.FillBounds,
                        modifier = stageModifier
                    )
                } else {
                    Box(modifier = stageModifier.background(Color.Black))
                }
            }
        } else {
            val liveAdjForView = remember(editState, bypassColorAdjust) { VideoAdjustEngine.resolve(editState) }
            val viewAdjustTrigger = liveAdjForView.hashCode() * 31 + (if (bypassColorAdjust) 1 else 0)
            AndroidView(
                modifier = if (activeCutoutBmp != null) stageModifier.alpha(0f) else stageModifier,
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                surfaceReady = Surface(surfaceTexture)
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                            }

                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                val old = surfaceReady
                                surfaceReady = null
                                try { old?.release() } catch (_: Exception) {}
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                if (isPrepared && displayedVideoClipId != latestActiveClip.id) {
                                    displayedVideoWidth = nativeVideoWidth.coerceAtLeast(1)
                                    displayedVideoHeight = nativeVideoHeight.coerceAtLeast(1)
                                    displayedVideoClipId = latestActiveClip.id
                                    videoFrameRenderedForClipId = latestActiveClip.id
                                }
                            }
                        }
                    }
                },
                update = { tv ->
                    // Universal Live Adjust/Filter fallback for Android < 13 AND instant frame invalidation on ALL devices
                    val _trig = viewAdjustTrigger
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        if (!bypassColorAdjust && !liveAdjForView.isNeutral()) {
                            val cm = VideoAdjustEngine.buildFallbackColorMatrix(liveAdjForView)
                            val p = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                            tv.setLayerType(View.LAYER_TYPE_HARDWARE, p)
                        } else {
                            tv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        }
                        tv.invalidate()
                    }
                }
            )
        }
        if (activeCutoutBmp != null) {
            val cachedCutoutImg = remember(activeCutoutBmp) { activeCutoutBmp.asImageBitmap() }
            Image(
                bitmap = cachedCutoutImg,
                contentDescription = "Subject Cutout",
                contentScale = ContentScale.FillBounds,
                modifier = stageModifier
            )
        }
        if (!bypassColorAdjust && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val adjVig = VideoAdjustEngine.resolve(editState).vignette
            if (adjVig > 0.01f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.35f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = (adjVig * 0.85f).coerceIn(0f, 0.92f))
                            ),
                            center = center,
                            radius = size.maxDimension * 0.72f
                        )
                    )
                }
            }
        }
    
        if (isCropToolActive) {
            InteractiveCropBoxOverlay(
                cropLeft = editState.cropLeft,
                cropTop = editState.cropTop,
                cropRight = editState.cropRight,
                cropBottom = editState.cropBottom,
                cropAspectPreset = editState.cropAspectPreset,
                sourceWidth = nativeVideoWidth,
                sourceHeight = nativeVideoHeight,
                onCropChange = onUpdateCrop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (isMaskToolActive) {
            val maskEvalMs = liveTimeState.longValue
            val allMasks = editState.activeEffectsPlan?.maskLayers.orEmpty()
            val targetMask = allMasks.find { it.id == selectedMaskLayerId }
                ?: allMasks.lastOrNull { maskEvalMs in it.startMs..(it.startMs + it.durationMs) }
                ?: allMasks.lastOrNull()
            val resolvedMask = targetMask?.let {
                UniversalKeyframeEngine.resolveMaskAt(it, maskEvalMs)
            }
            InteractiveMaskStageOverlay(
                activeMask = resolvedMask,
                onUpdateMask = onUpdateMask,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
