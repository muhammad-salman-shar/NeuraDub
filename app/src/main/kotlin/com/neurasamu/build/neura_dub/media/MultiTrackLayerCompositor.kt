package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.neurasamu.build.neura_dub.model.EvaluatedClipFrame
import com.neurasamu.build.neura_dub.model.LayerBlendMode
import com.neurasamu.build.neura_dub.model.MaskShapeType
import com.neurasamu.build.neura_dub.model.MaskSpace
import com.neurasamu.build.neura_dub.model.MediaType
import com.neurasamu.build.neura_dub.model.TimelineClip
import com.neurasamu.build.neura_dub.model.TimelineTrack
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared Per-Layer Multi-Track Compositor & GPU Shader Pipeline.
 * Used identically by real-time 60fps preview (MultiTrackStageOverlay) and HD/2K export (StudioExportEngine).
 *
 * Rendering Order per Active Clip (ascending zIndex):
 *   Step A: Per-Layer Effects (Selective Blur, Glow, Chroma Key) strictly isolated to clip buffer.
 *   Step B: 2D Affine Transform + Local-Space OR World-Space (Screen-Locked) Masking.
 *   Step C: Blend Mode Compositing (Normal, Lighten, Screen, Multiply, Overlay, Add) onto master canvas.
 */
object MultiTrackLayerCompositor {

