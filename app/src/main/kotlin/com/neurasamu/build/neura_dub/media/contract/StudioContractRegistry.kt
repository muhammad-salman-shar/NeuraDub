package com.neurasamu.build.neura_dub.media.contract

/**
 * Single-Source Capability Registry for SaMuDub AI/JSON Engine (Contract v4).
 * Both MakeEffectsSanitizer (unknown-key validation) and MakeEffectsPrompts (auto-generated AI spec)
 * read from this registry so the engine and AI prompt never drift apart.
 */
object StudioContractRegistry {

    const val SCHEMA_VERSION = 4

    val KNOWN_TOP_LEVEL_KEYS = setOf(
        "schema_version", "schemaversion",
        "mode", "apply_mode", "applymode",
        "reset_timeline", "resettimeline",
        "delete_ids", "deleteids", "remove_ids", "removeids",
        "name", "title", "preset_name", "description", "notes", "comment",
        "smooth_slow_mo", "smoothslowmo", "optical_flow", "smooth_slowmo",
        "motion_tile", "motiontile", "mirror_edges", "mirroredges",
        "motion_tile_mirror", "motiontilemirror",
        "auto_motion_blur", "automotionblur", "velocity_motion_blur", "shutter_angle", "shutterangle",
        "perspective_fov", "perspectivefov", "fov",
        "canvas_ops", "canvasops", "canvas", "watermark", "crop", "crop_ops", "cropops",
        "background", "bg", "add_bg", "canvas_bg", "background_ops", "mask", "filter",
        "pip_ops", "pipops", "pip_keyframes", "pipkeyframes", "pip_animations",
        "timeline_ops", "timelineops", "timeline",
        "audio_ops", "audioops", "voiceover_ops",
        "cuts", "speed_ramps", "speedramps", "velocity",
        "freeze_frames", "freezeframes", "reverse",
        "camera_keyframes", "camerakeyframes", "keyframes",
        "combo_animations", "animations", "comboanimations",
        "visual_effects", "visualeffects", "effects", "vfx",
        "transitions", "custom_transitions", "customtransitions",
        "color_grade", "colorgrade", "color", "adjust",
        "adjustment_layers", "adjustmentlayers", "color_layers", "colorlayers",
        "beat_sync", "beatsync",
        "subject_fx", "subjectfx",
        "subject_fx_layers", "subjectfxlayers",
        "collage_layers", "collagelayers", "collage", "pip_cards",
        "cutout_reveals", "cutouts", "subject_cutouts", "cutoutreveals",
        "motion_graphics", "motiongraphics", "graphics",
        "overlay_layers", "overlaylayers", "overlays",
        "sfx_layers", "sfx", "sfx_tracks", "sound_effects", "sfxlayers",
        "mask_layers", "masks", "masklayers",
        "audio_automations", "audioautomations", "audio_automation", "audio_sweeps", "sweeps",
        "kinetic_texts", "sticky_clips", "stickyclips", "stickers", "kinetictexts", "texts", "captions", "subtitles",
        "audio_fx", "audiofx", "audio",
        "bake_and_reload", "bakeandreload", "precomp", "pipeline_ops", "pipelineops"
    )

    val TIMELINE_OPS = listOf(
        "reset_timeline",
        "set_photo_duration", "apply_all_photo_duration",
        "trim_clip", "split_at_ms", "delete_clip_index", "delete_range_ms",
        "copy_clip_index", "duplicate_clip_index", "reorder_clips", "set_clip_order",
        "set_clip_speed", "reverse_clip", "auto_reframe", "motion_track",
        "set_clip_transition", "apply_all_transitions", "set_clip_volume", "set_clip_chroma_key",
        "set_clip_camera", "flip_clip_horizontal", "flip_clip_vertical",
        "add_blank_clip", "screenshot_at_ms",
        "add_clip_from_storage", "add_pip_from_storage", "set_canvas_bg_from_storage",
        "apply_canvas_to_all", "reset_canvas_framing",
        "reset_clip_camera", "clear_camera_keyframes",
        "set_crop", "reset_crop",
        "clear_combo_animations", "clear_visual_effects", "clear_overlay_layers", "clear_subject_fx",
        "clear_masks", "reset_mask",
        "reset_clip_chroma_key", "enable_cutout", "clear_cutouts",
        "set_background", "reset_background",
        "reset_filter", "clear_adjustment_layers",
        "clear_texts", "clear_speed_ramps", "set_clip_stabilize",
        "split_pip", "copy_pip", "duplicate_pip", "delete_pip"
    )

