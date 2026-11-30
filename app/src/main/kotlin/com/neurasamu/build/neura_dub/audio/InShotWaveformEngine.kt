package com.neurasamu.build.neura_dub.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

object InShotWaveformConstants {
    // 1080px screenshot calibration reference (scale by screenWidthPx / 1080f)
    const val REF_SCREEN_WIDTH_PX: Float = 1080f
    const val BASE_BAR_WIDTH_PX: Float = 4.0f
    const val BASE_BAR_PITCH_PX: Float = 6.9f
    const val BASE_STRIP_HEIGHT_PX: Float = 94.0f
    const val BAR_CORNER_RADIUS_PX: Float = 0.5f

    const val MAX_BAR_HEIGHT_RATIO: Float = 0.72f
    const val MIN_BAR_HEIGHT_RATIO: Float = 0.035f

    // Colors
    const val BAR_ALPHA_ACTIVE: Float = 0.30f
    const val BAR_ALPHA_DIMMED: Float = 0.12f
    const val MUSIC_CLIP_COLOR_HEX: Long = 0xFF9C73B9L
    const val RECORD_CLIP_COLOR_HEX: Long = 0xFFE85D5DL

    // Loudness mapping defaults
    const val ENERGY_FRAME_MS: Int = 10
    const val LIVE_RECORD_CHUNK_MS: Int = 50
    const val WAVE_REF_PERCENTILE: Float = 35f
    const val WAVE_RANGE_DB: Float = 30f
    const val WAVE_CURVE: Float = 0.6f
    const val WAVE_RECORD_FIXED_REF_DB: Float = -24f
    const val SILENCE_DB_FLOOR: Float = -78f
    const val RMS_EPSILON: Double = 1e-9
}

data class WaveformCalibrationConfig(
    val refPercentile: Float = InShotWaveformConstants.WAVE_REF_PERCENTILE,
    val rangeDb: Float = InShotWaveformConstants.WAVE_RANGE_DB,
    val curve: Float = InShotWaveformConstants.WAVE_CURVE
)

object WaveformCalibrationStore {
    private val _config = MutableStateFlow(WaveformCalibrationConfig())
    val config: StateFlow<WaveformCalibrationConfig> = _config.asStateFlow()

    fun update(transform: (WaveformCalibrationConfig) -> WaveformCalibrationConfig) {
        val next = transform(_config.value)
        _config.value = next.copy(
            refPercentile = next.refPercentile.coerceIn(5f, 95f),
            rangeDb = next.rangeDb.coerceIn(10f, 60f),
            curve = next.curve.coerceIn(0.2f, 1.5f)
        )
    }

    fun reset() {
        _config.value = WaveformCalibrationConfig()
    }
}

data class WaveformEnergyData(
    val frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS,
    val meanSquare10ms: FloatArray
) {
    val totalDurationSec: Double
        get() = (meanSquare10ms.size * frameMs) / 1000.0
}

/**
 * Pure InShot-calibrated loudness & RMS bar-height engine.
 * - Computes 10ms mono mean-square energy array once per source.
 * - Maps fixed-grid RMS windows -> dB -> percentile ceiling (or fixed -24 dBFS for recordings) -> curve -> height ratio.
 */
object InShotWaveformMath {

