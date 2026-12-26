package com.neurasamu.build.neura_dub.ui.components.multitrack

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.KeyframeEvaluator
import com.neurasamu.build.neura_dub.media.MultiTrackTimelineManager
import com.neurasamu.build.neura_dub.media.PipLayerRenderer
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.LayerBlendMode
import com.neurasamu.build.neura_dub.model.MaskShapeType
import com.neurasamu.build.neura_dub.model.MaskSpace
import com.neurasamu.build.neura_dub.model.MediaType
import com.neurasamu.build.neura_dub.model.TimelineClip
import com.neurasamu.build.neura_dub.model.TimelineTrack
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private enum class LayerSubPanel {
    NONE,
    KEYFRAMES,
    GRAPH,
    BLEND,
    MASK,
    EFFECTS
}

private val CORE_ANIM_PROPERTIES = listOf(
    AnimatableProperty.POS_X,
    AnimatableProperty.POS_Y,
    AnimatableProperty.SCALE_X,
    AnimatableProperty.ROTATION,
    AnimatableProperty.OPACITY,
    AnimatableProperty.BLUR_RADIUS,
    AnimatableProperty.GLOW_INTENSITY,
    AnimatableProperty.MASK_POS_X,
    AnimatableProperty.MASK_POS_Y,
    AnimatableProperty.MASK_ROTATION,
    AnimatableProperty.MASK_SCALE,
    AnimatableProperty.MASK_FEATHER
)

/**
 * Complete Pro Multi-Track & Universal Keyframe Studio Bottom Panel:
 * Hosts Unlimited Multi-Track Timeline + Keyframe Action Bar + Interactive Bezier/Bounce Graph Picker
 * + Clip Context Menu (Split, Duplicate-to-Track-Below, Replace Media, Blend, Screen-Locked Mask, Layer Effects).
 */