    val AUDIO_OPS = listOf(
        "split_audio_at_ms", "trim_audio", "delete_audio_range",
        "shift_audio_start_ms", "set_audio_volume", "set_audio_speed",
        "duplicate_audio", "delete_audio_index", "sync_video_to_audio_duration", "clamp_audio_to_video", "add_audio_from_storage"
    )

    val MASK_SHAPES = listOf(
        "circle", "rect", "linear", "split",
        "heart", "pill", "teardrop", "triangle", "star"
    )

    val OVERLAY_TYPES = listOf(
        "smoke", "film_burn", "anime_speedlines", "paper_tear",
        "flash_flare", "red_eye_flare", "light_leak_gold", "light_leak_crimson",
        "bokeh_orbs", "vignette_pulse", "solid_color", "gradient_wash",
        "corner_flash_box"
    )

    val BLEND_MODES = listOf("normal", "screen", "add", "multiply", "overlay", "soft_light", "lighten", "darken")

    val CANVAS_BG_MODES = listOf("black", "solid_color", "gradient", "blur", "image")

    fun findUnknownTopLevelKeys(keys: Set<String>): List<String> {
        return keys.filter { k -> k.trim().lowercase() !in KNOWN_TOP_LEVEL_KEYS }.sorted()
    }

    /**
     * Auto-generated v4 contract block appended directly to Master AI Prompts.
     */
    fun buildAutoContractAddendum(): String = """
=== SAMUDUB ENGINE v$SCHEMA_VERSION AUTO-GENERATED CAPABILITIES (STRICT CONTRACT) ===
- 120FPS CAPCUT / ALIGHT MOTION PRO QUALITY MANDATE (NON-NEGOTIABLE):
  * ALWAYS craft every animation, camera zoom/pan/3D tilt, transition, visual effect, body FX, and slow-motion ramp for ultra-fluid 120fps Alight Motion / CapCut Pro quality — NEVER generate basic, stiff, linear, or low-quality JSON!
  * Motion & Zooms: Always pair camera_keyframes, combo_animations, and custom transitions with expressive custom `cubic_bezier` velocity curves (e.g. snappy whip `[0.12, 0.96, 0.18, 1.0]`, explosive settle `[0.08, 0.92, 0.22, 1.0]`, anticipation S-curve `[0.65, 0.0, 0.20, 1.0]`), multi-keyframe anticipation + overshoot + smooth settle, and subtle secondary rotation/3D tilt.
  * GPU Motion Polish: Enable `"auto_motion_blur": true`, `"shutter_angle": 180`, `"motion_tile": true`, and `"motion_tile_mirror": true` whenever camera moves, zooms, shakes, or whip-transitions execute fast — zero black edges, silky 120fps smear.
  * Slow-Motion & Velocity Edits: Whenever speed < 0.95x or using `speed_ramps`, ALWAYS set `"smooth_slow_mo": true` (GPU Optical Flow frame synthesis) and craft curved multi-point velocity ramps instead of flat constant speed cuts.
  * Layered VFX & Body FX: Combine beat-locked timing, SDF 20fps Body FX (`subject_fire_aura`, `subject_neon_outline`, `subject_clone_echo`, `subject_electric_rim`, `subject_bling_sparkle`, `subject_doodle_sketch`, `subject_cyber_plasma`), subtle bloom/glow, micro RGB split, and split-tone grading for studio-grade depth.
- Multi-Pass Recommended: For complex edits, split into passes with "mode": "merge" (Pass 1: structure/cuts, Pass 2: color/grade, Pass 3: VFX/motion, Pass 4: audio/text) so output never truncates.
- Idempotent Cuts & Reset: Set "reset_timeline": true (or timeline_op "reset_timeline") to restore the single uncut source clip before applying fresh cuts. Existing boundaries within 150ms are never double-cut.
- Clip-Linked Binding (ALL Layers): You may pass "clip_index": N (0-based) inside visual_effects, combo_animations, transitions, adjustment_layers, overlay_layers, subject_fx_layers, and mask_layers so effects stay locked to that clip even after duplicate/reorder.
- Cinematic Split-Toning in adjustment_layers: Supports exposure, brightness, contrast, highlights, shadows, saturation, vibrance, temperature, tint, hue_shift (-1..1), shadow_color ("#00B4D8"), highlight_color ("#FF4D8D"), split_tone_strength (0..1), sharpen, clarity, vignette, fade, grain, selective_color ("none"|"bw"|"bw_red"|"bw_blue"|"bw_gold").
- True GPU Blend Modes (PiP & Overlays): Both `pip_keyframes`/`pip_ops` and `overlay_layers` execute real GPU fragment shader blending in Preview + OpenGL Export: `blend_mode` = ${BLEND_MODES.joinToString("|")} (+ `opacity`: 0..1; works cleanly with or without Chroma Key).
- Corner Flash Box in overlay_layers: Use "type": "corner_flash_box" with independent "x" (0..1), "y" (0..1), "width" (0.05..1), "height" (0.05..1), "corner_radius" (0..0.5), "color" ("#FFFFFF"), "blend_mode" ("add"|"screen"|"normal"|"overlay"|"soft_light").
- Canvas Ops v4 (100% Atomic UI Parity): Supports `preset_id` (all 13 cards: fit|1_1|4_5|9_16|16_9|tiktok_9_16|3_4|4_3|2_3|3_2|235_1|2_1|1_2), `aspect_ratio`, `clip_index` (-1 all clips | 0..N exact clip), `apply_all` (true = ✓✓ Apply All), `fit_mode` ("fit"|"fill"|"crop"), `toggle_fit_fill` (true), `zoom` (0.1..5.0) OR `zoom_slider` (-50..100 exact InShot scale), `pan_x`/`pan_y` (-1.5..1.5), `align` ("start"|"end"|"left"|"right"|"top"|"bottom"|"center" — exact edge-snap arrows), `reset_framing` (true), `mirror_edges` (true|false — toggles GPU Mirror Edges ON/OFF), `rotation_deg`, `flip_horizontal`/`flip_vertical`, `bg_mode` (${CANVAS_BG_MODES.joinToString("|")}), `bg_color`, `bg_gradient_end`, `bg_image_uri` (`storage://...`), `clear_bg` (true), `watermark` { "enabled", "x", "y", "scale", "opacity" }, and `crop` { "preset", "left", "top", "right", "bottom" }. Also `timeline_ops`: `apply_canvas_to_all` and `reset_canvas_framing`.
- Timeline Ops: ${TIMELINE_OPS.joinToString(", ")}.
- Audio Ops: ${AUDIO_OPS.joinToString(", ")}.
- Mask Shapes (9): ${MASK_SHAPES.joinToString(", ")}.
- Overlay Types: ${OVERLAY_TYPES.joinToString(", ")}.
- On-Device HD Reverse, Speed & 2-Pass Stabilizer (`timeline_ops`):
  * Reverse: root `"reverse": true` OR `{ "op": "reverse_clip", "clip_index": 0 }`.
  * Speed: `{ "op": "set_clip_speed", "clip_index": 0, "speed": 0.5, "keep_pitch": true, "smooth_slow_mo": true }` (`clip_index: -1` for all clips) + `clear_speed_ramps`.
  * 2-Pass Gimbal Stabilizer: `{ "op": "set_clip_stabilize", "clip_index": 0, "level": "off"|"low"|"standard"|"most_stable" }` (auto-runs offline KLT+RANSAC analysis).
- Full PiP Internal Controls (`pip_ops` + `timeline_ops`: `split_pip`/`copy_pip`/`duplicate_pip`/`delete_pip`): Every PiP sub-tool is controllable per PiP (`pip_id` or `pip_index`): Edit (`x`, `y`, `width_frac`, `rotation_deg`, `opacity`, `flip_horizontal`, `corner_radius`, `border_width`, `border_color`, `lane_index`), `blend_mode`, `blur_radius`, `camera`, `crop`, `animation_in`/`animation_out`/`combo_animations`, `visual_effects`, `overlay_layers`, `mask`/`mask_layers`, `chroma_key`/`clear_cutout`, `background_color`, `filter_preset`/`adjustment_layers`, Duration (`start_ms`, `duration_ms`, `trim_start_ms`), Speed (`speed`, `speed_ramps`, `clear_speed_ramps`), `volume`, `is_reversed`/`toggle_reverse`, `replace_storage_uri`, and `action`: `"split"|"copy"|"duplicate"|"delete"` (plus `split_at_ms`).
- Text Tool (`kinetic_texts` + `clear_texts` + `delete_ids`): Updates existing manual/AI text clips in-place when `id` matches, creates new styled clips otherwise.
- Hybrid Sticky Tool (`sticky_clips` / `stickers`): Supports animated offline vectors (`sparkle_burst|pulse_heart|neon_arrow|fire_ring|subscribe_pill|crown_gold|lightning_bolt|check_badge|star_spin|live_badge|warning_sign|boom_comic`), emojis, GIF/PNG/AI art, 360° 3D camera (`rotate_x`, `rotate_y`, `perspective`), `loop_anim` (`none|pulse|float|spin|wiggle|bounce`), and per-sticky `keyframes`.
- Mask Layers Timeline (`mask_layers`): Supports multi-layer masks with `lane_index`, `start_ms`, `duration_ms`, and per-layer `keyframes`.
- GPU Optical Flow Smooth Slow-Mo: Set root `"smooth_slow_mo": true` together with `set_clip_speed` (< 0.95x) or `speed_ramps` to synthesize crisp motion-compensated intermediate frames on GPU during export (zero blur, full HD).
- Pro AI Text Styles & Custom Text Animations inside `kinetic_texts`: Supports 13 fonts (bold|sans|serif|condensed|mono|display|thin|light|medium|slab|casual|cursive|wide), is_bold, is_italic, is_all_caps, letter_spacing, skew_x (-0.45..0.45), gradient_enabled + gradient_start/gradient_mid/gradient_end/gradient_angle_deg, glow_enabled + glow_color/glow_radius, shadow_color/shadow_radius/shadow_offset_x/shadow_offset_y, label_corner_dp, style_name, 360° 3D Text Camera (`pos_x`/`pos_y`: `-1.5..2.5`, giant full-screen `scale`: `0.15..14.0`, `font_size`: `12..160`, `rotation_deg`: `-360..360`, 3D `rotate_x`/`rotate_y`: `-360..360`, `perspective`: `4..30`, `wrap_enabled`: `false` free-overflow by default or `true` box-wrap, plus `rotate_x`/`rotate_y` keyframes), AND inline custom JSON text motion via `custom_anim_in` / `custom_anim_out` { "easing": "elastic|bounce|overshoot|ease_out", "scale_from", "scale_to", "offset_x_from", "offset_y_from", "rotation_from", "alpha_from", "shake_amp", "pulse_amp", "typewriter" }.
- Animation Tool v4 (`combo_animations` + `pip_ops`): Supports all In/Out/Combo motions (`zoom_burst|slide_left|slide_right|slide|shake_in|pop|spin|swing`), `phase` (`in|out|combo|custom` — `out` reverses cleanly toward exit), `start_ms`, `duration_ms` (`120..5000`) or `end_ms`, `intensity` (`5..100`, synced 1:1 with UI slider), `lane_index`, `clip_index`, `compound_steps`, `keyframes` (`fx_intensity`), plus `clear_combo_animations` and PiP `animation_in`/`animation_out`/`combo_animations`.
- Effects Studio v4 (`visual_effects`, `subject_fx`, `subject_fx_layers`, `overlay_layers`, + `pip_ops`): Supports all 28 Scene FX (including `smooth_bloom`, `bloom`, `lens_flare`, `vhs`, `toon_shade`, `ripple`, `red_light_leak`, `stretch_reveal`, `shake`, `rotational_shake`, `motion_blur`, `radial_blur`, `blur_in`, `blur_out`, `defocus`, `glitch`, `rgb_split`, `crt_bars`, `flash`, `strobe`, `invert_flash`, `ghost_echo`, `embers`, `dust`, `rain`, `snow`, `halftone`, `starfield`) AND all 10 offline 20fps SDF Subject/Body FX (`subject_fire_aura`, `subject_neon_outline`, `subject_aura_glow`, `subject_clone_echo`, `subject_electric_rim`, `subject_bling_sparkle`, `subject_doodle_sketch`, `subject_cyber_plasma`, `subject_spotlight_pop`, `subject_holo_scan`) with full procedural AI parameters: `scope` (`scene|subject`), `color`, `secondary_color`, `intensity` (`0..100`), `speed` (`0.25..4`), `thickness` (`0.3..2.8`), `turbulence` (`0..2.8`), `clone_count` (`1..6`), `spread` (`0.25..2.8`), `glow_radius` (`0..2.8`), `angle_deg` (`-180..180`), `lane_index`, `clip_index`, `keyframes`, `subject_fx` (`enabled: true|false`), plus `clear_visual_effects`, `clear_overlay_layers`, `clear_subject_fx`.
- Video Clip Copy vs Duplicate & Multi-Clip Sequence Reorder inside `timeline_ops`:
  * `{ "op": "copy_clip_index", "clip_index": 0 }` inserts a copy IMMEDIATELY AFTER clip 0 (between clip 0 and clip 1).
  * `{ "op": "duplicate_clip_index", "clip_index": 0 }` appends a duplicate AT THE VERY END of all clips.
  * `{ "op": "set_clip_order", "order": [2, 0, 1] }` (or `reorder_clips` with `"order"`) rearranges multiple clips into ANY exact sequence in one step!
  * `{ "op": "set_clip_chroma_key", "clip_index": 0, "enabled": true, "color": "#00FF00", "strength": 0.36, "feather": 0.22, "shadow": 0.35, "spill": 0.55 }` enables/tunes real-time YCbCr Chroma Key on any clip (use `clip_index: -1` for all clips).
- Dedicated Camera Tool Control inside `timeline_ops` AND `camera_keyframes`:
  * Static/per-clip camera + reset: `{ "op": "set_clip_camera", "clip_index": 0, "pan_x": 0.15, "pan_y": -0.10, "zoom": 1.35, "rotation_deg": -15.0, "flip_x": true, "flip_y": false }` (clip_index `-1` = all clips; zoom `0.1..5.0`, pan `-1.5..1.5`, rotation `-180..180`); `{ "op": "reset_clip_camera", "clip_index": 0 }`; `{ "op": "clear_camera_keyframes" }` (or `delete_ids: ["kf_0"]` for single keyframe removal).
  * Animated camera (`camera_keyframes`): `scale` (`0.1..5.0`), `pan_x`/`pan_y` (`-1.6..1.6`), `rotation` (`-180..180`), 3D `rotate_x`/`rotate_y` (`-75..75`), `perspective_fov` (`20..110`), `easing` + `cubic_bezier`, plus `auto_motion_blur` (`true|false`) & `shutter_angle` (`15..360`). PiP camera also supported inside `pip_ops` (`camera`: `pan_x`, `pan_y`, `zoom`, `rotation_deg`, `reset`, `clear_keyframes`, `camera_keyframes`).
- Crop Tool v4 (100% Atomic UI Parity — Main Video & PiP):
  * Root `"crop"` (or `canvas_ops.crop` or `timeline_ops`: `set_crop` / `reset_crop`, plus `pip_ops` for PiP): all 10 presets (`free|original|1_1|4_5|9_16|16_9|3_4|4_3|2_3|3_2` — auto-computes centered crop box when bounds omitted), custom 8-handle normalized bounds (`left`, `top`, `right`, `bottom` in `0..1`), `"rotate_90": true` (or `rotation_deg`), `"flip_horizontal": true|false` / `"toggle_flip": true`, and `"reset": true` / `reset_crop`.
- Mask Tool v4 (`mask` / `mask_layers` + `pip_ops` + `clear_masks` / `reset_mask`): All 9 shapes (`circle|rect|linear|split|heart|pill|teardrop|triangle|star` + `none` to clear), `x`/`y`, `width`/`height` (`0.05..1.6`), `rotation_deg`, `feather` (`0..1`), `corner_radius` (`0..0.5`), `invert`, `opacity`, `mask_space` (`local|world`), and full PiP mask parity.
- Cutout & Chroma Key Tool v4 (`cutout_reveals`, `set_clip_chroma_key`, `reset_clip_chroma_key`, `clear_cutouts`, + `pip_ops`): Partial-update-safe YCbCr Chroma Key (`enabled`, `color`, `strength`, `feather`, `shadow`, `spill`), clean/animated cutouts (`clean_person|clean_background|stretch_blur`), and full PiP chroma/cutout parity.
- Add BG Tool v4 (root `"background"` / `"bg"` or `canvas_ops` or `set_background`/`reset_background` + `pip_ops`): `mode` (`black|solid_color|gradient|blur|image`), `color`, `gradient_end`, `image_uri` (`storage://...`), `clear`, plus PiP `background_color`/`clear_background`.
- Filter / Adjust / HSL / Curves / LUT Tool v4 (`color_grade`/`filter`/`adjust` + `adjustment_layers` + `reset_filter`/`clear_adjustment_layers` + `pip_ops`): Partial-update-safe presets (`original|vivid|anime|cinematic|warm|cool|moody|golden|noir`), `filter_strength`, all Adjust sliders (`exposure`, `brightness`, `contrast`, `highlights`, `shadows`, `saturation`, `vibrance`, `temperature`/`warmth`, `tint`, `sharpen`, `clarity`, `vignette`), 8-channel `hsl_hue`/`hsl_sat`/`hsl_lum`, 5-point `curve_master`/`curve_red`/`curve_green`/`curve_blue`, 3D LUT (`lut_path`, `lut_name`, `lut_strength`, `clear_lut`), and `reset: true`.
- Keyframed Cutout Motion (`cutout_reveals`, up to 24 per pass, unique `"id"` preserved across merges):
  * Supports smooth glide motion: `from_x`/`from_y` -> `to_x`/`to_y`, `start_rotation` -> `end_rotation`, `start_opacity` -> `end_opacity`, `easing` + `cubic_bezier: [x1,y1,x2,y2]`, `drop_shadow: 0..1`, `motion_blur: 0..1`.
  * Animated camera (True 3D Perspective): use `camera_keyframes` with `scale`, `pan_x`, `pan_y`, `rotation`, `rotate_x` (`tilt`, `-75..75`), `rotate_y` (`-75..75`), `perspective_fov` (`20..110`, default `45`), and custom `cubic_bezier`.
- LIVE PROJECT & TOOL STATUS INSPECTOR QUERY:
  * Whenever you need to inspect current timeline clips, camera values, active layers, or available tools before editing, output ONLY: `{"inspect": ["all"]}` (or specific scopes: `["timeline", "camera", "tools", "effects", "audio", "text", "pip"]`).
- STRICT NO-PRESET & STEP-BY-STEP POLICY:
  * NEVER rely on built-in app presets for animations, effects, color grading, or text styles — craft custom parameters, curves, and keyframes from scratch.
  * For multi-step edits, output ONE step JSON at a time, wait for the user to confirm via Output Box JSON, then continue.
- GPU Pro Shaders (Root or inside `canvas_ops`, opt-in & preserved across merges):
  * `"motion_tile": true`, `"motion_tile_mirror": true` -> Seamless mirror-edge UV wrapping (zero black corners during aggressive whip-pans, shakes, and tilts without forced zoom cropping!).
  * `"auto_motion_blur": true`, `"shutter_angle": 180` (`15..360`) -> Camera velocity-linked auto motion blur (fast pan = directional blur, fast zoom = radial blur, fast spin = rotational arc blur).
- Visual Spatial Awareness: When user runs 'Scan Subject BBox', each clip in `inspect` includes `subject_bbox: [minX, minY, maxX, maxY]` and `face_center: [x, y]`. Users can also export a 1-tap `3x3 Grid PNG` Contact Sheet for fast visual verification.
- Auto-Export & Pre-Comping (`bake_and_reload` or `pipeline_ops: [{"op":"bake_and_reload",...}]`):
  * Applies Stage 1 JSON first, saves a 1-tap `Revert Bake` snapshot, renders timeline (`scope: "full_timeline"` or `"clip_range"` with `start_clip_index`/`end_clip_index`) to persistent internal MP4 (`resolution_height: 1080`, `fps: 60`), reloads it as a single clean clip, optionally clears baked FX (`clear_applied_fx: true`), preserves external audio (`preserve_audio_tracks: true`), and reports `last_bake` in `inspect` for immediate Stage 2 editing.
- Custom Procedural Clip Transitions (`custom_transitions`, `transitions`, or `set_clip_transition`/`apply_all_transitions` with `custom_transition`): Define any custom transition using `zoom_peak`, `pan_x`, `pan_y`, `rotation_deg`, `tilt_x_deg`, `rotate_y_deg`, `shake_amp`, `motion_blur`, `radial_blur`, `defocus`, `rgb_split`, `glitch`, `flash_alpha`, `flash_color`, `invert_flash`, `light_leak`, `red_light_leak`, `luma_fade`, `bloom`, `ripple`, `easing`, and `cubic_bezier`.
- Per-Clip Flip & Fast Cuts: `flip_clip_horizontal` / `flip_clip_vertical` work per clip, `split_at_ms` supports down to 100ms cuts with exact millisecond lock, `reverse_clip` + `set_clip_order` run sequentially in one pass, and `clamp_audio_to_video` trims audio cleanly to video end.
- Sandboxed Virtual Storage (`storage://my/<name>` & `storage://reference/<name>`, Build 19):
  * `inspect` returns `virtual_storage` (`my_folder`, `reference_folder`, `total_count`) with exact `storage_uri`, `kind`, `duration_ms`, and dimensions.
  * `{ "op": "add_clip_from_storage", "storage_uri": "storage://my/clip.mp4", "clip_index": -1 }` appends/inserts a video or photo from Virtual Storage onto the timeline.
  * `{ "op": "add_pip_from_storage", "storage_uri": "storage://my/logo.png", "start_ms": 0, "duration_ms": 3000, "x": 0.5, "y": 0.5, "width": 0.44, "blend_mode": "screen", "opacity": 1.0 }` spawns a PiP layer from Virtual Storage.
  * `{ "op": "set_canvas_bg_from_storage", "storage_uri": "storage://my/bg.jpg" }` sets the canvas image background from Virtual Storage.
- Motion Tracking & 1-Tap Auto-Reframe (Build 18, 0 MB offline):
  * `{ "op": "auto_reframe", "aspect_ratio": "9:16", "smooth": 0.65 }` switches canvas to target ratio (`9:16`, `4:5`, `1:1`, `16:9`) in `fill` mode and generates scene-cut-aware, zero-black-bar subject-locked `camera_keyframes`.
  * `{ "op": "motion_track", "target_type": "pip"|"text"|"mask", "target_id": "id", "seed_x": 0.5, "seed_y": 0.4, "at_ms": 1000 }` tracks the object bidirectionally and compiles smooth `POS_X`/`POS_Y` `KeyframeChannel`s onto the layer.
- Blank Color Clips & Playhead Freeze-Frame Screenshots inside `timeline_ops`:
  * `{ "op": "add_blank_clip", "color": "#000000", "duration_ms": 2000, "clip_index": -1 }` inserts a solid-color photo clip (at `clip_index`, or appends at end when `-1`).
  * `{ "op": "screenshot_at_ms", "at_ms": 4500, "duration_ms": 2000 }` captures the exact frame at `at_ms` and inserts a crisp freeze-frame photo clip at that timestamp.
- Pro Color Studio inside `adjustment_layers` (synced 1:1 with the visual Timeline Adjustment Strip):
  * Each layer supports `label`, `filter_preset` (`original`/`vivid`/`anime`/`cinematic`/`warm`/`cool`/`moody`/`golden`/`noir`), `filter_strength`, 8-channel `hsl_hue`/`hsl_sat`/`hsl_lum` (arrays of 8 floats `-1..1` for Red, Orange, Yellow, Green, Cyan, Blue, Purple, Magenta), 5-point `curve_master`/`curve_red`/`curve_green`/`curve_blue` (arrays of 5 floats `0..1` at x=0, 0.25, 0.5, 0.75, 1.0), and `lut_path`/`lut_name`/`lut_strength` for imported `.cube` 3D LUTs.
- Unknown top-level JSON keys trigger explicit warnings — use ONLY keys from this contract!
""".trimIndent()
}
