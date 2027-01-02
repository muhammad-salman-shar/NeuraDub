package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable

@Serializable
enum class TrackType {
    MAIN_VIDEO,
    OVERLAY_MEDIA,
    TEXT,
    EFFECT,
    AUDIO
}

@Serializable
enum class MediaType {
    VIDEO,
    IMAGE,
    TEXT,
    SOLID
}

@Serializable
enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    LIGHTEN("Lighten"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay"),
    ADD("Add")
}

@Serializable
enum class MaskSpace(val label: String) {
    LOCAL("Clip-Locked"),
    WORLD("Screen-Locked")
}

@Serializable
enum class MaskShapeType(val label: String) {
    NONE("None"),
    LINEAR("Linear"),
    MIRROR("Mirror"),
    CIRCLE("Circle"),
    RECTANGLE("Rectangle"),
    HEART("Heart"),
    STAR("Star")
}

@Serializable
data class MaskConfig(
    val shape: MaskShapeType = MaskShapeType.NONE,
    val space: MaskSpace = MaskSpace.LOCAL,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val rotationDeg: Float = 0f,
    val scale: Float = 0.55f,
    val feather: Float = 0.06f,
    val inverted: Boolean = false
)

@Serializable
enum class LayerEffectType(val label: String) {
    BLUR("Blur"),
    GLOW("Glow"),
    CHROMA_KEY("Chroma Key"),
    SHARPEN("Sharpen"),
    COLOR_TINT("Color Tint")
}

@Serializable
data class LayerEffect(
    val id: String,
    val type: LayerEffectType,
    val enabled: Boolean = true,
    val intensity: Float = 0f,
    val params: Map<String, Float> = emptyMap()
)

@Serializable
enum class AnimatableProperty(
    val label: String,
    val defaultValue: Float,
    val minValue: Float,
    val maxValue: Float
) {
    // Transform
    POS_X("Pos X", 0.5f, -2.0f, 3.0f),
    POS_Y("Pos Y", 0.5f, -2.0f, 3.0f),
    SCALE_X("Scale X", 1.0f, 0.05f, 16.0f),
    SCALE_Y("Scale Y", 1.0f, 0.05f, 16.0f),
    ROTATION("Rotation", 0f, -1440f, 1440f),
    ROTATE_X("3D Tilt X", 0f, -360f, 360f),
    ROTATE_Y("3D Yaw Y", 0f, -360f, 360f),
    OPACITY("Opacity", 1.0f, 0f, 1f),

    // Masking
    MASK_POS_X("Mask X", 0.5f, -0.5f, 1.5f),
    MASK_POS_Y("Mask Y", 0.5f, -0.5f, 1.5f),
    MASK_ROTATION("Mask Rotation", 0f, -180f, 180f),
    MASK_SCALE("Mask Scale", 0.55f, 0.05f, 2.0f),
    MASK_WIDTH("Mask Width", 0.65f, 0.05f, 1.8f),
    MASK_HEIGHT("Mask Height", 0.65f, 0.05f, 1.8f),
    MASK_FEATHER("Mask Feather", 0.06f, 0f, 1f),

    // Per-Layer Effects
    BLUR_RADIUS("Blur", 0f, 0f, 100f),
    GLOW_INTENSITY("Glow", 0f, 0f, 100f),
    CHROMA_STRENGTH("Chroma", 0f, 0f, 100f),
    FX_INTENSITY("Intensity", 50f, 0f, 100f),

    // Extensible Audio / Text
    VOLUME("Volume", 1.0f, 0f, 2.0f),
    TEXT_TRACKING("Tracking", 0f, -0.2f, 1.0f),
    TEXT_COLOR_ALPHA("Text Alpha", 1.0f, 0f, 1f)
}

@Serializable
enum class EasingPreset(val label: String) {
    LINEAR("Linear"),
    EASE_IN_1("Ease In 1"),
    EASE_IN_2("Ease In 2"),
    EASE_OUT_1("Ease Out 1"),
    EASE_OUT_2("Ease Out 2"),
    EASE_IN_OUT("Ease In Out"),
    BOUNCE_1("Bounce 1"),
    BOUNCE_2("Bounce 2"),
    BOUNCE_3("Bounce 3"),
    CUSTOM_BEZIER("Custom Bezier")
}

