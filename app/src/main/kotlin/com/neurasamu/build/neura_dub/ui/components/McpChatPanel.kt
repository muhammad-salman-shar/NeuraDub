package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.AiProviderUiState
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.model.McpChatMessage
import com.neurasamu.build.neura_dub.model.McpChatRole
import com.neurasamu.build.neura_dub.model.McpPlanStepStatus
import com.neurasamu.build.neura_dub.model.McpPlannedStep
import com.neurasamu.build.neura_dub.model.McpStepRecord
import com.neurasamu.build.neura_dub.model.McpTokenMode
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary

private data class StarterPreset(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val accent: Color
)

private val STARTER_PRESETS = listOf(
    StarterPreset(
        title = "Beat-Sync Cinematic Edit",
        subtitle = "Auto-cut to beats, zoom & color grade",
        prompt = "Inspect my timeline and virtual storage, sync cuts to the beat, apply cinematic color grading, and add smooth 120fps camera zoom keyframes.",
        accent = StudioCyan
    ),
    StarterPreset(
        title = "Clone Reference Style",
        subtitle = "Match pacing, transitions & vibe from Ref",
        prompt = "Analyze the video in my Reference folder and recreate its pacing, transitions, motion blur, and color look on my active clips.",
        accent = StudioViolet
    ),
    StarterPreset(
        title = "Kinetic Titles & SFX",
        subtitle = "Bold animated captions with whoosh hits",
        prompt = "Add punchy kinetic titles timed to key moments with glow styling, subtle shakes, and matching whoosh/impact audio SFX.",
        accent = StudioAmber
    )
)

