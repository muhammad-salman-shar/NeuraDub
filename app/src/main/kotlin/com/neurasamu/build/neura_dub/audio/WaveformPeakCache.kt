package com.neurasamu.build.neura_dub.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Extracts normalized waveform peaks `0.08f..1.0f` ONCE per source audio file/URI
 * and caches them in memory so timeline & Edit Sheet never re-decode or stretch waveforms.
 */
object WaveformPeakCache {

    private val peakCache = ConcurrentHashMap<String, List<Float>>()

    fun getCached(sourceKey: String): List<Float>? = peakCache[sourceKey]

    fun putCached(sourceKey: String, peaks: List<Float>) {
        if (sourceKey.isNotBlank() && peaks.isNotEmpty()) {
            peakCache[sourceKey] = peaks
        }
    }

    fun clear() {
        peakCache.clear()
    }

    suspend fun getOrExtractPeaks(
        context: Context,
        sourcePathOrUri: String,
        isUri: Boolean,
        durationMs: Long,
        binCount: Int = AudioTimelineConstants.WAVEFORM_CACHE_BINS
    ): List<Float> = withContext(Dispatchers.IO) {
        peakCache[sourcePathOrUri]?.let { return@withContext it }

        val samples: FloatArray? = try {
            if (!isUri && File(sourcePathOrUri).exists()) {
                StudioDspEngine.readWavFileTo48kStereoFloat(wavFile = File(sourcePathOrUri), trimStartRatio = 0f, trimEndRatio = 1f)
            } else {
                StudioDspEngine.decodeUriTo48kStereoFloat(
                    context = context,
                    uri = Uri.parse(sourcePathOrUri),
                    trimStartRatio = 0f,
                    trimEndRatio = 1f,
                    totalDurationMs = durationMs.coerceAtLeast(500L)
                )
            }
        } catch (_: Exception) {
            null
        }

        val computed = if (samples != null && samples.size >= 4) {
            computePeaksFromStereo48k(samples, binCount)
        } else {
            emptyList()
        }

        if (computed.isNotEmpty()) {
            peakCache[sourcePathOrUri] = computed
        }
        computed
    }

    fun computePeaksFromStereo48k(interleavedStereo: FloatArray, binCount: Int): List<Float> {
        val bins = binCount.coerceIn(16, 512)
        val totalFrames = interleavedStereo.size / 2
        if (totalFrames <= 0) return List(bins) { 0.15f }

        val framesPerBin = (totalFrames.toFloat() / bins.toFloat()).coerceAtLeast(1f)
        val raw = FloatArray(bins)
        var maxPeak = 0.001f

        for (b in 0 until bins) {
            val startF = (b * framesPerBin).toInt().coerceIn(0, totalFrames - 1)
            val endF = ((b + 1) * framesPerBin).toInt().coerceIn(startF + 1, totalFrames)
            val stride = ((endF - startF) / 64).coerceAtLeast(1)
            var peak = 0f
            var f = startF
            while (f < endF) {
                val idx = f * 2
                val l = abs(interleavedStereo[idx])
                val r = if (idx + 1 < interleavedStereo.size) abs(interleavedStereo[idx + 1]) else l
                val m = if (l > r) l else r
                if (m > peak) peak = m
                f += stride
            }
            raw[b] = peak
            if (peak > maxPeak) maxPeak = peak
        }

        return List(bins) { i ->
            ((raw[i] / maxPeak).coerceIn(0.08f, 1.0f))
        }
    }

    /**
     * Returns only the visible slice of cached full-source peaks corresponding to `trimStartRatio..trimEndRatio`.
     * Guarantees curtain-trim never stretches the waveform.
     */
    fun visibleSlice(
        fullPeaks: List<Float>,
        trimStartRatio: Float,
        trimEndRatio: Float
    ): List<Float> {
        if (fullPeaks.isEmpty()) return emptyList()
        val n = fullPeaks.size
        val startIdx = floor(trimStartRatio.coerceIn(0f, 1f) * n).toInt().coerceIn(0, n - 1)
        val endIdx = ceil(trimEndRatio.coerceIn(0f, 1f) * n).toInt().coerceIn(startIdx + 1, n)
        return fullPeaks.subList(startIdx, endIdx)
    }
}
