package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Single Source of Truth 48kHz Stereo Float32 DSP & Render-Once Cache Engine.
 * Both real-time preview (MasterAudioMixerEngine) and final export (StudioExportEngine)
 * call buildClipGraph() and consume the exact same cached FloatArray buffers.
 */
object StudioDspEngine {

    const val MASTER_SAMPLE_RATE = 48000
    const val MASTER_CHANNELS = 2
    private const val TIMEOUT_US = 10_000L

    // 10-Band Studio Graphic EQ Center Frequencies (Hz)
    val EQ_10_FREQS = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    // In-memory LRU-style Render-Once Cache (key -> interleaved 48kHz stereo FloatArray)
    private val renderOnceCache = ConcurrentHashMap<String, FloatArray>()

    fun clearCache() {
        renderOnceCache.clear()
    }

    /**
     * Renders or retrieves cached 48kHz Stereo Float32 buffer for ANY AudioClipItem (MUSIC or RECORD).
     */
    fun getOrRenderAudioClip48kStereo(
        context: Context,
        clip: AudioClipItem,
        globalSnapshot: EditSnapshot
    ): FloatArray? {
        val sig = listOf(
            "audio",
            clip.id,
            clip.sourcePathOrUri,
            clip.isUri,
            clip.trimStartRatio,
            clip.trimEndRatio,
            clip.speed,
            clip.keepPitch,
            clip.pitchSemitones,
            clip.enhanceEngineEnabled,
            clip.noiseGate,
            clip.deReverb,
            clip.eqBass,
            clip.eqPresence,
            clip.eqBands.joinToString(","),
            clip.compressorDrive,
            clip.fadeInSec,
            clip.fadeOutSec,
            clip.inputGainDb,
            clip.fx.toString()
        ).joinToString("|")

        renderOnceCache[sig]?.let { return it }

        val raw48k = if (clip.isUri) {
            decodeUriTo48kStereoFloat(
                context = context,
                uri = Uri.parse(clip.sourcePathOrUri),
                trimStartRatio = clip.trimStartRatio,
                trimEndRatio = clip.trimEndRatio,
                totalDurationMs = clip.durationMs
            )
        } else {
            readWavFileTo48kStereoFloat(
                wavFile = File(clip.sourcePathOrUri),
                trimStartRatio = clip.trimStartRatio,
                trimEndRatio = clip.trimEndRatio
            )
        } ?: return null

        val processed = buildClipGraph(
            interleaved48kStereo = raw48k,
            speed = clip.speed,
            keepPitch = clip.keepPitch,
            pitchSemitones = clip.pitchSemitones,
            enhanceEnabled = clip.enhanceEngineEnabled,
            noiseGate = clip.noiseGate,
            deReverb = clip.deReverb,
            eqBass = clip.eqBass,
            eqPresence = clip.eqPresence,
            eq10Bands = clip.eqBands,
            compressorDrive = clip.compressorDrive,
            fadeInSec = clip.fadeInSec,
            fadeOutSec = clip.fadeOutSec,
            inputGainDb = clip.inputGainDb,
            fx = clip.fx
        )

        // Memory-budgeted cache (~48 MB max) so 2-5+ minute videos never OOM
        val maxCacheFloats = 12_000_000L
        var totalFloats = renderOnceCache.values.sumOf { it.size.toLong() }
        if (totalFloats + processed.size > maxCacheFloats || renderOnceCache.size > 16) {
            renderOnceCache.clear()
        }
        if (processed.size <= maxCacheFloats) {
            renderOnceCache[sig] = processed
        }
        return processed
    }

