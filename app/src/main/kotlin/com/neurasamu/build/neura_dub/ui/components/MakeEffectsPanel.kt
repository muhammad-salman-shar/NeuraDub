package com.neurasamu.build.neura_dub.ui.components

import com.neurasamu.build.neura_dub.model.AiProviderUiState
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.MakeEffectsPrompts
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.delay

enum class EffectsApplyStage {
    IDLE,
    VALIDATING,
    LOADING,
    APPLYING,
    APPLIED,
    ERROR
}

data class MakeEffectsUiState(
    val stage: EffectsApplyStage = EffectsApplyStage.IDLE,
    val progress: Float = 0f,
    val statusLine: String = "",
    val warnings: List<String> = emptyList(),
    val appliedPresetName: String? = null
)

@Composable
fun MakeEffectsBottomSheetContent(
    activeEffectsName: String?,
    videoDurationMs: Long = 15_000L,
    videoWidth: Int = 1080,
    videoHeight: Int = 1920,
    clipCount: Int = 1,
    clipSummary: String = "",
    beatSummary: String = "",
    canvasSummary: String = "",
    audioSummary: String = "",
    safeZoneSummary: String = "",
    currentPlanJson: String = "",
    inspectorDefaultJson: String = "",
    onRunInspectQuery: (String) -> String? = { null },
    onExportContactSheet: ((String) -> Unit) -> Unit = {},
    onScanSubjectBboxes: ((String) -> Unit) -> Unit = {},
    initialJsonCode: String,
    savedPresets: List<SavedEffectsPreset>,
    applyState: MakeEffectsUiState,
    canRevertBake: Boolean = false,
    onRevertLastBake: () -> Unit = {},
    onApplyJson: (String) -> Unit,
    onResetEffects: () -> Unit,
    onSavePreset: (String, String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onClearStatus: () -> Unit,
    onClose: () -> Unit,
    mcpAgentState: McpAgentUiState = McpAgentUiState(),
    aiProviderState: AiProviderUiState = AiProviderUiState(),
    virtualStorageMyCount: Int = 0,
    virtualStorageRefCount: Int = 0,
    onSendMcpMessage: (String) -> Unit = {},
    onStopMcpAgent: () -> Unit = {},
    onClearMcpChat: () -> Unit = {},
    onOpenMcpWorkspace: () -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var guideExpanded by remember { mutableStateOf(false) }
    var codeText by remember(initialJsonCode) { mutableStateOf(initialJsonCode) }
    var copiedPromptId by remember { mutableStateOf<String?>(null) }
    var justCopiedCode by remember { mutableStateOf(false) }
    var showSaveNameRow by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var inspectorOutput by remember(inspectorDefaultJson) { mutableStateOf(inspectorDefaultJson) }
    var justCopiedOutput by remember { mutableStateOf(false) }
    var inspectorNotice by remember { mutableStateOf<String?>(null) }
    var isExportingGrid by remember { mutableStateOf(false) }
    var isScanningSubjects by remember { mutableStateOf(false) }
    var aiEditMode by remember { mutableStateOf(0) } // 0 = Manual JSON, 1 = Chat Mode (MCP)

    LaunchedEffect(justCopiedOutput) {
        if (justCopiedOutput) {
            delay(1400L)
            justCopiedOutput = false
        }
    }
    LaunchedEffect(applyState.stage, applyState.statusLine, inspectorDefaultJson) {
        if (applyState.stage == EffectsApplyStage.APPLIED && inspectorDefaultJson.isNotBlank()) {
            inspectorOutput = inspectorDefaultJson
            inspectorNotice = "Step applied! Copy Output JSON below to confirm with AI."
        }
    }

    LaunchedEffect(copiedPromptId) {
        if (copiedPromptId != null) {
            delay(1500L)
            copiedPromptId = null
        }
    }
    LaunchedEffect(justCopiedCode) {
        if (justCopiedCode) {
            delay(1200L)
            justCopiedCode = false
        }
    }

    val isBusy = applyState.stage == EffectsApplyStage.VALIDATING ||
        applyState.stage == EffectsApplyStage.LOADING ||
        applyState.stage == EffectsApplyStage.APPLYING

    // Build 22: Dedicated Dual-Mode Chat View (non-nested scroll container)
    if (aiEditMode == 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioViolet.copy(alpha = 0.22f))
                        .border(1.dp, StudioViolet, RoundedCornerShape(10.dp))
                        .clickable { aiEditMode = 1 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Chat Mode (MCP)", color = StudioViolet, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceHighest)
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable { aiEditMode = 0 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Manual JSON", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCyan.copy(alpha = 0.14f))
                        .border(1.dp, StudioCyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable {
                            onClose()
                            onOpenMcpWorkspace()
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("Split View", color = StudioCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            McpChatPanel(
                agentState = mcpAgentState,
                providerState = aiProviderState,
                myFolderCount = virtualStorageMyCount,
                refFolderCount = virtualStorageRefCount,
                hasActiveProject = true,
                onSendMessage = onSendMcpMessage,
                onStopAgent = onStopMcpAgent,
                onClearChat = onClearMcpChat,
                onOpenAiApiConfig = {
                    onClose()
                    onOpenMcpWorkspace()
                },
                onOpenStorageTab = {
                    onClose()
                    onOpenMcpWorkspace()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(450.dp)
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Build 22: Dual Mode Switcher inside Editor AI Edit [Chat Mode | Manual JSON]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceHighest)
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                    .clickable { aiEditMode = 1 }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Chat Mode (MCP)", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioCyan.copy(alpha = 0.2f))
                    .border(1.dp, StudioCyan, RoundedCornerShape(10.dp))
                    .clickable { aiEditMode = 0 }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Manual JSON", color = StudioCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioViolet.copy(alpha = 0.14f))
                    .border(1.dp, StudioViolet.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable {
                        onClose()
                        onOpenMcpWorkspace()
                    }
                    .padding(horizontal = 9.dp, vertical = 8.dp)
            ) {
                Text("Storage (${virtualStorageMyCount + virtualStorageRefCount})", color = StudioViolet, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 1. Sleek Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(StudioCyan.copy(alpha = 0.16f))
                        .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.AiEditChip,
                        contentDescription = "AI Edit",
                        tint = StudioCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column {
                    Text(
                        text = "AI Edit",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = activeEffectsName?.let { "Active: $it  |  ${MakeEffectsPrompts.formatDurationLabel(videoDurationMs)}" } ?: "Video: ${MakeEffectsPrompts.formatDurationLabel(videoDurationMs)} (auto-copied in prompt)",
                        color = if (activeEffectsName != null) StudioCyan else TextSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canRevertBake) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioAmber.copy(alpha = 0.16f))
                            .border(1.dp, StudioAmber.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable(enabled = !isBusy) { onRevertLastBake() }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = StudioIcons.ResetArrow,
                            contentDescription = "Revert Bake",
                            tint = StudioAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Revert Bake",
                            color = StudioAmber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (activeEffectsName != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioRose.copy(alpha = 0.15f))
                            .border(1.dp, StudioRose.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable(enabled = !isBusy) { onResetEffects() }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = StudioIcons.ResetArrow,
                            contentDescription = "Reset effects",
                            tint = StudioRose,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Reset",
                            color = StudioRose,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                        imageVector = StudioIcons.CloseCross,
                        contentDescription = "Close",
                        tint = TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // 2. Collapsible 3-Step Quick Guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF191C24))
                .border(1.dp, StudioBorder, RoundedCornerShape(11.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { guideExpanded = !guideExpanded }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = StudioIcons.InfoGuide,
                        contentDescription = "Guide",
                        tint = StudioCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Quick Guide (3 Steps)",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = if (guideExpanded) StudioIcons.ChevronUp else StudioIcons.ChevronDown,
                    contentDescription = "Toggle guide",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            AnimatedVisibility(visible = guideExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GuideStepPill(Modifier.weight(1f), "1", StudioIcons.CopyClipboard, "Copy any prompt card")
                    GuideStepPill(Modifier.weight(1f), "2", StudioIcons.SparklesMagic, "Generate JSON in any AI")
                    GuideStepPill(Modifier.weight(1f), "3", StudioIcons.PasteClipboard, "Paste below & Apply")
                }
            }
        }

        // 2B. Zero-Touch AI Reference & Multi-Pass Bar (Prompt 1, Prompt 2, Copy Live JSON)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF171B24))
                .border(1.dp, StudioCyan.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI ZERO-TOUCH WORKFLOW (v4)",
                    color = StudioCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp
                )
                if (beatSummary.isNotBlank()) {
                    Text(
                        text = "Beats Ready",
                        color = StudioGreen,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val p1Copied = copiedPromptId == "stage1_analyze"
                val p2Copied = copiedPromptId == "stage2_json"
                val liveCopied = copiedPromptId == "live_json"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (p1Copied) StudioGreen.copy(alpha = 0.18f) else StudioSurfaceHighest)
                        .border(1.dp, if (p1Copied) StudioGreen else Color(0xFF9C6ADE).copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable {
                            val p1 = MakeEffectsPrompts.buildStage1AnalyzePrompt(
                                videoDurationMs = videoDurationMs,
                                videoWidth = videoWidth,
                                videoHeight = videoHeight,
                                clipCount = clipCount,
                                clipSummary = clipSummary,
                                beatSummary = beatSummary,
                                canvasSummary = canvasSummary,
                                audioSummary = audioSummary,
                                safeZoneSummary = safeZoneSummary
                            )
                            clipboard.setText(AnnotatedString(p1))
                            copiedPromptId = "stage1_analyze"
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (p1Copied) "P1 Copied!" else "Prompt 1 (Analyze)",
                        color = if (p1Copied) StudioGreen else Color(0xFFD4BAFF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (p2Copied) StudioGreen.copy(alpha = 0.18f) else StudioCyan.copy(alpha = 0.16f))
                        .border(1.dp, if (p2Copied) StudioGreen else StudioCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable {
                            val refCard = MakeEffectsPrompts.FULL_CONTROL_CARD
                            val p2 = MakeEffectsPrompts.buildStage2JsonPrompt(
                                card = refCard,
                                videoDurationMs = videoDurationMs,
                                videoWidth = videoWidth,
                                videoHeight = videoHeight,
                                clipCount = clipCount,
                                clipSummary = clipSummary,
                                beatSummary = beatSummary,
                                canvasSummary = canvasSummary,
                                audioSummary = audioSummary,
                                safeZoneSummary = safeZoneSummary
                            )
                            clipboard.setText(AnnotatedString(p2))
                            copiedPromptId = "stage2_json"
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (p2Copied) "P2 Copied!" else "Prompt 2 (JSON)",
                        color = if (p2Copied) StudioGreen else StudioCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (liveCopied) StudioGreen.copy(alpha = 0.18f) else StudioSurfaceHighest)
                        .border(1.dp, if (liveCopied) StudioGreen else StudioAmber.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable {
                            val outJson = currentPlanJson.ifBlank { codeText }
                            if (outJson.isNotBlank()) {
                                clipboard.setText(AnnotatedString(outJson))
                                copiedPromptId = "live_json"
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (liveCopied) "Copied!" else "Live JSON",
                        color = if (liveCopied) StudioGreen else StudioAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // 3. 10 Ready-Made Master Prompt Cards (Name + Copy Icon ONLY)
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = "PROMPT CARDS",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            val rows = MakeEffectsPrompts.PROMPT_CARDS.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { card ->
                        val isCopied = copiedPromptId == card.id
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isCopied) StudioGreen.copy(alpha = 0.14f) else Color(0xFF1F222C))
                                .border(
                                    1.dp,
                                    if (isCopied) StudioGreen.copy(alpha = 0.65f) else StudioBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    val fullPrompt = MakeEffectsPrompts.buildStage2JsonPrompt(
                                        card = card,
                                        videoDurationMs = videoDurationMs,
                                        videoWidth = videoWidth,
                                        videoHeight = videoHeight,
                                        clipCount = clipCount,
                                        clipSummary = clipSummary,
                                        beatSummary = beatSummary,
                                        canvasSummary = canvasSummary,
                                        audioSummary = audioSummary,
                                        safeZoneSummary = safeZoneSummary
                                    )
                                    clipboard.setText(AnnotatedString(fullPrompt))
                                    copiedPromptId = card.id
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = card.title,
                                color = if (isCopied) StudioGreen else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (isCopied) StudioIcons.CheckMark else StudioIcons.CopyClipboard,
                                contentDescription = "Copy prompt",
                                tint = if (isCopied) StudioGreen else StudioCyan,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // 4. Saved Presets Strip (when user has saved custom presets)
        if (savedPresets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SAVED PRESETS",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    savedPresets.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(StudioSurfaceHighest)
                                .border(1.dp, StudioBorder, RoundedCornerShape(9.dp))
                                .clickable(enabled = !isBusy) {
                                    codeText = preset.jsonCode
                                    onApplyJson(preset.jsonCode)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = StudioIcons.Play,
                                contentDescription = "Run preset",
                                tint = StudioCyan,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = preset.name,
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { onDeletePreset(preset.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = StudioIcons.Trash,
                                    contentDescription = "Delete preset",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Code Input Box + Paste / Copy / Save Icons + Apply Button
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "EFFECT CODE (JSON)",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactIconAction(
                        icon = StudioIcons.PasteClipboard,
                        label = "Paste",
                        tint = StudioCyan
                    ) {
                        val clipText = clipboard.getText()?.text
                        if (!clipText.isNullOrBlank()) {
                            codeText = clipText
                            onClearStatus()
                        }
                    }
                    CompactIconAction(
                        icon = if (justCopiedCode) StudioIcons.CheckMark else StudioIcons.CopyClipboard,
                        label = if (justCopiedCode) "Copied" else "Copy",
                        tint = if (justCopiedCode) StudioGreen else TextPrimary
                    ) {
                        if (codeText.isNotBlank()) {
                            clipboard.setText(AnnotatedString(codeText))
                            justCopiedCode = true
                        }
                    }
                    CompactIconAction(
                        icon = StudioIcons.BookmarkSave,
                        label = "Save",
                        tint = StudioAmber
                    ) {
                        if (codeText.isNotBlank()) {
                            showSaveNameRow = !showSaveNameRow
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showSaveNameRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF1D202A))
                        .border(1.dp, StudioAmber.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it.take(32) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(StudioAmber),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (presetNameInput.isEmpty()) {
                                Text("Preset name...", color = TextSecondary, fontSize = 12.sp)
                            }
                            inner()
                        }
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioAmber)
                            .clickable {
                                val nm = presetNameInput.trim().ifBlank { activeEffectsName ?: "My Preset" }
                                onSavePreset(nm, codeText)
                                presetNameInput = ""
                                showSaveNameRow = false
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Save", color = StudioBg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = 148.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFF12141B))
                    .border(
                        1.dp,
                        when (applyState.stage) {
                            EffectsApplyStage.ERROR -> StudioRose
                            EffectsApplyStage.APPLIED -> StudioGreen.copy(alpha = 0.7f)
                            else -> StudioBorder
                        },
                        RoundedCornerShape(11.dp)
                    )
                    .padding(10.dp)
            ) {
                BasicTextField(
                    value = codeText,
                    onValueChange = {
                        codeText = it
                        if (applyState.stage == EffectsApplyStage.ERROR) onClearStatus()
                    },
                    textStyle = TextStyle(
                        color = Color(0xFFE6EDF3),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    cursorBrush = SolidColor(StudioCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 76.dp, max = 126.dp),
                    decorationBox = { inner ->
                        if (codeText.isEmpty()) {
                            Text(
                                text = "Paste AI generated JSON code here...",
                                color = Color(0xFF6B7280),
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        inner()
                    }
                )
            }

            // 6. Micro-UI States: Validating -> Loading -> Applying / Applied Tick + Undo / Error
            if (isBusy) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCyan.copy(alpha = 0.10f))
                        .border(1.dp, StudioCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = applyState.statusLine.ifBlank { "Loading Effects..." },
                            color = StudioCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${(applyState.progress * 100).toInt()}%",
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { applyState.progress.coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = StudioCyan,
                        trackColor = StudioSurfaceHighest
                    )
                }
            } else if (applyState.stage == EffectsApplyStage.APPLIED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioGreen.copy(alpha = 0.14f))
                        .border(1.dp, StudioGreen.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = StudioIcons.CheckMark,
                            contentDescription = "Applied",
                            tint = StudioGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = applyState.statusLine.ifBlank { "Effects applied to timeline" },
                            color = StudioGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Undo",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF282E3A))
                            .clickable(onClick = onResetEffects)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            } else if (applyState.stage == EffectsApplyStage.ERROR) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioRose.copy(alpha = 0.14f))
                        .border(1.dp, StudioRose.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = StudioIcons.CloseCross,
                        contentDescription = "Error",
                        tint = StudioRose,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = applyState.statusLine.ifBlank { "Code incomplete or invalid JSON." },
                        color = StudioRose,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Primary Apply / Run Inspector Query CTA
            Button(
                onClick = {
                    val inspectRes = onRunInspectQuery(codeText)
                    if (inspectRes != null) {
                        inspectorOutput = inspectRes
                        inspectorNotice = "Inspector query executed — copy Output JSON below for AI!"
                    } else {
                        inspectorNotice = null
                        onApplyJson(codeText)
                    }
                },
                enabled = !isBusy && codeText.isNotBlank(),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioCyan,
                    disabledContainerColor = StudioSurfaceHighest
                ),
                contentPadding = PaddingValues(vertical = 11.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = StudioIcons.SparklesMagic,
                    contentDescription = "Apply Effects",
                    tint = if (!isBusy && codeText.isNotBlank()) StudioBg else TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isBusy) "Applying..." else "Apply / Run Query",
                    color = if (!isBusy && codeText.isNotBlank()) StudioBg else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // AI OUTPUT / LIVE PROJECT & TOOL STATUS INSPECTOR BOX
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFF12151E))
                    .border(1.dp, StudioCyan.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "AI OUTPUT / STATUS INSPECTOR",
                        color = StudioCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(StudioSurfaceHighest)
                                .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                                .clickable {
                                    val fresh = onRunInspectQuery("{\"inspect\":[\"all\"]}") ?: inspectorDefaultJson
                                    inspectorOutput = fresh
                                    inspectorNotice = "Live project, camera & tools status refreshed."
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Inspect All", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (justCopiedOutput) StudioGreen.copy(alpha = 0.22f) else StudioCyan.copy(alpha = 0.18f))
                                .border(1.dp, if (justCopiedOutput) StudioGreen else StudioCyan.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                .clickable {
                                    val out = inspectorOutput.ifBlank { inspectorDefaultJson }
                                    if (out.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(out))
                                        justCopiedOutput = true
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (justCopiedOutput) "Copied!" else "Copy Output",
                                color = if (justCopiedOutput) StudioGreen else StudioCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1A2232))
                            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                            .clickable(enabled = !isScanningSubjects) {
                                isScanningSubjects = true
                                inspectorNotice = "Scanning ML subject_bbox & face_center..."
                                onScanSubjectBboxes { statusMsg ->
                                    isScanningSubjects = false
                                    val fresh = onRunInspectQuery("{\"inspect\":[\"all\"]}") ?: inspectorDefaultJson
                                    inspectorOutput = fresh
                                    inspectorNotice = statusMsg
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isScanningSubjects) "Scanning..." else "Scan Subject BBox",
                            color = StudioCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1D241E))
                            .border(1.dp, StudioGreen.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                            .clickable(enabled = !isExportingGrid) {
                                isExportingGrid = true
                                inspectorNotice = "Rendering 3x3 Contact Sheet PNG..."
                                onExportContactSheet { msg ->
                                    isExportingGrid = false
                                    inspectorNotice = msg
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isExportingGrid) "Exporting..." else "3x3 Grid PNG",
                            color = StudioGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (!inspectorNotice.isNullOrBlank()) {
                    Text(
                        text = inspectorNotice!!,
                        color = StudioGreen,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0C0E14))
                        .border(1.dp, StudioBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp)
                ) {
                    Text(
                        text = inspectorOutput.ifBlank { "Tap 'Inspect All' or paste {\"inspect\":[\"all\"]} above to inspect timeline, camera & tools status for AI." },
                        color = Color(0xFFA7F3D0),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideStepPill(
    modifier: Modifier,
    stepNum: String,
    icon: ImageVector,
    label: String
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurfaceElevated)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = stepNum,
                color = StudioCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextPrimary,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 10.sp,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun CompactIconAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(StudioSurfaceHighest)
            .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
