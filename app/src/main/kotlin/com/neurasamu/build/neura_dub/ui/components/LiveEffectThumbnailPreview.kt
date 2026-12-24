package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.ui.graphics.CompositingStrategy
import com.neurasamu.build.neura_dub.media.GpuBlendModeEngine

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.ProceduralOverlayRenderer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * CapCut-Style "None" Square Tile for 4-column Effects & Animations grids.
 */
@Composable
fun NonePreviewTile(
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) Color(0xFF2D2E34) else Color(0xFF1F2025))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else Color(0xFF32333C),
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val r = size.minDimension * 0.44f
                drawCircle(color = Color.White, radius = r, style = Stroke(width = 2.dp.toPx()))
                val d = r * 0.70f
                drawLine(
                    color = Color.White,
                    start = Offset(center.x - d, center.y - d),
                    end = Offset(center.x + d, center.y + d),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
        Text(
            text = "None",
            color = if (selected) Color.White else Color(0xFF9C9CA8),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * CapCut-Style Live Video-Frame Square Preview Card for built-in Animations.
 * Renders the user's OWN uploaded video frame with real live animated motion (zero external assets!).
 */
@Composable
fun LiveAnimationPreviewTile(
    label: String,
    animType: String,
    phase: String,
    thumbBitmap: Bitmap?,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "animTile_$animType")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "animPhase"
    )
    val imageBmp = remember(thumbBitmap) {
        if (thumbBitmap != null && !thumbBitmap.isRecycled) thumbBitmap.asImageBitmap() else null
    }

    // Smooth looping preview curve for each animation type
    val u = if (phase == "out") (1f - t) else t
    val pulse = sin(u * PI).toFloat()
    var sx = 1f
    var sy = 1f
    var tx = 0f
    var ty = 0f
    var rot = 0f
    var alphaVal = 1f

    when (animType) {
        "zoom_burst" -> {
            val s = 1.0f + (1f - u) * 0.42f
            sx = s; sy = s
        }
        "pop" -> {
            val s = 0.76f + pulse * 0.36f
            sx = s; sy = s
        }
        "slide_left", "slide" -> {
            tx = (1f - u) * 34f
        }
        "slide_right" -> {
            tx = -(1f - u) * 34f
        }
        "shake_in" -> {
            tx = sin(t * 28f) * 9f * pulse
            ty = cos(t * 22f) * 7f * pulse
            sx = 1.12f; sy = 1.12f
        }
        "spin" -> {
            rot = (1f - u) * 180f
            val s = 0.92f + pulse * 0.22f
            sx = s; sy = s
        }
        "swing" -> {
            rot = sin(t * 2f * PI.toFloat()) * 14f
            sx = 1.14f; sy = 1.14f
        }
        else -> {
            val s = 1.0f + pulse * 0.16f
            sx = s; sy = s
            alphaVal = 0.72f + pulse * 0.28f
        }
    }

    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF18191E))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) accent else Color(0xFF2E303A),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            if (imageBmp != null) {
                Image(
                    bitmap = imageBmp,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = sx
                            scaleY = sy
                            translationX = tx
                            translationY = ty
                            rotationZ = rot
                            alpha = alphaVal
                        }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1F2B38), Color(0xFF141821))
                            )
                        )
                        .graphicsLayer {
                            scaleX = sx; scaleY = sy; translationX = tx; translationY = ty; rotationZ = rot
                        }
                )
            }
            // Subtle bottom gradient vignette for crisp card finish
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))
                        )
                    )
            )
        }
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFD0D0DC),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * CapCut-Style Live Video-Frame Square Preview Card for built-in Visual Effects (VFX).
 * Renders the user's OWN uploaded video frame with an accurate live visual preview of that VFX!
 */
