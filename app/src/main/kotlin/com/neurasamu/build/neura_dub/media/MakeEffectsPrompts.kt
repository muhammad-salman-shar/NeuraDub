package com.neurasamu.build.neura_dub.media

import java.util.Locale

data class EffectPromptCard(
    val id: String,
    val title: String,
    val styleDirection: String
)

object MakeEffectsPrompts {

    val PROMPT_CARDS: List<EffectPromptCard> = listOf(
        EffectPromptCard(
            id = "capcut_collage_cutout",
            title = "CapCut Collage & Cutout",
            styleDirection = "Create a viral CapCut template edit with focus-pull blur_in intro, beat-synced stacked collage_layers PIP cards, an AI subject cutout_reveals black silhouette -> stretch_blur zoom reveal, invert_flash & ghost_echo beat drops, dashed_ring & light_ribbon motion graphics, and warm dark cinematic color grade."
        ),
        EffectPromptCard(
            id = "anime_velocity",
            title = "Anime Velocity Edit",
            styleDirection = "Create a high-energy Anime Velocity edit with smooth_slow_mo speed ramps (0.40x into punchy 1.8x bursts), zoom_burst combo impacts, crisp anime color pop, radial_blur hits, and subtle white beat flashes."
        ),
        EffectPromptCard(
            id = "phonk_beat_shake",
            title = "Phonk Beat-Sync Shake",
            styleDirection = "Create an aggressive Phonk edit locked to audio_beats with strong directional/rotational camera shake, rgb_split & invert_flash spikes, crt_bars glitch hits, high contrast dark vignette, heavy bass_boost audio FX, and punchy zoom hits."
        ),
        EffectPromptCard(
            id = "dark_cinematic",
            title = "Dark Cinematic Grade",
            styleDirection = "Create a moody Dark Cinematic look with deep shadows, cool teal temperature, subtle film grain, dark spotlight subject focus, focus-pull blur_in/blur_out, slow smooth zoom-in camera keyframes, and atmospheric bloom."
        ),
        EffectPromptCard(
            id = "viral_fast_cut",
            title = "Viral Fast-Cut Reel",
            styleDirection = "Create a fast-paced viral reel with beat-synced auto cuts, snappy whip_pan and zoom_through transitions, shockwave_ring motion graphics, vivid clarity boost, and punchy pop-in kinetic hook text."
        ),
        EffectPromptCard(
            id = "sad_slowmo",
            title = "Sad Slow-Mo Aesthetic",
            styleDirection = "Create an emotional slowed-reverb aesthetic with smooth_slow_mo enabled (0.72x speed ramp), faded desaturated film tone, soft rain or dust particles, gentle zoom drift, and slowed_reverb audio FX with smooth fade-in/out."
        ),
        EffectPromptCard(
            id = "glitch_rgb",
            title = "Glitch & RGB Split",
            styleDirection = "Create a cyber Glitch edit combining glitch distortion bursts, vertical crt_bars, chromatic rgb_split pulses, VHS scanlines, glitch_cut transitions, neon subject outline glow, and bold monospace kinetic text."
        ),
        EffectPromptCard(
            id = "3d_zoom_flash",
            title = "3D Zoom Flash",
            styleDirection = "Create a 3D Zoom Flash edit using elastic/bounce scale+rotation camera keyframes, ghost_echo trails, light_leak transitions, radial_blur motion hits, lens_flare accents, and beat-locked flash pulses."
        ),
        EffectPromptCard(
            id = "ai_cartoon_glow",
            title = "AI Cartoon & Glow-Up",
            styleDirection = "Create a stylized AI Cartoon / Glow-Up edit using toon_shade cel-shading, smooth_slow_mo glow-up drop, glow_rays motion graphics, cutout_reveals highlight, and vibrant anime color grading."
        ),
        EffectPromptCard(
            id = "lyrics_kinetic",
            title = "Lyrics Kinetic Text",
            styleDirection = "Create a beat-synced kinetic lyrics layout with rhythmic bold captions using pop, slide_up, and typewriter animations, dark spotlight background blur so text pops cleanly, and subtle embers particles."
        ),
        EffectPromptCard(
            id = "custom_cloner",
            title = "Custom Reference Cloner",
            styleDirection = "Ask me what reference edit, CapCut template, or anime/dubbing style I want to clone (or read my description below), then translate every cut, smooth slow-mo ramp, collage card, cutout silhouette reveal, shader, motion graphic, and text animation into valid NeuraDub v2 JSON."
        )
    )