    fun computeMeanSquare10msFromStereo48k(
        interleavedStereo: FloatArray,
        sampleRate: Int = StudioDspEngine.MASTER_SAMPLE_RATE,
        channels: Int = StudioDspEngine.MASTER_CHANNELS,
        frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS
    ): FloatArray {
        val totalFrames = interleavedStereo.size / channels.coerceAtLeast(1)
        if (totalFrames <= 0) return FloatArray(0)
        val samplesPerBin = ((sampleRate * frameMs) / 1000).coerceAtLeast(1)
        val binCount = ceil(totalFrames.toDouble() / samplesPerBin.toDouble()).toInt().coerceAtLeast(1)
        val out = FloatArray(binCount)

        for (b in 0 until binCount) {
            val startF = b * samplesPerBin
            val endF = minOf(totalFrames, startF + samplesPerBin)
            var sumSq = 0.0
            val count = (endF - startF).coerceAtLeast(1)
            if (channels >= 2) {
                for (f in startF until endF) {
                    val idx = f * channels
                    val mono = 0.5 * (interleavedStereo[idx].toDouble() + interleavedStereo[idx + 1].toDouble())
                    sumSq += mono * mono
                }
            } else {
                for (f in startF until endF) {
                    val mono = interleavedStereo[f].toDouble()
                    sumSq += mono * mono
                }
            }
            out[b] = (sumSq / count).toFloat()
        }
        return out
    }

    fun computeMeanSquare10msFromMono(
        monoSamples: FloatArray,
        sampleRate: Int = StudioDspEngine.MASTER_SAMPLE_RATE,
        frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS
    ): FloatArray {
        if (monoSamples.isEmpty()) return FloatArray(0)
        val samplesPerBin = ((sampleRate * frameMs) / 1000).coerceAtLeast(1)
        val binCount = ceil(monoSamples.size.toDouble() / samplesPerBin.toDouble()).toInt().coerceAtLeast(1)
        val out = FloatArray(binCount)
        for (b in 0 until binCount) {
            val startF = b * samplesPerBin
            val endF = minOf(monoSamples.size, startF + samplesPerBin)
            var sumSq = 0.0
            val count = (endF - startF).coerceAtLeast(1)
            for (f in startF until endF) {
                val v = monoSamples[f].toDouble()
                sumSq += v * v
            }
            out[b] = (sumSq / count).toFloat()
        }
        return out
    }

    /**
     * Computes RMS over source time range [startSec, endSec) from cached 10ms mean-square bins.
     */
    fun windowRms(
        meanSquare10ms: FloatArray,
        startSec: Double,
        endSec: Double,
        frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS
    ): Float {
        if (meanSquare10ms.isEmpty() || endSec <= startSec) return 0f
        val frameSec = frameMs / 1000.0
        val startIdx = floor(startSec / frameSec).toInt().coerceIn(0, meanSquare10ms.size - 1)
        val endIdx = ceil(endSec / frameSec).toInt().coerceIn(startIdx + 1, meanSquare10ms.size)
        var sum = 0.0
        for (i in startIdx until endIdx) {
            sum += meanSquare10ms[i].toDouble().coerceAtLeast(0.0)
        }
        val meanSq = sum / (endIdx - startIdx).coerceAtLeast(1)
        return sqrt(meanSq).toFloat()
    }

    fun rmsToDb(rms: Float): Float {
        return (20.0 * log10(rms.toDouble().coerceAtLeast(0.0) + InShotWaveformConstants.RMS_EPSILON)).toFloat()
    }

    /**
     * Computes percentile reference dB across all bars of a clip (e.g. 35th percentile).
     * Bars >= refDb clamp to 1.0 (flat ceiling), giving InShot's signature dense flat-top bars.
     */
    fun computeReferenceDb(
        barDbs: FloatArray,
        isRecorded: Boolean,
        refPercentile: Float = InShotWaveformConstants.WAVE_REF_PERCENTILE
    ): Float {
        if (isRecorded) return InShotWaveformConstants.WAVE_RECORD_FIXED_REF_DB
        if (barDbs.isEmpty()) return InShotWaveformConstants.SILENCE_DB_FLOOR
        val sorted = barDbs.copyOf().apply { sort() }
        val p = (refPercentile / 100f).coerceIn(0f, 1f)
        val exactIdx = p * (sorted.size - 1)
        val lo = floor(exactIdx).toInt().coerceIn(0, sorted.lastIndex)
        val hi = ceil(exactIdx).toInt().coerceIn(0, sorted.lastIndex)
        val frac = exactIdx - lo
        return sorted[lo] + frac * (sorted[hi] - sorted[lo])
    }

