package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.VideoStabilizerEngine
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan

private data class StabilizeLevelOption(
    val id: String,
    val label: String,
    val desc: String
)

private val STABILIZE_LEVELS = listOf(
    StabilizeLevelOption("off", "Original", "No stabilization"),
    StabilizeLevelOption("low", "Low", "Light hand-shake removal · Minimal crop"),
    StabilizeLevelOption("standard", "Standard", "Smooth gimbal glide · Recommended"),
    StabilizeLevelOption("most_stable", "Most Stable", "Maximum tripod-lock stability")
)

@Composable
fun StabilizerToolPanel(
    currentLevel: String,
    hasAnalyzedTrack: Boolean,
    isPhotoClip: Boolean,
    actualCropPercent: Int? = null,
    onSelectLevel: (String) -> Unit,
    onConfirm: () -> Unit
) {
    val activeOpt = STABILIZE_LEVELS.firstOrNull { it.id == currentLevel } ?: STABILIZE_LEVELS.first()
    val cropPct = actualCropPercent ?: VideoStabilizerEngine.cropPercentForLevel(currentLevel)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(Color(0xFF141418))
            .border(1.dp, Color(0xFF262630), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row: Stabilize title + ✓
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Stabilize",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isPhotoClip) {
                        "Select a video clip to stabilize"
                    } else if (currentLevel == "off") {
                        activeOpt.desc
                    } else {
                        "${activeOpt.desc} · Auto-crop ${cropPct}%${if (hasAnalyzedTrack) " · Optical Flow Active" else ""}"
                    },
                    color = if (currentLevel != "off" && !isPhotoClip) StudioCyan else Color(0xFF8E8E9C),
                    fontSize = 11.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // 4-Level CapCut-Style Stepper Bar: Original · Low · Standard · Most Stable
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            // Connecting horizontal rail behind dots
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 10.dp)
                    .height(2.dp)
                    .background(Color(0xFF343442))
                    .align(Alignment.TopCenter)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                STABILIZE_LEVELS.forEach { opt ->
                    val selected = currentLevel == opt.id
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isPhotoClip) { onSelectLevel(opt.id) }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 20.dp else 14.dp)
                                .clip(CircleShape)
                                .background(if (selected) StudioCyan else Color(0xFF2B2B36))
                                .border(
                                    width = if (selected) 3.dp else 1.5.dp,
                                    color = if (selected) Color.White else Color(0xFF555566),
                                    shape = CircleShape
                                )
                        )
                        Text(
                            text = opt.label,
                            color = if (selected) Color.White else Color(0xFF9696A4),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