    fun formatDurationLabel(durationMs: Long): String {
        val sec = (durationMs.coerceAtLeast(1000L) / 1000.0)
        return String.format(Locale.US, "%.1fs", sec)
    }

    fun buildMasterPrompt(
        card: EffectPromptCard,
        videoDurationMs: Long = 15_000L,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        clipCount: Int = 1,
        clipSummary: String = ""
    ): String {
        val safeDurMs = videoDurationMs.coerceAtLeast(1000L)
        val durLabel = formatDurationLabel(safeDurMs)
        val orientation = if (videoHeight >= videoWidth) "Vertical ($videoWidth x $videoHeight)" else "Landscape ($videoWidth x $videoHeight)"
        val clipBreakdownLine = if (clipSummary.isNotBlank()) "- Clip Breakdown: $clipSummary\n" else ""

        return """You are a pro video editor AI generating a single JSON effect preset for the NeuraDub Android Video Engine (schema_version: 2).

USER VIDEO CONTEXT (IMPORTANT - DESIGN TIMINGS TO FIT THIS EXACT LENGTH):
- Total Video Length: $durLabel ($safeDurMs ms) -> Keep all timestamps between 0 and $safeDurMs ms!
- Resolution: $orientation
- Video Clips on Timeline: $clipCount
$clipBreakdownLine
GOAL STYLE: ${card.title}
DIRECTION: ${card.styleDirection}

SMART DIRECTOR WORKFLOW (IMPORTANT):
1. First, review the user's video/photo clip length, speed, and any reference video they share. Give a short, simple 3-4 line **Quick Prep Guide** (in simple Hindi/Urdu/English) telling the user ONLY lightweight prep steps if needed: e.g., how many photos/clips to keep, what photo duration (0.1s-120s) to set, whether default video speed should be sped up or slowed down, or where to add a music beat track.
2. Then immediately output ONE complete, valid NeuraDub v2 JSON code block inside ```json ... ``` that handles all beat-sync cuts, transitions, smooth slow-mo, shaders, collage/cutout reveals, and motion graphics automatically!

OUTPUT RULES:
- Always include "schema_version": 2 and "name" in the JSON block.
- Do NOT ask the user to do heavy manual editing; put all heavy FX, beat sync, speed ramps, and transitions inside the JSON.
- Always include "schema_version": 2 and "name".
- Pace all cuts, keyframes, collage cards, cutout reveals, and transitions cleanly across 0..$safeDurMs ms.
- Engine auto-clamps out-of-range values safely.

NEURADUB ENGINE JSON SCHEMA (v2):
{
  "schema_version": 2,
  "name": "Preset Name",
  "smooth_slow_mo": true,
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
    { "type": "blur_in", "start_ms": 0, "duration_ms": 700, "intensity": 80 },
    { "type": "shake", "start_ms": 0, "duration_ms": 400, "intensity": 60, "speed": 1.5, "sync_to": "audio_beats" }
  ],
  "transitions": [
    { "type": "whip_pan", "at_ms": 1500, "duration_ms": 320, "intensity": 80 }
  ],
  "collage_layers": [
    { "start_ms": 600, "duration_ms": 3200, "frame_ms": 1200, "clip_index": 0, "x": 0.34, "y": 0.38, "width": 0.48, "height": 0.32, "rotation": -4, "anim_in": "blur_in", "anim_out": "fade" }
  ],
  "cutout_reveals": [
    { "start_ms": 4200, "duration_ms": 2200, "frame_ms": 4200, "clip_index": 0, "silhouette_ms": 800, "silhouette_color": "#08080A", "reveal_style": "stretch_blur", "start_scale": 0.92, "end_scale": 1.28, "bg_blur": 55 }
  ],
  "motion_graphics": [
    { "type": "dashed_ring", "start_ms": 5000, "duration_ms": 750, "x": 0.5, "y": 0.5, "size": 0.45, "color": "#FFFFFF", "intensity": 90 },
    { "type": "light_ribbon", "start_ms": 6000, "duration_ms": 650, "color": "#FFFFFF", "intensity": 85 }
  ],
  "color_grade": {
    "preset": "cinematic", "preset_intensity": 75,
    "exposure": 0, "brightness": 0, "contrast": 20, "highlights": 10, "shadows": -15,
    "saturation": 15, "vibrance": 10, "temperature": -10, "tint": 0,
    "sharpen": 25, "clarity": 20, "vignette": 30, "fade": 5, "grain": 12
  },
  "beat_sync": {
    "enabled": true, "threshold": 0.62, "min_gap_ms": 320,
    "auto_cut": false, "zoom_punch": 35, "shake_intensity": 45, "flash_intensity": 30,
    "rgb_split": 25, "invert_flash": 0, "ghost_echo": 30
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
- easing: linear, ease_in, ease_out, ease_in_out, bounce, elastic, expo_out, expo_in, snappy, whip, overshoot (OR custom "cubic_bezier": [x1, y1, x2, y2] e.g. [0.16, 1.0, 0.3, 1.0])
- overlay_layers.type: smoke, film_burn, anime_speedlines, paper_tear, flash_flare, red_eye_flare, light_leak_gold, light_leak_crimson, bokeh_orbs, vignette_pulse, solid_color, gradient_wash | blend_mode: normal, screen, add, overlay, multiply, difference
- sfx_layers.asset: whoosh, whoosh_heavy, whoosh_fast, riser, cinematic_riser, bass_drop, sub_boom, impact_hit, punch_hit, glitch_zap, camera_shutter, tape_stop, heartbeat
- combo_animations.type: slide, slide_left, slide_right, swing, zoom_burst, shake_in, spin, pop
- visual_effects.type: shake, rotational_shake, flash, strobe, defocus, blur_in, blur_out, invert_flash, ghost_echo, stretch_reveal, crt_bars, toon_shade, motion_blur, radial_blur, rgb_split, glitch, bloom, lens_flare, vhs, ripple, embers, dust, rain, snow
- transitions.type: whip_pan, zoom_through, glitch_cut, blur_transition, invert_cut, light_leak, cross_dissolve, slide, luma_fade
- motion_graphics.type: dashed_ring, light_ribbon, shockwave_ring, viewfinder_frame, glow_rays
- collage_layers.anim_in: blur_in, pop, slide_left, slide_right, slide_up
- color_grade.preset: original, vivid, anime, cinematic, warm, cool, moody, golden, noir
- kinetic_texts.font: bold, sans, serif, condensed, mono, display
- kinetic_texts.anim_in/out: none, fade, pop, slide_left, slide_right, slide_up, slide_down, typewriter
- ranges: intensity 0..100, color sliders -100..100, speed 0.20..4.0, scale 0.5..2.5"""
    }

