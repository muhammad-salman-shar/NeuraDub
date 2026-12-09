package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlin.math.roundToInt

private data class CanvasRatioOption(
    val id: String,
    val label: String,
    val tag: String,
    val boxW: Int,
    val boxH: Int
)

private val InShotCanvasOptions = listOf(
    CanvasRatioOption("fit", "Original", "FIT", 22, 18),
    CanvasRatioOption("1_1", "1:1", "IG", 20, 20),
    CanvasRatioOption("4_5", "4:5", "IG", 18, 22),
    CanvasRatioOption("9_16", "9:16", "REEL", 14, 24),
    CanvasRatioOption("16_9", "16:9", "YT", 24, 14),
    CanvasRatioOption("tiktok_9_16", "9:16", "TT", 14, 24),
    CanvasRatioOption("3_4", "3:4", "", 17, 22),
    CanvasRatioOption("4_3", "4:3", "", 22, 17),
    CanvasRatioOption("2_3", "2:3", "", 16, 23),
    CanvasRatioOption("3_2", "3:2", "", 23, 16),
    CanvasRatioOption("235_1", "2.35:1", "CINE", 26, 12),
    CanvasRatioOption("2_1", "2:1", "", 24, 13),
    CanvasRatioOption("1_2", "1:2", "", 13, 24)
)

@Composable
fun CanvasToolPanel(
    state: EditSnapshot,
    nativeRatioText: String,
    onSelectPreset: (String, String) -> Unit,
    onSetZoom: (Float) -> Unit,
    onResetFraming: () -> Unit,
    onRotate90: () -> Unit = {},
    onToggleCropFit: () -> Unit = {},
    onOpenCropBox: () -> Unit = {},
    onConfirmDone: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Canvas",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioCyan.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (state.canvasPresetId == "fit") {
                            "Original ($nativeRatioText)"
                        } else {
                            "${state.aspectRatio} • ${(state.canvasZoom * 100).roundToInt()}%"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan,
                        fontSize = 10.sp
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenCropBox),
                shape = RoundedCornerShape(8.dp),
                color = StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioCyan.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = StudioIcons.CropFrame,
                        contentDescription = "Open Crop Box",
                        tint = StudioCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Crop Box",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSetZoom((state.canvasZoom - 0.15f).coerceIn(0.25f, 4.0f)) },
                shape = RoundedCornerShape(8.dp),
                color = StudioSurfaceHighest,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Text(
                    text = "-",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Slider(
                value = state.canvasZoom.coerceIn(0.25f, 4.0f),
                onValueChange = onSetZoom,
                valueRange = 0.25f..4.0f,
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = StudioSurfaceHighest
                )
            )

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSetZoom((state.canvasZoom + 0.15f).coerceIn(0.25f, 4.0f)) },
                shape = RoundedCornerShape(8.dp),
                color = StudioSurfaceHighest,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Text(
                    text = "+",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onResetFraming),
                shape = RoundedCornerShape(8.dp),
                color = StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = StudioIcons.CropFrame,
                        contentDescription = "Center Reset",
                        tint = StudioCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Center",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // Rotate 90° + Crop/Fit within locked aspect ratio
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isCropFill = state.canvasFitMode != "fit"
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleCropFit),
                shape = RoundedCornerShape(8.dp),
                color = if (isCropFill) StudioCyan.copy(alpha = 0.16f) else StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isCropFill) StudioCyan else StudioBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CropFrame,
                        contentDescription = "Crop or Fit",
                        tint = if (isCropFill) StudioCyan else TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCropFill) "Fill Frame" else "Fit Full",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCropFill) StudioCyan else TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onRotate90),
                shape = RoundedCornerShape(8.dp),
                color = if (state.rotationDeg != 0) StudioCyan.copy(alpha = 0.16f) else StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (state.rotationDeg != 0) StudioCyan else StudioBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (state.rotationDeg == 0) "Rotate 90°" else "Rotate (${state.rotationDeg}°)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.rotationDeg != 0) StudioCyan else TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            InShotCanvasOptions.forEach { opt ->
                val isSelected = state.canvasPresetId == opt.id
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
                        .clickable { onSelectPreset(opt.id, opt.label) }
                        .padding(vertical = 5.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.height(26.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = opt.boxW.dp, height = opt.boxH.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .border(
                                    width = 1.4.dp,
                                    color = if (isSelected) StudioBg else TextSecondary,
                                    shape = RoundedCornerShape(3.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (opt.tag.isNotEmpty()) {
                                Text(
                                    text = opt.tag,
                                    fontSize = 6.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSelected) StudioBg else StudioCyan
                                )
                            }
                        }
                    }

                    Text(
                        text = opt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) StudioBg else TextPrimary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
