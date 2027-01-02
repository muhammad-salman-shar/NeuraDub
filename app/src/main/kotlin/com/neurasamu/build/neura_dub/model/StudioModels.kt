package com.neurasamu.build.neura_dub.model

import com.neurasamu.build.neura_dub.audio.ClipFxState
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable

@Serializable
enum class ProjectMode {
    VIDEO,
    AUDIO_ONLY
}

@Serializable
enum class ClipKind {
    VIDEO,
    MUSIC,
    RECORD
}

@Serializable
data class VideoSourceMetadata(
    val codec: String = "video/avc",
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Float = 30f,
    val bitrateMbps: Float = 0f,
    val isVfr: Boolean = false,
    val durationMs: Long = 0L,
    val maxGopMs: Long = 0L
)

data class PerfTelemetryState(
    val overlayVisible: Boolean = false,
    val sourceMeta: VideoSourceMetadata = VideoSourceMetadata(),
    val isProxyReady: Boolean = true,
    val proxyProgress: Float = 1f,
    val usingProxy: Boolean = false,
    val timeToFirstFrameMs: Long = 0L,
    val canPlayThroughMs: Long = 0L,
    val droppedFrames: Int = 0,
    val droppedFramePercent: Float = 0f,
    val seekCount: Int = 0,
    val rafAverageMs: Float = 16.6f,
    val mainThreadBusyMs: Float = 0f,
    val avDriftMs: Long = 0L,
    val proxyStatusNote: String = "",
    val needsNativeExoPlayerNote: Boolean = false,
    val hitTestOverlayEnabled: Boolean = false,
    val lastHitTestInfo: String = "Tap any timeline item to inspect",
    val proxyGopMs: Long = 0L
)

@Serializable
data class VideoClipItem(
    val id: String,
    val uriString: String? = null,
    val proxyFilePath: String? = null,
    val label: String,
    val durationMs: Long,
    val width: Int = 1920,
    val height: Int = 1080,
    // Non-destructive [inPoint, outPoint] as ratios of sourceDuration
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    // Non-overlapping source bounds when a clip is split into segments
    val sourceMinRatio: Float = 0f,
    val sourceMaxRatio: Float = 1f,
    val speed: Float = 1.0f,
    val smoothSlowMo: Boolean = false,
    val slowMoBakedPath: String? = null,
    val slowMoBakedSpeed: Float = 1.0f,
    val isReversed: Boolean = false,
    val reversedFilePath: String? = null,
    val preReverseTrimStart: Float = 0f,
    val preReverseTrimEnd: Float = 1f,
    val preReverseDurationMs: Long = 0L,
    val isPhoto: Boolean = false,
    val transitionOutType: String = "none",
    val transitionOutDurationMs: Long = 350L,
    val keepPitch: Boolean = true,
    val pitchSemitones: Float = 0f,
    val volume: Float = 1.0f,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
    val eqBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val preset: String = "Flat",
    val isMuted: Boolean = false,
    val isAudioExtracted: Boolean = false,
    val extractedAudioWavPath: String? = null,
    val fx: ClipFxState = ClipFxState(),
    val inputGainDb: Float = 0f,
    val stabilizeLevel: String = "off",
    val stabilizeTrackPath: String? = null,
    // Per-clip Canvas framing (InShot style: Fit by default, never crops sides, applies only to selected clip unless Apply All)
    val canvasZoom: Float = 1.0f,
    val canvasPanX: Float = 0f,
    val canvasPanY: Float = 0f,
    val canvasRotationDeg: Float = 0f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val canvasFitMode: String = "fit",
    // Per-clip Broadcast YCbCr Chroma Key + Spill Suppression
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorHex: Long = 0xFF00FF00,
    val chromaKeyStrength: Float = 0.36f,
    val chromaKeyFeather: Float = 0.22f,
    val chromaKeyShadow: Float = 0.35f,
    val chromaKeySpill: Float = 0.55f,
    // Optional embedded JSON for AI/User custom procedural clip transitions (Build 14B)
    val transitionOutCustomJson: String = "",
    // Build 44: Persistent My Clips origin number (#1, #2...) so moves/repeats track as #1(03)
    val originSlotNumber: Int = 0
) {
    fun sequenceBadge(currentSlotIndex0: Int): String {
        val slot1 = (currentSlotIndex0 + 1).coerceAtLeast(1)
        val origin = if (originSlotNumber > 0) originSlotNumber else slot1
        return if (origin == slot1) "#$origin" else String.format(java.util.Locale.US, "#%d(%02d)", origin, slot1)
    }

    fun nativeAspectRatio(): Float {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        return (w / h).coerceIn(0.25f, 4.0f)
    }

    fun visibleDurationMs(): Long {
        val span = (trimEndRatio - trimStartRatio).coerceIn(0.0005f, 1f)
        val spd = speed.coerceIn(0.1f, 4.0f)
        return ((durationMs.toDouble() * span.toDouble()) / spd.toDouble()).roundToLong().coerceAtLeast(80L)
    }

    fun hasValidSlowMoBake(): Boolean {
        if (isPhoto || !smoothSlowMo || speed >= 0.98f) return false
        val path = slowMoBakedPath ?: return false
        if (kotlin.math.abs(slowMoBakedSpeed - speed) > 0.02f) return false
        return path.isNotBlank() && java.io.File(path).exists()
    }

    fun playbackSourceString(): String? {
        if (hasValidSlowMoBake()) return slowMoBakedPath
        if (isReversed && !reversedFilePath.isNullOrBlank()) return reversedFilePath
        return proxyFilePath?.takeIf { it.isNotBlank() && java.io.File(it).exists() } ?: uriString
    }

    /**
     * Full-resolution source for final MP4 export:
     * Always prefers the original gallery URI (or 1080p reversed file) over the low-res preview proxy.
     */
    fun exportSourceString(): String? {
        if (isReversed && !reversedFilePath.isNullOrBlank()) return reversedFilePath
        return uriString?.takeIf { it.isNotBlank() } ?: proxyFilePath
    }
}

