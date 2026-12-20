package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class CropHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP,
    BOTTOM,
    LEFT,
    RIGHT,
    MOVE
}

private data class CropAspectPresetOption(
    val id: String,
    val label: String,
    val ratio: Float?, // null = free, -1f = original clip ratio
    val boxW: Int,
    val boxH: Int
)

private val CROP_RATIO_OPTIONS = listOf(
    CropAspectPresetOption("free", "Free", null, 20, 20),
    CropAspectPresetOption("original", "Original", -1f, 20, 18),
    CropAspectPresetOption("1_1", "1:1", 1f, 19, 19),
    CropAspectPresetOption("4_5", "4:5", 4f / 5f, 17, 21),
    CropAspectPresetOption("9_16", "9:16", 9f / 16f, 13, 23),
    CropAspectPresetOption("16_9", "16:9", 16f / 9f, 23, 13),
    CropAspectPresetOption("3_4", "3:4", 3f / 4f, 16, 21),
    CropAspectPresetOption("4_3", "4:3", 4f / 3f, 21, 16),
    CropAspectPresetOption("2_3", "2:3", 2f / 3f, 15, 22),
    CropAspectPresetOption("3_2", "3:2", 3f / 2f, 22, 15)
)

fun resolveCropLockedPixelRatio(presetId: String, sourceAspectRatio: Float): Float? {
    val opt = CROP_RATIO_OPTIONS.find { it.id == presetId } ?: return null
    val r = opt.ratio ?: return null
    return if (r < 0f) sourceAspectRatio.coerceIn(0.15f, 4.0f) else r
}

fun computeCenteredCropForPreset(
    presetId: String,
    sourceAspectRatio: Float
): FloatArray {
    val safeSrc = sourceAspectRatio.coerceIn(0.15f, 4.0f)
    val targetPixelRatio = resolveCropLockedPixelRatio(presetId, safeSrc)
        ?: return floatArrayOf(0f, 0f, 1f, 1f)
    // Normalized box ratio: (cw * srcW) / (ch * srcH) = targetPixelRatio => cw / ch = targetPixelRatio / safeSrc
    val normRatio = (targetPixelRatio / safeSrc).coerceIn(0.1f, 10f)
    val cw: Float
    val ch: Float
    if (normRatio >= 1f) {
        cw = 1f
        ch = (1f / normRatio).coerceIn(0.08f, 1f)
    } else {
        ch = 1f
        cw = normRatio.coerceIn(0.08f, 1f)
    }
    val l = (1f - cw) * 0.5f
    val t = (1f - ch) * 0.5f
    return floatArrayOf(l, t, l + cw, t + ch)
}

