package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import com.neurasamu.build.neura_dub.media.TextClipRenderer
import kotlinx.coroutines.flow.StateFlow

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.R
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Live text-only SaMuDub watermark with 5-second rolling-carpet ("kaleen") wrap/open loop.
 * No app icon; zero recomposition impact on video playback.
 */
@Composable
fun SaMuDubWatermarkOverlay(
    state: EditSnapshot,
    currentTimeMsState: StateFlow<Long>? = null,
    modifier: Modifier = Modifier
) {
    if (!state.watermarkEnabled) return
    val density = LocalDensity.current
    val liveTimeMs = remember { mutableLongStateOf(currentTimeMsState?.value ?: 0L) }
    LaunchedEffect(currentTimeMsState) {
        if (currentTimeMsState != null) {
            currentTimeMsState.collect { t -> liveTimeMs.longValue = t }
        } else {
            liveTimeMs.longValue = 0L
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val padPx = with(density) { 8.dp.toPx() }
        var badgeSize by remember { mutableStateOf(IntSize.Zero) }

        val scale = state.watermarkScale.coerceIn(0.6f, 1.8f)
        val textSp = (12.5f * scale).sp
        val availW = (stageW - badgeSize.width - padPx * 2f).coerceAtLeast(0f)
        val availH = (stageH - badgeSize.height - padPx * 2f).coerceAtLeast(0f)
        val posX = (padPx + state.watermarkX.coerceIn(0f, 1f) * availW).roundToInt()
        val posY = (padPx + state.watermarkY.coerceIn(0f, 1f) * availH).roundToInt()

        Box(
            modifier = Modifier
                .offset { IntOffset(posX, posY) }
                .onSizeChanged { badgeSize = it }
                .drawWithContent {
                    val reveal = TextClipRenderer.evaluateWatermarkRollReveal(liveTimeMs.longValue)
                    if (reveal > 0.005f) {
                        val rightPx = (size.width * reveal).coerceAtLeast(2f)
                        clipRect(left = 0f, top = 0f, right = rightPx, bottom = size.height) {
                            this@drawWithContent.drawContent()
                        }
                        if (reveal in 0.03f..0.97f) {
                            val creaseW = (size.height * 0.14f).coerceAtLeast(2.5f)
                            drawRect(
                                color = Color(0xB0DCF5FF),
                                topLeft = Offset((rightPx - creaseW).coerceAtLeast(0f), 1f),
                                size = androidx.compose.ui.geometry.Size(creaseW, (size.height - 2f).coerceAtLeast(1f))
                            )
                        }
                    }
                }
                .alpha(state.watermarkOpacity.coerceIn(0.2f, 1.0f))
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.30f))
                .padding(horizontal = (7.5f * scale).dp, vertical = (3.5f * scale).dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SaMuDub",
                style = TextStyle(
                    color = Color.White,
                    fontSize = textSp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.35.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(1.2f, 1.2f),
                        blurRadius = 3f
                    )
                )
            )
        }
    }
}

/**
 * Compact Watermark Editor controls shown while user positions & toggles SaMuDub watermark.
 */
@Composable
fun WatermarkEditorPanel(
    state: EditSnapshot,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onClose: () -> Unit
) {
    val step = 0.06f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF17171D))
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: Watermark title + ON/OFF switch + Reset + Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = StudioIcons.WatermarkBadge,
                    contentDescription = "Watermark",
                    tint = StudioCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "SaMuDub Watermark",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = state.watermarkEnabled,
                    onCheckedChange = { on -> onUpdateEdit { it.copy(watermarkEnabled = on) } },
                    modifier = Modifier.height(26.dp),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StudioBg,
                        checkedTrackColor = StudioCyan
                    )
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(StudioSurfaceHighest)
                        .clickable {
                            onUpdateEdit {
                                it.copy(
                                    watermarkEnabled = true,
                                    watermarkX = 0.04f,
                                    watermarkY = 0.04f,
                                    watermarkScale = 1.0f,
                                    watermarkOpacity = 0.88f
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.ResetArrow,
                        contentDescription = "Reset",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(StudioCyan)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CheckMark,
                        contentDescription = "Done",
                        tint = StudioBg,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (state.watermarkEnabled) {
            // Directional Controls (Left / Up / Down / Right) + 4 Corner Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DirectionNudgeButton(StudioIcons.ArrowLeft, "Left") {
                        onUpdateEdit { it.copy(watermarkX = (it.watermarkX - step).coerceIn(0f, 1f)) }
                    }
                    DirectionNudgeButton(StudioIcons.ArrowRight, "Right") {
                        onUpdateEdit { it.copy(watermarkX = (it.watermarkX + step).coerceIn(0f, 1f)) }
                    }
                    DirectionNudgeButton(StudioIcons.ArrowUp, "Up") {
                        onUpdateEdit { it.copy(watermarkY = (it.watermarkY - step).coerceIn(0f, 1f)) }
                    }
                    DirectionNudgeButton(StudioIcons.ArrowDown, "Down") {
                        onUpdateEdit { it.copy(watermarkY = (it.watermarkY + step).coerceIn(0f, 1f)) }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(
                        Triple("TL", 0.02f, 0.02f),
                        Triple("TR", 0.98f, 0.02f),
                        Triple("BL", 0.02f, 0.98f),
                        Triple("BR", 0.98f, 0.98f)
                    ).forEach { (lbl, cx, cy) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(StudioSurfaceElevated)
                                .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                                .clickable { onUpdateEdit { it.copy(watermarkX = cx, watermarkY = cy) } }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lbl,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Size & Opacity compact sliders
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Size", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = state.watermarkScale.coerceIn(0.6f, 1.8f),
                        onValueChange = { v -> onUpdateEdit { it.copy(watermarkScale = v) } },
                        valueRange = 0.6f..1.8f,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = StudioCyan,
                            inactiveTrackColor = Color(0xFF333340)
                        )
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Alpha", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = state.watermarkOpacity.coerceIn(0.2f, 1.0f),
                        onValueChange = { v -> onUpdateEdit { it.copy(watermarkOpacity = v) } },
                        valueRange = 0.2f..1.0f,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = StudioCyan,
                            inactiveTrackColor = Color(0xFF333340)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectionNudgeButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurfaceHighest)
            .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}
