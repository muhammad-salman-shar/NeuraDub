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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.TextClipRenderer
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

private val TEXT_COLOR_SWATCHES: List<Long> = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFFFFEB3B, 0xFFFF9800,
    0xFFE53935, 0xFFE91E63, 0xFF9C27B0, 0xFF00E5FF,
    0xFF2196F3, 0xFF4CAF50, 0xFF8BC34A, 0xFF795548
)

private val LABEL_BG_SWATCHES: List<Long> = listOf(
    0x00000000, 0xCC000000, 0xE6FFFFFF, 0xD9E53935,
    0xD9FFEB3B, 0xD91E88E5, 0xD943A047, 0xD98E24AA,
    0xD9FF9800, 0xD900ACC1
)

private val ANIM_IN_OPTIONS: List<Pair<String, String>> = listOf(
    "none" to "None",
    "fade" to "Fade",
    "pop" to "Pop",
    "slide_left" to "Slide L",
    "slide_right" to "Slide R",
    "slide_up" to "Slide U",
    "slide_down" to "Slide D",
    "typewriter" to "Type"
)

private val ANIM_OUT_OPTIONS: List<Pair<String, String>> = listOf(
    "none" to "None",
    "fade" to "Fade",
    "pop" to "Pop",
    "slide_left" to "Slide L",
    "slide_right" to "Slide R",
    "slide_up" to "Slide U",
    "slide_down" to "Slide D"
)

/**
 * Clean InShot Text Mode Action Toolbar (only essential dubbing/editing actions, zero bloat).
 */
@Composable
fun TextActionToolbar(
    hasSelectedClip: Boolean,
    canSplit: Boolean,
    onAddText: () -> Unit,
    onEditSelected: () -> Unit,
    onSplitSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CloseCross,
                    contentDescription = "Cancel",
                    tint = Color(0xFFB5B5B5),
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextActionTile("Add", StudioIcons.TextTool, Color(0xFFA2C997), enabled = true, onClick = onAddText)
                TextActionTile("Edit", StudioIcons.EditPencil, Color.White, enabled = hasSelectedClip, onClick = onEditSelected)
                TextActionTile("Split", StudioIcons.SplitScissors, StudioCyan, enabled = canSplit, onClick = onSplitSelected)
                TextActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSelectedClip, onClick = onDuplicateSelected)
                TextActionTile("Delete", StudioIcons.TrashDelete, StudioRose, enabled = hasSelectedClip, onClick = onDeleteSelected)
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun TextActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else Color(0xFF4F4F4F),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (enabled) Color(0xFFE5E5E5) else Color(0xFF4F4F4F),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 5-Tab InShot Text Editor Sheet:
 * 0 = Keyboard | 1 = Style & Color | 2 = Font (Aa) | 3 = Format | 4 = Animation
 */
