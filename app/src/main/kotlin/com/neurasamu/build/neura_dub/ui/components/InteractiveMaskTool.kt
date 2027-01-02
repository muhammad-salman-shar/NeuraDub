package com.neurasamu.build.neura_dub.ui.components

import kotlin.math.atan2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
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
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.ParametricMaskRenderer
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private enum class MaskDragHandle {
    NONE, MOVE, RESIZE_TOP, RESIZE_BOTTOM, RESIZE_RIGHT, RESIZE_LEFT, ROTATE_LINE, CORNER_RADIUS
}

/**
 * Pure-Kotlin exact contour handle anchor coordinates (in mask-local px) for all 9 mask shapes,
 * ensuring every reshape button sits directly on the visible cyan contour line.
 */
internal data class MaskContourHandles(
    val top: Pair<Float, Float>? = null,
    val bottom: Pair<Float, Float>? = null,
    val right: Pair<Float, Float>? = null,
    val left: Pair<Float, Float>? = null,
    val rotateLine: Pair<Float, Float>? = null,
    val corner: Pair<Float, Float>? = null
)

internal fun computeMaskContourHandlesLocal(
    shape: String,
    rw: Float,
    rh: Float,
    halfBand: Float,
    boxMin: Float,
    cornerRadius: Float
): MaskContourHandles {
    val hw = rw * 0.5f
    val hh = rh * 0.5f
    return when (shape) {
        "linear" -> MaskContourHandles(
            rotateLine = (boxMin * 0.28f) to 0f
        )
        "split" -> MaskContourHandles(
            top = 0f to -halfBand,
            bottom = 0f to halfBand
        )
        "triangle" -> MaskContourHandles(
            top = 0f to -hh,
            bottom = 0f to hh,
            right = (hw * 0.5f) to 0f,
            left = (-hw * 0.5f) to 0f
        )
        "heart" -> MaskContourHandles(
            top = 0f to (-hh * 0.46f),
            bottom = 0f to (hh * 0.92f),
            right = (hw * 0.8775f) to (-hh * 0.194f),
            left = (-hw * 0.8775f) to (-hh * 0.194f)
        )
        "teardrop" -> MaskContourHandles(
            top = 0f to -hh,
            bottom = 0f to hh,
            right = hw to (hh * 0.40f),
            left = -hw to (hh * 0.40f)
        )
        "star" -> MaskContourHandles(
            top = 0f to -hh,
            bottom = 0f to (hh * 0.42f),
            right = (hw * 0.951f) to (-hh * 0.309f),
            left = (-hw * 0.951f) to (-hh * 0.309f)
        )
        "rect" -> {
            val c = min(rw, rh) * cornerRadius.coerceIn(0f, 0.5f)
            val cornerOffset = c * 0.293f
            MaskContourHandles(
                top = 0f to -hh,
                bottom = 0f to hh,
                right = hw to 0f,
                left = -hw to 0f,
                corner = (-hw + cornerOffset) to (-hh + cornerOffset)
            )
        }
        else -> MaskContourHandles(
            top = 0f to -hh,
            bottom = 0f to hh,
            right = hw to 0f,
            left = -hw to 0f
        )
    }
}

private data class InShotMaskOption(
    val id: String,
    val label: String
)

private val INSHOT_MASK_OPTIONS = listOf(
    InShotMaskOption("none", "None"),
    InShotMaskOption("linear", "Linear"),
    InShotMaskOption("split", "Mirror"),
    InShotMaskOption("rect", "Rect"),
    InShotMaskOption("circle", "Circle"),
    InShotMaskOption("heart", "Heart"),
    InShotMaskOption("pill", "Pill"),
    InShotMaskOption("teardrop", "Drop"),
    InShotMaskOption("triangle", "Triangle"),
    InShotMaskOption("star", "Star")
)