@Serializable
data class DubTakeOption(
    val takeId: String,
    val label: String,
    val wavPath: String,
    val durationMs: Long,
    val waveformPeaks: List<Float> = emptyList()
)

@Serializable
data class AudioClipItem(
    val id: String,
    val kind: ClipKind = ClipKind.RECORD,
    val title: String,
    val sourcePathOrUri: String,
    val isUri: Boolean = false,
    val startMs: Long = 0L,
    val durationMs: Long = 5_000L,
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    val speed: Float = 1.0f,
    val keepPitch: Boolean = true,
    val laneIndex: Int = 0,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
    val enhanceEngineEnabled: Boolean = true,
    val voicePreset: String = "Studio Clean",
    val noiseGate: Float = 0.30f,
    val deReverb: Float = 0.25f,
    val eqBass: Float = 2.5f,
    val eqPresence: Float = 3.5f,
    val eqBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val compressorDrive: Float = 0.50f,
    val pitchSemitones: Float = 0f,
    val waveformPeaks: List<Float> = emptyList(),
    val takes: List<DubTakeOption> = emptyList(),
    val activeTakeIndex: Int = 0,
    val fx: ClipFxState = ClipFxState(),
    val inputGainDb: Float = 0f
) {
    fun effectiveDurationMs(): Long {
        val span = (trimEndRatio - trimStartRatio).coerceIn(0.005f, 1f)
        val spd = speed.coerceIn(0.1f, 4.0f)
        return ((durationMs.toDouble() * span.toDouble()) / spd.toDouble()).roundToLong().coerceAtLeast(100L)
    }

    fun endMs(): Long = startMs + effectiveDurationMs()

    fun inMs(): Long = (durationMs.toDouble() * trimStartRatio.coerceIn(0f, 1f)).roundToLong()

    fun outMs(): Long = (durationMs.toDouble() * trimEndRatio.coerceIn(0f, 1f)).roundToLong()
}

