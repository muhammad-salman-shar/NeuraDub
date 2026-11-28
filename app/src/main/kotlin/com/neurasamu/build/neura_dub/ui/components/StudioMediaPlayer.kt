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
import com.neurasamu.build.neura_dub.audio.StudioDspEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private fun extractSpeechEnvelope20Hz(wavPath: String?): FloatArray {
    if (wavPath.isNullOrBlank()) return FloatArray(0)
    val file = File(wavPath)
    if (!file.exists() || file.length() <= 44L) return FloatArray(0)
    return try {
        val bytes = file.readBytes()
        val sampleRate = ((bytes[24].toInt() and 0xFF) or
            ((bytes[25].toInt() and 0xFF) shl 8) or
            ((bytes[26].toInt() and 0xFF) shl 16) or
            ((bytes[27].toInt() and 0xFF) shl 24)).takeIf { it in 8000..96000 } ?: 44100
        val totalSamples = (bytes.size - 44) / 2
        val windowSamples = (sampleRate / 20).coerceAtLeast(1) // 50ms buckets (20Hz)
        val bucketCount = (totalSamples / windowSamples).coerceAtLeast(1)
        FloatArray(bucketCount) { b ->
            val start = b * windowSamples
            val end = ((b + 1) * windowSamples).coerceAtMost(totalSamples)
            var peak = 0f
            var s = start
            while (s < end) {
                val idx = 44 + s * 2
                val lo = bytes[idx].toInt() and 0xFF
                val hi = bytes[idx + 1].toInt()
                val v = abs(((hi shl 8) or lo).toShort().toFloat()) / 32768f
                if (v > peak) peak = v
                s += 4
            }
            ((peak - 0.02f) * 8f).coerceIn(0f, 1f)
        }
    } catch (_: Exception) {
        FloatArray(0)
    }
}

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
    var speechEnvelope by remember { mutableStateOf(FloatArray(0)) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestOnTick by rememberUpdatedState(onPlayheadTick)
    val latestOnCompleted by rememberUpdatedState(onPlaybackCompleted)
    val latestOnError by rememberUpdatedState(onPlayerError)
    val latestOnDuration by rememberUpdatedState(onDurationResolved)

    LaunchedEffect(editState.latestDubWavPath, editState.dubTakeCount) {
        speechEnvelope = withContext(Dispatchers.IO) {
            extractSpeechEnvelope20Hz(editState.latestDubWavPath)
        }
    }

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
            val baseVol = (1f - (editState.vocalSuppression * 0.65f)).coerceIn(0.05f, 1f)
            mp.setVolume(baseVol, baseVol)
        } catch (_: Exception) {
        }
    }

    // Drive smooth playhead & Smart Speech-Triggered Auto-Ducking during playback
    LaunchedEffect(isPlaying, isPrepared, mediaPlayer, speechEnvelope) {
        while (isActive && isPlaying && isPrepared) {
            val mp = mediaPlayer ?: break
            try {
                if (durationMs > 0) {
                    val pos = mp.currentPosition.coerceAtLeast(0)
                    val ratio = (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

                    // Dynamic BGM ducking when user's dubbed voice is active at current timestamp
                    val bucketIdx = pos / 50
                    val speechAct = if (bucketIdx in speechEnvelope.indices) speechEnvelope[bucketIdx] else 0f
                    val baseSuppression = (latestEditState.vocalSuppression * 0.65f).coerceIn(0f, 0.90f)
                    val dynamicDuck = speechAct * latestEditState.autoDucking * 0.85f
                    val vol = ((1f - baseSuppression) * (1f - dynamicDuck)).coerceIn(0.04f, 1f)
                    mp.setVolume(vol, vol)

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
                                        val vol = (1f - (latestEditState.vocalSuppression * 0.65f)).coerceIn(0.05f, 1f)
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
                            } catch (_: Exception) {
                                isPrepared = false
                                latestOnError("Gallery file access expired — using preview stage")
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surfaceTexture: SurfaceTexture,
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
    var speechEnvelope by remember { mutableStateOf(FloatArray(0)) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestEditState by rememberUpdatedState(editState)
    val latestOnTick by rememberUpdatedState(onPlayheadTick)
    val latestOnCompleted by rememberUpdatedState(onPlaybackCompleted)
    val latestOnError by rememberUpdatedState(onPlayerError)
    val latestOnDuration by rememberUpdatedState(onDurationResolved)

    LaunchedEffect(editState.latestDubWavPath, editState.dubTakeCount) {
        speechEnvelope = withContext(Dispatchers.IO) {
            extractSpeechEnvelope20Hz(editState.latestDubWavPath)
        }
    }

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

    LaunchedEffect(isPlaying, isPrepared, mediaPlayer, speechEnvelope) {
        while (isActive && isPlaying && isPrepared) {
            val mp = mediaPlayer ?: break
            try {
                if (durationMs > 0) {
                    val pos = mp.currentPosition.coerceAtLeast(0)
                    val ratio = (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

                    val bucketIdx = pos / 50
                    val speechAct = if (bucketIdx in speechEnvelope.indices) speechEnvelope[bucketIdx] else 0f
                    val baseSuppression = (latestEditState.vocalSuppression * 0.65f).coerceIn(0f, 0.90f)
                    val dynamicDuck = speechAct * latestEditState.autoDucking * 0.85f
                    val vol = ((1f - baseSuppression) * (1f - dynamicDuck)).coerceIn(0.04f, 1f)
                    mp.setVolume(vol, vol)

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

@Composable
fun StudioDubVoicePlayer(
    dubWavPath: String,
    editState: EditSnapshot,
    projectDurationMs: Long,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    playheadRatio: Float,
    seekTrigger: Int
) {
    val context = LocalContext.current
    var renderedFile by remember { mutableStateOf<File?>(null) }
    var dubPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember { mutableStateOf(false) }

    val latestIsPlaying by rememberUpdatedState(isPlaying && !isRecordingDub)
    val latestPlayheadRatio by rememberUpdatedState(playheadRatio)

    LaunchedEffect(
        dubWavPath,
        editState.enhanceEngineEnabled,
        editState.noiseGate,
        editState.deReverb,
        editState.eqBass,
        editState.eqPresence,
        editState.compressorDrive,
        editState.pitchSemitones
    ) {
        val file = withContext(Dispatchers.IO) {
            StudioDspEngine.renderProcessedWav(context, dubWavPath, editState)
        }
        renderedFile = file
    }

    val activePath = renderedFile?.absolutePath ?: dubWavPath

    DisposableEffect(activePath) {
        val f = File(activePath)
        if (!f.exists() || f.length() <= 44L) {
            onDispose { }
        } else {
            val mp = MediaPlayer()
            dubPlayer = mp
            try {
                mp.setDataSource(activePath)
                mp.setOnPreparedListener { preparedMp ->
                    isPrepared = true
                    val targetMs = (latestPlayheadRatio * projectDurationMs).toInt()
                    if (targetMs in 0 until preparedMp.duration) {
                        preparedMp.seekTo(targetMs)
                    }
                    if (latestIsPlaying && targetMs < preparedMp.duration) {
                        preparedMp.start()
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
                    mp.stop()
                } catch (_: Exception) {
                }
                try {
                    mp.release()
                } catch (_: Exception) {
                }
                dubPlayer = null
            }
        }
    }

    LaunchedEffect(isPlaying, isRecordingDub, isPrepared, dubPlayer) {
        val mp = dubPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            if (isPlaying && !isRecordingDub) {
                val targetMs = (latestPlayheadRatio * projectDurationMs).toInt()
                if (targetMs < mp.duration) {
                    if (abs(mp.currentPosition - targetMs) > 250) {
                        mp.seekTo(targetMs)
                    }
                    if (!mp.isPlaying) mp.start()
                }
            } else {
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(seekTrigger, isPrepared, dubPlayer) {
        if (seekTrigger == 0) return@LaunchedEffect
        val mp = dubPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        try {
            val targetMs = (playheadRatio * projectDurationMs).toInt()
            if (targetMs in 0 until mp.duration) {
                mp.seekTo(targetMs)
            } else if (mp.isPlaying) {
                mp.pause()
            }
        } catch (_: Exception) {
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