@Composable
fun LiveVfxPreviewTile(
    label: String,
    fxType: String,
    thumbBitmap: Bitmap?,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "vfxTile_$fxType")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vfxPhase"
    )
    val imageBmp = remember(thumbBitmap) {
        if (thumbBitmap != null && !thumbBitmap.isRecycled) thumbBitmap.asImageBitmap() else null
    }
    val wave = sin(t * 2f * PI.toFloat())
    val pulse = 0.5f + 0.5f * wave

    val colorFilter = remember(fxType, pulse) {
        when (fxType) {
            "invert_flash" -> {
                if (pulse > 0.55f) {
                    ColorFilter.colorMatrix(
                        ColorMatrix(
                            floatArrayOf(
                                -1f, 0f, 0f, 0f, 255f,
                                0f, -1f, 0f, 0f, 255f,
                                0f, 0f, -1f, 0f, 255f,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                } else null
            }
            "smooth_bloom", "bloom" -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        1.18f, 0f, 0f, 0f, 16f,
                        0f, 1.14f, 0f, 0f, 12f,
                        0f, 0f, 1.24f, 0f, 22f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            "vhs" -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        1.15f, 0.06f, 0f, 0f, 6f,
                        0f, 0.96f, 0.05f, 0f, 0f,
                        0.05f, 0f, 1.18f, 0f, 12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            "toon_shade" -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        1.45f, 0f, 0f, 0f, -24f,
                        0f, 1.45f, 0f, 0f, -24f,
                        0f, 0f, 1.45f, 0f, -24f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            else -> null
        }
    }

    val shakeTx = when (fxType) {
        "shake" -> sin(t * 36f) * 6f
        "glitch", "rgb_split" -> if (pulse > 0.72f) 4f else 0f
        else -> 0f
    }
    val shakeTy = when (fxType) {
        "shake" -> cos(t * 28f) * 5f
        else -> 0f
    }
    val rotDeg = when (fxType) {
        "rotational_shake" -> sin(t * 24f) * 8f
        else -> 0f
    }
    val scaleXVal = when (fxType) {
        "stretch_reveal" -> 1.0f + pulse * 0.35f
        "shake", "rotational_shake" -> 1.14f
        else -> 1.0f
    }
    val scaleYVal = when (fxType) {
        "shake", "rotational_shake" -> 1.14f
        "ripple" -> 1.0f + wave * 0.06f
        else -> 1.0f
    }

    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF18191E))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) accent else Color(0xFF2E303A),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            if (imageBmp != null) {
                // Chromatic split ghost pass for RGB Split / Glitch / Ghost Echo / Motion Blur
                if (fxType in setOf("rgb_split", "glitch", "ghost_echo", "motion_blur", "vhs")) {
                    val off = if (fxType == "ghost_echo") 10f * pulse else 5.5f
                    Image(
                        bitmap = imageBmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.tint(Color(0x88FF2E63), BlendMode.Screen),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -off
                                alpha = 0.65f
                            }
                    )
                    Image(
                        bitmap = imageBmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.tint(Color(0x8800E5FF), BlendMode.Screen),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = off
                                alpha = 0.65f
                            }
                    )
                }

                Image(
                    bitmap = imageBmp,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scaleXVal
                            scaleY = scaleYVal
                            translationX = shakeTx
                            translationY = shakeTy
                            rotationZ = rotDeg
                            alpha = if (fxType in setOf("rgb_split", "ghost_echo")) 0.78f else 1f
                        }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF261F36), Color(0xFF14151C))))
                )
            }

            // Procedural live VFX overlay signature directly over the user's video frame
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (fxType) {
                    "smooth_bloom", "bloom" -> {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x88F0ABFC), Color(0x3360A5FA), Color.Transparent),
                                center = Offset(w * 0.5f, h * 0.45f),
                                radius = w * (0.55f + 0.12f * pulse)
                            )
                        )
                    }
                    "lens_flare" -> {
                        val cx = w * (0.28f + 0.44f * pulse)
                        val cy = h * 0.34f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xCCFFF7CC), Color(0x55F59E0B), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = w * 0.48f
                            ),
                            center = Offset(cx, cy),
                            radius = w * 0.48f
                        )
                        drawLine(Color(0x88FFE4B5), Offset(0f, cy), Offset(w, cy), strokeWidth = 3f)
                    }
                    "red_light_leak" -> {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0xBBFF1744), Color(0x44FF6D00), Color.Transparent)
                            )
                        )
                    }
                    "crt_bars", "vhs" -> {
                        var y = (t * 8f) % 6f
                        while (y < h) {
                            drawLine(Color.Black.copy(alpha = 0.36f), Offset(0f, y), Offset(w, y), strokeWidth = 2f)
                            y += 6f
                        }
                    }
                    "glitch" -> {
                        val barY = (t * h * 1.4f) % h
                        drawRect(Color(0x6600E5FF), topLeft = Offset(0f, barY), size = Size(w, 6f))
                        drawRect(Color(0x55FF2E63), topLeft = Offset(0f, (barY + h * 0.4f) % h), size = Size(w, 4f))
                    }
                    "flash", "strobe" -> {
                        val a = if (fxType == "strobe") (if (((t * 8).toInt() % 2) == 0) 0.55f else 0f) else pulse * 0.55f
                        drawRect(Color.White.copy(alpha = a))
                    }
                    "radial_blur", "blur_in", "blur_out", "defocus" -> {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.25f * pulse), Color.Black.copy(alpha = 0.32f)),
                                center = Offset(w * 0.5f, h * 0.5f),
                                radius = w * 0.65f
                            )
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = w * (0.22f + 0.14f * pulse),
                            style = Stroke(width = 3f)
                        )
                    }
                    "embers" -> {
                        for (i in 0 until 10) {
                            val px = ((i * 37 + 19) % 100) / 100f * w
                            val py = h - (((t + i * 0.13f) % 1f) * h)
                            drawCircle(Color(0xFFFF7043), radius = 2.6f, center = Offset(px, py))
                        }
                    }
                    "snow", "dust", "starfield" -> {
                        val col = if (fxType == "dust") Color(0xBBFFE082) else Color.White.copy(alpha = 0.85f)
                        for (i in 0 until 12) {
                            val px = ((i * 29 + 11) % 100) / 100f * w
                            val py = (((t + i * 0.17f) % 1f) * h)
                            drawCircle(col, radius = if (fxType == "snow") 2.6f else 1.9f, center = Offset(px, py))
                        }
                    }
                    "rain" -> {
                        for (i in 0 until 10) {
                            val px = ((i * 31 + 7) % 100) / 100f * w
                            val py = (((t * 1.5f + i * 0.19f) % 1f) * h)
                            drawLine(Color(0xAA93C5FD), Offset(px, py), Offset(px - 3f, py + 12f), strokeWidth = 1.8f)
                        }
                    }
                    "halftone" -> {
                        val step = 11f
                        var y = 6f
                        while (y < h) {
                            var x = 6f
                            while (x < w) {
                                drawCircle(Color.Black.copy(alpha = 0.35f), radius = 2.2f, center = Offset(x, y))
                                x += step
                            }
                            y += step
                        }
                    }
                    "ripple" -> {
                        drawCircle(
                            color = Color(0x7738BDF8),
                            radius = w * (0.14f + 0.36f * t),
                            style = Stroke(width = 2.5f)
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFD0D0DC),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}


