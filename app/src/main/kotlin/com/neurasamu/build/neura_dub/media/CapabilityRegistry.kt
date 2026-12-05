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
            id = "timeline_ops",
            family = "Timeline & Clip Control",
            jsonKey = "timeline_ops",
            summary = "Full clip control: set_photo_duration, apply_all_photo_duration, trim_clip, split_at_ms, delete_clip_index, duplicate_clip_index, reorder_clips, set_clip_speed, set_clip_transition, apply_all_transitions, set_clip_volume",
            parameters = "op, clip_index, to_index, duration_ms (100-120000), start_ratio, end_ratio, at_ms, speed (0.1-4.0), transition_type, transition_ms, volume, muted"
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
            family = "Speed & Velocity Curves",
            jsonKey = "speed_ramps, smooth_slow_mo",
            summary = "Keyframed speed ramps (0.20x-4.0x) with easing and optical smooth slow-mo toggle",
            parameters = "time_ms, speed (0.2-4.0), easing, smooth_slow_mo (bool)"
        ),
        CapabilitySpec(
            id = "camera_keyframes",
            family = "Transform & Keyframes",
            jsonKey = "camera_keyframes",
            summary = "Animated zoom (scale), pan X/Y, tilt, and roll with easing curves",
            parameters = "id, time_ms, scale (0.45-2.8), pan_x (-0.8..0.8), pan_y (-0.8..0.8), tilt_deg, roll_deg, easing"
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
            family = "Visual Effects & Shaders",
            jsonKey = "visual_effects",
            summary = "shake, rotational_shake, flash, strobe, motion_blur, radial_blur, rgb_split, glitch, bloom, glow, lens_flare, vhs, scanlines, ripple, embers, dust, rain, snow, defocus, blur_in, blur_out, invert_flash, ghost_echo, stretch_reveal, crt_bars, toon_shade, halftone, dot_grid, starfield, speed_lines, red_light_leak",
            parameters = "id, type, start_ms, duration_ms, intensity (0..100), speed, color_hex, sync_to_beats"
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
            family = "Text & Captions",
            jsonKey = "kinetic_texts",
            summary = "Timed animated captions/titles with font style, color, stroke, and entrance motion",
            parameters = "id, text, start_ms, duration_ms, pos_x, pos_y, font_id, font_size_sp, text_color_hex, anim_in, anim_out"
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
        appendLine("- Shader Behavior: radial_blur & motion_blur create radial zoom-blur; starfield renders dark speed-lines UNDER cutouts; halftone renders dot-matrix UNDER cutouts; red_light_leak renders crimson wash OVER frame.")
        appendLine("- STRICT RESTRAINT: Do NOT hallucinate effects, cutouts, collages, or text that are NOT in the reference. Leave unused arrays empty [].")
        appendLine("- NATURAL PACING: Match the reference video's natural pacing & beat timing first via timeline_ops; only compress to current timeline length if the user explicitly asks.")
        appendLine("- MULTI-PASS READY: Always assign a descriptive unique 'id' to every effect, keyframe, layer, and text so future 'mode': 'patch' or 'merge' passes can edit them cleanly.")
    }
}