    private val imageCache = object : LruCache<String, Bitmap>(20 * 1024) { // ~20MB KB units
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val videoFrameCache = object : LruCache<String, Bitmap>(18 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val retrieverCache = ConcurrentHashMap<String, MediaMetadataRetriever>()
    private val inFlightLoads = ConcurrentHashMap.newKeySet<String>()

    // Reusable scratch buffers to eliminate per-frame GC allocation churn in 60fps preview
    private var worldScratchBmp: Bitmap? = null
    private var worldScratchCanvas: Canvas? = null
    private var localScratchBmp: Bitmap? = null
    private var localScratchCanvas: Canvas? = null

    /**
     * Exact GLSL ES 2.0/3.0 Per-Layer Compositor Shader for Phase 4 OpenGL Export Parity:
     * Supports World/Local Linear & Shape Masking, Per-Layer Gaussian Blur, and Blend Modes.
     */
    const val MULTITRACK_LAYER_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        precision highp float;
        varying vec2 vTexCoord;
        uniform sampler2D uLayerTex;
        uniform sampler2D uMasterTex;
        uniform vec2 uResolution;
        uniform float uOpacity;
        uniform float uBlurRadius;
        uniform int uBlendMode; // 0=NORMAL, 1=LIGHTEN, 2=SCREEN, 3=MULTIPLY, 4=OVERLAY, 5=ADD
        uniform int uMaskShape; // 0=NONE, 1=LINEAR, 2=MIRROR, 3=CIRCLE, 4=RECT
        uniform int uMaskSpace; // 0=LOCAL, 1=WORLD
        uniform vec2 uMaskPos;
        uniform float uMaskRotRad;
        uniform float uMaskScale;
        uniform float uMaskFeather;
        uniform float uMaskInverted;
        uniform vec2 uWorldCoord;

        vec4 sampleBlurredLayer(vec2 uv, float radiusPx) {
            if (radiusPx <= 0.5) return texture2D(uLayerTex, uv);
            vec2 texel = vec2(radiusPx) / max(uResolution, vec2(1.0));
            vec4 sum = texture2D(uLayerTex, uv) * 0.227027;
            sum += texture2D(uLayerTex, uv + vec2(texel.x, 0.0)) * 0.1945946;
            sum += texture2D(uLayerTex, uv - vec2(texel.x, 0.0)) * 0.1945946;
            sum += texture2D(uLayerTex, uv + vec2(0.0, texel.y)) * 0.1945946;
            sum += texture2D(uLayerTex, uv - vec2(0.0, texel.y)) * 0.1945946;
            sum += texture2D(uLayerTex, uv + texel * 0.707) * 0.054054;
            sum += texture2D(uLayerTex, uv - texel * 0.707) * 0.054054;
            sum += texture2D(uLayerTex, uv + vec2(texel.x, -texel.y) * 0.707) * 0.054054;
            sum += texture2D(uLayerTex, uv + vec2(-texel.x, texel.y) * 0.707) * 0.054054;
            return sum;
        }

        float evaluateMaskAlpha(vec2 coord) {
            if (uMaskShape == 0) return 1.0;
            vec2 d = coord - uMaskPos;
            float c = cos(-uMaskRotRad);
            float s = sin(-uMaskRotRad);
            vec2 r = vec2(d.x * c - d.y * s, d.x * s + d.y * c);
            float f = max(uMaskFeather * 0.35, 0.004);
            float a = 1.0;
            if (uMaskShape == 1) {
                a = smoothstep(f, -f, r.y);
            } else if (uMaskShape == 2) {
                float halfBand = max(uMaskScale * 0.45, 0.02);
                a = 1.0 - smoothstep(halfBand - f, halfBand + f, abs(r.y));
            } else if (uMaskShape == 3) {
                float rad = max(uMaskScale * 0.5, 0.02);
                a = 1.0 - smoothstep(rad - f, rad + f, length(r));
            } else if (uMaskShape == 4) {
                vec2 halfBox = vec2(max(uMaskScale * 0.5, 0.02));
                vec2 q = abs(r) - halfBox;
                float dist = max(q.x, q.y);
                a = 1.0 - smoothstep(-f, f, dist);
            }
            return mix(a, 1.0 - a, step(0.5, uMaskInverted));
        }

        vec3 applyBlend(vec3 dst, vec3 src, int mode) {
            if (mode == 1) return max(dst, src); // LIGHTEN
            if (mode == 2) return 1.0 - (1.0 - dst) * (1.0 - src); // SCREEN
            if (mode == 3) return dst * src; // MULTIPLY
            if (mode == 4) {
                vec3 lo = 2.0 * dst * src;
                vec3 hi = 1.0 - 2.0 * (1.0 - dst) * (1.0 - src);
                return mix(lo, hi, step(0.5, dst)); // OVERLAY
            }
            if (mode == 5) return min(dst + src, vec3(1.0)); // ADD
            return src; // NORMAL
        }

        void main() {
            vec4 src = sampleBlurredLayer(vTexCoord, uBlurRadius);
            vec2 maskCoord = (uMaskSpace == 1) ? uWorldCoord : vTexCoord;
            float mAlpha = evaluateMaskAlpha(maskCoord);
            float alpha = clamp(src.a * uOpacity * mAlpha, 0.0, 1.0);
            vec4 dst = texture2D(uMasterTex, uWorldCoord);
            vec3 blended = applyBlend(dst.rgb, src.rgb, uBlendMode);
            gl_FragColor = vec4(mix(dst.rgb, blended, alpha), max(dst.a, alpha));
        }
    """

    fun clearCaches() {
        imageCache.evictAll()
        videoFrameCache.evictAll()
        retrieverCache.values.forEach { runCatching { it.release() } }
        retrieverCache.clear()
        inFlightLoads.clear()
    }

    /**
     * Non-blocking cache lookup for 60fps UI draw thread. Returns null if not decoded yet.
     */
    fun getCachedFrameNonBlocking(clip: TimelineClip, sourceTimeMs: Long): Bitmap? {
        if (clip.mediaType == MediaType.SOLID) return null
        val path = clip.cutoutPath?.takeIf { File(it).exists() } ?: clip.mediaUri
        if (clip.mediaType == MediaType.IMAGE || clip.cutoutPath != null) {
            return imageCache.get(path)
        }
        val bucketMs = (sourceTimeMs / 33L) * 33L
        val exact = videoFrameCache.get("$path@$bucketMs")
        if (exact != null) return exact
        // Fallback to nearest nearby bucket or first frame so scrubbing never flickers blank
        val prev = videoFrameCache.get("$path@${(bucketMs - 33L).coerceAtLeast(0L)}")
        if (prev != null) return prev
        return videoFrameCache.get("$path@0") ?: imageCache.get(path)
    }

    /**
     * Loads/decodes frame synchronously (call from Dispatchers.IO in preview or export thread).
     */
    fun loadFrameBlocking(
        context: Context,
        clip: TimelineClip,
        sourceTimeMs: Long,
        maxDim: Int = 960
    ): Bitmap? {
        if (clip.mediaType == MediaType.SOLID) return null
        val path = clip.cutoutPath?.takeIf { File(it).exists() } ?: clip.mediaUri
        if (path.isBlank()) return null

        if (clip.mediaType == MediaType.IMAGE || clip.cutoutPath != null) {
            imageCache.get(path)?.let { return it }
            val key = "img:$path"
            if (!inFlightLoads.add(key)) return imageCache.get(path)
            return try {
                val bmp = decodeImageBitmap(context, path, maxDim)
                if (bmp != null) imageCache.put(path, bmp)
                bmp
            } finally {
                inFlightLoads.remove(key)
            }
        }

        val bucketMs = (sourceTimeMs / 33L) * 33L
        val cacheKey = "$path@$bucketMs"
        videoFrameCache.get(cacheKey)?.let { return it }
        if (!inFlightLoads.add(cacheKey)) return getCachedFrameNonBlocking(clip, sourceTimeMs)

        return try {
            val retriever = getOrCreateRetriever(context, path) ?: return null
            val frame = synchronized(retriever) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        bucketMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxDim,
                        maxDim
                    )
                } else {
                    retriever.getFrameAtTime(bucketMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }
            if (frame != null) {
                videoFrameCache.put(cacheKey, frame)
                if (videoFrameCache.get("$path@0") == null) {
                    videoFrameCache.put("$path@0", frame)
                }
            }
            frame
        } catch (_: Throwable) {
            null
        } finally {
            inFlightLoads.remove(cacheKey)
        }
    }

    /**
     * Composites all visible multi-track overlay layers onto [masterCanvas] at [globalTimeMs]
     * in strict ascending zIndex order.
     */
    fun drawAllActiveTracks(
        context: Context,
        masterCanvas: Canvas,
        tracks: List<TimelineTrack>,
        globalTimeMs: Long,
        canvasW: Int,
        canvasH: Int,
        isExport: Boolean
    ) {
        if (tracks.isEmpty() || canvasW <= 2 || canvasH <= 2) return
        val activePairs = MultiTrackTimelineManager.queryActiveClipsAt(tracks, globalTimeMs)
        if (activePairs.isEmpty()) return

        for ((_, clip) in activePairs) {
            val eval = KeyframeEvaluator.evaluateClipAt(clip, globalTimeMs)
            if (eval.opacity <= 0.005f) continue

            val srcBmp = if (clip.mediaType == MediaType.SOLID) {
                null
            } else if (isExport) {
                loadFrameBlocking(context, clip, eval.sourceTimeMs, maxDim = max(canvasW, canvasH).coerceAtLeast(1080))
            } else {
                getCachedFrameNonBlocking(clip, eval.sourceTimeMs)
            }

            if (clip.mediaType != MediaType.SOLID && srcBmp == null) continue

            drawSingleLayer(
                masterCanvas = masterCanvas,
                clip = clip,
                eval = eval,
                sourceBmp = srcBmp,
                canvasW = canvasW,
                canvasH = canvasH,
                isExport = isExport
            )
        }
    }

    /**
     * Executes Step A (Per-Layer Effects) -> Step B (Transform + Local/World Mask) -> Step C (Blend Compositing).
     */
    fun drawSingleLayer(
        masterCanvas: Canvas,
        clip: TimelineClip,
        eval: EvaluatedClipFrame,
        sourceBmp: Bitmap?,
        canvasW: Int,
        canvasH: Int,
        isExport: Boolean
    ) {
        val aspect = if (sourceBmp != null && sourceBmp.height > 0) {
            sourceBmp.width.toFloat() / sourceBmp.height.toFloat()
        } else {
            (clip.width.coerceAtLeast(1).toFloat() / clip.height.coerceAtLeast(1).toFloat()).coerceIn(0.2f, 5f)
        }
        val baseW = (canvasW * eval.scaleX).coerceAtLeast(8f)
        val baseH = ((canvasW / aspect) * eval.scaleY).coerceAtLeast(8f)

        // STEP A: Prepare clip-isolated bitmap with per-layer effects ONLY (Blur / Glow / Chroma Key)
        val needsLayerFx = eval.blurRadius > 0.5f || eval.glowIntensity > 0.5f || eval.chromaStrength > 0.5f
        val preparedBmp: Bitmap? = if (sourceBmp != null && needsLayerFx) {
            applyPerLayerEffects(
                src = sourceBmp,
                blurRadius = eval.blurRadius,
                glowIntensity = eval.glowIntensity,
                chromaStrength = eval.chromaStrength,
                isExport = isExport
            )
        } else {
            sourceBmp
        }

        val cx = eval.posX * canvasW
        val cy = eval.posY * canvasH
        val hasMask = eval.maskShape != MaskShapeType.NONE
        val isWorldMask = hasMask && eval.maskSpace == MaskSpace.WORLD
        val isLocalMask = hasMask && eval.maskSpace == MaskSpace.LOCAL

        val compositePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (eval.opacity * 255f).roundToInt().coerceIn(0, 255)
            applyBlendModeToPaint(this, eval.blendMode)
        }

        if (isWorldMask) {
            // WORLD-SPACE (Screen-Locked) MASKING:
            // 1) Draw transformed clip into canvas-sized offscreen buffer
            // 2) Apply mask in final canvas/screen coordinates
            // 3) Composite masked result onto masterCanvas with clip.blendMode
            val offBmp = obtainWorldScratch(canvasW, canvasH)
            val offCanvas = worldScratchCanvas ?: Canvas(offBmp).also { worldScratchCanvas = it }
            offBmp.eraseColor(Color.TRANSPARENT)

            drawTransformedClipContent(offCanvas, clip, preparedBmp, cx, cy, baseW, baseH, eval.rotationDeg)
            applyMaskToCanvas(
                canvas = offCanvas,
                w = canvasW.toFloat(),
                h = canvasH.toFloat(),
                eval = eval
            )
            masterCanvas.drawBitmap(offBmp, 0f, 0f, compositePaint)
        } else if (isLocalMask) {
            // LOCAL-SPACE (Clip-Locked) MASKING:
            // 1) Draw clip into local buffer and apply mask in local coordinates
            // 2) Transform masked buffer onto masterCanvas with clip.blendMode
            val lw = baseW.roundToInt().coerceIn(16, canvasW.coerceAtLeast(16))
            val lh = baseH.roundToInt().coerceIn(16, canvasH.coerceAtLeast(16))
            val offBmp = obtainLocalScratch(lw, lh)
            val offCanvas = localScratchCanvas ?: Canvas(offBmp).also { localScratchCanvas = it }
            offBmp.eraseColor(Color.TRANSPARENT)

            val dst = RectF(0f, 0f, lw.toFloat(), lh.toFloat())
            if (preparedBmp != null) {
                offCanvas.drawBitmap(preparedBmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } else {
                offCanvas.drawRect(dst, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = clip.solidColorHex.toInt() })
            }
            applyMaskToCanvas(
                canvas = offCanvas,
                w = lw.toFloat(),
                h = lh.toFloat(),
                eval = eval
            )

            masterCanvas.save()
            masterCanvas.translate(cx, cy)
            masterCanvas.rotate(eval.rotationDeg)
            masterCanvas.drawBitmap(offBmp, null, RectF(-baseW * 0.5f, -baseH * 0.5f, baseW * 0.5f, baseH * 0.5f), compositePaint)
            masterCanvas.restore()
        } else {
            // FAST PATH (No Mask): Direct transformed draw with Blend Mode onto masterCanvas
            masterCanvas.save()
            masterCanvas.translate(cx, cy)
            masterCanvas.rotate(eval.rotationDeg)
            val dst = RectF(-baseW * 0.5f, -baseH * 0.5f, baseW * 0.5f, baseH * 0.5f)
            if (preparedBmp != null) {
                masterCanvas.drawBitmap(preparedBmp, null, dst, compositePaint)
            } else {
                compositePaint.color = clip.solidColorHex.toInt()
                masterCanvas.drawRect(dst, compositePaint)
            }
            masterCanvas.restore()
        }

        if (preparedBmp != null && preparedBmp !== sourceBmp) {
            preparedBmp.recycle()
        }
    }

    private fun drawTransformedClipContent(
        canvas: Canvas,
        clip: TimelineClip,
        bmp: Bitmap?,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        rotDeg: Float
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotDeg)
        val dst = RectF(-w * 0.5f, -h * 0.5f, w * 0.5f, h * 0.5f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (bmp != null) {
            canvas.drawBitmap(bmp, null, dst, p)
        } else {
            p.color = clip.solidColorHex.toInt()
            canvas.drawRect(dst, p)
        }
        canvas.restore()
    }

    /**
     * Applies Linear, Mirror, Circle, Rectangle, Heart, or Star alpha mask directly onto [canvas]
     * using DST_IN / DST_OUT so alpha compositing preserves underlying tracks cleanly.
     */
    private fun applyMaskToCanvas(
        canvas: Canvas,
        w: Float,
        h: Float,
        eval: EvaluatedClipFrame
    ) {
        val cx = eval.maskPosX * w
        val cy = eval.maskPosY * h
        val minDim = min(w, h).coerceAtLeast(1f)
        val diag = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat() * 1.5f
        val featherPx = (eval.maskFeather * minDim * 0.35f).coerceAtLeast(1.5f)

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(eval.maskRotationDeg)

        when (eval.maskShape) {
            MaskShapeType.LINEAR -> {
                val cTop = if (eval.maskInverted) Color.TRANSPARENT else Color.WHITE
                val cBot = if (eval.maskInverted) Color.WHITE else Color.TRANSPARENT
                maskPaint.shader = LinearGradient(
                    0f, -featherPx, 0f, featherPx,
                    cTop, cBot,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(-diag, -diag, diag, diag, maskPaint)
            }
            MaskShapeType.MIRROR -> {
                val halfBand = (eval.maskScale * minDim * 0.45f).coerceAtLeast(4f)
                val edge = (halfBand + featherPx).coerceAtLeast(halfBand + 1f)
                val inner = ((halfBand - featherPx) / edge).coerceIn(0f, 0.99f)
                val cIn = if (eval.maskInverted) Color.TRANSPARENT else Color.WHITE
                val cOut = if (eval.maskInverted) Color.WHITE else Color.TRANSPARENT
                maskPaint.shader = LinearGradient(
                    0f, -edge, 0f, edge,
                    intArrayOf(cOut, cIn, cIn, cOut),
                    floatArrayOf(0f, (1f - inner) * 0.5f, 1f - (1f - inner) * 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(-diag, -diag, diag, diag, maskPaint)
            }
            MaskShapeType.CIRCLE, MaskShapeType.RECTANGLE, MaskShapeType.HEART, MaskShapeType.STAR -> {
                val shapeName = when (eval.maskShape) {
                    MaskShapeType.CIRCLE -> "circle"
                    MaskShapeType.RECTANGLE -> "rect"
                    MaskShapeType.HEART -> "heart"
                    MaskShapeType.STAR -> "star"
                    else -> "rect"
                }
                val size = (eval.maskScale * minDim).coerceAtLeast(8f)
                val path = ParametricMaskRenderer.buildShapePath(shapeName, size, size, 0.08f)
                maskPaint.color = Color.WHITE
                maskPaint.xfermode = PorterDuffXfermode(
                    if (eval.maskInverted) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN
                )
                if (featherPx > 2f) {
                    maskPaint.maskFilter = BlurMaskFilter(featherPx.coerceAtMost(80f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawPath(path, maskPaint)
            }
            MaskShapeType.NONE -> Unit
        }
        canvas.restore()
    }

    /**
     * Applies selective Per-Layer Effects (Blur, Glow, Chroma Key) strictly to this clip's bitmap.
     */
    private fun applyPerLayerEffects(
        src: Bitmap,
        blurRadius: Float,
        glowIntensity: Float,
        chromaStrength: Float,
        isExport: Boolean
    ): Bitmap {
        val targetMax = if (isExport) max(src.width, src.height) else 420
        val scale = if (max(src.width, src.height) > targetMax) {
            targetMax.toFloat() / max(src.width, src.height).toFloat()
        } else 1f
        val w = (src.width * scale).roundToInt().coerceAtLeast(8)
        val h = (src.height * scale).roundToInt().coerceAtLeast(8)
        var work = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)

        if (chromaStrength > 0.5f) {
            applyChromaKeyInPlace(work, (chromaStrength / 100f).coerceIn(0f, 1f))
        }

        if (blurRadius > 0.5f) {
            // Scale radius proportionally to working bitmap dimensions
            val pxRadius = ((blurRadius / 100f) * min(w, h) * 0.14f).roundToInt().coerceIn(1, 36)
            work = fastSeparableBoxBlur(work, pxRadius, passes = 2)
        }

        if (glowIntensity > 0.5f) {
            val glowRad = ((glowIntensity / 100f) * min(w, h) * 0.08f).roundToInt().coerceIn(2, 24)
            val glowBmp = fastSeparableBoxBlur(work.copy(Bitmap.Config.ARGB_8888, true), glowRad, passes = 1)
            val c = Canvas(work)
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = ((glowIntensity / 100f) * 190f).roundToInt().coerceIn(0, 255)
                applyBlendModeToPaint(this, LayerBlendMode.ADD)
            }
            c.drawBitmap(glowBmp, 0f, 0f, gp)
            glowBmp.recycle()
        }
        return work
    }

    /**
     * O(W * H) sliding-window separable box blur (2 passes approximates true Gaussian cleanly on all Android APIs).
     */
    fun applyLayerBlur(src: Bitmap, blurRadius: Float, isExport: Boolean): Bitmap {
        if (blurRadius <= 0.5f) return src
        val targetMax = if (isExport) max(src.width, src.height) else 420
        val scale = if (max(src.width, src.height) > targetMax) {
            targetMax.toFloat() / max(src.width, src.height).toFloat()
        } else 1f
        val w = (src.width * scale).roundToInt().coerceAtLeast(8)
        val h = (src.height * scale).roundToInt().coerceAtLeast(8)
        val work = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        val pxRadius = ((blurRadius / 100f) * min(w, h) * 0.14f).roundToInt().coerceIn(1, 36)
        return fastSeparableBoxBlur(work, pxRadius, passes = 2)
    }

    private fun fastSeparableBoxBlur(bitmap: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 2 || h <= 2 || radius < 1) return bitmap
        val r = radius.coerceAtMost(min(w, h) / 2).coerceAtLeast(1)
        val div = 2 * r + 1
        var src = IntArray(w * h)
        var dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)

        repeat(passes.coerceIn(1, 3)) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOff = y * w
                var sa = 0; var sr = 0; var sg = 0; var sb = 0
                for (k in -r..r) {
                    val p = src[rowOff + k.coerceIn(0, w - 1)]
                    sa += (p ushr 24) and 0xFF
                    sr += (p ushr 16) and 0xFF
                    sg += (p ushr 8) and 0xFF
                    sb += p and 0xFF
                }
                for (x in 0 until w) {
                    dst[rowOff + x] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                    val outP = src[rowOff + (x - r).coerceIn(0, w - 1)]
                    val inP = src[rowOff + (x + r + 1).coerceIn(0, w - 1)]
                    sa += ((inP ushr 24) and 0xFF) - ((outP ushr 24) and 0xFF)
                    sr += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                    sg += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                    sb += (inP and 0xFF) - (outP and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var sa = 0; var sr = 0; var sg = 0; var sb = 0
                for (k in -r..r) {
                    val p = dst[k.coerceIn(0, h - 1) * w + x]
                    sa += (p ushr 24) and 0xFF
                    sr += (p ushr 16) and 0xFF
                    sg += (p ushr 8) and 0xFF
                    sb += p and 0xFF
                }
                for (y in 0 until h) {
                    src[y * w + x] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                    val outP = dst[(y - r).coerceIn(0, h - 1) * w + x]
                    val inP = dst[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    sa += ((inP ushr 24) and 0xFF) - ((outP ushr 24) and 0xFF)
                    sr += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                    sg += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                    sb += (inP and 0xFF) - (outP and 0xFF)
                }
            }
        }
        bitmap.setPixels(src, 0, w, 0, 0, w, h)
        return bitmap
    }

    private fun applyChromaKeyInPlace(bitmap: Bitmap, strength: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val threshold = (75f - strength * 55f).coerceIn(14f, 80f)
        for (i in px.indices) {
            val c = px[i]
            val a = (c ushr 24) and 0xFF
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val greenDom = g - max(r, b)
            if (greenDom > threshold) {
                val factor = ((greenDom - threshold) / 48f).coerceIn(0f, 1f)
                val newA = (a * (1f - factor)).roundToInt().coerceIn(0, 255)
                val despillG = min(g, max(r, b))
                px[i] = (newA shl 24) or (r shl 16) or (despillG shl 8) or b
            }
        }
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun applyBlendModeToPaint(paint: Paint, mode: LayerBlendMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = when (mode) {
                LayerBlendMode.NORMAL -> BlendMode.SRC_OVER
                LayerBlendMode.LIGHTEN -> BlendMode.LIGHTEN
                LayerBlendMode.SCREEN -> BlendMode.SCREEN
                LayerBlendMode.MULTIPLY -> BlendMode.MULTIPLY
                LayerBlendMode.OVERLAY -> BlendMode.OVERLAY
                LayerBlendMode.ADD -> BlendMode.PLUS
            }
        } else {
            val pd = when (mode) {
                LayerBlendMode.NORMAL -> PorterDuff.Mode.SRC_OVER
                LayerBlendMode.LIGHTEN -> PorterDuff.Mode.LIGHTEN
                LayerBlendMode.SCREEN -> PorterDuff.Mode.SCREEN
                LayerBlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
                LayerBlendMode.OVERLAY -> PorterDuff.Mode.OVERLAY
                LayerBlendMode.ADD -> PorterDuff.Mode.ADD
            }
            paint.xfermode = PorterDuffXfermode(pd)
        }
    }

    private fun obtainWorldScratch(w: Int, h: Int): Bitmap {
        val cur = worldScratchBmp
        if (cur != null && !cur.isRecycled && cur.width == w && cur.height == h) return cur
        cur?.recycle()
        val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        worldScratchBmp = created
        worldScratchCanvas = Canvas(created)
        return created
    }

    private fun obtainLocalScratch(w: Int, h: Int): Bitmap {
        val cur = localScratchBmp
        if (cur != null && !cur.isRecycled && cur.width == w && cur.height == h) return cur
        cur?.recycle()
        val created = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        localScratchBmp = created
        localScratchCanvas = Canvas(created)
        return created
    }

    private fun getOrCreateRetriever(context: Context, pathOrUri: String): MediaMetadataRetriever? {
        retrieverCache[pathOrUri]?.let { return it }
        return try {
            val r = MediaMetadataRetriever()
            if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                r.setDataSource(context, Uri.parse(pathOrUri))
            } else {
                r.setDataSource(pathOrUri)
            }
            retrieverCache[pathOrUri] = r
            r
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeImageBitmap(context: Context, pathOrUri: String, maxDim: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, pathOrUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            val w = opts.outWidth
            val h = opts.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (max(w / sample, h / sample) > maxDim * 2) sample *= 2
            val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = openStream(context, pathOrUri)?.use { BitmapFactory.decodeStream(it, null, decOpts) } ?: return null
            val rot = readExifRotation(context, pathOrUri)
            if (rot == 0) raw else {
                val m = Matrix().apply { postRotate(rot.toFloat()) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                if (rotated !== raw) raw.recycle()
                rotated
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun openStream(context: Context, pathOrUri: String) = try {
        if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
            context.contentResolver.openInputStream(Uri.parse(pathOrUri))
        } else {
            val f = File(pathOrUri)
            if (f.exists()) f.inputStream() else null
        }
    } catch (_: Throwable) {
        null
    }

    private fun readExifRotation(context: Context, pathOrUri: String): Int = try {
        openStream(context, pathOrUri)?.use { ins ->
            when (ExifInterface(ins).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (_: Throwable) {
        0
    }
}