@Composable
fun MultiTrackStudioBottomPanel(
    state: EditSnapshot,
    totalDurationMs: Long,
    currentTimeMsState: StateFlow<Long>,
    selectedClipId: String?,
    onSelectClip: (String?) -> Unit,
    onMaskEditActiveChanged: (Boolean) -> Unit,
    onSeekMs: (Long) -> Unit,
    onPausePlayback: () -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tracks = state.multiTracks

    var currentMs by remember { mutableLongStateOf(currentTimeMsState.value) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { currentMs = it }
    }

    var activeSubPanel by remember { mutableStateOf(LayerSubPanel.KEYFRAMES) }
    var activeProperty by remember { mutableStateOf(AnimatableProperty.POS_X) }
    var stagger150Enabled by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var copiedChannels by remember { mutableStateOf<Pair<Long, Map<AnimatableProperty, KeyframeChannel>>?>(null) }

    LaunchedEffect(activeSubPanel) {
        onMaskEditActiveChanged(activeSubPanel == LayerSubPanel.MASK)
    }

    val selectedPair = MultiTrackTimelineManager.findClip(tracks, selectedClipId)
    val selectedClip = selectedPair?.second

    fun applyTracks(next: List<TimelineTrack>, msg: String? = null, selectId: String? = selectedClipId) {
        onUpdateEdit { it.copy(multiTracks = next) }
        if (selectId != selectedClipId) onSelectClip(selectId)
        if (!msg.isNullOrBlank()) statusText = msg
    }

    // System Media Browser for "Add Overlay / New Track"
    val addTrackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        statusText = "Importing layer..."
        scope.launch {
            val imported = withContext(Dispatchers.IO) { PipLayerRenderer.importPipMedia(context, uri) }
            if (imported == null) {
                statusText = "Could not import media"
            } else {
                val res = MultiTrackTimelineManager.addOverlayClipAsNewTrack(
                    tracks = state.multiTracks,
                    mediaUri = imported.localPathOrUri,
                    mediaType = if (imported.isPhoto) MediaType.IMAGE else MediaType.VIDEO,
                    label = imported.label,
                    playheadMs = currentMs,
                    durationMs = imported.durationMs,
                    width = imported.width,
                    height = imported.height
                )
                applyTracks(res.tracks, res.message, res.affectedClipId)
            }
        }
    }

    // System Media Browser for Non-Destructive "Replace Media"
    val replaceMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetId = selectedClipId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        statusText = "Replacing media..."
        scope.launch {
            val imported = withContext(Dispatchers.IO) { PipLayerRenderer.importPipMedia(context, uri) }
            if (imported == null) {
                statusText = "Could not replace media"
            } else {
                val res = MultiTrackTimelineManager.replaceClipMedia(
                    tracks = state.multiTracks,
                    clipId = targetId,
                    newMediaUri = imported.localPathOrUri,
                    newMediaType = if (imported.isPhoto) MediaType.IMAGE else MediaType.VIDEO,
                    newLabel = imported.label,
                    newSourceDurationMs = imported.durationMs,
                    newWidth = imported.width,
                    newHeight = imported.height
                )
                applyTracks(res.tracks, res.message, targetId)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF121218))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Bar: Title + Live Status + Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Multi-Track & Keyframe Studio",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = statusText ?: if (selectedClip != null) {
                        "Selected: ${selectedClip.label} · ${String.format(Locale.US, "%.2fs", currentMs / 1000f)}"
                    } else {
                        "Add unlimited tracks & animate any property"
                    },
                    color = StudioCyan,
                    fontSize = 10.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioCyan)
                    .clickable {
                        onMaskEditActiveChanged(false)
                        onDone()
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text("Done", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 1. Unlimited Multi-Track Timeline View
        MultiTrackTimelineView(
            tracks = tracks,
            totalDurationMs = totalDurationMs,
            currentTimeMsState = currentTimeMsState,
            selectedClipId = selectedClipId,
            onSelectClip = onSelectClip,
            onSeekMs = onSeekMs,
            onPausePlayback = onPausePlayback,
            onToggleTrackVisible = { tid ->
                val cur = tracks.firstOrNull { it.trackId == tid } ?: return@MultiTrackTimelineView
                applyTracks(MultiTrackTimelineManager.updateTrackFlags(tracks, tid, isVisible = !cur.isVisible))
            },
            onToggleTrackMute = { tid ->
                val cur = tracks.firstOrNull { it.trackId == tid } ?: return@MultiTrackTimelineView
                applyTracks(MultiTrackTimelineManager.updateTrackFlags(tracks, tid, isMuted = !cur.isMuted))
            },
            onToggleTrackLock = { tid ->
                val cur = tracks.firstOrNull { it.trackId == tid } ?: return@MultiTrackTimelineView
                applyTracks(MultiTrackTimelineManager.updateTrackFlags(tracks, tid, isLocked = !cur.isLocked))
            },
            onMoveClipMs = { cid, newStart ->
                val res = MultiTrackTimelineManager.moveClip(tracks, cid, newStart)
                applyTracks(res.tracks, res.message.ifBlank { null }, cid)
            },
            onAddNewTrackClick = { addTrackPicker.launch(arrayOf("image/*", "video/*")) }
        )

        // 2. Keyframe Action Bar & Selected Clip Sub-Controls
        if (selectedClip != null) {
            KeyframeActionBarRow(
                clip = selectedClip,
                currentMs = currentMs,
                activeProperty = activeProperty,
                isGraphOpen = activeSubPanel == LayerSubPanel.GRAPH,
                hasCopiedKeyframes = copiedChannels != null,
                onToggleKeyframe = {
                    val res = MultiTrackTimelineManager.toggleKeyframeAt(
                        tracks, selectedClip.clipId, activeProperty, currentMs
                    )
                    applyTracks(res.tracks, res.message, selectedClip.clipId)
                },
                onPrevKeyframe = {
                    KeyframeEvaluator.findPreviousKeyframeGlobalMs(selectedClip, currentMs)?.let { t ->
                        onPausePlayback(); onSeekMs(t)
                    }
                },
                onNextKeyframe = {
                    KeyframeEvaluator.findNextKeyframeGlobalMs(selectedClip, currentMs)?.let { t ->
                        onPausePlayback(); onSeekMs(t)
                    }
                },
                onOpenGraph = {
                    activeSubPanel = if (activeSubPanel == LayerSubPanel.GRAPH) LayerSubPanel.KEYFRAMES else LayerSubPanel.GRAPH
                },
                onCopyKeyframes = {
                    if (selectedClip.keyframeChannels.isNotEmpty()) {
                        copiedChannels = selectedClip.durationMs to selectedClip.keyframeChannels
                        statusText = "Copied ${selectedClip.keyframeChannels.size} channel(s)"
                    }
                },
                onPasteKeyframes = {
                    val copied = copiedChannels ?: return@KeyframeActionBarRow
                    val res = MultiTrackTimelineManager.pasteKeyframeChannels(
                        tracks, selectedClip.clipId, copied.second, copied.first, scaleToTargetDuration = true
                    )
                    applyTracks(res.tracks, res.message, selectedClip.clipId)
                }
            )

            // Active Inspector Sub-Panel
            when (activeSubPanel) {
                LayerSubPanel.GRAPH -> {
                    val seg = KeyframeEvaluator.findActiveSegmentAt(selectedClip, currentMs, activeProperty)
                    if (seg != null) {
                        CurveGraphEditorSheet(
                            currentCurve = seg.startKeyframe.easingOut,
                            propertyLabel = seg.property.label,
                            normalizedPlayheadT = seg.normalizedT,
                            onSelectCurve = { curve ->
                                val res = MultiTrackTimelineManager.setKeyframeEasing(
                                    tracks, selectedClip.clipId, seg.property, seg.startKeyframe.id, curve
                                )
                                applyTracks(res.tracks, res.message, selectedClip.clipId)
                            },
                            onClose = { activeSubPanel = LayerSubPanel.KEYFRAMES }
                        )
                    } else {
                        Text(
                            text = "Position playhead between 2 keyframes to edit curve graph.",
                            color = StudioAmber,
                            fontSize = 11.sp
                        )
                    }
                }
                LayerSubPanel.KEYFRAMES -> LayerPropertyAutoKeyRow(
                    clip = selectedClip,
                    currentMs = currentMs,
                    activeProperty = activeProperty,
                    onSelectProperty = { activeProperty = it },
                    onValueChange = { prop, v ->
                        val res = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                            tracks, selectedClip.clipId, prop, currentMs, v
                        )
                        applyTracks(res.tracks, selectId = selectedClip.clipId)
                    }
                )
                LayerSubPanel.BLEND -> LayerBlendPickerRow(
                    currentBlend = selectedClip.blendMode,
                    onSelect = { bm ->
                        val res = MultiTrackTimelineManager.updateClipBlendMode(tracks, selectedClip.clipId, bm)
                        applyTracks(res.tracks, res.message, selectedClip.clipId)
                    }
                )
                LayerSubPanel.MASK -> LayerMaskControlsPanel(
                    clip = selectedClip,
                    currentMs = currentMs,
                    onUpdateMask = { transform ->
                        val res = MultiTrackTimelineManager.updateClipMask(tracks, selectedClip.clipId, transform)
                        applyTracks(res.tracks, selectId = selectedClip.clipId)
                    },
                    onAutoKeyProp = { prop, v ->
                        val res = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                            tracks, selectedClip.clipId, prop, currentMs, v
                        )
                        applyTracks(res.tracks, selectId = selectedClip.clipId)
                    }
                )
                LayerSubPanel.EFFECTS -> LayerEffectsControlsPanel(
                    clip = selectedClip,
                    currentMs = currentMs,
                    onAutoKeyProp = { prop, v ->
                        val res = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                            tracks, selectedClip.clipId, prop, currentMs, v
                        )
                        applyTracks(res.tracks, selectId = selectedClip.clipId)
                    }
                )
                LayerSubPanel.NONE -> Unit
            }

            // 3. Pro Clip Context Action Ribbon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ContextActionPill("Keyframes", active = activeSubPanel == LayerSubPanel.KEYFRAMES) {
                    activeSubPanel = LayerSubPanel.KEYFRAMES
                }
                ContextActionPill("Split") {
                    val res = MultiTrackTimelineManager.splitClipAt(tracks, selectedClip.clipId, currentMs)
                    applyTracks(res.tracks, res.message, res.affectedClipId ?: selectedClip.clipId)
                }
                ContextActionPill(if (stagger150Enabled) "Duplicate +150ms" else "Duplicate Below") {
                    val res = MultiTrackTimelineManager.duplicateClipToTrackBelow(
                        tracks, selectedClip.clipId, staggerOffsetMs = if (stagger150Enabled) 150L else 0L
                    )
                    applyTracks(res.tracks, res.message, res.affectedClipId ?: selectedClip.clipId)
                }
                ContextActionPill(
                    label = if (stagger150Enabled) "Stagger: ON" else "Stagger: OFF",
                    active = stagger150Enabled
                ) { stagger150Enabled = !stagger150Enabled }
                ContextActionPill("Replace Media") {
                    replaceMediaPicker.launch(arrayOf("image/*", "video/*"))
                }
                ContextActionPill("Blend: ${selectedClip.blendMode.label}", active = activeSubPanel == LayerSubPanel.BLEND) {
                    activeSubPanel = LayerSubPanel.BLEND
                }
                ContextActionPill(
                    label = if (selectedClip.maskConfig.space == MaskSpace.WORLD) "Mask (World)" else "Mask",
                    active = activeSubPanel == LayerSubPanel.MASK
                ) { activeSubPanel = LayerSubPanel.MASK }
                ContextActionPill("Layer FX", active = activeSubPanel == LayerSubPanel.EFFECTS) {
                    activeSubPanel = LayerSubPanel.EFFECTS
                }
                ContextActionPill("Delete", danger = true) {
                    val res = MultiTrackTimelineManager.deleteClip(tracks, selectedClip.clipId)
                    applyTracks(res.tracks, res.message, null)
                }
            }
        }
    }
}

