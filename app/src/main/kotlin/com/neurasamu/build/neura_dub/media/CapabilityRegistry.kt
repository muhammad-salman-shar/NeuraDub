package com.neurasamu.build.neura_dub.media

/**
 * Live Capability Registry for NeuraDub Editing Engine (v3).
 * Every implemented feature, Multi-Pass mode, and intensity calibration is registered here
 * so AI prompts stay 100% in sync with actual engine capabilities.
 */
object CapabilityRegistry {

    data class CapabilitySpec(
        val id: String,
        val family: String,
        val jsonKey: String,
        val summary: String,
        val parameters: String
    )

    val capabilities: List<CapabilitySpec> = listOf(
        CapabilitySpec(
            id = "multi_pass_control",
            family = "Non-Destructive Multi-Pass & Patching",
            jsonKey = "mode, delete_ids, id",
            summary = "Use mode='replace' (new edit), 'merge' (stack new layers/fx on top), or 'patch' (update/delete specific items by unique id). Every item accepts a unique 'id'.",
            parameters = "mode (replace|merge|patch), delete_ids ([id1, id2]), id (string on every effect/keyframe/layer/text)"
        ),
        CapabilitySpec(
            id = "canvas_ops",
            family = "Canvas Aspect Ratio, Background Fill & Fit Mode",
            jsonKey = "canvas_ops",
            summary = "Control stage aspect_ratio (16:9, 9:16, 1:1, 4:5, 2.35:1, original), background_fill (solid_color with bg_color hex e.g. #00FF00 green screen, blur, black), and clip fit_mode (fit, fill, crop)",
            parameters = "aspect_ratio, background_fill (solid_color|blur|black), bg_color (#RRGGBB), fit_mode (fit|fill|crop)"
        ),
        CapabilitySpec(
            id = "timeline_ops",
            family = "Timeline & Clip Control (Executed FIRST before timestamp clamping)",
            jsonKey = "timeline_ops",
            summary = "Full clip control: set_photo_duration (up to 600s), apply_all_photo_duration, trim_clip, split_at_ms, delete_clip_index, delete_range_ms (cut out start_ms..end_ms cleanly), duplicate_clip_index, reorder_clips, set_clip_speed, set_clip_transition, apply_all_transitions, set_clip_volume",
            parameters = "op, clip_index, to_index, duration_ms (100-600000), start_ratio, end_ratio, at_ms, start_ms, end_ms, speed (0.1-4.0), transition_type, transition_ms, volume, muted"
        ),
        CapabilitySpec(
            id = "audio_ops",
            family = "Imported Audio & Voiceover Track Control",
            jsonKey = "audio_ops",
            summary = "Direct editing of imported voiceover/music tracks: split_audio_at_ms, trim_audio, delete_audio_range (cut pauses/bad words with optional ripple=true), shift_audio_start_ms, set_audio_volume, set_audio_speed, sync_video_to_audio_duration (auto-extend photo to voiceover length)",
            parameters = "op, track_id, clip_index, at_ms, start_ms, end_ms, delta_ms, start_ratio, end_ratio, volume (0..4), muted, speed (0.25..4), ripple (bool)"
        ),
        CapabilitySpec(
            id = "adjustment_layers",
            family = "Per-Clip & Time-Ranged Color Grading",
            jsonKey = "adjustment_layers",
            summary = "Time-ranged or clip_index-locked color grading + selective color looks (none, bw, bw_red, bw_blue, bw_gold)",
            parameters = "id, clip_index (-1 for time range), start_ms, duration_ms, opacity (0..1), selective_color, exposure, brightness, contrast, saturation, temperature, vignette, fade, grain"
        ),
        CapabilitySpec(
            id = "subject_fx_layers",
            family = "Time-Ranged Subject FX",
            jsonKey = "subject_fx_layers",
            summary = "Per-clip or time-ranged background blur, dark spotlight, neon outline & subject glow",
            parameters = "id, clip_index, start_ms, duration_ms, bg_blur (0..1), dark_spotlight (0..1), neon_outline (0..1), neon_color (#RRGGBB), subject_glow (0..1)"
        ),
        CapabilitySpec(
            id = "cuts_and_freeze",
            family = "Timeline Cuts & Freeze",
            jsonKey = "cuts, freeze_frames",
            summary = "Cut/split points (optional delete_after_ms) and freeze-frame holds",
            parameters = "timestamp_ms, delete_after_ms, hold_ms"
        ),
        CapabilitySpec(
            id = "speed_and_velocity",
            family = "Speed & Velocity Curves (Cubic Bezier Graph)",
            jsonKey = "speed_ramps, smooth_slow_mo",
            summary = "Keyframed speed ramps (0.20x-4.0x) with true cubic_bezier: [x1,y1,x2,y2] graph physics & named curves (expo_out, expo_in, snappy, whip, overshoot)",
            parameters = "time_ms, speed (0.2-4.0), easing, cubic_bezier ([x1,y1,x2,y2]), smooth_slow_mo (bool)"
        ),
        CapabilitySpec(
            id = "camera_keyframes",
            family = "Transform & Keyframes (Cubic Bezier Graph)",
            jsonKey = "camera_keyframes",
            summary = "Animated zoom (scale), pan X/Y, tilt, and roll with true cubic_bezier: [x1,y1,x2,y2] whip/snap curves",
            parameters = "id, time_ms, scale (0.5-2.6), pan_x (-0.6..0.6), pan_y (-0.6..0.6), rotation, tilt, easing, cubic_bezier ([x1,y1,x2,y2])"
        ),
        CapabilitySpec(
            id = "overlay_layers_blend",
            family = "Multi-Track Procedural Overlays & Blend Modes",
            jsonKey = "overlay_layers",
            summary = "Stackable procedural overlays (smoke, film_burn, anime_speedlines, paper_tear, flash_flare, red_eye_flare, light_leak_gold, light_leak_crimson, bokeh_orbs, vignette_pulse, solid_color, gradient_wash) with true blend modes (normal, screen, add, overlay, multiply, difference)",
            parameters = "id, type, blend_mode, clip_index (-1 for time range), start_ms, duration_ms, opacity (0..1), fade_in_ms, fade_out_ms, x, y, scale, rotation, speed, color (#RRGGBB), sync_to_beats"
        ),
        CapabilitySpec(
            id = "procedural_sfx_layers",
            family = "Built-in Offline WAV SFX Synthesizer",
            jsonKey = "sfx_layers",
            summary = "Auto-synthesizes and places real 48kHz stereo WAV sound effects onto the audio timeline: whoosh, whoosh_heavy, whoosh_fast, riser, cinematic_riser, bass_drop, sub_boom, impact_hit, punch_hit, glitch_zap, camera_shutter, tape_stop, heartbeat",
            parameters = "id, asset, start_ms, duration_ms, volume (0.05..2.0), pitch (-12..12), beat_index (-1 or beat #)"
        ),
        CapabilitySpec(
            id = "subject_cutout",
            family = "AI Cutout & Glow",
            jsonKey = "cutout_reveals, subject_fx",
            summary = "On-device ML subject cutout extraction (photos & videos) with edge glow/outline and pop-in motion",
            parameters = "id, clip_index, frame_ms, start_ms, duration_ms, enter_motion, scale, glow_color, glow_intensity"
        ),
        CapabilitySpec(
            id = "multi_layer_overlay",
            family = "Multi-Layer Compositing",
            jsonKey = "collage_layers, motion_graphics",
            summary = "Overlay frame/cutout cards and animated motion graphics (dashed_ring, light_ribbon, shockwave_ring, viewfinder_frame, glow_rays)",
            parameters = "id, clip_index, frame_ms, start_ms, duration_ms, x, y, width_scale, rotation_deg, motion"
        ),
        CapabilitySpec(
            id = "visual_effects_shaders",
            family = "Parameterized Visual Effects & Shaders",
            jsonKey = "visual_effects",
            summary = "shake (x_amp/y_amp), rotational_shake, flash, strobe, motion_blur (directional angle_deg), radial_blur, rgb_split (rgb_offset), glitch (slice_size & rgb_offset), bloom, lens_flare, vhs, ripple, embers, dust, rain, snow, defocus, blur_in, blur_out, invert_flash, ghost_echo, stretch_reveal, crt_bars, toon_shade, halftone, starfield, red_light_leak",
            parameters = "id, type, start_ms, duration_ms, intensity (0..100), speed, color_hex, sync_to_beats, angle_deg (-180..180), x_amp (0..3), y_amp (0..3), slice_size (0.25..4), rgb_offset (0.2..3)"
        ),
        CapabilitySpec(
            id = "parametric_masks",
            family = "Parametric Masks (Shape + Feather + Invert)",
            jsonKey = "mask_layers",
            summary = "Timed or per-clip parametric masks (circle, rect, linear, split/cinematic bars) with smooth feathering, rotation, corner_radius, invert, and custom matte bg_color",
            parameters = "id, shape (circle|rect|linear|split), clip_index (-1 for time range), start_ms, duration_ms, x, y, width, height, rotation_deg, feather (0..1), corner_radius (0..0.5), invert (bool), opacity (0..1), bg_color (#RRGGBB)"
        ),
        CapabilitySpec(
            id = "audio_automation_sweeps",
            family = "Audio Low-Pass Muffled Sweep & Volume Automation",
            jsonKey = "audio_automation",
            summary = "Real-time 48kHz stereo Low-Pass filter sweeps (muffled underwater buildup opening cleanly on the drop) and smooth keyframed volume ramps with cubic_bezier curves",
            parameters = "id, type (lowpass_sweep|volume_ramp), start_ms, duration_ms, start_cutoff_hz (120..20000), end_cutoff_hz (120..20000), start_volume (0..2), end_volume (0..2), easing, cubic_bezier"
        ),
        CapabilitySpec(
            id = "transitions",
            family = "Transitions",
            jsonKey = "transitions + timeline_ops.set_clip_transition",
            summary = "whip_pan, zoom_through, glitch_cut, light_leak, light_leak_flash, cross_dissolve, slide, luma_fade, blur_transition, invert_cut, filmstrip_roll, red_light_leak",
            parameters = "id, type, at_ms, duration_ms, intensity (0..1)"
        ),
        CapabilitySpec(
            id = "audio_and_beats",
            family = "Audio & Beat Sync",
            jsonKey = "beat_sync, audio_fx",
            summary = "Automatic beat detection + audio volume, bass/treble boost, reverb, slowed_reverb, pitch & fades",
            parameters = "beat_sync.enabled, threshold, min_gap_ms; audio_fx.bass_boost, reverb, slowed_reverb, fade_in_ms, fade_out_ms"
        ),
        CapabilitySpec(
            id = "kinetic_text",
            family = "Text, Captions & 3D Depth Text (Single-Lane Auto-Packed)",
            jsonKey = "kinetic_texts",
            summary = "Timed animated captions/titles (up to 120 sequential captions packed on Lane 0) with auto word-wrap max_width_ratio (0.30..0.95), alignment (left|center|right), safe-zone clamping (0.08..0.92), and z_order='behind_subject'",
            parameters = "id, text, start_ms, duration_ms (or end_ms), x (0.08..0.92), y (0.08..0.92), max_width_ratio (0.30..0.95), alignment (left|center|right), font, size, color, border_color, anim_in, anim_out, z_order (front|behind_subject)"
        )
    )

