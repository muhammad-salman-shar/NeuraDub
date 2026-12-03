package com.neurasamu.build.neura_dub.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RecordedTakeResult(
    val wavPath: String,
    val durationMs: Long,
    val hadBufferUnderrun: Boolean,
    val estimatedLatencyMs: Long
)

/**
 * Natural System-Grade 48kHz 16-bit Mono Linear PCM Recorder:
 * - Uses AudioSource.CAMCORDER (clean wideband mic preamp without telephony AEC/tin-can processing),
 *   with MIC / DEFAULT fallback.
 * - Explicitly disables OEM AcousticEchoCanceler, NoiseSuppressor, and AGC on the capture session.
 * - Captures untouched 16-bit linear PCM (zero tanh/saturation distortion) and applies only a
 *   transparent linear peak leveler if peak is low, matching native phone Voice Recorder clarity.
 */
class StudioAudioRecorder(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 48000
        const val CHANNELS = 1
        const val PEAK_INTERVAL_MS = 50L
        const val DEFAULT_LATENCY_ESTIMATE_MS = 45L
    }

    private val isRecording = AtomicBoolean(false)
    private var recordJob: Job? = null
    private var activeFile: File? = null

    @Volatile
    private var warmedRecorder: AudioRecord? = null

    @Volatile
    private var hadUnderrunFlag: Boolean = false

    @Volatile
    private var recordedFramesCount: Long = 0L

    fun isMicWarmed(): Boolean = warmedRecorder?.state == AudioRecord.STATE_INITIALIZED

    fun estimatedRoundTripLatencyMs(): Long = DEFAULT_LATENCY_ESTIMATE_MS

    @SuppressLint("MissingPermission")
    suspend fun warmUp(): Boolean = withContext(Dispatchers.IO) {
        if (isMicWarmed()) return@withContext true
        releaseWarmUp()

        val min16 = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val buf16 = (if (min16 > 0) min16 * 4 else 16384).coerceAtLeast(16384)
        val rec16 = createCleanAudioRecord(SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, buf16)
        if (rec16 != null) {
            warmedRecorder = rec16
            return@withContext true
        }
        false
    }

    fun cancelRecording() {
        isRecording.set(false)
        recordJob?.cancel()
        recordJob = null
        val staleFile = activeFile
        activeFile = null
        recordedFramesCount = 0L
        hadUnderrunFlag = false
        try {
            if (staleFile != null && staleFile.exists()) {
                staleFile.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun releaseWarmUp() {
        if (isRecording.get()) return
        val rec = warmedRecorder
        warmedRecorder = null
        if (rec != null) {
            try { rec.release() } catch (_: Exception) {}
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        projectId: String,
        scope: CoroutineScope,
        onLivePeak50ms: (peak: Float, elapsedMs: Long) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        if (isRecording.get()) return true

        val rec = warmedRecorder ?: run {
            val min16 = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val buf16 = (if (min16 > 0) min16 * 4 else 16384).coerceAtLeast(16384)
            createCleanAudioRecord(SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, buf16)
        }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            onError("Microphone could not be initialized")
            return false
        }
        warmedRecorder = null

        val dubDir = File(context.filesDir, "dubs/$projectId").apply { mkdirs() }
        val outFile = File(dubDir, "rec_${System.currentTimeMillis()}.wav")
        activeFile = outFile
        hadUnderrunFlag = false
        recordedFramesCount = 0L
        isRecording.set(true)

        val chunkFrames = 960 // 20ms at 48kHz

        recordJob = scope.launch(Dispatchers.IO) {
            var totalAudioBytes = 0L
            val preallocShort = ShortArray(chunkFrames)
            val preallocBytes = ByteArray(chunkFrames * 2)

            var sumSqWindow = 0.0
            var countWindow = 0
            var lastPeakEmitMs = System.currentTimeMillis()
            var lastReadEndMs = System.currentTimeMillis()

            try {
                FileOutputStream(outFile).use { fos ->
                    fos.write(ByteArray(44))
                    rec.startRecording()

                    while (isActive && isRecording.get()) {
                        val readFrames = rec.read(preallocShort, 0, chunkFrames)
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastReadEndMs > 150L && recordedFramesCount > 0L) {
                            hadUnderrunFlag = true
                        }
                        lastReadEndMs = nowMs

                        if (readFrames > 0) {
                            for (i in 0 until readFrames) {
                                val s = preallocShort[i].toInt()
                                val norm = s / 32768.0
                                sumSqWindow += norm * norm
                                countWindow++
                                preallocBytes[i * 2] = (s and 0xFF).toByte()
                                preallocBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                            }

                            val bytesToWrite = readFrames * 2
                            fos.write(preallocBytes, 0, bytesToWrite)
                            totalAudioBytes += bytesToWrite
                            recordedFramesCount += readFrames

                            if (nowMs - lastPeakEmitMs >= PEAK_INTERVAL_MS) {
                                lastPeakEmitMs = nowMs
                                val elapsedMs = (recordedFramesCount * 1000L) / SAMPLE_RATE
                                val emitRms = if (countWindow > 0) sqrt(sumSqWindow / countWindow).toFloat() else 0f
                                sumSqWindow = 0.0
                                countWindow = 0
                                onLivePeak50ms(emitRms, elapsedMs)
                            }
                        } else if (readFrames < 0) {
                            hadUnderrunFlag = true
                        }
                    }
                    fos.flush()
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    onError("Recording interrupted")
                }
            } finally {
                try {
                    if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        rec.stop()
                    }
                } catch (_: Exception) {
                }
                try {
                    rec.release()
                } catch (_: Exception) {
                }
                writeWavHeader(outFile, totalAudioBytes, SAMPLE_RATE, CHANNELS, 16)
                linearLevelRecordedWav(outFile)
            }
        }
        return true
    }

    suspend fun stopRecording(): RecordedTakeResult? {
        if (!isRecording.getAndSet(false)) {
            return null
        }
        try {
            recordJob?.join()
        } catch (_: Exception) {
        }
        recordJob = null
        val saved = activeFile
        val durMs = ((recordedFramesCount * 1000L) / SAMPLE_RATE).coerceAtLeast(0L)
        return if (saved != null && saved.exists() && saved.length() > 44L && durMs >= 120L) {
            RecordedTakeResult(
                wavPath = saved.absolutePath,
                durationMs = durMs,
                hadBufferUnderrun = hadUnderrunFlag,
                estimatedLatencyMs = DEFAULT_LATENCY_ESTIMATE_MS
            )
        } else {
            try { saved?.delete() } catch (_: Exception) {}
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun createCleanAudioRecord(
        sampleRate: Int,
        encoding: Int,
        bufferSizeBytes: Int
    ): AudioRecord? {
        // CAMCORDER uses wideband natural mic preamp without telephony AEC/tin-can coloration
        val sources = listOf(
            MediaRecorder.AudioSource.CAMCORDER,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.DEFAULT
        )
        for (src in sources) {
            try {
                val rec = AudioRecord(src, sampleRate, AudioFormat.CHANNEL_IN_MONO, encoding, bufferSizeBytes)
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    disableMetallicHardwareEffects(rec.audioSessionId)
                    return rec
                }
                rec.release()
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun disableMetallicHardwareEffects(sessionId: Int) {
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(sessionId)?.let { aec ->
                    aec.enabled = false
                    aec.release()
                }
            }
        } catch (_: Exception) {}
        try {
            if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(sessionId)?.let { ns ->
                    ns.enabled = false
                    ns.release()
                }
            }
        } catch (_: Exception) {}
        try {
            if (AutomaticGainControl.isAvailable()) {
                AutomaticGainControl.create(sessionId)?.let { agc ->
                    agc.enabled = false
                    agc.release()
                }
            }
        } catch (_: Exception) {}
    }

    /**
     * Purely linear, zero-distortion peak leveling (NO tanh, NO clipping).
     * Only gently lifts genuinely quiet takes up to -1.5 dBFS (0.84) with max 2.0x linear gain.
     */
    private fun linearLevelRecordedWav(file: File) {
        if (!file.exists() || file.length() <= 44L) return
        try {
            val allBytes = file.readBytes()
            val sampleCount = (allBytes.size - 44) / 2
            if (sampleCount <= 0) return

            var maxAbs = 0
            for (i in 0 until sampleCount) {
                val idx = 44 + i * 2
                val lo = allBytes[idx].toInt() and 0xFF
                val hi = allBytes[idx + 1].toInt()
                val a = abs((hi shl 8) or lo)
                if (a > maxAbs) maxAbs = a
            }
            val peakNorm = maxAbs / 32768f
            // Leave already-healthy takes 100% bit-for-bit untouched
            if (peakNorm < 0.015f || peakNorm >= 0.72f) return
            val gain = (0.84f / peakNorm).coerceIn(1.0f, 2.0f)
            if (gain <= 1.05f) return

            for (i in 0 until sampleCount) {
                val idx = 44 + i * 2
                val lo = allBytes[idx].toInt() and 0xFF
                val hi = allBytes[idx + 1].toInt()
                val raw = (hi shl 8) or lo
                val outS = (raw * gain).roundToInt().coerceIn(-32767, 32767)
                allBytes[idx] = (outS and 0xFF).toByte()
                allBytes[idx + 1] = ((outS shr 8) and 0xFF).toByte()
            }
            file.writeBytes(allBytes)
        } catch (_: Exception) {
        }
    }

    private fun writeWavHeader(
        file: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        if (!file.exists()) return
        try {
            val totalDataLen = totalAudioLen + 36L
            val byteRate = (sampleRate * channels * bitsPerSample / 8).toLong()
            val header = ByteArray(44)
            header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xff).toByte()
            header[5] = ((totalDataLen shr 8) and 0xff).toByte()
            header[6] = ((totalDataLen shr 16) and 0xff).toByte()
            header[7] = ((totalDataLen shr 24) and 0xff).toByte()
            header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
            header[16] = 16; header[20] = 1
            header[22] = channels.toByte()
            header[24] = (sampleRate and 0xff).toByte()
            header[25] = ((sampleRate shr 8) and 0xff).toByte()
            header[26] = ((sampleRate shr 16) and 0xff).toByte()
            header[27] = ((sampleRate shr 24) and 0xff).toByte()
            header[28] = (byteRate and 0xff).toByte()
            header[29] = ((byteRate shr 8) and 0xff).toByte()
            header[30] = ((byteRate shr 16) and 0xff).toByte()
            header[31] = ((byteRate shr 24) and 0xff).toByte()
            header[32] = (channels * bitsPerSample / 8).toByte()
            header[34] = bitsPerSample.toByte()
            header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
            header[40] = (totalAudioLen and 0xff).toByte()
            header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
            header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
            header[43] = ((totalAudioLen shr 24) and 0xff).toByte()
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write(header)
            }
        } catch (_: Exception) {
        }
    }
}