@Composable
private fun KeyframeActionBarRow(
    clip: TimelineClip,
    currentMs: Long,
    activeProperty: AnimatableProperty,
    isGraphOpen: Boolean,
    hasCopiedKeyframes: Boolean,
    onToggleKeyframe: () -> Unit,
    onPrevKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onOpenGraph: () -> Unit,
    onCopyKeyframes: () -> Unit,
    onPasteKeyframes: () -> Unit
) {
    val localMs = (currentMs - clip.timelineStartMs).coerceIn(0L, clip.durationMs)
    val hasKfHere = clip.keyframeChannels[activeProperty]?.keyframes?.any { abs(it.timeOffsetMs - localMs) <= 25L } == true
    val hasPrev = KeyframeEvaluator.findPreviousKeyframeGlobalMs(clip, currentMs) != null
    val hasNext = KeyframeEvaluator.findNextKeyframeGlobalMs(clip, currentMs) != null
    val betweenTwoKfs = KeyframeEvaluator.findActiveSegmentAt(clip, currentMs, activeProperty) != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContextActionPill(
            label = if (hasKfHere) "-◆ ${activeProperty.label}" else "+◇ ${activeProperty.label}",
            active = hasKfHere,
            onClick = onToggleKeyframe
        )
        ContextActionPill("<◆", enabled = hasPrev, onClick = onPrevKeyframe)
        ContextActionPill("◆>", enabled = hasNext, onClick = onNextKeyframe)
        ContextActionPill(
            label = "Graph",
            active = isGraphOpen || betweenTwoKfs,
            enabled = betweenTwoKfs || isGraphOpen,
            onClick = onOpenGraph
        )
        ContextActionPill("Copy KF", enabled = clip.hasAnyKeyframes(), onClick = onCopyKeyframes)
        if (hasCopiedKeyframes) {
            ContextActionPill("Paste KF", active = true, onClick = onPasteKeyframes)
        }
    }
}

