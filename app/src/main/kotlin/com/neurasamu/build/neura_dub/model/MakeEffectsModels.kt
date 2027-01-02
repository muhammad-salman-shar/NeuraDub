package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedEffectsPreset(
    val id: String,
    val name: String,
    val jsonCode: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class EffectsCutAction(
    val timestampMs: Long = 0L,
    val deleteAfterMs: Long = 0L
)

@Serializable
data class EffectsSpeedRampPoint(
    val timeMs: Long = 0L,
    val speed: Float = 1.0f,
    val easing: String = "ease_in_out",
    val cubicBezier: List<Float> = emptyList()
)

@Serializable
data class EffectsFreezeFrame(
    val timestampMs: Long = 0L,
    val holdMs: Long = 600L
)

@Serializable
data class EffectsCameraKeyframe(
    val id: String = "",
    val timeMs: Long = 0L,
    val scale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDeg: Float = 0f,
    val tiltDeg: Float = 0f,
    val rotateYDeg: Float = 0f,
    val perspectiveFov: Float = 45f,
    val easing: String = "ease_in_out",
    val cubicBezier: List<Float> = emptyList()
)

@Serializable
data class CompoundAnimSubStep(
    val type: String = "zoom_burst",
    val phase: String = "combo",
    val intensity: Float = 65f,
    val offsetMs: Long = 0L,
    val durationMs: Long = 0L
)

@Serializable
data class CompoundVisualSubLayer(
    val type: String = "bloom",
    val intensity: Float = 50f,
    val speed: Float = 1.0f,
    val colorHex: Long = 0xFFFFFFFF,
    val angleDeg: Float = 0f,
    val xAmp: Float = 1.0f,
    val yAmp: Float = 1.0f,
    val sliceSize: Float = 1.0f,
    val rgbOffset: Float = 1.0f,
    val offsetMs: Long = 0L,
    val durationMs: Long = 0L
)

@Serializable
data class EffectsComboAnim(
    val id: String = "",
    val type: String = "zoom_burst",
    val phase: String = "combo",
    val startMs: Long = 0L,
    val durationMs: Long = 500L,
    val hasExplicitStartMs: Boolean = false,
    val hasExplicitDurationMs: Boolean = false,
    val intensity: Float = 0.65f,
    val clipIndex: Int = -1,
    val laneIndex: Int = 0,
    val displayName: String = "",
    val compoundSteps: List<CompoundAnimSubStep> = emptyList(),
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
)

@Serializable
data class EffectsVisualItem(
    val id: String = "",
    val type: String = "shake",
    val startMs: Long = 0L,
    val durationMs: Long = 500L,
    val intensity: Float = 50f,
    val speed: Float = 1.0f,
    val colorHex: Long = 0xFFFFFFFF,
    val syncToBeats: Boolean = false,
    val angleDeg: Float = 0f,
    val xAmp: Float = 1.0f,
    val yAmp: Float = 1.0f,
    val sliceSize: Float = 1.0f,
    val rgbOffset: Float = 1.0f,
    val clipIndex: Int = -1,
    val laneIndex: Int = 0,
    val displayName: String = "",
    val scope: String = "scene", // "scene" (full frame) | "subject" (offline character mask)
    val subjectMaskPath: String? = null,
    // Next-Gen Parametric Body / Subject FX controls (100% AI JSON controllable!)
    val secondaryColorHex: Long = 0L,
    val thickness: Float = 1.0f,
    val turbulence: Float = 1.0f,
    val cloneCount: Int = 2,
    val spread: Float = 1.0f,
    val glowRadius: Float = 1.0f,
    val placement: String = "outer",
    val compoundLayers: List<CompoundVisualSubLayer> = emptyList(),
    val compoundOverlays: List<EffectsOverlayLayer> = emptyList(),
    val compoundSubjectFx: List<EffectsSubjectFxLayer> = emptyList(),
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
)

@Serializable
data class EffectsTransitionItem(
    val id: String = "",
    val type: String = "cross_dissolve",
    val atMs: Long = 0L,
    val durationMs: Long = 350L,
    val intensity: Float = 0.8f,
    val clipIndex: Int = -1,
    val customJson: String = ""
)

@Serializable
data class EffectsColorGradeSpec(
    val enabled: Boolean = false,
    val reset: Boolean = false,
    val hasPreset: Boolean = false,
    val presetId: String = "original",
    val hasPresetIntensity: Boolean = false,
    val presetIntensity: Float = 1.0f,
    val hasExposure: Boolean = false,
    val exposure: Float = 0f,
    val hasBrightness: Boolean = false,
    val brightness: Float = 0f,
    val hasContrast: Boolean = false,
    val contrast: Float = 0f,
    val hasHighlights: Boolean = false,
    val highlights: Float = 0f,
    val hasShadows: Boolean = false,
    val shadows: Float = 0f,
    val hasSaturation: Boolean = false,
    val saturation: Float = 0f,
    val hasVibrance: Boolean = false,
    val vibrance: Float = 0f,
    val hasTemperature: Boolean = false,
    val temperature: Float = 0f,
    val hasTint: Boolean = false,
    val tint: Float = 0f,
    val hasSharpen: Boolean = false,
    val sharpen: Float = 0f,
    val hasClarity: Boolean = false,
    val clarity: Float = 0f,
    val hasVignette: Boolean = false,
    val vignette: Float = 0f,
    val fade: Float = 0f,
    val grain: Float = 0f,
    val hslHueShift: Float = 0f,
    val hslSatShift: Float = 0f,
    val hslLumShift: Float = 0f,
    val hasHslHue: Boolean = false,
    val hslHue: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hasHslSat: Boolean = false,
    val hslSat: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hasHslLum: Boolean = false,
    val hslLum: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hasCurveMaster: Boolean = false,
    val curveMaster: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val hasCurveRed: Boolean = false,
    val curveRed: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val hasCurveGreen: Boolean = false,
    val curveGreen: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val hasCurveBlue: Boolean = false,
    val curveBlue: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val hasLut: Boolean = false,
    val clearLut: Boolean = false,
    val lutPath: String? = null,
    val lutName: String = "",
    val hasLutStrength: Boolean = false,
    val lutStrength: Float = 1.0f
)

@Serializable
data class EffectsBeatSyncSpec(
    val enabled: Boolean = false,
    val threshold: Float = 0.62f,
    val minGapMs: Long = 320L,
    val autoCut: Boolean = false,
    val zoomPunch: Float = 0f,
    val shakeIntensity: Float = 0f,
    val flashIntensity: Float = 0f,
    val rgbSplitIntensity: Float = 0f,
    val invertFlashIntensity: Float = 0f,
    val ghostEchoIntensity: Float = 0f
)

@Serializable
data class EffectsSubjectFxSpec(
    val enabled: Boolean = false,
    val bgBlur: Float = 0f,
    val darkSpotlight: Float = 0f,
    val neonOutline: Float = 0f,
    val neonColorHex: Long = 0xFF00E5FF,
    val subjectGlow: Float = 0f
)

@Serializable
data class EffectsCollageCardItem(
    val id: String = "card_0",
    val startMs: Long = 0L,
    val durationMs: Long = 2500L,
    val frameMs: Long = 0L,
    val clipIndex: Int = 0,
    val syncToBeatIndex: Int = -1,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val widthFrac: Float = 0.52f,
    val heightFrac: Float = 0.34f,
    val rotationDeg: Float = 0f,
    val cornerRadiusDp: Float = 10f,
    val animIn: String = "blur_in",
    val animOut: String = "fade",
    val borderColorHex: Long = 0x44FFFFFF,
    val shadowEnabled: Boolean = true,
    val cachedImagePath: String? = null
)

@Serializable
data class EffectsCutoutRevealItem(
    val id: String = "cutout_0",
    val startMs: Long = 0L,
    val durationMs: Long = 2200L,
    val frameMs: Long = 0L,
    val clipIndex: Int = 0,
    val silhouetteDurationMs: Long = 850L,
    val silhouetteColorHex: Long = 0xFF08080A,
    val revealStyle: String = "stretch_blur",
    val startScale: Float = 0.92f,
    val endScale: Float = 1.28f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0.04f,
    val hasEndOffset: Boolean = false,
    val endOffsetX: Float = 0f,
    val endOffsetY: Float = 0.04f,
    val startRotationDeg: Float = 0f,
    val endRotationDeg: Float = 0f,
    val startOpacity: Float = 1f,
    val endOpacity: Float = 1f,
    val easing: String = "ease_in_out",
    val cubicBezier: List<Float> = emptyList(),
    val dropShadowAlpha: Float = 0f,
    val dropShadowOffsetY: Float = 0.02f,
    val motionBlurStrength: Float = 0f,
    val bgBlur: Float = 0.45f,
    val glowColorHex: Long = 0x00FFFFFF,
    val cachedCutoutPath: String? = null
)

@Serializable
data class EffectsMotionGraphicItem(
    val type: String = "dashed_ring",
    val startMs: Long = 0L,
    val durationMs: Long = 700L,
    val syncToBeats: Boolean = false,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizeFrac: Float = 0.42f,
    val intensity: Float = 0.85f,
    val colorHex: Long = 0xFFFFFFFF
)

@Serializable
data class EffectsKineticTextSpec(
    val id: String = "",
    val text: String = "",
    val startMs: Long = 0L,
    val durationMs: Long = 2000L,
    val syncToBeatIndex: Int = -1,
    val posX: Float = 0.5f,
    val posY: Float = 0.78f,
    val fontId: String = "bold",
    val fontSizeSp: Float = 26f,
    val textColorHex: Long = 0xFFFFFFFF,
    val borderColorHex: Long = 0xFF000000,
    val borderWidthDp: Float = 2.8f,
    val labelBgColorHex: Long = 0x00000000,
    val shadowEnabled: Boolean = true,
    val alignment: Int = 1,
    val maxWidthRatio: Float = 0.88f,
    val animIn: String = "pop",
    val animOut: String = "fade",
    val zOrder: String = "front",
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1.0f,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isAllCaps: Boolean = false,
    val letterSpacing: Float = 0f,
    val lineHeightMult: Float = 1.15f,
    val shadowColorHex: Long = 0xB3000000,
    val shadowRadius: Float = 4f,
    val shadowOffsetX: Float = 0.35f,
    val shadowOffsetY: Float = 0.45f,
    val labelCornerDp: Float = 8f,
    val gradientEnabled: Boolean = false,
    val gradientStartHex: Long = 0xFFFFD54F,
    val gradientMidHex: Long = 0x00000000,
    val gradientEndHex: Long = 0xFFFF4081,
    val gradientAngleDeg: Float = 90f,
    val glowEnabled: Boolean = false,
    val glowColorHex: Long = 0xFF00E5FF,
    val glowRadius: Float = 10f,
    val skewX: Float = 0f,
    val customStyleName: String = "",
    val animInDurationMs: Long = 400L,
    val animOutDurationMs: Long = 400L,
    val customAnimInJson: String = "",
    val customAnimOutJson: String = "",
    val customAnimName: String = "",
    val wrapEnabled: Boolean = false,
    val rotateXDeg: Float = 0f,
    val rotateYDeg: Float = 0f,
    val cameraPerspective: Float = 12f,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
)

@Serializable
data class EffectsStickySpec(
    val id: String = "",
    val kind: String = "vector",
    val label: String = "Sticker",
    val emoji: String = "🔥",
    val vectorPresetId: String = "sparkle_burst",
    val customVectorJson: String = "",
    val filePath: String = "",
    val startMs: Long = 0L,
    val durationMs: Long = 3_000L,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val rotateXDeg: Float = 0f,
    val rotateYDeg: Float = 0f,
    val cameraPerspective: Float = 12f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val opacity: Float = 1.0f,
    val accentColorHex: Long = 0xFF00E5FFL,
    val secondaryColorHex: Long = 0xFFFFD54FL,
    val animIn: String = "pop",
    val animOut: String = "fade",
    val loopAnim: String = "pulse",
    val animSpeed: Float = 1.0f,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
)

@Serializable
data class EffectsPipKeyframeSpec(
    val pipIndex: Int = 0,
    val pipId: String = "",
    val blendMode: String = "",
    val blurRadius: Float? = null,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap(),
    val hasCameraPanX: Boolean = false,
    val cameraPanX: Float = 0f,
    val hasCameraPanY: Boolean = false,
    val cameraPanY: Float = 0f,
    val hasCameraZoom: Boolean = false,
    val cameraZoom: Float = 1.0f,
    val hasCameraRotation: Boolean = false,
    val cameraRotationDeg: Float = 0f,
    val resetCamera: Boolean = false,
    val clearCameraKeyframes: Boolean = false,
    val cameraKeyframes: List<EffectsCameraKeyframe> = emptyList(),
    val hasCrop: Boolean = false,
    val hasCropExplicitBounds: Boolean = false,
    val resetCrop: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val cropAspectPreset: String = "free",
    val hasRotation: Boolean = false,
    val rotationDeg: Float = 0f,
    val rotate90Steps: Int = 0,
    val hasFlipHorizontal: Boolean = false,
    val flipHorizontal: Boolean = false,
    val toggleFlipHorizontal: Boolean = false,
    val animationIn: String = "",
    val animationOut: String = "",
    val clearComboAnimations: Boolean = false,
    val comboAnimations: List<EffectsComboAnim> = emptyList(),
    val clearVisualEffects: Boolean = false,
    val visualEffects: List<EffectsVisualItem> = emptyList(),
    val clearOverlayLayers: Boolean = false,
    val overlayLayers: List<EffectsOverlayLayer> = emptyList(),
    // Tool #6 MASK (PiP)
    val hasMaskShape: Boolean = false,
    val maskShape: String = "none",
    val hasMaskFeather: Boolean = false,
    val maskFeather: Float = 0.05f,
    val hasMaskPosX: Boolean = false,
    val maskPosX: Float = 0.5f,
    val hasMaskPosY: Boolean = false,
    val maskPosY: Float = 0.5f,
    val hasMaskRotation: Boolean = false,
    val maskRotationDeg: Float = 0f,
    val hasMaskSpace: Boolean = false,
    val maskSpace: String = "local",
    val resetMask: Boolean = false,
    val clearMaskLayers: Boolean = false,
    val maskLayers: List<EffectsMaskLayer> = emptyList(),
    // Tool #7 CUTOUT & CHROMA KEY (PiP)
    val hasChromaEnabled: Boolean = false,
    val chromaEnabled: Boolean = false,
    val hasChromaColor: Boolean = false,
    val chromaColorHex: Long = 0xFF00FF00L,
    val hasChromaStrength: Boolean = false,
    val chromaStrength: Float = 0.36f,
    val hasChromaFeather: Boolean = false,
    val chromaFeather: Float = 0.22f,
    val hasChromaShadow: Boolean = false,
    val chromaShadow: Float = 0.35f,
    val hasChromaSpill: Boolean = false,
    val chromaSpill: Float = 0.55f,
    val resetChromaKey: Boolean = false,
    val clearCutout: Boolean = false,
    val enableCutout: Boolean = false,
    val cutoutMode: String = "person", // "person" | "background"
    val hasCutoutPath: Boolean = false,
    val cutoutPath: String? = null,
    // Tool #8 ADD BG (PiP)
    val hasBgColor: Boolean = false,
    val backgroundColorHex: Long = 0x00000000L,
    val clearBackground: Boolean = false,
    // Tool #9 FILTER & ADJUSTMENT LAYERS (PiP)
    val hasFilterPreset: Boolean = false,
    val filterPresetId: String = "original",
    val clearAdjustmentLayers: Boolean = false,
    val adjustmentLayers: List<EffectsAdjustmentLayer> = emptyList(),
    // Tool #10+ FULL PIP INTERNAL CONTROLS (Edit, Duration, Speed, Reverse, Volume, Split, Copy, Duplicate, Replace, Delete)
    val hasPosX: Boolean = false,
    val posX: Float = 0.5f,
    val hasPosY: Boolean = false,
    val posY: Float = 0.5f,
    val hasWidthFrac: Boolean = false,
    val widthFrac: Float = 0.44f,
    val hasOpacity: Boolean = false,
    val opacity: Float = 1.0f,
    val hasCornerRadius: Boolean = false,
    val cornerRadius: Float = 0f,
    val hasBorderWidth: Boolean = false,
    val borderWidthDp: Float = 0f,
    val hasBorderColor: Boolean = false,
    val borderColorHex: Long = 0xFFFFFFFFL,
    val hasStartTimeMs: Boolean = false,
    val startTimeMs: Long = 0L,
    val hasDurationMs: Boolean = false,
    val durationMs: Long = 3000L,
    val hasTrimStartMs: Boolean = false,
    val trimStartMs: Long = 0L,
    val hasLaneIndex: Boolean = false,
    val laneIndex: Int = 0,
    val hasSpeed: Boolean = false,
    val speed: Float = 1.0f,
    val clearSpeedRamps: Boolean = false,
    val speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
    val hasVolume: Boolean = false,
    val volume: Float = 1.0f,
    val hasIsReversed: Boolean = false,
    val isReversed: Boolean = false,
    val toggleReverse: Boolean = false,
    val replaceStorageUri: String = "",
    val pipAction: String = "", // "" | "split" | "copy" | "duplicate" | "delete"
    val actionAtMs: Long = -1L
)

@Serializable
data class EffectsAudioFxSpec(
    val enabled: Boolean = false,
    val presetName: String = "",
    val bassBoost: Float = 0f,
    val trebleBoost: Float = 0f,
    val reverb: Float = 0f,
    val slowedReverb: Boolean = false,
    val speed: Float = 1.0f,
    val pitchSemitones: Float = 0f,
    val volume: Float = 1.0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
)

@Serializable
data class EffectsAdjustmentLayer(
    val id: String = "adj_0",
    val startMs: Long = 0L,
    val durationMs: Long = 2_000L,
    val clipIndex: Int = -1,
    val hasExplicitStartMs: Boolean = false,
    val hasExplicitDurationMs: Boolean = false,
    val laneIndex: Int = 0,
    val opacity: Float = 1.0f,
    val selectiveColorMode: String = "none",
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val sharpen: Float = 0f,
    val clarity: Float = 0f,
    val vignette: Float = 0f,
    val fade: Float = 0f,
    val grain: Float = 0f,
    val hueShift: Float = 0f,
    val shadowColorHex: Long = 0x00000000,
    val highlightColorHex: Long = 0x00000000,
    val splitToneStrength: Float = 0f,
    val label: String = "Adjust",
    val filterPresetId: String = "original",
    val filterStrength: Float = 1.0f,
    val hslHue: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hslSat: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hslLum: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val curveMaster: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveRed: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveGreen: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveBlue: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val lutPath: String? = null,
    val lutName: String = "",
    val lutStrength: Float = 1.0f
)

@Serializable
data class EffectsSubjectFxLayer(
    val id: String = "sub_0",
    val startMs: Long = 0L,
    val durationMs: Long = 2_000L,
    val clipIndex: Int = -1,
    val hasExplicitStartMs: Boolean = false,
    val hasExplicitDurationMs: Boolean = false,
    val bgBlur: Float = 0f,
    val darkSpotlight: Float = 0f,
    val neonOutline: Float = 0f,
    val neonColorHex: Long = 0xFF00E5FF,
    val subjectGlow: Float = 0f
)

@Serializable
data class EffectsOverlayLayer(
    val id: String = "ov_0",
    val type: String = "smoke",
    val blendMode: String = "screen",
    val startMs: Long = 0L,
    val durationMs: Long = 2_000L,
    val clipIndex: Int = -1,
    val hasExplicitStartMs: Boolean = false,
    val hasExplicitDurationMs: Boolean = false,
    val opacity: Float = 0.75f,
    val fadeInMs: Long = 180L,
    val fadeOutMs: Long = 220L,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val speed: Float = 1.0f,
    val colorHex: Long = 0xFFFFFFFF,
    val syncToBeats: Boolean = false,
    val widthFrac: Float = 0f,
    val heightFrac: Float = 0f,
    val cornerRadius: Float = 0f
)

@Serializable
data class EffectsSfxItem(
    val id: String = "sfx_0",
    val asset: String = "whoosh",
    val startMs: Long = 0L,
    val durationMs: Long = 650L,
    val volume: Float = 0.85f,
    val pitchSemitones: Float = 0f,
    val syncToBeatIndex: Int = -1
)

@Serializable
data class EffectsMaskLayer(
    val id: String = "mask_0",
    val shape: String = "circle",
    val startMs: Long = 0L,
    val durationMs: Long = 2_000L,
    val clipIndex: Int = -1,
    val hasExplicitStartMs: Boolean = false,
    val hasExplicitDurationMs: Boolean = false,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val width: Float = 0.65f,
    val height: Float = 0.65f,
    val rotationDeg: Float = 0f,
    val feather: Float = 0.18f,
    val cornerRadius: Float = 0.08f,
    val invert: Boolean = false,
    val opacity: Float = 1.0f,
    val bgColorHex: Long = 0xFF000000,
    val maskSpace: String = "local",
    val laneIndex: Int = 0,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
)

@Serializable
data class EffectsAudioAutomation(
    val id: String = "aud_0",
    val type: String = "lowpass_sweep",
    val startMs: Long = 0L,
    val durationMs: Long = 2_000L,
    val startCutoffHz: Float = 420f,
    val endCutoffHz: Float = 18_500f,
    val startVolume: Float = 1.0f,
    val endVolume: Float = 1.0f,
    val easing: String = "ease_in_out",
    val cubicBezier: List<Float> = emptyList()
)

@Serializable
data class EffectsTimelineOp(
    val op: String,
    val clipIndex: Int = 0,
    val toIndex: Int = 0,
    val order: List<Int> = emptyList(),
    val durationMs: Long = 2_000L,
    val startRatio: Float = 0f,
    val endRatio: Float = 1f,
    val atMs: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val speed: Float = 1.0f,
    val transitionType: String = "none",
    val transitionMs: Long = 350L,
    val volume: Float = 1.0f,
    val muted: Boolean = false,
    val hasChromaEnabled: Boolean = false,
    val chromaEnabled: Boolean = true,
    val hasChromaColor: Boolean = false,
    val chromaColorHex: Long = 0xFF00FF00L,
    val hasChromaStrength: Boolean = false,
    val chromaStrength: Float = 0.36f,
    val hasChromaFeather: Boolean = false,
    val chromaFeather: Float = 0.22f,
    val hasChromaShadow: Boolean = false,
    val chromaShadow: Float = 0.35f,
    val hasChromaSpill: Boolean = false,
    val chromaSpill: Float = 0.55f,
    val hasCameraPanX: Boolean = false,
    val cameraPanX: Float = 0f,
    val hasCameraPanY: Boolean = false,
    val cameraPanY: Float = 0f,
    val hasCameraZoom: Boolean = false,
    val cameraZoom: Float = 1.0f,
    val hasCameraRotation: Boolean = false,
    val cameraRotationDeg: Float = 0f,
    val hasCameraFlipX: Boolean = false,
    val cameraFlipX: Boolean = false,
    val hasCameraFlipY: Boolean = false,
    val cameraFlipY: Boolean = false,
    val customTransitionJson: String = "",
    val reframeAspectRatio: String = "",
    val reframeSmooth: Float = 0.65f,
    val trackTargetType: String = "",
    val trackTargetId: String = "",
    val trackSeedX: Float = 0.5f,
    val trackSeedY: Float = 0.5f,
    val storageUri: String = "",
    val pipX: Float = 0.5f,
    val pipY: Float = 0.5f,
    val pipWidth: Float = 0.44f,
    val pipOpacity: Float = 1.0f,
    val pipBlendMode: String = "normal",
    val cropPreset: String = "",
    val hasCropBounds: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val cropRotate90Steps: Int = 0,
    val toggleFlipHorizontal: Boolean = false,
    val pipIndex: Int = -1,
    val pipId: String = "",
    val bgMode: String = "",
    val hasBgColor: Boolean = false,
    val bgColorHex: Long = 0xFF000000L,
    val hasBgGradientEnd: Boolean = false,
    val bgGradientEndHex: Long = 0xFF000000L,
    val hasKeepPitch: Boolean = false,
    val keepPitch: Boolean = true,
    val hasSmoothSlowMo: Boolean = false,
    val smoothSlowMo: Boolean = false,
    val stabilizeLevel: String = "",
    val style: String = ""
)

@Serializable
data class EffectsCanvasOps(
    val enabled: Boolean = false,
    val clipIndex: Int = -1, // -1 = all clips / global, 0..N = specific video clip
    val applyAll: Boolean = false,
    val presetId: String = "",
    val aspectRatio: String = "",
    val bgMode: String = "",
    val bgColorHex: Long = 0xFF000000,
    val hasBgColor: Boolean = false,
    val bgImageUri: String = "",
    val clearBg: Boolean = false,
    val fitMode: String = "",
    val toggleFitFill: Boolean = false,
    val align: String = "", // "start"|"end"|"left"|"right"|"top"|"bottom"|"center"
    val resetFraming: Boolean = false,
    val hasMirrorEdges: Boolean = false,
    val mirrorEdges: Boolean = false,
    val hasRotation: Boolean = false,
    val rotationDeg: Int = 0,
    val hasZoom: Boolean = false,
    val zoom: Float = 1.0f,
    val hasPanX: Boolean = false,
    val panX: Float = 0f,
    val hasPanY: Boolean = false,
    val panY: Float = 0f,
    val hasFlipHorizontal: Boolean = false,
    val flipHorizontal: Boolean = false,
    val hasFlipVertical: Boolean = false,
    val flipVertical: Boolean = false,
    val hasBgGradientEnd: Boolean = false,
    val bgGradientEndHex: Long = 0xFF000000,
    val hasCrop: Boolean = false,
    val hasCropExplicitBounds: Boolean = false,
    val hasCropPreset: Boolean = false,
    val resetCrop: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val cropAspectPreset: String = "free",
    val cropRotate90Steps: Int = 0,
    val toggleFlipHorizontal: Boolean = false,
    val hasWatermarkEnabled: Boolean = false,
    val watermarkEnabled: Boolean = true,
    val hasWatermarkX: Boolean = false,
    val watermarkX: Float = 0.04f,
    val hasWatermarkY: Boolean = false,
    val watermarkY: Float = 0.04f,
    val hasWatermarkScale: Boolean = false,
    val watermarkScale: Float = 1.0f,
    val hasWatermarkOpacity: Boolean = false,
    val watermarkOpacity: Float = 0.88f
)

@Serializable
data class EffectsAudioOp(
    val op: String = "set_audio_volume",
    val trackId: String = "",
    val clipIndex: Int = 0,
    val atMs: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val deltaMs: Long = 0L,
    val startRatio: Float = -1f,
    val endRatio: Float = -1f,
    val volume: Float = 1.0f,
    val muted: Boolean = false,
    val speed: Float = 1.0f,
    val ripple: Boolean = true,
    val storageUri: String = "",
    val laneIndex: Int = -1,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f
)

@Serializable
data class EffectsBakeAndReloadSpec(
    val enabled: Boolean = false,
    val scope: String = "full_timeline",
    val startClipIndex: Int = 0,
    val endClipIndex: Int = -1,
    val resolutionHeight: Int = 1080,
    val fps: Int = 120,
    val clearAppliedFx: Boolean = true,
    val preserveAudioTracks: Boolean = true,
    val saveToGallery: Boolean = false,
    val keepUndoSnapshot: Boolean = true
)

@Serializable
data class BakedPrecompInfo(
    val filePath: String = "",
    val scope: String = "full_timeline",
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Int = 120,
    val durationMs: Long = 0L,
    val sourceClipCount: Int = 0,
    val galleryUri: String? = null,
    val bakedAtMs: Long = 0L
)

@Serializable
data class MakeEffectsSpec(
    val schemaVersion: Int = 4,
    val mode: String = "replace",
    val resetTimeline: Boolean = false,
    val deleteIds: List<String> = emptyList(),
    val name: String = "Custom AI Effect",
    val smoothSlowMo: Boolean = false,
    val hasMotionTile: Boolean = false,
    val motionTile: Boolean = false,
    val motionTileMirror: Boolean = true,
    val hasAutoMotionBlur: Boolean = false,
    val autoMotionBlur: Boolean = false,
    val hasShutterAngle: Boolean = false,
    val shutterAngle: Float = 180f,
    val hasPerspectiveFov: Boolean = false,
    val perspectiveFov: Float = 45f,
    val canvasOps: EffectsCanvasOps = EffectsCanvasOps(),
    val timelineOps: List<EffectsTimelineOp> = emptyList(),
    val audioOps: List<EffectsAudioOp> = emptyList(),
    val cuts: List<EffectsCutAction> = emptyList(),
    val speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
    val freezeFrames: List<EffectsFreezeFrame> = emptyList(),
    val reverse: Boolean = false,
    val cameraKeyframes: List<EffectsCameraKeyframe> = emptyList(),
    val comboAnimations: List<EffectsComboAnim> = emptyList(),
    val visualEffects: List<EffectsVisualItem> = emptyList(),
    val transitions: List<EffectsTransitionItem> = emptyList(),
    val colorGrade: EffectsColorGradeSpec = EffectsColorGradeSpec(),
    val adjustmentLayers: List<EffectsAdjustmentLayer> = emptyList(),
    val beatSync: EffectsBeatSyncSpec = EffectsBeatSyncSpec(),
    val hasSubjectFx: Boolean = false,
    val subjectFx: EffectsSubjectFxSpec = EffectsSubjectFxSpec(),
    val subjectFxLayers: List<EffectsSubjectFxLayer> = emptyList(),
    val collageLayers: List<EffectsCollageCardItem> = emptyList(),
    val cutoutReveals: List<EffectsCutoutRevealItem> = emptyList(),
    val motionGraphics: List<EffectsMotionGraphicItem> = emptyList(),
    val overlayLayers: List<EffectsOverlayLayer> = emptyList(),
    val sfxLayers: List<EffectsSfxItem> = emptyList(),
    val clearMaskLayers: Boolean = false,
    val maskLayers: List<EffectsMaskLayer> = emptyList(),
    val audioAutomations: List<EffectsAudioAutomation> = emptyList(),
    val kineticTexts: List<EffectsKineticTextSpec> = emptyList(),
    val stickyClips: List<EffectsStickySpec> = emptyList(),
    val pipKeyframes: List<EffectsPipKeyframeSpec> = emptyList(),
    val audioFx: EffectsAudioFxSpec = EffectsAudioFxSpec(),
    val bakeAndReload: EffectsBakeAndReloadSpec = EffectsBakeAndReloadSpec()
)

/**
 * Compiled, runtime-ready effect plan stored inside EditSnapshot.
 * Evaluated per-frame by both StudioMediaPlayer (live) and StudioExportEngine (MP4 export).
 */
@Serializable
data class CompiledEffectsPlan(
    val schemaVersion: Int = 2,
    val name: String = "AI Effect",
    val smoothSlowMo: Boolean = false,
    val motionTile: Boolean = false,
    val motionTileMirror: Boolean = true,
    val autoMotionBlur: Boolean = false,
    val shutterAngle: Float = 180f,
    val perspectiveFov: Float = 45f,
    val detectedBeatMs: List<Long> = emptyList(),
    val speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
    val freezeFrames: List<EffectsFreezeFrame> = emptyList(),
    val cameraKeyframes: List<EffectsCameraKeyframe> = emptyList(),
    val comboAnimations: List<EffectsComboAnim> = emptyList(),
    val visualEffects: List<EffectsVisualItem> = emptyList(),
    val transitions: List<EffectsTransitionItem> = emptyList(),
    val colorGrade: EffectsColorGradeSpec = EffectsColorGradeSpec(),
    val adjustmentLayers: List<EffectsAdjustmentLayer> = emptyList(),
    val subjectFx: EffectsSubjectFxSpec = EffectsSubjectFxSpec(),
    val subjectFxLayers: List<EffectsSubjectFxLayer> = emptyList(),
    val collageLayers: List<EffectsCollageCardItem> = emptyList(),
    val cutoutReveals: List<EffectsCutoutRevealItem> = emptyList(),
    val motionGraphics: List<EffectsMotionGraphicItem> = emptyList(),
    val overlayLayers: List<EffectsOverlayLayer> = emptyList(),
    val sfxLayers: List<EffectsSfxItem> = emptyList(),
    val maskLayers: List<EffectsMaskLayer> = emptyList(),
    val audioAutomations: List<EffectsAudioAutomation> = emptyList()
) {
    fun isEmpty(): Boolean =
        !smoothSlowMo &&
            !motionTile &&
            !autoMotionBlur &&
            speedRamps.isEmpty() &&
            freezeFrames.isEmpty() &&
            cameraKeyframes.isEmpty() &&
            comboAnimations.isEmpty() &&
            visualEffects.isEmpty() &&
            transitions.isEmpty() &&
            !colorGrade.enabled &&
            adjustmentLayers.isEmpty() &&
            !subjectFx.enabled &&
            subjectFxLayers.isEmpty() &&
            collageLayers.isEmpty() &&
            cutoutReveals.isEmpty() &&
            motionGraphics.isEmpty() &&
            overlayLayers.isEmpty() &&
            sfxLayers.isEmpty() &&
            maskLayers.isEmpty() &&
            audioAutomations.isEmpty()
}
