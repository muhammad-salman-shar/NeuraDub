package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.audio.AudioBeatDetector
import com.neurasamu.build.neura_dub.audio.AudioAutomationProcessor
import com.neurasamu.build.neura_dub.audio.ProceduralSfxSynthesizer
import com.neurasamu.build.neura_dub.model.EffectsAudioAutomation
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsPrompts
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MakeEffectsUnitTest {

    @Test
    fun sanitizerClampsOutOfRangeValuesAndSkipsUnknownEffectsSafely() {
        val raw = """
            ```json
            {
              "schema_version": 2,
              "name": "Phonk Test",
              "smooth_slow_mo": true,
              "visual_effects": [
                { "type": "shake", "start_ms": 0, "duration_ms": 500, "intensity": 500 },
                { "type": "future_hologram_99", "start_ms": 100, "duration_ms": 300, "intensity": 50 }
              ],
              "beat_sync": { "enabled": true, "shake_intensity": 250 }
            }
            ```
        """.trimIndent()

        val result = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(result is SanitizeResult.Success)
        val ok = result as SanitizeResult.Success
        assertTrue(ok.spec.smoothSlowMo)
        assertEquals(1, ok.spec.visualEffects.size)
        assertEquals(100f, ok.spec.visualEffects[0].intensity, 0.01f)
        assertEquals(100f, ok.spec.beatSync.shakeIntensity, 0.01f)
        assertTrue(ok.warnings.isNotEmpty())
    }

    @Test
    fun sanitizerParsesCapCutV2CollageCutoutAndMotionGraphics() {
        val raw = """
            {
              "schema_version": 2,
              "name": "CapCut Viral V2",
              "visual_effects": [
                { "type": "blur_in", "start_ms": 0, "duration_ms": 600, "intensity": 80 },
                { "type": "invert_flash", "start_ms": 1200, "duration_ms": 200, "intensity": 90 },
                { "type": "crt_bars", "start_ms": 2000, "duration_ms": 400, "intensity": 75 }
              ],
              "collage_layers": [
                { "start_ms": 500, "duration_ms": 2000, "frame_ms": 800, "x": 0.35, "y": 0.40 }
              ],
              "cutout_reveals": [
                { "start_ms": 2500, "duration_ms": 1800, "frame_ms": 2500, "silhouette_ms": 700 }
              ],
              "motion_graphics": [
                { "type": "dashed_ring", "start_ms": 3000, "duration_ms": 700 },
                { "type": "light_ribbon", "start_ms": 3600, "duration_ms": 600 }
              ]
            }
        """.trimIndent()

        val result = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(result is SanitizeResult.Success)
        val ok = result as SanitizeResult.Success
        assertEquals(3, ok.spec.visualEffects.size)
        assertEquals(1, ok.spec.collageLayers.size)
        assertEquals(1, ok.spec.cutoutReveals.size)
        assertEquals(2, ok.spec.motionGraphics.size)
    }

    @Test
    fun promptBuilderInjectsExactVideoDurationAndResolution() {
        val card = MakeEffectsPrompts.PROMPT_CARDS.first()
        val prompt = MakeEffectsPrompts.buildMasterPrompt(
            card = card,
            videoDurationMs = 20_900L,
            videoWidth = 1080,
            videoHeight = 1920,
            clipCount = 2
        )
        assertTrue(prompt.contains("20.9s (20900 ms)"))
        assertTrue(prompt.contains("Vertical (1080 x 1920)"))
        assertTrue(prompt.contains("Video Clips on Timeline: 2"))
    }

    @Test
    fun sanitizerReturnsCleanFailureOnBrokenJson() {
        val res = MakeEffectsSanitizer.parseAndSanitize("""{ "schema_version": 2, "name": """)
        assertTrue(res is SanitizeResult.Failure)
    }

    @Test
    fun beatDetectorFindsBassPeaksOnEnvelope() {
        val peaks = MutableList(120) { 0.12f }
        peaks[20] = 0.95f
        peaks[55] = 0.92f
        peaks[90] = 0.98f
        val beats = AudioBeatDetector.detectPeaksFromEnvelope(
            peaks = peaks,
            offsetStartMs = 0L,
            spanMs = 6000L,
            totalDurationMs = 6000L,
            threshold = 0.55f,
            minGapMs = 300L
        )
        assertTrue("Expected at least 3 beats, got $beats", beats.size >= 3)
    }

    @Test
    fun motionEngineInterpolatesCameraKeyframesSmoothly() {
        val plan = CompiledEffectsPlan(
            cameraKeyframes = listOf(
                EffectsCameraKeyframe(timeMs = 0L, scale = 1.0f, rotationDeg = 0f, easing = "linear"),
                EffectsCameraKeyframe(timeMs = 1000L, scale = 1.5f, rotationDeg = 20f, easing = "linear")
            )
        )
        val mid = EffectsMotionEngine.evaluate(plan, 500L)
        assertEquals(1.25f, mid.scale, 0.01f)
        assertEquals(10f, mid.rotationDeg, 0.1f)
    }

    @Test
    fun cubicBezierEvaluatesSmoothCapCutGraphPhysics() {
        assertEquals(0f, EffectsMotionEngine.evaluateCubicBezier(0f, 0.16f, 1f, 0.3f, 1f), 0.001f)
        assertEquals(1f, EffectsMotionEngine.evaluateCubicBezier(1f, 0.16f, 1f, 0.3f, 1f), 0.001f)
        val fastMid = EffectsMotionEngine.evaluateCubicBezier(0.5f, 0.16f, 1.0f, 0.30f, 1.0f)
        assertTrue("Expo-out midpoint should be snappy (> 0.80), got $fastMid", fastMid > 0.80f)
        val overshoot = EffectsMotionEngine.evaluateCubicBezier(0.65f, 0.34f, 1.45f, 0.64f, 1.0f)
        assertTrue("Overshoot curve should exceed 1.0, got $overshoot", overshoot > 1.0f)

        val plan = CompiledEffectsPlan(
            cameraKeyframes = listOf(
                EffectsCameraKeyframe(id = "k0", timeMs = 0L, scale = 1.0f),
                EffectsCameraKeyframe(id = "k1", timeMs = 1000L, scale = 2.0f, cubicBezier = listOf(0.16f, 1.0f, 0.30f, 1.0f))
            )
        )
        val evalMid = EffectsMotionEngine.evaluate(plan, 500L)
        assertTrue("Camera bezier scale at midpoint should exceed 1.80, got ${evalMid.scale}", evalMid.scale > 1.80f)
    }

    @Test
    fun sanitizerParsesMilestone2BezierOverlaysAndSfx() {
        val raw = """
            {
              "schema_version": 3,
              "mode": "merge",
              "name": "Milestone 2 Pro Edit",
              "speed_ramps": [
                { "time_ms": 0, "speed": 2.2, "easing": "whip", "cubic_bezier": [0.85, 0.0, 0.15, 1.0] },
                { "time_ms": 1200, "speed": 0.4, "cubic_bezier": [0.16, 1.0, 0.30, 1.0] }
              ],
              "overlay_layers": [
                { "id": "ov_eye", "type": "red_eye_flare", "blend_mode": "add", "start_ms": 400, "duration_ms": 1500, "opacity": 90, "x": 0.48, "y": 0.35, "sync_to": "audio_beats" },
                { "id": "ov_burn", "type": "film_burn", "blend_mode": "screen", "clip_index": 0, "opacity": 0.8 }
              ],
              "sfx_layers": [
                { "id": "sfx_w1", "asset": "sfx_whoosh_heavy", "start_ms": 350, "volume": 95 },
                { "id": "sfx_d1", "asset": "bass_drop", "beat_index": 1, "pitch": -2.0 }
              ]
            }
        """.trimIndent()

        val result = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(result is SanitizeResult.Success)
        val ok = result as SanitizeResult.Success
        assertEquals(4, ok.spec.speedRamps[0].cubicBezier.size)
        assertEquals(2, ok.spec.overlayLayers.size)
        assertEquals("red_eye_flare", ok.spec.overlayLayers[0].type)
        assertEquals("add", ok.spec.overlayLayers[0].blendMode)
        assertTrue(ok.spec.overlayLayers[0].syncToBeats)
        assertEquals(0.90f, ok.spec.overlayLayers[0].opacity, 0.01f)
        assertEquals(2, ok.spec.sfxLayers.size)
        assertEquals("whoosh_heavy", ok.spec.sfxLayers[0].asset)
        assertEquals("bass_drop", ok.spec.sfxLayers[1].asset)
        assertEquals(1, ok.spec.sfxLayers[1].syncToBeatIndex)
    }

    @Test
    fun proceduralSfxSynthesizerGeneratesValidStereoPcm() {
        val assets = listOf("whoosh", "riser", "bass_drop", "impact_hit", "glitch_zap", "camera_shutter", "tape_stop", "heartbeat")
        for (a in assets) {
            val pcm = ProceduralSfxSynthesizer.renderStereoPcm(a, 400L, pitchSemitones = 0f)
            assertTrue("PCM for $a should not be empty", pcm.size > 10_000)
            var peak = 0f
            for (s in pcm) {
                assertTrue("Sample must be finite for $a", s.isFinite())
                assertTrue("Sample must stay in [-1, 1] for $a", s in -1f..1f)
                val av = kotlin.math.abs(s)
                if (av > peak) peak = av
            }
            assertTrue("Synthesized SFX $a should have audible peak (> 0.15), got $peak", peak > 0.15f)
        }
    }

    @Test
    fun sanitizerParsesMilestone3ParameterizedShadersMasksDepthTextAndAudioSweep() {
        val raw = """
            {
              "schema_version": 3,
              "mode": "merge",
              "name": "Milestone 3 Pro",
              "visual_effects": [
                { "id": "fx_mb", "type": "motion_blur", "start_ms": 0, "duration_ms": 500, "intensity": 70, "angle_deg": 90 },
                { "id": "fx_sh", "type": "shake", "start_ms": 100, "duration_ms": 600, "intensity": 80, "x_amp": 2.0, "y_amp": 0.0 },
                { "id": "fx_gl", "type": "glitch", "start_ms": 200, "duration_ms": 400, "intensity": 65, "slice_size": 0.5, "rgb_offset": 2.2 }
              ],
              "mask_layers": [
                { "id": "m1", "shape": "split", "start_ms": 0, "duration_ms": 2000, "height": 0.65, "feather": 15, "invert": true }
              ],
              "kinetic_texts": [
                { "id": "t_bg", "text": "DEPTH", "start_ms": 0, "duration_ms": 1500, "z_order": "behind_subject" }
              ],
              "audio_automation": [
                { "id": "a_lp", "type": "lowpass_sweep", "start_ms": 0, "duration_ms": 2000, "start_cutoff_hz": 350, "end_cutoff_hz": 18500, "easing": "linear" }
              ]
            }
        """.trimIndent()

        val res = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(res is SanitizeResult.Success)
        val ok = res as SanitizeResult.Success
        assertEquals(90f, ok.spec.visualEffects[0].angleDeg, 0.01f)
        assertEquals(2.0f, ok.spec.visualEffects[1].xAmp, 0.01f)
        assertEquals(0.0f, ok.spec.visualEffects[1].yAmp, 0.01f)
        assertEquals(0.5f, ok.spec.visualEffects[2].sliceSize, 0.01f)
        assertEquals(2.2f, ok.spec.visualEffects[2].rgbOffset, 0.01f)
        assertEquals(1, ok.spec.maskLayers.size)
        assertEquals("split", ok.spec.maskLayers[0].shape)
        assertTrue(ok.spec.maskLayers[0].invert)
        assertEquals(0.15f, ok.spec.maskLayers[0].feather, 0.01f)
        assertEquals("behind_subject", ok.spec.kineticTexts[0].zOrder)
        assertEquals(1, ok.spec.audioAutomations.size)
        assertEquals(350f, ok.spec.audioAutomations[0].startCutoffHz, 0.1f)

        // Verify X-only shake produces zero Y pan
        val plan = CompiledEffectsPlan(
            visualEffects = listOf(
                EffectsVisualItem(id = "sx", type = "shake", startMs = 0L, durationMs = 1000L, intensity = 80f, xAmp = 2.0f, yAmp = 0.0f)
            )
        )
        val ev = EffectsMotionEngine.evaluate(plan, 250L)
        assertEquals(0f, ev.panY, 0.0001f)
    }

    @Test
    fun audioAutomationLowPassMufflesHighFrequenciesAndOpensSmoothly() {
        val autos = listOf(
            EffectsAudioAutomation(
                id = "lp1",
                type = "lowpass_sweep",
                startMs = 0L,
                durationMs = 2000L,
                startCutoffHz = 300f,
                endCutoffHz = 18_500f,
                easing = "linear"
            )
        )
        val eStart = AudioAutomationProcessor.evaluateAt(autos, 0L)
        val eMid = AudioAutomationProcessor.evaluateAt(autos, 1000L)
        val eEnd = AudioAutomationProcessor.evaluateAt(autos, 2000L)
        assertTrue(eStart.activeLowPass && eStart.cutoffHz < 350f)
        assertTrue("Midpoint cutoff should be between start and end, got ${eMid.cutoffHz}", eMid.cutoffHz in 1000f..5000f)
        assertTrue(eEnd.cutoffHz >= 18_000f)

        // Feed a 6kHz sine wave through 300Hz lowpass vs open
        val stateMuf = AudioAutomationProcessor.FilterState()
        var mufPeak = 0f
        for (i in 0 until 2000) {
            val s = kotlin.math.sin(2.0 * kotlin.math.PI * 6000.0 * i / 48000.0).toFloat()
            AudioAutomationProcessor.processStereoSample(s, s, eStart, 48000, stateMuf)
            if (i > 400) mufPeak = maxOf(mufPeak, kotlin.math.abs(stateMuf.outL))
        }
        assertTrue("6kHz tone should be strongly muffled at 300Hz cutoff (< 0.20), got $mufPeak", mufPeak < 0.20f)
    }

    @Test
    fun v3PromptsIncludeAllMilestone1To3Capabilities() {
        val prompt = MakeEffectsPrompts.buildStage2JsonPrompt(
            card = MakeEffectsPrompts.PROMPT_CARDS.first(),
            videoDurationMs = 10_000L
        )
        val requiredTokens = listOf(
            "schema_version", "cubic_bezier", "overlay_layers", "sfx_layers",
            "mask_layers", "audio_automation", "behind_subject", "angle_deg", "lowpass_sweep"
        )
        for (tok in requiredTokens) {
            assertTrue("Stage 2 prompt must include '$tok'", prompt.contains(tok))
        }
    }

    @Test
    fun compilerAppliesTimelineOpsBeforeClampingTextsAndPacksSequentialLanes() {
        val raw = """
            {
              "schema_version": 3,
              "mode": "replace",
              "name": "61s Voiceover Photo Captions",
              "canvas_ops": { "aspect_ratio": "16:9", "background_fill": "solid_color", "bg_color": "#00FF00", "fit_mode": "fit" },
              "timeline_ops": [
                { "op": "set_photo_duration", "clip_index": 0, "duration_ms": 61000 }
              ],
              "kinetic_texts": [
                { "id": "c1", "text": "Intro line", "start_ms": 0, "duration_ms": 1300, "alignment": "center", "max_width_ratio": 0.78 },
                { "id": "c2", "text": "Second line", "start_ms": 1400, "duration_ms": 1250 },
                { "id": "c3", "text": "Midway at 30s", "start_ms": 30000, "duration_ms": 2500 },
                { "id": "c4", "text": "Outro at 58s", "start_ms": 58000, "duration_ms": 2500 },
                { "id": "c5_overlap", "text": "Overlaps c3", "start_ms": 31000, "duration_ms": 1500 }
              ],
              "sfx_layers": [
                { "id": "s1", "asset": "whoosh", "start_ms": 1000, "duration_ms": 500 },
                { "id": "s2", "asset": "bass_drop", "start_ms": 30000, "duration_ms": 800 },
                { "id": "s3_overlap", "asset": "impact_hit", "start_ms": 30200, "duration_ms": 600 }
              ]
            }
        """.trimIndent()

        val parsed = MakeEffectsSanitizer.parseAndSanitize(raw) as SanitizeResult.Success
        val photo2s = VideoClipItem(id = "v0", label = "Photo", durationMs = 2000L, isPhoto = true, width = 1080, height = 1920)
        val snap = EditSnapshot(videoClips = listOf(photo2s))

        // Deliberately pass OLD pre-op 2000ms totalDurationMs to verify post-op recalculation
        val summary = MakeEffectsCompiler.compile(
            current = snap,
            spec = parsed.spec,
            rawJson = raw,
            detectedBeatsMs = emptyList(),
            totalDurationMs = 2000L,
            sfxWavPaths = mapOf("s1" to "/tmp/s1.wav", "s2" to "/tmp/s2.wav", "s3_overlap" to "/tmp/s3.wav")
        )

        val out = summary.updatedSnapshot
        assertEquals(61_000L, out.videoClips[0].visibleDurationMs())
        assertEquals("16:9", out.aspectRatio)
        assertEquals("16_9", out.canvasPresetId)
        assertEquals("solid_color", out.canvasBgMode)
        assertEquals(0xFF00FF00L, out.canvasBgColorHex)
        assertEquals("fit", out.canvasFitMode)

        // Timestamps beyond old 2s must NOT be crushed into 1700-2000ms
        val byId = out.textClips.associateBy { it.id }
        assertEquals(30_000L, byId["ai_txt_c3"]!!.startMs)
        assertEquals(58_000L, byId["ai_txt_c4"]!!.startMs)
        assertEquals(0.78f, byId["ai_txt_c1"]!!.maxWidthRatio, 0.001f)

        // Sequential non-overlapping captions pack horizontally on Lane 0; only true overlap gets Lane 1
        assertEquals(0, byId["ai_txt_c1"]!!.laneIndex)
        assertEquals(0, byId["ai_txt_c2"]!!.laneIndex)
        assertEquals(0, byId["ai_txt_c3"]!!.laneIndex)
        assertEquals(0, byId["ai_txt_c4"]!!.laneIndex)
        assertEquals(1, byId["ai_txt_c5_overlap"]!!.laneIndex)

        // SFX beyond 2s preserved & non-overlapping SFX share Lane 0 while overlap gets Lane 1
        val sfxById = out.audioClips.associateBy { it.id }
        assertEquals(30_000L, sfxById["ai_sfx_s2"]!!.startMs)
        assertEquals(0, sfxById["ai_sfx_s1"]!!.laneIndex)
        assertEquals(0, sfxById["ai_sfx_s2"]!!.laneIndex)
        assertEquals(1, sfxById["ai_sfx_s3_overlap"]!!.laneIndex)
    }

    @Test
    fun audioOpsSplitDeleteRangeAndSyncPhotoDurationCleanly() {
        val raw = """
            {
              "schema_version": 3,
              "mode": "replace",
              "name": "Voiceover Edit",
              "audio_ops": [
                { "op": "delete_audio_range", "track_id": "vo_1", "start_ms": 10000, "end_ms": 15000, "ripple": true },
                { "op": "sync_video_to_audio_duration" }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(raw) as SanitizeResult.Success
        val snap = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "v0", label = "Photo", durationMs = 2000L, isPhoto = true)),
            audioClips = listOf(
                AudioClipItem(
                    id = "vo_1",
                    kind = ClipKind.RECORD,
                    title = "VO.wav",
                    sourcePathOrUri = "/tmp/vo.wav",
                    startMs = 0L,
                    durationMs = 60_000L,
                    laneIndex = 0
                )
            )
        )
        val summary = MakeEffectsCompiler.compile(
            current = snap,
            spec = parsed.spec,
            rawJson = raw,
            detectedBeatsMs = emptyList(),
            totalDurationMs = 2000L
        )
        assertEquals(2, summary.updatedSnapshot.audioClips.size)
        val totalAudioEnd = summary.updatedSnapshot.audioClips.maxOf { it.endMs() }
        assertTrue("Expected ~55000ms audio end after 5s ripple delete, got $totalAudioEnd", totalAudioEnd in 54_500L..55_500L)
        assertTrue(
            "Expected photo synced to ~55000ms, got ${summary.updatedSnapshot.videoClips[0].visibleDurationMs()}",
            summary.updatedSnapshot.videoClips[0].visibleDurationMs() in 54_500L..55_500L
        )
    }

    @Test
    fun smartFuzzySanitizerRescuesAliasesSecondsAndMisplacedOverlays() {
        val raw = """
            {
              "preset": {
                "schema_version": 3,
                "name": "Fuzzy Rescue Test",
                "timeline_ops": [
                  { "op": "extend_photo", "clip_index": 0, "duration_sec": 12.5 }
                ],
                "visual_effects": [
                  { "type": "screen_shake", "start_sec": 1.0, "duration_sec": 0.5, "intensity": 60 },
                  { "type": "smoke", "start_ms": 2000, "duration_ms": 3000, "intensity": 70 },
                  { "type": "film_grain", "start_ms": 0, "duration_ms": 5000, "intensity": 40 }
                ],
                "transitions": [
                  { "type": "fade", "at_ms": 4000 }
                ]
              }
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue("Fuzzy JSON should parse cleanly", parsed is SanitizeResult.Success)
        val ok = parsed as SanitizeResult.Success
        assertEquals("set_photo_duration", ok.spec.timelineOps[0].op)
        assertEquals(12_500L, ok.spec.timelineOps[0].durationMs)
        assertEquals("shake", ok.spec.visualEffects[0].type)
        assertEquals(1000L, ok.spec.visualEffects[0].startMs)
        assertEquals(1, ok.spec.overlayLayers.size)
        assertEquals("smoke", ok.spec.overlayLayers[0].type)
        assertEquals(1, ok.spec.adjustmentLayers.size)
        assertEquals("cross_dissolve", ok.spec.transitions[0].type)
    }

    @Test
    fun dynamicPromptInjectsLiveCanvasAudioTracksAndSafeZones() {
        val prompt = MakeEffectsPrompts.buildStage2JsonPrompt(
            card = MakeEffectsPrompts.PROMPT_CARDS.first(),
            videoDurationMs = 61_000L,
            videoWidth = 1920,
            videoHeight = 1080,
            clipCount = 1,
            clipSummary = "[0] Photo start=0ms dur=2000ms",
            canvasSummary = "Landscape 16:9 (1920x1080) | fit=fill | bg=black",
            audioSummary = "[0] track_id=vo_99 name=\"script.wav\" start=0ms dur=61000ms end=61000ms",
            safeZoneSummary = "x in 0.08..0.92, y in 0.08..0.92 | AVOID watermark at x=0.04, y=0.04"
        )
        assertTrue(prompt.contains("Landscape 16:9 (1920x1080)"))
        assertTrue(prompt.contains("track_id=vo_99"))
        assertTrue(prompt.contains("AVOID watermark"))
        assertTrue(prompt.contains("canvas_ops"))
        assertTrue(prompt.contains("audio_ops"))
        assertTrue(prompt.contains("sync_video_to_audio_duration"))
    }
}
