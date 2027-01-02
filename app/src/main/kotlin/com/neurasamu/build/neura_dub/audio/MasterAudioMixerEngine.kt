package com.neurasamu.build.neura_dub.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Single Source of Truth 48kHz Stereo Interactive Audio Engine & Master Clock.
 * - Video element is always muted; ALL audio (video original + music + dub records)
 *   flows through this single mixer using StudioDspEngine's Render-Once Cache.
 * - Video follows currentClockTimeMs() from this AudioTrack's hardware playback head.
 */
class MasterAudioMixerEngine(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = StudioDspEngine.MASTER_SAMPLE_RATE // 48000 Hz
        const val CHANNELS = StudioDspEngine.MASTER_CHANNELS       // 2 (Stereo)
        const val LOOKAHEAD_MS = 50L
        private const val CHUNK_FRAMES = 1024
    }

    private data class PreparedAudioSegment( 
        val clipId: String,
        val startFrame: Long,
        val pcm48kStereo: FloatArray,
        val volume: Float,
        val isMuted: Boolean,
        val isVideoOriginal: Boolean
    )

    private val isPlayingFlag = AtomicBoolean(false)
    private val isMasterDuckedForRecording = AtomicBoolean(false)
    @Volatile
    private var currentMasterDuckGain: Float = 1.0f
    private val segmentsRef = AtomicReference<List<PreparedAudioSegment>>(emptyList())
    private val liveGainMap = ConcurrentHashMap<String, Pair<Float, Boolean>>()
    private val snapshotRef = AtomicReference<EditSnapshot?>(null)
    private val autoFilterState = AudioAutomationProcessor.FilterState()

    /**
     * Single-owner lifecycle lease for Android AudioTrack.
     * Prevents IllegalStateException ("Unable to retrieve AudioTrack pointer for write()")
     * by ensuring stopInternal() only pauses/flushes while release() runs exclusively after
     * the Dispatchers.IO write coroutine has exited.
     */
    private class AudioTrackLease(val track: AudioTrack) {
        val stopRequested = AtomicBoolean(false)
        private val released = AtomicBoolean(false)

        fun isReleased(): Boolean = released.get()

        fun requestStopAndFlush() {
            stopRequested.set(true)
            if (released.get()) return
            try {
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                    }
                    track.flush()
                }
            } catch (_: Throwable) {
            }
        }

        fun releaseOnce() {
            if (!released.compareAndSet(false, true)) return
            try {
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                    }
                    track.flush()
                }
            } catch (_: Throwable) {
            }
            try {
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    private val activeLease = AtomicReference<AudioTrackLease?>(null)

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var renderJob: Job? = null

    @Volatile
    private var startOffsetFrame: Long = 0L

    @Volatile
    private var totalProjectFrames: Long = SAMPLE_RATE.toLong()

    @Volatile
    private var playbackBaseHeadFrames: Long = 0L

    @Volatile
    private var lastWrittenFrame: Long = 0L

    @Volatile
    private var playbackStartNano: Long = 0L

    fun setLiveClipGain(clipId: String, volume: Float, isMuted: Boolean) {
        liveGainMap[clipId] = Pair(volume.coerceIn(0f, 4f), isMuted)
    }

    fun setMasterDuckForRecording(ducked: Boolean) {
        isMasterDuckedForRecording.set(ducked)
    }

    /**
     * Pre-renders all active clip buffers via StudioDspEngine's Render-Once Cache
     * so preview and export use the exact same processed FloatArray buffers.
     */
    suspend fun rebuildCache(project: StudioProject): Unit = withContext(Dispatchers.IO) {
        val state = project.editState
        snapshotRef.set(state)

        val built = mutableListOf<PreparedAudioSegment>()
        val activeRamps = state.activeEffectsPlan?.speedRamps.orEmpty()
        var videoCursorMs = 0L
        for (vClip in project.effectiveVideoClips()) {
            val visDurMs = vClip.visibleDurationMs()
            if (!vClip.isAudioExtracted) {
                val buf = StudioDspEngine.getOrRenderVideoClipAudio48kStereo(
                    context = context,
                    clip = vClip,
                    globalSpeed = state.playbackSpeed,
                    speedRamps = activeRamps,
                    clipStartGlobalMs = videoCursorMs
                )
                if (buf != null && buf.isNotEmpty()) {
                    val startFrame = ((videoCursorMs / 1000.0) * SAMPLE_RATE).toLong().coerceAtLeast(0L)
                    built.add(
                        PreparedAudioSegment(
                            clipId = vClip.id, 
                            startFrame = startFrame,
                            pcm48kStereo = buf,
                            volume = vClip.volume.coerceIn(0f, 4f),
                            isMuted = vClip.isMuted,
                            isVideoOriginal = true
                        )
                    )
                }
            }
            videoCursorMs += visDurMs
        }

        for (aClip in state.audioClips) {
            val buf = StudioDspEngine.getOrRenderAudioClip48kStereo(
                context = context,
                clip = aClip,
                globalSnapshot = state
            )
            if (buf != null && buf.isNotEmpty()) {
                val adjStartMs = (aClip.startMs + state.micLatencyOffsetMs).coerceAtLeast(0L)
                val startFrame = ((adjStartMs / 1000.0) * SAMPLE_RATE).toLong().coerceAtLeast(0L)
                built.add(
                    PreparedAudioSegment(
                        clipId = aClip.id,
                        startFrame = startFrame,
                        pcm48kStereo = buf,
                        volume = aClip.volume.coerceIn(0f, 4f),
                        isMuted = aClip.isMuted,
                        isVideoOriginal = false
                    )
                )
            }
        }

        // Mix audio from active video PIP clips (respecting trimStartMs, durationMs, speed & volume)
        for (pClip in state.pipClips) {
            if (pClip.isPhoto || pClip.uriString.isBlank() || pClip.volume <= 0.001f) continue
            val srcDur = pClip.sourceDurationMs.coerceAtLeast(500L)
            val pipSpeed = pClip.speed.coerceIn(0.25f, 4.0f)
            val trimStartRatio = (pClip.trimStartMs.toFloat() / srcDur.toFloat()).coerceIn(0f, 0.98f)
            val trimSpanMs = (pClip.durationMs * pipSpeed).toLong().coerceAtLeast(100L)
            val trimEndRatio = ((pClip.trimStartMs + trimSpanMs).toFloat() / srcDur.toFloat()).coerceIn(trimStartRatio + 0.005f, 1f)
            val syntheticPipVideo = VideoClipItem(
                id = "pip_audio_${pClip.id}",
                uriString = pClip.uriString,
                label = pClip.label,
                durationMs = srcDur,
                trimStartRatio = trimStartRatio,
                trimEndRatio = trimEndRatio,
                speed = pipSpeed,
                volume = pClip.volume.coerceIn(0f, 2f)
            )
            val buf = StudioDspEngine.getOrRenderVideoClipAudio48kStereo(
                context = context,
                clip = syntheticPipVideo,
                globalSpeed = 1.0f
            )
            if (buf != null && buf.isNotEmpty()) {
                val startFrame = ((pClip.startTimeMs / 1000.0) * SAMPLE_RATE).toLong().coerceAtLeast(0L)
                built.add(
                    PreparedAudioSegment(
                        clipId = pClip.id,
                        startFrame = startFrame,
                        pcm48kStereo = buf,
                        volume = pClip.volume.coerceIn(0f, 2f),
                        isMuted = pClip.volume <= 0.001f,
                        isVideoOriginal = false
                    )
                )
            }
        }

        totalProjectFrames = ((project.effectiveTotalDurationMs() / 1000.0) * SAMPLE_RATE)
            .toLong()
            .coerceAtLeast(SAMPLE_RATE / 2L)
        liveGainMap.clear()
        segmentsRef.set(built)
    }

    /**
     * Phase 1 Fix: Synchronously rebinds every embedded video audio segment's startFrame
     * to match the new clip sequence immediately on reorder (eliminating stale audio on swapped clips).
     */
    fun remapVideoClipOffsets(project: StudioProject) {
        snapshotRef.set(project.editState)
        val currentSegments = segmentsRef.get()
        if (currentSegments.isEmpty()) return

        val newStartsByClipId = HashMap<String, Pair<Long, VideoClipItem>>()
        var cursorMs = 0L
        for (vClip in project.effectiveVideoClips()) {
            if (!vClip.isAudioExtracted) {
                val startFrame = ((cursorMs / 1000.0) * SAMPLE_RATE).toLong().coerceAtLeast(0L)
                newStartsByClipId[vClip.id] = startFrame to vClip
            }
            cursorMs += vClip.visibleDurationMs()
        }

        val remapped = currentSegments.mapNotNull { seg ->
            if (!seg.isVideoOriginal) {
                seg
            } else {
                val entry = newStartsByClipId[seg.clipId] ?: return@mapNotNull null
                seg.copy(
                    startFrame = entry.first,
                    volume = entry.second.volume.coerceIn(0f, 4f),
                    isMuted = entry.second.isMuted
                )
            }
        }
        totalProjectFrames = ((project.effectiveTotalDurationMs() / 1000.0) * SAMPLE_RATE)
            .toLong()
            .coerceAtLeast(SAMPLE_RATE / 2L)
        segmentsRef.set(remapped)
    }

    fun startFrom(
        startTimeMs: Long,
        scope: CoroutineScope,
        onCompleted: () -> Unit
    ) {
        stopInternal()

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_FRAMES * CHANNELS * 2 * 2)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()

        val builder = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBufBytes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val track = try {
            builder.build()
        } catch (_: Exception) {
            return
        }

        val lease = AudioTrackLease(track)
        activeLease.set(lease)
        audioTrack = track
        startOffsetFrame = ((startTimeMs.coerceAtLeast(0L) / 1000.0) * SAMPLE_RATE).toLong()
        lastWrittenFrame = startOffsetFrame
        playbackBaseHeadFrames = 0L
        isPlayingFlag.set(true)

        try {
            // Schedule with 50ms lookahead prefill before calling play()
            val prefillFrames = ((LOOKAHEAD_MS / 1000.0) * SAMPLE_RATE).toInt().coerceAtLeast(CHUNK_FRAMES)
            val prefillBuf = ShortArray(prefillFrames * CHANNELS)
            mixFramesIntoShortBuffer(startOffsetFrame, prefillFrames, prefillBuf)
            if (lease.stopRequested.get() || lease.isReleased() || track.state != AudioTrack.STATE_INITIALIZED) {
                throw IllegalStateException("AudioTrack stopped during prefill")
            }
            track.write(prefillBuf, 0, prefillBuf.size)
            lastWrittenFrame = startOffsetFrame + prefillFrames

            playbackStartNano = System.nanoTime()
            track.play()
        } catch (_: Throwable) {
            isPlayingFlag.set(false)
            activeLease.compareAndSet(lease, null)
            if (audioTrack === track) audioTrack = null
            lease.releaseOnce()
            return
        }

        val job = scope.launch(Dispatchers.IO) {
            val outShort = ShortArray(CHUNK_FRAMES * CHANNELS)
            var cursorFrame = lastWrittenFrame
            try {
                while (isActive && isPlayingFlag.get() && !lease.stopRequested.get() && !lease.isReleased()) {
                    if (cursorFrame >= totalProjectFrames) {
                        // Wait until hardware playback head catches up to totalProjectFrames
                        val playedFrames = currentPlayedFramesSafe(track)
                        if (startOffsetFrame + playedFrames >= totalProjectFrames - 480) {
                            isPlayingFlag.set(false)
                            withContext(Dispatchers.Main) {
                                onCompleted()
                            }
                            break
                        }
                        try {
                            Thread.sleep(12L)
                        } catch (_: InterruptedException) {
                            break
                        }
                        continue
                    }

                    val remaining = (totalProjectFrames - cursorFrame).coerceAtMost(CHUNK_FRAMES.toLong()).toInt()
                    if (remaining <= 0) break

                    mixFramesIntoShortBuffer(cursorFrame, remaining, outShort)
                    if (!isActive || !isPlayingFlag.get() || lease.stopRequested.get() || lease.isReleased()) break
                    val written = try {
                        if (track.state != AudioTrack.STATE_INITIALIZED) -1
                        else track.write(outShort, 0, remaining * CHANNELS)
                    } catch (_: Throwable) {
                        -1
                    }
                    if (written < 0) break
                    cursorFrame += remaining
                    lastWrittenFrame = cursorFrame
                }
            } finally {
                if (activeLease.compareAndSet(lease, null) && audioTrack === track) {
                    audioTrack = null
                }
                lease.releaseOnce()
            }
        }
        job.invokeOnCompletion { lease.releaseOnce() }
        renderJob = job
    }

    fun isPlaying(): Boolean = isPlayingFlag.get()

    fun syncPositionMs(positionMs: Long) {
        val safeMs = positionMs.coerceAtLeast(0L)
        startOffsetFrame = ((safeMs / 1000.0) * SAMPLE_RATE).toLong()
        lastWrittenFrame = startOffsetFrame
        autoFilterState.reset()
    }

    fun pause() {
        pauseAndReturnExactMs()
    }

    /**
     * Phase 1 Fix: Captures the exact hardware DAC audible presentation millisecond BEFORE
     * flushing AudioTrack, locks startOffsetFrame to that exact ms, and returns it for A/V lock.
     */
    fun pauseAndReturnExactMs(): Long {
        val exactMs = currentClockTimeMs()
        stopInternal()
        syncPositionMs(exactMs)
        return exactMs
    }

    fun release() {
        stopSolo()
        stopInternal()
        segmentsRef.set(emptyList())
    }

    private val hwTimestamp = android.media.AudioTimestamp()

    /**
     * Master Clock time in milliseconds derived from AudioTrack's hardware DAC presentation timestamp
     * (compensates for Android HAL/AudioFlinger output latency so beat pauses land on the exact sample heard!).
     */
    fun currentClockTimeMs(): Long {
        val lease = activeLease.get()
        val track = lease?.takeIf { !it.isReleased() && !it.stopRequested.get() }?.track
        if (!isPlayingFlag.get() || track == null) {
            return ((startOffsetFrame * 1000.0) / SAMPLE_RATE).toLong()
        }
        val nowNs = System.nanoTime()
        val hasHwTs = try {
            track.state == AudioTrack.STATE_INITIALIZED &&
                track.getTimestamp(hwTimestamp) &&
                hwTimestamp.framePosition > 0L &&
                (nowNs - hwTimestamp.nanoTime) in -20_000_000L..250_000_000L
        } catch (_: Throwable) {
            false
        }
        val currentFrame = if (hasHwTs) {
            val deltaNs = (nowNs - hwTimestamp.nanoTime).coerceIn(0L, 120_000_000L)
            val extraFrames = (deltaNs * SAMPLE_RATE) / 1_000_000_000L
            startOffsetFrame + hwTimestamp.framePosition + extraFrames
        } else {
            val headFrames = currentPlayedFramesSafe(track)
            val elapsedMs = ((nowNs - playbackStartNano) / 1_000_000L).coerceAtLeast(0L)
            val wallFrame = startOffsetFrame + ((elapsedMs * SAMPLE_RATE) / 1000L)
            if (headFrames > 0L) {
                // Clamp hardware head lead so clock never runs ahead of audible speaker output
                (startOffsetFrame + headFrames).coerceAtMost(wallFrame + (SAMPLE_RATE / 40L))
            } else {
                wallFrame
            }
        }
        return ((currentFrame.coerceIn(0L, totalProjectFrames) * 1000.0) / SAMPLE_RATE).toLong()
    }

    private fun currentPlayedFramesSafe(track: AudioTrack): Long {
        return try {
            if (track.state != AudioTrack.STATE_INITIALIZED) 0L
            else track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        } catch (_: Throwable) {
            0L
        }
    }

    private fun stopInternal() {
        isPlayingFlag.set(false)
        val lease = activeLease.getAndSet(null)
        val job = renderJob
        renderJob = null
        audioTrack = null
        // Pause & flush first so any blocking AudioTrack.write() unblocks immediately WITHOUT freeing native pointer.
        lease?.requestStopAndFlush()
        job?.cancel()
        // If no active coroutine owns this lease anymore, release immediately; otherwise job.finally / invokeOnCompletion releases safely.
        if (lease != null && (job == null || job.isCompleted)) {
            lease.releaseOnce()
        }
    }

    private fun mixFramesIntoShortBuffer(
        startFrame: Long,
        frameCount: Int,
        outShort: ShortArray
    ) {
        val segments = segmentsRef.get()
        val state = snapshotRef.get()
        val baseSuppression = ((state?.vocalSuppression ?: 0f) * 0.65f).coerceIn(0f, 0.90f)
        val duckStrength = (state?.autoDucking ?: 0f).coerceIn(0f, 1f)
        val targetMasterDuck = if (isMasterDuckedForRecording.get()) 0.0f else 1.0f
        var smoothDuckGain = currentMasterDuckGain

        var voiceEnv = 0f
        val automations = state?.activeEffectsPlan?.audioAutomations ?: emptyList()
        var autoEval = AudioAutomationProcessor.EvalPoint()

        for (i in 0 until frameCount) {
            val globalFrame = startFrame + i
            var bgL = 0f
            var bgR = 0f
            var vL = 0f
            var vR = 0f

            for (sIdx in segments.indices) {
                val seg = segments[sIdx]
                val live = liveGainMap[seg.clipId]
                val segVol = live?.first ?: seg.volume
                val segMuted = live?.second ?: seg.isMuted
                if (segMuted || segVol <= 0.001f) continue
                val localFrame = globalFrame - seg.startFrame
                val segFrames = seg.pcm48kStereo.size / CHANNELS
                if (localFrame in 0 until segFrames) {
                    val base = (localFrame * CHANNELS).toInt()
                    val l = seg.pcm48kStereo[base] * segVol
                    val r = seg.pcm48kStereo[base + 1] * segVol
                    if (seg.isVideoOriginal) {
                        bgL += l
                        bgR += r
                    } else {
                        vL += l
                        vR += r
                    }
                }
            }

            val absVoice = max(abs(vL), abs(vR))
            voiceEnv = if (absVoice > voiceEnv) {
                voiceEnv + 0.015f * (absVoice - voiceEnv)
            } else {
                voiceEnv + 0.0004f * (absVoice - voiceEnv)
            }
            val speechActivity = ((voiceEnv - 0.018f) * 9f).coerceIn(0f, 1f)
            val dynamicDuck = speechActivity * duckStrength * 0.85f
            val bgGain = ((1f - baseSuppression) * (1f - dynamicDuck)).coerceIn(0.04f, 1f)

            // Smooth 20ms ramp on masterDuck so muting/unmuting during recording never clicks
            smoothDuckGain += (targetMasterDuck - smoothDuckGain) * 0.004f
            var sumL = ((bgL * bgGain) + vL) * smoothDuckGain
            var sumR = ((bgR * bgGain) + vR) * smoothDuckGain

            if (automations.isNotEmpty()) {
                if ((i and 63) == 0) {
                    val tMs = (globalFrame * 1000L) / SAMPLE_RATE.toLong()
                    autoEval = AudioAutomationProcessor.evaluateAt(automations, tMs)
                }
                AudioAutomationProcessor.processStereoSample(
                    inL = sumL,
                    inR = sumR,
                    eval = autoEval,
                    sampleRate = SAMPLE_RATE,
                    state = autoFilterState
                )
                sumL = autoFilterState.outL
                sumR = autoFilterState.outR
            }

            val limL = tanh(sumL * 0.92f).coerceIn(-0.99f, 0.99f)
            val limR = tanh(sumR * 0.92f).coerceIn(-0.99f, 0.99f)

            outShort[i * 2] = (limL * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
            outShort[i * 2 + 1] = (limR * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        currentMasterDuckGain = smoothDuckGain
    }

    // --- SOLO CLIP PREVIEW (FOR AUDIO EDIT SHEET) ---
    @Volatile
    private var soloAudioTrack: AudioTrack? = null
    @Volatile
    private var soloJob: Job? = null
    private val soloPlayingFlag = AtomicBoolean(false)
    @Volatile
    private var soloClipRef: AudioClipItem? = null
    @Volatile
    private var soloCurrentLocalMs: Long = 0L

    fun updateSoloLiveClip(clip: AudioClipItem) {
        soloClipRef = clip
    }

    fun isSoloPlaying(): Boolean = soloPlayingFlag.get()

    fun currentSoloTimeMs(): Long = soloCurrentLocalMs

    fun startSoloClip(
        initialClip: AudioClipItem,
        globalSnapshot: EditSnapshot,
        startLocalMs: Long,
        scope: CoroutineScope,
        onTimeUpdate: (Long) -> Unit,
        onCompleted: () -> Unit
    ) {
        stopSolo()
        stopInternal()
        soloClipRef = initialClip
        soloPlayingFlag.set(true)

        soloJob = scope.launch(Dispatchers.IO) {
            try {
                // Decode full source once so live trim/fade/volume updates apply in real time
                val fullPcm = if (!initialClip.isUri && java.io.File(initialClip.sourcePathOrUri).exists()) {
                    StudioDspEngine.readWavFileTo48kStereoFloat(wavFile = java.io.File(initialClip.sourcePathOrUri), trimStartRatio = 0f, trimEndRatio = 1f)
                } else {
                    StudioDspEngine.decodeUriTo48kStereoFloat(
                        context = context,
                        uri = android.net.Uri.parse(initialClip.sourcePathOrUri),
                        trimStartRatio = 0f,
                        trimEndRatio = 1f,
                        totalDurationMs = initialClip.durationMs.coerceAtLeast(500L)
                    )
                }
                if (fullPcm == null || fullPcm.size < 4) {
                    soloPlayingFlag.set(false)
                    withContext(Dispatchers.Main) { onCompleted() }
                    return@launch
                }

                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(CHUNK_FRAMES * CHANNELS * 2 * 4)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                soloAudioTrack = track
                val totalSourceFrames = fullPcm.size / CHANNELS
                val initClip = soloClipRef ?: initialClip
                val initStartFrame = (initClip.trimStartRatio.coerceIn(0f, 1f) * totalSourceFrames).toLong()
                var cursorSrcFrame = (initStartFrame + ((startLocalMs.coerceAtLeast(0L) / 1000.0) * SAMPLE_RATE * initClip.speed.coerceIn(0.25f, 4f)).toLong())
                    .coerceIn(0L, totalSourceFrames.toLong())

                track.play()
                val outShort = ShortArray(CHUNK_FRAMES * CHANNELS)

                while (isActive && soloPlayingFlag.get()) {
                    val c = soloClipRef ?: initialClip
                    val spd = c.speed.coerceIn(0.25f, 4.0f)
                    val inFrame = (c.trimStartRatio.coerceIn(0f, 1f) * totalSourceFrames).toLong().coerceIn(0L, totalSourceFrames.toLong())
                    val outFrame = (c.trimEndRatio.coerceIn(0f, 1f) * totalSourceFrames).toLong().coerceIn(inFrame + 1L, totalSourceFrames.toLong())

                    if (cursorSrcFrame < inFrame) cursorSrcFrame = inFrame
                    if (cursorSrcFrame >= outFrame) {
                        soloPlayingFlag.set(false)
                        soloCurrentLocalMs = c.effectiveDurationMs()
                        withContext(Dispatchers.Main) {
                            onTimeUpdate(soloCurrentLocalMs)
                            onCompleted()
                        }
                        break
                    }

                    val clipFrames = ((outFrame - inFrame) / spd).toLong().coerceAtLeast(1L)
                    val fadeInFrames = (c.fadeInSec.coerceAtLeast(0f) * SAMPLE_RATE).toLong()
                    val fadeOutFrames = (c.fadeOutSec.coerceAtLeast(0f) * SAMPLE_RATE).toLong()
                    val vol = if (c.isMuted) 0f else c.volume.coerceIn(0f, 4f)

                    var framesWritten = 0
                    for (i in 0 until CHUNK_FRAMES) {
                        val srcPos = cursorSrcFrame + (i * spd).toLong()
                        if (srcPos >= outFrame || srcPos >= totalSourceFrames) break

                        val localPlayedFrame = ((srcPos - inFrame) / spd).toLong().coerceAtLeast(0L)
                        val remainingFrames = (clipFrames - localPlayedFrame).coerceAtLeast(0L)
                        var env = 1f
                        if (fadeInFrames > 0L && localPlayedFrame < fadeInFrames) {
                            env *= (localPlayedFrame.toFloat() / fadeInFrames.toFloat()).coerceIn(0f, 1f)
                        }
                        if (fadeOutFrames > 0L && remainingFrames < fadeOutFrames) {
                            env *= (remainingFrames.toFloat() / fadeOutFrames.toFloat()).coerceIn(0f, 1f)
                        }
                        val gain = vol * env
                        val sIdx = (srcPos * CHANNELS).toInt()
                        val l = (fullPcm[sIdx] * gain).coerceIn(-1f, 1f)
                        val r = (fullPcm[sIdx + 1] * gain).coerceIn(-1f, 1f)
                        outShort[i * 2] = (l * 32767f).toInt().toShort()
                        outShort[i * 2 + 1] = (r * 32767f).toInt().toShort()
                        framesWritten++
                    }

                    if (framesWritten <= 0) break
                    val written = track.write(outShort, 0, framesWritten * CHANNELS)
                    if (written < 0) break
                    cursorSrcFrame += (framesWritten * spd).toLong().coerceAtLeast(1L)

                    val localMs = (((cursorSrcFrame - inFrame).coerceAtLeast(0L) / spd) * 1000.0 / SAMPLE_RATE).toLong()
                        .coerceIn(0L, c.effectiveDurationMs())
                    soloCurrentLocalMs = localMs
                    withContext(Dispatchers.Main) {
                        onTimeUpdate(localMs)
                    }
                }
            } catch (_: CancellationException) {
            } catch (_: Exception) {
                soloPlayingFlag.set(false)
                withContext(Dispatchers.Main) { onCompleted() }
            } finally {
                val t = soloAudioTrack
                soloAudioTrack = null
                try {
                    t?.pause()
                    t?.flush()
                    t?.stop()
                    t?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopSolo() {
        soloPlayingFlag.set(false)
        soloJob?.cancel()
        soloJob = null
        val t = soloAudioTrack
        soloAudioTrack = null
        try {
            t?.pause()
            t?.flush()
            t?.stop()
            t?.release()
        } catch (_: Exception) {
        }
    }
}