/**
 * True 1:1 Animated Preview Tile for Offline Character Subject FX (Neon Outline, Aura, Clone, Rim, Spotlight, Holo).
 */
@Composable
fun LiveSubjectFxPreviewTile(
    label: String,
    fxType: String,
    accentHex: Long,
    thumbBitmap: Bitmap?,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "subjTile_$fxType")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "subjPhase"
    )
    val imageBmp = remember(thumbBitmap) {
        if (thumbBitmap != null && !thumbBitmap.isRecycled) thumbBitmap.asImageBitmap() else null
    }
    val fxCol = Color(accentHex.toInt())
    val pulse = 0.65f + 0.35f * sin(t * 2f * PI.toFloat())

    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF151722))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) accent else Color(0xFF313548),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            if (imageBmp != null) {
                Image(
                    bitmap = imageBmp,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val headY = size.height * 0.30f
                val headR = size.minDimension * 0.14f
                val bodyTop = headY + headR * 1.15f
                val bodyW = size.width * 0.44f
                val bodyH = size.height * 0.52f

                when (fxType) {
                    "subject_spotlight_pop" -> {
                        drawRect(Color.Black.copy(alpha = 0.56f))
                        drawCircle(Color.White.copy(alpha = 0.25f * pulse), radius = headR * 1.15f, center = Offset(cx, headY))
                        drawOval(
                            color = fxCol.copy(alpha = 0.85f),
                            topLeft = Offset(cx - bodyW * 0.5f, bodyTop),
                            size = Size(bodyW, bodyH),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    "subject_clone_echo" -> {
                        val shift = size.width * 0.14f * pulse
                        for (dir in listOf(-1f, 1f)) {
                            val col = if (dir < 0f) Color(0xAAFF3278) else Color(0xAA00E5FF)
                            drawCircle(col, radius = headR, center = Offset(cx + dir * shift, headY), style = Stroke(width = 2.2.dp.toPx()))
                            drawOval(col, topLeft = Offset(cx + dir * shift - bodyW * 0.5f, bodyTop), size = Size(bodyW, bodyH), style = Stroke(width = 2.2.dp.toPx()))
                        }
                    }
                    "subject_aura_glow" -> {
                        for (k in 3 downTo 1) {
                            val grow = 1f + k * 0.14f * pulse
                            drawCircle(fxCol.copy(alpha = (0.55f / k)), radius = headR * grow, center = Offset(cx, headY), style = Stroke(width = 2.5.dp.toPx()))
                            drawOval(
                                color = fxCol.copy(alpha = (0.55f / k)),
                                topLeft = Offset(cx - bodyW * 0.5f * grow, bodyTop - (bodyH * (grow - 1f) * 0.3f)),
                                size = Size(bodyW * grow, bodyH * grow),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                        }
                    }
                    "subject_electric_rim" -> {
                        val jx = sin(t * 36f) * 3.dp.toPx()
                        drawCircle(Color(0xFF38BDF8), radius = headR, center = Offset(cx + jx, headY), style = Stroke(width = 2.4.dp.toPx()))
                        drawCircle(Color(0xFFFACC15), radius = headR, center = Offset(cx - jx, headY), style = Stroke(width = 1.6.dp.toPx()))
                        drawOval(Color(0xFF38BDF8), topLeft = Offset(cx + jx - bodyW * 0.5f, bodyTop), size = Size(bodyW, bodyH), style = Stroke(width = 2.4.dp.toPx()))
                        drawOval(Color(0xFFFACC15), topLeft = Offset(cx - jx - bodyW * 0.5f, bodyTop), size = Size(bodyW, bodyH), style = Stroke(width = 1.5.dp.toPx()))
                    }
                    "subject_holo_scan" -> {
                        val scanY = t * size.height
                        drawLine(fxCol.copy(alpha = 0.9f), Offset(size.width * 0.18f, scanY), Offset(size.width * 0.82f, scanY), strokeWidth = 2.5.dp.toPx())
                        drawCircle(fxCol.copy(alpha = 0.85f * pulse), radius = headR, center = Offset(cx, headY), style = Stroke(width = 2.dp.toPx()))
                        drawOval(fxCol.copy(alpha = 0.75f), topLeft = Offset(cx - bodyW * 0.5f, bodyTop), size = Size(bodyW, bodyH), style = Stroke(width = 2.dp.toPx()))
                    }
                    else -> { // subject_neon_outline
                        drawCircle(fxCol.copy(alpha = 0.50f * pulse), radius = headR + 2.dp.toPx(), center = Offset(cx, headY), style = Stroke(width = 4.dp.toPx()))
                        drawCircle(Color.White, radius = headR, center = Offset(cx, headY), style = Stroke(width = 1.8.dp.toPx()))
                        drawOval(fxCol.copy(alpha = 0.50f * pulse), topLeft = Offset(cx - bodyW * 0.5f, bodyTop), size = Size(bodyW, bodyH), style = Stroke(width = 4.dp.toPx()))
                        drawOval(Color.White, topLeft = Offset(cx - bodyW * 0.5f, bodyTop), size = Size(bodyW, bodyH), style = Stroke(width = 1.8.dp.toPx()))
                    }
                }
            }
        }
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFD0D0DC),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * True 1:1 Live Overlay Preview Tile using the exact ProceduralOverlayRenderer used in Preview & Export!
 */
@Composable
fun LiveOverlayPreviewTile(
    label: String,
    overlayType: String,
    blendMode: String,
    thumbBitmap: Bitmap?,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "ovTile_$overlayType")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ovPhase"
    )
    val imageBmp = remember(thumbBitmap) {
        if (thumbBitmap != null && !thumbBitmap.isRecycled) thumbBitmap.asImageBitmap() else null
    }
    val mockPlan = remember(overlayType, blendMode) {
        CompiledEffectsPlan(
            overlayLayers = listOf(
                EffectsOverlayLayer(
                    id = "prev_ov",
                    type = overlayType,
                    blendMode = blendMode,
                    startMs = 0L,
                    durationMs = 2000L,
                    opacity = 0.88f,
                    fadeInMs = 80L,
                    fadeOutMs = 80L
                )
            )
        )
    }

    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .graphicsLayer {
                    compositingStrategy = if (GpuBlendModeEngine.isTrueBlend(blendMode)) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .background(Color(0xFF14151C))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) accent else Color(0xFF2E303A),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            if (imageBmp != null) {
                Image(
                    bitmap = imageBmp,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    try {
                        ProceduralOverlayRenderer.drawOverlayLayers(
                            canvas = canvas.nativeCanvas,
                            plan = mockPlan,
                            globalTimeMs = (t * 1900f).toLong(),
                            w = size.width,
                            h = size.height
                        )
                    } catch (_: Throwable) {}
                }
            }
        }
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFD0D0DC),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * True 1:1 Animated Square Preview Tile for User-Created ("My Creates") AI Animations & Effects!
 * Parses the actual saved JSON and evaluates the REAL EffectsMotionEngine live on the user's video frame!
 */
