package com.neurasamu.build.neura_dub.audio

import android.content.Context
import com.neurasamu.build.neura_dub.model.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * On-device Adaptive Beat Peak Detector for Make Effects Auto Beat-Sync ("sync_to": "audio_beats").
 * Uses trimmed audio/video slices + sliding local-window normalization so loud spikes never crush
 * softer melodic beats and long tracks (20s-180s+) receive full-length rhythmic beats.
 */
object AudioBeatDetector {

    suspend fun detectBeatsMs(
        context: Context,
        project: StudioProject,
        totalDurationMs: Long,
        threshold: Float = 0.60f,
        minGapMs: Long = 280L
    ): List<Long> = withContext(Dispatchers.IO) {
        val safeTotal = totalDurationMs.coerceAtLeast(1000L)
        val safeMinGap = minGapMs.coerceIn(150L, 2000L)
        val safeThreshold = threshold.coerceIn(0.25f, 0.95f)

        // Prefer first unmuted music/audio clip; otherwise fall back to first video clip's embedded audio
        val audioClips = project.editState.audioClips.filter { !it.isMuted && it.volume > 0.02f }
        val primaryAudio = audioClips.firstOrNull()
        val primaryVideo = project.effectiveVideoClips().firstOrNull { !it.isPhoto }

        // ~35ms bin resolution across full source, capped safely for speed
        val targetBins = ((safeTotal / 30L).toInt()).coerceIn(96, 3600)
        var peaks: List<Float> = emptyList()
        var offsetStartMs = 0L
        var spanMs = safeTotal

        if (primaryAudio != null) {
            val src = primaryAudio.sourcePathOrUri
            val isUri = primaryAudio.isUri || src.startsWith("content://") || src.startsWith("file://")
            val rawPeaks = WaveformPeakCache.getOrExtractPeaks(
                context = context,
                sourcePathOrUri = src,
                isUri = isUri,
                durationMs = primaryAudio.durationMs.coerceAtLeast(1000L),
                binCount = targetBins
            )
            peaks = slicePeaks(rawPeaks, primaryAudio.trimStartRatio, primaryAudio.trimEndRatio)
            offsetStartMs = primaryAudio.startMs
            spanMs = primaryAudio.effectiveDurationMs().coerceAtLeast(500L)
        } else if (primaryVideo != null) {
            val src = primaryVideo.playbackSourceString()
            if (!src.isNullOrBlank()) {
                val isUri = src.startsWith("content://") || src.startsWith("file://")
                val rawPeaks = WaveformPeakCache.getOrExtractPeaks(
                    context = context,
                    sourcePathOrUri = src,
                    isUri = isUri,
                    durationMs = primaryVideo.durationMs.coerceAtLeast(1000L),
                    binCount = targetBins
                )
                peaks = slicePeaks(rawPeaks, primaryVideo.trimStartRatio, primaryVideo.trimEndRatio)
                offsetStartMs = 0L
                spanMs = primaryVideo.visibleDurationMs().coerceAtLeast(500L)
            }
        }

        val maxBeatsCap = ((safeTotal / safeMinGap).toInt() + 8).coerceIn(32, 480)
        val detected = if (peaks.size >= 16) {
            val primary = detectPeaksFromEnvelope(
                peaks = peaks,
                offsetStartMs = offsetStartMs,
                spanMs = spanMs,
                totalDurationMs = safeTotal,
                threshold = safeThreshold,
                minGapMs = safeMinGap
            )
            // If melodic/soft track yielded too few beats (< 1 beat per 3.5s), relax gate adaptively
            val minExpected = (safeTotal / 3500L).toInt().coerceIn(3, 24)
            if (primary.size < minExpected && safeThreshold > 0.38f) {
                detectPeaksFromEnvelope(
                    peaks = peaks,
                    offsetStartMs = offsetStartMs,
                    spanMs = spanMs,
                    totalDurationMs = safeTotal,
                    threshold = (safeThreshold - 0.18f).coerceAtLeast(0.32f),
                    minGapMs = safeMinGap
                )
            } else {
                primary
            }
        } else {
            emptyList()
        }

        if (detected.size >= 2) {
            detected.take(maxBeatsCap)
        } else {
            // Truly silent audio fallback: clean rhythmic grid across full duration
            val step = max(safeMinGap, 500L)
            val fallback = mutableListOf<Long>()
            var t = step
            while (t < safeTotal - 120L && fallback.size < maxBeatsCap) {
                fallback += t
                t += step
            }
            fallback
        }
    }