@Composable
fun McpChatPanel(
    mcpState: McpAgentUiState,
    providerState: AiProviderUiState,
    virtualStorageItems: List<VirtualStorageItem> = emptyList(),
    attachedItems: List<VirtualStorageItem> = emptyList(),
    onOpenAttachPicker: () -> Unit = {},
    onRemoveAttachedItem: (String) -> Unit = {},
    onClearAttachments: () -> Unit = {},
    onCycleTokenMode: () -> Unit = {},
    onSendMessage: (String, List<String>) -> Unit,
    onStop: () -> Unit,
    onClearChat: () -> Unit = {},
    onOpenApiConfig: () -> Unit,
    onOpenStorage: () -> Unit = {},
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val storageById = remember(virtualStorageItems) { virtualStorageItems.associateBy { it.id } }

    val activeProfile = providerState.activeProfile
    val activeModel = activeProfile?.selectedModelId.orEmpty()
    val isReady = activeProfile != null && activeModel.isNotBlank()

    LaunchedEffect(mcpState.messages.size, mcpState.liveSteps.size, mcpState.isRunning) {
        val target = (mcpState.messages.size + if (mcpState.isRunning) 1 else 0).coerceAtLeast(1) - 1
        if (target >= 0) {
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0C10))
    ) {
        if (!isReady) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioAmber.copy(alpha = 0.12f))
                    .border(1.dp, StudioAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenApiConfig)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = StudioIcons.SparklesMagic,
                    contentDescription = null,
                    tint = StudioAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Connect an AI model (OpenRouter, Gemini, or SaMu Lab Local) to start",
                    color = StudioAmber,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Setup",
                    color = Color(0xFF090C10),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioAmber)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (mcpState.messages.isEmpty() && !mcpState.isRunning) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (compactMode) 4.dp else 18.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Hello, Creator",
                            fontSize = if (compactMode) 20.sp else 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = TextStyle(
                                brush = Brush.horizontalGradient(listOf(StudioCyan, Color(0xFF7FA6FF), StudioViolet))
                            )
                        )
                        Text(
                            text = "What should we edit on your timeline today?",
                            color = TextSecondary,
                            fontSize = if (compactMode) 12.5.sp else 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }

                items(STARTER_PRESETS) { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color(0xFF13161E))
                            .border(1.dp, StudioBorder, RoundedCornerShape(15.dp))
                            .clickable {
                                if (isReady) {
                                    onSendMessage(preset.prompt, attachedItems.map { it.id })
                                    onClearAttachments()
                                } else {
                                    draft = preset.prompt
                                    onOpenApiConfig()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(preset.accent.copy(alpha = 0.14f))
                                .border(1.dp, preset.accent.copy(alpha = 0.42f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.SparklesMagic,
                                contentDescription = null,
                                tint = preset.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = preset.title,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = preset.subtitle,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = StudioIcons.ChevronRight,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(mcpState.messages, key = { it.id }) { msg ->
                    McpMessageBubble(msg = msg, storageById = storageById)
                }
                if (mcpState.isRunning) {
                    item(key = "live_exec_card") {
                        McpLiveExecutionCard(
                            status = mcpState.activeStepStatus,
                            stepIndex = mcpState.currentStepIndex,
                            planSteps = mcpState.planSteps,
                            liveSteps = mcpState.liveSteps
                        )
                    }
                }
            }
        }

        if (attachedItems.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                attachedItems.forEach { item ->
                    Box(modifier = Modifier.size(56.dp)) {
                        VirtualStorageThumbnail(
                            item = item,
                            sizeDp = 52.dp,
                            cornerDp = 11.dp,
                            modifier = Modifier.align(Alignment.BottomStart)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(19.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F232E))
                                .border(1.dp, StudioBorder, CircleShape)
                                .clickable { onRemoveAttachedItem(item.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.CloseCross,
                                contentDescription = "Remove attachment",
                                tint = TextPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF161922))
                .border(1.dp, Color(0xFF282D3B), RoundedCornerShape(24.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF222736))
                        .border(1.dp, StudioBorder, CircleShape)
                        .clickable(onClick = onOpenAttachPicker),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+",
                        color = StudioCyan,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Ask NeuraDub AI to edit...",
                            color = TextMuted,
                            fontSize = 13.5.sp
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = TextStyle(
                            color = TextPrimary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        cursorBrush = SolidColor(StudioCyan),
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val canSend = (draft.isNotBlank() || attachedItems.isNotEmpty()) && !mcpState.isRunning
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                mcpState.isRunning -> StudioRose
                                canSend -> StudioCyan
                                else -> Color(0xFF242936)
                            }
                        )
                        .clickable {
                            if (mcpState.isRunning) {
                                onStop()
                            } else if (canSend) {
                                val textToSend = draft.trim()
                                val idsToSend = attachedItems.map { it.id }
                                draft = ""
                                onClearAttachments()
                                onSendMessage(textToSend, idsToSend)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (mcpState.isRunning) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White)
                        )
                    } else {
                        Icon(
                            imageVector = StudioIcons.ArrowUp,
                            contentDescription = "Send",
                            tint = if (canSend) Color(0xFF07090D) else TextMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modeColor = when (mcpState.tokenMode) {
                        McpTokenMode.ECONOMY -> StudioGreen
                        McpTokenMode.BALANCED -> StudioCyan
                        McpTokenMode.PRO_VISION -> StudioViolet
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(modeColor.copy(alpha = 0.14f))
                            .border(1.dp, modeColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onCycleTokenMode)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(modeColor)
                        )
                        Text(
                            text = mcpState.tokenMode.shortLabel,
                            color = modeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "${virtualStorageItems.size} stored",
                        color = TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenStorage)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                val quotaText = mcpState.lastQuota?.formatSummary().orEmpty()
                if (quotaText.isNotBlank()) {
                    Text(
                        text = quotaText,
                        color = TextMuted,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun McpMessageBubble(
    msg: McpChatMessage,
    storageById: Map<String, VirtualStorageItem>
) {
    val isUser = msg.role == McpChatRole.USER
    val isErr = msg.role == McpChatRole.SYSTEM_ERROR
    var showSteps by remember(msg.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isUser && msg.attachedItemIds.isNotEmpty()) {
            val items = msg.attachedItemIds.mapNotNull { storageById[it] }
            if (items.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    items.forEach { item ->
                        VirtualStorageThumbnail(item = item, sizeDp = 42.dp, cornerDp = 9.dp)
                    }
                }
            }
        }

        if (!isUser && msg.steps.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF12151D))
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSteps = !showSteps },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val okCount = msg.steps.count { it.success }
                        Icon(
                            imageVector = StudioIcons.SparklesMagic,
                            contentDescription = null,
                            tint = StudioCyan,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Executed $okCount/${msg.steps.size} studio actions",
                            color = StudioCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = if (showSteps) StudioIcons.ChevronUp else StudioIcons.ChevronDown,
                        contentDescription = "Toggle actions",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (showSteps) {
                    Spacer(modifier = Modifier.height(2.dp))
                    msg.steps.forEach { step ->
                        McpStepRow(step)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 5.dp,
                        bottomEnd = if (isUser) 5.dp else 18.dp
                    )
                )
                .background(
                    when {
                        isUser -> Color(0xFF1D293B)
                        isErr -> StudioRose.copy(alpha = 0.14f)
                        else -> Color(0xFF141720)
                    }
                )
                .border(
                    1.dp,
                    when {
                        isUser -> StudioCyan.copy(alpha = 0.35f)
                        isErr -> StudioRose.copy(alpha = 0.45f)
                        else -> Color(0xFF232836)
                    },
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 5.dp,
                        bottomEnd = if (isUser) 5.dp else 18.dp
                    )
                )
                .padding(horizontal = 13.dp, vertical = 10.dp)
        ) {
            Text(
                text = msg.text,
                color = if (isErr) StudioRose else TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun McpLiveExecutionCard(
    status: String,
    stepIndex: Int,
    planSteps: List<McpPlannedStep>,
    liveSteps: List<McpStepRecord>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF121622))
            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = StudioCyan,
                strokeWidth = 2.dp
            )
            Text(
                text = status.ifBlank { "Thinking..." },
                color = StudioCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (stepIndex > 0) {
                Text(
                    text = "Step $stepIndex",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }
        if (planSteps.isNotEmpty()) {
            planSteps.forEach { ps ->
                val dotColor = when (ps.status) {
                    McpPlanStepStatus.COMPLETED -> StudioGreen
                    McpPlanStepStatus.IN_PROGRESS -> StudioCyan
                    McpPlanStepStatus.FAILED -> StudioRose
                    McpPlanStepStatus.PENDING -> TextMuted
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                    Text(
                        text = ps.title,
                        color = if (ps.status == McpPlanStepStatus.PENDING) TextMuted else TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (liveSteps.isNotEmpty()) {
            liveSteps.takeLast(4).forEach { step ->
                McpStepRow(step)
            }
        }
    }
}

@Composable
private fun McpStepRow(step: McpStepRecord) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (step.success) StudioGreen else StudioRose)
        )
        Text(
            text = step.stepTitle.ifBlank { step.toolName },
            color = TextPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${step.elapsedMs}ms",
            color = TextMuted,
            fontSize = 9.5.sp
        )
    }
}