    fun buildRegistryPromptBlock(): String = buildString {
        appendLine("NEURADUB v3 LIVE CAPABILITY REGISTRY (ONLY USE THESE REAL ENGINE TOOLS & JSON KEYS):")
        capabilities.forEach { cap ->
            appendLine("- [${cap.family}] key=`${cap.jsonKey}` -> ${cap.summary} | params: ${cap.parameters}")
        }
        appendLine()
        appendLine("ENGINE CALIBRATION & STRICT RESTRAINT RULES:")
        appendLine("- Intensity Scale (visual_effects 0..100): 25-35 = subtle/clean, 50-65 = punchy/pro, 80-95 = extreme/heavy.")
        appendLine("- Shader Behavior: radial_blur = center zoom-blur; motion_blur = true directional blur along angle_deg (0=horizontal, 90=vertical); shake supports independent x_amp/y_amp; glitch supports slice_size & rgb_offset; starfield & halftone render UNDER cutouts; kinetic_texts with z_order='behind_subject' render UNDER cutout_reveals.")
        appendLine("- STRICT RESTRAINT: Do NOT hallucinate effects, cutouts, collages, or text that are NOT in the reference. Leave unused arrays empty [].")
        appendLine("- NATURAL PACING: Match the reference video's natural pacing & beat timing first via timeline_ops; only compress to current timeline length if the user explicitly asks.")
        appendLine("- MULTI-PASS READY: Always assign a descriptive unique 'id' to every effect, keyframe, layer, and text so future 'mode': 'patch' or 'merge' passes can edit them cleanly.")
    }
}
