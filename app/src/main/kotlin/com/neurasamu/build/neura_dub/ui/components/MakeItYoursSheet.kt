package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.MakeItYoursShareCodec
import com.neurasamu.build.neura_dub.model.MakeItYoursTemplate
import com.neurasamu.build.neura_dub.model.TemplateAudioOverride
import com.neurasamu.build.neura_dub.model.TemplatePickedClip
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun MakeItYoursScreen(
    template: MakeItYoursTemplate,
    virtualStorageItems: List<VirtualStorageItem>,
    onCreateEdit: (
        pickedClips: List<TemplatePickedClip>,
        textOverrides: Map<String, String>,
        audioOverride: TemplateAudioOverride?
    ) -> Unit,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val slots = template.requiredSlots
    val pickedBySlot = remember(template.id) { mutableStateMapOf<Int, TemplatePickedClip>() }
    val editableTexts = remember(template.id) { template.textSlots.filter { it.editableInTemplate } }
    val textValues = remember(template.id) {
        mutableStateMapOf<String, String>().apply {
            editableTexts.forEach { put(it.clip.id, it.clip.text) }
        }
    }
    var pickingSlotNumber by remember { mutableStateOf<Int?>(null) } // 0 = pick all multi
    var selectedAudioItem by remember { mutableStateOf<VirtualStorageItem?>(null) }
    var beatResnapEnabled by remember { mutableStateOf(true) }
    var copyBanner by remember { mutableStateOf<String?>(null) }

    val myClips = remember(virtualStorageItems) {
        virtualStorageItems.filter { it.folder == VirtualFolder.MY }
    }
    val audioStorage = remember(virtualStorageItems) {
        virtualStorageItems.filter { it.folder == VirtualFolder.AUDIO }
    }

    val activeSlotPicker = pickingSlotNumber
    if (activeSlotPicker != null) {
        InAppMediaPickerWindow(
            isVideoMode = true,
            title = if (activeSlotPicker == 0) {
                "Pick ${slots.size} Clips for Template"
            } else {
                "Pick Clip #$activeSlotPicker"
            },
            showRecordVoiceButton = false,
            allowMultiSelect = (activeSlotPicker == 0),
            confirmButtonLabel = "Use Selected",
            onDismiss = { pickingSlotNumber = null },
            onMediaSelected = { item ->
                val clip = TemplatePickedClip(
                    uriString = item.uri.toString(),
                    label = item.title.ifBlank { "Clip #$activeSlotPicker" },
                    isPhoto = item.isPhoto,
                    durationMs = item.durationMs.coerceAtLeast(1_000L),
                    width = item.width.coerceAtLeast(1),
                    height = item.height.coerceAtLeast(1)
                )
                val targetSlot = if (activeSlotPicker == 0) {
                    slots.firstOrNull { !pickedBySlot.containsKey(it.slotNumber) }?.slotNumber ?: 1
                } else activeSlotPicker
                pickedBySlot[targetSlot] = clip
                pickingSlotNumber = null
            },
            onMultiMediaSelected = { selected ->
                if (activeSlotPicker == 0) {
                    slots.forEachIndexed { idx, slot ->
                        val item = selected.getOrNull(idx) ?: return@forEachIndexed
                        pickedBySlot[slot.slotNumber] = TemplatePickedClip(
                            uriString = item.uri.toString(),
                            label = item.title.ifBlank { "Clip #${slot.slotNumber}" },
                            isPhoto = item.isPhoto,
                            durationMs = item.durationMs.coerceAtLeast(1_000L),
                            width = item.width.coerceAtLeast(1),
                            height = item.height.coerceAtLeast(1)
                        )
                    }
                } else if (selected.isNotEmpty()) {
                    val item = selected.first()
                    pickedBySlot[activeSlotPicker] = TemplatePickedClip(
                        uriString = item.uri.toString(),
                        label = item.title.ifBlank { "Clip #$activeSlotPicker" },
                        isPhoto = item.isPhoto,
                        durationMs = item.durationMs.coerceAtLeast(1_000L),
                        width = item.width.coerceAtLeast(1),
                        height = item.height.coerceAtLeast(1)
                    )
                }
                pickingSlotNumber = null
            },
            onRecordVoiceClick = {}
        )
        return
    }

    val allSlotsFilled = slots.isNotEmpty() && slots.all { pickedBySlot.containsKey(it.slotNumber) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioBorder, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.BackArrow,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Make It Yours",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "${template.title} · ${template.aspectRatio} · ${String.format(Locale.US, "%.1fs", template.totalDurationMs / 1000f)} · ${template.timelineBlueprint.size} cuts",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Share Link / Caption Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioViolet.copy(alpha = 0.16f))
                    .border(1.dp, StudioViolet.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable {
                        val link = MakeItYoursShareCodec.encodeShareLink(template)
                        clipboard.setText(AnnotatedString(link))
                        copyBanner = "Copied neurasam.com/store template link!"
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Copy Share Link", color = StudioViolet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                    .clickable {
                        val caption = MakeItYoursShareCodec.buildCaptionSnippet(template)
                        clipboard.setText(AnnotatedString(caption))
                        copyBanner = "Copied caption + link for Reels/Shorts!"
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Copy Caption", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (copyBanner != null) {
            Text(
                text = copyBanner!!,
                color = StudioGreen,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Quick Pick All + Auto-fill from My Clips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioCyan.copy(alpha = 0.16f))
                            .border(1.dp, StudioCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable { pickingSlotNumber = 0 }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+ Pick All ${slots.size} Clips",
                            color = StudioCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (myClips.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurfaceElevated)
                                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    slots.forEachIndexed { idx, slot ->
                                        val item = myClips[idx % myClips.size]
                                        pickedBySlot[slot.slotNumber] = TemplatePickedClip(
                                            uriString = item.uriString,
                                            label = item.name,
                                            isPhoto = item.kind.name == "PHOTO",
                                            durationMs = item.durationMs.coerceAtLeast(1_500L),
                                            width = item.width.coerceAtLeast(1080),
                                            height = item.height.coerceAtLeast(1920)
                                        )
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Use My Clips", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Required Media Slots
            items(slots, key = { it.slotNumber }) { slot ->
                val picked = pickedBySlot[slot.slotNumber]
                val usageNote = if (slot.usageCount > 1) {
                    " · Auto-repeats ${slot.usageCount}x (cuts ${slot.usedCutIndices.joinToString(",")})"
                } else ""
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceElevated)
                        .border(
                            1.dp,
                            if (picked != null) StudioGreen.copy(alpha = 0.6f) else StudioBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { pickingSlotNumber = slot.slotNumber }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioCyan.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text("#${slot.slotNumber}", color = StudioCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = picked?.label ?: "Tap to choose ${slot.preferredKind}",
                            color = if (picked != null) TextPrimary else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${slot.preferredKind.uppercase(Locale.US)} · min ${String.format(Locale.US, "%.1fs", slot.minDurationMs / 1000f)}$usageNote",
                            color = TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (picked != null) "Change" else "Pick",
                        color = StudioCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Editable Text Slots
            if (editableTexts.isNotEmpty()) {
                item {
                    Text(
                        text = "Customize Texts (${editableTexts.size})",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(editableTexts, key = { it.clip.id }) { tb ->
                    val curVal = textValues[tb.clip.id] ?: tb.clip.text
                    OutlinedTextField(
                        value = curVal,
                        onValueChange = { textValues[tb.clip.id] = it },
                        label = { Text(tb.slotHint, fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioCyan,
                            unfocusedBorderColor = StudioBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }
            }

            // Optional Audio Swap + Beat Re-Snap
            if (audioStorage.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurface)
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Audio Track", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = selectedAudioItem?.let { "Custom: ${it.name}" }
                                ?: "Default: ${template.audioBlueprint?.title ?: "Template Audio"}",
                            color = StudioGreen,
                            fontSize = 11.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selectedAudioItem == null) StudioGreen.copy(alpha = 0.2f) else StudioSurfaceElevated)
                                    .clickable { selectedAudioItem = null }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text("Template Audio", color = TextPrimary, fontSize = 10.sp)
                            }
                            audioStorage.take(2).forEach { aud ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selectedAudioItem?.id == aud.id) StudioGreen.copy(alpha = 0.2f) else StudioSurfaceElevated)
                                        .clickable { selectedAudioItem = aud }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(aud.name.take(16), color = TextPrimary, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                        if (selectedAudioItem != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Auto Beat Re-Snap (+-25%)", color = TextSecondary, fontSize = 11.sp)
                                Switch(checked = beatResnapEnabled, onCheckedChange = { beatResnapEnabled = it })
                            }
                        }
                    }
                }
            }
        }

        // Bottom CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Button(
                onClick = {
                    val ordered = slots.mapNotNull { pickedBySlot[it.slotNumber] }
                    val audOverride = selectedAudioItem?.let {
                        TemplateAudioOverride(
                            uriString = it.uriString,
                            title = it.name.substringBeforeLast('.'),
                            durationMs = it.durationMs.coerceAtLeast(1_000L),
                            beatResnap = beatResnapEnabled
                        )
                    }
                    onCreateEdit(ordered, textValues.toMap(), audOverride)
                },
                enabled = allSlotsFilled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioCyan,
                    disabledContainerColor = StudioSurfaceElevated
                )
            ) {
                Text(
                    text = if (allSlotsFilled) "Make It Yours · Create Edit" else "Pick All ${slots.size} Clips to Continue",
                    color = if (allSlotsFilled) Color(0xFF090C10) else TextMuted,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun ImportTemplateCodeDialog(
    onDismiss: () -> Unit,
    onImportRaw: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text("Paste Template Link or Code", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a neurasam.com/store link, an NDT1:... code, or even an entire Reel/Shorts caption or comment.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("https://neurasam.com/store?tpl=NDT1:...", fontSize = 11.sp) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioCyan,
                        unfocusedBorderColor = StudioBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (input.isNotBlank()) {
                        onImportRaw(input)
                        onDismiss()
                    }
                }
            ) {
                Text("Open Template", color = StudioCyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