    private fun slicePeaks(raw: List<Float>, startRatio: Float, endRatio: Float): List<Float> {
        if (raw.size < 8) return raw
        val s = startRatio.coerceIn(0f, 0.98f)
        val e = endRatio.coerceIn(s + 0.01f, 1f)
        if (s <= 0.005f && e >= 0.995f) return raw
        val lo = (s * raw.size).toInt().coerceIn(0, raw.lastIndex)
        val hi = (e * raw.size).toInt().coerceIn((lo + 1).coerceAtMost(raw.size), raw.size)
        return raw.subList(lo, hi)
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

        // 1. Positive onset flux + energy prominence (catches both sharp kicks & melodic swells)
        val flux = FloatArray(n)
        for (i in 1 until n) {
            val prev2 = if (i >= 2) peaks[i - 2] else peaks[i - 1]
            val base = (peaks[i - 1] * 0.65f + prev2 * 0.35f)
            val diff = peaks[i] - base
            flux[i] = if (diff > 0f) diff * (0.35f + 0.65f * peaks[i]) else 0f
        }

        // 2. Robust 92nd-percentile global reference (immune to single outlier spike)
        val positive = flux.filter { it > 0.0005f }.sorted()
        if (positive.isEmpty()) return emptyList()
        val p92 = positive[((positive.size - 1) * 0.92f).toInt().coerceIn(0, positive.lastIndex)]
            .coerceAtLeast(0.001f)

        // 3. Sliding local-window normalization (~4s window) so quiet sections still register beats
        val binsPerSec = (n.toFloat() / (spanMs.coerceAtLeast(500L) / 1000f)).coerceIn(5f, 60f)
        val localMaxRadius = (binsPerSec * 2.2f).toInt().coerceIn(12, 90)
        val normFlux = FloatArray(n)
        for (i in 0 until n) {
            val lo = (i - localMaxRadius).coerceAtLeast(0)
            val hi = (i + localMaxRadius).coerceAtMost(n - 1)
            var locMax = 0.001f
            for (k in lo..hi) {
                if (flux[k] > locMax) locMax = flux[k]
            }
            val ref = max(locMax * 0.72f, p92 * 0.35f).coerceAtLeast(0.001f)
            normFlux[i] = (flux[i] / ref).coerceIn(0f, 1.5f)
        }

        // 4. Adaptive local mean gate
        val win = (binsPerSec * 0.45f).toInt().coerceIn(5, 16)
        val beats = mutableListOf<Long>()
        var lastBeatMs = -minGapMs
        val sensitivity = (0.35f + (1f - threshold) * 0.65f).coerceIn(0.25f, 1.15f)
        val minAbsFlux = (0.14f + threshold * 0.34f).coerceIn(0.18f, 0.66f)

        for (i in 1 until n - 1) {
            val v = normFlux[i]
            if (v < minAbsFlux) continue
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
            val adaptiveGate = localMean * (1.10f + (1.15f - sensitivity) * 0.75f)

            if (v >= adaptiveGate) {
                val frac = i.toDouble() / n.toDouble()
                val timeMs = (offsetStartMs + (frac * spanMs).roundToLong())
                if (timeMs in 60L..(totalDurationMs - 60L) && (timeMs - lastBeatMs) >= minGapMs) {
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
        val beats = detectBeatsMs(context, project, totalDurationMs, threshold = 0.56f, minGapMs = 280L)
        val heavyDrops = detectBeatsMs(context, project, totalDurationMs, threshold = 0.74f, minGapMs = 680L)
        if (beats.isEmpty()) return ""
        val beatCsv = beats.take(180).joinToString(", ")
        val dropCsv = heavyDrops.take(96).joinToString(", ")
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
