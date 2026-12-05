package com.neurasamu.build.neura_dub.audio

import android.content.Context
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Zero-asset, 100% offline procedural 48kHz stereo 16-bit PCM WAV SFX synthesizer.
 * Generates CapCut-grade transition & drop sound effects on-the-fly with disk caching.
 */
object ProceduralSfxSynthesizer {

    private const val SAMPLE_RATE = 48_000
    private const val CHANNELS = 2
    private const val MAX_CACHE_FILES = 48

    val SUPPORTED_ASSETS = setOf(
        "whoosh", "whoosh_heavy", "whoosh_fast",
        "riser", "cinematic_riser",
        "bass_drop", "sub_boom", "cinematic_boom",
        "hit", "impact_hit", "punch_hit",
        "glitch_zap", "digital_glitch",
        "camera_shutter", "flash_snap",
        "tape_stop", "vinyl_stop",
        "heartbeat"
    )

    fun normalizeAsset(raw: String): String {
        val tok = raw.trim().lowercase().replace('-', '_').replace(' ', '_')
            .removePrefix("sfx_")
        return when (tok) {
            "whoosh", "swish", "whip", "whip_whoosh" -> "whoosh"
            "whoosh_heavy", "deep_whoosh", "heavy_whoosh" -> "whoosh_heavy"
            "whoosh_fast", "quick_whoosh", "fast_whoosh" -> "whoosh_fast"
            "riser", "build_up", "buildup", "sweep_up" -> "riser"
            "cinematic_riser", "tension_riser", "epic_riser" -> "cinematic_riser"
            "bass_drop", "drop", "bass_boom", "808_drop" -> "bass_drop"
            "sub_boom", "sub_drop", "cinematic_boom", "boom" -> "sub_boom"
            "hit", "impact", "impact_hit", "slam" -> "impact_hit"
            "punch_hit", "punch", "thump" -> "punch_hit"
            "glitch_zap", "glitch", "zap", "digital_glitch", "electric_zap" -> "glitch_zap"
            "camera_shutter", "shutter", "camera_click", "flash_snap", "snap" -> "camera_shutter"
            "tape_stop", "vinyl_stop", "vinyl_brake", "record_scratch" -> "tape_stop"
            "heartbeat", "heart_beat", "pulse_thump" -> "heartbeat"
            else -> "whoosh"
        }
    }

    fun defaultDurationMs(asset: String): Long = when (normalizeAsset(asset)) {
        "whoosh_fast" -> 380L
        "whoosh" -> 650L
        "whoosh_heavy" -> 950L
        "riser" -> 1600L
        "cinematic_riser" -> 2200L
        "bass_drop", "sub_boom" -> 1250L
        "impact_hit" -> 750L
        "punch_hit" -> 420L
        "glitch_zap" -> 480L
        "camera_shutter" -> 260L
        "tape_stop" -> 850L
        "heartbeat" -> 900L
        else -> 650L
    }

