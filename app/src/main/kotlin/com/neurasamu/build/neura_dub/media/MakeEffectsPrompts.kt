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
            styleDirection = "Create a viral CapCut template edit with focus-pull blur_in intro, beat-synced stacked collage_layers PIP cards, an AI subject cutout_reveals black silhouette -> stretch_blur zoom reveal, behind_subject 3D depth text, invert_flash & ghost_echo beat drops, dashed_ring & light_ribbon motion graphics, whoosh/impact SFX, and warm dark cinematic color grade."
        ),
        EffectPromptCard(
            id = "anime_velocity",
            title = "Anime Velocity Edit",
            styleDirection = "Create a high-energy Anime Velocity edit with smooth_slow_mo speed ramps using cubic_bezier whip/expo_out graphs (0.40x into punchy 1.8x bursts), anime_speedlines Screen overlay, red_eye_flare Add glow, directional motion_blur, radial_blur hits, riser + bass_drop SFX, and crisp anime color pop."
        ),
        EffectPromptCard(
            id = "phonk_beat_shake",
            title = "Phonk Beat-Sync Shake",
            styleDirection = "Create an aggressive Phonk edit locked to audio_beats with strong parameterized X/Y camera shake (x_amp/y_amp), rgb_split & invert_flash spikes, crt_bars glitch hits (slice_size), lowpass_sweep muffled intro opening on the drop, bass_drop + punch_hit SFX, high contrast dark vignette, and punchy bezier zoom hits."
        ),
        EffectPromptCard(
            id = "dark_cinematic",
            title = "Dark Cinematic Grade",
            styleDirection = "Create a moody Dark Cinematic look with per-clip adjustment_layers, deep shadows, cool teal temperature, subtle film grain, cinematic split mask bars, smoke Screen overlay, dark spotlight subject focus, focus-pull blur_in/blur_out, slow smooth bezier zoom-in camera keyframes, and atmospheric bloom."
        ),
        EffectPromptCard(
            id = "viral_fast_cut",
            title = "Viral Fast-Cut Reel",
            styleDirection = "Create a fast-paced viral reel with beat-synced cuts, snappy whip_pan and zoom_through transitions, paper_tear & flash_flare overlays, whoosh_fast & camera_shutter SFX, shockwave_ring motion graphics, vivid clarity boost, and punchy pop-in kinetic hook text."
        ),
        EffectPromptCard(
            id = "sad_slowmo",
            title = "Sad Slow-Mo Aesthetic",
            styleDirection = "Create an emotional slowed-reverb aesthetic with smooth_slow_mo enabled (0.72x speed ramp), muffled lowpass_sweep underwater buildup, faded desaturated film tone, soft rain or dust particles, bokeh_orbs Screen overlay, gentle zoom drift, and slowed_reverb audio FX with smooth fade-in/out."
        ),
        EffectPromptCard(
            id = "glitch_rgb",
            title = "Glitch & RGB Split",
            styleDirection = "Create a cyber Glitch edit combining parameterized glitch bursts (slice_size & rgb_offset), vertical crt_bars, chromatic rgb_split pulses, VHS scanlines, glitch_cut transitions, glitch_zap SFX, neon subject outline glow, and bold monospace kinetic text."
        ),
        EffectPromptCard(
            id = "3d_zoom_flash",
            title = "3D Zoom Flash",
            styleDirection = "Create a 3D Zoom Flash edit using overshoot/snappy cubic_bezier scale+rotation camera keyframes, ghost_echo trails, film_burn & light_leak_gold Add/Screen overlays, directional motion_blur hits, lens_flare accents, whoosh/impact SFX, and beat-locked flash pulses."
        ),
        EffectPromptCard(
            id = "ai_cartoon_glow",
            title = "AI Cartoon & Glow-Up",
            styleDirection = "Create a stylized AI Cartoon / Glow-Up edit using toon_shade cel-shading, smooth_slow_mo glow-up drop, glow_rays motion graphics, cutout_reveals highlight with behind_subject depth title, and vibrant anime color grading."
        ),
        EffectPromptCard(
            id = "lyrics_kinetic",
            title = "Lyrics Kinetic Text",
            styleDirection = "Create a beat-synced kinetic lyrics layout with rhythmic bold captions (including behind_subject depth headlines where cutouts exist) using pop, slide_up, and typewriter animations, dark spotlight background blur so text pops cleanly, and subtle embers particles."
        ),
        EffectPromptCard(
            id = "custom_cloner",
            title = "Custom Reference Cloner",
            styleDirection = "Clone the user's exact reference edit, CapCut template, or anime/dubbing style with surgical precision using NeuraDub v3 JSON — translating only the canvas_ops, timeline_ops, audio_ops, bezier speed/camera graphs, per-clip adjustment_layers, masks, blend-mode overlays, cutouts, depth text, muffled audio sweeps, and SFX that genuinely appear in the reference."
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
        clipSummary: String = "",
        canvasSummary: String = "",
        audioSummary: String = "",
        safeZoneSummary: String = ""
    ): String {
        val safeDurMs = videoDurationMs.coerceAtLeast(1000L)
        val durLabel = formatDurationLabel(safeDurMs)
        val orientation = if (canvasSummary.isNotBlank()) {
            canvasSummary
        } else if (videoHeight >= videoWidth) {
            "Vertical ($videoWidth x $videoHeight)"
        } else {
            "Landscape ($videoWidth x $videoHeight)"
        }
        val clipBreakdownLine = if (clipSummary.isNotBlank()) "- Video Clips: $clipSummary\n" else ""
        val audioBreakdownLine = if (audioSummary.isNotBlank()) "- Imported Audio Tracks: $audioSummary\n" else "- Imported Audio Tracks: None\n"
        val safeZoneLine = if (safeZoneSummary.isNotBlank()) {
            "- Safe Text Zone: $safeZoneSummary\n"
        } else {
            "- Safe Text Zone: x in 0.08..0.92, y in 0.08..0.92 (use max_width_ratio 0.72..0.88 for clean word-wrap)\n"
        }

        return """You are a Senior Video Editor AI generating a surgical JSON preset for the NeuraDub Android Video Engine (schema_version: 3).

LIVE REAL-TIME PROJECT CONTEXT (EXACT STATE RIGHT NOW):
- Effective Timeline Span: $durLabel ($safeDurMs ms)
- Active Canvas & Resolution: $orientation
- Video Clip Count: $clipCount
${clipBreakdownLine}${audioBreakdownLine}${safeZoneLine}- AI FULL-CONTROL CONFIRMED: You HAVE direct control over `canvas_ops` (aspect ratio, green screen/solid color bg, fit/fill/crop), `timeline_ops` (extend photo up to 600s, split, trim, delete_range_ms), `audio_ops` (split/trim/delete_audio_range/shift/sync_video_to_audio_duration), and full-timeline `kinetic_texts` (sequential captions auto-packed on Lane 0) & `sfx_layers` (all timestamps are evaluated AFTER timeline_ops & audio_ops).

GOAL STYLE: ${card.title}
DIRECTION: ${card.styleDirection}

STRICT RESTRAINT & PACING RULES (CRITICAL):
1. NO FORCED LENGTH LOCK: If an imported voiceover/audio track is longer than the photo/video clip, use `audio_ops: [{"op": "sync_video_to_audio_duration"}]` or `timeline_ops: [{"op": "set_photo_duration", "clip_index": 0, "duration_ms": ...}]` FIRST — all text, SFX, and FX timestamps will automatically resolve against the NEW extended duration.
2. STRICT RESTRAINT: NEVER hallucinate or spam extra effects, cutouts, overlays, masks, or text that do NOT appear in the reference/request. Keep unused JSON arrays completely empty `[]`.
3. MULTI-PASS READY: Support `"mode": "replace"` (fresh edit), `"mode": "merge"` (stack new layers on top without breaking previous passes), or `"mode": "patch"` (update/remove specific items using `"id"` and `"delete_ids"`).
4. ENGINE CALIBRATION: Visual effect intensities (0..100): 25-35 = subtle/clean, 50-65 = punchy/pro, 80-95 = extreme/heavy.
5. Output a brief 2-3 line Quick Note (Hindi/Urdu/English) only if prep is needed, then output ONE valid NeuraDub v3 JSON block inside ```json ... ```.

NEURADUB ENGINE JSON SCHEMA (v3):
{
  "schema_version": 3,
  "mode": "replace",
  "delete_ids": [],
  "name": "Preset Name",
  "smooth_slow_mo": false,
  "canvas_ops": { "aspect_ratio": "16:9", "background_fill": "black", "bg_color": "#000000", "fit_mode": "fill" },
  "timeline_ops": [
    { "op": "set_photo_duration", "clip_index": 0, "duration_ms": 1200 },
    { "op": "delete_range_ms", "start_ms": 4000, "end_ms": 4800 }
  ],
  "audio_ops": [
    { "op": "sync_video_to_audio_duration" },
    { "op": "delete_audio_range", "clip_index": 0, "start_ms": 5000, "end_ms": 5600, "ripple": true }
  ],
  "cuts": [{ "timestamp_ms": 1500 }],
  "speed_ramps": [
    { "time_ms": 0, "speed": 1.0, "easing": "whip", "cubic_bezier": [0.85, 0.0, 0.15, 1.0] }
  ],
  "freeze_frames": [{ "timestamp_ms": 2000, "hold_ms": 500 }],
  "camera_keyframes": [
    { "id": "kf_0", "time_ms": 0, "scale": 1.0, "pan_x": 0.0, "pan_y": 0.0, "rotation": 0.0, "tilt": 0.0, "easing": "expo_out", "cubic_bezier": [0.16, 1.0, 0.30, 1.0] }
  ],
  "combo_animations": [
    { "id": "cb_0", "type": "zoom_burst", "phase": "combo", "start_ms": 0, "duration_ms": 450, "intensity": 60 }
  ],
  "visual_effects": [
    { "id": "fx_blur", "type": "motion_blur", "start_ms": 0, "duration_ms": 450, "intensity": 55, "angle_deg": 0 },
    { "id": "fx_shk", "type": "shake", "start_ms": 1200, "duration_ms": 380, "intensity": 55, "speed": 1.4, "x_amp": 1.2, "y_amp": 0.6 },
    { "id": "fx_gl", "type": "glitch", "start_ms": 1500, "duration_ms": 300, "intensity": 60, "slice_size": 0.8, "rgb_offset": 1.3 }
  ],
  "transitions": [
    { "id": "tr_0", "type": "whip_pan", "at_ms": 1500, "duration_ms": 320, "intensity": 80 }
  ],
  "adjustment_layers": [
    { "id": "adj_c1", "clip_index": 0, "start_ms": 0, "duration_ms": 2000, "opacity": 1.0, "selective_color": "none", "contrast": 20, "saturation": 10, "temperature": -10, "vignette": 25 }
  ],
  "subject_fx_layers": [
    { "id": "sub_c1", "clip_index": 0, "start_ms": 0, "duration_ms": 2000, "bg_blur": 0.35, "dark_spotlight": 0.25, "neon_outline": 0.0, "neon_color": "#00E5FF", "subject_glow": 0.2 }
  ],
  "overlay_layers": [
    { "id": "ov_0", "type": "film_burn", "blend_mode": "screen", "clip_index": -1, "start_ms": 1350, "duration_ms": 700, "opacity": 0.78, "fade_in_ms": 120, "fade_out_ms": 180, "x": 0.5, "y": 0.5, "scale": 1.0, "speed": 1.0, "color": "#FF7722", "sync_to_beats": false }
  ],
  "mask_layers": [
    { "id": "mask_0", "shape": "split", "clip_index": -1, "start_ms": 0, "duration_ms": 2500, "x": 0.5, "y": 0.5, "width": 0.85, "height": 0.72, "rotation_deg": 0, "feather": 0.06, "corner_radius": 0.0, "invert": false, "opacity": 1.0, "bg_color": "#000000" }
  ],
  "collage_layers": [],
  "cutout_reveals": [],
  "motion_graphics": [],
  "kinetic_texts": [
    { "id": "txt_0", "text": "HOOK LINE", "start_ms": 300, "duration_ms": 1600, "beat_index": -1, "x": 0.5, "y": 0.80, "max_width_ratio": 0.82, "alignment": "center", "font": "bold", "size": 28, "color": "#FFFFFF", "border_color": "#000000", "anim_in": "pop", "anim_out": "fade", "z_order": "front" }
  ],
  "sfx_layers": [
    { "id": "sfx_0", "asset": "whoosh", "start_ms": 1350, "duration_ms": 550, "volume": 0.85, "pitch": 0, "beat_index": -1 }
  ],
  "audio_automation": [
    { "id": "aud_muf", "type": "lowpass_sweep", "start_ms": 0, "duration_ms": 1400, "start_cutoff_hz": 380, "end_cutoff_hz": 18500, "start_volume": 0.9, "end_volume": 1.0, "easing": "expo_in" }
  ],
  "color_grade": { "preset": "original", "preset_intensity": 0 },
  "beat_sync": { "enabled": false },
  "subject_fx": { "enabled": false },
  "audio_fx": { "bass_boost": 0, "reverb": 0, "slowed_reverb": false, "speed": 1.0, "pitch": 0 }
}

SUPPORTED TOKENS (v3 FULL ENGINE):
- mode: replace, merge, patch (with unique "id" on items & optional "delete_ids": ["id1"])
- canvas_ops: aspect_ratio (16:9|9:16|1:1|4:5|3:4|4:3|2.35:1|original), background_fill (solid_color|blur|black), bg_color (#RRGGBB e.g. #00FF00), fit_mode (fit|fill|crop)
- timeline_ops.op: set_photo_duration, apply_all_photo_duration, trim_clip, split_at_ms, delete_clip_index, delete_range_ms, duplicate_clip_index, reorder_clips, set_clip_speed, set_clip_transition, apply_all_transitions, set_clip_volume
- audio_ops.op: split_audio_at_ms, trim_audio, delete_audio_range, shift_audio_start_ms, set_audio_volume, set_audio_speed, sync_video_to_audio_duration
- easing: linear, ease_in, ease_out, ease_in_out, bounce, elastic, expo_out, expo_in, snappy, whip, overshoot (OR custom "cubic_bezier": [x1, y1, x2, y2])
- combo_animations.type: slide, slide_left, slide_right, swing, zoom_burst, shake_in, spin, pop
- visual_effects.type: shake (x_amp, y_amp), rotational_shake, flash, strobe, defocus, blur_in, blur_out, invert_flash, ghost_echo, stretch_reveal, crt_bars, toon_shade, motion_blur (angle_deg), radial_blur, rgb_split (rgb_offset), glitch (slice_size, rgb_offset), bloom, lens_flare, vhs, ripple, embers, dust, rain, snow, halftone, starfield, red_light_leak
- transitions.type: whip_pan, zoom_through, glitch_cut, blur_transition, invert_cut, light_leak, red_light_leak, filmstrip_roll, cross_dissolve, slide, luma_fade
- adjustment_layers.selective_color: none, bw, bw_red, bw_blue, bw_gold
- overlay_layers.type: smoke, film_burn, anime_speedlines, paper_tear, flash_flare, red_eye_flare, light_leak_gold, light_leak_crimson, bokeh_orbs, vignette_pulse, solid_color, gradient_wash | blend_mode: normal, screen, add, overlay, multiply, difference
- mask_layers.shape: circle, rect, linear, split (with feather 0..1, invert bool, rotation_deg, corner_radius)
- sfx_layers.asset: whoosh, whoosh_heavy, whoosh_fast, riser, cinematic_riser, bass_drop, sub_boom, impact_hit, punch_hit, glitch_zap, camera_shutter, tape_stop, heartbeat
- audio_automation.type: lowpass_sweep (muffled underwater buildup: start_cutoff_hz -> end_cutoff_hz), volume_ramp (start_volume -> end_volume)
- motion_graphics.type: dashed_ring, light_ribbon, shockwave_ring, viewfinder_frame, glow_rays
- collage_layers.anim_in: blur_in, pop, slide_left, slide_right, slide_up
- color_grade.preset: original, vivid, anime, cinematic, warm, cool, moody, golden, noir
- kinetic_texts.font: bold, sans, serif, condensed, mono, display | alignment: left, center, right | max_width_ratio: 0.30..0.95 | z_order: front, behind_subject
- kinetic_texts.anim_in/out: none, fade, pop, slide_left, slide_right, slide_up, slide_down, typewriter
- ranges: intensity 0..100, color sliders -100..100, speed 0.20..4.0, scale 0.5..2.6"""
    }

    fun buildStage1AnalyzePrompt(
        videoDurationMs: Long = 15_000L,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        clipCount: Int = 1,
        clipSummary: String = "",
        beatSummary: String = "",
        canvasSummary: String = "",
        audioSummary: String = "",
        safeZoneSummary: String = ""
    ): String {
        val safeDurMs = videoDurationMs.coerceAtLeast(1000L)
        val durLabel = formatDurationLabel(safeDurMs)
        val orientation = if (canvasSummary.isNotBlank()) canvasSummary else if (videoHeight >= videoWidth) "Vertical ($videoWidth x $videoHeight)" else "Landscape ($videoWidth x $videoHeight)"
        val clipLine = if (clipSummary.isNotBlank()) "- Video Clips Now: $clipSummary\n" else ""
        val audioLine = if (audioSummary.isNotBlank()) "- Imported Audio Tracks: $audioSummary\n" else "- Imported Audio Tracks: None\n"
        val safeLine = if (safeZoneSummary.isNotBlank()) "- Safe Text Zone: $safeZoneSummary\n" else ""
        val beatLine = if (beatSummary.isNotBlank()) "- Audio Beat Map: $beatSummary\n" else ""

        return """You are a Senior Video Edit Analyst (Stage 1 of 2 — NeuraDub v3).
Watch the reference video carefully and inspect the user's LIVE project state below.
Do NOT output JSON yet. Do NOT force the reference into the user's current photo/clip length — you have full `canvas_ops`, `timeline_ops`, and `audio_ops` control (including `sync_video_to_audio_duration`).
STRICT RESTRAINT: Only list effects, overlays, masks, cutouts, SFX, audio sweeps, and text that ACTUALLY appear in the reference.

Output a crisp **EDIT BLUEPRINT**:
1. **Canvas, Audio & Rhythm Map**: Target aspect ratio/bg/fit (`canvas_ops`), voiceover trims/pause cuts (`audio_ops`), and beat/drop timestamps (ms).
2. **Clip, Speed & Bezier Graph Plan**: Natural clip/photo durations (0.1s-600s), trims, `delete_range_ms`, speed ramps with cubic_bezier curves.
3. **Per-Clip Color, Masks & Cutouts**: Which clips need `adjustment_layers`, `subject_fx_layers`, parametric `mask_layers`, or `cutout_reveals` + `behind_subject` 3D depth text.
4. **Parameterized Shaders, Overlays, Captions & Audio**: Directional `motion_blur` angles, X/Y shake amps, glitch `slice_size`, blend-mode `overlay_layers`, sequential Lane-0 `kinetic_texts` (with `max_width_ratio`), offline `sfx_layers`, and `lowpass_sweep` muffled buildups.
5. **Multi-Pass Plan**: Suggest whether to apply in 1 pass or clean Multi-Pass (Pass 1: Canvas/Timeline/Audio/Timing, Pass 2: Color/Masks/Cutouts, Pass 3: Shaders/Overlays/Text/SFX).

LIVE REAL-TIME PROJECT CONTEXT:
- Effective Timeline Span: $durLabel ($safeDurMs ms)
- Active Canvas: $orientation
- Clip Count: $clipCount
${clipLine}${audioLine}${safeLine}${beatLine}
After giving this Blueprint, tell the user: 'Ready for Stage 2 — copy Prompt 2 to generate the NeuraDub v3 JSON edit.'""".trimIndent()
    }

    fun buildStage2JsonPrompt(
        card: EffectPromptCard,
        videoDurationMs: Long = 15_000L,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        clipCount: Int = 1,
        clipSummary: String = "",
        beatSummary: String = "",
        canvasSummary: String = "",
        audioSummary: String = "",
        safeZoneSummary: String = ""
    ): String {
        val basePrompt = buildMasterPrompt(
            card = card,
            videoDurationMs = videoDurationMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            clipCount = clipCount,
            clipSummary = clipSummary,
            canvasSummary = canvasSummary,
            audioSummary = audioSummary,
            safeZoneSummary = safeZoneSummary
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
- Use "canvas_ops" for aspect ratio, solid color/green-screen bg, or fit/fill/crop framing.
- Use "timeline_ops" (up to 600s photo duration, trims, splits, delete_range_ms) and "audio_ops" (split/trim/delete_audio_range/shift/sync_video_to_audio_duration) FIRST — timestamps of texts, SFX, and effects resolve against the NEW duration automatically.
- Sequential non-overlapping "kinetic_texts" pack horizontally on Lane 0 automatically; always set "max_width_ratio" (0.72..0.88) and stay inside the Safe Text Zone.
- Use "adjustment_layers", "subject_fx_layers", "mask_layers", "cubic_bezier", parameterized "visual_effects", blend-mode "overlay_layers", "sfx_layers", and "audio_automation" ONLY where they genuinely match the reference.
- Leave unused arrays empty []. Return ONE valid JSON object inside ```json ... ```.""".trimIndent()
    }
}
