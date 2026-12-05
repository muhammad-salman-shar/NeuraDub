package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToLong

data class TransitionOption(
    val id: String,
    val label: String
)

val CLIP_TRANSITION_OPTIONS: List<TransitionOption> = listOf(
    TransitionOption("none", "None"),
    TransitionOption("cross_dissolve", "Dissolve"),
    TransitionOption("whip_pan", "Whip Pan"),
    TransitionOption("zoom_through", "Zoom In"),
    TransitionOption("blur_transition", "Focus Blur"),
    TransitionOption("glitch_cut", "Glitch"),
    TransitionOption("light_leak", "Light Leak"),
    TransitionOption("slide", "Slide"),
    TransitionOption("luma_fade", "Fade Black"),
    TransitionOption("invert_cut", "Invert Flash")
)

@Composable
fun ClipTransitionSheetContent(
    clipIndex: Int,
    currentType: String,
    currentDurationMs: Long,
    onSelectTransition: (String, Long) -> Unit,
    onApplyAllTransitions: (String, Long) -> Unit,
    onClose: () -> Unit
) {
    val safeType = currentType.trim().lowercase().ifBlank { "none" }
    val safeDur = currentDurationMs.coerceIn(150L, 1200L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Clip Transition",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Between Clip ${clipIndex + 1} & Clip ${clipIndex + 2}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioAmber)
                        .clickable { onApplyAllTransitions(safeType, safeDur) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Apply All",
                        color = StudioBg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(StudioSurfaceHighest)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CheckMark,
                        contentDescription = "Done",
                        tint = StudioCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        CLIP_TRANSITION_OPTIONS.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { opt ->
                    val isSelected = safeType == opt.id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) StudioCyan.copy(alpha = 0.18f) else StudioSurfaceElevated)
                            .border(
                                1.dp,
                                if (isSelected) StudioCyan else StudioBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectTransition(opt.id, safeDur) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = opt.label,
                            color = if (isSelected) StudioCyan else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (safeType != "none") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Transition Speed", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = String.format(Locale.US, "%.2fs", safeDur / 1000f),
                        color = StudioCyan,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Slider(
                    value = safeDur.toFloat(),
                    onValueChange = { v -> onSelectTransition(safeType, v.roundToLong().coerceIn(150L, 1200L)) },
                    valueRange = 150f..1200f,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = StudioSurfaceHighest
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