    fun buildStage1AnalyzePrompt(
        videoDurationMs: Long = 15_000L,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        clipCount: Int = 1,
        clipSummary: String = "",
        beatSummary: String = ""
    ): String {
        val safeDurMs = videoDurationMs.coerceAtLeast(1000L)
        val durLabel = formatDurationLabel(safeDurMs)
        val orientation = if (videoHeight >= videoWidth) "Vertical ($videoWidth x $videoHeight)" else "Landscape ($videoWidth x $videoHeight)"
        val clipLine = if (clipSummary.isNotBlank()) "- User Clips Now: $clipSummary\n" else ""
        val beatLine = if (beatSummary.isNotBlank()) "- Audio Beat Map: $beatSummary\n" else ""

        return """You are a Senior Video Edit Analyst (Stage 1 of 2).
Watch the reference video carefully and inspect the user's current timeline info below.
Do NOT output JSON yet. Do NOT force the reference into the user's current length unless asked - suggest the reference's natural length & clip durations first.
STRICT RESTRAINT: Only list effects, cutouts, overlays, and text that ACTUALLY appear in the reference.

Output a crisp **EDIT BLUEPRINT**:
1. **Beat & Rhythm Map**: Exact beat/drop timestamps (ms) and where cuts/impacts hit (align with Detected Audio Beats if provided).
2. **Clip & Photo Timing Plan**: Natural clip/photo durations (0.1s-120s), clip order, trims, and speed/slow-mo/freeze points.
3. **Per-Clip Color & Cutout Stack**: Which clips need adjustment_layers (e.g. bw/bw_red/cinematic), subject_fx_layers, cutouts, or halftone/starfield backdrops.
4. **Motion, Keyframes & Shaders**: Exact zoom/pan/tilt keyframes, transitions, and calibrated visual_effects intensities (30=subtle, 60=punchy, 90=extreme).
5. **Multi-Pass Plan**: Suggest whether to apply in 1 pass or clean Multi-Pass (Pass 1: Structure/Timing, Pass 2: Color/Cutouts, Pass 3: FX/Text).

USER PROJECT CONTEXT:
- Current Timeline Length: $durLabel ($safeDurMs ms)
- Canvas: $orientation
- Clip Count: $clipCount
${clipLine}${beatLine}
After giving this Blueprint, tell the user: 'Ready for Stage 2 - copy Prompt 2 to generate the NeuraDub v3 JSON edit.'""".trimIndent()
    }