    /**
     * Maps a single bar's dB value to normalized strip height ratio `MIN_BAR_HEIGHT_RATIO..MAX_BAR_HEIGHT_RATIO`.
     */
    fun mapDbToHeightRatio(
        barDb: Float,
        refDb: Float,
        config: WaveformCalibrationConfig = WaveformCalibrationConfig()
    ): Float {
        val minH = InShotWaveformConstants.MIN_BAR_HEIGHT_RATIO
        val maxH = InShotWaveformConstants.MAX_BAR_HEIGHT_RATIO
        if (refDb <= InShotWaveformConstants.SILENCE_DB_FLOOR || barDb <= InShotWaveformConstants.SILENCE_DB_FLOOR) {
            return minH
        }
        val floorDb = refDb - config.rangeDb.coerceAtLeast(1f)
        val denom = (refDb - floorDb).coerceAtLeast(1e-3f)
        val tRaw = ((barDb - floorDb) / denom).coerceIn(0f, 1f)
        val t = tRaw.toDouble().pow(config.curve.toDouble()).toFloat().coerceIn(0f, 1f)
        return minH + (maxH - minH) * t
    }

    /**
     * Computes all bar dB values on a fixed source-time grid for a given windowSec.
     */
    fun computeGridBarDbs(
        meanSquare10ms: FloatArray,
        barCount: Int,
        sourceWindowSec: Double,
        frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS
    ): FloatArray {
        val n = barCount.coerceAtLeast(0)
        val out = FloatArray(n)
        for (i in 0 until n) {
            val s0 = i * sourceWindowSec
            val s1 = s0 + sourceWindowSec
            out[i] = rmsToDb(windowRms(meanSquare10ms, s0, s1, frameMs))
        }
        return out
    }

    /**
     * Computes full-source height ratios for a fixed bar grid (used in tests & Edit Sheet).
     */
    fun computeBarHeightRatios(
        meanSquare10ms: FloatArray,
        barCount: Int,
        sourceWindowSec: Double,
        isRecorded: Boolean,
        config: WaveformCalibrationConfig = WaveformCalibrationConfig(),
        frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS
    ): FloatArray {
        val dbs = computeGridBarDbs(meanSquare10ms, barCount, sourceWindowSec, frameMs)
        val refDb = computeReferenceDb(dbs, isRecorded, config.refPercentile)
        return FloatArray(dbs.size) { i -> mapDbToHeightRatio(dbs[i], refDb, config) }
    }

    /**
     * Computes height ratio for a single bar index i on the fixed source grid (for virtualized timeline drawing).
     * Never depends on scroll offset, clip trim, clip volume, or clip fade!
     */
    fun computeSingleGridBarHeightRatio(
        meanSquare10ms: FloatArray,
        barIndex: Int,
        sourceWindowSec: Double,
        refDb: Float,
        config: WaveformCalibrationConfig = WaveformCalibrationConfig(),
        frameMs: Int = InShotWaveformConstants.ENERGY_FRAME_MS
    ): Float {
        val s0 = barIndex * sourceWindowSec
        val s1 = s0 + sourceWindowSec
        val rms = windowRms(meanSquare10ms, s0, s1, frameMs)
        val db = rmsToDb(rms)
        return mapDbToHeightRatio(db, refDb, config)
    }