@Serializable
data class TextClipItem(
    val id: String,
    val text: String = "Text",
    val startMs: Long = 0L,
    val durationMs: Long = 3_000L,
    val laneIndex: Int = 0,
    val posX: Float = 0.5f,
    val posY: Float = 0.78f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val fontId: String = "bold",
    val fontSizeSp: Float = 24f,
    val textColorHex: Long = 0xFFFFFFFF,
    val borderColorHex: Long = 0xFF000000,
    val borderWidthDp: Float = 2.5f,
    val shadowEnabled: Boolean = true,
    val shadowColorHex: Long = 0xCC000000,
    val shadowRadius: Float = 4f,
    val labelBgColorHex: Long = 0x00000000,
    val labelCornerDp: Float = 8f,
    val opacity: Float = 1.0f,
    val alignment: Int = 1,
    val maxWidthRatio: Float = 0.88f,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isAllCaps: Boolean = false,
    val letterSpacing: Float = 0f,
    val lineHeightMult: Float = 1.15f,
    val zOrder: String = "front",
    val animIn: String = "none",
    val animOut: String = "none",
    val animInDurationMs: Long = 400L,
    val animOutDurationMs: Long = 400L,
    // AI Custom Text Style fields (2/3-stop gradient, neon glow, 3D shadow offset, slant)
    val gradientEnabled: Boolean = false,
    val gradientStartHex: Long = 0xFFFFD54F,
    val gradientMidHex: Long = 0x00000000,
    val gradientEndHex: Long = 0xFFFF4081,
    val gradientAngleDeg: Float = 90f,
    val glowEnabled: Boolean = false,
    val glowColorHex: Long = 0xFF00E5FF,
    val glowRadius: Float = 10f,
    val shadowOffsetX: Float = 0.35f,
    val shadowOffsetY: Float = 0.45f,
    val skewX: Float = 0f,
    val customStyleName: String = "",
    val customAnimInJson: String = "",
    val customAnimOutJson: String = "",
    val customAnimName: String = "",
    val isAiGenerated: Boolean = false,
    // Free-overflow vs Wrap layout + 360-degree 3D Text Camera (Preview + Export + AI!)
    val wrapEnabled: Boolean = false,
    val rotateXDeg: Float = 0f,
    val rotateYDeg: Float = 0f,
    val cameraPerspective: Float = 12f,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
) {
    fun endMs(): Long = startMs + durationMs.coerceAtLeast(300L)
}

@Serializable
data class StickyClipItem(
    val id: String,
    val kind: String = "vector", // "emoji" | "vector" | "image" | "gif" | "ai_art"
    val label: String = "Sticker",
    val emoji: String = "🔥",
    val vectorPresetId: String = "sparkle_burst",
    val customVectorJson: String = "",
    val filePath: String = "",
    val startMs: Long = 0L,
    val durationMs: Long = 3_000L,
    val laneIndex: Int = 0,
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
    val loopAnim: String = "pulse", // "none" | "pulse" | "float" | "spin" | "wiggle" | "bounce"
    val animInDurationMs: Long = 380L,
    val animOutDurationMs: Long = 340L,
    val animSpeed: Float = 1.0f,
    val isAiGenerated: Boolean = false,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap()
) {
    fun endMs(): Long = startMs + durationMs.coerceAtLeast(250L)
}


