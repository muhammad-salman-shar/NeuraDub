package com.neurasamu.build.neura_dub.ui.components.keyframes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

data class KeyframeEvalSample(
    val scale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDeg: Float = 0f,
    val easing: String = "ease_in_out"
)

fun interpolateCameraKeyframes(
    kfs: List<EffectsCameraKeyframe>,
    timeMs: Long
): KeyframeEvalSample {
    if (kfs.isEmpty()) return KeyframeEvalSample()
    val sorted = kfs.sortedBy { it.timeMs }
    if (sorted.size == 1 || timeMs <= sorted.first().timeMs) {
        val k = sorted.first()
        return KeyframeEvalSample(k.scale, k.panX, k.panY, k.rotationDeg, k.easing)
    }
    if (timeMs >= sorted.last().timeMs) {
        val k = sorted.last()
        return KeyframeEvalSample(k.scale, k.panX, k.panY, k.rotationDeg, k.easing)
    }
    var a = sorted.first()
    var b = sorted.last()
    for (i in 0 until sorted.size - 1) {
        if (timeMs in sorted[i].timeMs..sorted[i + 1].timeMs) {
            a = sorted[i]
            b = sorted[i + 1]
            break
        }
    }
    val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
    val rawT = ((timeMs - a.timeMs) / span).coerceIn(0f, 1f)
    val t = when (b.easing) {
        "linear" -> rawT
        "ease_in" -> rawT * rawT
        "ease_out" -> 1f - (1f - rawT) * (1f - rawT)
        else -> rawT * rawT * (3f - 2f * rawT)
    }
    return KeyframeEvalSample(
        scale = a.scale + (b.scale - a.scale) * t,
        panX = a.panX + (b.panX - a.panX) * t,
        panY = a.panY + (b.panY - a.panY) * t,
        rotationDeg = a.rotationDeg + (b.rotationDeg - a.rotationDeg) * t,
        easing = b.easing
    )
}

fun upsertCameraKeyframe(
    snapshot: EditSnapshot,
    timeMs: Long,
    transform: (EffectsCameraKeyframe) -> EffectsCameraKeyframe
): Pair<EditSnapshot, String> {
    val plan = snapshot.activeEffectsPlan ?: CompiledEffectsPlan(name = "Keyframes")
    val list = plan.cameraKeyframes.toMutableList()
    val nearIdx = list.indexOfFirst { abs(it.timeMs - timeMs) <= 120L }
    val targetId: String
    if (nearIdx >= 0) {
        val updated = transform(list[nearIdx])
        list[nearIdx] = updated
        targetId = updated.id
    } else {
        val sample = interpolateCameraKeyframes(list, timeMs)
        val created = transform(
            EffectsCameraKeyframe(
                id = "kf_${UUID.randomUUID().toString().take(8)}",
                timeMs = timeMs.coerceAtLeast(0L),
                scale = sample.scale,
                panX = sample.panX,
                panY = sample.panY,
                rotationDeg = sample.rotationDeg,
                easing = sample.easing
            )
        )
        list += created
        targetId = created.id
    }
    val sorted = list.sortedBy { it.timeMs }
    return snapshot.copy(activeEffectsPlan = plan.copy(cameraKeyframes = sorted)) to targetId
}

private enum class KfControlTab {
    SCALE, POSITION, ROTATION, GRAPH
}