@Composable
fun TextStyleEditorSheet(
    clip: TextClipItem,
    onUpdateClip: ((TextClipItem) -> TextClipItem) -> Unit,
    onDone: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var styleSubTab by remember { mutableIntStateOf(0) } // 0=Text, 1=Border, 2=Shadow, 3=Label, 4=Opacity
    var animSubTab by remember { mutableIntStateOf(0) }  // 0=In, 1=Out

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF17171D))
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Live Text Input Bar (always quick to edit on top when in Keyboard tab)
        if (activeTab == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF23232D))
                    .border(1.dp, StudioCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = clip.text,
                    onValueChange = { txt -> onUpdateClip { it.copy(text = txt) } },
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    cursorBrush = SolidColor(StudioCyan),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (clip.text.isEmpty()) {
                            Text("Enter text...", color = Color(0xFF7A7A88), fontSize = 14.sp)
                        }
                        inner()
                    }
                )
            }
        }

        // 5-Icon Tab Strip + Done Checkmark
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorIconTab(StudioIcons.KeyboardInput, "Keyboard", activeTab == 0) { activeTab = 0 }
                EditorIconTab(StudioIcons.ColorPalette, "Color", activeTab == 1) { activeTab = 1 }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (activeTab == 2) StudioCyan.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { activeTab = 2 }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        color = if (activeTab == 2) StudioCyan else Color(0xFFA0A0AE),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                EditorIconTab(StudioIcons.FormatLines, "Format", activeTab == 3) { activeTab = 3 }
                EditorIconTab(StudioIcons.AnimMotion, "Animation", activeTab == 4) { activeTab = 4 }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onDone),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        when (activeTab) {
            // TAB 0: Quick Clear / Preset Dubbing Style Shortcuts
            0 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickStylePresetPill("Clean Sub") {
                        onUpdateClip {
                            it.copy(
                                textColorHex = 0xFFFFFFFF,
                                borderColorHex = 0xFF000000,
                                borderWidthDp = 2.8f,
                                labelBgColorHex = 0x00000000,
                                shadowEnabled = true
                            )
                        }
                    }
                    QuickStylePresetPill("Yellow Dub") {
                        onUpdateClip {
                            it.copy(
                                textColorHex = 0xFFFFEB3B,
                                borderColorHex = 0xFF000000,
                                borderWidthDp = 3.2f,
                                labelBgColorHex = 0x00000000,
                                shadowEnabled = true
                            )
                        }
                    }
                    QuickStylePresetPill("Dark Box") {
                        onUpdateClip {
                            it.copy(
                                textColorHex = 0xFFFFFFFF,
                                borderWidthDp = 0f,
                                labelBgColorHex = 0xCC000000,
                                shadowEnabled = false
                            )
                        }
                    }
                    QuickStylePresetPill("White Box") {
                        onUpdateClip {
                            it.copy(
                                textColorHex = 0xFF000000,
                                borderWidthDp = 0f,
                                labelBgColorHex = 0xE6FFFFFF,
                                shadowEnabled = false
                            )
                        }
                    }
                }
            }

            // TAB 1: Style & Color (Text / Border / Shadow / Label / Opacity)
            1 -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Text", "Border", "Shadow", "Label", "Opacity").forEachIndexed { idx, lbl ->
                            val sel = styleSubTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) Color.White else Color(0xFF262632))
                                    .clickable { styleSubTab = idx }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) Color(0xFF141418) else Color(0xFFB8B8C6),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    when (styleSubTab) {
                        0 -> ColorSwatchStrip(
                            colors = TEXT_COLOR_SWATCHES,
                            selectedHex = clip.textColorHex,
                            onSelect = { hex -> onUpdateClip { it.copy(textColorHex = hex) } }
                        )

                        1 -> {
                            ColorSwatchStrip(
                                colors = TEXT_COLOR_SWATCHES,
                                selectedHex = clip.borderColorHex,
                                onSelect = { hex -> onUpdateClip { it.copy(borderColorHex = hex) } }
                            )
                            CompactValueSlider(
                                label = "Width",
                                value = clip.borderWidthDp.coerceIn(0f, 8f),
                                range = 0f..8f,
                                display = "${(clip.borderWidthDp * 10).roundToInt()}",
                                onChange = { v -> onUpdateClip { it.copy(borderWidthDp = v) } }
                            )
                        }

                        2 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Drop Shadow", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Switch(
                                    checked = clip.shadowEnabled,
                                    onCheckedChange = { on -> onUpdateClip { it.copy(shadowEnabled = on) } },
                                    modifier = Modifier.height(26.dp),
                                    colors = SwitchDefaults.colors(checkedThumbColor = StudioBg, checkedTrackColor = StudioCyan)
                                )
                            }
                            if (clip.shadowEnabled) {
                                CompactValueSlider(
                                    label = "Blur",
                                    value = clip.shadowRadius.coerceIn(1f, 12f),
                                    range = 1f..12f,
                                    display = "${clip.shadowRadius.roundToInt()}",
                                    onChange = { v -> onUpdateClip { it.copy(shadowRadius = v) } }
                                )
                            }
                        }

                        3 -> {
                            ColorSwatchStrip(
                                colors = LABEL_BG_SWATCHES,
                                selectedHex = clip.labelBgColorHex,
                                onSelect = { hex -> onUpdateClip { it.copy(labelBgColorHex = hex) } }
                            )
                            if ((clip.labelBgColorHex ushr 24) > 0L) {
                                CompactValueSlider(
                                    label = "Radius",
                                    value = clip.labelCornerDp.coerceIn(0f, 20f),
                                    range = 0f..20f,
                                    display = "${clip.labelCornerDp.roundToInt()}",
                                    onChange = { v -> onUpdateClip { it.copy(labelCornerDp = v) } }
                                )
                            }
                        }

                        else -> {
                            CompactValueSlider(
                                label = "Opacity",
                                value = clip.opacity.coerceIn(0.1f, 1f),
                                range = 0.1f..1f,
                                display = "${(clip.opacity * 100f).roundToInt()}%",
                                onChange = { v -> onUpdateClip { it.copy(opacity = v) } }
                            )
                        }
                    }
                }
            }

            // TAB 2: Font Selection (Aa)
            2 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextClipRenderer.FONT_OPTIONS.forEach { (id, name) ->
                        val sel = clip.fontId == id
                        val fam = when (id) {
                            "serif" -> FontFamily.Serif
                            "mono" -> FontFamily.Monospace
                            else -> FontFamily.SansSerif
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (sel) StudioCyan.copy(alpha = 0.22f) else Color(0xFF252530))
                                .border(
                                    1.dp,
                                    if (sel) StudioCyan else Color(0xFF383846),
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { onUpdateClip { it.copy(fontId = id) } }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name,
                                color = if (sel) StudioCyan else Color.White,
                                fontSize = 13.sp,
                                fontFamily = fam,
                                fontWeight = if (id == "bold" || id == "display") FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // TAB 3: Format (Size, Spacing, Alignment, B/I/U/Caps)
            3 -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AlignIconBtn(StudioIcons.AlignLeft, clip.alignment == 0) { onUpdateClip { it.copy(alignment = 0) } }
                            AlignIconBtn(StudioIcons.AlignCenter, clip.alignment == 1) { onUpdateClip { it.copy(alignment = 1) } }
                            AlignIconBtn(StudioIcons.AlignRight, clip.alignment == 2) { onUpdateClip { it.copy(alignment = 2) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FormatTogglePill("B", clip.isBold) { onUpdateClip { it.copy(isBold = !it.isBold) } }
                            FormatTogglePill("I", clip.isItalic) { onUpdateClip { it.copy(isItalic = !it.isItalic) } }
                            FormatTogglePill("U", clip.isUnderline) { onUpdateClip { it.copy(isUnderline = !it.isUnderline) } }
                            FormatTogglePill("AA", clip.isAllCaps) { onUpdateClip { it.copy(isAllCaps = !it.isAllCaps) } }
                        }
                    }
                    CompactValueSlider(
                        label = "Size",
                        value = clip.fontSizeSp.coerceIn(14f, 54f),
                        range = 14f..54f,
                        display = "${clip.fontSizeSp.roundToInt()}",
                        onChange = { v -> onUpdateClip { it.copy(fontSizeSp = v) } }
                    )
                    CompactValueSlider(
                        label = "Space",
                        value = clip.letterSpacing.coerceIn(0f, 8f),
                        range = 0f..8f,
                        display = String.format(Locale.US, "%.1f", clip.letterSpacing),
                        onChange = { v -> onUpdateClip { it.copy(letterSpacing = v) } }
                    )
                }
            }

            // TAB 4: Motion Animations (In / Out + Duration)
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("In" to 0, "Out" to 1).forEach { (lbl, idx) ->
                            val sel = animSubTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) Color.White else Color(0xFF262632))
                                    .clickable { animSubTab = idx }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) Color(0xFF141418) else Color(0xFFB8B8C6),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val options = if (animSubTab == 0) ANIM_IN_OPTIONS else ANIM_OUT_OPTIONS
                    val selectedAnim = if (animSubTab == 0) clip.animIn else clip.animOut
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        options.forEach { (id, lbl) ->
                            val sel = selectedAnim == id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) StudioCyan.copy(alpha = 0.22f) else Color(0xFF252530))
                                    .border(1.dp, if (sel) StudioCyan else Color(0xFF383846), RoundedCornerShape(8.dp))
                                    .clickable {
                                        onUpdateClip {
                                            if (animSubTab == 0) it.copy(animIn = id) else it.copy(animOut = id)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) StudioCyan else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val curDurSec = ((if (animSubTab == 0) clip.animInDurationMs else clip.animOutDurationMs) / 1000f)
                        .coerceIn(0.1f, 1.5f)
                    CompactValueSlider(
                        label = "Speed",
                        value = curDurSec,
                        range = 0.1f..1.5f,
                        display = String.format(Locale.US, "%.1fs", curDurSec),
                        onChange = { v ->
                            val ms = (v * 1000f).roundToInt().toLong().coerceIn(100L, 1500L)
                            onUpdateClip {
                                if (animSubTab == 0) it.copy(animInDurationMs = ms) else it.copy(animOutDurationMs = ms)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorIconTab(
    icon: ImageVector,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) StudioCyan.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (selected) StudioCyan else Color(0xFFA0A0AE),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun QuickStylePresetPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF252530))
            .border(1.dp, Color(0xFF3A3A48), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(text = label, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ColorSwatchStrip(
    colors: List<Long>,
    selectedHex: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEach { hex ->
            val sel = selectedHex == hex
            val isNone = (hex ushr 24) == 0L
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (isNone) Color(0xFF282834) else Color(hex))
                    .border(
                        width = if (sel) 2.5.dp else 1.dp,
                        color = if (sel) StudioCyan else Color(0xFF555565),
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (isNone) {
                    Icon(
                        imageVector = StudioIcons.CloseCross,
                        contentDescription = "None",
                        tint = StudioRose,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactValueSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(44.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .height(24.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = StudioCyan,
                inactiveTrackColor = Color(0xFF343442)
            )
        )
        Text(
            text = display,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(34.dp)
        )
    }
}

@Composable
private fun AlignIconBtn(icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) StudioCyan.copy(alpha = 0.22f) else StudioSurfaceHighest)
            .border(1.dp, if (selected) StudioCyan else StudioBorder, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Align",
            tint = if (selected) StudioCyan else Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun FormatTogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) StudioCyan.copy(alpha = 0.22f) else StudioSurfaceHighest)
            .border(1.dp, if (active) StudioCyan else StudioBorder, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) StudioCyan else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
