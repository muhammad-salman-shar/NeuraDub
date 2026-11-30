package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.serialization.Serializable

object AudioFxConstants {
    const val MIN_SPEED: Float = 0.1f
    const val MAX_SPEED: Float = 4.0f
    const val SPEED_STEP: Float = 0.05f
    const val DEFAULT_KEEP_PITCH: Boolean = true

    val SPEED_PRESETS: List<Float> = listOf(0.1f, 0.2f, 0.5f, 0.75f, 1.0f, 1.2f, 1.5f, 2.0f, 3.0f, 4.0f)

    val EQ_BAND_FREQS_HZ: FloatArray = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )
    val EQ_BAND_LABELS: List<String> = listOf(
        "31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
    )
    const val EQ_MIN_DB: Float = -12f
    const val EQ_MAX_DB: Float = 12f
    const val PITCH_MIN_SEMITONES: Float = -12f
    const val PITCH_MAX_SEMITONES: Float = 12f
    const val PITCH_STEP: Float = 0.1f
}

@Serializable
data class ClipFxState(
    val presetName: String = "Normal",
    val bassBoostDb: Float = 0f,          // lowshelf 200Hz (-12..+12 dB)
    val trebleBoostDb: Float = 0f,        // highshelf 5kHz (-12..+12 dB)
    val reverb: Float = 0f,               // 0..1
    val echo: Float = 0f,                 // 0..1
    val distortion: Float = 0f,           // 0..1
    val vibrato: Float = 0f,              // 0..1
    val vibratoRateHz: Float = 5.5f,      // Hz
    val ringMod: Float = 0f,              // 0..1
    val ringModFreqHz: Float = 50f,       // Hz
    val combDelayMs: Float = 0f,          // ms (e.g. 20ms for Robot)
    val lowPassHz: Float = 0f,            // 0 = off
    val highPassHz: Float = 0f,           // 0 = off
    val tremolo: Float = 0f,              // 0..1
    val compressorEnabled: Boolean = false
)

enum class VoiceFxPreset(
    val displayName: String,
    val pitchSemitones: Float = 0f,
    val eqBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    val fx: ClipFxState
) {
    NORMAL(
        displayName = "Normal",
        fx = ClipFxState(presetName = "Normal")
    ),
    DEEP_VOICE(
        displayName = "Deep Voice",
        pitchSemitones = -4f,
        fx = ClipFxState(presetName = "Deep Voice", bassBoostDb = 6f)
    ),
    VILLAIN(
        displayName = "Villain",
        pitchSemitones = -6f,
        fx = ClipFxState(presetName = "Villain", bassBoostDb = 5f, distortion = 0.15f, reverb = 0.15f)
    ),
    DEMON(
        displayName = "Demon",
        pitchSemitones = -7f,
        fx = ClipFxState(presetName = "Demon", distortion = 0.20f, reverb = 0.25f)
    ),
    MONSTER(
        displayName = "Monster",
        pitchSemitones = -9f,
        fx = ClipFxState(presetName = "Monster", lowPassHz = 3000f, reverb = 0.25f)
    ),
    ROBOT(
        displayName = "Robot",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Robot", ringMod = 0.65f, ringModFreqHz = 50f, combDelayMs = 20f)
    ),
    ALIEN(
        displayName = "Alien",
        pitchSemitones = 3f,
        fx = ClipFxState(presetName = "Alien", ringMod = 0.50f, ringModFreqHz = 30f, vibrato = 0.50f, vibratoRateHz = 6f)
    ),
    CHIPMUNK(
        displayName = "Chipmunk",
        pitchSemitones = 7f,
        fx = ClipFxState(presetName = "Chipmunk")
    ),
    CHILD_ANIME(
        displayName = "Child/Anime Girl",
        pitchSemitones = 4f,
        fx = ClipFxState(presetName = "Child/Anime Girl", trebleBoostDb = 3f)
    ),
    OLD_MAN(
        displayName = "Old Man",
        pitchSemitones = -2f,
        fx = ClipFxState(presetName = "Old Man", lowPassHz = 5000f, tremolo = 0.25f)
    ),
    WAVE(
        displayName = "Wave",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Wave", vibrato = 0.65f, vibratoRateHz = 6f)
    ),
    UNDERWATER(
        displayName = "Underwater",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Underwater", lowPassHz = 600f, vibrato = 0.55f, vibratoRateHz = 5f)
    ),
    RADIO(
        displayName = "Radio",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Radio", highPassHz = 300f, lowPassHz = 3400f)
    ),
    WALKIE_TALKIE(
        displayName = "Walkie-talkie",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Walkie-talkie", highPassHz = 400f, lowPassHz = 3000f, distortion = 0.20f)
    ),
    MEGAPHONE(
        displayName = "Megaphone",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Megaphone", highPassHz = 500f, lowPassHz = 4000f, distortion = 0.30f)
    ),
    CAVE(
        displayName = "Cave",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Cave", reverb = 0.70f, echo = 0.45f)
    ),
    HALL(
        displayName = "Hall",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Hall", reverb = 0.40f)
    ),
    NARRATOR(
        displayName = "Narrator/Trailer",
        pitchSemitones = -2f,
        eqBands = listOf(0f, 0f, 0f, 0f, 0f, 0f, 2.5f, 3.0f, 0f, 0f),
        fx = ClipFxState(presetName = "Narrator/Trailer", bassBoostDb = 4f, compressorEnabled = true)
    ),
    CLEAR_VOICE(
        displayName = "Clear Voice",
        pitchSemitones = 0f,
        eqBands = listOf(0f, 0f, 0f, 0f, 0f, 0f, 2.0f, 3.0f, 1.5f, 0f),
        fx = ClipFxState(presetName = "Clear Voice", highPassHz = 80f, compressorEnabled = true)
    ),
    BASS_BOOST(
        displayName = "Bass Boost",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Bass Boost", bassBoostDb = 8f)
    ),
    TREBLE_BOOST(
        displayName = "Treble Boost",
        pitchSemitones = 0f,
        fx = ClipFxState(presetName = "Treble Boost", trebleBoostDb = 8f)
    )
}