@Serializable
data class PipClipItem(
    val id: String,
    val uriString: String,
    val isPhoto: Boolean = true,
    val label: String = "PIP",
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val sourceDurationMs: Long = 3000L,
    val trimStartMs: Long = 0L,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val widthFrac: Float = 0.44f,
    val aspectRatio: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1.0f,
    val flipHorizontal: Boolean = false,
    val cornerRadius: Float = 0f,
    val borderWidthDp: Float = 0f,
    val borderColorHex: Long = 0xFFFFFFFF,
    val speed: Float = 1.0f,
    val volume: Float = 1.0f,
    val filterPresetId: String = "original",
    val animationIn: String = "none",
    val animationOut: String = "none",
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val cropAspectPreset: String = "free",
    val maskShape: String = "none",
    val maskFeather: Float = 0.05f,
    val cutoutPath: String? = null,
    val blendMode: String = "normal",
    val maskSpace: String = "local",
    val maskPosX: Float = 0.5f,
    val maskPosY: Float = 0.5f,
    val maskRotationDeg: Float = 0f,
    val blurRadius: Float = 0f,
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorHex: Long = 0xFF00FF00,
    val chromaKeyStrength: Float = 0.36f,
    val chromaKeyFeather: Float = 0.22f,
    val chromaKeyShadow: Float = 0.35f,
    val chromaKeySpill: Float = 0.55f,
    val laneIndex: Int = 0,
    val keyframeChannels: Map<AnimatableProperty, KeyframeChannel> = emptyMap(),
    // Build 26A: PiP-inside camera transform (content inside PiP frame)
    val canvasPanX: Float = 0f,
    val canvasPanY: Float = 0f,
    val canvasZoom: Float = 1f,
    val canvasRotationDeg: Float = 0f,
    // Build 26C placeholders (fields added now, behavior wired next):
    val isReversed: Boolean = false,
    val backgroundColorHex: Long = 0x00000000,
    // Build 26B-1: PiP-scoped effects plan (isolated from main timeline plan)
    val effectsPlan: CompiledEffectsPlan? = null
)

@Serializable
data class EditSnapshot(
    val videoClips: List<VideoClipItem> = emptyList(),
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    val playbackSpeed: Float = 1.0f,
    val smoothSlowMoEnabled: Boolean = false,

    // Canvas Aspect Ratio, Zoom & Touch-Pan Framing
    val aspectRatio: String = "Fit",
    val canvasPresetId: String = "fit",
    val canvasZoom: Float = 1.0f,
    val canvasPanX: Float = 0f,
    val canvasPanY: Float = 0f,
    val canvasBgMode: String = "black",
    val canvasBgColorHex: Long = 0xFF000000,
    val canvasBgGradientEndHex: Long = 0xFF000000,
    val canvasBgImageUri: String? = null,
    val canvasFitMode: String = "fit",
    // Non-destructive 8-handle interactive crop bounds (normalized 0f..1f)
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val cropAspectPreset: String = "free",

    val rotationDeg: Int = 0,
    val flipHorizontal: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val warmth: Float = 0f,
    val saturation: Float = 1f,
    val highlight: Float = 0f,
    val shadow: Float = 0f,
    val vignette: Float = 0f,
    val sharpness: Float = 0f,
    val clarity: Float = 0f,
    val hslHue: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hslSat: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val hslLum: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val filterPresetId: String = "original",
    val filterStrength: Float = 1.0f,
    val curveMaster: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveRed: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveGreen: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveBlue: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val lutPath: String? = null,
    val lutName: String = "",
    val lutStrength: Float = 1.0f,
    val pipClips: List<PipClipItem> = emptyList(),
    val multiTracks: List<TimelineTrack> = emptyList(),
    val canvasMirrorEdges: Boolean = false,
    val watermarkEnabled: Boolean = true,
    val watermarkX: Float = 0.04f,
    val watermarkY: Float = 0.04f,
    val watermarkScale: Float = 1.0f,
    val watermarkOpacity: Float = 0.88f,
    val captionText: String = "",
    val audioClips: List<AudioClipItem> = emptyList(),
    val textClips: List<TextClipItem> = emptyList(),
    val stickyClips: List<StickyClipItem> = emptyList(),
    val enhanceEngineEnabled: Boolean = true,
    val latestDubWavPath: String? = null,
    val voicePreset: String = "Studio Clean",
    val noiseGate: Float = 0.30f,
    val deReverb: Float = 0.25f,
    val eqBass: Float = 2.5f,
    val eqLowMid: Float = 0f,
    val eqMid: Float = 1.5f,
    val eqPresence: Float = 3.5f,
    val eqAir: Float = 2.5f,
    val compressorDrive: Float = 0.50f,
    val pitchSemitones: Float = 0f,
    val formantShift: Float = 0f,
    val autoDucking: Float = 0.65f,
    val vocalSuppression: Float = 0.50f,
    val micLatencyOffsetMs: Int = 0,
    val dubTakeCount: Int = 0,
    val activeEffectsPlan: CompiledEffectsPlan? = null,
    val activeEffectsName: String? = null,
    val activeEffectsJson: String = "",
    val lastBakeInfo: BakedPrecompInfo? = null
) {
    fun hasActiveCrop(): Boolean =
        cropLeft > 0.002f || cropTop > 0.002f || cropRight < 0.998f || cropBottom < 0.998f
}

