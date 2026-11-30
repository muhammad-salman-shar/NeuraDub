package com.neurasamu.build.neura_dub.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import kotlinx.coroutines.isActive
import java.io.File
import java.io.FileInputStream
import kotlin.math.abs

object SyncEngineConstants {
    const val WARMUP_DURATION_MS = 150L
    const val DRIFT_HARD_CORRECT_MS = 80L
    const val DRIFT_NUDGE_THRESHOLD_MS = 18L
    const val DRIFT_NUDGE_RATE_DELTA = 0.03f // +/- 3% playback rate nudge
}

@Stable
class VideoPlaybackController {
    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var prepared: Boolean = false

    @Volatile
    private var seekInFlight: Boolean = false

    @Volatile
    private var pendingSeekLocalMs: Int = -1

    @Volatile
    var totalSeekCount: Int = 0
        private set

    fun attach(mp: MediaPlayer, isReady: Boolean) {
        activePlayer = mp
        prepared = isReady
        if (isReady) {
            mp.setOnSeekCompleteListener { player ->
                val nextTarget = pendingSeekLocalMs
                if (nextTarget >= 0) {
                    pendingSeekLocalMs = -1
                    issueSeekInternal(player, nextTarget)
                } else {
                    seekInFlight = false
                }
            }
        }
    }

    fun detach(mp: MediaPlayer) {
        if (activePlayer === mp) {
            activePlayer = null
            prepared = false
            seekInFlight = false
            pendingSeekLocalMs = -1
        }
    }

    fun seekLocalMsCoalesced(targetLocalMs: Int) {
        val mp = activePlayer ?: return
        if (!prepared) return
        val safeTarget = targetLocalMs.coerceAtLeast(0)
        if (seekInFlight) {
            pendingSeekLocalMs = safeTarget
            return
        }
        seekInFlight = true
        pendingSeekLocalMs = -1
        issueSeekInternal(mp, safeTarget)
    }