data class AudioSpeedChangeResult(
    val clip: AudioClipItem,
    val clampedByOverlap: Boolean
)

object AudioFxEngine {

    fun applyPreset(clip: AudioClipItem, preset: VoiceFxPreset): AudioClipItem {
        return clip.copy(
            pitchSemitones = preset.pitchSemitones,
            eqBands = preset.eqBands.toList(),
            fx = preset.fx,
            voicePreset = preset.displayName
        )
    }

    fun applyPreset(clip: VideoClipItem, preset: VoiceFxPreset): VideoClipItem {
        return clip.copy(
            pitchSemitones = preset.pitchSemitones,
            eqBands = preset.eqBands.toList(),
            fx = preset.fx,
            preset = preset.displayName
        )
    }

    /**
     * Copies pitch, 10-band EQ, speed, keepPitch, and FX state from [source] to all RECORD clips.
     */
    fun applyFxToAllRecordings(
        audioClips: List<AudioClipItem>,
        source: AudioClipItem
    ): List<AudioClipItem> {
        return audioClips.map { c ->
            if (c.kind == ClipKind.RECORD) {
                c.copy(
                    pitchSemitones = source.pitchSemitones,
                    eqBands = source.eqBands.toList(),
                    fx = source.fx,
                    voicePreset = source.voicePreset,
                    keepPitch = source.keepPitch
                )
            } else {
                c
            }
        }
    }

    /**
     * Updates audio clip speed (0.1x..4.0x). If slowing down would overlap the next clip on the
     * same track, clamps speed to the minimum safe speed that touches the next clip's startMs.
     */
    fun updateAudioClipSpeed(
        clip: AudioClipItem,
        requestedSpeed: Float,
        allClips: List<AudioClipItem>
    ): AudioSpeedChangeResult {
        val targetSpeed = requestedSpeed.coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED)
        val sourceSpanMs = ((clip.trimEndRatio - clip.trimStartRatio).coerceIn(0.005f, 1f) * clip.durationMs)
        val desiredDurMs = (sourceSpanMs / targetSpeed).toLong().coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)

        val nextNeighborStart = allClips
            .filter { it.id != clip.id && it.laneIndex == clip.laneIndex && it.startMs >= clip.endMs() }
            .minOfOrNull { it.startMs }

        if (nextNeighborStart != null && clip.startMs + desiredDurMs > nextNeighborStart) {
            val maxAllowedDurMs = (nextNeighborStart - clip.startMs).coerceAtLeast(AudioTimelineConstants.MIN_CLIP_DURATION_MS)
            val clampedSpeed = (sourceSpanMs / maxAllowedDurMs.toFloat())
                .coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED)
            return AudioSpeedChangeResult(
                clip = clip.copy(speed = clampedSpeed),
                clampedByOverlap = true
            )
        }
        return AudioSpeedChangeResult(
            clip = clip.copy(speed = targetSpeed),
            clampedByOverlap = false
        )
    }
}