@Serializable
data class StudioProject(
    val id: String,
    val title: String,
    val mode: ProjectMode,
    val mediaUri: String? = null,
    val mediaLabel: String = "Untitled Clip",
    val durationMs: Long = 18_500L,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDraft: Boolean = true,
    val isBlankCanvas: Boolean = false,
    val editState: EditSnapshot = EditSnapshot()
) {
    fun effectiveVideoClips(): List<VideoClipItem> {
        if (editState.videoClips.isNotEmpty()) return editState.videoClips
        if (isBlankCanvas && mediaUri.isNullOrBlank()) return emptyList()
        return listOf(
            VideoClipItem(
                id = "primary_$id",
                uriString = mediaUri,
                label = mediaLabel,
                durationMs = durationMs.coerceAtLeast(1000L),
                trimStartRatio = editState.trimStartRatio,
                trimEndRatio = editState.trimEndRatio,
                speed = editState.playbackSpeed
            )
        )
    }

    fun effectiveTotalDurationMs(): Long {
        val clips = effectiveVideoClips()
        if (clips.isEmpty()) return durationMs.coerceAtLeast(1000L)
        val sum = clips.sumOf { it.visibleDurationMs() }
        return sum.coerceAtLeast(100L)
    }

    fun primaryNativeAspectRatio(): Float {
        val first = effectiveVideoClips().firstOrNull() ?: return (16f / 9f)
        return first.nativeAspectRatio()
    }

    fun resolvedCanvasAspectRatio(): Float {
        if (mode == ProjectMode.AUDIO_ONLY) return (16f / 9f)
        val explicit = parseAspectRatioOrNull(editState.aspectRatio)
        if (explicit != null) return explicit
        val base = primaryNativeAspectRatio()
        return if (editState.hasActiveCrop()) {
            val cw = (editState.cropRight - editState.cropLeft).coerceIn(0.05f, 1f)
            val ch = (editState.cropBottom - editState.cropTop).coerceIn(0.05f, 1f)
            (base * (cw / ch)).coerceIn(0.2f, 4.0f)
        } else {
            base
        }
    }
}

fun parseAspectRatioOrNull(label: String): Float? {
    return when (label) {
        "Fit", "Original", "AUDIO" -> null
        "1:1" -> 1.0f
        "4:5" -> 4f / 5f
        "9:16" -> 9f / 16f
        "16:9" -> 16f / 9f
        "3:4" -> 3f / 4f
        "4:3" -> 4f / 3f
        "2:3" -> 2f / 3f
        "3:2" -> 3f / 2f
        "2.35:1" -> 2.35f
        "2:1" -> 2.0f
        "1:2" -> 0.5f
        else -> null
    }
}

enum class DockLevel {
    ROOT,
    VIDEO_TOOLS,
    AUDIO_TOOLS,
    TOOL_DETAIL
}