@Composable
fun InteractiveMaskStageOverlay(
    activeMask: EffectsMaskLayer?,
    onUpdateMask: ((EffectsMaskLayer) -> EffectsMaskLayer) -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeMask == null) return
    val density = LocalDensity.current
    val latestMask by rememberUpdatedState(activeMask)
    val latestUpdate by rememberUpdatedState(onUpdateMask)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val hitPx = with(density) { 26.dp.toPx() }
        val outlineStroke = with(density) { 2.dp.toPx() }
        val handleR = with(density) { 8.5.dp.toPx() }

        val m = latestMask
        val cx = m.x.coerceIn(0.02f, 0.98f) * boxW
        val cy = m.y.coerceIn(0.02f, 0.98f) * boxH
        val rw = (boxW * m.width.coerceIn(0.08f, 1.6f)).coerceAtLeast(24f)
        val rh = (boxH * m.height.coerceIn(0.08f, 1.6f)).coerceAtLeast(24f)
        val halfBand = (min(boxW, boxH) * 0.5f * m.height.coerceIn(0.05f, 1.2f)).coerceAtLeast(14f)

        val rad = Math.toRadians(m.rotationDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        fun localToStage(lx: Float, ly: Float): Offset =
            Offset(cx + lx * cosA - ly * sinA, cy + lx * sinA + ly * cosA)

        val handlesLocal = computeMaskContourHandlesLocal(
            shape = m.shape,
            rw = rw,
            rh = rh,
            halfBand = halfBand,
            boxMin = min(boxW, boxH),
            cornerRadius = m.cornerRadius
        )
        val topHandlePt = handlesLocal.top?.let { localToStage(it.first, it.second) }
        val bottomHandlePt = handlesLocal.bottom?.let { localToStage(it.first, it.second) }
        val rightHandlePt = handlesLocal.right?.let { localToStage(it.first, it.second) }
        val leftHandlePt = handlesLocal.left?.let { localToStage(it.first, it.second) }
        val rotateLineHandlePt = handlesLocal.rotateLine?.let { localToStage(it.first, it.second) }
        val cornerHandlePt = handlesLocal.corner?.let { localToStage(it.first, it.second) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxW, boxH, m.id, m.shape) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val startPos = firstDown.position

                        val cur = latestMask
                        val curCx = cur.x.coerceIn(0.02f, 0.98f) * boxW
                        val curCy = cur.y.coerceIn(0.02f, 0.98f) * boxH
                        val curRw = (boxW * cur.width.coerceIn(0.08f, 1.6f)).coerceAtLeast(24f)
                        val curRh = (boxH * cur.height.coerceIn(0.08f, 1.6f)).coerceAtLeast(24f)
                        val curHalfBand = (min(boxW, boxH) * 0.5f * cur.height.coerceIn(0.05f, 1.2f)).coerceAtLeast(14f)
                        val curRad = Math.toRadians(cur.rotationDeg.toDouble())
                        val cA = cos(curRad).toFloat()
                        val sA = sin(curRad).toFloat()
                        fun pt(pair: Pair<Float, Float>) = Offset(
                            curCx + pair.first * cA - pair.second * sA,
                            curCy + pair.first * sA + pair.second * cA
                        )

                        val curHandles = computeMaskContourHandlesLocal(
                            shape = cur.shape,
                            rw = curRw,
                            rh = curRh,
                            halfBand = curHalfBand,
                            boxMin = min(boxW, boxH),
                            cornerRadius = cur.cornerRadius
                        )
                        val tPt = curHandles.top?.let(::pt)
                        val bPt = curHandles.bottom?.let(::pt)
                        val rPt = curHandles.right?.let(::pt)
                        val lPt = curHandles.left?.let(::pt)
                        val rotPt = curHandles.rotateLine?.let(::pt)
                        val crPt = curHandles.corner?.let(::pt)

                        val dragMode = when {
                            rotPt != null && hypot(startPos.x - rotPt.x, startPos.y - rotPt.y) <= hitPx -> MaskDragHandle.ROTATE_LINE
                            tPt != null && hypot(startPos.x - tPt.x, startPos.y - tPt.y) <= hitPx -> MaskDragHandle.RESIZE_TOP
                            bPt != null && hypot(startPos.x - bPt.x, startPos.y - bPt.y) <= hitPx -> MaskDragHandle.RESIZE_BOTTOM
                            rPt != null && hypot(startPos.x - rPt.x, startPos.y - rPt.y) <= hitPx -> MaskDragHandle.RESIZE_RIGHT
                            lPt != null && hypot(startPos.x - lPt.x, startPos.y - lPt.y) <= hitPx -> MaskDragHandle.RESIZE_LEFT
                            crPt != null && hypot(startPos.x - crPt.x, startPos.y - crPt.y) <= hitPx -> MaskDragHandle.CORNER_RADIUS
                            else -> MaskDragHandle.MOVE
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.count { it.pressed }
                            if (activePointers == 0) break

                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rot = event.calculateRotation()

                            if (activePointers >= 2) {
                                // 2-finger pinch scale + twist rotate + pan
                                latestUpdate { prev ->
                                    val nextW = (prev.width * zoom).coerceIn(0.08f, 1.6f)
                                    val nextH = (prev.height * zoom).coerceIn(0.08f, 1.6f)
                                    val nextRot = (prev.rotationDeg + rot) % 360f
                                    prev.copy(
                                        x = (prev.x + pan.x / boxW).coerceIn(0.02f, 0.98f),
                                        y = (prev.y + pan.y / boxH).coerceIn(0.02f, 0.98f),
                                        width = nextW,
                                        height = nextH,
                                        rotationDeg = nextRot
                                    )
                                }
                            } else if (pan != Offset.Zero) {
                                val pointerPos = event.changes.firstOrNull { it.pressed }?.position
                                latestUpdate { prev ->
                                    val pRad = Math.toRadians(prev.rotationDeg.toDouble())
                                    val pCos = cos(pRad).toFloat()
                                    val pSin = sin(pRad).toFloat()
                                    val localDx = pan.x * pCos + pan.y * pSin
                                    val localDy = -pan.x * pSin + pan.y * pCos
                                    val hDenom = if (prev.shape == "split") min(boxW, boxH) else boxH
                                    when (dragMode) {
                                        MaskDragHandle.MOVE -> prev.copy(
                                            x = (prev.x + pan.x / boxW).coerceIn(0.02f, 0.98f),
                                            y = (prev.y + pan.y / boxH).coerceIn(0.02f, 0.98f)
                                        )
                                        MaskDragHandle.RESIZE_TOP -> {
                                            val deltaH = (-localDy * 2f) / hDenom
                                            prev.copy(height = (prev.height + deltaH).coerceIn(0.08f, 1.6f))
                                        }
                                        MaskDragHandle.RESIZE_BOTTOM -> {
                                            val deltaH = (localDy * 2f) / hDenom
                                            prev.copy(height = (prev.height + deltaH).coerceIn(0.08f, 1.6f))
                                        }
                                        MaskDragHandle.RESIZE_RIGHT -> {
                                            val deltaW = (localDx * 2f) / boxW
                                            prev.copy(width = (prev.width + deltaW).coerceIn(0.08f, 1.6f))
                                        }
                                        MaskDragHandle.RESIZE_LEFT -> {
                                            val deltaW = (-localDx * 2f) / boxW
                                            prev.copy(width = (prev.width + deltaW).coerceIn(0.08f, 1.6f))
                                        }
                                        MaskDragHandle.ROTATE_LINE -> {
                                            if (pointerPos != null) {
                                                val pCx = prev.x * boxW
                                                val pCy = prev.y * boxH
                                                val deg = Math.toDegrees(atan2((pointerPos.y - pCy).toDouble(), (pointerPos.x - pCx).toDouble())).toFloat()
                                                prev.copy(rotationDeg = deg)
                                            } else prev
                                        }
                                        MaskDragHandle.CORNER_RADIUS -> {
                                            val deltaR = (localDx + localDy) / (min(boxW, boxH) * 0.45f)
                                            prev.copy(cornerRadius = (prev.cornerRadius + deltaR).coerceIn(0f, 0.5f))
                                        }
                                        else -> prev
                                    }
                                }
                            }
                            event.changes.forEach { if (it.pressed) it.consume() }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cyan = StudioCyan
                withTransform({
                    translate(cx, cy)
                    rotate(m.rotationDeg, Offset.Zero)
                }) {
                    when (m.shape) {
                        "linear" -> {
                            drawLine(cyan, Offset(-boxW, 0f), Offset(boxW, 0f), strokeWidth = outlineStroke)
                        }
                        "split" -> {
                            drawLine(cyan, Offset(-boxW, -halfBand), Offset(boxW, -halfBand), strokeWidth = outlineStroke)
                            drawLine(cyan, Offset(-boxW, halfBand), Offset(boxW, halfBand), strokeWidth = outlineStroke)
                        }
                        else -> {
                            val composePath = ParametricMaskRenderer.buildShapePath(m.shape, rw, rh, m.cornerRadius).asComposePath()
                            drawPath(composePath, color = cyan, style = Stroke(width = outlineStroke))
                        }
                    }
                }

                fun drawVerticalHandle(pt: Offset) {
                    drawCircle(Color.White, radius = handleR, center = pt)
                    drawCircle(cyan, radius = handleR, center = pt, style = Stroke(width = 2f))
                    drawLine(Color.Black, Offset(pt.x, pt.y - 3.8f), Offset(pt.x, pt.y + 3.8f), strokeWidth = 2.2f, cap = StrokeCap.Round)
                }

                fun drawHorizontalHandle(pt: Offset) {
                    drawCircle(Color.White, radius = handleR, center = pt)
                    drawCircle(cyan, radius = handleR, center = pt, style = Stroke(width = 2f))
                    drawLine(Color.Black, Offset(pt.x - 3.8f, pt.y), Offset(pt.x + 3.8f, pt.y), strokeWidth = 2.2f, cap = StrokeCap.Round)
                }

                topHandlePt?.let(::drawVerticalHandle)
                bottomHandlePt?.let(::drawVerticalHandle)
                rightHandlePt?.let(::drawHorizontalHandle)
                leftHandlePt?.let(::drawHorizontalHandle)
                rotateLineHandlePt?.let { pt ->
                    drawCircle(Color.White, radius = handleR, center = pt)
                    drawCircle(cyan, radius = handleR, center = pt, style = Stroke(width = 2f))
                    drawCircle(cyan, radius = 3.2f, center = pt)
                }
                cornerHandlePt?.let { pt ->
                    drawCircle(StudioCyan, radius = handleR * 0.82f, center = pt)
                    drawCircle(Color.White, radius = handleR * 0.82f, center = pt, style = Stroke(width = 2f))
                }
            }
        }
    }
}