    private fun issueSeekInternal(mp: MediaPlayer, targetMs: Int) {
        totalSeekCount++
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(targetMs.toLong(), MediaPlayer.SEEK_CLOSEST)
            } else {
                mp.seekTo(targetMs)
            }
        } catch (_: Exception) {
            seekInFlight = false
            pendingSeekLocalMs = -1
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
            val sourceOffset = (offsetInClip * c.speed.coerceIn(0.1f, 4.0f)).toLong()
            val localMs = ((c.trimStartRatio * c.durationMs).toLong() + sourceOffset)
                .toInt()
                .coerceAtLeast(0)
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
    val trimStartMs = (activeClip.trimStartRatio * activeClip.durationMs).toInt().coerceAtLeast(0)
    val trimEndMs = (activeClip.trimEndRatio * activeClip.durationMs).toInt().coerceAtLeast(trimStartMs + 100)
    val clipSpeed = (activeClip.speed * editState.playbackSpeed).coerceIn(0.1f, 4.0f)

    var mediaPlayer by remember(activeSource) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(activeSource) { mutableStateOf(false) }
    var surfaceReady by remember { mutableStateOf<Surface?>(null) }
    var nativeVideoWidth by remember(activeClip.id) { mutableIntStateOf(activeClip.width.coerceAtLeast(1)) }
    var nativeVideoHeight by remember(activeClip.id) { mutableIntStateOf(activeClip.height.coerceAtLeast(1)) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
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

    DisposableEffect(activeSource, surfaceReady) {
        val surface = surfaceReady
        if (activeSource.isNullOrBlank() || surface == null || !surface.isValid) {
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
                    val vW = preparedMp.videoWidth.takeIf { it > 0 } ?: activeClip.width
                    val vH = preparedMp.videoHeight.takeIf { it > 0 } ?: activeClip.height
                    nativeVideoWidth = vW
                    nativeVideoHeight = vH
                    latestOnMeta(activeClip.id, realDur.toLong(), vW, vH)

                    preparedMp.setVolume(0f, 0f)
                    playbackController.attach(preparedMp, isReady = true)

                    // 150ms muted hardware decoder warm-up -> pause -> seek to start
                    try {
                        preparedMp.start()
                    } catch (_: Exception) {
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        try {
                            if (!latestIsPlaying && preparedMp.isPlaying) {
                                preparedMp.pause()
                            }
                            preparedMp.setVolume(0f, 0f)
                            val initialGlobalMs = getCurrentGlobalTimeMs()
                            val effTrimStart = (activeClip.trimStartRatio * realDur).toInt().coerceAtLeast(0)
                            val effTrimEnd = (activeClip.trimEndRatio * realDur).toInt().coerceAtLeast(effTrimStart + 100)
                            val initialLocalMs = (effTrimStart + ((initialGlobalMs - latestClipStartMs) * latestClipSpeed).toInt())
                                .coerceIn(effTrimStart, effTrimEnd)
                            playbackController.seekLocalMsCoalesced(initialLocalMs)

                            val readyMs = (System.currentTimeMillis() - loadStartMs).coerceAtLeast(ttffMs)
                            isPrepared = true
                            latestOnReady(true)
                            latestOnPerf(ttffMs, readyMs, 0, playbackController.totalSeekCount, 16.6f, 0L)

                            if (latestIsPlaying && !preparedMp.isPlaying) {
                                preparedMp.start()
                            }
                        } catch (_: Exception) {
                            isPrepared = true
                            latestOnReady(true)
                        }
                    }, SyncEngineConstants.WARMUP_DURATION_MS)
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

    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            mp.setVolume(0f, 0f)
            if (isPlaying) {
                val globalMs = getCurrentGlobalTimeMs()
                val offsetInClipMs = (globalMs - latestClipStartMs).coerceAtLeast(0L)
                val targetLocalMs = (latestTrimStartMs + (offsetInClipMs * latestClipSpeed).toInt())
                    .coerceIn(latestTrimStartMs, latestTrimEndMs)

                kotlinx.coroutines.withTimeoutOrNull(140L) {
                    kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                        mp.setOnSeekCompleteListener {
                            mp.setOnSeekCompleteListener(null)
                            if (cont.isActive) cont.resume(Unit) {}
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            mp.seekTo(targetLocalMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                        } else {
                            mp.seekTo(targetLocalMs)
                        }
                    }
                }
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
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
        var lastRateApplied = latestClipSpeed

        while (isActive && latestIsPlaying && isPrepared) {
            withFrameNanos { nowNanos ->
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

                    // 1. Read authoritative Master Audio Clock
                    val audioClockGlobalMs = masterAudioEngine.currentClockTimeMs()
                    latestOnFrameTime(audioClockGlobalMs)

                    // 2. Compute expected video local position from Master Audio Clock
                    val offsetInClipGlobalMs = (audioClockGlobalMs - latestClipStartMs).coerceAtLeast(0L)
                    val expectedLocalMs = (latestTrimStartMs + (offsetInClipGlobalMs * latestClipSpeed).toLong())
                        .toInt()
                        .coerceIn(latestTrimStartMs, latestTrimEndMs)

                    if (expectedLocalMs >= latestTrimEndMs - 25) {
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

                    // 3. Drift correction against Master Audio Clock
                    if (abs(driftMs) > SyncEngineConstants.DRIFT_HARD_CORRECT_MS && (nowMs - lastHardCorrectMs > 350L)) {
                        lastHardCorrectMs = nowMs
                        playbackController.seekLocalMsCoalesced(expectedLocalMs)
                    } else {
                        val targetRate = when {
                            driftMs > SyncEngineConstants.DRIFT_NUDGE_THRESHOLD_MS ->
                                (latestClipSpeed * (1f - SyncEngineConstants.DRIFT_NUDGE_RATE_DELTA)).coerceIn(0.1f, 4.0f)
                            driftMs < -SyncEngineConstants.DRIFT_NUDGE_THRESHOLD_MS ->
                                (latestClipSpeed * (1f + SyncEngineConstants.DRIFT_NUDGE_RATE_DELTA)).coerceIn(0.1f, 4.0f)
                            else -> latestClipSpeed
                        }
                        if (abs(targetRate - lastRateApplied) > 0.005f) {
                            lastRateApplied = targetRate
                            try {
                                val params = mp.playbackParams
                                params.speed = targetRate
                                mp.playbackParams = params
                            } catch (_: Exception) {
                            }
                        }
                    }

                    // 4. Report Telemetry to Dev Perf Overlay every 150ms
                    if (nowMs - lastPerfReportMs >= 150L || droppedDelta > 0) {
                        lastPerfReportMs = nowMs
                        latestOnPerf(null, null, droppedDelta, playbackController.totalSeekCount, emaRafMs, driftMs)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .background(Color.Black)
            .clipToBounds()
    ) {
        val boxWpx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxHpx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val videoRatio = (nativeVideoWidth.toFloat() / nativeVideoHeight.toFloat()).coerceIn(0.1f, 4.0f)
        val safeCanvasRatio = canvasAspectRatio.coerceIn(0.1f, 4.0f)

        val fillScaleX = if (videoRatio > safeCanvasRatio) (videoRatio / safeCanvasRatio) else 1.0f
        val fillScaleY = if (videoRatio < safeCanvasRatio) (safeCanvasRatio / videoRatio) else 1.0f
        val userZoom = editState.canvasZoom.coerceIn(0.1f, 4.0f)

        val finalScaleX = fillScaleX * userZoom
        val finalScaleY = fillScaleY * userZoom
        val transX = editState.canvasPanX.coerceIn(-1.5f, 1.5f) * boxWpx
        val transY = editState.canvasPanY.coerceIn(-1.5f, 1.5f) * boxHpx

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxWpx, boxHpx) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val nextZoom = (latestEditState.canvasZoom * zoomChange).coerceIn(0.1f, 4.0f)
                        val nextPanX = (latestEditState.canvasPanX + (pan.x / boxWpx)).coerceIn(-1.2f, 1.2f)
                        val nextPanY = (latestEditState.canvasPanY + (pan.y / boxHpx)).coerceIn(-1.2f, 1.2f)
                        latestOnTransform(nextZoom, nextPanX, nextPanY)
                    }
                }
                .graphicsLayer {
                    scaleX = finalScaleX * (if (editState.flipHorizontal) -1f else 1f)
                    scaleY = finalScaleY
                    translationX = transX
                    translationY = transY
                    rotationZ = editState.rotationDeg.toFloat()

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val cm = ColorMatrix()
                        cm.setSaturation(editState.saturation.coerceIn(0f, 2f))
                        val c = editState.contrast.coerceIn(0.5f, 1.8f)
                        val b = editState.brightness.coerceIn(-0.5f, 0.5f) * 255f
                        val translate = (-0.5f * c + 0.5f) * 255f + b
                        val scaleMatrix = ColorMatrix(
                            floatArrayOf(
                                c, 0f, 0f, 0f, translate,
                                0f, c, 0f, 0f, translate,
                                0f, 0f, c, 0f, translate,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                        cm.postConcat(scaleMatrix)
                        renderEffect = RenderEffect
                            .createColorFilterEffect(ColorMatrixColorFilter(cm))
                            .asComposeRenderEffect()
                    }
                },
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
                        }
                    }
                }
            }
        )
    }
}
