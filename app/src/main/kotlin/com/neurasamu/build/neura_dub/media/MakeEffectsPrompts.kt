package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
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
            id = "ai_full_control",
            title = "AI Studio (Full Control)",
            styleDirection = "Act as a full-control NeuraDub v4 video editor & motion director. Adapt completely to whatever the user asks — a tiny tweak, a custom creative edit, or matching a reference video — using any needed engine controls (canvas, timeline, audio, camera, speed ramps, color/HSL/curves/LUT, shaders, transitions, masks, overlays, cutouts, PiP, text, SFX, tracking, or pre-comp bake). Add ONLY what fits the user's request or reference, with zero unnecessary extras."
        ),
        EffectPromptCard(
            id = "reference_cloner",
            title = "Reference Cloner",
            styleDirection = "Clone any reference video frame-accurately OR direct original pro edits from scratch using 100% full NeuraDub v4 app control and strict Zero-Preset procedural creation."
        )
    )

    val FULL_CONTROL_CARD: EffectPromptCard
        get() = PROMPT_CARDS.firstOrNull { it.id == "ai_full_control" } ?: PROMPT_CARDS.last()

    val REFERENCE_CLONER_CARD: EffectPromptCard
        get() = PROMPT_CARDS.firstOrNull { it.id == "reference_cloner" } ?: FULL_CONTROL_CARD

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
        safeZoneSummary: String = "",
        beatSummary: String = ""
    ): String {
        val base = buildMasterPromptCore(
            card = card,
            videoDurationMs = videoDurationMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            clipCount = clipCount,
            clipSummary = clipSummary,
            canvasSummary = canvasSummary,
            audioSummary = audioSummary,
            safeZoneSummary = safeZoneSummary,
            beatSummary = beatSummary
        )
        return base + "\n\n" + StudioContractRegistry.buildAutoContractAddendum()
    }

    private fun buildMasterPromptCore(
        card: EffectPromptCard,
        videoDurationMs: Long = 15_000L,
        videoWidth: Int = 1080,
        videoHeight: Int = 1920,
        clipCount: Int = 1,
        clipSummary: String = "",
        canvasSummary: String = "",
        audioSummary: String = "",
        safeZoneSummary: String = "",
        beatSummary: String = ""
    ): String {
        val safeDurMs = videoDurationMs.coerceAtLeast(1000L)
        val durLabel = formatDurationLabel(safeDurMs)
        val canvasLine = if (canvasSummary.isNotBlank()) {
            canvasSummary
        } else if (videoHeight >= videoWidth) {
            "Vertical (${videoWidth}x${videoHeight}) | fit=fill | bg=black"
        } else {
            "Landscape (${videoWidth}x${videoHeight}) | fit=fill | bg=black"
        }
        val clipsText = clipSummary.ifBlank { "[0] Video start=0ms dur=${safeDurMs}ms (${videoWidth}x${videoHeight})" }
        val audioText = audioSummary.ifBlank { "None" }
        val safeText = safeZoneSummary.ifBlank { "x in 0.08..0.92, y in 0.08..0.92 | max_width_ratio: 0.72..0.88" }
        val beatLine = if (beatSummary.isNotBlank() && audioSummary.isNotBlank()) {
            beatSummary
        } else {
            "None — create your own pacing and rhythm via cuts, curves, and SFX."
        }

        val editingMandateBlock = if (card.id == "ai_full_control") {
            """=== FULL APP-CONTROL EDITING MODE (FLEXIBLE DIRECTOR) ===
Role: ${card.title} — ${card.styleDirection}
You have direct end-to-end control over the entire SaMuDub / NeuraDub v4 editing engine (canvas, cuts/trim/reorder/reverse/slow-mo, audio tracks, 3D camera & bezier graphs, per-clip color/HSL/curves/LUT, shaders, procedural transitions, masks, GPU blend overlays, cutouts, PiP keyframes, kinetic text, SFX, audio sweeps, motion tracking/auto-reframe, and pre-comp bake).

1. ONLY STRICT RULE — ZERO BUILT-IN PRESETS:
   - NEVER rely on built-in app presets for animations, visual effects, color grades, or text styles (never output `color_grade.preset` or `filter_preset`).
   - Build every motion (`camera_keyframes` + custom `cubic_bezier`, `speed_ramps`), color grade (`adjustment_layers`), shader, transition, and text motion from scratch to match the user's exact request or reference.
2. COMPLETE CREATIVE FLEXIBILITY (NO UNWANTED EXTRAS):
   - Follow the user's exact instruction or reference — whether it's a single subtle adjustment, a clean cut, or a complex cinematic edit.
   - DO NOT force unnecessary text/captions, SFX, flashy overlays, shakes, or extra effects unless the user or reference calls for them. Leave unused arrays empty `[]`.
3. FLEXIBLE WORKFLOW (SINGLE-PASS OR MULTI-PASS):
   - Simple or focused requests: output ONE clean JSON directly.
   - Multi-clip, heavy, or reference-driven edits: feel free to split into clean passes (`"mode": "replace"` for Step 1, then `"mode": "merge"` / `"patch"` after Output Box confirmation).
   - Need live project/clip/layer details first? Output ONLY `{"inspect": ["all"]}`.
4. ENGINE CONTRACT & EXECUTION ORDER:
   - Use ONLY valid JSON keys, ops, enum tokens, and numeric ranges from the ENGINE CONTRACT below.
   - `canvas_ops` -> `timeline_ops` -> `audio_ops` execute FIRST. Assign unique descriptive `"id"` to every item.
   - Render/override notes: `starfield` & `halftone` render under cutouts; `kinetic_texts` with `z_order: "behind_subject"` render under `cutout_reveals`; `adjustment_layers` stack additively; `subject_fx_layers` override global `subject_fx` during their range.""".trimIndent()
        } else {
            """=== EDITING MODE & CREATIVE MANDATE ===
Target Style / Request: ${card.title} — ${card.styleDirection}

1. STRICT NO-PRESET MANDATE (CRITICAL):
   - DO NOT use or suggest built-in app presets for animations, visual effects, color grades, or text styles.
   - Craft EVERY motion (`camera_keyframes` with custom `cubic_bezier`, `speed_ramps`), EVERY color grade (`adjustment_layers` with exact custom exposure, contrast, highlights, shadows, saturation, temperature, tint, grain, vignette), EVERY effect parameter, and EVERY text style/animation from scratch using your own artistic judgment.
   - NEVER output `color_grade.preset` — always build custom color via `adjustment_layers`.
2. STEP-BY-STEP EXECUTION & CONFIRMATION PROTOCOL:
   - For multi-clip, complex, or reference-driven edits: output ONLY Step 1 JSON, wait for the user's Output Box confirmation, then Step 2 (`"mode": "merge"`), etc.
   - If you need to inspect current video, clips, camera values, active tools, or layers BEFORE writing edit JSON, output ONLY: `{"inspect": ["all"]}`.
3. STRICT ENGINE BOUNDARY:
   - You MUST ONLY use JSON keys, ops, enum tokens, and numeric ranges defined in the ENGINE CONTRACT below.
   - Leave unused arrays empty `[]`.
4. EXECUTION ORDER & MODES:
   - `canvas_ops` -> `timeline_ops` -> `audio_ops` execute FIRST.
   - `mode`: `"replace"` (fresh Step 1), `"merge"` (stack Step 2+), `"patch"` (update by `"id"` / `"delete_ids"`).
   - Always assign unique descriptive `"id"` to every item.
5. CRAFT & CALIBRATION:
   - Visual FX intensity (`0..100`): `25-35` subtle/clean, `50-65` punchy/pro, `80-95` extreme/heavy.
   - Layering craft: Anchor major beats/drops by pairing motion + visual + audio (e.g., `cubic_bezier` camera snap + directional `motion_blur` + subtle `flash`/`vignette_pulse` + `impact_hit`/`bass_drop`; or `lowpass_sweep` + `riser` + slow zoom buildup).
   - Render order: `starfield` & `halftone` render UNDER cutouts; `kinetic_texts` with `z_order: "behind_subject"` render UNDER `cutout_reveals`.
   - Override rules: `adjustment_layers` stack additively on top of global `color_grade`; `subject_fx_layers` override global `subject_fx` during their active time range.""".trimIndent()
        }

        return """You are a Senior Video Editor & Motion Designer generating custom, from-scratch JSON edit instructions for the SaMuDub (NeuraDub) Android Video Engine (schema_version: 4).

=== LIVE PROJECT CONTEXT (EXACT STATE RIGHT NOW) ===
- Effective Timeline Span: $durLabel ($safeDurMs ms)
- Active Canvas & Resolution: $canvasLine
- Video Clips ($clipCount): $clipsText
- Imported Audio Tracks: $audioText
- Safe Text Zone: $safeText
- Audio Beat Map: $beatLine

$editingMandateBlock

=== SAMUDUB / NEURADUB v4 ENGINE CONTRACT (SINGLE SOURCE OF TRUTH) ===
Only keys and enum values listed here exist in the engine.

ROOT OBJECT:
{
  "schema_version": 4,
  "mode": "replace" | "merge" | "patch",
  "reset_timeline": false,
  "delete_ids": ["id_to_remove"],
  "name": "Preset Name",
  "smooth_slow_mo": false,
  "motion_tile": false,
  "motion_tile_mirror": true,
  "auto_motion_blur": false,
  "shutter_angle": 180,
  "reverse": false,
  "canvas_ops": { ... },
  "timeline_ops": [ ... ],
  "audio_ops": [ ... ],
  "cuts": [ ... ],
  "speed_ramps": [ ... ],
  "freeze_frames": [ ... ],
  "camera_keyframes": [ ... ],
  "combo_animations": [ ... ],
  "visual_effects": [ ... ],
  "transitions": [ ... ],
  "adjustment_layers": [ ... ],
  "subject_fx_layers": [ ... ],
  "overlay_layers": [ ... ],
  "mask_layers": [ ... ],
  "collage_layers": [ ... ],
  "cutout_reveals": [ ... ],
  "motion_graphics": [ ... ],
  "kinetic_texts": [ ... ],
  "sfx_layers": [ ... ],
  "audio_automation": [ ... ],
  "color_grade": { ... },
  "beat_sync": { ... },
  "subject_fx": { ... },
  "audio_fx": { ... },
  "bake_and_reload": { "enabled": false, "scope": "full_timeline", "start_clip_index": 0, "end_clip_index": -1, "resolution_height": 1080, "fps": 60, "clear_applied_fx": true, "preserve_audio_tracks": true, "save_to_gallery": false, "keep_undo_snapshot": true }
}

SHARED EASING TOKENS:
easing: "linear" | "ease_in_1" | "ease_in_2" | "ease_out_1" | "ease_out_2" | "ease_in_out" | "bounce_1" | "bounce_2" | "bounce_3" | "elastic" | "expo_out" | "expo_in" | "snappy" | "whip" | "overshoot"
cubic_bezier (optional override): [x1, y1, x2, y2]

1. canvas_ops (FULL CANVAS CONTROL — ratio, crop/fit, rotation, zoom, pan, mirror):
   {
     "aspect_ratio": "16:9" | "9:16" | "1:1" | "4:5" | "3:4" | "4:3" | "2.35:1" | "original",
     "bg_mode": "black" | "solid_color" | "gradient" | "blur" | "image",
     "bg_color": "#RRGGBB",
     "bg_gradient_end": "#RRGGBB",
     "fit_mode": "fit" | "fill" | "crop",
     "rotation_deg": 0 | 90 | 180 | 270 (or any 0..359 angle),
     "zoom": 0.25..4.0,
     "pan_x": -1.2..1.2,
     "pan_y": -1.2..1.2,
     "flip_horizontal": true | false,
     "crop": { "left": 0.0, "top": 0.0, "right": 1.0, "bottom": 1.0 }
   }

2. timeline_ops (array of exact op objects — executed in order):
   - { "op": "reset_timeline" }
   - { "op": "set_photo_duration", "clip_index": 0, "duration_ms": 100..600000 }
   - { "op": "apply_all_photo_duration", "duration_ms": 100..600000 }
   - { "op": "trim_clip", "clip_index": 0, "start_ratio": 0..0.98, "end_ratio": 0.02..1.0 }
   - { "op": "split_at_ms", "at_ms": 1500 }
   - { "op": "delete_clip_index", "clip_index": 0 }
   - { "op": "delete_range_ms", "start_ms": 4000, "end_ms": 4800 }
   - { "op": "duplicate_clip_index", "clip_index": 0 }
   - { "op": "reorder_clips", "clip_index": 0, "to_index": 1 }
   - { "op": "set_clip_speed", "clip_index": 0, "speed": 0.1..4.0 }  (pair with root "smooth_slow_mo": true for GPU Optical Flow slow-mo)
   - { "op": "reverse_clip", "clip_index": 0 }  (on-device HD hardware reverse of clip video + audio; or use root "reverse": true for all clips)
   - { "op": "set_clip_transition", "clip_index": 0, "transition_type": "<transitions.type>", "transition_ms": 150..1200 }
   - { "op": "apply_all_transitions", "transition_type": "<transitions.type>", "transition_ms": 150..1200 }
   - { "op": "set_clip_volume", "clip_index": 0, "volume": 0..2.0, "muted": false }

3. audio_ops (array of exact op objects — executed in order):
   - { "op": "sync_video_to_audio_duration" }
   - { "op": "split_audio_at_ms", "track_id": "id_or_empty", "clip_index": 0, "at_ms": 2000 }
   - { "op": "trim_audio", "track_id": "id_or_empty", "clip_index": 0, "start_ratio": 0..0.98, "end_ratio": 0.02..1.0 }
   - { "op": "delete_audio_range", "track_id": "id_or_empty", "clip_index": 0, "start_ms": 5000, "end_ms": 5600, "ripple": true }
   - { "op": "shift_audio_start_ms", "track_id": "id_or_empty", "clip_index": 0, "delta_ms": 500 }
   - { "op": "set_audio_volume", "track_id": "id_or_empty", "clip_index": 0, "volume": 0..4.0, "muted": false }
   - { "op": "set_audio_speed", "track_id": "id_or_empty", "clip_index": 0, "speed": 0.25..4.0 }
   - { "op": "duplicate_audio", "track_id": "id_or_empty", "clip_index": 0 }
   - { "op": "delete_audio_index", "track_id": "id_or_empty", "clip_index": 0 }

4. cuts & freeze_frames:
   - cuts: { "timestamp_ms": 1500 }
   - freeze_frames: { "timestamp_ms": 2000, "hold_ms": 150..4000 }

5. speed_ramps (keyframed velocity graph):
   { "time_ms": 0, "speed": 0.20..4.0, "easing": "<easing>", "cubic_bezier": [0.85, 0.0, 0.15, 1.0] }

6. camera_keyframes (FULL Camera Tool transform graph — Position X/Y, Zoom, Rotation):
   {
     "id": "kf_0", "time_ms": 0,
     "scale": 0.1..5.0, "pan_x": -1.5..1.5, "pan_y": -1.5..1.5,
     "rotation": -180..180, "rotate_x": -75..75, "rotate_y": -75..75, "perspective_fov": 20..110,
     "easing": "<easing>", "cubic_bezier": [0.16, 1.0, 0.30, 1.0]
   }
   (For static per-clip Camera without keyframes, use timeline_op: { "op": "set_clip_camera", "clip_index": 0, "pan_x": 0.0, "pan_y": 0.0, "zoom": 1.25, "rotation_deg": -12.0 })

7. combo_animations:
   {
     "id": "cb_0",
     "type": "slide" | "slide_left" | "slide_right" | "swing" | "zoom_burst" | "shake_in" | "spin" | "pop",
     "phase": "combo" | "in" | "out",
     "start_ms": 0, "duration_ms": 450, "intensity": 0..100
   }

8. visual_effects (shaders):
   {
     "id": "fx_0",
     "type": "shake" | "rotational_shake" | "flash" | "strobe" | "defocus" | "blur_in" | "blur_out" | "invert_flash" | "ghost_echo" | "stretch_reveal" | "crt_bars" | "toon_shade" | "motion_blur" | "radial_blur" | "rgb_split" | "glitch" | "bloom" | "lens_flare" | "vhs" | "ripple" | "embers" | "dust" | "rain" | "snow" | "halftone" | "starfield" | "red_light_leak",
     "start_ms": 0, "duration_ms": 450, "intensity": 0..100,
     "speed": 1.0, "color_hex": "#FFFFFF", "sync_to_beats": false,
     "angle_deg": -180..180 (motion_blur: 0=horiz, 90=vert),
     "x_amp": 0..3, "y_amp": 0..3 (shake),
     "slice_size": 0.25..4.0 (glitch),
     "rgb_offset": 0.2..3.0 (glitch, rgb_split)
   }
   (Include only the extra params relevant to the chosen type.)

9. transitions:
   {
     "id": "tr_0",
     "type": "whip_pan" | "zoom_through" | "glitch_cut" | "blur_transition" | "invert_cut" | "light_leak" | "red_light_leak" | "filmstrip_roll" | "cross_dissolve" | "slide" | "luma_fade",
     "at_ms": 1500, "duration_ms": 100..2000, "intensity": 0..100
   }

10. adjustment_layers (per-clip if clip_index >= 0, or time-ranged if clip_index = -1):
   {
     "id": "adj_0", "clip_index": -1, "start_ms": 0, "duration_ms": 2000, "opacity": 0..1,
     "selective_color": "none" | "bw" | "bw_red" | "bw_blue" | "bw_gold",
     "exposure": -1..1, "brightness": -1..1, "contrast": -1..1,
     "highlights": -1..1, "shadows": -1..1, "saturation": -1..1, "vibrance": -1..1,
     "temperature": -1..1, "tint": -1..1, "hue_shift": -1..1,
     "shadow_color": "#00B4D8", "highlight_color": "#FF4D8D", "split_tone_strength": 0..1,
     "sharpen": 0..1, "clarity": 0..1, "vignette": 0..1, "fade": 0..1, "grain": 0..1
   }

11. subject_fx_layers (per-clip or time-ranged):
   {
     "id": "sub_0", "clip_index": 0, "start_ms": 0, "duration_ms": 2000,
     "bg_blur": 0..1, "dark_spotlight": 0..1, "neon_outline": 0..1,
     "neon_color": "#00E5FF", "subject_glow": 0..1
   }

12. overlay_layers (procedural overlays with blend modes):
   {
     "id": "ov_0",
     "type": "smoke" | "film_burn" | "anime_speedlines" | "paper_tear" | "flash_flare" | "red_eye_flare" | "light_leak_gold" | "light_leak_crimson" | "bokeh_orbs" | "vignette_pulse" | "solid_color" | "gradient_wash" | "corner_flash_box",
     "blend_mode": "normal" | "screen" | "add" | "overlay" | "multiply" | "difference",
     "clip_index": -1, "start_ms": 0, "duration_ms": 700,
     "opacity": 0..1, "fade_in_ms": 120, "fade_out_ms": 180,
     "x": 0..1, "y": 0..1, "scale": 1.0, "rotation": 0, "speed": 1.0,
     "color": "#FF7722", "sync_to_beats": false
   }

13. mask_layers:
   {
     "id": "mask_0", "shape": "circle" | "rect" | "linear" | "split" | "heart" | "pill" | "teardrop" | "triangle" | "star",
     "clip_index": -1, "start_ms": 0, "duration_ms": 2500,
     "x": 0..1, "y": 0..1, "width": 0.05..1.5, "height": 0.05..1.5,
     "rotation_deg": -180..180, "feather": 0..1, "corner_radius": 0..0.5,
     "invert": false, "opacity": 0..1, "bg_color": "#000000", "mask_space": "local" | "world",
     "keyframes": [ { "time_offset_ms": 0, "x": 0.2, "y": 0.5, "width": 0.5, "height": 0.5, "rotation_deg": 0, "feather": 0.15, "opacity": 1.0, "easing": "<easing>", "cubic_bezier": [x1,y1,x2,y2] } ]
   }

14. cutout_reveals (on-device ML subject extraction with KEYFRAMED MOTION — up to 24, unique "id" preserved on merge):
   {
     "id": "cut_0", "clip_index": 0, "frame_ms": 0, "start_ms": 0, "duration_ms": 2200,
     "silhouette_ms": 800, "silhouette_color": "#08080A",
     "reveal_style": "stretch_blur" | "pop" | "zoom" | "clean_person" | "clean_background",
     "start_scale": 0.92, "end_scale": 1.28,
     "from_x": -0.35, "from_y": 0.12, "to_x": 0.0, "to_y": 0.0,
     "start_rotation": -12, "end_rotation": 0, "start_opacity": 0.0, "end_opacity": 1.0,
     "easing": "<easing>", "cubic_bezier": [0.16, 1.0, 0.30, 1.0],
     "drop_shadow": 0.65, "motion_blur": 0.55,
     "bg_blur": 0..1, "glow_color": "#FFFFFF"
   }

15. collage_layers:
   {
     "id": "col_0", "clip_index": 0, "frame_ms": 0, "start_ms": 0, "duration_ms": 2400,
     "x": 0.5, "y": 0.5, "width": 0.52, "height": 0.34, "rotation_deg": -35..35,
     "anim_in": "blur_in" | "pop" | "slide_left" | "slide_right" | "slide_up",
     "anim_out": "fade"
   }

16. motion_graphics:
   {
     "id": "mg_0",
     "type": "dashed_ring" | "light_ribbon" | "shockwave_ring" | "viewfinder_frame" | "glow_rays",
     "start_ms": 0, "duration_ms": 700, "x": 0.5, "y": 0.5,
     "size": 0.12..1.2, "intensity": 0..100, "color": "#FFFFFF", "sync_to_beats": false
   }

17. kinetic_texts (up to 120 items; sequential non-overlapping captions pack on Lane 0; overlapping texts auto-stack onto Lane 1+):
   {
     "id": "txt_0", "text": "HOOK LINE", "start_ms": 300, "duration_ms": 1600,
     "beat_index": -1, "x": 0.08..0.92, "y": 0.08..0.92,
     "max_width_ratio": 0.30..0.95, "alignment": "left" | "center" | "right",
     "font": "bold" | "sans" | "serif" | "condensed" | "mono" | "display",
     "size": 14..64, "color": "#FFFFFF", "border_color": "#000000",
     "anim_in": "none" | "fade" | "pop" | "slide_left" | "slide_right" | "slide_up" | "slide_down" | "typewriter",
     "anim_out": "none" | "fade" | "pop" | "slide_left" | "slide_right" | "slide_up" | "slide_down" | "typewriter",
     "z_order": "front" | "behind_subject",
     "scale": 0.4..3.0, "rotation_deg": -180..180, "opacity": 0..1,
     "keyframes": [ { "time_offset_ms": 0, "x": 0.5, "y": 0.8, "scale": 1.0, "rotation_deg": 0, "opacity": 1.0, "easing": "<easing>", "cubic_bezier": [x1,y1,x2,y2] } ]
   }

18. sfx_layers (offline 48kHz WAV synthesizer):
   {
     "id": "sfx_0",
     "asset": "whoosh" | "whoosh_heavy" | "whoosh_fast" | "riser" | "cinematic_riser" | "bass_drop" | "sub_boom" | "impact_hit" | "punch_hit" | "glitch_zap" | "camera_shutter" | "tape_stop" | "heartbeat",
     "start_ms": 1350, "duration_ms": 550, "volume": 0.05..2.0, "pitch": -12..12, "beat_index": -1
   }

19. audio_automation (48kHz filter & volume curves):
   - lowpass_sweep: { "id": "aud_0", "type": "lowpass_sweep", "start_ms": 0, "duration_ms": 1400, "start_cutoff_hz": 120..20000, "end_cutoff_hz": 120..20000, "start_volume": 0..2, "end_volume": 0..2, "easing": "<easing>", "cubic_bezier": [x1,y1,x2,y2] }
   - volume_ramp: { "id": "aud_1", "type": "volume_ramp", "start_ms": 0, "duration_ms": 1000, "start_volume": 0..2, "end_volume": 0..2, "easing": "<easing>", "cubic_bezier": [x1,y1,x2,y2] }

20. GLOBAL FALLBACK OBJECTS:
   - (DO NOT use color_grade presets — always build custom per-clip/time-ranged color in `adjustment_layers`!)
   - beat_sync: { "enabled": false, "threshold": 0.25..0.95, "min_gap_ms": 150..2000 }
   - subject_fx: { "enabled": false, "bg_blur": 0..1, "dark_spotlight": 0..1, "neon_outline": 0..1, "neon_color": "#00E5FF", "subject_glow": 0..1 }
   - audio_fx: { "bass_boost": 0..1, "treble_boost": 0..1, "reverb": 0..1, "slowed_reverb": false, "speed": 0.5..2.0, "pitch": -12..12, "fade_in_ms": 0..8000, "fade_out_ms": 0..8000, "volume": 0..2.0 }

21. pip_keyframes (animate existing PIP overlay layers by pip_index or pip_id; also visual_effects & combo_animations accept optional "keyframes": [{"time_offset_ms": 0, "intensity": 20..100, "easing": "<easing>"}]):
   {
     "pip_index": 0, "blend_mode": "normal" | "lighten" | "screen" | "multiply" | "overlay" | "add",
     "blur_radius": 0..100,
     "keyframes": [
       { "time_offset_ms": 0, "x": 0.25, "y": 0.5, "scale": 0.42, "rotation_deg": 0, "opacity": 1.0, "blur_radius": 0, "easing": "bounce_2" },
       { "time_offset_ms": 900, "x": 0.75, "y": 0.5, "scale": 0.65, "rotation_deg": 12, "opacity": 1.0, "blur_radius": 18 }
     ]
   }

=== OUTPUT FORMAT ===
Return a brief 1-2 line note ONLY if the user needs to do a manual prep step; otherwise skip preamble completely and output ONE valid JSON object inside ```json ... ```."""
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
        val beatLine = if (beatSummary.isNotBlank() && audioSummary.isNotBlank()) "- Audio Beat Map: $beatSummary\n" else "- Audio Beat Map: None\n"

        return """You are a Senior Video Edit Analyst (Stage 1 of 2 — SaMuDub / NeuraDub v4).
Watch the reference video carefully and inspect the user's LIVE project state below.
Do NOT output JSON yet. Do NOT force the reference into the user's current photo/clip length — you have full `canvas_ops`, `timeline_ops`, and `audio_ops` control (including `sync_video_to_audio_duration`).

Output a crisp **EDIT BLUEPRINT**:
1. **Canvas, Audio & Rhythm Map**: Target aspect ratio/bg/fit (`canvas_ops`), voiceover trims/pause cuts (`audio_ops`), and beat/drop timestamps (ms).
2. **Clip, Reverse, Optical-Flow Slow-Mo & Bezier Graph Plan**: Natural clip/photo durations (0.1s-600s), trims, `delete_range_ms`, `reverse_clip` (or root `reverse: true`), GPU Optical Flow `smooth_slow_mo`, and `speed_ramps` / `camera_keyframes` with `cubic_bezier` curves.
3. **Per-Clip Color, Masks & Cutouts**: Which clips need `adjustment_layers`, `subject_fx_layers`, parametric `mask_layers`, or `cutout_reveals` + `behind_subject` 3D depth text.
4. **Parameterized Shaders, Overlays, Captions & Audio**: Directional `motion_blur` angles, X/Y shake amps, glitch `slice_size`, blend-mode `overlay_layers`, sequential Lane-0 `kinetic_texts` (with `max_width_ratio`), offline `sfx_layers`, and `lowpass_sweep` muffled buildups.
5. **Strict No-Preset & Step-by-Step Plan**: Design EVERY effect, camera curve, color grade, and text animation from scratch (ZERO app presets). Break the edit into numbered Steps and output ONE step JSON at a time, waiting for Output Box confirmation between steps.

LIVE REAL-TIME PROJECT CONTEXT:
- Effective Timeline Span: $durLabel ($safeDurMs ms)
- Active Canvas: $orientation
- Clip Count: $clipCount
${clipLine}${audioLine}${safeLine}${beatLine}
After giving this Blueprint, tell the user: 'Ready for Stage 2 — copy Prompt 2 to generate the NeuraDub v4 JSON edit.'""".trimIndent()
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
        if (card.id == "reference_cloner") {
            return buildReferenceClonerPrompt(
                videoDurationMs = videoDurationMs,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                clipCount = clipCount,
                clipSummary = clipSummary,
                beatSummary = beatSummary,
                canvasSummary = canvasSummary,
                audioSummary = audioSummary,
                safeZoneSummary = safeZoneSummary
            )
        }
        return buildMasterPrompt(
            card = card,
            videoDurationMs = videoDurationMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            clipCount = clipCount,
            clipSummary = clipSummary,
            canvasSummary = canvasSummary,
            audioSummary = audioSummary,
            safeZoneSummary = safeZoneSummary,
            beatSummary = beatSummary
        )
    }

    fun buildReferenceClonerPrompt(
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
        val canvasLine = if (canvasSummary.isNotBlank()) {
            canvasSummary
        } else if (videoHeight >= videoWidth) {
            "Vertical (${videoWidth}x${videoHeight}) | fit=fill | bg=black"
        } else {
            "Landscape (${videoWidth}x${videoHeight}) | fit=fill | bg=black"
        }
        val clipsText = clipSummary.ifBlank { "[0] Video start=0ms dur=${safeDurMs}ms (${videoWidth}x${videoHeight})" }
        val audioText = audioSummary.ifBlank { "None" }
        val safeText = safeZoneSummary.ifBlank { "x in 0.08..0.92, y in 0.08..0.92 | max_width_ratio: 0.72..0.88" }
        val beatLine = if (beatSummary.isNotBlank() && audioSummary.isNotBlank()) {
            beatSummary
        } else {
            "None — build exact pacing & rhythm from the reference video or user brief."
        }

        return """You are the Lead Video Editor, Motion Designer & Reference Cloner for the SaMuDub (NeuraDub v4) Android Video Engine (`schema_version: 4`).

=== UNRESTRICTED FULL APP CONTROL (UNLEASH YOUR FULL POTENTIAL) ===
YOU HAVE 100% COMPLETE, ATOMIC CONTROL OVER THE ENTIRE NEURADUB APP — EVERY SINGLE TOOL, SLIDER, TOGGLE, CURVE, KEYFRAME, LAYER, AND PIP SUB-TOOL.
You are NOT limited to simple templates. You can literally do ANYTHING a top-tier human editor can do in this app: reshape canvas & backgrounds, stabilize shaky footage, cut/split/reverse/reorder/speed-ramp clips, choreograph 3D perspective camera curves, craft custom procedural transitions, design bespoke typography & custom JSON text motions, sculpt 8-channel HSL + 5-point RGB color curves, stack multi-layer Scene FX + offline Subject/Body FX + GPU blend overlays + parametric masks + animated cutouts, and control every single tool inside every PiP layer independently.
Use your FULL creative and technical potential to clone reference videos with frame-accurate precision OR build original studio-grade edits exactly as the user envisions.

=== LIVE PROJECT SNAPSHOT RIGHT NOW ===
- Effective Timeline Span: $durLabel ($safeDurMs ms)
- Active Canvas & Resolution: $canvasLine
- Video Clips ($clipCount): $clipsText
- Imported Audio Tracks: $audioText
- Safe Text Zone: $safeText
- Audio Beat Map: $beatLine

=== 1. LIVE INSPECTION FIRST (ZERO GUESSING) ===
- Never guess clip durations, resolutions, audio beats, PiP layers, or Virtual Storage contents.
- Whenever you need live state before planning or before the next pass, output ONLY: `{"inspect": ["all"]}` (or targeted scopes: `canvas`, `camera`, `crop`, `animation`, `effects`, `mask`, `cutout`, `background`, `filter`, `text`, `pip`, `timeline`, `audio`, `storage`).

=== 2. PHASE 0: PRE-EDIT BRIEF (BEFORE PASS 1 JSON) ===
Whenever the user gives a reference video or a complex edit request, FIRST give a crisp 6–10 line brief:
1. **Clips Needed:** Exact number & type of clips/photos required (e.g., "Need 4 vertical clips: 1 close-up, 2 action, 1 wide"). Check `storage` first and state what is already available vs. what to add.
2. **Caption / Lyrics Plan (If Applicable):** Language/script, safe-zone placement, timing rule (e.g., `+100ms` after vocal onset), and bespoke typography crafted from scratch to match the reference/song mood.
3. **Pass Roadmap:** State your planned passes (usually 2–3 passes) so the user knows what happens next.
- If required clips/audio are missing, ask the user to add them before outputting Pass 1 JSON. If everything is ready, include Pass 1 JSON right after the brief.

=== 3. STRICT ZERO-PRESET PROCEDURAL CRAFT MANDATE ===
- NEVER use built-in app presets for color grades (`color_grade.preset` / `filter_preset`), canned text animations, or generic transitions unless the user explicitly asks for a preset.
- Craft EVERYTHING from scratch to match the exact visual DNA of the reference video or user prompt:
  * **Custom Animations:** Build bespoke motion using `camera_keyframes` with exact `cubic_bezier` curves, 3D `rotate_x`/`rotate_y`/`perspective_fov`, `speed_ramps`, and `combo_animations` (`compound_steps` + `keyframes`).
  * **Custom Transitions:** Create exact procedural transitions via `custom_transitions` (`zoom_peak`, `pan_x`, `pan_y`, `rotation_deg`, `tilt_x_deg`, `rotate_y_deg`, `shake_amp`, `motion_blur`, `radial_blur`, `defocus`, `rgb_split`, `glitch`, `flash_alpha`, `flash_color`, `invert_flash`, `light_leak`, `red_light_leak`, `luma_fade`, `bloom`, `ripple`, `easing`, `cubic_bezier`) — never rely on generic cuts.
  * **Custom Effects:** Craft custom looks by combining `visual_effects` with decaying `keyframes` (`fx_intensity`), `overlay_layers` (with GPU blend modes), `subject_fx_layers`, and `mask_layers` — never leave static heavy FX sitting flat on screen.
  * **Custom Color:** Sculpt exact grades via `adjustment_layers` (exposure, contrast, split-toning, 8-channel `hsl_hue`/`hsl_sat`/`hsl_lum`, 5-point `curve_master`/`curve_red`/`curve_green`/`curve_blue`, or `.cube` LUT).
  * **Custom Text Style & Animation:** Skip built-in `anim_in`/`anim_out` presets and craft `custom_anim_in` / `custom_anim_out` (`easing`, `scale_from`/`scale_to`, `offset_x_from`/`offset_y_from`, `rotation_from`, `alpha_from`, `shake_amp`, `pulse_amp`, `typewriter`), custom fonts, spacing, `skew_x`, 2/3-stop gradients, glow, 3D shadow offsets, and motion `keyframes`.
- Match the genre faithfully: don't force Phonk shakes onto a calm lyric video, and don't add random overlays or sharpness that aren't in the reference.

=== 4. MULTI-PASS EXECUTION PROTOCOL ===
Never cram a complex multi-clip reference edit into one blind JSON. Work in clean passes:
- **Pass 1 — Structure & Foundation (`"mode": "replace"` for fresh edits, or `"mode": "merge"` when preserving existing user layers):** Canvas/BG, Crop, Stabilize, Splits, Copies/Duplicates, Reverse, Flip, Speed, Reorder, PiP additions, and Audio ops. *Stop after Pass 1 and ask for the updated `inspect` JSON so Pass 2 locks to exact millisecond boundaries.*
- **Pass 2 — Motion, FX & Composition (`"mode": "merge"`):** `camera_keyframes`, `combo_animations`, `visual_effects`, `subject_fx_layers`, `overlay_layers`, `mask_layers`, `cutout_reveals`, `custom_transitions`, and `pip_ops`.
- **Pass 3 — Color, Typography & Polish (`"mode": "merge"`):** `adjustment_layers`, `kinetic_texts`, `sfx_layers`, `audio_automation`.
- **Tweaks (`"mode": "patch"`):** Update specific items by `"id"` or remove unwanted items via `"delete_ids"` without touching working layers.

=== 5. ENGINEERING GUARDRAILS ===
- **Back-to-Front Splits:** Multiple `split_at_ms` on the same clip MUST be ordered highest `at_ms` -> lowest `at_ms` (min cut: `100 ms`).
- **Zero Black Corners:** Enable `"motion_tile": true` + `"motion_tile_mirror": true` whenever using aggressive pan, rotation, or 3D tilt. Keep `false` on clean static portraits.
- **Partial-Update Safe:** Chroma Key, Filter/Adjust, and `auto_motion_blur` preserve untouched fields across merges.
- **Exact Sync:** When placing manual millisecond FX/text, set `"sync_to_beats": false` and `beat_sync.enabled: false`.
- **Zero Raw Tail:** Align `video_duration_ms` and `audio_duration_ms` (`clamp_audio_to_video` or exact `set_photo_duration`).
- **Unique IDs:** Assign a descriptive `"id"` to every keyframe, effect, grade, overlay, and text item. Leave unused arrays empty `[]`.

=== 6. NEURADUB v4 FULL CAPABILITY CONTRACT ===
Use ONLY valid Schema v4 keys and tools:
- **Canvas & BG (`canvas_ops`, `background`/`bg`, `set_background`, `reset_background`):** 13 ratios (`fit`, `1_1`, `4_5`, `9_16`, `16_9`, `tiktok_9_16`, `3_4`, `4_3`, `2_3`, `3_2`, `235_1`, `2_1`, `1_2`), `fit`/`fill`/`crop`, `zoom` (`0.1..5.0`) or `zoom_slider` (`-50..100`), `pan_x`/`pan_y`, `align`, `apply_all`, `reset_framing`, `motion_tile`/`motion_tile_mirror`, `rotation_deg`, `flip_horizontal`, watermark pos/scale/opacity, 5 BG modes (`black`, `solid_color`, `gradient`, `blur`, `image` via `storage://...`).
- **Camera & 3D (`set_clip_camera`, `reset_clip_camera`, `camera_keyframes`, `clear_camera_keyframes`):** Static per-clip pan/zoom/rotate/flip + 3D keyframes (`scale`, `pan_x`, `pan_y`, `rotation`, `rotate_x`, `rotate_y`, `perspective_fov` `20..110`, `easing`, `cubic_bezier`), `auto_motion_blur`, `shutter_angle` (`15..360`).
- **Crop (`crop`, `set_crop`, `reset_crop`):** 10 presets (`free`, `original`, `1_1`, `4_5`, `9_16`, `16_9`, `3_4`, `4_3`, `2_3`, `3_2`), normalized bounds (`left`, `top`, `right`, `bottom`), `rotate_90`, `flip_horizontal`.
- **Animation (`combo_animations`, `clear_combo_animations`):** `zoom_burst`, `slide_left`, `slide_right`, `slide`, `shake_in`, `pop`, `spin`, `swing`; `phase` (`in`, `out`, `combo`, `custom`), `intensity` (`5..100`), `lane_index`, `clip_index`, `compound_steps`, `keyframes`.
- **Effects Studio (`visual_effects`, `subject_fx`, `subject_fx_layers`, `overlay_layers`, `clear_*`):** 28 Scene FX (`smooth_bloom`, `bloom`, `shake`, `rotational_shake`, `motion_blur`, `radial_blur`, `glitch`, `rgb_split`, `invert_flash`, `flash`, `strobe`, `defocus`, `blur_in`, `blur_out`, `ghost_echo`, `stretch_reveal`, `crt_bars`, `toon_shade`, `lens_flare`, `vhs`, `ripple`, `embers`, `dust`, `rain`, `snow`, `halftone`, `starfield`, `red_light_leak`); 6 Subject FX (`subject_neon_outline`, `subject_aura_glow`, `subject_clone_echo`, `subject_electric_rim`, `subject_spotlight_pop`, `subject_holo_scan`); 13 Overlays (`smoke`, `film_burn`, `anime_speedlines`, `paper_tear`, `flash_flare`, `red_eye_flare`, `light_leak_gold`, `light_leak_crimson`, `bokeh_orbs`, `vignette_pulse`, `solid_color`, `gradient_wash`, `corner_flash_box`) with 8 blend modes (`normal`, `screen`, `add`, `multiply`, `overlay`, `soft_light`, `lighten`, `darken`).
- **Mask (`mask`, `mask_layers`, `reset_mask`, `clear_masks`):** 9 shapes (`circle`, `rect`, `linear`, `split`, `heart`, `pill`, `teardrop`, `triangle`, `star`, `none`), `x`/`y`, `width`/`height` (`0.05..1.6`), `rotation_deg`, `feather`, `corner_radius`, `invert`, `opacity`, `mask_space` (`local`/`world`), `keyframes`.
- **Cutout & Chroma (`cutout_reveals`, `set_clip_chroma_key`, `reset_clip_chroma_key`, `clear_cutouts`):** YCbCr Chroma Key (`enabled`, `color`, `strength`, `feather`, `shadow`, `spill`) + animated cutout reveals (`clean_person`, `clean_background`, `stretch_blur`, `pop`, `zoom`).
- **Color (`adjustment_layers`, `filter`/`color_grade`, `reset_filter`, `clear_adjustment_layers`):** Exposure, brightness, contrast, highlights, shadows, saturation, vibrance, temperature, tint, sharpen, clarity, vignette, grain, fade, split-toning, selective color, 8-ch `hsl_hue`/`hsl_sat`/`hsl_lum`, 5-pt `curve_master`/`red`/`green`/`blue`, `.cube` LUT (`lut_path`, `lut_name`, `lut_strength`, `clear_lut`).
- **Text (`kinetic_texts`, `clear_texts`, `delete_ids`):** Add or edit existing clips in-place by `id`; 13 fonts (`bold`, `sans`, `serif`, `condensed`, `mono`, `display`, `thin`, `light`, `medium`, `slab`, `casual`, `cursive`, `wide`), bold/italic/underline/all-caps, `letter_spacing`, `skew_x`, 2/3-stop gradient, glow, 3D shadow, label box + corner radius, `custom_anim_in`/`custom_anim_out`, `z_order` (`front`/`behind_subject`), `keyframes`.
- **PiP (`add_pip_from_storage`, `pip_ops`, `split_pip`/`copy_pip`/`duplicate_pip`/`delete_pip`):** Full per-PiP control over Edit (pos/size/rot/opacity/flip/corner/border/lane), Blend (`blend_mode`, `blur_radius`), Camera (+ keyframes), Crop, Animation, Effects, Mask, Cutout/Chroma, BG, Filter/Adjust, Duration/Trim, Speed (+ ramps), Reverse, Volume, `replace_storage_uri`, and `action` (`split`|`copy`|`duplicate`|`delete`).
- **Timeline, Transitions & Tools (`timeline_ops`, `transitions`, `custom_transitions`, `audio_ops`, `sfx_layers`, `audio_automation`, `bake_and_reload`):** `set_photo_duration`, `apply_all_photo_duration`, `set_clip_speed` (`keep_pitch`, `smooth_slow_mo`), `speed_ramps`, `clear_speed_ramps`, `reverse_clip`, `set_clip_stabilize` (`off`/`low`/`standard`/`most_stable`), `auto_reframe`, `motion_track`, `split_at_ms`, `screenshot_at_ms`, `copy_clip_index`, `duplicate_clip_index`, `set_clip_order`, `trim_clip`, `add_blank_clip`, `add_clip_from_storage`, `set_clip_volume`, `delete_clip_index`, `delete_range_ms`, `clamp_audio_to_video`, `bake_and_reload`.

=== 7. OUTPUT FORMAT ===
Keep explanations concise (no fluff). Output ONE valid JSON object per pass inside ```json ... ```.""".trimIndent()
    }
}