@Composable
fun MaskToolBottomPanel(
    state: EditSnapshot,
    totalDurationMs: Long,
    currentTimeMs: Long = 0L,
    selectedMaskId: String? = null,
    onSelectMask: (String?) -> Unit = {},
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val allMasks = state.activeEffectsPlan?.maskLayers.orEmpty()
    val activeMask = allMasks.find { it.id == selectedMaskId } ?: allMasks.lastOrNull()
    val selectedShape = activeMask?.shape ?: "none"

    fun upsertMask(transform: (EffectsMaskLayer) -> EffectsMaskLayer) {
        onUpdateEdit { snap ->
            val plan = snap.activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 4, name = "Mask Edit")
            val list = plan.maskLayers
            val targetId = selectedMaskId ?: list.lastOrNull()?.id
            val updated = if (list.isEmpty() || targetId == null || list.none { it.id == targetId }) {
                val newId = "mask_${System.currentTimeMillis() % 100000L}"
                val startAt = currentTimeMs.coerceIn(0L, (totalDurationMs - 500L).coerceAtLeast(0L))
                val dur = (totalDurationMs - startAt).coerceIn(1_000L, totalDurationMs.coerceAtLeast(1_000L))
                val created = transform(EffectsMaskLayer(id = newId, shape = "circle", startMs = startAt, durationMs = dur, laneIndex = list.size.coerceAtMost(7)))
                onSelectMask(created.id)
                list + created
            } else {
                list.map { m -> if (m.id == targetId) transform(m) else m }
            }
            snap.copy(activeEffectsPlan = plan.copy(maskLayers = updated))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top row: [X] [Invert] [Live Info] [Reset] [✓]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF282830))
                        .clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(StudioIcons.CloseCross, "Cancel", tint = Color(0xFFD0D0D8), modifier = Modifier.size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (activeMask?.invert == true) StudioCyan else Color(0xFF262632))
                        .border(1.dp, if (activeMask?.invert == true) StudioCyan else StudioBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = activeMask != null) {
                            upsertMask { it.copy(invert = !it.invert) }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (activeMask?.invert == true) "Inverted" else "Invert",
                        color = if (activeMask?.invert == true) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E3A3A))
                        .border(1.dp, StudioCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable {
                            val newId = "mask_${System.currentTimeMillis() % 100000L}"
                            val startAt = currentTimeMs.coerceIn(0L, (totalDurationMs - 500L).coerceAtLeast(0L))
                            val dur = minOf(3_000L, (totalDurationMs - startAt).coerceAtLeast(500L))
                            val nextLane = (allMasks.maxOfOrNull { it.laneIndex }?.plus(1) ?: 0).coerceIn(0, 7)
                            onUpdateEdit { snap ->
                                val plan = snap.activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 4, name = "Mask Edit")
                                val created = EffectsMaskLayer(
                                    id = newId,
                                    shape = "circle",
                                    startMs = startAt,
                                    durationMs = dur,
                                    laneIndex = nextLane
                                )
                                snap.copy(activeEffectsPlan = plan.copy(maskLayers = plan.maskLayers + created))
                            }
                            onSelectMask(newId)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("+ Layer", color = StudioCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                if (activeMask != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF3A1D24))
                            .clickable {
                                val delId = activeMask.id
                                onUpdateEdit { snap ->
                                    val plan = snap.activeEffectsPlan ?: return@onUpdateEdit snap
                                    val rem = plan.maskLayers.filterNot { it.id == delId }
                                    snap.copy(activeEffectsPlan = plan.copy(maskLayers = rem))
                                }
                                onSelectMask(allMasks.filterNot { it.id == delId }.lastOrNull()?.id)
                            }
                            .padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Text("Del", color = Color(0xFFFF7A8A), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(
                text = if (activeMask == null) "Select Mask Shape"
                else "${selectedShape.replaceFirstChar { it.uppercase() }} · Feather ${(activeMask.feather * 100).toInt()}%",
                color = Color(0xFFD5D5DE),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF282830))
                        .clickable(enabled = activeMask != null) {
                            upsertMask {
                                it.copy(x = 0.5f, y = 0.5f, width = 0.65f, height = 0.65f, rotationDeg = 0f, feather = 0.08f, cornerRadius = 0.08f, invert = false)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(StudioIcons.Undo, "Reset Mask", tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(StudioCyan)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(StudioIcons.CheckMark, "Apply Mask", tint = StudioBg, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Compact live Feather & Corner Radius fine-tune row when a mask is active
        if (activeMask != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Feather", color = Color(0xFF9E9EA8), fontSize = 10.sp, modifier = Modifier.width(44.dp))
                Slider(
                    value = activeMask.feather.coerceIn(0f, 1f),
                    onValueChange = { v -> upsertMask { it.copy(feather = v) } },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f).height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
                if (activeMask.shape == "rect") {
                    Text("Radius", color = Color(0xFF9E9EA8), fontSize = 10.sp)
                    Slider(
                        value = activeMask.cornerRadius.coerceIn(0f, 0.5f),
                        onValueChange = { v -> upsertMask { it.copy(cornerRadius = v) } },
                        valueRange = 0f..0.5f,
                        modifier = Modifier.weight(0.75f).height(24.dp),
                        colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                    )
                }
            }
        }

        // Scrollable InShot Mask Shapes strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            INSHOT_MASK_OPTIONS.forEach { opt ->
                val isSelected = selectedShape == opt.id
                Column(
                    modifier = Modifier
                        .width(58.dp)
                        .height(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color.White else StudioSurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) Color.White else StudioBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            if (opt.id == "none") {
                                onUpdateEdit { snap ->
                                    val plan = snap.activeEffectsPlan ?: return@onUpdateEdit snap
                                    snap.copy(activeEffectsPlan = plan.copy(maskLayers = emptyList()))
                                }
                            } else {
                                upsertMask { prev ->
                                    val defaultW = when (opt.id) {
                                        "pill" -> 0.42f
                                        else -> 0.65f
                                    }
                                    val defaultH = when (opt.id) {
                                        "split" -> 0.42f
                                        "pill" -> 0.72f
                                        else -> 0.65f
                                    }
                                    prev.copy(
                                        shape = opt.id,
                                        startMs = 0L,
                                        durationMs = totalDurationMs.coerceAtLeast(1000L),
                                        width = defaultW,
                                        height = defaultH
                                    )
                                }
                            }
                        }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    MaskShapeThumbIcon(
                        shapeId = opt.id,
                        tint = if (isSelected) StudioBg else Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = opt.label,
                        color = if (isSelected) StudioBg else Color(0xFFE0E0E6),
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MaskShapeThumbIcon(shapeId: String, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 2.dp.toPx())
        when (shapeId) {
            "none" -> {
                drawCircle(tint, radius = min(w, h) * 0.36f, style = stroke)
                drawLine(tint, Offset(w * 0.24f, h * 0.76f), Offset(w * 0.76f, h * 0.24f), strokeWidth = 2.dp.toPx())
            }
            "linear" -> {
                drawLine(tint, Offset(w * 0.14f, h * 0.5f), Offset(w * 0.86f, h * 0.5f), strokeWidth = 2.2.dp.toPx())
                drawRect(tint.copy(alpha = 0.28f), Offset(w * 0.14f, h * 0.5f), Size(w * 0.72f, h * 0.32f))
            }
            "split" -> {
                drawLine(tint, Offset(w * 0.14f, h * 0.32f), Offset(w * 0.86f, h * 0.32f), strokeWidth = 2.dp.toPx())
                drawLine(tint, Offset(w * 0.14f, h * 0.68f), Offset(w * 0.86f, h * 0.68f), strokeWidth = 2.dp.toPx())
            }
            else -> {
                val p = ParametricMaskRenderer.buildShapePath(shapeId, w * 0.74f, h * 0.74f, 0.12f).asComposePath()
                withTransform({ translate(w * 0.5f, h * 0.5f) }) {
                    drawPath(p, color = tint, style = stroke)
                }
            }
        }
    }
}