@Composable
fun LiveCustomPresetSquareTile(
    title: String,
    jsonCode: String,
    thumbBitmap: Bitmap?,
    accent: Color,
    modifier: Modifier = Modifier,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val parsedPlan = remember(jsonCode) {
        val res = MakeEffectsSanitizer.parseAndSanitize(jsonCode)
        if (res is SanitizeResult.Success) {
            val sp = res.spec
            val baseStart = listOfNotNull(
                sp.visualEffects.minOfOrNull { it.startMs },
                sp.comboAnimations.minOfOrNull { it.startMs },
                sp.overlayLayers.minOfOrNull { it.startMs },
                sp.cameraKeyframes.minOfOrNull { it.timeMs }
            ).minOrNull() ?: 0L
            CompiledEffectsPlan(
                name = sp.name,
                comboAnimations = sp.comboAnimations.map { it.copy(startMs = (it.startMs - baseStart).coerceAtLeast(0L), durationMs = it.durationMs.coerceIn(400L, 1800L)) },
                visualEffects = sp.visualEffects.map { it.copy(startMs = (it.startMs - baseStart).coerceAtLeast(0L), durationMs = it.durationMs.coerceIn(400L, 1800L)) },
                overlayLayers = sp.overlayLayers.map { it.copy(startMs = (it.startMs - baseStart).coerceAtLeast(0L), durationMs = it.durationMs.coerceIn(400L, 1800L)) },
                subjectFx = sp.subjectFx,
                subjectFxLayers = sp.subjectFxLayers.map { it.copy(startMs = (it.startMs - baseStart).coerceAtLeast(0L), durationMs = it.durationMs.coerceIn(400L, 1800L)) },
                cameraKeyframes = sp.cameraKeyframes.map { it.copy(timeMs = (it.timeMs - baseStart).coerceAtLeast(0L)) }
            )
        } else null
    }

    val transition = rememberInfiniteTransition(label = "customTile_$title")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "customPhase"
    )
    val imageBmp = remember(thumbBitmap) {
        if (thumbBitmap != null && !thumbBitmap.isRecycled) thumbBitmap.asImageBitmap() else null
    }
    val simTimeMs = (t * 1500f).toLong()
    val eval = remember(parsedPlan, simTimeMs) {
        if (parsedPlan != null) EffectsMotionEngine.evaluate(parsedPlan, simTimeMs) else EffectsMotionEngine.NEUTRAL
    }

    Column(
        modifier = modifier.clickable(onClick = onApply),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF191A24))
                .border(1.2.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
        ) {
            if (imageBmp != null) {
                if (eval.rgbSplit > 0.05f || eval.glitch > 0.05f || eval.ghostEcho > 0.05f) {
                    val shift = (eval.rgbSplit * 10f + eval.glitch * 8f + eval.ghostEcho * 12f).coerceIn(2f, 12f)
                    Image(
                        bitmap = imageBmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.tint(Color(0x88FF2E63), BlendMode.Screen),
                        modifier = Modifier.fillMaxSize().graphicsLayer { translationX = -shift; alpha = 0.6f }
                    )
                    Image(
                        bitmap = imageBmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.tint(Color(0x8800E5FF), BlendMode.Screen),
                        modifier = Modifier.fillMaxSize().graphicsLayer { translationX = shift; alpha = 0.6f }
                    )
                }
                Image(
                    bitmap = imageBmp,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = eval.scale.coerceIn(0.65f, 1.85f)
                            scaleY = eval.scale.coerceIn(0.65f, 1.85f)
                            translationX = eval.panX * 42f
                            translationY = eval.panY * 42f
                            rotationZ = eval.rotationDeg
                        }
                )
            }
            if (parsedPlan != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        try {
                            EffectsMotionEngine.drawEffectsCanvasOverlay(
                                canvas = canvas.nativeCanvas,
                                eval = eval,
                                w = size.width,
                                h = size.height,
                                plan = parsedPlan,
                                globalTimeMs = simTimeMs
                            )
                        } catch (_: Throwable) {}
                    }
                }
            }
            // Top micro action pills (Edit pencil & Delete cross)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC12131A))
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(StudioIcons.EditPencil, "Edit", tint = Color.White, modifier = Modifier.size(10.dp))
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC12131A))
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Text("×", color = StudioRose, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        Text(
            text = title,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
