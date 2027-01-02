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
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.mutableStateOf
import com.neurasamu.build.neura_dub.media.SavedTextStylePreset
import com.neurasamu.build.neura_dub.media.TextStyleAiJsonEngine
import java.util.UUID
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.neurasamu.build.neura_dub.media.SavedTextAnimPreset
import com.neurasamu.build.neura_dub.media.TextAnimAiJsonEngine
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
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
    onCreateStyle: () -> Unit,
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
                TextActionTile("Create", StudioIcons.SparklesMagic, Color(0xFFFFD54F), enabled = true, onClick = onCreateStyle)
                TextActionTile("Edit", StudioIcons.EditPencil, Color.White, enabled = hasSelectedClip, onClick = onEditSelected)
                TextActionTile("Split", StudioIcons.Scissors, StudioCyan, enabled = canSplit, onClick = onSplitSelected)
                TextActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSelectedClip, onClick = onDuplicateSelected)
                TextActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSelectedClip, onClick = onDeleteSelected)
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
    onOpenCreateStyle: () -> Unit = {},
    onOpenCreateAnim: () -> Unit = {},
    onStartColorPicker: (String) -> Unit = {},
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var savedStylePresets by remember { mutableStateOf(TextStyleAiJsonEngine.loadSavedPresets(context)) }
    var savedAnimPresets by remember { mutableStateOf(TextAnimAiJsonEngine.loadSavedAnimPresets(context)) }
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
                EditorIconTab(StudioIcons.CameraLens, "3D Cam", activeTab == 5) { activeTab = 5 }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFFD54F).copy(alpha = 0.18f))
                        .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenCreateStyle)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✦ Create",
                        color = Color(0xFFFFD54F),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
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
                            onSelect = { hex -> onUpdateClip { it.copy(textColorHex = hex, gradientEnabled = false) } },
                            onPickFromVideo = { onStartColorPicker("text") }
                        )

                        1 -> {
                            ColorSwatchStrip(
                                colors = TEXT_COLOR_SWATCHES,
                                selectedHex = clip.borderColorHex,
                                onSelect = { hex -> onUpdateClip { it.copy(borderColorHex = hex) } },
                                onPickFromVideo = { onStartColorPicker("border") }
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
                                onSelect = { hex -> onUpdateClip { it.copy(labelBgColorHex = hex) } },
                                onPickFromVideo = { onStartColorPicker("label") }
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

            // TAB 2: Font Selection (Aa) + User-Created AI Styled Presets (rendered in their exact JSON style!)
            2 -> {
                LaunchedEffect(Unit) {
                    savedStylePresets = TextStyleAiJsonEngine.loadSavedPresets(context)
                }
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (savedStylePresets.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            savedStylePresets.forEach { preset ->
                                val isSel = clip.customStyleName.equals(preset.name, ignoreCase = true)
                                StyledTextPresetCard(
                                    preset = preset,
                                    selected = isSel,
                                    onApply = {
                                        TextStyleAiJsonEngine.parseAndApplyStyleJson(preset.json, clip)
                                            .onSuccess { (_, styled) ->
                                                onUpdateClip {
                                                    styled.copy(
                                                        id = it.id,
                                                        text = it.text,
                                                        startMs = it.startMs,
                                                        durationMs = it.durationMs,
                                                        posX = it.posX,
                                                        posY = it.posY,
                                                        scale = it.scale,
                                                        rotationDeg = it.rotationDeg,
                                                        keyframeChannels = it.keyframeChannels,
                                                        customStyleName = preset.name
                                                    )
                                                }
                                            }
                                    },
                                    onDelete = null
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFFFFD54F).copy(alpha = 0.18f))
                                .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                                .clickable(onClick = onOpenCreateStyle)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✦ Create",
                                color = Color(0xFFFFD54F),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        TextClipRenderer.FONT_OPTIONS.forEach { (id, name) ->
                            val sel = clip.fontId == id && clip.customStyleName.isBlank()
                            val fam = when (id) {
                                "serif", "slab" -> FontFamily.Serif
                                "mono" -> FontFamily.Monospace
                                "cursive" -> FontFamily.Cursive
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
                                    .clickable { onUpdateClip { it.copy(fontId = id, customStyleName = "") } }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = name,
                                    color = if (sel) StudioCyan else Color.White,
                                    fontSize = 13.sp,
                                    fontFamily = fam,
                                    fontWeight = if (id == "bold" || id == "display" || id == "wide") FontWeight.ExtraBold else FontWeight.Medium
                                )
                            }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Layout", color = Color(0xFFB5B5C5), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        listOf("Free (Overflow)" to false, "Wrap Box" to true).forEach { (lbl, isWrap) ->
                            val sel = clip.wrapEnabled == isWrap
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) StudioCyan else Color(0xFF262632))
                                    .clickable { onUpdateClip { it.copy(wrapEnabled = isWrap) } }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) StudioBg else Color(0xFFD0D0DC),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    CompactValueSlider(
                        label = "Size",
                        value = clip.fontSizeSp.coerceIn(14f, 140f),
                        range = 14f..140f,
                        display = "${clip.fontSizeSp.roundToInt()}",
                        onChange = { v -> onUpdateClip { it.copy(fontSizeSp = v) } }
                    )
                    if (clip.wrapEnabled) {
                        CompactValueSlider(
                            label = "Box W",
                            value = (clip.maxWidthRatio * 100f).coerceIn(25f, 95f),
                            range = 25f..95f,
                            display = "${(clip.maxWidthRatio * 100f).roundToInt()}%",
                            onChange = { v -> onUpdateClip { it.copy(maxWidthRatio = (v / 100f).coerceIn(0.25f, 0.95f)) } }
                        )
                    }
                    CompactValueSlider(
                        label = "Space",
                        value = clip.letterSpacing.coerceIn(0f, 8f),
                        range = 0f..8f,
                        display = String.format(Locale.US, "%.1f", clip.letterSpacing),
                        onChange = { v -> onUpdateClip { it.copy(letterSpacing = v) } }
                    )
                }
            }

            // TAB 5: 360° 3D Text Camera (Position X/Y, Giant Zoom, Rotation Z, 3D Pitch/Yaw, Depth)
            5 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 210.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "360° 3D Text Camera",
                            color = StudioCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF262632))
                                .clickable {
                                    onUpdateClip {
                                        it.copy(
                                            posX = 0.5f,
                                            posY = 0.5f,
                                            scale = 1.0f,
                                            rotationDeg = 0f,
                                            rotateXDeg = 0f,
                                            rotateYDeg = 0f,
                                            cameraPerspective = 12f
                                        )
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text("Reset 3D", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    CompactValueSlider(
                        label = "Pos X",
                        value = clip.posX.coerceIn(-1.0f, 2.0f),
                        range = -1.0f..2.0f,
                        display = "${((clip.posX - 0.5f) * 200f).roundToInt()}%",
                        onChange = { v -> onUpdateClip { it.copy(posX = v) } }
                    )
                    CompactValueSlider(
                        label = "Pos Y",
                        value = clip.posY.coerceIn(-1.0f, 2.0f),
                        range = -1.0f..2.0f,
                        display = "${((clip.posY - 0.5f) * 200f).roundToInt()}%",
                        onChange = { v -> onUpdateClip { it.copy(posY = v) } }
                    )
                    CompactValueSlider(
                        label = "Zoom",
                        value = clip.scale.coerceIn(0.2f, 12.0f),
                        range = 0.2f..12.0f,
                        display = "${(clip.scale * 100f).roundToInt()}%",
                        onChange = { v -> onUpdateClip { it.copy(scale = v) } }
                    )
                    CompactValueSlider(
                        label = "Rot Z",
                        value = clip.rotationDeg.coerceIn(-360f, 360f),
                        range = -360f..360f,
                        display = "${clip.rotationDeg.roundToInt()}°",
                        onChange = { v -> onUpdateClip { it.copy(rotationDeg = v) } }
                    )
                    CompactValueSlider(
                        label = "3D X",
                        value = clip.rotateXDeg.coerceIn(-180f, 180f),
                        range = -180f..180f,
                        display = "${clip.rotateXDeg.roundToInt()}°",
                        onChange = { v -> onUpdateClip { it.copy(rotateXDeg = v) } }
                    )
                    CompactValueSlider(
                        label = "3D Y",
                        value = clip.rotateYDeg.coerceIn(-180f, 180f),
                        range = -180f..180f,
                        display = "${clip.rotateYDeg.roundToInt()}°",
                        onChange = { v -> onUpdateClip { it.copy(rotateYDeg = v) } }
                    )
                    CompactValueSlider(
                        label = "Depth",
                        value = clip.cameraPerspective.coerceIn(4f, 26f),
                        range = 4f..26f,
                        display = "${clip.cameraPerspective.roundToInt()}",
                        onChange = { v -> onUpdateClip { it.copy(cameraPerspective = v) } }
                    )
                }
            }

            // TAB 4: Motion Animations (In / Out + AI Create + Saved Custom Animations + Speed)
            else -> {
                LaunchedEffect(Unit) {
                    savedAnimPresets = TextAnimAiJsonEngine.loadSavedAnimPresets(context)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFFFFD54F).copy(alpha = 0.20f))
                                .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                .clickable(onClick = onOpenCreateAnim)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✦ AI Create",
                                color = Color(0xFFFFD54F),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    val options = if (animSubTab == 0) ANIM_IN_OPTIONS else ANIM_OUT_OPTIONS
                    val selectedAnim = if (animSubTab == 0) clip.animIn else clip.animOut
                    val phaseKey = if (animSubTab == 0) "in" else "out"
                    val matchingCustomAnims = savedAnimPresets.filter { it.phase == phaseKey }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        matchingCustomAnims.forEach { preset ->
                            val isSel = selectedAnim == "custom_json" &&
                                (if (animSubTab == 0) clip.customAnimInJson == preset.json else clip.customAnimOutJson == preset.json)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) Color(0xFFFFD54F).copy(alpha = 0.25f) else Color(0xFF2A2538))
                                    .border(1.dp, if (isSel) Color(0xFFFFD54F) else Color(0xFF544B70), RoundedCornerShape(8.dp))
                                    .clickable {
                                        val dur = TextAnimAiJsonEngine.parseCustomAnimSpec(preset.json).getOrNull()?.durationMs ?: 450L
                                        onUpdateClip {
                                            if (animSubTab == 0) {
                                                it.copy(animIn = "custom_json", customAnimInJson = preset.json, animInDurationMs = dur, customAnimName = preset.name)
                                            } else {
                                                it.copy(animOut = "custom_json", customAnimOutJson = preset.json, animOutDurationMs = dur, customAnimName = preset.name)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "✦ ${preset.name}",
                                    color = if (isSel) Color(0xFFFFD54F) else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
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
    onSelect: (Long) -> Unit,
    onPickFromVideo: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onPickFromVideo != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232533))
                    .border(1.5.dp, StudioCyan, CircleShape)
                    .clickable(onClick = onPickFromVideo),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.EditPencil,
                    contentDescription = "Pick color from video",
                    tint = StudioCyan,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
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


/**
 * AI Font & Style JSON Creator Sheet ("Create" inside Text Tool):
 * 1. Copy Sample Prompt -> user pastes in any AI + writes/attaches reference style at the bottom.
 * 2. Paste AI JSON -> 1-tap Apply to current text (or create new styled text) & Save Preset for reuse.
 */
@Composable
fun TextAiCreateStyleSheet(
    clip: TextClipItem?,
    onApplyStyledClip: (TextClipItem) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var jsonText by remember { mutableStateOf("") }
    var presetName by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var savedPresets by remember { mutableStateOf(TextStyleAiJsonEngine.loadSavedPresets(context)) }

    fun applyJson(raw: String, autoLabel: String? = null) {
        val base = clip ?: TextClipItem(id = "tmp_create", text = "SaMuDub")
        val res = TextStyleAiJsonEngine.parseAndApplyStyleJson(raw, base)
        res.onSuccess { (parsedName, styled) ->
            val finalName = autoLabel?.takeIf { it.isNotBlank() } ?: parsedName
            onApplyStyledClip(styled.copy(customStyleName = finalName))
            if (presetName.isBlank()) presetName = finalName
            statusMsg = "Applied \"$finalName\"!"
            isError = false
        }.onFailure { err ->
            statusMsg = err.message ?: "Invalid JSON"
            isError = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .background(Color(0xFF17171D))
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "✦ Create AI Font & Style",
                    color = Color(0xFFFFD54F),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Copy prompt -> Paste in any AI + write your style -> Paste JSON below",
                    color = TextSecondary,
                    fontSize = 10.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Done", tint = StudioBg, modifier = Modifier.size(15.dp))
            }
        }

        // Step 1: Copy Sample Prompt + Paste JSON quick actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFFD54F))
                    .clickable {
                        clipboard.setText(AnnotatedString(TextStyleAiJsonEngine.SAMPLE_AI_TEXT_STYLE_PROMPT))
                        statusMsg = "Sample Prompt copied! Paste in any AI & write your style at the end."
                        isError = false
                    }
                    .padding(vertical = 9.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Copy Sample Prompt",
                    color = Color.Black,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF262632))
                    .border(1.dp, StudioCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .clickable {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            jsonText = pasted
                            statusMsg = "JSON pasted! Tap Apply Style."
                            isError = false
                        } else {
                            statusMsg = "Clipboard is empty"
                            isError = true
                        }
                    }
                    .padding(vertical = 9.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Paste JSON",
                    color = StudioCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Starter 1-tap Pro AI Styles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Starters:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            TextStyleAiJsonEngine.STARTER_STYLE_PRESETS.forEach { (title, sampleJson) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF23232E))
                        .border(1.dp, Color(0xFF39394A), RoundedCornerShape(8.dp))
                        .clickable {
                            jsonText = sampleJson
                            presetName = title
                            applyJson(sampleJson, title)
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // JSON Input Field
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 78.dp, max = 128.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101016))
                .border(1.dp, if (isError) StudioRose else Color(0xFF343444), RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            BasicTextField(
                value = jsonText,
                onValueChange = { jsonText = it },
                textStyle = TextStyle(
                    color = Color(0xFFE6F4FF),
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(StudioCyan),
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (jsonText.isBlank()) {
                        Text(
                            text = "Paste AI-generated JSON here... {\"style_name\": \"...\", \"font_id\": \"display\", ...}",
                            color = Color(0xFF666678),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    inner()
                }
            )
        }

        // Optional Preset Name + Apply / Save buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF23232D))
                    .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                BasicTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                    cursorBrush = SolidColor(StudioCyan),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (presetName.isBlank()) {
                            Text("Preset name (optional)", color = Color(0xFF707082), fontSize = 11.5.sp)
                        }
                        inner()
                    }
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(StudioCyan)
                    .clickable {
                        if (jsonText.isBlank()) {
                            statusMsg = "Paste JSON first (or tap a Starter above)"
                            isError = true
                        } else {
                            applyJson(jsonText, presetName.ifBlank { null })
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Apply", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF282834))
                    .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .clickable {
                        if (jsonText.isBlank()) {
                            statusMsg = "Paste valid JSON before saving"
                            isError = true
                            return@clickable
                        }
                        val base = clip ?: TextClipItem(id = "tmp", text = "Text")
                        val res = TextStyleAiJsonEngine.parseAndApplyStyleJson(jsonText, base)
                        res.onSuccess { (parsedName, styled) ->
                            val finalName = presetName.ifBlank { parsedName }
                            val saved = SavedTextStylePreset(
                                id = "ts_${UUID.randomUUID().toString().take(8)}",
                                name = finalName,
                                json = TextStyleAiJsonEngine.extractJsonBlock(jsonText),
                                previewColorHex = if (styled.gradientEnabled) styled.gradientStartHex else styled.textColorHex,
                                previewBgHex = if ((styled.labelBgColorHex ushr 24) > 20L) styled.labelBgColorHex else 0xFF222330
                            )
                            savedPresets = TextStyleAiJsonEngine.savePreset(context, saved)
                            onApplyStyledClip(styled.copy(customStyleName = finalName))
                            statusMsg = "Saved & applied \"$finalName\"!"
                            isError = false
                        }.onFailure { err ->
                            statusMsg = err.message ?: "Invalid JSON"
                            isError = true
                        }
                    }
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text("Save", color = Color(0xFFFFD54F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(
                text = statusMsg!!,
                color = if (isError) StudioRose else Color(0xFF4ADE80),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Saved Custom Presets Strip
        if (savedPresets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Your Saved AI Styles:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    savedPresets.forEach { preset ->
                        StyledTextPresetCard(
                            preset = preset,
                            selected = clip?.customStyleName.equals(preset.name, ignoreCase = true),
                            onApply = {
                                jsonText = preset.json
                                presetName = preset.name
                                applyJson(preset.json, preset.name)
                            },
                            onDelete = {
                                savedPresets = TextStyleAiJsonEngine.deletePreset(context, preset.id)
                            }
                        )
                    }
                }
            }
        }
    }
}


/**
 * Renders a user-created AI Text Style card whose own label name (e.g. "Bold Black")
 * is drawn using the EXACT TextClipRenderer canvas engine (font, gradient, glow, stroke, shadow, skew, label bg).
 */
@Composable
fun StyledTextPresetCard(
    preset: SavedTextStylePreset,
    selected: Boolean,
    onApply: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val previewClip = remember(preset.id, preset.name, preset.json) {
        val base = TextClipItem(
            id = "prev_${preset.id}",
            text = preset.name.ifBlank { "Style" },
            startMs = 0L,
            durationMs = 5000L,
            posX = 0.5f,
            posY = 0.5f,
            fontSizeSp = 38f,
            scale = 1.0f,
            animIn = "none",
            animOut = "none"
        )
        TextStyleAiJsonEngine.parseAndApplyStyleJson(preset.json, base)
            .getOrNull()?.second
            ?.copy(
                text = preset.name.ifBlank { "Style" },
                posX = 0.5f,
                posY = 0.5f,
                fontSizeSp = 38f,
                scale = 1.0f,
                animIn = "none",
                animOut = "none",
                maxWidthRatio = 0.94f
            ) ?: base
    }

    val cardWidthDp = ((preset.name.length.coerceIn(5, 16) * 8) + 46).dp

    Box(
        modifier = Modifier
            .width(cardWidthDp)
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1E202B))
            .border(
                width = if (selected) 1.8.dp else 1.dp,
                color = if (selected) StudioCyan else Color(0xFF42455A),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onApply)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            drawIntoCanvas { canvas ->
                try {
                    TextClipRenderer.drawTextClip(
                        canvas = canvas.nativeCanvas,
                        clip = previewClip,
                        stageWidth = size.width,
                        stageHeight = size.height,
                        globalTimeMs = 1500L
                    )
                } catch (_: Throwable) {}
            }
        }
        if (onDelete != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC121218))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Text("×", color = StudioRose, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/**
 * AI Text Animation JSON Creator Sheet ("✦ AI Create" inside Text Animation tab).
 */
@Composable
fun TextAiCreateAnimSheet(
    clip: TextClipItem?,
    onApplyCustomAnim: (phase: String, animJson: String, name: String, durationMs: Long) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var jsonText by remember { mutableStateOf("") }
    var presetName by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var savedAnims by remember { mutableStateOf(TextAnimAiJsonEngine.loadSavedAnimPresets(context)) }

    fun applyAnim(raw: String, customLabel: String? = null) {
        val res = TextAnimAiJsonEngine.parseCustomAnimSpec(raw)
        res.onSuccess { spec ->
            val finalName = customLabel?.takeIf { it.isNotBlank() } ?: spec.name
            val cleaned = TextStyleAiJsonEngine.extractJsonBlock(raw)
            onApplyCustomAnim(spec.phase, cleaned, finalName, spec.durationMs)
            if (presetName.isBlank()) presetName = finalName
            statusMsg = "Applied ${spec.phase.uppercase()} animation \"$finalName\"!"
            isError = false
        }.onFailure { err ->
            statusMsg = err.message ?: "Invalid Animation JSON"
            isError = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 450.dp)
            .verticalScroll(rememberScrollState())
            .background(Color(0xFF17171D))
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "✦ Create AI Text Animation",
                    color = Color(0xFFFFD54F),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Copy prompt -> Paste in AI + describe motion -> Paste JSON below",
                    color = TextSecondary,
                    fontSize = 10.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Done", tint = StudioBg, modifier = Modifier.size(15.dp))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFFD54F))
                    .clickable {
                        clipboard.setText(AnnotatedString(TextAnimAiJsonEngine.SAMPLE_AI_TEXT_ANIM_PROMPT))
                        statusMsg = "Animation Prompt copied! Paste in any AI & describe your motion."
                        isError = false
                    }
                    .padding(vertical = 9.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Copy Anim Prompt", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF262632))
                    .border(1.dp, StudioCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .clickable {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            jsonText = pasted
                            statusMsg = "JSON pasted! Tap Apply or Save."
                            isError = false
                        } else {
                            statusMsg = "Clipboard is empty"
                            isError = true
                        }
                    }
                    .padding(vertical = 9.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Paste JSON", color = StudioCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Starters:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            TextAnimAiJsonEngine.STARTER_ANIM_PRESETS.forEach { (title, sampleJson) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF23232E))
                        .border(1.dp, Color(0xFF39394A), RoundedCornerShape(8.dp))
                        .clickable {
                            jsonText = sampleJson
                            presetName = title
                            applyAnim(sampleJson, title)
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 74.dp, max = 120.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101016))
                .border(1.dp, if (isError) StudioRose else Color(0xFF343444), RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            BasicTextField(
                value = jsonText,
                onValueChange = { jsonText = it },
                textStyle = TextStyle(color = Color(0xFFE6F4FF), fontSize = 11.5.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(StudioCyan),
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (jsonText.isBlank()) {
                        Text(
                            text = "Paste AI Animation JSON here... {\"anim_name\": \"Elastic Slam\", \"easing\": \"elastic\", ...}",
                            color = Color(0xFF666678),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    inner()
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF23232D))
                    .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                BasicTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                    cursorBrush = SolidColor(StudioCyan),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (presetName.isBlank()) {
                            Text("Animation name (optional)", color = Color(0xFF707082), fontSize = 11.5.sp)
                        }
                        inner()
                    }
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(StudioCyan)
                    .clickable {
                        if (jsonText.isBlank()) {
                            statusMsg = "Paste JSON first"
                            isError = true
                        } else {
                            applyAnim(jsonText, presetName.ifBlank { null })
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Apply", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF282834))
                    .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .clickable {
                        if (jsonText.isBlank()) {
                            statusMsg = "Paste valid JSON before saving"
                            isError = true
                            return@clickable
                        }
                        TextAnimAiJsonEngine.parseCustomAnimSpec(jsonText).onSuccess { spec ->
                            val finalName = presetName.ifBlank { spec.name }
                            val cleaned = TextStyleAiJsonEngine.extractJsonBlock(jsonText)
                            val saved = SavedTextAnimPreset(
                                id = "ta_${UUID.randomUUID().toString().take(8)}",
                                name = finalName,
                                phase = spec.phase,
                                json = cleaned
                            )
                            savedAnims = TextAnimAiJsonEngine.saveAnimPreset(context, saved)
                            onApplyCustomAnim(spec.phase, cleaned, finalName, spec.durationMs)
                            statusMsg = "Saved & applied \"$finalName\"!"
                            isError = false
                        }.onFailure { err ->
                            statusMsg = err.message ?: "Invalid Animation JSON"
                            isError = true
                        }
                    }
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text("Save", color = Color(0xFFFFD54F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(
                text = statusMsg!!,
                color = if (isError) StudioRose else Color(0xFF4ADE80),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (savedAnims.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Saved AI Text Animations:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    savedAnims.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF262335))
                                .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .clickable {
                                    jsonText = preset.json
                                    presetName = preset.name
                                    applyAnim(preset.json, preset.name)
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "✦ ${preset.name} (${preset.phase.uppercase()})",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "×",
                                color = StudioRose,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clickable {
                                    savedAnims = TextAnimAiJsonEngine.deleteAnimPreset(context, preset.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Live Video Color Eyedropper Overlay drawn directly on top of the main video preview stage.
 * Drag the circular reticle anywhere on the video frame to pick its exact color for Text, Border, or Label!
 */
@Composable
fun VideoStageColorEyedropperOverlay(
    clips: List<VideoClipItem>,
    activeClipIndex: Int,
    currentTimeMsState: StateFlow<Long>,
    targetLabel: String,
    initialColorHex: Long,
    onColorPicked: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val latestOnPicked by rememberUpdatedState(onColorPicked)

    var normX by remember { mutableFloatStateOf(0.5f) }
    var normY by remember { mutableFloatStateOf(0.45f) }
    var pickedHex by remember { mutableStateOf(initialColorHex) }
    var sampledFrame by remember { mutableStateOf<Bitmap?>(null) }

    val activeClip = clips.getOrNull(activeClipIndex) ?: clips.firstOrNull()
    val captureTimeMs = remember(activeClip?.id) { currentTimeMsState.value }

    LaunchedEffect(activeClip?.id, activeClip?.uriString, captureTimeMs) {
        val clip = activeClip ?: return@LaunchedEffect
        val src = clip.playbackSourceString() ?: clip.exportSourceString() ?: return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            try {
                if (clip.isPhoto) {
                    val f = File(src)
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, opts)
                    else context.contentResolver.openInputStream(Uri.parse(src))?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } else {
                    val ret = MediaMetadataRetriever()
                    try {
                        if (src.startsWith("content://") || src.startsWith("file://")) {
                            ret.setDataSource(context, Uri.parse(src))
                        } else {
                            ret.setDataSource(src)
                        }
                        val localMs = (clip.trimStartRatio * clip.durationMs).toLong() + captureTimeMs
                        val clampedUs = localMs.coerceIn(0L, (clip.durationMs - 40L).coerceAtLeast(0L)) * 1000L
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            ret.getScaledFrameAtTime(clampedUs, MediaMetadataRetriever.OPTION_CLOSEST, 360, 360)
                                ?: ret.getScaledFrameAtTime(clampedUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 360)
                        } else {
                            ret.getFrameAtTime(clampedUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        }
                    } finally {
                        try { ret.release() } catch (_: Throwable) {}
                    }
                }
            } catch (_: Throwable) {
                null
            }
        }
        sampledFrame = bmp
    }

    fun sampleAt(nx: Float, ny: Float) {
        val bmp = sampledFrame ?: return
        if (bmp.isRecycled || bmp.width <= 2 || bmp.height <= 2) return
        val px = (nx.coerceIn(0.01f, 0.99f) * (bmp.width - 1)).toInt()
        val py = (ny.coerceIn(0.01f, 0.99f) * (bmp.height - 1)).toInt()
        var rSum = 0; var gSum = 0; var bSum = 0; var cnt = 0
        for (dy in -1..1) {
            val yy = (py + dy).coerceIn(0, bmp.height - 1)
            for (dx in -1..1) {
                val xx = (px + dx).coerceIn(0, bmp.width - 1)
                val c = bmp.getPixel(xx, yy)
                rSum += android.graphics.Color.red(c)
                gSum += android.graphics.Color.green(c)
                bSum += android.graphics.Color.blue(c)
                cnt++
            }
        }
        if (cnt > 0) {
            val argb = (0xFFL shl 24) or
                (((rSum / cnt).toLong() and 0xFFL) shl 16) or
                (((gSum / cnt).toLong() and 0xFFL) shl 8) or
                ((bSum / cnt).toLong() and 0xFFL)
            pickedHex = argb
            latestOnPicked(argb)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    normX = (offset.x / w).coerceIn(0.02f, 0.98f)
                    normY = (offset.y / h).coerceIn(0.02f, 0.98f)
                    sampleAt(normX, normY)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        normX = (start.x / w).coerceIn(0.02f, 0.98f)
                        normY = (start.y / h).coerceIn(0.02f, 0.98f)
                        sampleAt(normX, normY)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        normX = (normX + dragAmount.x / w).coerceIn(0.02f, 0.98f)
                        normY = (normY + dragAmount.y / h).coerceIn(0.02f, 0.98f)
                        sampleAt(normX, normY)
                    }
                )
            }
    ) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = normX * stageW
            val cy = normY * stageH
            val outerR = 26.dp.toPx()
            val innerR = 16.dp.toPx()
            val ringCol = Color(pickedHex.toInt())

            // Outer dark halo + live color ring + crisp white border + center crosshair
            drawCircle(color = Color(0x99000000), radius = outerR + 3.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
            drawCircle(color = ringCol, radius = (outerR + innerR) * 0.5f, center = Offset(cx, cy), style = Stroke(width = outerR - innerR))
            drawCircle(color = Color.White, radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
            drawCircle(color = Color.White, radius = innerR, center = Offset(cx, cy), style = Stroke(width = 1.2.dp.toPx()))
            val cross = 6.dp.toPx()
            drawLine(Color.White, Offset(cx - cross, cy), Offset(cx + cross, cy), strokeWidth = 1.5.dp.toPx())
            drawLine(Color.White, Offset(cx, cy - cross), Offset(cx, cy + cross), strokeWidth = 1.5.dp.toPx())
        }

        // Top floating confirmation pill
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xDD141620))
                .border(1.dp, StudioCyan.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(pickedHex.toInt()))
                    .border(1.dp, Color.White, CircleShape)
            )
            Text(
                text = "Drag to pick $targetLabel color",
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioCyan)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text("Done", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
