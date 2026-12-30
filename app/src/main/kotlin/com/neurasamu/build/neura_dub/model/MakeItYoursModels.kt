package com.neurasamu.build.neura_dub.model

import com.neurasamu.build.neura_dub.audio.ClipFxState
import kotlinx.serialization.Serializable

@Serializable
data class TemplateMediaSlot(
    val slotNumber: Int,
    val preferredKind: String = "video", // "video" | "photo" | "any"
    val minDurationMs: Long = 1_000L,
    val usageCount: Int = 1,
    val usedCutIndices: List<Int> = emptyList(),
    val label: String = ""
)

@Serializable
data class TemplateCutBlueprint(
    val cutIndex: Int,
    val sourceSlotNumber: Int,
    val preferredKind: String = "video",
    val targetDurationMs: Long = 2_000L,
    val sourceOffsetMs: Long = 0L,
    val speed: Float = 1.0f,
    val keepPitch: Boolean = true,
    val smoothSlowMo: Boolean = false,
    val isReversed: Boolean = false,
    val volume: Float = 0f,
    val isMuted: Boolean = true,
    val canvasZoom: Float = 1.0f,
    val canvasPanX: Float = 0f,
    val canvasPanY: Float = 0f,
    val canvasRotationDeg: Float = 0f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val canvasFitMode: String = "fill",
    val transitionOutType: String = "none",
    val transitionOutDurationMs: Long = 400L,
    val transitionOutCustomJson: String = "",
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorHex: Long = 0xFF00FF00,
    val chromaKeyStrength: Float = 0.36f,
    val chromaKeyFeather: Float = 0.22f,
    val chromaKeyShadow: Float = 0.35f,
    val chromaKeySpill: Float = 0.55f,
    val fx: ClipFxState = ClipFxState()
)

@Serializable
data class TemplateClipAnchor(
    val layerType: String, // "visual_fx" | "overlay" | "adjustment" | "mask" | "subject_fx" | "cutout" | "combo" | "camera_kf" | "transition" | "text"
    val layerId: String,
    val anchorCutIndex: Int,
    val offsetRatio: Float = 0f,
    val durationRatio: Float = 1f
)

@Serializable
data class TemplateTextBlueprint(
    val clip: TextClipItem,
    val editableInTemplate: Boolean = true,
    val slotHint: String = "Text",
    val anchorCutIndex: Int = 0,
    val offsetRatio: Float = 0f,
    val durationRatio: Float = 1f
)

@Serializable
data class TemplatePipBlueprint(
    val clip: PipClipItem,
    val sourceSlotNumber: Int = 0, // >0 means bind to user picked clip #N; 0 means decorative storage asset
    val assetStorageUri: String = "",
    val needsCutout: Boolean = false,
    val anchorCutIndex: Int = 0,
    val offsetRatio: Float = 0f
)

@Serializable
data class TemplateAudioBlueprint(
    val title: String = "Template Audio",
    val storageUri: String = "",
    val fallbackUri: String = "",
    val startMs: Long = 0L,
    val durationMs: Long = 10_000L,
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    val volume: Float = 1.0f,
    val speed: Float = 1.0f,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
    val beatTimestampsMs: List<Long> = emptyList()
)

@Serializable
data class MakeItYoursTemplate(
    val version: Int = 1,
    val id: String,
    val title: String,
    val createdAtMs: Long = 0L,
    val aspectRatio: String = "9:16",
    val canvasPresetId: String = "9_16",
    val canvasBgMode: String = "black",
    val canvasBgColorHex: Long = 0xFF000000,
    val canvasBgGradientEndHex: Long = 0xFF000000,
    val canvasFitMode: String = "fill",
    val totalDurationMs: Long = 3_000L,
    val requiredSlots: List<TemplateMediaSlot> = emptyList(),
    val timelineBlueprint: List<TemplateCutBlueprint> = emptyList(),
    val effectsPlan: CompiledEffectsPlan? = null,
    val anchoredLayers: List<TemplateClipAnchor> = emptyList(),
    val textSlots: List<TemplateTextBlueprint> = emptyList(),
    val pipSlots: List<TemplatePipBlueprint> = emptyList(),
    val audioBlueprint: TemplateAudioBlueprint? = null
)

@Serializable
data class MakeItYoursTemplateStore(
    val version: Int = 1,
    val templates: List<MakeItYoursTemplate> = emptyList()
)

data class TemplatePickedClip(
    val uriString: String,
    val label: String,
    val isPhoto: Boolean,
    val durationMs: Long,
    val width: Int = 1080,
    val height: Int = 1920
)

data class TemplateAudioOverride(
    val uriString: String,
    val title: String,
    val durationMs: Long,
    val beatResnap: Boolean = true,
    val detectedBeatsMs: List<Long> = emptyList()
)

data class MakeItYoursInstantiationResult(
    val project: StudioProject,
    val warnings: List<String> = emptyList(),
    val pendingCutoutPipIds: List<String> = emptyList(),
    val beatResnappedCuts: Int = 0
)