@Composable
private fun LayerPropertyAutoKeyRow(
    clip: TimelineClip,
    currentMs: Long,
    activeProperty: AnimatableProperty,
    onSelectProperty: (AnimatableProperty) -> Unit,
    onValueChange: (AnimatableProperty, Float) -> Unit
) {
    val localMs = (currentMs - clip.timelineStartMs).coerceIn(0L, clip.durationMs)
    val curVal = KeyframeEvaluator.evaluateProperty(clip, activeProperty, localMs)
    val isAutoKeyActive = clip.keyframeChannels[activeProperty]?.keyframes?.isNotEmpty() == true

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CORE_ANIM_PROPERTIES.forEach { prop ->
                val keyed = clip.keyframeChannels[prop]?.keyframes?.isNotEmpty() == true
                ContextActionPill(
                    label = if (keyed) "◆ ${prop.label}" else prop.label,
                    active = prop == activeProperty,
                    onClick = { onSelectProperty(prop) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%s: %.2f%s", activeProperty.label, curVal, if (isAutoKeyActive) " [AUTO]" else ""),
                color = if (isAutoKeyActive) StudioAmber else Color(0xFFD0D0DC),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = curVal.coerceIn(activeProperty.minValue, activeProperty.maxValue),
                onValueChange = { onValueChange(activeProperty, it) },
                valueRange = activeProperty.minValue..activeProperty.maxValue,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
            )
        }
    }
}