    /**
     * Synthesizes (or returns cached) 48kHz stereo WAV file for the requested SFX asset.
     */
    fun getOrSynthesizeWav(
        context: Context,
        asset: String,
        durationMs: Long,
        pitchSemitones: Float = 0f
    ): File? {
        return try {
            val norm = normalizeAsset(asset)
            val safeDurMs = durationMs.coerceIn(140L, 5_000L)
            val pitchQ = (pitchSemitones.coerceIn(-12f, 12f) * 2f).roundToInt() / 2f
            val dir = File(context.cacheDir, "neuradub_sfx").apply { mkdirs() }
            val key = "sfx_${norm}_${safeDurMs}ms_p${(pitchQ * 10).roundToInt()}.wav"
            val target = File(dir, key)
            if (target.exists() && target.length() > 100L) {
                return target
            }

            pruneCacheIfNeeded(dir)
            val pcm = renderStereoPcm(norm, safeDurMs, pitchQ)
            val tmp = File(dir, "$key.tmp")
            writeWavFile(tmp, pcm)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            target
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Pure-Kotlin stereo PCM generator (public for unit tests).
     * Returns interleaved L/R float samples in [-1f, 1f].
     */
    fun renderStereoPcm(
        asset: String,
        durationMs: Long,
        pitchSemitones: Float = 0f
    ): FloatArray {
        val norm = normalizeAsset(asset)
        val safeDurMs = durationMs.coerceIn(140L, 5_000L)
        val totalFrames = ((safeDurMs * SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(1024)
        val out = FloatArray(totalFrames * CHANNELS)
        val pitchMul = 2.0.pow(pitchSemitones.coerceIn(-12f, 12f) / 12.0)
        val rng = Random(norm.hashCode() * 31 + safeDurMs.toInt())

        // Simple 1-pole / biquad filter state
        var lpL = 0.0
        var lpR = 0.0
        var hpPrevIn = 0.0
        var hpOut = 0.0
        var phase1 = 0.0
        var phase2 = 0.0
        var phase3 = 0.0
        val durSec = totalFrames.toDouble() / SAMPLE_RATE.toDouble()

        for (i in 0 until totalFrames) {
            val u = i.toDouble() / totalFrames.toDouble()
            val t = i.toDouble() / SAMPLE_RATE.toDouble()
            var l = 0.0
            var r = 0.0

            when (norm) {
                "whoosh", "whoosh_heavy", "whoosh_fast" -> {
                    val heavy = norm == "whoosh_heavy"
                    val peakPos = if (norm == "whoosh_fast") 0.35 else 0.48
                    val env = if (u < peakPos) {
                        (u / peakPos).pow(1.6)
                    } else {
                        ((1.0 - u) / (1.0 - peakPos)).coerceAtLeast(0.0).pow(2.1)
                    }
                    val white = rng.nextDouble() * 2.0 - 1.0
                    val cutoffHz = ((if (heavy) 180.0 else 320.0) + env * (if (heavy) 2200.0 else 4200.0)) * pitchMul
                    val alpha = (2.0 * PI * cutoffHz / SAMPLE_RATE).coerceIn(0.005, 0.85)
                    lpL += alpha * (white - lpL)
                    lpR += (alpha * 0.92) * (white - lpR)

                    val bodyFreq = ((if (heavy) 95.0 else 150.0) * (1.25 - 0.65 * u)) * pitchMul
                    phase1 += 2.0 * PI * bodyFreq / SAMPLE_RATE
                    val body = sin(phase1) * env * (if (heavy) 0.55 else 0.30)

                    val pan = (u * 2.0 - 1.0) * 0.65 // Sweeps left -> right
                    val gainL = ((1.0 - pan) * 0.5).coerceIn(0.15, 1.0)
                    val gainR = ((1.0 + pan) * 0.5).coerceIn(0.15, 1.0)
                    l = (lpL * env * 1.35 + body) * gainL
                    r = (lpR * env * 1.35 + body) * gainR
                }

                "riser", "cinematic_riser" -> {
                    val cinematic = norm == "cinematic_riser"
                    val env = u.pow(2.2) * if (u > 0.94) ((1.0 - u) / 0.06).coerceIn(0.0, 1.0) else 1.0
                    val startHz = if (cinematic) 75.0 else 110.0
                    val endHz = if (cinematic) 980.0 else 1350.0
                    val freq = (startHz * (endHz / startHz).pow(u.pow(1.35))) * pitchMul
                    phase1 += 2.0 * PI * freq / SAMPLE_RATE
                    phase2 += 2.0 * PI * (freq * 1.503) / SAMPLE_RATE
                    phase3 += 2.0 * PI * (freq * 0.5) / SAMPLE_RATE

                    val saw1 = 2.0 * ((phase1 / (2.0 * PI)) % 1.0) - 1.0
                    val tone = (sin(phase1) * 0.55 + saw1 * 0.28 + sin(phase2) * 0.22 + sin(phase3) * 0.30)
                    val white = rng.nextDouble() * 2.0 - 1.0
                    val hpAlpha = 0.88 - 0.35 * u
                    hpOut = hpAlpha * (hpOut + white - hpPrevIn)
                    hpPrevIn = white

                    val shimmer = sin(2.0 * PI * (4.0 + 18.0 * u) * t) * 0.12
                    val sig = (tone * 0.65 + hpOut * 0.55) * env * (1.0 + shimmer)
                    val width = sin(2.0 * PI * 3.5 * t) * 0.25
                    l = sig * (0.85 - width)
                    r = sig * (0.85 + width)
                }

                "bass_drop", "sub_boom" -> {
                    val isSub = norm == "sub_boom"
                    val freq = (if (isSub) {
                        34.0 + 95.0 * exp(-t * 9.5)
                    } else {
                        38.0 + 135.0 * exp(-t * 11.0)
                    }) * pitchMul
                    phase1 += 2.0 * PI * freq / SAMPLE_RATE
                    phase2 += 2.0 * PI * (freq * 2.0) / SAMPLE_RATE

                    val attack = (t / 0.004).coerceIn(0.0, 1.0)
                    val decay = exp(-t * (if (isSub) 2.6 else 3.2))
                    val transient = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 55.0) * 0.55
                    val sub = (sin(phase1) * 0.95 + sin(phase2) * 0.25) * attack * decay
                    val saturated = tanh((sub + transient) * 1.65)
                    l = saturated * 0.94
                    r = saturated * 0.94
                }

                "impact_hit", "punch_hit" -> {
                    val punch = norm == "punch_hit"
                    val freq = (if (punch) 58.0 + 170.0 * exp(-t * 24.0) else 44.0 + 190.0 * exp(-t * 16.0)) * pitchMul
                    phase1 += 2.0 * PI * freq / SAMPLE_RATE
                    val bodyEnv = exp(-t * (if (punch) 9.5 else 5.2))
                    val crackEnv = exp(-t * 36.0)
                    val white = rng.nextDouble() * 2.0 - 1.0
                    lpL += 0.22 * (white - lpL)
                    lpR += 0.19 * (white - lpR)

                    val metalFreq = 310.0 * pitchMul
                    phase2 += 2.0 * PI * metalFreq / SAMPLE_RATE
                    val metal = sin(phase2) * exp(-t * 11.0) * (if (punch) 0.10 else 0.26)
                    val body = sin(phase1) * bodyEnv * 0.95
                    l = tanh((body + lpL * crackEnv * 1.3 + metal) * 1.55)
                    r = tanh((body + lpR * crackEnv * 1.3 - metal * 0.7) * 1.55)
                }

                "glitch_zap" -> {
                    val slice = ((t * 28.0).toInt())
                    val gate = if (slice % 3 == 0 || slice % 5 == 0) 1.0 else 0.28
                    val carrierHz = (240.0 + ((slice * 173) % 900) + 600.0 * (1.0 - u)) * pitchMul
                    val modHz = (85.0 + ((slice * 97) % 320)) * pitchMul
                    phase1 += 2.0 * PI * carrierHz / SAMPLE_RATE
                    phase2 += 2.0 * PI * modHz / SAMPLE_RATE
                    val fm = sin(phase1 + sin(phase2) * 4.5)
                    // 4-bit crunch quantization
                    val quant = (fm * 7.0).roundToInt() / 7.0
                    val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.35
                    val env = (1.0 - u).pow(0.75) * gate
                    val sig = (quant * 0.8 + noise) * env
                    l = if (slice % 2 == 0) sig else sig * 0.55
                    r = if (slice % 2 == 1) sig else sig * 0.55
                }

                "camera_shutter" -> {
                    val c1 = exp(-abs(t - 0.012) * 260.0)
                    val c2 = exp(-abs(t - 0.082) * 220.0) * 0.75
                    val white = rng.nextDouble() * 2.0 - 1.0
                    hpOut = 0.78 * (hpOut + white - hpPrevIn)
                    hpPrevIn = white
                    phase1 += 2.0 * PI * (1850.0 * pitchMul) / SAMPLE_RATE
                    val mech = (hpOut * 0.85 + sin(phase1) * 0.35) * (c1 + c2)
                    l = mech
                    r = mech * 0.96
                }

                "tape_stop" -> {
                    val speedFrac = (1.0 - u.pow(1.4)).coerceAtLeast(0.03)
                    val freq = (320.0 * speedFrac) * pitchMul
                    phase1 += 2.0 * PI * freq / SAMPLE_RATE
                    phase2 += 2.0 * PI * (freq * 1.498) / SAMPLE_RATE
                    val env = (1.0 - u.pow(2.5)).coerceIn(0.0, 1.0)
                    val sig = tanh((sin(phase1) * 0.65 + sin(phase2) * 0.35) * 1.4) * env * 0.85
                    l = sig
                    r = sig * 0.92
                }

                "heartbeat" -> {
                    val beat1 = exp(-((t - 0.04).coerceAtLeast(0.0)) * 18.0) * (if (t >= 0.03) 1.0 else 0.0)
                    val beat2 = exp(-((t - 0.28).coerceAtLeast(0.0)) * 20.0) * (if (t >= 0.27) 0.78 else 0.0)
                    val freq = (48.0 + 36.0 * (beat1 + beat2)) * pitchMul
                    phase1 += 2.0 * PI * freq / SAMPLE_RATE
                    val sig = tanh(sin(phase1) * (beat1 + beat2) * 1.8)
                    l = sig * 0.95
                    r = sig * 0.95
                }
            }

            // Anti-click 4ms edge fades
            val edgeFadeSec = 0.004.coerceAtMost(durSec * 0.15)
            val edgeGain = when {
                t < edgeFadeSec -> t / edgeFadeSec
                durSec - t < edgeFadeSec -> ((durSec - t) / edgeFadeSec).coerceAtLeast(0.0)
                else -> 1.0
            }

            out[i * 2] = tanh(l * edgeGain).toFloat().coerceIn(-0.98f, 0.98f)
            out[i * 2 + 1] = tanh(r * edgeGain).toFloat().coerceIn(-0.98f, 0.98f)
        }
        return out
    }

    private fun writeWavFile(file: File, interleavedStereo: FloatArray) {
        val numSamples = interleavedStereo.size
        val dataBytes = numSamples * 2
        val byteRate = SAMPLE_RATE * CHANNELS * 2
        val blockAlign = CHANNELS * 2

        BufferedOutputStream(FileOutputStream(file), 32_768).use { bos ->
            fun writeAscii(s: String) = bos.write(s.toByteArray(Charsets.US_ASCII))
            fun writeIntLE(v: Int) {
                bos.write(v and 0xFF)
                bos.write((v ushr 8) and 0xFF)
                bos.write((v ushr 16) and 0xFF)
                bos.write((v ushr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                bos.write(v and 0xFF)
                bos.write((v ushr 8) and 0xFF)
            }

            writeAscii("RIFF")
            writeIntLE(36 + dataBytes)
            writeAscii("WAVE")
            writeAscii("fmt ")
            writeIntLE(16)
            writeShortLE(1) // PCM
            writeShortLE(CHANNELS)
            writeIntLE(SAMPLE_RATE)
            writeIntLE(byteRate)
            writeShortLE(blockAlign)
            writeShortLE(16)
            writeAscii("data")
            writeIntLE(dataBytes)

            for (i in 0 until numSamples) {
                val s = (interleavedStereo[i].coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
                bos.write(s and 0xFF)
                bos.write((s ushr 8) and 0xFF)
            }
            bos.flush()
        }
    }

    private fun pruneCacheIfNeeded(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".wav") } ?: return
        if (files.size <= MAX_CACHE_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHE_FILES + 8)
            .forEach { runCatching { it.delete() } }
    }
}
