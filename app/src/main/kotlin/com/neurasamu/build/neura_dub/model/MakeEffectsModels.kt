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
    val easing: String = "ease_in_out"
)

@Serializable
data class EffectsFreezeFrame(
    val timestampMs: Long = 0L,
    val holdMs: Long = 600L
)

@Serializable
data class EffectsCameraKeyframe(
    val timeMs: Long = 0L,
    val scale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDeg: Float = 0f,
    val tiltDeg: Float = 0f,
    val easing: String = "ease_in_out"
)

@Serializable
data class EffectsComboAnim(
    val type: String = "zoom_burst",
    val phase: String = "combo",
    val startMs: Long = 0L,
    val durationMs: Long = 500L,
    val intensity: Float = 0.65f
)

@Serializable
data class EffectsVisualItem(
    val type: String = "shake",
    val startMs: Long = 0L,
    val durationMs: Long = 500L,
    val intensity: Float = 50f,
    val speed: Float = 1.0f,
    val colorHex: Long = 0xFFFFFFFF,
    val syncToBeats: Boolean = false
)

@Serializable
data class EffectsTransitionItem(
    val type: String = "cross_dissolve",
    val atMs: Long = 0L,
    val durationMs: Long = 350L,
    val intensity: Float = 0.8f
)

@Serializable
data class EffectsColorGradeSpec(
    val enabled: Boolean = false,
    val presetId: String = "original",
    val presetIntensity: Float = 1.0f,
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
    val hslHueShift: Float = 0f,
    val hslSatShift: Float = 0f,
    val hslLumShift: Float = 0f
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
    val rgbSplitIntensity: Float = 0f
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
data class EffectsKineticTextSpec(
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
    val animIn: String = "pop",
    val animOut: String = "fade"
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
data class MakeEffectsSpec(
    val schemaVersion: Int = 1,
    val name: String = "Custom AI Effect",
    val cuts: List<EffectsCutAction> = emptyList(),
    val speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
    val freezeFrames: List<EffectsFreezeFrame> = emptyList(),
    val reverse: Boolean = false,
    val cameraKeyframes: List<EffectsCameraKeyframe> = emptyList(),
    val comboAnimations: List<EffectsComboAnim> = emptyList(),
    val visualEffects: List<EffectsVisualItem> = emptyList(),
    val transitions: List<EffectsTransitionItem> = emptyList(),
    val colorGrade: EffectsColorGradeSpec = EffectsColorGradeSpec(),
    val beatSync: EffectsBeatSyncSpec = EffectsBeatSyncSpec(),
    val subjectFx: EffectsSubjectFxSpec = EffectsSubjectFxSpec(),
    val kineticTexts: List<EffectsKineticTextSpec> = emptyList(),
    val audioFx: EffectsAudioFxSpec = EffectsAudioFxSpec()
)

/**
 * Compiled, runtime-ready effect plan stored inside EditSnapshot.
 * Evaluated per-frame by both StudioMediaPlayer (live) and StudioExportEngine (MP4 export).
 */
@Serializable
data class CompiledEffectsPlan(
    val schemaVersion: Int = 1,
    val name: String = "AI Effect",
    val detectedBeatMs: List<Long> = emptyList(),
    val speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
    val freezeFrames: List<EffectsFreezeFrame> = emptyList(),
    val cameraKeyframes: List<EffectsCameraKeyframe> = emptyList(),
    val comboAnimations: List<EffectsComboAnim> = emptyList(),
    val visualEffects: List<EffectsVisualItem> = emptyList(),
    val transitions: List<EffectsTransitionItem> = emptyList(),
    val colorGrade: EffectsColorGradeSpec = EffectsColorGradeSpec(),
    val subjectFx: EffectsSubjectFxSpec = EffectsSubjectFxSpec()
) {
    fun isEmpty(): Boolean =
        speedRamps.isEmpty() &&
            freezeFrames.isEmpty() &&
            cameraKeyframes.isEmpty() &&
            comboAnimations.isEmpty() &&
            visualEffects.isEmpty() &&
            transitions.isEmpty() &&
            !colorGrade.enabled &&
            !subjectFx.enabled
}
