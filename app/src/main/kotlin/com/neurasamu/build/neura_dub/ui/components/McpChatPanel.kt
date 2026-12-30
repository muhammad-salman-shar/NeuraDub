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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderUiState
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.model.McpChatMessage
import com.neurasamu.build.neura_dub.model.McpChatRole
import com.neurasamu.build.neura_dub.model.McpPlanStepStatus
import com.neurasamu.build.neura_dub.model.McpPlannedStep
import com.neurasamu.build.neura_dub.model.McpStepRecord
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary

/**
 * Build 22: Reusable Real MCP Agent Chat Panel.
 * Used in both the standalone AI Edit MCP Dual-Window Workspace and the Editor's AI Edit Chat Mode.
 */
@Composable
fun McpChatPanel(
    agentState: McpAgentUiState,
    providerState: AiProviderUiState,
    myFolderCount: Int,
    refFolderCount: Int,
    hasActiveProject: Boolean,
    audioFolderCount: Int = 0,
    onSendMessage: (String) -> Unit,
    onStopAgent: () -> Unit,
    onClearChat: () -> Unit,
    onOpenAiApiConfig: () -> Unit,
    onOpenStorageTab: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val activeProfile = providerState.activeProfile
    val activeModel = activeProfile?.selectedModelId.orEmpty()
    val quotaSummary = (agentState.lastQuota ?: providerState.liveQuota)?.formatSummary().orEmpty()

    LaunchedEffect(agentState.messages.size, agentState.liveSteps.size, agentState.planSteps.size, agentState.isRunning) {
        val total = agentState.messages.size + if (agentState.isRunning) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Compact Model + Quota + Clear Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurface)
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (activeModel.isNotBlank()) StudioGreen else StudioAmber)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenAiApiConfig)
            ) {
                Text(
                    text = if (activeModel.isNotBlank()) activeModel else "No AI Model Connected — Tap to setup API",
                    color = if (activeModel.isNotBlank()) TextPrimary else StudioAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (quotaSummary.isNotBlank()) {
                        quotaSummary
                    } else {
                        "My($myFolderCount) · Audio($audioFolderCount) · Ref($refFolderCount) · Dynamic MCP"
                    },
                    color = TextSecondary,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onOpenStorageTab != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenStorageTab)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text("Files", color = StudioCyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (agentState.messages.isNotEmpty() && !agentState.isRunning) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                        .clickable(onClick = onClearChat)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text("Clear", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Chat Stream & Step Cards
        if (agentState.messages.isEmpty() && !agentState.isRunning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = StudioIcons.AiEditChip,
                    contentDescription = null,
                    tint = StudioViolet,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "AI Edit MCP Ready",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (refFolderCount > 0) {
                        "Reference video detected — AI can analyze its cuts & beats automatically."
                    } else if (hasActiveProject) {
                        "Live timeline connected — ask AI to cut, grade, track, or pull clips from Virtual Storage."
                    } else {
                        "Add clips to My Folder / Reference Folder, then tell AI what to edit."
                    },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                val quickPrompts = buildList {
                    if (refFolderCount > 0) {
                        add("Analyze my Reference video & My Folder, then ask how I want to edit" to "Check Reference")
                    }
                    if (!hasActiveProject && myFolderCount > 0) {
                        add("Load my clips from My Folder into a project and inspect the timeline" to "Load My Folder")
                    }
                    add("Inspect my timeline and Virtual Storage files" to "Inspect Workspace")
                    add("Auto-reframe to 9:16 and apply a clean cinematic split-tone grade" to "9:16 + Grade")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEach { (promptText, chipLabel) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioViolet.copy(alpha = 0.16f))
                                .border(1.dp, StudioViolet.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable { onSendMessage(promptText) }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = chipLabel,
                                color = StudioViolet,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(agentState.messages, key = { it.id }) { msg ->
                    McpMessageBubble(
                        message = msg,
                        onOpenAiApiConfig = onOpenAiApiConfig
                    )
                }
                if (agentState.isRunning) {
                    item(key = "live_running_card") {
                        McpLiveExecutionCard(
                            status = agentState.activeStepStatus.ifBlank { "Planning edits..." },
                            planComplexity = agentState.planComplexity,
                            planSteps = agentState.planSteps,
                            liveSteps = agentState.liveSteps
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Bottom Input Bar + Send / Stop
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (inputText.isEmpty()) {
                    Text(
                        text = if (agentState.isRunning) "Agent executing live steps..." else "Tell AI what to edit...",
                        color = TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    enabled = !agentState.isRunning,
                    maxLines = 3,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 12.5.sp),
                    cursorBrush = SolidColor(StudioCyan),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (agentState.isRunning) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(StudioRose)
                        .clickable(onClick = onStopAgent)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("STOP", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            } else {
                val canSend = inputText.isNotBlank()
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (canSend) StudioCyan else StudioSurface)
                        .clickable(enabled = canSend) {
                            val toSend = inputText.trim()
                            inputText = ""
                            onSendMessage(toSend)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Send",
                        color = if (canSend) Color(0xFF090C10) else TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun McpMessageBubble(
    message: McpChatMessage,
    onOpenAiApiConfig: () -> Unit
) {
    val isUser = message.role == McpChatRole.USER
    val isError = message.role == McpChatRole.SYSTEM_ERROR
    var stepsExpanded by remember(message.id) { mutableStateOf(message.steps.size <= 3) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        val bgColor = when {
            isUser -> StudioCyan.copy(alpha = 0.16f)
            isError -> StudioRose.copy(alpha = 0.14f)
            else -> StudioSurfaceElevated
        }
        val borderColor = when {
            isUser -> StudioCyan.copy(alpha = 0.5f)
            isError -> StudioRose.copy(alpha = 0.55f)
            else -> StudioBorder
        }

        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (message.planSteps.isNotEmpty() || message.steps.isNotEmpty()) {
                val badgeLabel = if (message.planSteps.isNotEmpty()) {
                    val compTag = if (message.complexity.isNotBlank()) " · ${message.complexity}" else ""
                    "AI Plan (${message.planSteps.size} steps$compTag) · ${message.steps.size} action(s)"
                } else {
                    "Executed ${message.steps.size} live edit step(s)"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurface)
                        .clickable { stepsExpanded = !stepsExpanded }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = badgeLabel,
                        color = StudioCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (stepsExpanded) StudioIcons.ChevronUp else StudioIcons.ChevronDown,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (stepsExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        message.planSteps.forEach { ps ->
                            McpPlannedStepRow(step = ps)
                        }
                        message.steps.forEach { st ->
                            McpStepRow(step = st)
                        }
                    }
                }
            }

            Text(
                text = message.text,
                color = if (isError) StudioRose else TextPrimary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            if (isError && message.errorKind in setOf(
                    AiErrorKind.MISSING_KEY_OR_URL,
                    AiErrorKind.AUTH_INVALID_KEY,
                    AiErrorKind.INSUFFICIENT_CREDITS,
                    AiErrorKind.QUOTA_OR_RATE_LIMITED,
                    AiErrorKind.ENDPOINT_NOT_FOUND
                )
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioAmber.copy(alpha = 0.16f))
                        .border(1.dp, StudioAmber.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenAiApiConfig)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Open AI API Settings", color = StudioAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun McpLiveExecutionCard(
    status: String,
    planComplexity: String,
    planSteps: List<McpPlannedStep>,
    liveSteps: List<McpStepRecord>
) {
    val headerSuffix = if (planSteps.isNotEmpty()) {
        val done = planSteps.count { it.status == McpPlanStepStatus.COMPLETED }
        val comp = if (planComplexity.isNotBlank()) " · $planComplexity" else ""
        " ($done/${planSteps.size}$comp)"
    } else if (liveSteps.isNotEmpty()) {
        " (${liveSteps.size} done)"
    } else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioViolet.copy(alpha = 0.12f))
            .border(1.dp, StudioViolet.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                text = "$status$headerSuffix",
                color = StudioCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (planSteps.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                planSteps.forEach { ps ->
                    McpPlannedStepRow(step = ps)
                }
            }
        }
        liveSteps.forEach { st ->
            McpStepRow(step = st)
        }
    }
}

@Composable
private fun McpPlannedStepRow(step: McpPlannedStep) {
    val (glyph, tint) = when (step.status) {
        McpPlanStepStatus.COMPLETED -> "✓" to StudioGreen
        McpPlanStepStatus.IN_PROGRESS -> "●" to StudioCyan
        McpPlanStepStatus.FAILED -> "✕" to StudioRose
        McpPlanStepStatus.PENDING -> "○" to TextMuted
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(StudioSurfaceElevated.copy(alpha = 0.65f))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = glyph, color = tint, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            text = "${step.index}. ${step.title}",
            color = if (step.status == McpPlanStepStatus.PENDING) TextMuted else TextPrimary,
            fontSize = 10.5.sp,
            fontWeight = if (step.status == McpPlanStepStatus.IN_PROGRESS) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun McpStepRow(step: McpStepRecord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(StudioSurface.copy(alpha = 0.85f))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (step.success) "✓" else "✕",
            color = if (step.success) StudioGreen else StudioRose,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = if (step.stepTitle.isNotBlank()) "${step.stepTitle}: ${step.summary}" else "${step.toolName}: ${step.summary}",
            color = TextSecondary,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (step.elapsedMs > 0L) {
            Text(
                text = "${step.elapsedMs}ms",
                color = TextMuted,
                fontSize = 9.sp
            )
        }
    }
}
