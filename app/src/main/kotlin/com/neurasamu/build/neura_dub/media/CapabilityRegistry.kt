package com.neurasamu.build.neura_dub.media

/**
 * Live Capability Registry for NeuraDub Editing Engine.
 * Every implemented feature and JSON control key is registered here so AI prompts
 * stay 100% in sync with actual engine capabilities.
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
            id = "timeline_ops",
            family = "Timeline & Clip Control",
            jsonKey = "timeline_ops",
            summary = "Full control over clips: set_photo_duration, apply_all_photo_duration, trim_clip, split_at_ms, delete_clip_index, duplicate_clip_index, reorder_clips, set_clip_speed, set_clip_transition, apply_all_transitions",
            parameters = "op, clip_index, to_index, duration_ms, start_ratio, end_ratio, at_ms, speed, transition_type, transition_ms"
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
            parameters = "time_ms, scale (0.3-3.5), pan_x (-1..1), pan_y (-1..1), tilt_deg, roll_deg, easing"
        ),
        CapabilitySpec(
            id = "subject_cutout",
            family = "AI Cutout & Glow",
            jsonKey = "cutout_reveals, subject_fx",
            summary = "On-device ML subject cutout extraction with edge glow/outline and pop-in motion",
            parameters = "clip_index, frame_ms, start_ms, end_ms, enter_motion, scale, glow_color, glow_intensity"
        ),
        CapabilitySpec(
            id = "multi_layer_overlay",
            family = "Multi-Layer Compositing",
            jsonKey = "collage_layers, motion_graphics",
            summary = "Overlay frame/cutout cards and animated motion graphics (rings, ribbons, rays, frames)",
            parameters = "clip_index, frame_ms, start_ms, end_ms, x, y, width_scale, rotation_deg, motion"
        ),
        CapabilitySpec(
            id = "visual_effects_shaders",
            family = "Visual Effects & Shaders",
            jsonKey = "visual_effects",
            summary = "Shake, rotational_shake, flash, strobe, motion_blur, radial_blur, rgb_split, glitch, bloom, glow, vhs, scanlines, ripple, particles, defocus, invert_flash, ghost_echo, stretch_reveal, crt_bars, toon_shade, halftone, dot_grid, starfield, speed_lines, red_light_leak",
            parameters = "type, start_ms, end_ms, intensity (0..1), frequency_hz, sync_to_beats"
        ),
        CapabilitySpec(
            id = "transitions",
            family = "Transitions",
            jsonKey = "transitions + timeline_ops.set_clip_transition",
            summary = "whip_pan, zoom_through, glitch_cut, light_leak, light_leak_flash, cross_dissolve, slide, luma_fade, blur_transition, invert_cut, filmstrip_roll, red_light_leak",
            parameters = "type, at_ms, duration_ms, intensity"
        ),
        CapabilitySpec(
            id = "color_grading",
            family = "Color Grading & Filter",
            jsonKey = "color_grade",
            summary = "Brightness, contrast, warmth, saturation, highlight, shadow, vignette, sharpness, clarity",
            parameters = "filter_preset, brightness, contrast, warmth, saturation, highlight, shadow, vignette, sharpness, clarity"
        ),
        CapabilitySpec(
            id = "audio_and_beats",
            family = "Audio & Beat Sync",
            jsonKey = "beat_sync, audio_fx",
            summary = "Automatic beat detection + audio master gain, ducking, and bass/eq polish",
            parameters = "beat_sync.enabled, threshold, min_gap_ms; audio_fx.master_gain, ducking_amount, bass_boost_db"
        ),
        CapabilitySpec(
            id = "kinetic_text",
            family = "Text & Captions",
            jsonKey = "kinetic_texts",
            summary = "Timed animated captions/titles with font style, color, stroke, and entrance motion",
            parameters = "text, start_ms, end_ms, x, y, scale, color_hex, stroke_hex, font_style, anim"
        )
    )

    fun buildRegistryPromptBlock(): String = buildString {
        appendLine("NEURADUB LIVE CAPABILITY REGISTRY (ONLY USE THESE REAL ENGINE TOOLS & JSON KEYS):")
        capabilities.forEach { cap ->
            appendLine("- [${cap.family}] key=`${cap.jsonKey}` -> ${cap.summary} | params: ${cap.parameters}")
        }
    }
}