@Composable
fun KeyframeToolBottomPanel(
    state: EditSnapshot,
    currentTimeMs: Long,
    selectedKeyframeId: String?,
    onSelectKeyframe: (String?) -> Unit,
    onJumpToMs: (Long) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val kfs = remember(state.activeEffectsPlan?.cameraKeyframes) {
        state.activeEffectsPlan?.cameraKeyframes.orEmpty().sortedBy { it.timeMs }
    }
    val nearKf = kfs.find { abs(it.timeMs - currentTimeMs) <= 120L }
    val activeSample = remember(kfs, currentTimeMs) {
        interpolateCameraKeyframes(kfs, currentTimeMs)
    }
    var activeTab by remember { mutableStateOf(KfControlTab.SCALE) }

    val prevKf = kfs.lastOrNull { it.timeMs < currentTimeMs - 120L }
    val nextKf = kfs.firstOrNull { it.timeMs > currentTimeMs + 120L }

    fun updateAtPlayhead(transform: (EffectsCameraKeyframe) -> EffectsCameraKeyframe) {
        var newId: String? = null
        onUpdateEdit { s ->
            val (nextSnap, id) = upsertCameraKeyframe(s, currentTimeMs, transform)
            newId = id
            nextSnap
        }
        if (newId != null) onSelectKeyframe(newId)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Keyframe Controls Card (Scale / Position / Rotation / Graph Easing)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF21232C))
                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KfTabChip("Zoom", activeTab == KfControlTab.SCALE) { activeTab = KfControlTab.SCALE }
                    KfTabChip("Pan", activeTab == KfControlTab.POSITION) { activeTab = KfControlTab.POSITION }
                    KfTabChip("Rotate", activeTab == KfControlTab.ROTATION) { activeTab = KfControlTab.ROTATION }
                    KfTabChip("Graph", activeTab == KfControlTab.GRAPH) { activeTab = KfControlTab.GRAPH }
                }
                Text(
                    text = "Reset",
                    color = Color(0xFFB0B4C2),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            updateAtPlayhead { it.copy(scale = 1.0f, panX = 0f, panY = 0f, rotationDeg = 0f) }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            when (activeTab) {
                KfControlTab.SCALE -> {
                    Text(
                        text = String.format(Locale.US, "Scale: %.2fx", activeSample.scale),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = activeSample.scale.coerceIn(0.5f, 3.0f),
                        onValueChange = { v -> updateAtPlayhead { it.copy(scale = v) } },
                        valueRange = 0.5f..3.0f,
                        modifier = Modifier.height(24.dp),
                        colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber)
                    )
                }

                KfControlTab.POSITION -> {
                    Text(
                        text = String.format(Locale.US, "Pan X: %+.2f   ·   Pan Y: %+.2f", activeSample.panX, activeSample.panY),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = activeSample.panX.coerceIn(-0.6f, 0.6f),
                        onValueChange = { v ->
                            val snapped = if (abs(v) < 0.02f) 0f else v
                            updateAtPlayhead { it.copy(panX = snapped) }
                        },
                        valueRange = -0.6f..0.6f,
                        modifier = Modifier.height(22.dp),
                        colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                    )
                    Slider(
                        value = activeSample.panY.coerceIn(-0.6f, 0.6f),
                        onValueChange = { v ->
                            val snapped = if (abs(v) < 0.02f) 0f else v
                            updateAtPlayhead { it.copy(panY = snapped) }
                        },
                        valueRange = -0.6f..0.6f,
                        modifier = Modifier.height(22.dp),
                        colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                    )
                }

                KfControlTab.ROTATION -> {
                    Text(
                        text = String.format(Locale.US, "Rotation: %+.0f°", activeSample.rotationDeg),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = activeSample.rotationDeg.coerceIn(-180f, 180f),
                        onValueChange = { v ->
                            val snapped = if (abs(v) < 3f) 0f else v
                            updateAtPlayhead { it.copy(rotationDeg = snapped) }
                        },
                        valueRange = -180f..180f,
                        modifier = Modifier.height(24.dp),
                        colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber)
                    )
                }

                KfControlTab.GRAPH -> {
                    val curves = listOf(
                        Triple("ease_in_out", "Smooth", emptyList<Float>()),
                        Triple("ease_out", "Ease Out", emptyList()),
                        Triple("ease_in", "Ease In", emptyList()),
                        Triple("linear", "Linear", emptyList()),
                        Triple("cubic_bezier", "Whip", listOf(0.85f, 0f, 0.15f, 1f)),
                        Triple("cubic_bezier", "Overshoot", listOf(0.34f, 1.45f, 0.64f, 1f))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        curves.forEach { (easeKey, label, bez) ->
                            val curBez = nearKf?.cubicBezier.orEmpty()
                            val isSel = if (bez.isEmpty()) {
                                activeSample.easing == easeKey && curBez.isEmpty()
                            } else {
                                curBez == bez
                            }
                            KfTabChip(label, isSel) {
                                updateAtPlayhead { it.copy(easing = easeKey, cubicBezier = bez) }
                            }
                        }
                    }
                }
            }
        }

        // 2. Main Keyframe Action Strip: [X] [< Prev] [+ Add / Delete ◆] [Next >] [Clear All] [✓]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CloseCross, "Cancel", tint = Color(0xFFB5B5B5), modifier = Modifier.size(17.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Jump Prev
                KfPillButton(
                    label = "< Prev",
                    tint = Color.White,
                    bg = StudioSurfaceElevated,
                    enabled = prevKf != null
                ) {
                    prevKf?.let {
                        onSelectKeyframe(it.id)
                        onJumpToMs(it.timeMs)
                    }
                }

                // Toggle Add / Delete Keyframe at Playhead
                val isOnKf = nearKf != null
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isOnKf) StudioRose.copy(alpha = 0.22f) else StudioAmber.copy(alpha = 0.22f))
                        .border(1.dp, if (isOnKf) StudioRose else StudioAmber, RoundedCornerShape(9.dp))
                        .clickable {
                            if (isOnKf && nearKf != null) {
                                val delId = nearKf.id
                                onUpdateEdit { s ->
                                    val plan = s.activeEffectsPlan ?: return@onUpdateEdit s
                                    s.copy(
                                        activeEffectsPlan = plan.copy(
                                            cameraKeyframes = plan.cameraKeyframes.filterNot { it.id == delId }
                                        )
                                    )
                                }
                                if (selectedKeyframeId == delId) onSelectKeyframe(null)
                            } else {
                                updateAtPlayhead { it }
                            }
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = StudioIcons.KeyframeDiamond,
                        contentDescription = null,
                        tint = if (isOnKf) StudioRose else StudioAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isOnKf) "Delete ◆" else "+ Add ◆",
                        color = if (isOnKf) StudioRose else StudioAmber,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Jump Next
                KfPillButton(
                    label = "Next >",
                    tint = Color.White,
                    bg = StudioSurfaceElevated,
                    enabled = nextKf != null
                ) {
                    nextKf?.let {
                        onSelectKeyframe(it.id)
                        onJumpToMs(it.timeMs)
                    }
                }

                // Clear all keyframes
                if (kfs.isNotEmpty()) {
                    KfPillButton(
                        label = "Clear (${kfs.size})",
                        tint = StudioRose,
                        bg = Color(0xFF281A1E),
                        enabled = true
                    ) {
                        onUpdateEdit { s ->
                            val plan = s.activeEffectsPlan ?: return@onUpdateEdit s
                            s.copy(activeEffectsPlan = plan.copy(cameraKeyframes = emptyList()))
                        }
                        onSelectKeyframe(null)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Done", tint = StudioBg, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun KfTabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) StudioAmber.copy(alpha = 0.22f) else StudioSurfaceElevated)
            .border(1.dp, if (selected) StudioAmber else StudioBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) StudioAmber else Color(0xFFD6D8E0),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun KfPillButton(
    label: String,
    tint: Color,
    bg: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) bg else Color(0xFF1E1E24))
            .border(1.dp, if (enabled) StudioBorder else Color(0xFF282830), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) tint else Color(0xFF555864),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