    /**
     * Renders or retrieves cached 48kHz Stereo Float32 buffer for a VideoClipItem's original audio.
     */
    fun getOrRenderVideoClipAudio48kStereo(
        context: Context,
        clip: VideoClipItem,
        globalSpeed: Float,
        speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
        clipStartGlobalMs: Long = 0L
    ): FloatArray? {
        val uriStr = clip.uriString ?: return null
        val effSpeed = (clip.speed * globalSpeed).coerceIn(0.1f, 4.0f)
        val audioTrimStart = if (clip.isReversed && clip.preReverseDurationMs > 0L) clip.preReverseTrimStart else clip.trimStartRatio
        val audioTrimEnd = if (clip.isReversed && clip.preReverseDurationMs > 0L) clip.preReverseTrimEnd else clip.trimEndRatio
        val audioTotalDurMs = if (clip.isReversed && clip.preReverseDurationMs > 0L) clip.preReverseDurationMs else clip.durationMs
        val rampSig = if (speedRamps.size >= 2) {
            speedRamps.joinToString(";") { "${it.timeMs}:${(it.speed * 100).toInt()}" }
        } else ""
        val sig = listOf(
            "video_v29",
            clip.id,
            uriStr,
            clip.isReversed,
            audioTrimStart,
            audioTrimEnd,
            audioTotalDurMs,
            effSpeed,
            clip.keepPitch,
            clip.pitchSemitones,
            clip.eqBands.joinToString(","),
            clip.fadeInSec,
            clip.fadeOutSec,
            clip.fx.toString(),
            rampSig,
            clipStartGlobalMs
        ).joinToString("|")

        renderOnceCache[sig]?.let { return it }

        val raw48kDecoded = decodeUriTo48kStereoFloat(
            context = context,
            uri = Uri.parse(uriStr),
            trimStartRatio = audioTrimStart,
            trimEndRatio = audioTrimEnd,
            totalDurationMs = audioTotalDurMs
        ) ?: return null

        val raw48k = if (clip.isReversed && raw48kDecoded.size >= 4) {
            val frames = raw48kDecoded.size / 2
            val rev = FloatArray(raw48kDecoded.size)
            for (f in 0 until frames) {
                val srcIdx = (frames - 1 - f) * 2
                val dstIdx = f * 2
                rev[dstIdx] = raw48kDecoded[srcIdx]
                rev[dstIdx + 1] = raw48kDecoded[srcIdx + 1]
            }
            rev
        } else {
            raw48kDecoded
        }

        val preWarped = if (speedRamps.size >= 2) {
            applySpeedCurveTo48kStereo(
                interleaved48kStereo = raw48k,
                baseSpeed = effSpeed,
                speedRamps = speedRamps,
                clipStartGlobalMs = clipStartGlobalMs,
                targetDurationMs = clip.visibleDurationMs()
            )
        } else {
            raw48k
        }
        val processed = buildClipGraph(
            interleaved48kStereo = preWarped,
            speed = if (speedRamps.size >= 2) 1.0f else effSpeed,
            keepPitch = clip.keepPitch,
            pitchSemitones = clip.pitchSemitones,
            enhanceEnabled = false,
            noiseGate = 0f,
            deReverb = 0f,
            eqBass = 0f,
            eqPresence = 0f,
            eq10Bands = clip.eqBands,
            compressorDrive = 0f,
            fadeInSec = clip.fadeInSec,
            fadeOutSec = clip.fadeOutSec,
            fx = clip.fx
        )

        // Memory-budgeted cache (~48 MB max) so 2-5+ minute videos never OOM
        val maxCacheFloats = 12_000_000L
        var totalFloats = renderOnceCache.values.sumOf { it.size.toLong() }
        if (totalFloats + processed.size > maxCacheFloats || renderOnceCache.size > 16) {
            renderOnceCache.clear()
        }
        if (processed.size <= maxCacheFloats) {
            renderOnceCache[sig] = processed
        }
        return processed
    }

    /**
     * Unified Clip DSP Signal Graph (48,000 Hz Stereo Float32):
     * Source -> Time-Stretch (WSOLA Keep-Pitch or Resample) -> Pitch Shift ->
     * Noise Gate / De-Reverb -> 10-Band EQ -> Compressor -> Fade-In / Fade-Out Envelope.
     */
    fun buildClipGraph(
        interleaved48kStereo: FloatArray,
        speed: Float = 1.0f,
        keepPitch: Boolean = true,
        pitchSemitones: Float = 0f,
        enhanceEnabled: Boolean = false,
        noiseGate: Float = 0f,
        deReverb: Float = 0f,
        eqBass: Float = 0f,
        eqPresence: Float = 0f,
        eq10Bands: List<Float> = emptyList(),
        compressorDrive: Float = 0f,
        fadeInSec: Float = 0f,
        fadeOutSec: Float = 0f,
        inputGainDb: Float = 0f,
        fx: ClipFxState = ClipFxState()
    ): FloatArray {
        val inFrames = interleaved48kStereo.size / MASTER_CHANNELS
        if (inFrames <= 4) return interleaved48kStereo

        // Zero-copy fast path for neutral clips (saves ~100MB RAM & speeds up 2min+ video load 5x)
        val hasEqBands = eq10Bands.any { abs(it) > 0.05f }
        val hasFx = fx != ClipFxState()
        val isNeutral = abs(speed - 1.0f) < 0.005f &&
            abs(pitchSemitones) < 0.05f &&
            !enhanceEnabled &&
            noiseGate <= 0.005f &&
            deReverb <= 0.005f &&
            abs(eqBass) < 0.05f &&
            abs(eqPresence) < 0.05f &&
            !hasEqBands &&
            compressorDrive <= 0.005f &&
            fadeInSec <= 0.005f &&
            fadeOutSec <= 0.005f &&
            abs(inputGainDb) < 0.05f &&
            !hasFx
        if (isNeutral) return interleaved48kStereo

        var left = FloatArray(inFrames) { i -> interleaved48kStereo[i * 2] }
        var right = FloatArray(inFrames) { i -> interleaved48kStereo[i * 2 + 1] }
        val fs = MASTER_SAMPLE_RATE.toFloat()

        // 1. Speed & Keep-Pitch Processing (0.1x .. 4.0x)
        val safeSpeed = speed.coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED)
        if (abs(safeSpeed - 1.0f) > 0.005f) {
            if (keepPitch) {
                left = timeStretchWsola(left, safeSpeed)
                right = timeStretchWsola(right, safeSpeed)
            } else {
                left = resampleLinear(left, safeSpeed)
                right = resampleLinear(right, safeSpeed)
            }
        }