@Serializable
data class EasingCurve(
    val preset: EasingPreset = EasingPreset.LINEAR,
    val x1: Float = 0.25f,
    val y1: Float = 0.1f,
    val x2: Float = 0.25f,
    val y2: Float = 1.0f
) {
    companion object {
        val LINEAR = EasingCurve(EasingPreset.LINEAR, 0f, 0f, 1f, 1f)
        val EASE_IN_1 = EasingCurve(EasingPreset.EASE_IN_1, 0.42f, 0f, 1f, 1f)
        val EASE_IN_2 = EasingCurve(EasingPreset.EASE_IN_2, 0.70f, 0f, 1f, 1f)
        val EASE_OUT_1 = EasingCurve(EasingPreset.EASE_OUT_1, 0f, 0f, 0.58f, 1f)
        val EASE_OUT_2 = EasingCurve(EasingPreset.EASE_OUT_2, 0f, 0f, 0.22f, 1f)
        val EASE_IN_OUT = EasingCurve(EasingPreset.EASE_IN_OUT, 0.42f, 0f, 0.58f, 1f)
        val BOUNCE_1 = EasingCurve(EasingPreset.BOUNCE_1, 0.34f, 1.30f, 0.64f, 1f)
        val BOUNCE_2 = EasingCurve(EasingPreset.BOUNCE_2, 0.34f, 1.56f, 0.64f, 1f)
        val BOUNCE_3 = EasingCurve(EasingPreset.BOUNCE_3, 0.28f, 1.85f, 0.56f, 1f)

        fun customBezier(x1: Float, y1: Float, x2: Float, y2: Float): EasingCurve = EasingCurve(
            preset = EasingPreset.CUSTOM_BEZIER,
            x1 = x1.coerceIn(0f, 1f),
            y1 = y1.coerceIn(-1.5f, 2.5f),
            x2 = x2.coerceIn(0f, 1f),
            y2 = y2.coerceIn(-1.5f, 2.5f)
        )

        fun fromPreset(preset: EasingPreset): EasingCurve = when (preset) {
            EasingPreset.LINEAR -> LINEAR
            EasingPreset.EASE_IN_1 -> EASE_IN_1
            EasingPreset.EASE_IN_2 -> EASE_IN_2
            EasingPreset.EASE_OUT_1 -> EASE_OUT_1
            EasingPreset.EASE_OUT_2 -> EASE_OUT_2
            EasingPreset.EASE_IN_OUT -> EASE_IN_OUT
            EasingPreset.BOUNCE_1 -> BOUNCE_1
            EasingPreset.BOUNCE_2 -> BOUNCE_2
            EasingPreset.BOUNCE_3 -> BOUNCE_3
            EasingPreset.CUSTOM_BEZIER -> customBezier(0.25f, 0.1f, 0.25f, 1.0f)
        }
    }
}

@Serializable
data class Keyframe(
    val id: String,
    val timeOffsetMs: Long,
    val value: Float,
    val easingOut: EasingCurve = EasingCurve.LINEAR
)

@Serializable
data class KeyframeChannel(
    val property: AnimatableProperty,
    val keyframes: List<Keyframe> = emptyList()
) {
    fun sorted(): KeyframeChannel = copy(keyframes = keyframes.sortedBy { it.timeOffsetMs })
}

