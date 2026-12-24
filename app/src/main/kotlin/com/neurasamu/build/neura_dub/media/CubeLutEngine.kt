package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

data class ImportedCubeLut(
    val name: String,
    val filePath: String,
    val size: Int
)

data class CachedLutAtlas(
    val path: String,
    val size: Int,
    val bitmap: Bitmap,
    val shader: BitmapShader
)

object CubeLutEngine {

    private const val MAX_GPU_LUT_SIZE = 33

    private val atlasCache = object : LruCache<String, CachedLutAtlas>(8) {
        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: CachedLutAtlas,
            newValue: CachedLutAtlas?
        ) {
            if (evicted && oldValue !== newValue && !oldValue.bitmap.isRecycled) {
                runCatching { oldValue.bitmap.recycle() }
            }
        }
    }

    val neutralLutBitmap: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.BLACK)
        }
    }

    val neutralLutShader: BitmapShader by lazy {
        BitmapShader(neutralLutBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    fun getLutDir(context: Context): File =
        File(context.filesDir, "cube_luts").apply { mkdirs() }

    fun listSavedLuts(context: Context): List<ImportedCubeLut> {
        val dir = getLutDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".cube", ignoreCase = true) && it.length() > 32L }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                ImportedCubeLut(
                    name = f.nameWithoutExtension.replace('_', ' '),
                    filePath = f.absolutePath,
                    size = peekCubeSize(f) ?: 17
                )
            }
            .orEmpty()
    }

    fun deleteSavedLut(filePath: String): Boolean {
        atlasCache.remove(filePath)
        return runCatching { File(filePath).delete() }.getOrDefault(false)
    }

    fun importCubeLutFromUri(context: Context, uri: Uri, displayNameHint: String? = null): ImportedCubeLut? {
        val rawName = (displayNameHint ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Custom_LUT")
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9_ -]"), "")
            .trim()
            .ifBlank { "Custom_LUT_${System.currentTimeMillis() % 10000}" }
            .take(40)
        val safeFileName = rawName.replace(' ', '_') + ".cube"
        val outFile = File(getLutDir(context), safeFileName)
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            val atlas = loadLutAtlas(outFile.absolutePath)
            if (atlas == null) {
                runCatching { outFile.delete() }
                null
            } else {
                ImportedCubeLut(
                    name = rawName,
                    filePath = outFile.absolutePath,
                    size = atlas.size
                )
            }
        } catch (_: Exception) {
            runCatching { outFile.delete() }
            null
        }
    }

    fun findLutPathByName(context: Context, nameOrPath: String?): String? {
        if (nameOrPath.isNullOrBlank()) return null
        val direct = File(nameOrPath)
        if (direct.exists() && direct.isFile) return direct.absolutePath
        val needle = nameOrPath.trim().lowercase()
        return listSavedLuts(context).firstOrNull {
            it.name.lowercase() == needle ||
                File(it.filePath).name.lowercase() == needle ||
                it.name.lowercase().contains(needle)
        }?.filePath
    }

    fun loadLutAtlas(filePath: String?): CachedLutAtlas? {
        if (filePath.isNullOrBlank()) return null
        atlasCache.get(filePath)?.let { cached ->
            if (!cached.bitmap.isRecycled) return cached
        }
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return null
        val parsed = parseCubeFile(file) ?: return null
        val (srcSize, data) = parsed
        val dstSize = srcSize.coerceIn(2, MAX_GPU_LUT_SIZE)
        val bmp = bake2dStripAtlas(srcSize, data, dstSize)
        val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val entry = CachedLutAtlas(filePath, dstSize, bmp, shader)
        atlasCache.put(filePath, entry)
        return entry
    }

    private fun peekCubeSize(file: File): Int? {
        return try {
            BufferedReader(InputStreamReader(FileInputStream(file))).use { br ->
                var linesRead = 0
                while (linesRead < 64) {
                    val line = br.readLine() ?: break
                    linesRead++
                    val trimmed = line.trim()
                    if (trimmed.startsWith("LUT_3D_SIZE", ignoreCase = true)) {
                        return trimmed.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull()
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCubeFile(file: File): Pair<Int, FloatArray>? {
        return try {
            var lutSize = 0
            val domMin = floatArrayOf(0f, 0f, 0f)
            val domMax = floatArrayOf(1f, 1f, 1f)
            var values: FloatArray? = null
            var writeIdx = 0

            BufferedReader(InputStreamReader(FileInputStream(file))).use { br ->
                var line = br.readLine()
                while (line != null) {
                    val clean = line.substringBefore('#').trim()
                    if (clean.isNotEmpty()) {
                        val parts = clean.split(Regex("\\s+"))
                        when (parts[0].uppercase()) {
                            "TITLE" -> {}
                            "LUT_3D_SIZE" -> {
                                val s = parts.getOrNull(1)?.toIntOrNull() ?: 0
                                if (s in 2..65) {
                                    lutSize = s
                                    values = FloatArray(s * s * s * 3)
                                }
                            }
                            "DOMAIN_MIN" -> {
                                if (parts.size >= 4) {
                                    domMin[0] = parts[1].toFloatOrNull() ?: 0f
                                    domMin[1] = parts[2].toFloatOrNull() ?: 0f
                                    domMin[2] = parts[3].toFloatOrNull() ?: 0f
                                }
                            }
                            "DOMAIN_MAX" -> {
                                if (parts.size >= 4) {
                                    domMax[0] = parts[1].toFloatOrNull() ?: 1f
                                    domMax[1] = parts[2].toFloatOrNull() ?: 1f
                                    domMax[2] = parts[3].toFloatOrNull() ?: 1f
                                }
                            }
                            else -> {
                                val arr = values
                                if (arr != null && parts.size >= 3 && writeIdx + 2 < arr.size) {
                                    val r = parts[0].toFloatOrNull()
                                    val g = parts[1].toFloatOrNull()
                                    val b = parts[2].toFloatOrNull()
                                    if (r != null && g != null && b != null) {
                                        val spanR = (domMax[0] - domMin[0]).takeIf { abs(it) > 1e-5f } ?: 1f
                                        val spanG = (domMax[1] - domMin[1]).takeIf { abs(it) > 1e-5f } ?: 1f
                                        val spanB = (domMax[2] - domMin[2]).takeIf { abs(it) > 1e-5f } ?: 1f
                                        arr[writeIdx++] = ((r - domMin[0]) / spanR).coerceIn(0f, 1f)
                                        arr[writeIdx++] = ((g - domMin[1]) / spanG).coerceIn(0f, 1f)
                                        arr[writeIdx++] = ((b - domMin[2]) / spanB).coerceIn(0f, 1f)
                                    }
                                }
                            }
                        }
                    }
                    line = br.readLine()
                }
            }

            val arr = values ?: return null
            if (lutSize < 2 || writeIdx < lutSize * lutSize * lutSize * 3) return null
            lutSize to arr
        } catch (_: Exception) {
            null
        }
    }

    private fun bake2dStripAtlas(srcSize: Int, data: FloatArray, dstSize: Int): Bitmap {
        val w = dstSize * dstSize
        val h = dstSize
        val pixels = IntArray(w * h)
        val denom = (dstSize - 1).coerceAtLeast(1).toFloat()

        for (b in 0 until dstSize) {
            val bf = b / denom
            for (g in 0 until dstSize) {
                val gf = g / denom
                for (r in 0 until dstSize) {
                    val rf = r / denom
                    val (outR, outG, outB) = if (srcSize == dstSize) {
                        val idx = ((b * srcSize + g) * srcSize + r) * 3
                        Triple(data[idx], data[idx + 1], data[idx + 2])
                    } else {
                        sampleTrilinear(srcSize, data, rf, gf, bf)
                    }
                    val ri = (outR.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
                    val gi = (outG.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
                    val bi = (outB.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
                    pixels[g * w + (b * dstSize + r)] = Color.rgb(ri, gi, bi)
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun sampleTrilinear(size: Int, data: FloatArray, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val maxIdx = (size - 1).toFloat()
        val rx = (r.coerceIn(0f, 1f) * maxIdx)
        val gx = (g.coerceIn(0f, 1f) * maxIdx)
        val bx = (b.coerceIn(0f, 1f) * maxIdx)
        val r0 = floor(rx).toInt().coerceIn(0, size - 1)
        val g0 = floor(gx).toInt().coerceIn(0, size - 1)
        val b0 = floor(bx).toInt().coerceIn(0, size - 1)
        val r1 = min(r0 + 1, size - 1)
        val g1 = min(g0 + 1, size - 1)
        val b1 = min(b0 + 1, size - 1)
        val fr = rx - r0
        val fg = gx - g0
        val fb = bx - b0

        fun fetch(ri: Int, gi: Int, bi: Int, ch: Int): Float =
            data[((bi * size + gi) * size + ri) * 3 + ch]

        fun lerpCh(ch: Int): Float {
            val c000 = fetch(r0, g0, b0, ch)
            val c100 = fetch(r1, g0, b0, ch)
            val c010 = fetch(r0, g1, b0, ch)
            val c110 = fetch(r1, g1, b0, ch)
            val c001 = fetch(r0, g0, b1, ch)
            val c101 = fetch(r1, g0, b1, ch)
            val c011 = fetch(r0, g1, b1, ch)
            val c111 = fetch(r1, g1, b1, ch)
            val c00 = c000 + (c100 - c000) * fr
            val c10 = c010 + (c110 - c010) * fr
            val c01 = c001 + (c101 - c001) * fr
            val c11 = c011 + (c111 - c011) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            return c0 + (c1 - c0) * fb
        }

        return Triple(lerpCh(0), lerpCh(1), lerpCh(2))
    }

    /**
     * Maps any sampled ARGB pixel color to its closest of the 8 HSL channels:
     * 0=Red, 1=Orange, 2=Yellow, 3=Green, 4=Cyan, 5=Blue, 6=Purple, 7=Magenta
     */
    fun mapColorToHslChannelIndex(argb: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        val hNorm = ((hsv[0] / 360f) % 1f + 1f) % 1f
        val centers = floatArrayOf(0.000f, 0.083f, 0.167f, 0.333f, 0.500f, 0.667f, 0.778f, 0.889f)
        var bestIdx = 0
        var bestDist = 1f
        for (i in centers.indices) {
            val dRaw = abs(hNorm - centers[i])
            val d = min(dRaw, 1f - dRaw)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }
}