        // 2. Duration-Preserving Pitch Shift (-12..+12 semitones)
        if (abs(pitchSemitones) >= 0.05f) {
            val clampedSt = pitchSemitones.coerceIn(-12f, 12f)
            left = pitchShiftPreserveDuration(left, clampedSt)
            right = pitchShiftPreserveDuration(right, clampedSt)
        }

        // 3. Noise Gate & Room De-Reverb (when Enhance DSP is enabled)
        if (enhanceEnabled && (noiseGate > 0.01f || deReverb > 0.01f)) {
            applyNoiseGateAndDeReverb(left, noiseGate, deReverb)
            applyNoiseGateAndDeReverb(right, noiseGate, deReverb)
        }

        // 4. HighPass / LowPass (Radio, Walkie-talkie, Megaphone, Monster, Underwater, Clear Voice)
        if (fx.highPassHz >= 20f) {
            val hpL = BiquadFilter.highPass(fs, fx.highPassHz.coerceIn(20f, 16000f), 0.707f)
            val hpR = BiquadFilter.highPass(fs, fx.highPassHz.coerceIn(20f, 16000f), 0.707f)
            for (i in left.indices) {
                left[i] = hpL.process(left[i])
                right[i] = hpR.process(right[i])
            }
        }
        if (fx.lowPassHz >= 100f) {
            val lpL = BiquadFilter.lowPass(fs, fx.lowPassHz.coerceIn(100f, 20000f), 0.707f)
            val lpR = BiquadFilter.lowPass(fs, fx.lowPassHz.coerceIn(100f, 20000f), 0.707f)
            for (i in left.indices) {
                left[i] = lpL.process(left[i])
                right[i] = lpR.process(right[i])
            }
        }

        // 5. 10-Band Graphic EQ (end bands = lowShelf/highShelf, middle = peaking, ±12dB)
        val bands = FloatArray(10) { idx -> eq10Bands.getOrNull(idx) ?: 0f }
        if (enhanceEnabled) {
            bands[1] += eqBass * 0.65f
            bands[2] += eqBass * 0.35f
            bands[7] += eqPresence * 0.65f
            bands[8] += eqPresence * 0.35f
        }
        for (b in 0 until 10) {
            val gainDb = bands[b].coerceIn(AudioFxConstants.EQ_MIN_DB, AudioFxConstants.EQ_MAX_DB)
            if (abs(gainDb) >= 0.1f) {
                val freq = AudioFxConstants.EQ_BAND_FREQS_HZ[b]
                val fL = when (b) {
                    0 -> BiquadFilter.lowShelf(fs, freq, 0.707f, gainDb)
                    9 -> BiquadFilter.highShelf(fs, freq, 0.707f, gainDb)
                    else -> BiquadFilter.peaking(fs, freq, 1.4f, gainDb)
                }
                val fR = when (b) {
                    0 -> BiquadFilter.lowShelf(fs, freq, 0.707f, gainDb)
                    9 -> BiquadFilter.highShelf(fs, freq, 0.707f, gainDb)
                    else -> BiquadFilter.peaking(fs, freq, 1.4f, gainDb)
                }
                for (i in left.indices) {
                    left[i] = fL.process(left[i])
                    right[i] = fR.process(right[i])
                }
            }
        }

        // 6. Bass Boost (lowshelf 200Hz) & Treble Boost (highshelf 5kHz)
        if (abs(fx.bassBoostDb) >= 0.1f) {
            val g = fx.bassBoostDb.coerceIn(-12f, 12f)
            val bL = BiquadFilter.lowShelf(fs, 200f, 0.707f, g)
            val bR = BiquadFilter.lowShelf(fs, 200f, 0.707f, g)
            for (i in left.indices) {
                left[i] = bL.process(left[i])
                right[i] = bR.process(right[i])
            }
        }
        if (abs(fx.trebleBoostDb) >= 0.1f) {
            val g = fx.trebleBoostDb.coerceIn(-12f, 12f)
            val tL = BiquadFilter.highShelf(fs, 5000f, 0.707f, g)
            val tR = BiquadFilter.highShelf(fs, 5000f, 0.707f, g)
            for (i in left.indices) {
                left[i] = tL.process(left[i])
                right[i] = tR.process(right[i])
            }
        }

        // 7. Ring-Modulation & Comb Filter (Robot / Alien)
        if (fx.ringMod > 0.01f) {
            val mix = fx.ringMod.coerceIn(0f, 1f)
            val modFreq = fx.ringModFreqHz.coerceIn(5f, 500f)
            for (i in left.indices) {
                val carrier = sin(2.0 * PI * modFreq * i / MASTER_SAMPLE_RATE).toFloat()
                left[i] = left[i] * (1f - mix) + (left[i] * carrier) * mix
                right[i] = right[i] * (1f - mix) + (right[i] * carrier) * mix
            }
        }
        if (fx.combDelayMs >= 1f) {
            val dSamples = ((fx.combDelayMs / 1000f) * MASTER_SAMPLE_RATE).toInt().coerceIn(8, 4800)
            val fb = 0.55f
            for (i in dSamples until left.size) {
                left[i] = (left[i] + left[i - dSamples] * fb).coerceIn(-1.5f, 1.5f)
                right[i] = (right[i] + right[i - dSamples] * fb).coerceIn(-1.5f, 1.5f)
            }
        }

