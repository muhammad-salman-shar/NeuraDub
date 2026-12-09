package com.neurasamu.build.neura_dub.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackgroundToolPanel(
    state: EditSnapshot,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val localPath = withContext(Dispatchers.IO) {
                    SubjectCutoutEngine.copyPickedBackgroundToLocal(context, uri)
                }
                if (localPath != null) {
                    onUpdateEdit { s ->
                        s.copy(
                            canvasBgMode = "image",
                            canvasBgImageUri = localPath
                        )
                    }
                }
            }
        }
    }

    val solidColors = remember {
        listOf(
            0xFF000000L, 0xFFFFFFFFL, 0xFF1A1C24L, 0xFFEF4444L,
            0xFFF97316L, 0xFFFACC15L, 0xFF22C55EL, 0xFF00FF00L,
            0xFF06B6D4L, 0xFF3B82F6L, 0xFF6366F1L, 0xFFA855F7L,
            0xFFEC4899L, 0xFF0F172AL, 0xFFFDE68AL, 0xFFBAE6FDL
        )
    }

    val gradients = remember {
        listOf(
            0xFF0F172AL to 0xFF1E3A8AL,
            0xFF1A0B2EL to 0xFF6D28D9L,
            0xFF06B6D4L to 0xFF8B5CF6L,
            0xFFEC4899L to 0xFFF97316L,
            0xFFF59E0BL to 0xFFEF4444L,
            0xFF10B981L to 0xFF0EA5E9L,
            0xFF111827L to 0xFF4B5563L,
            0xFF831843L to 0xFF1E1B4BL
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top header bar: [X] [Title] [Pick Image] [Reset] [✓]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Pick Custom Image button
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (state.canvasBgMode == "image") StudioCyan else Color(0xFF262632))
                        .border(1.dp, StudioCyan.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .clickable { imagePicker.launch("image/*") }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = StudioIcons.BackgroundImage,
                        contentDescription = "Pick Image",
                        tint = if (state.canvasBgMode == "image") Color.Black else StudioCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (state.canvasBgMode == "image") "Change Image" else "Pick Image",
                        color = if (state.canvasBgMode == "image") Color.Black else StudioCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Clear / Default Black BG
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (state.canvasBgMode == "black") Color.White else Color(0xFF262632))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            onUpdateEdit { s ->
                                s.copy(
                                    canvasBgMode = "black",
                                    canvasBgColorHex = 0xFF000000L,
                                    canvasBgImageUri = null
                                )
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "None",
                        color = if (state.canvasBgMode == "black") Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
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

        // Solid Colors row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            solidColors.forEach { hex ->
                val selected = state.canvasBgMode == "solid_color" && state.canvasBgColorHex == hex
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(hex.toInt()))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) StudioCyan else Color(0xFF4A4A55),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            onUpdateEdit { s ->
                                s.copy(
                                    canvasBgMode = "solid_color",
                                    canvasBgColorHex = hex
                                )
                            }
                        }
                )
            }
        }

        // Gradients row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            gradients.forEach { (c1, c2) ->
                val selected = state.canvasBgMode == "gradient" &&
                    state.canvasBgColorHex == c1 && state.canvasBgGradientEndHex == c2
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(listOf(Color(c1.toInt()), Color(c2.toInt()))))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) StudioCyan else Color(0xFF4A4A55),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            onUpdateEdit { s ->
                                s.copy(
                                    canvasBgMode = "gradient",
                                    canvasBgColorHex = c1,
                                    canvasBgGradientEndHex = c2
                                )
                            }
                        }
                )
            }
        }
    }
}
