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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderPresets
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState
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
 * Build 20: Real BYOK Multi-Provider Config & Live Model Discovery Panel.
 * Zero simulation: connects to live /models + OpenRouter /key endpoints and reports exact HTTP/quota status.
 */
@Composable
fun AiProviderConfigPanel(
    state: AiProviderUiState,
    onSaveAndDiscover: (profileId: String?, name: String, type: AiProviderType, baseUrl: String, apiKey: String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = state.activeProfile
    var editingProfileId by remember(active?.id) { mutableStateOf(active?.id) }
    var profileName by remember(active?.id) { mutableStateOf(active?.name ?: "OpenRouter") }
    var providerType by remember(active?.id) { mutableStateOf(active?.providerType ?: AiProviderType.OPENAI_COMPATIBLE) }
    var baseUrl by remember(active?.id) { mutableStateOf(active?.baseUrl ?: "https://openrouter.ai/api/v1") }
    var apiKeyInput by remember(active?.id) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var modelSearch by remember { mutableStateOf("") }
    var visionOnly by remember { mutableStateOf(false) }

    val filteredModels = remember(state.discoveredModels, modelSearch, visionOnly) {
        val q = modelSearch.trim().lowercase()
        state.discoveredModels.filter { m ->
            (!visionOnly || m.supportsVision) &&
                (q.isEmpty() || m.id.lowercase().contains(q) || m.displayName.lowercase().contains(q))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Saved Profiles Strip
        if (state.profiles.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.profiles.forEach { p ->
                        val isSel = p.id == state.activeProfileId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) StudioCyan.copy(alpha = 0.16f) else StudioSurface)
                                .border(1.dp, if (isSel) StudioCyan else StudioBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectProfile(p.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = p.name,
                                color = if (isSel) StudioCyan else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (p.lastModelCount > 0) {
                                Text(
                                    text = "${p.lastModelCount}",
                                    color = StudioGreen,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                imageVector = StudioIcons.Trash,
                                contentDescription = "Delete profile",
                                tint = StudioRose.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .size(13.dp)
                                    .clickable { onDeleteProfile(p.id) }
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                editingProfileId = null
                                profileName = "Custom Provider"
                                providerType = AiProviderType.OPENAI_COMPATIBLE
                                baseUrl = ""
                                apiKeyInput = ""
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("+ New", color = StudioAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Quick Provider Presets
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Quick Provider Presets", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiProviderPresets.ALL.forEach { preset ->
                        val activePreset = baseUrl.equals(preset.defaultBaseUrl, ignoreCase = true) &&
                            providerType == preset.providerType
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (activePreset) StudioViolet.copy(alpha = 0.22f) else StudioSurface)
                                .border(1.dp, if (activePreset) StudioViolet else StudioBorder, RoundedCornerShape(9.dp))
                                .clickable {
                                    profileName = preset.label
                                    providerType = preset.providerType
                                    if (preset.defaultBaseUrl.isNotEmpty()) {
                                        baseUrl = preset.defaultBaseUrl
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = preset.label,
                                color = if (activePreset) StudioViolet else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (activePreset) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Protocol Adapter Selector (OpenAI-Compatible | Gemini Native | Anthropic Native)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProviderType.entries.forEach { t ->
                    val sel = providerType == t
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) StudioCyan.copy(alpha = 0.16f) else StudioSurface)
                            .border(1.dp, if (sel) StudioCyan else StudioBorder, RoundedCornerShape(9.dp))
                            .clickable { providerType = t }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (t) {
                                AiProviderType.OPENAI_COMPATIBLE -> "OpenAI API"
                                AiProviderType.GEMINI_NATIVE -> "Gemini"
                                AiProviderType.ANTHROPIC_NATIVE -> "Anthropic"
                            },
                            color = if (sel) StudioCyan else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Base URL + API Key Form
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurface)
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StyledDarkInput(
                    label = "Profile Name",
                    value = profileName,
                    placeholder = "e.g., OpenRouter or My Gemini",
                    onValueChange = { profileName = it }
                )
                StyledDarkInput(
                    label = "API Base URL",
                    value = baseUrl,
                    placeholder = "https://openrouter.ai/api/v1 or http://127.0.0.1:8080/v1",
                    onValueChange = { baseUrl = it }
                )
                StyledDarkInput(
                    label = if (!active?.apiKeyMask.isNullOrBlank() && editingProfileId == active?.id) {
                        "API Key (Saved in Keystore: ${active?.apiKeyMask})"
                    } else {
                        "API Key (Optional for Local / SaMu Lab · Encrypted)"
                    },
                    value = apiKeyInput,
                    placeholder = if (!active?.apiKeyMask.isNullOrBlank() && editingProfileId == active?.id) {
                        "Leave blank to keep saved key, or paste new key"
                    } else {
                        "Paste API key (sk-... / AIza...) or leave blank for local server"
                    },
                    isSecret = !showKey,
                    trailingLabel = if (showKey) "Hide" else "Show",
                    onTrailingClick = { showKey = !showKey },
                    onValueChange = { apiKeyInput = it }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (state.isDiscovering) StudioSurfaceElevated else StudioCyan)
                        .clickable(enabled = !state.isDiscovering) {
                            onSaveAndDiscover(editingProfileId, profileName, providerType, baseUrl, apiKeyInput)
                            apiKeyInput = ""
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isDiscovering) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = StudioCyan,
                                strokeWidth = 2.dp
                            )
                            Text("Fetching Live Models & Quota...", color = StudioCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = "Connect & Discover Live Models",
                            color = Color(0xFF090C10),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Real Live Status / Quota / Error Card
        state.lastDiscovery?.let { disc ->
            item {
                val accent = when {
                    disc.success && disc.errorKind == AiErrorKind.NONE -> StudioGreen
                    disc.errorKind == AiErrorKind.INSUFFICIENT_CREDITS || disc.errorKind == AiErrorKind.QUOTA_OR_RATE_LIMITED -> StudioAmber
                    else -> StudioRose
                }
                val quotaText = (disc.quota ?: state.liveQuota)?.formatSummary().orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = 0.13f))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = disc.message,
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (quotaText.isNotBlank()) {
                        Text(
                            text = quotaText,
                            color = TextPrimary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Active Model Pill + Search / Vision Filter
        if (state.discoveredModels.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!active?.selectedModelId.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(StudioViolet.copy(alpha = 0.15f))
                                .border(1.dp, StudioViolet.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Selected Model: ${active?.selectedModelId}",
                                color = StudioViolet,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            StyledDarkInput(
                                label = "",
                                value = modelSearch,
                                placeholder = "Search ${state.discoveredModels.size} live models...",
                                onValueChange = { modelSearch = it }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (visionOnly) StudioCyan.copy(alpha = 0.18f) else StudioSurface)
                                .border(1.dp, if (visionOnly) StudioCyan else StudioBorder, RoundedCornerShape(9.dp))
                                .clickable { visionOnly = !visionOnly }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Vision",
                                color = if (visionOnly) StudioCyan else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            items(filteredModels.take(80), key = { it.id }) { m ->
                val isSelected = active?.selectedModelId == m.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (isSelected) StudioCyan.copy(alpha = 0.14f) else StudioSurfaceElevated)
                        .border(1.dp, if (isSelected) StudioCyan else StudioBorder, RoundedCornerShape(11.dp))
                        .clickable { onSelectModel(m.id) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = m.displayName,
                            color = if (isSelected) StudioCyan else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = m.id,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (m.supportsVideoInput) CapabilityTag("VIDEO", StudioViolet)
                            if (m.supportsVision) CapabilityTag("VISION", StudioCyan)
                            if (m.supportsTools) CapabilityTag("TOOLS", StudioGreen)
                            if (m.isFreeTier) CapabilityTag("FREE", StudioAmber)
                            if (m.contextWindowTokens > 0) {
                                CapabilityTag("${m.contextWindowTokens / 1000}K", TextSecondary)
                            }
                            if (m.pricingSummary.isNotBlank() && !m.isFreeTier) {
                                CapabilityTag(m.pricingSummary, TextSecondary)
                            }
                        }
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(StudioCyan),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.CheckMark,
                                contentDescription = "Selected",
                                tint = Color(0xFF090C10),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioBorder, RoundedCornerShape(11.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Enter your API Key and tap Connect & Discover Live Models. Every model, capability badge, credit check, and rate-limit error is fetched live from your endpoint (zero hardcoded fake lists).",
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CapabilityTag(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(text = text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StyledDarkInput(
    label: String,
    value: String,
    placeholder: String,
    isSecret: Boolean = false,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotBlank()) {
            Text(text = label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp),
                    cursorBrush = SolidColor(StudioCyan),
                    visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailingLabel != null && onTrailingClick != null) {
                Text(
                    text = trailingLabel,
                    color = StudioCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onTrailingClick)
                )
            }
        }
    }
}
