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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.neurasamu.build.neura_dub.model.EditSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun StudioVideoSurfacePlayer(
    mediaUri: String,
    editState: EditSnapshot,
    isPlaying: Boolean,
    playheadRatio: Float,
    seekTrigger: Int,
    onDurationResolved: (Long) -> Unit,
    onPlayheadTick: (Float) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onPlayerError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mediaPlayer by remember(mediaUri) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(mediaUri) { mutableStateOf(false) }
    var durationMs by remember(mediaUri) { mutableIntStateOf(0) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestOnTick by rememberUpdatedState(onPlayheadTick)
    val latestOnCompleted by rememberUpdatedState(onPlaybackCompleted)
    val latestOnError by rememberUpdatedState(onPlayerError)
    val latestOnDuration by rememberUpdatedState(onDurationResolved)

    // Sync play / pause state
    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            if (isPlaying) {
                val startMs = (latestEditState.trimStartRatio * durationMs).toInt()
                val endMs = (latestEditState.trimEndRatio * durationMs).toInt()
                if (mp.currentPosition >= endMs - 80 || mp.currentPosition < startMs) {
                    seekCompat(mp, startMs)
                }
                if (!mp.isPlaying) {
                    mp.start()
                }
            } else {
                if (mp.isPlaying) {
                    mp.pause()
                }
            }
        } catch (_: Exception) {
        }
    }

    // Sync user scrubber seeks (including frame-accurate preview while paused)
    LaunchedEffect(seekTrigger, isPrepared, mediaPlayer) {
        if (seekTrigger == 0) return@LaunchedEffect
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared || durationMs <= 0) return@LaunchedEffect
        try {
            val targetMs = (playheadRatio.coerceIn(0f, 1f) * durationMs).toInt()
            seekCompat(mp, targetMs)
        } catch (_: Exception) {
        }
    }

    // Sync playback speed & original track audio ducking/suppression
    LaunchedEffect(
        editState.playbackSpeed,
        editState.vocalSuppression,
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
        try {
            val vol = (1f - (editState.vocalSuppression * 0.8f)).coerceIn(0.05f, 1f)
            mp.setVolume(vol, vol)
        } catch (_: Exception) {
        }
    }

    // Drive smooth playhead progress & enforce trim loop bounds
    LaunchedEffect(isPlaying, isPrepared, mediaPlayer) {
        while (isActive && isPlaying && isPrepared) {
            val mp = mediaPlayer ?: break
            try {
                if (durationMs > 0) {
                    val pos = mp.currentPosition.coerceAtLeast(0)
                    val ratio = (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    if (ratio >= latestEditState.trimEndRatio) {
                        val loopStartMs = (latestEditState.trimStartRatio * durationMs).toInt()
                        seekCompat(mp, loopStartMs)
                        latestOnTick(latestEditState.trimStartRatio)
                    } else {
                        latestOnTick(ratio)
                    }
                }
            } catch (_: Exception) {
            }
            delay(45L)
        }
    }

    // Build GPU ColorMatrix for Brightness, Contrast, and Saturation
    val gpuModifier = modifier.graphicsLayer {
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
    }

    Box(modifier = gpuModifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var activeSurface: Surface? = null

                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val surface = Surface(surfaceTexture)
                            activeSurface = surface
                            val mp = MediaPlayer()
                            mediaPlayer = mp
                            try {
                                mp.setDataSource(context, Uri.parse(mediaUri))
                                mp.setSurface(surface)
                                mp.setOnPreparedListener { preparedMp ->
                                    durationMs = preparedMp.duration.coerceAtLeast(1000)
                                    latestOnDuration(durationMs.toLong())
                                    isPrepared = true
                                    try {
                                        val vol = (1f - (latestEditState.vocalSuppression * 0.8f)).coerceIn(0.05f, 1f)
                                        preparedMp.setVolume(vol, vol)
                                        val initialMs = (playheadRatio * durationMs).toInt()
                                        seekCompat(preparedMp, initialMs)
                                        if (latestIsPlaying) {
                                            preparedMp.start()
                                        }
                                    } catch (_: Exception) {
                                    }
                                }
                                mp.setOnCompletionListener {
                                    latestOnCompleted()
                                }
                                mp.setOnErrorListener { _, _, _ ->
                                    isPrepared = false
                                    latestOnError("Video file could not be opened — using preview stage")
                                    true
                                }
                                mp.prepareAsync()
                            } catch (e: Exception) {
                                isPrepared = false
                                latestOnError("Gallery file access expired — using preview stage")
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surface: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            isPrepared = false
                            try {
                                mediaPlayer?.stop()
                            } catch (_: Exception) {
                            }
                            try {
                                mediaPlayer?.release()
                            } catch (_: Exception) {
                            }
                            mediaPlayer = null
                            try {
                                activeSurface?.release()
                            } catch (_: Exception) {
                            }
                            activeSurface = null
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
    editState: EditSnapshot,
    isPlaying: Boolean,
    playheadRatio: Float,
    seekTrigger: Int,
    onDurationResolved: (Long) -> Unit,
    onPlayheadTick: (Float) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onPlayerError: (String) -> Unit
) {
    val context = LocalContext.current
    var mediaPlayer by remember(mediaUri) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(mediaUri) { mutableStateOf(false) }
    var durationMs by remember(mediaUri) { mutableIntStateOf(0) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestOnTick by rememberUpdatedState(onPlayheadTick)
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
                isPrepared = true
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
            val targetMs = (playheadRatio.coerceIn(0f, 1f) * durationMs).toInt()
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
        while (isActive && isPlaying && isPrepared) {
            val mp = mediaPlayer ?: break
            try {
                if (durationMs > 0) {
                    val pos = mp.currentPosition.coerceAtLeast(0)
                    val ratio = (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    if (ratio >= latestEditState.trimEndRatio) {
                        val startMs = (latestEditState.trimStartRatio * durationMs).toInt()
                        mp.seekTo(startMs)
                        latestOnTick(latestEditState.trimStartRatio)
                    } else {
                        latestOnTick(ratio)
                    }
                }
            } catch (_: Exception) {
            }
            delay(45L)
        }
    }
}

private fun seekCompat(mp: MediaPlayer, targetMs: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        mp.seekTo(targetMs.toLong(), MediaPlayer.SEEK_CLOSEST)
    } else {
        mp.seekTo(targetMs)
    }
}