enum class VideoTool(val title: String, val subtitle: String) {
    CANVAS("Canvas", "Aspect ratio, zoom & rotation"),
    CAMERA("Camera", "Position, Zoom & Rotate"),
    KEYFRAME("Keyframe", "Smooth motion diamond keyframes"),
    CROP("Crop", "8-handle interactive crop box"),
    ANIMATION("Animation", "My Creates, In, Out & Combo clips"),
    EFFECTS("Effects", "VFX shaders, glow, blur & glitch"),
    MASK("Mask", "Circle, rect, split & linear masks"),
    CUTOUT("Cutout", "On-device high-res subject cutout"),
    BACKGROUND("Add BG", "Colors, gradients & image background"),
    FILTER("Filter", "Brightness, contrast & saturation"),
    TEXT("Text", "Subtitles, styling & motion"),
    STICKY("Sticky", "Stickers, vectors, GIF & AI avatar"),
    MAKE_EFFECTS("AI Edit", "AI programmable JSON effects"),
    DURATION("Duration", "Photo clip time 0.1s-600s"),
    PIP("PIP", "Photo & video Picture-in-Picture"),
    SPEED("Speed", "0.5x slow-mo to 2.0x fast"),
    REVERSE("Reverse", "Play selected clip backwards"),
    STABILIZE("Stabilize", "2-pass camera shake stabilizer"),
    TRACK("Track", "Motion track & Auto-Reframe"),
    SPLIT("Split", "Cut clip at playhead"),
    SCREENSHOT("Screenshot", "Capture frame as photo clip"),
    COPY("Copy", "Insert copy right after clip"),
    DUPLICATE("Duplicate", "Append copy at timeline end"),
    DELETE("Delete", "Remove selected clip")
}

enum class AudioTool(val title: String, val subtitle: String, val requiresClip: Boolean) {
    MUSIC("Music", "Browse & preview music library", false),
    RECORD("Record", "Tap or hold 48kHz voiceover", false),
    SFX("SFX", "Offline 48kHz whoosh, drops & hits", false),
    SWEEP("Sweep", "Muffled lowpass & volume ramps", false),
    EDIT("Edit", "Fade in/out, takes & DSP", true),
    VOLUME("Volume", "Clip volume (0-200%) & mute", true),
    SPLIT("Split", "Split selected audio clip", true),
    DELETE("Delete", "Delete selected audio clip", true),
    SPEED("Speed", "Clip speed & keep-pitch", true),
    EQ("EQ", "10-Band EQ & voice pitch", true),
    COPY("Copy", "Copy clip to clipboard", true),
    DUPLICATE("Duplicate", "Duplicate clip on free track", true)
}

@Serializable
data class MusicLibraryItem(
    val id: String,
    val title: String,
    val localFilePath: String,
    val durationMs: Long,
    val addedAtMs: Long = System.currentTimeMillis()
)

data class LiveRecordingState(
    val isActive: Boolean = false,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 0L,
    val laneIndex: Int = 0,
    val livePeaks: List<Float> = emptyList()
)

enum class ExportFormat(
    val title: String,
    val subtitle: String,
    val extension: String,
    val mimeType: String,
    val isAudioOutput: Boolean
) {
    MP4_VIDEO("MP4 Video", "Hardware H.264 + AAC Studio Master", "mp4", "video/mp4", false),
    VIDEO_TO_AUDIO_WAV("Mixed Audio (WAV Debug)", "48kHz Stereo Master WAV for audio check", "wav", "audio/wav", true),
    VIDEO_TO_AUDIO_M4A("Video to Audio (M4A)", "Compressed AAC stereo audio", "m4a", "audio/mp4", true),
    AUDIO_WAV("WAV Studio Master", "Uncompressed 48kHz Stereo PCM", "wav", "audio/wav", true),
    AUDIO_M4A("M4A AAC Audio", "Compact high-bitrate AAC audio", "m4a", "audio/mp4", true)
}

data class ExportSettings(
    val format: ExportFormat = ExportFormat.MP4_VIDEO,
    val resolutionHeight: Int = 1080,
    val fps: Int = 120
)

data class ExportResult(
    val outputUriString: String,
    val fileName: String,
    val displayLocation: String,
    val format: ExportFormat,
    val resolutionLabel: String,
    val fps: Int,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val localCachePath: String? = null
)