@Serializable
data class TimelineClip(
    val clipId: String,
    val mediaUri: String,
    val mediaType: MediaType = MediaType.VIDEO,
    val label: String = "Layer",
    val timelineStartMs: Long = 0L,
    val timelineEndMs: Long = 3000L,
    val sourceInMs: Long = 0L,
    val sourceOutMs: Long = 3000L,
    val sourceDurationMs: Long = 3000L,
    val width: Int = 1920,
    val height: Int = 1080,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap(),
    val maskConfig: MaskConfig = MaskConfig(),
    val layerEffects: List<LayerEffect> = emptyList(),
    // Base (non-keyframed) property values
    val basePosX: Float = 0.5f,
    val basePosY: Float = 0.5f,
    val baseScaleX: Float = 0.48f,
    val baseScaleY: Float = 0.48f,
    val baseRotationDeg: Float = 0f,
    val baseOpacity: Float = 1.0f,
    val baseBlurRadius: Float = 0f,
    val baseGlowIntensity: Float = 0f,
    val baseChromaStrength: Float = 0f,
    val baseVolume: Float = 1.0f,
    val baseTextTracking: Float = 0f,
    val baseTextColorAlpha: Float = 1.0f,
    val speed: Float = 1.0f,
    val isMuted: Boolean = false,
    val cutoutPath: String? = null,
    val solidColorHex: Long = 0xFF000000
) {
    val durationMs: Long
        get() = (timelineEndMs - timelineStartMs).coerceAtLeast(100L)

    fun baseValueOf(property: AnimatableProperty): Float = when (property) {
        AnimatableProperty.POS_X -> basePosX
        AnimatableProperty.POS_Y -> basePosY
        AnimatableProperty.SCALE_X -> baseScaleX
        AnimatableProperty.SCALE_Y -> baseScaleY
        AnimatableProperty.ROTATION -> baseRotationDeg
        AnimatableProperty.ROTATE_X -> 0f
        AnimatableProperty.ROTATE_Y -> 0f
        AnimatableProperty.OPACITY -> baseOpacity
        AnimatableProperty.MASK_POS_X -> maskConfig.posX
        AnimatableProperty.MASK_POS_Y -> maskConfig.posY
        AnimatableProperty.MASK_ROTATION -> maskConfig.rotationDeg
        AnimatableProperty.MASK_SCALE -> maskConfig.scale
        AnimatableProperty.MASK_WIDTH -> maskConfig.scale
        AnimatableProperty.MASK_HEIGHT -> maskConfig.scale
        AnimatableProperty.MASK_FEATHER -> maskConfig.feather
        AnimatableProperty.BLUR_RADIUS -> layerEffects.firstOrNull { it.type == LayerEffectType.BLUR && it.enabled }?.intensity ?: baseBlurRadius
        AnimatableProperty.GLOW_INTENSITY -> layerEffects.firstOrNull { it.type == LayerEffectType.GLOW && it.enabled }?.intensity ?: baseGlowIntensity
        AnimatableProperty.CHROMA_STRENGTH -> layerEffects.firstOrNull { it.type == LayerEffectType.CHROMA_KEY && it.enabled }?.intensity ?: baseChromaStrength
        AnimatableProperty.FX_INTENSITY -> 50f
        AnimatableProperty.VOLUME -> baseVolume
        AnimatableProperty.TEXT_TRACKING -> baseTextTracking
        AnimatableProperty.TEXT_COLOR_ALPHA -> baseTextColorAlpha
    }

    fun hasAnyKeyframes(): Boolean = keyframeChannels.values.any { it.keyframes.isNotEmpty() }
}

@Serializable
data class TimelineTrack(
    val trackId: String,
    val name: String = "Overlay",
    val zIndex: Int = 1,
    val trackType: TrackType = TrackType.OVERLAY_MEDIA,
    val isMuted: Boolean = false,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val clips: List<TimelineClip> = emptyList()
)

@Serializable
data class TimelineProject(
    val masterClockMs: Long = 0L,
    val fps: Int = 30,
    val canvasWidth: Int = 1080,
    val canvasHeight: Int = 1920,
    val tracks: List<TimelineTrack> = emptyList()
)

data class EvaluatedClipFrame(
    val clipId: String,
    val localTimeMs: Long,
    val sourceTimeMs: Long,
    val posX: Float,
    val posY: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDeg: Float,
    val opacity: Float,
    val maskShape: MaskShapeType,
    val maskSpace: MaskSpace,
    val maskPosX: Float,
    val maskPosY: Float,
    val maskRotationDeg: Float,
    val maskScale: Float,
    val maskFeather: Float,
    val maskInverted: Boolean,
    val blurRadius: Float,
    val glowIntensity: Float,
    val chromaStrength: Float,
    val volume: Float,
    val textTracking: Float,
    val textColorAlpha: Float,
    val blendMode: LayerBlendMode
)