@Composable
fun InteractiveCropBoxOverlay(
    cropLeft: Float,
    cropTop: Float,
    cropRight: Float,
    cropBottom: Float,
    cropAspectPreset: String,
    sourceWidth: Int,
    sourceHeight: Int,
    onCropChange: (Float, Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val safeSrcW = sourceWidth.coerceAtLeast(1)
    val safeSrcH = sourceHeight.coerceAtLeast(1)
    val srcRatio = (safeSrcW.toFloat() / safeSrcH.toFloat()).coerceIn(0.15f, 4.0f)

    val latestLeft by rememberUpdatedState(cropLeft.coerceIn(0f, 0.94f))
    val latestTop by rememberUpdatedState(cropTop.coerceIn(0f, 0.94f))
    val latestRight by rememberUpdatedState(cropRight.coerceIn(0.06f, 1f))
    val latestBottom by rememberUpdatedState(cropBottom.coerceIn(0.06f, 1f))
    val latestPreset by rememberUpdatedState(cropAspectPreset)
    val latestOnCropChange by rememberUpdatedState(onCropChange)

    var activeHandle by remember { mutableStateOf(CropHandle.NONE) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val stageRatio = boxW / boxH

        // Exact displayed video/photo rectangle fitted inside the stage
        val imgW = if (srcRatio < stageRatio) boxH * srcRatio else boxW
        val imgH = if (srcRatio > stageRatio) boxW / srcRatio else boxH
        val imgLeftPx = (boxW - imgW) * 0.5f
        val imgTopPx = (boxH - imgH) * 0.5f

        val hitRadiusPx = with(density) { 30.dp.toPx() }
        val handleLenPx = with(density) { 18.dp.toPx() }
        val sideBarHalfPx = with(density) { 12.dp.toPx() }
        val handleStrokePx = with(density) { 3.2.dp.toPx() }
        val borderStrokePx = with(density) { 1.2.dp.toPx() }
        val gridStrokePx = with(density) { 0.8.dp.toPx() }

        val minSpan = 0.06f
        val cl = latestLeft.coerceIn(0f, 1f - minSpan)
        val ct = latestTop.coerceIn(0f, 1f - minSpan)
        val cr = latestRight.coerceIn(cl + minSpan, 1f)
        val cb = latestBottom.coerceIn(ct + minSpan, 1f)

        val rectLeft = imgLeftPx + cl * imgW
        val rectTop = imgTopPx + ct * imgH
        val rectRight = imgLeftPx + cr * imgW
        val rectBottom = imgTopPx + cb * imgH
        val rectW = (rectRight - rectLeft).coerceAtLeast(2f)
        val rectH = (rectBottom - rectTop).coerceAtLeast(2f)

        val croppedPxW = (safeSrcW * (cr - cl)).roundToInt().coerceAtLeast(1)
        val croppedPxH = (safeSrcH * (cb - ct)).roundToInt().coerceAtLeast(1)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imgW, imgH, imgLeftPx, imgTopPx, srcRatio) {
                    var dragHandle = CropHandle.NONE
                    detectDragGestures(
                        onDragStart = { pos ->
                            val rL = imgLeftPx + latestLeft * imgW
                            val rT = imgTopPx + latestTop * imgH
                            val rR = imgLeftPx + latestRight * imgW
                            val rB = imgTopPx + latestBottom * imgH
                            val rCx = (rL + rR) * 0.5f
                            val rCy = (rT + rB) * 0.5f

                            val corners = listOf(
                                CropHandle.TOP_LEFT to Offset(rL, rT),
                                CropHandle.TOP_RIGHT to Offset(rR, rT),
                                CropHandle.BOTTOM_LEFT to Offset(rL, rB),
                                CropHandle.BOTTOM_RIGHT to Offset(rR, rB)
                            )
                            val sides = listOf(
                                CropHandle.TOP to Offset(rCx, rT),
                                CropHandle.BOTTOM to Offset(rCx, rB),
                                CropHandle.LEFT to Offset(rL, rCy),
                                CropHandle.RIGHT to Offset(rR, rCy)
                            )

                            val nearestCorner = corners
                                .map { (h, pt) -> h to hypot(pos.x - pt.x, pos.y - pt.y) }
                                .minByOrNull { it.second }
                            val nearestSide = sides
                                .map { (h, pt) -> h to hypot(pos.x - pt.x, pos.y - pt.y) }
                                .minByOrNull { it.second }

                            dragHandle = when {
                                nearestCorner != null && nearestCorner.second <= hitRadiusPx -> nearestCorner.first
                                nearestSide != null && nearestSide.second <= hitRadiusPx -> nearestSide.first
                                pos.x in (rL - hitRadiusPx * 0.4f)..(rR + hitRadiusPx * 0.4f) &&
                                    abs(pos.y - rT) <= hitRadiusPx * 0.65f -> CropHandle.TOP
                                pos.x in (rL - hitRadiusPx * 0.4f)..(rR + hitRadiusPx * 0.4f) &&
                                    abs(pos.y - rB) <= hitRadiusPx * 0.65f -> CropHandle.BOTTOM
                                pos.y in (rT - hitRadiusPx * 0.4f)..(rB + hitRadiusPx * 0.4f) &&
                                    abs(pos.x - rL) <= hitRadiusPx * 0.65f -> CropHandle.LEFT
                                pos.y in (rT - hitRadiusPx * 0.4f)..(rB + hitRadiusPx * 0.4f) &&
                                    abs(pos.x - rR) <= hitRadiusPx * 0.65f -> CropHandle.RIGHT
                                pos.x in rL..rR && pos.y in rT..rB -> CropHandle.MOVE
                                else -> CropHandle.NONE
                            }
                            activeHandle = dragHandle
                        },
                        onDragEnd = {
                            dragHandle = CropHandle.NONE
                            activeHandle = CropHandle.NONE
                        },
                        onDragCancel = {
                            dragHandle = CropHandle.NONE
                            activeHandle = CropHandle.NONE
                        },
                        onDrag = { change, dragAmount ->
                            if (dragHandle == CropHandle.NONE) return@detectDragGestures
                            change.consume()

                            val dx = dragAmount.x / imgW.coerceAtLeast(1f)
                            val dy = dragAmount.y / imgH.coerceAtLeast(1f)

                            var l = latestLeft
                            var t = latestTop
                            var r = latestRight
                            var b = latestBottom

                            val lockedPixelRatio = resolveCropLockedPixelRatio(latestPreset, srcRatio)
                            val normRatio = lockedPixelRatio?.let { (it / srcRatio).coerceIn(0.1f, 10f) }

                            if (dragHandle == CropHandle.MOVE) {
                                val w = (r - l).coerceIn(minSpan, 1f)
                                val h = (b - t).coerceIn(minSpan, 1f)
                                val nl = (l + dx).coerceIn(0f, 1f - w)
                                val nt = (t + dy).coerceIn(0f, 1f - h)
                                latestOnCropChange(nl, nt, nl + w, nt + h)
                                return@detectDragGestures
                            }

                            if (normRatio == null) {
                                // Freeform 8-handle resize (independent sides & corners)
                                when (dragHandle) {
                                    CropHandle.TOP_LEFT -> {
                                        l = (l + dx).coerceIn(0f, r - minSpan)
                                        t = (t + dy).coerceIn(0f, b - minSpan)
                                    }
                                    CropHandle.TOP_RIGHT -> {
                                        r = (r + dx).coerceIn(l + minSpan, 1f)
                                        t = (t + dy).coerceIn(0f, b - minSpan)
                                    }
                                    CropHandle.BOTTOM_LEFT -> {
                                        l = (l + dx).coerceIn(0f, r - minSpan)
                                        b = (b + dy).coerceIn(t + minSpan, 1f)
                                    }
                                    CropHandle.BOTTOM_RIGHT -> {
                                        r = (r + dx).coerceIn(l + minSpan, 1f)
                                        b = (b + dy).coerceIn(t + minSpan, 1f)
                                    }
                                    CropHandle.TOP -> t = (t + dy).coerceIn(0f, b - minSpan)
                                    CropHandle.BOTTOM -> b = (b + dy).coerceIn(t + minSpan, 1f)
                                    CropHandle.LEFT -> l = (l + dx).coerceIn(0f, r - minSpan)
                                    CropHandle.RIGHT -> r = (r + dx).coerceIn(l + minSpan, 1f)
                                    else -> {}
                                }
                                latestOnCropChange(l, t, r, b)
                            } else {
                                // Aspect-ratio locked resize from any of the 8 handles
                                val minW = maxOf(minSpan, minSpan * normRatio)
                                val minH = maxOf(minSpan, minSpan / normRatio)

                                when (dragHandle) {
                                    CropHandle.TOP_LEFT -> {
                                        val candW = (r - (l + dx)).coerceIn(minW, r)
                                        val candH = (b - (t + dy)).coerceIn(minH, b)
                                        var newW = if (abs(dx) >= abs(dy)) candW else candH * normRatio
                                        var newH = newW / normRatio
                                        if (newW > r) { newW = r; newH = newW / normRatio }
                                        if (newH > b) { newH = b; newW = newH * normRatio }
                                        if (newW >= minW && newH >= minH) {
                                            l = r - newW
                                            t = b - newH
                                        }
                                    }
                                    CropHandle.TOP_RIGHT -> {
                                        val maxW = 1f - l
                                        val candW = ((r + dx) - l).coerceIn(minW, maxW)
                                        val candH = (b - (t + dy)).coerceIn(minH, b)
                                        var newW = if (abs(dx) >= abs(dy)) candW else candH * normRatio
                                        var newH = newW / normRatio
                                        if (newW > maxW) { newW = maxW; newH = newW / normRatio }
                                        if (newH > b) { newH = b; newW = newH * normRatio }
                                        if (newW >= minW && newH >= minH) {
                                            r = l + newW
                                            t = b - newH
                                        }
                                    }
                                    CropHandle.BOTTOM_LEFT -> {
                                        val maxH = 1f - t
                                        val candW = (r - (l + dx)).coerceIn(minW, r)
                                        val candH = ((b + dy) - t).coerceIn(minH, maxH)
                                        var newW = if (abs(dx) >= abs(dy)) candW else candH * normRatio
                                        var newH = newW / normRatio
                                        if (newW > r) { newW = r; newH = newW / normRatio }
                                        if (newH > maxH) { newH = maxH; newW = newH * normRatio }
                                        if (newW >= minW && newH >= minH) {
                                            l = r - newW
                                            b = t + newH
                                        }
                                    }
                                    CropHandle.BOTTOM_RIGHT -> {
                                        val maxW = 1f - l
                                        val maxH = 1f - t
                                        val candW = ((r + dx) - l).coerceIn(minW, maxW)
                                        val candH = ((b + dy) - t).coerceIn(minH, maxH)
                                        var newW = if (abs(dx) >= abs(dy)) candW else candH * normRatio
                                        var newH = newW / normRatio
                                        if (newW > maxW) { newW = maxW; newH = newW / normRatio }
                                        if (newH > maxH) { newH = maxH; newW = newH * normRatio }
                                        if (newW >= minW && newH >= minH) {
                                            r = l + newW
                                            b = t + newH
                                        }
                                    }
                                    CropHandle.LEFT, CropHandle.RIGHT -> {
                                        val cy = (t + b) * 0.5f
                                        val newL = if (dragHandle == CropHandle.LEFT) (l + dx).coerceIn(0f, r - minW) else l
                                        val newR = if (dragHandle == CropHandle.RIGHT) (r + dx).coerceIn(l + minW, 1f) else r
                                        var newW = newR - newL
                                        var newH = newW / normRatio
                                        if (newH > 1f) { newH = 1f; newW = newH * normRatio }
                                        val finalL = if (dragHandle == CropHandle.LEFT) (r - newW).coerceIn(0f, 1f - newW) else l
                                        val finalR = finalL + newW
                                        val finalT = (cy - newH * 0.5f).coerceIn(0f, 1f - newH)
                                        l = finalL; r = finalR; t = finalT; b = finalT + newH
                                    }
                                    CropHandle.TOP, CropHandle.BOTTOM -> {
                                        val cx = (l + r) * 0.5f
                                        val newT = if (dragHandle == CropHandle.TOP) (t + dy).coerceIn(0f, b - minH) else t
                                        val newB = if (dragHandle == CropHandle.BOTTOM) (b + dy).coerceIn(t + minH, 1f) else b
                                        var newH = newB - newT
                                        var newW = newH * normRatio
                                        if (newW > 1f) { newW = 1f; newH = newW / normRatio }
                                        val finalT = if (dragHandle == CropHandle.TOP) (b - newH).coerceIn(0f, 1f - newH) else t
                                        val finalB = finalT + newH
                                        val finalL = (cx - newW * 0.5f).coerceIn(0f, 1f - newW)
                                        l = finalL; r = finalL + newW; t = finalT; b = finalB
                                    }
                                    else -> {}
                                }
                                latestOnCropChange(
                                    l.coerceIn(0f, 1f - minSpan),
                                    t.coerceIn(0f, 1f - minSpan),
                                    r.coerceIn(minSpan, 1f),
                                    b.coerceIn(minSpan, 1f)
                                )
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dimColor = Color.Black.copy(alpha = 0.62f)
                // 4 dark overlay bands outside crop rectangle
                if (rectTop > 0f) {
                    drawRect(dimColor, Offset(0f, 0f), Size(size.width, rectTop))
                }
                if (rectBottom < size.height) {
                    drawRect(dimColor, Offset(0f, rectBottom), Size(size.width, size.height - rectBottom))
                }
                if (rectLeft > 0f) {
                    drawRect(dimColor, Offset(0f, rectTop), Size(rectLeft, rectH))
                }
                if (rectRight < size.width) {
                    drawRect(dimColor, Offset(rectRight, rectTop), Size(size.width - rectRight, rectH))
                }

                // Rule-of-thirds 3x3 grid inside crop rectangle
                val gridColor = Color.White.copy(alpha = if (activeHandle != CropHandle.NONE) 0.62f else 0.38f)
                val gx1 = rectLeft + rectW / 3f
                val gx2 = rectLeft + rectW * 2f / 3f
                val gy1 = rectTop + rectH / 3f
                val gy2 = rectTop + rectH * 2f / 3f
                drawLine(gridColor, Offset(gx1, rectTop), Offset(gx1, rectBottom), strokeWidth = gridStrokePx)
                drawLine(gridColor, Offset(gx2, rectTop), Offset(gx2, rectBottom), strokeWidth = gridStrokePx)
                drawLine(gridColor, Offset(rectLeft, gy1), Offset(rectRight, gy1), strokeWidth = gridStrokePx)
                drawLine(gridColor, Offset(rectLeft, gy2), Offset(rectRight, gy2), strokeWidth = gridStrokePx)

                // Outer crisp white border
                drawRect(
                    color = Color.White.copy(alpha = 0.92f),
                    topLeft = Offset(rectLeft, rectTop),
                    size = Size(rectW, rectH),
                    style = Stroke(width = borderStrokePx)
                )

                // Clamp arm lengths when crop box is dragged very small
                val armX = handleLenPx.coerceAtMost(rectW * 0.35f)
                val armY = handleLenPx.coerceAtMost(rectH * 0.35f)
                val midX = sideBarHalfPx.coerceAtMost(rectW * 0.22f)
                val midY = sideBarHalfPx.coerceAtMost(rectH * 0.22f)
                val cx = (rectLeft + rectRight) * 0.5f
                val cy = (rectTop + rectBottom) * 0.5f

                // 4 Corner L-bracket handles
                val cColor = Color.White
                // Top-Left
                drawLine(cColor, Offset(rectLeft, rectTop), Offset(rectLeft + armX, rectTop), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(rectLeft, rectTop), Offset(rectLeft, rectTop + armY), handleStrokePx, StrokeCap.Square)
                // Top-Right
                drawLine(cColor, Offset(rectRight, rectTop), Offset(rectRight - armX, rectTop), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(rectRight, rectTop), Offset(rectRight, rectTop + armY), handleStrokePx, StrokeCap.Square)
                // Bottom-Left
                drawLine(cColor, Offset(rectLeft, rectBottom), Offset(rectLeft + armX, rectBottom), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(rectLeft, rectBottom), Offset(rectLeft, rectBottom - armY), handleStrokePx, StrokeCap.Square)
                // Bottom-Right
                drawLine(cColor, Offset(rectRight, rectBottom), Offset(rectRight - armX, rectBottom), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(rectRight, rectBottom), Offset(rectRight, rectBottom - armY), handleStrokePx, StrokeCap.Square)

                // 4 Mid-edge straight handles (total = 8 handles!)
                // Top center
                drawLine(cColor, Offset(cx - midX, rectTop), Offset(cx + midX, rectTop), handleStrokePx, StrokeCap.Round)
                // Bottom center
                drawLine(cColor, Offset(cx - midX, rectBottom), Offset(cx + midX, rectBottom), handleStrokePx, StrokeCap.Round)
                // Left center
                drawLine(cColor, Offset(rectLeft, cy - midY), Offset(rectLeft, cy + midY), handleStrokePx, StrokeCap.Round)
                // Right center
                drawLine(cColor, Offset(rectRight, cy - midY), Offset(rectRight, cy + midY), handleStrokePx, StrokeCap.Round)
            }

            // Center live W×H dimension label positioned inside the crop box
            val centerXdp = with(density) { ((rectLeft + rectRight) * 0.5f).toDp() }
            val centerYdp = with(density) { ((rectTop + rectBottom) * 0.5f).toDp() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .padding(
                            start = (centerXdp - 44.dp).coerceAtLeast(4.dp),
                            top = (centerYdp - 13.dp).coerceAtLeast(4.dp)
                        )
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${croppedPxW}×${croppedPxH}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun CropToolBottomPanel(
    state: EditSnapshot,
    sourceWidth: Int,
    sourceHeight: Int,
    onSelectAspectPreset: (String) -> Unit,
    onResetCrop: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onRotate90: () -> Unit = {},
    onFlipHorizontal: () -> Unit = {}
) {
    val safeW = sourceWidth.coerceAtLeast(1)
    val safeH = sourceHeight.coerceAtLeast(1)
    val outW = (safeW * (state.cropRight - state.cropLeft)).roundToInt().coerceAtLeast(1)
    val outH = (safeH * (state.cropBottom - state.cropTop)).roundToInt().coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top row: [Cancel X] [Reset] ... [W x H] ... [Check ✓]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF282830))
                        .clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CloseCross,
                        contentDescription = "Cancel Crop",
                        tint = Color(0xFFD0D0D8),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF282830))
                        .clickable(onClick = onResetCrop),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.Undo,
                        contentDescription = "Reset Crop",
                        tint = if (state.hasActiveCrop()) StudioCyan else Color(0xFF9A9AA6),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (state.rotationDeg != 0) StudioCyan.copy(alpha = 0.20f) else Color(0xFF282830))
                        .border(1.dp, if (state.rotationDeg != 0) StudioCyan else Color(0xFF3E3E48), RoundedCornerShape(8.dp))
                        .clickable(onClick = onRotate90)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.rotationDeg == 0) "↻ 90°" else "↻ ${state.rotationDeg}°",
                        color = if (state.rotationDeg != 0) StudioCyan else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (state.flipHorizontal) StudioCyan.copy(alpha = 0.20f) else Color(0xFF282830))
                        .border(1.dp, if (state.flipHorizontal) StudioCyan else Color(0xFF3E3E48), RoundedCornerShape(8.dp))
                        .clickable(onClick = onFlipHorizontal)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⇄ Flip",
                        color = if (state.flipHorizontal) StudioCyan else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF24242C))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${outW}×${outH}",
                        color = Color(0xFFD4D4DC),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Apply Crop",
                    tint = StudioBg,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Bottom scrollable ratio chips matching InShot Crop bar (Free, Original, 1:1, 4:5, 9:16, 16:9, ...)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CROP_RATIO_OPTIONS.forEach { opt ->
                val isSelected = state.cropAspectPreset == opt.id
                Column(
                    modifier = Modifier
                        .width(56.dp)
                        .height(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color.White else StudioSurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) Color.White else StudioBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectAspectPreset(opt.id) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.height(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = opt.boxW.dp, height = opt.boxH.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .border(
                                    width = 1.5.dp,
                                    color = if (isSelected) StudioBg else TextSecondary,
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                    }
                    Text(
                        text = opt.label,
                        color = if (isSelected) StudioBg else TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
