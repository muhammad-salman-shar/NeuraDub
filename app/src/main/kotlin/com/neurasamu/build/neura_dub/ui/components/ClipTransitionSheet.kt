package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.CustomClipTransitionSpec
import com.neurasamu.build.neura_dub.media.CustomTransitionEngine
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val safeType = currentType.trim().lowercase().ifBlank { "none" }
    val safeDur = currentDurationMs.coerceIn(120L, 1500L)

    var customList by remember { mutableStateOf<List<CustomClipTransitionSpec>>(CustomTransitionEngine.loadAll(context)) }
    var showCreateBox by remember { mutableStateOf(false) }
    var jsonDraft by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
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
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (showCreateBox) StudioCyan else Color(0xFF7C3AED))
                        .clickable {
                            showCreateBox = !showCreateBox
                            statusMsg = null
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (showCreateBox) "Close" else "+ Create",
                        color = if (showCreateBox) StudioBg else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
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

        if (showCreateBox) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Custom Transition",
                        color = StudioCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioSurfaceHighest)
                                .clickable {
                                    clipboard.setText(AnnotatedString(CustomTransitionEngine.buildAiPromptTemplate()))
                                    statusMsg = "AI Prompt copied! Paste into AI & paste JSON back."
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Copy Prompt", color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioSurfaceHighest)
                                .clickable {
                                    val clipText = clipboard.getText()?.text.orEmpty()
                                    if (clipText.isNotBlank()) {
                                        jsonDraft = clipText
                                        statusMsg = null
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Paste", color = StudioCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = jsonDraft,
                    onValueChange = {
                        jsonDraft = it
                        statusMsg = null
                    },
                    placeholder = {
                        Text(
                            "Paste AI transition JSON here...",
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 78.dp, max = 140.dp),
                    shape = RoundedCornerShape(10.dp)
                )

                statusMsg?.let { msg ->
                    Text(
                        text = msg,
                        color = if (msg.startsWith("Error")) StudioRose else StudioCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioCyan)
                        .clickable {
                            val parsed = CustomTransitionEngine.parseFromRawJson(jsonDraft)
                            parsed.onSuccess { spec ->
                                customList = CustomTransitionEngine.saveCustomTransition(context, spec)
                                onSelectTransition("custom:${spec.id}", spec.durationMs)
                                jsonDraft = ""
                                showCreateBox = false
                                statusMsg = null
                            }.onFailure { err ->
                                statusMsg = "Error: ${err.message ?: "Invalid JSON"}"
                            }
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Create & Apply Transition",
                        color = StudioBg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        if (customList.isNotEmpty()) {
            Text(
                text = "My Custom Transitions",
                color = StudioCyan,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            customList.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { spec ->
                        val typeId = "custom:${spec.id}"
                        val isSelected = safeType == typeId
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) StudioCyan.copy(alpha = 0.22f) else StudioSurfaceElevated)
                                .border(
                                    1.dp,
                                    if (isSelected) StudioCyan else Color(0xFF7C3AED).copy(alpha = 0.55f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTransition(typeId, spec.durationMs) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = spec.name,
                                color = if (isSelected) StudioCyan else TextPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "×",
                                color = TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .clickable {
                                        customList = CustomTransitionEngine.deleteCustomTransition(context, spec.id)
                                        if (isSelected) onSelectTransition("none", 350L)
                                    }
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Box(modifier = Modifier.weight(1f))
                    }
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
                    onValueChange = { v -> onSelectTransition(safeType, v.roundToLong().coerceIn(120L, 1500L)) },
                    valueRange = 120f..1500f,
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
