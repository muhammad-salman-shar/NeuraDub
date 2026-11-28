package com.neurasamu.build.neura_dub.audio

import android.content.Context
import com.neurasamu.build.neura_dub.model.EditSnapshot
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

object StudioDspEngine {

    /**
     * Renders a playable WAV file according to whether Enhance Engine is ON or OFF.
     * When enhanceEngineEnabled == false, outputs clean Normal (Raw) audio.
     * When enhanceEngineEnabled == true, runs Noise Gate, De-Reverb, 5-Band EQ, Limiter & Pitch Shift.
     */
    fun renderProcessedWav(
        context: Context,
        sourceWavPath: String,
        snapshot: EditSnapshot
    ): File? {
        val srcFile = File(sourceWavPath)
        if (!srcFile.exists() || srcFile.length() <= 44L) return null

        // Normal Mode: return original raw mic WAV directly
        if (!snapshot.enhanceEngineEnabled) {
            return srcFile
        }

        val sigHash = listOf(
            srcFile.name,
            srcFile.lastModified(),
            snapshot.noiseGate,
            snapshot.deReverb,
            snapshot.eqBass,
            snapshot.eqLowMid,
            snapshot.eqMid,
            snapshot.eqPresence,
            snapshot.eqAir,
            snapshot.compressorDrive,
            snapshot.pitchSemitones
        ).joinToString("_").hashCode()

        val cacheDir = File(context.cacheDir, "dsp_renders").apply { mkdirs() }
        val outFile = File(cacheDir, "enhanced_${abs(sigHash)}.wav")
        if (outFile.exists() && outFile.length() > 44L) {
            return outFile
        }

        return try {
            val rawBytes = srcFile.readBytes()
            if (rawBytes.size <= 44) return srcFile

            val header = rawBytes.copyOfRange(0, 44)
            val sampleRate = readIntLE(header, 24).takeIf { it in 8000..96000 } ?: 44100
            val sampleCount = (rawBytes.size - 44) / 2
            if (sampleCount <= 0) return srcFile

            val samples = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val idx = 44 + i * 2
                val lo = rawBytes[idx].toInt() and 0xFF
                val hi = rawBytes[idx + 1].toInt()
                val s = ((hi shl 8) or lo).toShort()
                samples[i] = s.toFloat() / 32768f
            }

            // 1. Intelligent Noise Gate & Room De-Reverb
            applyNoiseGateAndDeReverb(
                samples = samples,
                gateAmount = snapshot.noiseGate.coerceIn(0f, 1f),
                deReverbAmount = snapshot.deReverb.coerceIn(0f, 1f)
            )

            // 2. 5-Band Biquad Studio EQ
            val f1 = BiquadFilter.lowShelf(sampleRate.toFloat(), 105f, snapshot.eqBass)
            val f2 = BiquadFilter.peaking(sampleRate.toFloat(), 280f, 1.1f, snapshot.eqLowMid)
            val f3 = BiquadFilter.peaking(sampleRate.toFloat(), 1050f, 1.0f, snapshot.eqMid)
            val f4 = BiquadFilter.peaking(sampleRate.toFloat(), 3600f, 1.2f, snapshot.eqPresence)
            val f5 = BiquadFilter.highShelf(sampleRate.toFloat(), 8500f, snapshot.eqAir)

            for (i in samples.indices) {
                var x = samples[i]
                x = f1.process(x)
                x = f2.process(x)
                x = f3.process(x)
                x = f4.process(x)
                x = f5.process(x)
                samples[i] = x
            }

            // 3. Broadcast Compressor & Soft Limiter
            applyStudioCompressorLimiter(
                samples = samples,
                drive = snapshot.compressorDrive.coerceIn(0f, 1f)
            )

            // 4. Duration-Preserving Pitch Shifter (Hero / Villain / Custom)
            val finalSamples = if (abs(snapshot.pitchSemitones) >= 0.15f) {
                pitchShiftPreserveDuration(samples, snapshot.pitchSemitones.coerceIn(-12f, 12f))
            } else {
                samples
            }

            // Encode back to 16-bit PCM WAV
            val outBytes = ByteArray(44 + finalSamples.size * 2)
            System.arraycopy(header, 0, outBytes, 0, 44)
            writeIntLE(outBytes, 4, 36 + finalSamples.size * 2)
            writeIntLE(outBytes, 40, finalSamples.size * 2)

            for (i in finalSamples.indices) {
                val clamped = finalSamples[i].coerceIn(-0.99f, 0.99f)
                val pcm = (clamped * 32767f).toInt().toShort()
                val base = 44 + i * 2
                outBytes[base] = (pcm.toInt() and 0xFF).toByte()
                outBytes[base + 1] = ((pcm.toInt() shr 8) and 0xFF).toByte()
            }

            FileOutputStream(outFile).use { it.write(outBytes) }
            outFile
        } catch (_: Exception) {
            srcFile
        }
    }

    private fun applyNoiseGateAndDeReverb(
        samples: FloatArray,
        gateAmount: Float,
        deReverbAmount: Float
    ) {
        if (gateAmount <= 0.01f && deReverbAmount <= 0.01f) return
        val threshold = 0.004f + (gateAmount * 0.055f)
        var envelope = 0f
        var gain = 1f
        val attack = 0.04f
        val release = (0.0025f + deReverbAmount * 0.012f).coerceIn(0.001f, 0.05f)

        for (i in samples.indices) {
            val level = abs(samples[i])
            envelope = if (level > envelope) {
                envelope + attack * (level - envelope)
            } else {
                envelope + release * (level - envelope)
            }
            val targetGain = if (envelope < threshold) {
                (1f - (gateAmount * 0.92f)).coerceIn(0.04f, 1f)
            } else {
                1f
            }
            gain += 0.03f * (targetGain - gain)
            samples[i] *= gain
        }
    }

    private fun applyStudioCompressorLimiter(samples: FloatArray, drive: Float) {
        val preGain = 1.15f + (drive * 1.45f)
        val threshold = (0.65f - drive * 0.30f).coerceIn(0.25f, 0.8f)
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
            // Smooth studio brickwall limiter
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
                // Hann window for smooth click-free overlap-add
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

            fun lowShelf(fs: Float, f0: Float, gainDb: Float): BiquadFilter {
                val a = 10.0.pow(gainDb.coerceIn(-15f, 15f) / 40.0)
                val w0 = 2.0 * PI * (f0 / fs)
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alpha = sinW0 / 2.0 * sqrt(2.0)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

                val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

                return BiquadFilter(
                    (b0 / a0).toFloat(),
                    (b1 / a0).toFloat(),
                    (b2 / a0).toFloat(),
                    (a1 / a0).toFloat(),
                    (a2 / a0).toFloat()
                )
            }

            fun highShelf(fs: Float, f0: Float, gainDb: Float): BiquadFilter {
                val a = 10.0.pow(gainDb.coerceIn(-15f, 15f) / 40.0)
                val w0 = 2.0 * PI * (f0 / fs)
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alpha = sinW0 / 2.0 * sqrt(2.0)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

                val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

                return BiquadFilter(
                    (b0 / a0).toFloat(),
                    (b1 / a0).toFloat(),
                    (b2 / a0).toFloat(),
                    (a1 / a0).toFloat(),
                    (a2 / a0).toFloat()
                )
            }
        }
    }
}