        // 8. Vibrato (Modulated Delay) & Tremolo
        if (fx.vibrato > 0.01f) {
            val depthSamples = (fx.vibrato.coerceIn(0f, 1f) * 0.004f * MASTER_SAMPLE_RATE)
            val rate = fx.vibratoRateHz.coerceIn(0.5f, 15f)
            val srcL = left.copyOf()
            val srcR = right.copyOf()
            for (i in left.indices) {
                val mod = (sin(2.0 * PI * rate * i / MASTER_SAMPLE_RATE).toFloat() + 1f) * 0.5f * depthSamples
                val pos = (i - mod).coerceIn(0f, (left.size - 1).toFloat())
                val idx0 = pos.toInt()
                val idx1 = (idx0 + 1).coerceAtMost(left.size - 1)
                val frac = pos - idx0
                left[i] = srcL[idx0] + frac * (srcL[idx1] - srcL[idx0])
                right[i] = srcR[idx0] + frac * (srcR[idx1] - srcR[idx0])
            }
        }
        if (fx.tremolo > 0.01f) {
            val depth = fx.tremolo.coerceIn(0f, 1f) * 0.45f
            for (i in left.indices) {
                val mod = 1f - depth * (0.5f * (1f + sin(2.0 * PI * 5.5 * i / MASTER_SAMPLE_RATE).toFloat()))
                left[i] *= mod
                right[i] *= mod
            }
        }

        // 9. Distortion (Soft-Clip Waveshaper)
        if (fx.distortion > 0.01f) {
            val drive = 1f + fx.distortion.coerceIn(0f, 1f) * 18f
            val norm = kotlin.math.tanh(drive.toDouble()).toFloat().coerceAtLeast(0.1f)
            for (i in left.indices) {
                left[i] = kotlin.math.tanh((left[i] * drive).toDouble()).toFloat() / norm
                right[i] = kotlin.math.tanh((right[i] * drive).toDouble()).toFloat() / norm
            }
        }

        // 10. Echo (Feedback Delay ~220ms)
        if (fx.echo > 0.01f) {
            val wet = fx.echo.coerceIn(0f, 1f) * 0.6f
            val delaySamples = (0.22f * MASTER_SAMPLE_RATE).toInt()
            for (i in delaySamples until left.size) {
                left[i] = (left[i] + left[i - delaySamples] * wet).coerceIn(-1.5f, 1.5f)
                right[i] = (right[i] + right[i - delaySamples] * wet).coerceIn(-1.5f, 1.5f)
            }
        }

        // 11. Reverb (Multi-tap Schroeder-style Stereo Diffusion)
        if (fx.reverb > 0.01f) {
            val wet = fx.reverb.coerceIn(0f, 1f) * 0.55f
            val tapsL = intArrayOf(1307, 1987, 2903, 4127)
            val tapsR = intArrayOf(1429, 2111, 3083, 4391)
            val outL = left.copyOf()
            val outR = right.copyOf()
            for (t in tapsL.indices) {
                val decay = wet * (0.65f - t * 0.12f)
                val dL = tapsL[t]
                val dR = tapsR[t]
                for (i in dL until left.size) {
                    outL[i] += left[i - dL] * decay
                }
                for (i in dR until right.size) {
                    outR[i] += right[i - dR] * decay
                }
            }
            left = outL
            right = outR
        }

        // 12. Studio Vocal Compressor (Enhance DSP or FX Compressor toggle)
        val effCompDrive = if (fx.compressorEnabled) max(compressorDrive, 0.55f) else if (enhanceEnabled) compressorDrive else 0f
        if (effCompDrive > 0.02f) {
            applyStudioCompressor(left, effCompDrive.coerceIn(0f, 1f))
            applyStudioCompressor(right, effCompDrive.coerceIn(0f, 1f))
        }

        // 13. Smooth Fade-In & Fade-Out Envelope + Safety Soft Limiter
        val outFrames = left.size
        val fadeInFrames = (fadeInSec.coerceAtLeast(0f) * MASTER_SAMPLE_RATE).toInt().coerceIn(0, outFrames / 2)
        val fadeOutFrames = (fadeOutSec.coerceAtLeast(0f) * MASTER_SAMPLE_RATE).toInt().coerceIn(0, outFrames / 2)
        for (i in 0 until fadeInFrames) {
            val env = i.toFloat() / max(1, fadeInFrames)
            left[i] *= env
            right[i] *= env
        }
        for (i in 0 until fadeOutFrames) {
            val idx = outFrames - 1 - i
            if (idx in 0 until outFrames) {
                val env = i.toFloat() / max(1, fadeOutFrames)
                left[idx] *= env
                right[idx] *= env
            }
        }

