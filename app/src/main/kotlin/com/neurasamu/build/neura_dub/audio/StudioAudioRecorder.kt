package com.neurasamu.build.neura_dub.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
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
import kotlin.math.roundToInt
import kotlin.math.sqrt

class StudioAudioRecorder(private val context: Context) {

    private val isRecording = AtomicBoolean(false)
    private var recordJob: Job? = null
    private var activeFile: File? = null

    @SuppressLint("MissingPermission")
    fun startRecording(
        projectId: String,
        scope: CoroutineScope,
        onAmplitude: (Float) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        if (isRecording.get()) return true

        val sampleRate = 44100
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        val bufferSize = (if (minBuf > 0) minBuf * 2 else 4096).coerceAtLeast(4096)

        val recorder = createBestAudioRecord(sampleRate, channelConfig, audioFormat, bufferSize)
        if (recorder == null) {
            onError("Could not initialize microphone")
            return false
        }

        val dubDir = File(context.filesDir, "dubs/$projectId").apply { mkdirs() }
        val outFile = File(dubDir, "dub_take_${System.currentTimeMillis()}.wav")
        activeFile = outFile
        isRecording.set(true)

        recordJob = scope.launch(Dispatchers.IO) {
            var totalAudioBytes = 0L
            try {
                FileOutputStream(outFile).use { fos ->
                    fos.write(ByteArray(44))
                    recorder.startRecording()

                    val buffer = ByteArray(bufferSize)
                    while (isActive && isRecording.get()) {
                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            // Apply clean 2.8x digital mic preamp gain so Normal & Enhance recordings are loud & clear
                            val amp = amplifyPcmInPlace(buffer, read, gain = 2.8f)
                            fos.write(buffer, 0, read)
                            totalAudioBytes += read
                            onAmplitude(amp)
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
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Exception) {
                }
                try {
                    recorder.release()
                } catch (_: Exception) {
                }
                writeWavHeader(outFile, totalAudioBytes, sampleRate, 1, 16)
                onAmplitude(0f)
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(
        sampleRate: Int,
        channelConfig: Int,
        audioFormat: Int,
        bufferSize: Int
    ): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.DEFAULT,
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        )
        for (src in sources) {
            try {
                val rec = AudioRecord(src, sampleRate, channelConfig, audioFormat, bufferSize)
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec
                }
                rec.release()
            } catch (_: Exception) {
            }
        }
        return null
    }

    suspend fun stopRecording(): String? {
        if (!isRecording.getAndSet(false)) {
            return activeFile?.takeIf { it.exists() && it.length() > 44L }?.absolutePath
        }
        try {
            recordJob?.join()
        } catch (_: Exception) {
        }
        recordJob = null
        val saved = activeFile
        return if (saved != null && saved.exists() && saved.length() > 44L) {
            saved.absolutePath
        } else {
            null
        }
    }

    private fun amplifyPcmInPlace(buffer: ByteArray, length: Int, gain: Float): Float {
        var sumSquares = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val lo = buffer[i].toInt() and 0xFF
            val hi = buffer[i + 1].toInt()
            val rawSample = ((hi shl 8) or lo).toShort().toFloat()
            val boosted = (rawSample * gain).roundToInt().coerceIn(-32767, 32767)
            buffer[i] = (boosted and 0xFF).toByte()
            buffer[i + 1] = ((boosted shr 8) and 0xFF).toByte()

            val norm = boosted / 32768.0
            sumSquares += norm * norm
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSquares / samples).toFloat()
        return (rms * 3.5f).coerceIn(0f, 1f)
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

            header[0] = 'R'.code.toByte()
            header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte()
            header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xff).toByte()
            header[5] = ((totalDataLen shr 8) and 0xff).toByte()
            header[6] = ((totalDataLen shr 16) and 0xff).toByte()
            header[7] = ((totalDataLen shr 24) and 0xff).toByte()
            header[8] = 'W'.code.toByte()
            header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte()
            header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte()
            header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte()
            header[15] = ' '.code.toByte()
            header[16] = 16
            header[17] = 0
            header[18] = 0
            header[19] = 0
            header[20] = 1
            header[21] = 0
            header[22] = channels.toByte()
            header[23] = 0
            header[24] = (sampleRate and 0xff).toByte()
            header[25] = ((sampleRate shr 8) and 0xff).toByte()
            header[26] = ((sampleRate shr 16) and 0xff).toByte()
            header[27] = ((sampleRate shr 24) and 0xff).toByte()
            header[28] = (byteRate and 0xff).toByte()
            header[29] = ((byteRate shr 8) and 0xff).toByte()
            header[30] = ((byteRate shr 16) and 0xff).toByte()
            header[31] = ((byteRate shr 24) and 0xff).toByte()
            header[32] = (channels * bitsPerSample / 8).toByte()
            header[33] = 0
            header[34] = bitsPerSample.toByte()
            header[35] = 0
            header[36] = 'd'.code.toByte()
            header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte()
            header[39] = 'a'.code.toByte()
            header[40] = (totalAudioLen and 0xff).toByte()
            header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
            header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
            header[43] = ((totalAudioLen shr 24) and 0xff).toByte()

            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0L)
                raf.write(header)
            }
        } catch (_: Exception) {
        }
    }
}
