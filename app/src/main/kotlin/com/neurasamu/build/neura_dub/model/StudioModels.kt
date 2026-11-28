package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProjectMode {
    VIDEO,
    AUDIO_ONLY
}

@Serializable
data class EditSnapshot(
    // Video Precision Controls
    val trimStartRatio: Float = 0f,
    val trimEndRatio: Float = 1f,
    val playbackSpeed: Float = 1.0f,
    val aspectRatio: String = "16:9",
    val rotationDeg: Int = 0,
    val flipHorizontal: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val sharpness: Float = 0.25f,
    val clarity: Float = 0.2f,
    val pipEnabled: Boolean = false,
    val captionText: String = "",

    // Studio Voice & DSP Controls
    val enhanceEngineEnabled: Boolean = true,
    val latestDubWavPath: String? = null,
    val voicePreset: String = "Studio Clean",
    val noiseGate: Float = 0.35f,
    val deReverb: Float = 0.25f,
    val eqBass: Float = 2.0f,
    val eqLowMid: Float = 0f,
    val eqMid: Float = 1.5f,
    val eqPresence: Float = 3.0f,
    val eqAir: Float = 2.5f,
    val compressorDrive: Float = 0.45f,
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
)

enum class DockLevel {
    ROOT,
    VIDEO_TOOLS,
    AUDIO_TOOLS,
    TOOL_DETAIL
}

enum class VideoTool(val title: String, val subtitle: String) {
    TRIM_SPLIT("Trim / Split", "Razor-sharp cut & range"),
    SPEED("Speed", "0.25x slow-mo to 4.0x fast"),
    CROP_RATIO("Crop / Ratio", "9:16, 16:9, 1:1 & custom frame"),
    ROTATE_FLIP("Rotate / Flip", "90° turns & mirror flip"),
    COLOR_CLARITY("Color & Clarity", "GPU sharpness, contrast & tone"),
    PIP_OVERLAY("PIP Overlay", "Logo or reaction layer"),
    CAPTIONS("Captions / SRT", "Urdu & English styled subtitles")
}

enum class AudioTool(val title: String, val subtitle: String) {
    RECORD_DUB("Record Dub", "Tap or hold lip-sync booth"),
    NOISE_REVERB("Noise & Reverb", "Fan cut & room de-reverb"),
    FIVE_BAND_EQ("5-Band EQ", "Bass, presence & vocal crispness"),
    COMPRESSOR("Compressor", "Broadcast limiter & punch"),
    PITCH_FORMANT("Pitch / Formant", "Hero, villain & anime voice shift"),
    AUTO_DUCKING("Auto-Ducking", "Keep BGM alive, duck dialogue")
}

enum class ExportFormat(
    val title: String,
    val subtitle: String,
    val extension: String,
    val mimeType: String,
    val isAudioOutput: Boolean
) {
    MP4_VIDEO(
        title = "MP4 Video",
        subtitle = "Hardware H.264 + AAC Studio Master",
        extension = "mp4",
        mimeType = "video/mp4",
        isAudioOutput = false
    ),
    VIDEO_TO_AUDIO_WAV(
        title = "Video to Audio (WAV)",
        subtitle = "Extract & mix lossless 44.1kHz PCM",
        extension = "wav",
        mimeType = "audio/wav",
        isAudioOutput = true
    ),
    VIDEO_TO_AUDIO_M4A(
        title = "Video to Audio (M4A)",
        subtitle = "Extract & mix compressed AAC audio",
        extension = "m4a",
        mimeType = "audio/mp4",
        isAudioOutput = true
    ),
    AUDIO_WAV(
        title = "WAV Studio Master",
        subtitle = "Uncompressed 16-bit PCM audio",
        extension = "wav",
        mimeType = "audio/wav",
        isAudioOutput = true
    ),
    AUDIO_M4A(
        title = "M4A AAC Audio",
        subtitle = "Compact high-bitrate AAC audio",
        extension = "m4a",
        mimeType = "audio/mp4",
        isAudioOutput = true
    )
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