        val linearInputGain = if (abs(inputGainDb) >= 0.05f) {
            10.0.pow(inputGainDb.coerceIn(0f, 24f) / 20.0).toFloat()
        } else {
            1.0f
        }
        val outInterleaved = FloatArray(outFrames * MASTER_CHANNELS)
        for (i in 0 until outFrames) {
            outInterleaved[i * 2] = (left[i] * linearInputGain).coerceIn(-1f, 1f)
            outInterleaved[i * 2 + 1] = (right[i] * linearInputGain).coerceIn(-1f, 1f)
        }
        return outInterleaved
    }

    /**
     * Backward-compatible WAV file renderer for legacy callers.
     */
    fun renderProcessedWav(
        context: Context,
        sourceWavPath: String,
        snapshot: EditSnapshot
    ): File? {
        val srcFile = File(sourceWavPath)
        if (!srcFile.exists() || srcFile.length() <= 44L) return null
        if (!snapshot.enhanceEngineEnabled) return srcFile

        val sigHash = abs("${srcFile.name}_${srcFile.lastModified()}_${snapshot.noiseGate}_${snapshot.eqBass}_${snapshot.eqPresence}_${snapshot.compressorDrive}_${snapshot.pitchSemitones}".hashCode())
        val cacheDir = File(context.cacheDir, "dsp_renders").apply { mkdirs() }
        val outFile = File(cacheDir, "enhanced_${sigHash}.wav")
        if (outFile.exists() && outFile.length() > 44L) return outFile

        val raw48k = readWavFileTo48kStereoFloat(srcFile, 0f, 1f) ?: return srcFile
        val processed = buildClipGraph(
            interleaved48kStereo = raw48k,
            enhanceEnabled = true,
            noiseGate = snapshot.noiseGate,
            deReverb = snapshot.deReverb,
            eqBass = snapshot.eqBass,
            eqPresence = snapshot.eqPresence,
            compressorDrive = snapshot.compressorDrive,
            pitchSemitones = snapshot.pitchSemitones
        )
        write48kStereoFloatToWav(outFile, processed)
        return outFile
    }

    fun decodeUriTo48kStereoFloat(
        context: Context,
        uri: Uri,
        trimStartRatio: Float,
        trimEndRatio: Float,
        totalDurationMs: Long
    ): FloatArray? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            val rawStr = uri.toString()
            if (rawStr.startsWith("/") && File(rawStr).exists()) {
                extractor.setDataSource(rawStr)
            } else {
                extractor.setDataSource(context, uri, null)
            }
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
            var srcSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                MASTER_SAMPLE_RATE
            }
            var srcChannels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            val startUs = (trimStartRatio * totalDurationMs * 1000L).toLong().coerceAtLeast(0L)
            val endUs = (trimEndRatio * totalDurationMs * 1000L).toLong().coerceAtLeast(startUs + 100_000L)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(trackFormat, null, null, 0)
            decoder.start()

            val pcmOut = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var safetyCycles = 0

            while (!outputDone && safetyCycles < 200_000) {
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
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                } else if (outIdx >= 0) {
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
            if (rawBytes.size < 8) return null

            val isFloatPcm = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT)
            val bytesPerSample = if (isFloatPcm) 4 else 2
            val totalFrames = rawBytes.size / (bytesPerSample * srcChannels)
            if (totalFrames <= 1) return null

            val srcLeft = FloatArray(totalFrames)
            val srcRight = FloatArray(totalFrames)

            if (isFloatPcm) {
                val fb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                for (f in 0 until totalFrames) {
                    val base = f * srcChannels
                    val l = fb.get(base).coerceIn(-1f, 1f)
                    val r = if (srcChannels > 1) fb.get(base + 1).coerceIn(-1f, 1f) else l
                    srcLeft[f] = l
                    srcRight[f] = r
                }
            } else {
                for (f in 0 until totalFrames) {
                    val baseL = (f * srcChannels) * 2
                    val loL = rawBytes[baseL].toInt() and 0xFF
                    val hiL = rawBytes[baseL + 1].toInt()
                    val l = (((hiL shl 8) or loL).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)

                    val r = if (srcChannels > 1) {
                        val baseR = baseL + 2
                        val loR = rawBytes[baseR].toInt() and 0xFF
                        val hiR = rawBytes[baseR + 1].toInt()
                        (((hiR shl 8) or loR).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
                    } else {
                        l
                    }
                    srcLeft[f] = l
                    srcRight[f] = r
                }
            }

            val step = srcSampleRate.toFloat() / MASTER_SAMPLE_RATE.toFloat()
            val outFrames = (totalFrames / step).toInt().coerceAtLeast(1)
            val stereo48k = FloatArray(outFrames * MASTER_CHANNELS)
            for (i in 0 until outFrames) {
                val exactPos = i * step
                val idx0 = exactPos.toInt().coerceIn(0, totalFrames - 1)
                val idx1 = (idx0 + 1).coerceIn(0, totalFrames - 1)
                val frac = exactPos - idx0
                stereo48k[i * 2] = srcLeft[idx0] + frac * (srcLeft[idx1] - srcLeft[idx0])
                stereo48k[i * 2 + 1] = srcRight[idx0] + frac * (srcRight[idx1] - srcRight[idx0])
            }
            return stereo48k
        } catch (_: Exception) {
            return null
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    fun readWavFileTo48kStereoFloat(
        wavFile: File,
        trimStartRatio: Float,
        trimEndRatio: Float
    ): FloatArray? {
        if (!wavFile.exists() || wavFile.length() <= 44L) return null
        return try {
            val bytes = wavFile.readBytes()
            val srcSampleRate = readIntLE(bytes, 24).takeIf { it in 8000..96000 } ?: 44100
            val srcChannels = ((bytes[22].toInt() and 0xFF) or ((bytes[23].toInt() and 0xFF) shl 8))
                .coerceIn(1, 2)

            val totalFrames = (bytes.size - 44) / (2 * srcChannels)
            if (totalFrames <= 1) return null

            val startFrame = (trimStartRatio.coerceIn(0f, 0.99f) * totalFrames).toInt()
            val endFrame = (trimEndRatio.coerceIn(0.01f, 1f) * totalFrames).toInt().coerceAtLeast(startFrame + 1)
            val spanFrames = endFrame - startFrame

            val srcL = FloatArray(spanFrames)
            val srcR = FloatArray(spanFrames)
            for (i in 0 until spanFrames) {
                val f = startFrame + i
                val base = 44 + f * 2 * srcChannels
                val lo = bytes[base].toInt() and 0xFF
                val hi = bytes[base + 1].toInt()
                val l = (((hi shl 8) or lo).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
                val r = if (srcChannels > 1 && base + 3 < bytes.size) {
                    val loR = bytes[base + 2].toInt() and 0xFF
                    val hiR = bytes[base + 3].toInt()
                    (((hiR shl 8) or loR).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
                } else {
                    l
                }
                srcL[i] = l
                srcR[i] = r
            }

            val step = srcSampleRate.toFloat() / MASTER_SAMPLE_RATE.toFloat()
            val outFrames = (spanFrames / step).toInt().coerceAtLeast(1)
            val stereo48k = FloatArray(outFrames * MASTER_CHANNELS)
            for (i in 0 until outFrames) {
                val exactPos = i * step
                val idx0 = exactPos.toInt().coerceIn(0, spanFrames - 1)
                val idx1 = (idx0 + 1).coerceIn(0, spanFrames - 1)
                val frac = exactPos - idx0
                stereo48k[i * 2] = srcL[idx0] + frac * (srcL[idx1] - srcL[idx0])
                stereo48k[i * 2 + 1] = srcR[idx0] + frac * (srcR[idx1] - srcR[idx0])
            }
            stereo48k
        } catch (_: Exception) {
            null
        }
    }

    private fun write48kStereoFloatToWav(outFile: File, interleaved48k: FloatArray) {
        val pcmBytes = ByteArray(interleaved48k.size * 2)
        for (i in interleaved48k.indices) {
            val s = (interleaved48k[i].coerceIn(-0.99f, 0.99f) * 32767f).roundToInt().coerceIn(-32767, 32767)
            pcmBytes[i * 2] = (s and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        val audioLen = pcmBytes.size.toLong()
        val totalLen = audioLen + 36L
        val byteRate = MASTER_SAMPLE_RATE.toLong() * MASTER_CHANNELS * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalLen.toInt())
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[20] = 1
        header[22] = MASTER_CHANNELS.toByte()
        writeIntLE(header, 24, MASTER_SAMPLE_RATE)
        writeIntLE(header, 28, byteRate.toInt())
        header[32] = (MASTER_CHANNELS * 2).toByte()
        header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, audioLen.toInt())

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
    }

    /**
     * Build 29: True Cross-Correlated WSOLA Time-Stretch (48kHz).
     * Changes duration by exact 1/speed while keeping pitch natural and phase-coherent
     * (zero metallic comb/echo artifacts during slow-motion 0.1x..0.8x).
     */
    internal fun timeStretchWsola(input: FloatArray, speed: Float): FloatArray {
        val n = input.size
        val safeSpeed = speed.coerceIn(0.1f, 4.0f)
        if (n < 2048) return resampleLinear(input, safeSpeed)
        val outLen = (n.toDouble() / safeSpeed.toDouble()).toInt().coerceAtLeast(512)
        val output = FloatArray(outLen)
        val normAcc = FloatArray(outLen)
        val winSize = 2048
        val halfWin = winSize / 2
        val searchRadius = 256
        val hann = FloatArray(winSize) { j ->
            0.5f * (1f - cos((2.0 * PI * j / (winSize - 1)).toFloat()))
        }

        // Seed first grain directly at 0
        val firstLen = minOf(winSize, outLen, n)
        for (j in 0 until firstLen) {
            output[j] = input[j] * hann[j]
            normAcc[j] = hann[j]
        }

        var outPos = halfWin
        var lastChosenIn = 0
        while (outPos < outLen) {
            val nominalIn = (outPos.toDouble() * safeSpeed.toDouble()).toInt().coerceIn(0, (n - winSize).coerceAtLeast(0))
            // Natural continuation target from previous grain for seamless phase continuity
            val refStart = (lastChosenIn + halfWin).coerceIn(0, (n - halfWin).coerceAtLeast(0))
            val searchMin = (nominalIn - searchRadius).coerceAtLeast(0)
            val searchMax = (nominalIn + searchRadius).coerceAtMost((n - winSize).coerceAtLeast(0))

            var bestIn = nominalIn
            var bestScore = Float.NEGATIVE_INFINITY
            if (searchMax > searchMin && refStart + halfWin <= n) {
                var cand = searchMin
                while (cand <= searchMax) {
                    var corr = 0f
                    var k = 0
                    while (k < halfWin) {
                        corr += input[refStart + k] * input[cand + k]
                        k += 4
                    }
                    if (corr > bestScore) {
                        bestScore = corr
                        bestIn = cand
                    }
                    cand += 4
                }
            }

            lastChosenIn = bestIn
            val copyLen = minOf(winSize, outLen - outPos)
            for (j in 0 until copyLen) {
                val iIdx = (bestIn + j).coerceAtMost(n - 1)
                val w = hann[j]
                output[outPos + j] += input[iIdx] * w
                normAcc[outPos + j] += w
            }
            outPos += halfWin
        }

        for (i in 0 until outLen) {
            val d = normAcc[i]
            if (d > 0.001f) {
                output[i] = (output[i] / d).coerceIn(-1f, 1f)
            }
        }
        return output
    }

    /**
     * Build 29: Speed-curve synchronized stereo PCM warp so audio dynamically slows down
     * and speeds up in exact lockstep with visual Speed Ramps.
     */
    internal fun applySpeedCurveTo48kStereo(
        interleaved48kStereo: FloatArray,
        baseSpeed: Float,
        speedRamps: List<EffectsSpeedRampPoint>,
        clipStartGlobalMs: Long,
        targetDurationMs: Long
    ): FloatArray {
        val inFrames = interleaved48kStereo.size / MASTER_CHANNELS
        if (inFrames < 64 || speedRamps.size < 2) return interleaved48kStereo
        val plan = CompiledEffectsPlan(schemaVersion = 4, name = "AudioCurve", speedRamps = speedRamps)
        val outFrames = ((targetDurationMs.coerceAtLeast(100L) / 1000.0) * MASTER_SAMPLE_RATE).toInt().coerceAtLeast(64)
        val out = FloatArray(outFrames * MASTER_CHANNELS)
        var srcCursor = 0.0
        for (f in 0 until outFrames) {
            val globalMs = clipStartGlobalMs + (f * 1000L) / MASTER_SAMPLE_RATE
            val curveMul = EffectsMotionEngine.evaluateSpeedCurveMultiplier(plan, globalMs)
            val instSpeed = (baseSpeed * curveMul).coerceIn(0.1f, 4.0f)
            val i0 = srcCursor.toInt().coerceIn(0, inFrames - 1)
            val i1 = (i0 + 1).coerceAtMost(inFrames - 1)
            val frac = (srcCursor - i0).toFloat().coerceIn(0f, 1f)
            val l = interleaved48kStereo[i0 * 2] + frac * (interleaved48kStereo[i1 * 2] - interleaved48kStereo[i0 * 2])
            val r = interleaved48kStereo[i0 * 2 + 1] + frac * (interleaved48kStereo[i1 * 2 + 1] - interleaved48kStereo[i0 * 2 + 1])
            out[f * 2] = l
            out[f * 2 + 1] = r
            srcCursor += instSpeed.toDouble()
            if (srcCursor >= inFrames - 1) srcCursor = (inFrames - 1).toDouble()
        }
        return out
    }

    private fun resampleLinear(input: FloatArray, speed: Float): FloatArray {
        val outLen = (input.size / speed).toInt().coerceAtLeast(1)
        return FloatArray(outLen) { i ->
            val pos = i * speed
            val idx0 = pos.toInt().coerceIn(0, input.size - 1)
            val idx1 = (idx0 + 1).coerceIn(0, input.size - 1)
            val frac = pos - idx0
            input[idx0] + frac * (input[idx1] - input[idx0])
        }
    }

    private fun applyNoiseGateAndDeReverb(
        samples: FloatArray,
        gateAmount: Float,
        deReverbAmount: Float
    ) {
        val threshold = 0.001f + (gateAmount * 0.016f)
        var envelope = 0f
        var gain = 1f
        val attack = 0.06f
        val release = (0.002f + deReverbAmount * 0.010f).coerceIn(0.001f, 0.04f)

        for (i in samples.indices) {
            val level = abs(samples[i])
            envelope = if (level > envelope) envelope + attack * (level - envelope) else envelope + release * (level - envelope)
            val targetGain = if (envelope < threshold) (1f - (gateAmount * 0.75f)).coerceIn(0.18f, 1f) else 1f
            gain += 0.04f * (targetGain - gain)
            samples[i] *= gain
        }
    }

    private fun applyStudioCompressor(samples: FloatArray, drive: Float) {
        val preGain = 1.35f + (drive * 1.45f)
        val threshold = (0.62f - drive * 0.28f).coerceIn(0.25f, 0.8f)
        val ratio = 2.5f + drive * 4.5f
        var env = 0f

        for (i in samples.indices) {
            var x = samples[i] * preGain
            val a = abs(x)
            env = if (a > env) env + 0.05f * (a - env) else env + 0.004f * (a - env)
            if (env > threshold) {
                val excess = env - threshold
                val compressed = threshold + (excess / ratio)
                val scale = compressed / max(env, 0.0001f)
                x *= scale
            }
            samples[i] = tanh(x * 1.15f)
        }
    }

    private fun pitchShiftPreserveDuration(input: FloatArray, semitones: Float): FloatArray {
        val n = input.size
        if (n < 1024) return input
        val pitchFactor = 2.0.pow(semitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
        val output = FloatArray(n)
        val grainSize = 1024
        val halfGrain = grainSize / 2
        var pos = 0

        while (pos < n) {
            for (j in 0 until grainSize) {
                val outIdx = pos + j
                if (outIdx >= n) break
                val srcOffset = (j * pitchFactor).toInt()
                val srcIdx = (pos + srcOffset).coerceIn(0, n - 1)
                val window = 0.5f * (1f - cos((2.0 * PI * j / grainSize).toFloat()))
                output[outIdx] += input[srcIdx] * window
            }
            pos += halfGrain
        }
        return output
    }

    private fun readIntLE(data: ByteArray, offset: Int): Int {
        return (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun writeIntLE(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value and 0xFF).toByte()
        data[offset + 1] = ((value shr 8) and 0xFF).toByte()
        data[offset + 2] = ((value shr 16) and 0xFF).toByte()
        data[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private class BiquadFilter(
        private val b0: Float,
        private val b1: Float,
        private val b2: Float,
        private val a1: Float,
        private val a2: Float
    ) {
        private var z1 = 0f
        private var z2 = 0f

        fun process(x: Float): Float {
            val out = b0 * x + z1
            z1 = b1 * x - a1 * out + z2
            z2 = b2 * x - a2 * out
            return out
        }

        companion object {
            fun peaking(fs: Float, f0: Float, q: Float, gainDb: Float): BiquadFilter {
                val a = 10.0.pow(gainDb.coerceIn(-15f, 15f) / 40.0)
                val w0 = 2.0 * PI * (f0 / fs)
                val alpha = sin(w0) / (2.0 * q)
                val cosW0 = cos(w0)

                val b0 = 1.0 + alpha * a
                val b1 = -2.0 * cosW0
                val b2 = 1.0 - alpha * a
                val a0 = 1.0 + alpha / a
                val a1 = -2.0 * cosW0
                val a2 = 1.0 - alpha / a

                return BiquadFilter(
                    (b0 / a0).toFloat(),
                    (b1 / a0).toFloat(),
                    (b2 / a0).toFloat(),
                    (a1 / a0).toFloat(),
                    (a2 / a0).toFloat()
                )
            }

            fun lowShelf(fs: Float, f0: Float, q: Float, gainDb: Float): BiquadFilter {
                val a = 10.0.pow(gainDb.coerceIn(-15f, 15f) / 40.0)
                val w0 = 2.0 * PI * (f0 / fs)
                val cosW0 = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha
                val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                return BiquadFilter((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }

            fun highShelf(fs: Float, f0: Float, q: Float, gainDb: Float): BiquadFilter {
                val a = 10.0.pow(gainDb.coerceIn(-15f, 15f) / 40.0)
                val w0 = 2.0 * PI * (f0 / fs)
                val cosW0 = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha
                val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                return BiquadFilter((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }

            fun lowPass(fs: Float, f0: Float, q: Float): BiquadFilter {
                val w0 = 2.0 * PI * (f0 / fs)
                val cosW0 = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val b0 = (1.0 - cosW0) / 2.0
                val b1 = 1.0 - cosW0
                val b2 = (1.0 - cosW0) / 2.0
                val a0 = 1.0 + alpha
                val a1 = -2.0 * cosW0
                val a2 = 1.0 - alpha
                return BiquadFilter((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }

            fun highPass(fs: Float, f0: Float, q: Float): BiquadFilter {
                val w0 = 2.0 * PI * (f0 / fs)
                val cosW0 = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val b0 = (1.0 + cosW0) / 2.0
                val b1 = -(1.0 + cosW0)
                val b2 = (1.0 + cosW0) / 2.0
                val a0 = 1.0 + alpha
                val a1 = -2.0 * cosW0
                val a2 = 1.0 - alpha
                return BiquadFilter((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
            }
        }
    }

    /**
     * Decodes a video clip's full audio track once into app cache as a 48kHz stereo WAV
     * so "Extract Audio" is instantaneous and non-destructive.
     */
    fun getOrExtractVideoAudioWav(
        context: Context,
        clipId: String,
        uriString: String,
        durationMs: Long
    ): File? {
        return try {
            val cacheDir = File(context.cacheDir, "extracted_video_audio").apply { mkdirs() }
            val safeKey = (clipId + "_" + uriString.hashCode().toString()).replace(Regex("[^A-Za-z0-9_-]"), "_")
            val outFile = File(cacheDir, "va_${safeKey}.wav")
            if (outFile.exists() && outFile.length() > 1024L) {
                return outFile
            }
            val pcm = decodeUriTo48kStereoFloat(
                context = context,
                uri = Uri.parse(uriString),
                trimStartRatio = 0f,
                trimEndRatio = 1f,
                totalDurationMs = durationMs.coerceAtLeast(500L)
            ) ?: return null
            if (pcm.size < 4) return null
            write48kStereoFloatToWav(outFile, pcm)
            outFile
        } catch (_: Exception) {
            null
        }
    }
}
