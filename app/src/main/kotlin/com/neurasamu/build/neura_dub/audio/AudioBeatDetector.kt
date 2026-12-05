package com.neurasamu.build.neura_dub.audio

import android.content.Context
import com.neurasamu.build.neura_dub.model.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * On-device Beat Peak Detector for Make Effects Auto Beat-Sync ("sync_to": "audio_beats").
 * Analyzes real audio energy flux from music/audio tracks or primary video audio track,
 * with a deterministic rhythmic fallback if the clip is silent.
 */
object AudioBeatDetector {

    suspend fun detectBeatsMs(
        context: Context,
        project: StudioProject,
        totalDurationMs: Long,
        threshold: Float = 0.62f,
        minGapMs: Long = 320L
    ): List<Long> = withContext(Dispatchers.IO) {
        val safeTotal = totalDurationMs.coerceAtLeast(1000L)
        val safeMinGap = minGapMs.coerceIn(150L, 2000L)
        val safeThreshold = threshold.coerceIn(0.25f, 0.95f)

        // Prefer first unmuted music/audio clip; otherwise fall back to first video clip's audio
        val audioClips = project.editState.audioClips.filter { !it.isMuted && it.volume > 0.02f }
        val primaryAudio = audioClips.firstOrNull()
        val primaryVideo = project.effectiveVideoClips().firstOrNull()

        val targetBins = ((safeTotal / 40L).toInt()).coerceIn(64, 960)
        var peaks: List<Float> = emptyList()
        var offsetStartMs = 0L
        var spanMs = safeTotal

        if (primaryAudio != null) {
            val src = primaryAudio.sourcePathOrUri
            val isUri = primaryAudio.isUri || src.startsWith("content://") || src.startsWith("file://")
            peaks = WaveformPeakCache.getOrExtractPeaks(
                context = context,
                sourcePathOrUri = src,
                isUri = isUri,
                durationMs = primaryAudio.durationMs.coerceAtLeast(1000L),
                binCount = targetBins
            )
            offsetStartMs = primaryAudio.startMs
            spanMs = primaryAudio.effectiveDurationMs().coerceAtLeast(500L)
        } else if (primaryVideo != null) {
            val src = primaryVideo.playbackSourceString()
            if (!src.isNullOrBlank()) {
                val isUri = src.startsWith("content://") || src.startsWith("file://")
                peaks = WaveformPeakCache.getOrExtractPeaks(
                    context = context,
                    sourcePathOrUri = src,
                    isUri = isUri,
                    durationMs = primaryVideo.durationMs.coerceAtLeast(1000L),
                    binCount = targetBins
                )
                offsetStartMs = 0L
                spanMs = primaryVideo.visibleDurationMs().coerceAtLeast(500L)
            }
        }

        val detected = if (peaks.size >= 16) {
            detectPeaksFromEnvelope(
                peaks = peaks,
                offsetStartMs = offsetStartMs,
                spanMs = spanMs,
                totalDurationMs = safeTotal,
                threshold = safeThreshold,
                minGapMs = safeMinGap
            )
        } else {
            emptyList()
        }

        // If audio is completely silent or decode yielded < 2 beats, provide clean 120 BPM fallback
        if (detected.size >= 2) {
            detected.take(64)
        } else {
            val step = max(safeMinGap, 500L)
            val fallback = mutableListOf<Long>()
            var t = step
            while (t < safeTotal - 150L && fallback.size < 48) {
                fallback += t
                t += step
            }
            fallback
        }
    }

    fun detectPeaksFromEnvelope(
        peaks: List<Float>,
        offsetStartMs: Long,
        spanMs: Long,
        totalDurationMs: Long,
        threshold: Float,
        minGapMs: Long
    ): List<Long> {
        val n = peaks.size
        if (n < 8) return emptyList()

        // 1. Compute positive onset flux (sudden energy rises = bass/kick hits)
        val flux = FloatArray(n)
        for (i in 1 until n) {
            val diff = peaks[i] - peaks[i - 1]
            flux[i] = if (diff > 0f) diff * (0.4f + 0.6f * peaks[i]) else 0f
        }

        val maxFlux = flux.maxOrNull()?.coerceAtLeast(0.001f) ?: 0.001f
        val normFlux = FloatArray(n) { flux[it] / maxFlux }

        // 2. Adaptive local moving average window (approx +/- 6 bins)
        val win = 6
        val beats = mutableListOf<Long>()
        var lastBeatMs = -minGapMs
        val sensitivity = (0.35f + (1f - threshold) * 0.65f).coerceIn(0.25f, 1.15f)
        val minAbsFlux = (0.18f + threshold * 0.38f).coerceIn(0.22f, 0.72f)

        for (i in 2 until n - 2) {
            val v = normFlux[i]
            if (v < minAbsFlux) continue
            // Must be a local peak
            if (v < normFlux[i - 1] || v < normFlux[i + 1]) continue

            var sum = 0f
            var cnt = 0
            val lo = (i - win).coerceAtLeast(0)
            val hi = (i + win).coerceAtMost(n - 1)
            for (k in lo..hi) {
                sum += normFlux[k]
                cnt++
            }
            val localMean = if (cnt > 0) sum / cnt else 0f
            val adaptiveGate = localMean * (1.15f + (1.2f - sensitivity) * 0.9f)

            if (v >= adaptiveGate) {
                val frac = i.toDouble() / n.toDouble()
                val timeMs = (offsetStartMs + (frac * spanMs).roundToLong())
                if (timeMs in 80L..(totalDurationMs - 80L) && (timeMs - lastBeatMs) >= minGapMs) {
                    beats += timeMs
                    lastBeatMs = timeMs
                }
            }
        }
        return beats
    }

    suspend fun buildBeatPromptSummary(
        context: Context,
        project: StudioProject,
        totalDurationMs: Long
    ): String {
        val beats = detectBeatsMs(context, project, totalDurationMs, threshold = 0.60f, minGapMs = 280L)
        val heavyDrops = detectBeatsMs(context, project, totalDurationMs, threshold = 0.78f, minGapMs = 700L)
        if (beats.isEmpty()) return ""
        val beatCsv = beats.take(36).joinToString(", ")
        val dropCsv = heavyDrops.take(10).joinToString(", ")
        return buildString {
            append("Detected Audio Beats (ms): [")
            append(beatCsv)
            append("]")
            if (dropCsv.isNotEmpty()) {
                append(" | Heavy Drop Peaks (ms): [")
                append(dropCsv)
                append("]")
            }
        }
    }
}
