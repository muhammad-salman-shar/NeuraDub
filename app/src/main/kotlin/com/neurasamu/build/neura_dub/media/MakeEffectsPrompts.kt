package com.neurasamu.build.neura_dub.media

data class EffectPromptCard(
    val id: String,
    val title: String,
    val styleDirection: String
)

object MakeEffectsPrompts {

    val PROMPT_CARDS: List<EffectPromptCard> = listOf(
        EffectPromptCard(
            id = "anime_velocity",
            title = "Anime Velocity Edit",
            styleDirection = "Create a high-energy Anime Velocity edit with beat-synced speed ramps (slow 0.45x into punchy 1.8x bursts), zoom_burst combo impacts, crisp anime color pop, radial_blur hits, and subtle white beat flashes."
        ),
        EffectPromptCard(
            id = "phonk_beat_shake",
            title = "Phonk Beat-Sync Shake",
            styleDirection = "Create an aggressive Phonk edit locked to audio_beats with strong directional/rotational camera shake, rgb_split aberration spikes, high contrast dark vignette, heavy bass_boost audio FX, and punchy zoom hits."
        ),
        EffectPromptCard(
            id = "dark_cinematic",
            title = "Dark Cinematic Grade",
            styleDirection = "Create a moody Dark Cinematic look with deep shadows, cool teal temperature, subtle film grain, dark spotlight subject focus, slow smooth zoom-in camera keyframes, cross_dissolve transitions, and atmospheric bloom."
        ),
        EffectPromptCard(
            id = "viral_fast_cut",
            title = "Viral Fast-Cut Reel",
            styleDirection = "Create a fast-paced viral reel with beat-synced auto cuts, snappy whip_pan and zoom_through transitions, vivid clarity/sharpen boost, and punchy pop-in kinetic hook text at the top and bottom."
        ),
        EffectPromptCard(
            id = "sad_slowmo",
            title = "Sad Slow-Mo Aesthetic",
            styleDirection = "Create an emotional slowed-reverb aesthetic with smooth slow-motion speed ramp (0.75x), faded desaturated film tone, soft rain or dust particles, gentle zoom drift, and slowed_reverb audio FX with smooth fade-in/out."
        ),
        EffectPromptCard(
            id = "glitch_rgb",
            title = "Glitch & RGB Split",
            styleDirection = "Create a cyber Glitch edit combining glitch distortion bursts, chromatic rgb_split pulses, VHS scanlines, glitch_cut transitions, neon subject outline glow, and bold monospace kinetic text."
        ),
        EffectPromptCard(
            id = "3d_zoom_flash",
            title = "3D Zoom Flash",
            styleDirection = "Create a 3D Zoom Flash edit using elastic/bounce scale+rotation camera keyframes, light_leak transitions, radial_blur motion hits, lens_flare accents, and beat-locked white flash pulses."
        ),
        EffectPromptCard(
            id = "clean_doc",
            title = "Clean Documentary Polish",
            styleDirection = "Create a broadcast-ready documentary look with balanced exposure, natural warmth, gentle clarity and sharpen, subtle vignette, smooth slow Ken Burns camera zoom keyframes, and clean lower-third title text."
        ),
        EffectPromptCard(
            id = "lyrics_kinetic",
            title = "Lyrics Kinetic Text",
            styleDirection = "Create a beat-synced kinetic lyrics layout with 5 rhythmic bold captions using pop, slide_up, and typewriter animations, dark spotlight background blur so text pops cleanly, and subtle embers particles."
        ),
        EffectPromptCard(
            id = "custom_cloner",
            title = "Custom Reference Cloner",
            styleDirection = "Ask me what reference edit, viral reel, or anime/dubbing style I want to clone (or read my description below), then translate every cut, zoom, shake, color grade, transition, beat sync, and text animation into valid NeuraDub JSON."
        )
    )

