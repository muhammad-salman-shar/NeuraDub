package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProjectMode {
    VIDEO,
    AUDIO_ONLY
}

@Serializable
data class VideoClipItem(
    val id: String,
    val uriString: String? = null,
    val label: String,
    val durationMs: Long,
    val width: Int = 1920,
    val height: Int = 1080,
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false
) {
    fun nativeAspectRatio(): Float {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        return (w / h).coerceIn(0.25f, 4.0f)
    }
}

@Serializable
data class AudioClipItem(
    val id: String,
    val title: String,
    val sourcePathOrUri: String,
    val isUri: Boolean = false,
    val startMs: Long = 0L,
    val durationMs: Long = 5_000L,
    val laneIndex: Int = 0,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val enhanceEngineEnabled: Boolean = true,
    val voicePreset: String = "Studio Clean",
    val noiseGate: Float = 0.30f,
    val deReverb: Float = 0.25f,
    val eqBass: Float = 2.5f,
    val eqPresence: Float = 3.5f,
    val compressorDrive: Float = 0.50f,
    val pitchSemitones: Float = 0f,
    val waveformPeaks: List<Float> = emptyList()
)

@Serializable
data class EditSnapshot(
    val videoClips: List<VideoClipItem> = emptyList(),
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    val playbackSpeed: Float = 1.0f,

    // Canvas Aspect Ratio, Zoom & Touch-Pan Framing
    val aspectRatio: String = "Fit",
    val canvasPresetId: String = "fit",
    val canvasZoom: Float = 1.0f,
    val canvasPanX: Float = 0f,
    val canvasPanY: Float = 0f,

    val rotationDeg: Int = 0,
    val flipHorizontal: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val sharpness: Float = 0.25f,
    val clarity: Float = 0.2f,
    val pipEnabled: Boolean = false,
    val captionText: String = "",
    val audioClips: List<AudioClipItem> = emptyList(),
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
    val dubTakeCount: Int = 0
)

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
    val editState: EditSnapshot = EditSnapshot()
) {
    fun effectiveVideoClips(): List<VideoClipItem> {
        if (editState.videoClips.isNotEmpty()) return editState.videoClips
        return listOf(
            VideoClipItem(
                id = "primary_$id",
                uriString = mediaUri,
                label = mediaLabel,
                durationMs = durationMs.coerceAtLeast(1000L),
                trimStartRatio = editState.trimStartRatio,
                trimEndRatio = editState.trimEndRatio
            )
        )
    }

    fun effectiveTotalDurationMs(): Long {
        val clips = effectiveVideoClips()
        val sum = clips.sumOf { clip ->
            val span = (clip.trimEndRatio - clip.trimStartRatio).coerceIn(0.05f, 1f)
            (clip.durationMs * span).toLong().coerceAtLeast(500L)
        }
        return sum.coerceAtLeast(1000L)
    }

    fun primaryNativeAspectRatio(): Float {
        val first = effectiveVideoClips().firstOrNull() ?: return (16f / 9f)
        return first.nativeAspectRatio()
    }

    fun resolvedCanvasAspectRatio(): Float {
        if (mode == ProjectMode.AUDIO_ONLY) return (16f / 9f)
        return parseAspectRatioOrNull(editState.aspectRatio) ?: primaryNativeAspectRatio()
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
    CANVAS("Canvas", "Aspect ratio, zoom & crop framing"),
    VOLUME("Volume", "Clip volume (0-200%) & mute"),
    TRIM_SPLIT("Trim / Split", "Razor-sharp cut & range"),
    SPEED("Speed", "0.25x slow-mo to 4.0x fast"),
    ROTATE_FLIP("Rotate / Flip", "90° turns & mirror flip"),
    COLOR_CLARITY("Color & Clarity", "GPU sharpness, contrast & tone"),
    PIP_OVERLAY("PIP Overlay", "Logo or reaction layer"),
    CAPTIONS("Captions / SRT", "Urdu & English styled subtitles")
}

enum class AudioTool(val title: String, val subtitle: String) {
    ADD_AUDIO("Add Audio", "Device audio list or record"),
    RECORD_DUB("Record Dub", "Tap or hold lip-sync booth"),
    CLIP_VOLUME("Volume", "Clip volume (0-200%) & mute"),
    AUTO_DUCKING("Auto-Ducking", "Keep BGM alive, duck dialogue"),
    NOISE_REVERB("Noise & Reverb", "Fan cut & room de-reverb"),
    FIVE_BAND_EQ("5-Band EQ", "Bass, presence & vocal crispness"),
    COMPRESSOR("Compressor", "Broadcast limiter & punch"),
    PITCH_FORMANT("Pitch / Voice", "Hero, villain & anime voice shift")
}

enum class ExportFormat(
    val title: String,
    val subtitle: String,
    val extension: String,
    val mimeType: String,
    val isAudioOutput: Boolean
) {
    MP4_VIDEO("MP4 Video", "Hardware H.264 + AAC Studio Master", "mp4", "video/mp4", false),
    VIDEO_TO_AUDIO_WAV("Video to Audio (WAV)", "Extract & mix lossless 44.1kHz PCM", "wav", "audio/wav", true),
    VIDEO_TO_AUDIO_M4A("Video to Audio (M4A)", "Extract & mix compressed AAC audio", "m4a", "audio/mp4", true),
    AUDIO_WAV("WAV Studio Master", "Uncompressed 16-bit PCM audio", "wav", "audio/wav", true),
    AUDIO_M4A("M4A AAC Audio", "Compact high-bitrate AAC audio", "m4a", "audio/mp4", true)
}

data class ExportSettings(
    val format: ExportFormat = ExportFormat.MP4_VIDEO,
    val resolutionHeight: Int = 1080,
    val fps: Int = 60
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