    fun buildStage2JsonPrompt(
        card: EffectPromptCard,
        videoDurationMs: Long = 15_000L,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        clipCount: Int = 1,
        clipSummary: String = "",
        beatSummary: String = ""
    ): String {
        val basePrompt = buildMasterPrompt(
            card = card,
            videoDurationMs = videoDurationMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            clipCount = clipCount,
            clipSummary = clipSummary
        )
        val registryBlock = CapabilityRegistry.buildRegistryPromptBlock()
        val beatBlock = if (beatSummary.isNotBlank()) {
            "DETECTED AUDIO BEAT MAP (USE THESE EXACT MILLISECONDS FOR SURGICAL SYNC):\n$beatSummary\n"
        } else {
            ""
        }
        return """$basePrompt

$beatBlock
$registryBlock

ZERO-TOUCH FULL CONTROL & MULTI-PASS REQUIREMENT:
- Set "schema_version": 3 and "mode": "replace" (or "merge" / "patch" if building on an existing pass).
- Use "timeline_ops" to set exact photo durations (0.1s-120s), trims, splits, speed, order, and transitions so the user does NOT have to touch the timeline.
- Use "adjustment_layers" and "subject_fx_layers" (with "clip_index" or "start_ms"/"duration_ms") for per-clip color & subject FX.
- Use "cubic_bezier": [x1, y1, x2, y2] on speed_ramps/camera_keyframes for authentic CapCut graph velocity/whip-zoom physics.
- Use "overlay_layers" (with blend_mode: screen/add/overlay/multiply/difference) and "sfx_layers" (whoosh, riser, bass_drop, impact_hit, glitch_zap) wherever they genuinely match the reference.
- Leave unused arrays empty []. Return ONE valid JSON object inside ```json ... ```.""".trimIndent()
    }
}