@Composable
private fun LayerBlendPickerRow(
    currentBlend: LayerBlendMode,
    onSelect: (LayerBlendMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LayerBlendMode.entries.forEach { bm ->
            ContextActionPill(bm.label, active = currentBlend == bm) { onSelect(bm) }
        }
    }
}

@Composable
private fun LayerMaskControlsPanel(
    clip: TimelineClip,
    currentMs: Long,
    onUpdateMask: ((com.neurasamu.build.neura_dub.model.MaskConfig) -> com.neurasamu.build.neura_dub.model.MaskConfig) -> Unit,
    onAutoKeyProp: (AnimatableProperty, Float) -> Unit
) {
    val mask = clip.maskConfig
    val ev = KeyframeEvaluator.evaluateClipAt(clip, currentMs)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Smart Jugad: Local vs World (Screen-Locked) Mask Toggle
            ContextActionPill(
                label = if (mask.space == MaskSpace.WORLD) "Screen-Locked (WORLD)" else "Clip-Locked (LOCAL)",
                active = mask.space == MaskSpace.WORLD
            ) {
                val nextSpace = if (mask.space == MaskSpace.WORLD) MaskSpace.LOCAL else MaskSpace.WORLD
                onUpdateMask { it.copy(space = nextSpace) }
            }
            ContextActionPill(
                label = if (mask.inverted) "Invert: ON" else "Invert: OFF",
                active = mask.inverted
            ) { onUpdateMask { it.copy(inverted = !it.inverted) } }
            MaskShapeType.entries.forEach { sh ->
                ContextActionPill(sh.label, active = mask.shape == sh) {
                    onUpdateMask { it.copy(shape = sh) }
                }
            }
        }
        if (mask.shape != MaskShapeType.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Rot ${ev.maskRotationDeg.toInt()}°", color = Color(0xFFC8C8D4), fontSize = 10.sp)
                Slider(
                    value = ev.maskRotationDeg.coerceIn(-180f, 180f),
                    onValueChange = { onAutoKeyProp(AnimatableProperty.MASK_ROTATION, it) },
                    valueRange = -180f..180f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber)
                )
                Text("Feather ${(ev.maskFeather * 100).toInt()}%", color = Color(0xFFC8C8D4), fontSize = 10.sp)
                Slider(
                    value = ev.maskFeather.coerceIn(0f, 1f),
                    onValueChange = { onAutoKeyProp(AnimatableProperty.MASK_FEATHER, it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
            }
        }
    }
}

@Composable
private fun LayerEffectsControlsPanel(
    clip: TimelineClip,
    currentMs: Long,
    onAutoKeyProp: (AnimatableProperty, Float) -> Unit
) {
    val ev = KeyframeEvaluator.evaluateClipAt(clip, currentMs)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Layer Blur ${ev.blurRadius.toInt()}", color = Color.White, fontSize = 10.5.sp)
            Slider(
                value = ev.blurRadius.coerceIn(0f, 100f),
                onValueChange = { onAutoKeyProp(AnimatableProperty.BLUR_RADIUS, it) },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
            )
            Text("Glow ${ev.glowIntensity.toInt()}", color = Color.White, fontSize = 10.5.sp)
            Slider(
                value = ev.glowIntensity.coerceIn(0f, 100f),
                onValueChange = { onAutoKeyProp(AnimatableProperty.GLOW_INTENSITY, it) },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber)
            )
        }
    }
}

@Composable
private fun ContextActionPill(
    label: String,
    active: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> Color(0xFF181820)
        danger -> StudioRose.copy(alpha = 0.16f)
        active -> StudioCyan.copy(alpha = 0.22f)
        else -> Color(0xFF1E1E28)
    }
    val border = when {
        !enabled -> Color(0xFF24242F)
        danger -> StudioRose.copy(alpha = 0.7f)
        active -> StudioCyan
        else -> Color(0xFF323242)
    }
    val fg = when {
        !enabled -> Color(0xFF5D5D6E)
        danger -> StudioRose
        active -> StudioCyan
        else -> Color(0xFFE0E0EC)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = if (active || danger) FontWeight.Bold else FontWeight.Medium
        )
    }
}