    /**
     * Precomputes a clip's stable per-clip reference dB from its 10ms energy array
     * (using 100ms reference grid so trim/zoom never shifts clip normalization).
     */
    fun computeClipStableRefDb(
        meanSquare10ms: FloatArray,
        isRecorded: Boolean,
        refPercentile: Float = InShotWaveformConstants.WAVE_REF_PERCENTILE
    ): Float {
        if (isRecorded) return InShotWaveformConstants.WAVE_RECORD_FIXED_REF_DB
        if (meanSquare10ms.isEmpty()) return InShotWaveformConstants.SILENCE_DB_FLOOR
        // Group into ~100ms windows matching typical 6.9px/64px (~108ms) timeline bar window
        val winBins = 10
        val count = ceil(meanSquare10ms.size.toDouble() / winBins).toInt().coerceAtLeast(1)
        val dbs = FloatArray(count) { idx ->
            val a = idx * winBins
            val b = minOf(meanSquare10ms.size, a + winBins)
            var sum = 0.0
            for (k in a until b) sum += meanSquare10ms[k].toDouble().coerceAtLeast(0.0)
            rmsToDb(sqrt(sum / (b - a).coerceAtLeast(1)).toFloat())
        }
        return computeReferenceDb(dbs, isRecorded = false, refPercentile = refPercentile)
    }
}

/**
 * Persistent (app cache storage) + in-memory cache for 10ms mean-square Float32 energy arrays.
 * Guarantees each audio source is decoded at most ONCE across sessions.
 */
object WaveformEnergyCache {

    private val memoryCache = ConcurrentHashMap<String, FloatArray>()
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()

    private val _cacheVersion = MutableStateFlow(0)
    val cacheVersion: StateFlow<Int> = _cacheVersion.asStateFlow()

    fun getMemory(sourceKey: String): FloatArray? = memoryCache[sourceKey]

    fun putMemoryAndDisk(context: Context, sourceKey: String, energy10ms: FloatArray) {
        if (sourceKey.isBlank() || energy10ms.isEmpty()) return
        memoryCache[sourceKey] = energy10ms
        writeDiskCache(context, sourceKey, energy10ms)
        _cacheVersion.value += 1
    }

    fun clearMemory() {
        memoryCache.clear()
        _cacheVersion.value += 1
    }

    suspend fun getOrBuildEnergy10ms(
        context: Context,
        sourcePathOrUri: String,
        isUri: Boolean,
        durationMs: Long
    ): FloatArray? = withContext(Dispatchers.IO) {
        memoryCache[sourcePathOrUri]?.let { return@withContext it }

        // 1. Try persistent disk cache first (zero audio decode!)
        readDiskCache(context, sourcePathOrUri)?.let { disk ->
            memoryCache[sourcePathOrUri] = disk
            _cacheVersion.value += 1
            return@withContext disk
        }

        if (!inFlightKeys.add(sourcePathOrUri)) {
            return@withContext memoryCache[sourcePathOrUri]
        }

        try {
            yield()
            val pcm = try {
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
            } ?: return@withContext null

            yield()
            val energy = InShotWaveformMath.computeMeanSquare10msFromStereo48k(pcm)
            if (energy.isNotEmpty()) {
                memoryCache[sourcePathOrUri] = energy
                writeDiskCache(context, sourcePathOrUri, energy)
                _cacheVersion.value += 1
            }
            energy
        } finally {
            inFlightKeys.remove(sourcePathOrUri)
        }
    }

    private fun cacheFile(context: Context, sourceKey: String): File {
        val dir = File(context.cacheDir, "waveform_energy_v1").apply { mkdirs() }
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(sourceKey.toByteArray(Charsets.UTF_8))
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return File(dir, "wf_$hex.f32")
    }

    private fun readDiskCache(context: Context, sourceKey: String): FloatArray? {
        return try {
            val f = cacheFile(context, sourceKey)
            if (!f.exists() || f.length() < 8L) return null
            DataInputStream(BufferedInputStream(FileInputStream(f))).use { dis ->
                val count = dis.readInt()
                if (count <= 0 || count > 2_000_000) return null
                FloatArray(count) { dis.readFloat() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeDiskCache(context: Context, sourceKey: String, data: FloatArray) {
        try {
            val f = cacheFile(context, sourceKey)
            DataOutputStream(BufferedOutputStream(FileOutputStream(f))).use { dos ->
                dos.writeInt(data.size)
                for (v in data) dos.writeFloat(v)
            }
        } catch (_: Exception) {
        }
    }
}
