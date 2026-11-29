package com.neurasamu.build.neura_dub.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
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
import com.neurasamu.build.neura_dub.audio.StudioDspEngine
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.math.abs

@Stable
class VideoPlaybackController {
    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var prepared: Boolean = false

    @Volatile
    private var activeClipStartGlobalMs: Long = 0L

    @Volatile
    private var activeClipTrimStartMs: Int = 0

    @Volatile
    private var activeClipTrimEndMs: Int = Int.MAX_VALUE

    @Volatile
    private var seekInFlight: Boolean = false

    @Volatile
    private var pendingSeekLocalMs: Int = -1

    fun attach(
        mp: MediaPlayer,
        isReady: Boolean,
        clipStartGlobalMs: Long,
        trimStartMs: Int,
        trimEndMs: Int
    ) {
        activePlayer = mp
        prepared = isReady
        activeClipStartGlobalMs = clipStartGlobalMs
        activeClipTrimStartMs = trimStartMs
        activeClipTrimEndMs = trimEndMs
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

    fun updateClipWindow(clipStartGlobalMs: Long, trimStartMs: Int, trimEndMs: Int) {
        activeClipStartGlobalMs = clipStartGlobalMs
        activeClipTrimStartMs = trimStartMs
        activeClipTrimEndMs = trimEndMs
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
        listOf(VideoClipItem("default", null, "Clip", 10_000L))
    }
    var accMs = 0L
    for (idx in safeClips.indices) {
        val c = safeClips[idx]
        val effDur = c.visibleDurationMs()
        if (globalTimeMs < accMs + effDur || idx == safeClips.lastIndex) {
            val offsetInClip = (globalTimeMs - accMs).coerceIn(0L, effDur)
            val localMs = ((c.trimStartRatio * c.durationMs).toLong() + offsetInClip)
                .toInt()
                .coerceAtLeast(0)
            return Triple(idx, c, localMs)
        }
        accMs += effDur
    }
    val last = safeClips.last()
    return Triple(safeClips.lastIndex, last, 0)
}

private fun applyPlayerGainAndBoost(
    mp: MediaPlayer,
    enhancer: LoudnessEnhancer?,
    effectiveGain: Float
) {
    val safeGain = effectiveGain.coerceIn(0f, 2.0f)
    val baseVol = safeGain.coerceIn(0f, 1.0f)
    try {
        mp.setVolume(baseVol, baseVol)
    } catch (_: Exception) {
    }
    if (enhancer != null) {
        try {
            if (safeGain > 1.02f) {
                val boostMb = ((safeGain - 1.0f) * 1400f).toInt().coerceIn(0, 1400)
                enhancer.setTargetGain(boostMb)
                enhancer.enabled = true
            } else {
                enhancer.enabled = false
            }
        } catch (_: Exception) {
        }
    }
}

@Composable
fun StudioVideoSurfacePlayer(
    clips: List<VideoClipItem>,
    activeClipIndex: Int,
    totalProjectDurationMs: Long,
    canvasAspectRatio: Float,
    editState: EditSnapshot,
    isPlaying: Boolean,
    playbackController: VideoPlaybackController,
    getCurrentGlobalTimeMs: () -> Long,
    onPlayerReadyChanged: (Boolean) -> Unit,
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
    val activeUri = activeClip.uriString

    var clipStartGlobalMs = 0L
    for (i in 0 until safeIndex) {
        clipStartGlobalMs += clips[i].visibleDurationMs()
    }
    val trimStartMs = (activeClip.trimStartRatio * activeClip.durationMs).toInt().coerceAtLeast(0)
    val trimEndMs = (activeClip.trimEndRatio * activeClip.durationMs).toInt().coerceAtLeast(trimStartMs + 100)

    var mediaPlayer by remember(activeUri) { mutableStateOf<MediaPlayer?>(null) }
    var loudnessEnhancer by remember(activeUri) { mutableStateOf<LoudnessEnhancer?>(null) }
    var isPrepared by remember(activeUri) { mutableStateOf(false) }
    var surfaceReady by remember { mutableStateOf<Surface?>(null) }
    var nativeVideoWidth by remember(activeUri) { mutableIntStateOf(activeClip.width.coerceAtLeast(1)) }
    var nativeVideoHeight by remember(activeUri) { mutableIntStateOf(activeClip.height.coerceAtLeast(1)) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestClips by rememberUpdatedState(clips)
    val latestSafeIndex by rememberUpdatedState(safeIndex)
    val latestClipStartMs by rememberUpdatedState(clipStartGlobalMs)
    val latestTrimStartMs by rememberUpdatedState(trimStartMs)
    val latestTrimEndMs by rememberUpdatedState(trimEndMs)
    val latestOnReady by rememberUpdatedState(onPlayerReadyChanged)
    val latestOnCompleted by rememberUpdatedState(onPlaybackCompleted)
    val latestOnAdvance by rememberUpdatedState(onAdvanceToClipIndex)
    val latestOnFrameTime by rememberUpdatedState(onFrameTimeUpdate)
    val latestOnError by rememberUpdatedState(onPlayerError)
    val latestOnMeta by rememberUpdatedState(onClipMetadataResolved)
    val latestOnTransform by rememberUpdatedState(onCanvasGestureTransform)

    LaunchedEffect(isPrepared, clipStartGlobalMs, trimStartMs, trimEndMs) {
        if (isPrepared) {
            playbackController.updateClipWindow(clipStartGlobalMs, trimStartMs, trimEndMs)
        }
    }

    DisposableEffect(activeUri, surfaceReady) {
        val surface = surfaceReady
        if (activeUri.isNullOrBlank() || surface == null || !surface.isValid) {
            onDispose { }
        } else {
            val mp = MediaPlayer()
            mediaPlayer = mp
            isPrepared = false
            latestOnReady(false)
            try {
                mp.setDataSource(context, Uri.parse(activeUri))
                mp.setSurface(surface)
                mp.setOnPreparedListener { preparedMp ->
                    val realDur = preparedMp.duration.coerceAtLeast(1000)
                    val vW = preparedMp.videoWidth.takeIf { it > 0 } ?: activeClip.width
                    val vH = preparedMp.videoHeight.takeIf { it > 0 } ?: activeClip.height
                    nativeVideoWidth = vW
                    nativeVideoHeight = vH
                    latestOnMeta(activeClip.id, realDur.toLong(), vW, vH)

                    val enh = try {
                        LoudnessEnhancer(preparedMp.audioSessionId)
                    } catch (_: Exception) {
                        null
                    }
                    loudnessEnhancer = enh

                    val effTrimStart = (activeClip.trimStartRatio * realDur).toInt().coerceAtLeast(0)
                    val effTrimEnd = (activeClip.trimEndRatio * realDur).toInt().coerceAtLeast(effTrimStart + 100)
                    playbackController.attach(
                        mp = preparedMp,
                        isReady = true,
                        clipStartGlobalMs = latestClipStartMs,
                        trimStartMs = effTrimStart,
                        trimEndMs = effTrimEnd
                    )

                    // Cold-Start Decoder Warm-Up: muted 100ms burst -> pause -> seek to start
                    // Eliminates first-play decode lag on mid-range Android devices!
                    try {
                        preparedMp.setVolume(0f, 0f)
                        preparedMp.start()
                    } catch (_: Exception) {
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        try {
                            if (!latestIsPlaying && preparedMp.isPlaying) {
                                preparedMp.pause()
                            }
                            val clipVol = if (activeClip.isMuted) 0f else activeClip.volume
                            val baseVol = clipVol * (1f - (latestEditState.vocalSuppression * 0.65f)).coerceIn(0.05f, 1f)
                            applyPlayerGainAndBoost(preparedMp, enh, baseVol)

                            val initialGlobalMs = getCurrentGlobalTimeMs()
                            val initialLocalMs = (effTrimStart + (initialGlobalMs - latestClipStartMs).toInt())
                                .coerceIn(effTrimStart, effTrimEnd)
                            playbackController.seekLocalMsCoalesced(initialLocalMs)
                            isPrepared = true
                            latestOnReady(true)
                            if (latestIsPlaying && !preparedMp.isPlaying) {
                                preparedMp.start()
                            }
                        } catch (_: Exception) {
                            isPrepared = true
                            latestOnReady(true)
                        }
                    }, 110L)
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
                latestOnError("Video access unavailable")
            }

            onDispose {
                isPrepared = false
                latestOnReady(false)
                playbackController.detach(mp)
                try {
                    loudnessEnhancer?.release()
                } catch (_: Exception) {
                }
                loudnessEnhancer = null
                try {
                    mp.stop()
                } catch (_: Exception) {
                }
                try {
                    mp.release()
                } catch (_: Exception) {
                }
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
            if (isPlaying) {
                val curLocal = mp.currentPosition
                if (curLocal >= latestTrimEndMs - 40 || curLocal < latestTrimStartMs) {
                    mp.seekTo(latestTrimStartMs)
                }
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(
        editState.playbackSpeed,
        editState.vocalSuppression,
        activeClip.volume,
        activeClip.isMuted,
        isPrepared,
        mediaPlayer
    ) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            val params = mp.playbackParams
            params.speed = editState.playbackSpeed.coerceIn(0.25f, 4.0f)
            mp.playbackParams = params
            if (!latestIsPlaying && mp.isPlaying) {
                mp.pause()
            }
        } catch (_: Exception) {
        }
        val clipVol = if (activeClip.isMuted) 0f else activeClip.volume
        val baseVol = clipVol * (1f - (editState.vocalSuppression * 0.65f)).coerceIn(0.05f, 1f)
        applyPlayerGainAndBoost(mp, loudnessEnhancer, baseVol)
    }

    // 60fps/120fps Display-Synced Frame Loop (Choreographer withFrameNanos, zero seek during play)
    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        if (!isPlaying || !isPrepared) return@LaunchedEffect
        val mp = mediaPlayer ?: return@LaunchedEffect
        var lastDuckCheckMs = 0L

        while (isActive && latestIsPlaying && isPrepared) {
            withFrameNanos { frameTimeNanos ->
                try {
                    val localPos = mp.currentPosition.coerceAtLeast(0)
                    if (localPos >= latestTrimEndMs - 25) {
                        if (latestSafeIndex < latestClips.lastIndex) {
                            latestOnAdvance(latestSafeIndex + 1)
                        } else {
                            mp.pause()
                            latestOnFrameTime(latestClipStartMs + (latestTrimEndMs - latestTrimStartMs).coerceAtLeast(0))
                            latestOnCompleted()
                        }
                    } else {
                        val elapsedInTrim = (localPos - latestTrimStartMs).coerceAtLeast(0)
                        val globalPosMs = latestClipStartMs + elapsedInTrim
                        latestOnFrameTime(globalPosMs)

                        val nowMs = frameTimeNanos / 1_000_000L
                        if (nowMs - lastDuckCheckMs >= 60L) {
                            lastDuckCheckMs = nowMs
                            val activeSpeech = latestEditState.audioClips.any { ac ->
                                !ac.isMuted && globalPosMs in ac.startMs..(ac.startMs + ac.effectiveDurationMs())
                            }
                            val clipVol = if (activeClip.isMuted) 0f else activeClip.volume
                            val baseSuppression = (latestEditState.vocalSuppression * 0.65f).coerceIn(0f, 0.90f)
                            val dynamicDuck = if (activeSpeech) latestEditState.autoDucking * 0.72f else 0f
                            val effGain = clipVol * (1f - baseSuppression) * (1f - dynamicDuck)
                            applyPlayerGainAndBoost(mp, loudnessEnhancer, effGain)
                        }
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

        val videoRatio = (nativeVideoWidth.toFloat() / nativeVideoHeight.toFloat()).coerceIn(0.25f, 4.0f)
        val safeCanvasRatio = canvasAspectRatio.coerceIn(0.25f, 4.0f)

        val fillScaleX = if (videoRatio > safeCanvasRatio) (videoRatio / safeCanvasRatio) else 1.0f
        val fillScaleY = if (videoRatio < safeCanvasRatio) (safeCanvasRatio / videoRatio) else 1.0f
        val userZoom = editState.canvasZoom.coerceIn(0.25f, 4.0f)

        val finalScaleX = fillScaleX * userZoom
        val finalScaleY = fillScaleY * userZoom
        val transX = editState.canvasPanX.coerceIn(-1.5f, 1.5f) * boxWpx
        val transY = editState.canvasPanY.coerceIn(-1.5f, 1.5f) * boxHpx

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxWpx, boxHpx) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val nextZoom = (latestEditState.canvasZoom * zoomChange).coerceIn(0.25f, 4.0f)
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
                            try {
                                old?.release()
                            } catch (_: Exception) {
                            }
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

@Composable
fun StudioAudioTrackPlayer(
    mediaUri: String,
    baseVolume: Float,
    isBaseMuted: Boolean,
    editState: EditSnapshot,
    isPlaying: Boolean,
    seekTrigger: Int,
    getCurrentGlobalTimeMs: () -> Long,
    onDurationResolved: (Long) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onPlayerError: (String) -> Unit
) {
    val context = LocalContext.current
    var mediaPlayer by remember(mediaUri) { mutableStateOf<MediaPlayer?>(null) }
    var loudnessEnhancer by remember(mediaUri) { mutableStateOf<LoudnessEnhancer?>(null) }
    var isPrepared by remember(mediaUri) { mutableStateOf(false) }
    var durationMs by remember(mediaUri) { mutableIntStateOf(0) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestOnFrameTime by rememberUpdatedState(onFrameTimeUpdate)
    val latestOnCompleted by rememberUpdatedState(onPlaybackCompleted)
    val latestOnError by rememberUpdatedState(onPlayerError)
    val latestOnDuration by rememberUpdatedState(onDurationResolved)

    DisposableEffect(mediaUri) {
        val mp = MediaPlayer()
        mediaPlayer = mp
        try {
            mp.setDataSource(context, Uri.parse(mediaUri))
            mp.setOnPreparedListener { preparedMp ->
                durationMs = preparedMp.duration.coerceAtLeast(1000)
                latestOnDuration(durationMs.toLong())
                val enh = try {
                    LoudnessEnhancer(preparedMp.audioSessionId)
                } catch (_: Exception) {
                    null
                }
                loudnessEnhancer = enh
                isPrepared = true
                applyPlayerGainAndBoost(preparedMp, enh, if (isBaseMuted) 0f else baseVolume)
                val initialMs = getCurrentGlobalTimeMs().toInt().coerceIn(0, durationMs)
                preparedMp.seekTo(initialMs)
                if (latestIsPlaying) {
                    preparedMp.start()
                }
            }
            mp.setOnCompletionListener {
                latestOnCompleted()
            }
            mp.setOnErrorListener { _, _, _ ->
                isPrepared = false
                latestOnError("Audio file could not be opened — using booth timer")
                true
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            isPrepared = false
            latestOnError("Audio URI unavailable — using booth timer")
        }

        onDispose {
            isPrepared = false
            try {
                loudnessEnhancer?.release()
            } catch (_: Exception) {
            }
            loudnessEnhancer = null
            try {
                mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
        }
    }

    LaunchedEffect(baseVolume, isBaseMuted, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        applyPlayerGainAndBoost(mp, loudnessEnhancer, if (isBaseMuted) 0f else baseVolume)
    }

    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            if (isPlaying) {
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(seekTrigger, isPrepared, mediaPlayer) {
        if (seekTrigger == 0) return@LaunchedEffect
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared || durationMs <= 0) return@LaunchedEffect
        try {
            val targetMs = getCurrentGlobalTimeMs().toInt().coerceIn(0, durationMs)
            mp.seekTo(targetMs)
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(editState.playbackSpeed, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            val params = mp.playbackParams
            params.speed = editState.playbackSpeed.coerceIn(0.25f, 4.0f)
            mp.playbackParams = params
            if (!latestIsPlaying && mp.isPlaying) {
                mp.pause()
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        if (!isPlaying || !isPrepared) return@LaunchedEffect
        val mp = mediaPlayer ?: return@LaunchedEffect
        while (isActive && latestIsPlaying && isPrepared) {
            withFrameNanos {
                try {
                    if (durationMs > 0) {
                        val pos = mp.currentPosition.coerceAtLeast(0).toLong()
                        latestOnFrameTime(pos)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }
}

@Composable
fun StudioStackedAudioClipPlayer(
    clip: AudioClipItem,
    baseEditState: EditSnapshot,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    seekTrigger: Int,
    getCurrentGlobalTimeMs: () -> Long
) {
    val context = LocalContext.current
    var resolvedFilePath by remember { mutableStateOf<String?>(null) }
    var clipPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var loudnessEnhancer by remember { mutableStateOf<LoudnessEnhancer?>(null) }
    var isPrepared by remember { mutableStateOf(false) }

    val latestIsPlaying by rememberUpdatedState(isPlaying && !isRecordingDub)
    val latestClip by rememberUpdatedState(clip)

    LaunchedEffect(
        clip.id,
        clip.sourcePathOrUri,
        clip.isUri,
        clip.enhanceEngineEnabled,
        clip.noiseGate,
        clip.deReverb,
        clip.eqBass,
        clip.eqPresence,
        clip.compressorDrive,
        clip.pitchSemitones
    ) {
        if (clip.isUri) {
            resolvedFilePath = clip.sourcePathOrUri
        } else {
            val clipSnapshot = baseEditState.copy(
                enhanceEngineEnabled = clip.enhanceEngineEnabled,
                noiseGate = clip.noiseGate,
                deReverb = clip.deReverb,
                eqBass = clip.eqBass,
                eqPresence = clip.eqPresence,
                eqAir = clip.eqPresence,
                compressorDrive = clip.compressorDrive,
                pitchSemitones = clip.pitchSemitones
            )
            val file = withContext(Dispatchers.IO) {
                StudioDspEngine.renderProcessedWav(context, clip.sourcePathOrUri, clipSnapshot)
            }
            resolvedFilePath = file?.absolutePath ?: clip.sourcePathOrUri
        }
    }

    val activeSource = resolvedFilePath ?: return

    DisposableEffect(activeSource, clip.isUri) {
        val mp = MediaPlayer()
        clipPlayer = mp
        isPrepared = false
        try {
            if (clip.isUri) {
                mp.setDataSource(context, Uri.parse(activeSource))
            } else {
                val f = File(activeSource)
                if (!f.exists() || f.length() <= 44L) {
                    throw IllegalStateException("Empty WAV")
                }
                FileInputStream(f).use { fis ->
                    mp.setDataSource(fis.fd)
                }
            }
            mp.setOnPreparedListener { preparedMp ->
                val enh = try {
                    LoudnessEnhancer(preparedMp.audioSessionId)
                } catch (_: Exception) {
                    null
                }
                loudnessEnhancer = enh
                isPrepared = true
                val effVol = if (latestClip.isMuted) 0f else latestClip.volume
                applyPlayerGainAndBoost(preparedMp, enh, effVol)

                val trimStartOffsetMs = (latestClip.trimStartRatio * latestClip.durationMs).toInt()
                val globalMs = getCurrentGlobalTimeMs()
                val localMs = trimStartOffsetMs + (globalMs - latestClip.startMs).toInt()
                if (localMs in trimStartOffsetMs until preparedMp.duration) {
                    preparedMp.seekTo(localMs)
                    if (latestIsPlaying) {
                        preparedMp.start()
                    }
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                isPrepared = false
                true
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            isPrepared = false
        }

        onDispose {
            isPrepared = false
            try {
                loudnessEnhancer?.release()
            } catch (_: Exception) {
            }
            loudnessEnhancer = null
            try {
                mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
            clipPlayer = null
        }
    }

    LaunchedEffect(clip.volume, clip.isMuted, isPrepared, clipPlayer) {
        val mp = clipPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        val effVol = if (clip.isMuted) 0f else clip.volume
        applyPlayerGainAndBoost(mp, loudnessEnhancer, effVol)
    }

    LaunchedEffect(isPlaying, isRecordingDub, isPrepared, clipPlayer) {
        val mp = clipPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (!isPlaying || isRecordingDub) {
            try {
                if (mp.isPlaying) mp.pause()
            } catch (_: Exception) {
            }
            return@LaunchedEffect
        }

        while (isActive && latestIsPlaying && isPrepared) {
            try {
                val globalMs = getCurrentGlobalTimeMs()
                val effDurMs = latestClip.effectiveDurationMs()
                val offsetInClip = (globalMs - latestClip.startMs).toInt()
                if (offsetInClip in 0 until effDurMs.toInt()) {
                    val trimStartOffsetMs = (latestClip.trimStartRatio * latestClip.durationMs).toInt()
                    val localMs = (trimStartOffsetMs + offsetInClip).coerceIn(0, mp.duration)
                    if (!mp.isPlaying) {
                        mp.seekTo(localMs)
                        mp.start()
                    } else if (abs(mp.currentPosition - localMs) > 320) {
                        mp.seekTo(localMs)
                    }
                } else if (mp.isPlaying) {
                    mp.pause()
                }
            } catch (_: Exception) {
            }
            delay(50L)
        }
    }

    LaunchedEffect(seekTrigger, isPrepared, clipPlayer) {
        if (seekTrigger == 0) return@LaunchedEffect
        val mp = clipPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            val globalMs = getCurrentGlobalTimeMs()
            val effDurMs = clip.effectiveDurationMs()
            val offsetInClip = (globalMs - clip.startMs).toInt()
            if (offsetInClip in 0 until effDurMs.toInt()) {
                val trimStartOffsetMs = (clip.trimStartRatio * clip.durationMs).toInt()
                val localMs = (trimStartOffsetMs + offsetInClip).coerceIn(0, mp.duration)
                mp.seekTo(localMs)
            } else if (mp.isPlaying) {
                mp.pause()
            }
        } catch (_: Exception) {
        }
    }
}