    fun buildMasterPrompt(card: EffectPromptCard): String {
        return """You are a pro video editor AI generating a single JSON effect preset for the NeuraDub Android Video Engine (schema_version: 1).

GOAL STYLE: ${card.title}
DIRECTION: ${card.styleDirection}

OUTPUT RULES:
- Return ONLY one valid JSON object (no extra explanation outside JSON unless asking a quick question for Custom Reference Cloner).
- Always include "schema_version": 1 and "name".
- You have creative freedom to combine any modules below and fine-tune timings/values to match the user's request. Keep values within safe ranges (engine auto-clamps out-of-range values).

NEURADUB ENGINE JSON SCHEMA (v1):
{
  "schema_version": 1,
  "name": "Preset Name",
  "cuts": [{ "timestamp_ms": 1500 }],
  "speed_ramps": [{ "time_ms": 0, "speed": 1.0, "easing": "ease_in_out" }],
  "freeze_frames": [{ "timestamp_ms": 2000, "hold_ms": 500 }],
  "camera_keyframes": [
    { "time_ms": 0, "scale": 1.0, "pan_x": 0.0, "pan_y": 0.0, "rotation": 0.0, "tilt": 0.0, "easing": "ease_out" }
  ],
  "combo_animations": [
    { "type": "zoom_burst", "phase": "combo", "start_ms": 0, "duration_ms": 450, "intensity": 70 }
  ],
  "visual_effects": [
    { "type": "shake", "start_ms": 0, "duration_ms": 400, "intensity": 60, "speed": 1.5, "sync_to": "audio_beats" }
  ],
  "transitions": [
    { "type": "whip_pan", "at_ms": 1500, "duration_ms": 320, "intensity": 80 }
  ],
  "color_grade": {
    "preset": "cinematic",
    "preset_intensity": 75,
    "exposure": 0, "brightness": 0, "contrast": 20, "highlights": 10, "shadows": -15,
    "saturation": 15, "vibrance": 10, "temperature": -10, "tint": 0,
    "sharpen": 25, "clarity": 20, "vignette": 30, "fade": 5, "grain": 12
  },
  "beat_sync": {
    "enabled": true, "threshold": 0.62, "min_gap_ms": 320,
    "auto_cut": false, "zoom_punch": 35, "shake_intensity": 45, "flash_intensity": 30, "rgb_split": 25
  },
  "subject_fx": {
    "enabled": false, "bg_blur": 0, "dark_spotlight": 25, "neon_outline": 0, "neon_color": "#00E5FF", "subject_glow": 0
  },
  "kinetic_texts": [
    { "text": "HOOK LINE", "start_ms": 300, "duration_ms": 1600, "beat_index": 0, "x": 0.5, "y": 0.78, "font": "bold", "size": 28, "color": "#FFFFFF", "border_color": "#000000", "anim_in": "pop", "anim_out": "fade" }
  ],
  "audio_fx": {
    "bass_boost": 30, "treble_boost": 10, "reverb": 15, "slowed_reverb": false, "speed": 1.0, "pitch": 0, "fade_in_ms": 200, "fade_out_ms": 300
  }
}

SUPPORTED TOKENS:
- easing: linear, ease_in, ease_out, ease_in_out, bounce, elastic
- combo_animations.type: slide, slide_left, slide_right, swing, zoom_burst, shake_in, spin, pop
- visual_effects.type: shake, rotational_shake, flash, strobe, motion_blur, radial_blur, rgb_split, glitch, bloom, lens_flare, vhs, ripple, embers, dust, rain, snow
- transitions.type: whip_pan, zoom_through, glitch_cut, light_leak, cross_dissolve, slide, luma_fade
- color_grade.preset: original, vivid, anime, cinematic, warm, cool, moody, golden, noir
- kinetic_texts.font: bold, sans, serif, condensed, mono, display
- kinetic_texts.anim_in/out: none, fade, pop, slide_left, slide_right, slide_up, slide_down, typewriter
- ranges: intensity 0..100, color sliders -100..100, speed 0.25..4.0, scale 0.5..2.5"""
    }
}
