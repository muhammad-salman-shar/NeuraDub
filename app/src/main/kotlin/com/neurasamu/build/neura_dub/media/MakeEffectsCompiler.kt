package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.EffectsSfxItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxLayer
import com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsCollageCardItem
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.EffectsCutoutRevealItem
import com.neurasamu.build.neura_dub.model.EffectsMotionGraphicItem
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.MakeEffectsSpec
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import java.util.UUID
import kotlin.math.abs

data class EffectsCompileSummary(
    val updatedSnapshot: EditSnapshot,
    val detectedBeatCount: Int,
    val appliedCuts: Int,
    val addedTextCount: Int,
    val totalFxCount: Int,
    val appliedTimelineOps: Int = 0,
    val addedSfxCount: Int = 0
)

object MakeEffectsCompiler {

    fun compile(
        current: EditSnapshot,
        spec: MakeEffectsSpec,
        rawJson: String,
        detectedBeatsMs: List<Long>,
        totalDurationMs: Long,
        collageImagePaths: Map<String, String> = emptyMap(),
        cutoutImagePaths: Map<String, String> = emptyMap(),
        sfxWavPaths: Map<String, String> = emptyMap()
    ): EffectsCompileSummary {
        val safeTotal = totalDurationMs.coerceAtLeast(1000L)
        var next = current

        // ------------------------------------------------------------------
        // MODULE 0: Full-Control Timeline Commander (Zero-Touch AI Ops)
        // ------------------------------------------------------------------
        var appliedTimelineOps = 0
        if (spec.timelineOps.isNotEmpty() && next.videoClips.isNotEmpty()) {
            var clips = next.videoClips.toMutableList()
            for (op in spec.timelineOps) {
                when (op.op) {
                    "set_photo_duration" -> {
                        if (op.clipIndex in clips.indices && clips[op.clipIndex].isPhoto) {
                            val dur = op.durationMs.coerceIn(100L, 120_000L)
                            clips[op.clipIndex] = clips[op.clipIndex].copy(
                                durationMs = dur,
                                trimStartRatio = 0f,
                                trimEndRatio = 1f,
                                sourceMinRatio = 0f,
                                sourceMaxRatio = 1f
                            )
                            appliedTimelineOps++
                        }
                    }
                    "apply_all_photo_duration" -> {
                        val dur = op.durationMs.coerceIn(100L, 120_000L)
                        var touched = false
                        for (i in clips.indices) {
                            if (clips[i].isPhoto) {
                                clips[i] = clips[i].copy(
                                    durationMs = dur,
                                    trimStartRatio = 0f,
                                    trimEndRatio = 1f,
                                    sourceMinRatio = 0f,
                                    sourceMaxRatio = 1f
                                )
                                touched = true
                            }
                        }
                        if (touched) appliedTimelineOps++
                    }
                    "trim_clip" -> {
                        if (op.clipIndex in clips.indices) {
                            val c = clips[op.clipIndex]
                            val sR = op.startRatio.coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                            val eR = op.endRatio.coerceIn((sR + 0.02f).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                            clips[op.clipIndex] = c.copy(trimStartRatio = sR, trimEndRatio = eR)
                            appliedTimelineOps++
                        }
                    }
                    "split_at_ms" -> {
                        val splitRes = splitVideoListAtTime(clips, op.atMs)
                        if (splitRes != null) {
                            clips = splitRes.toMutableList()
                            appliedTimelineOps++
                        }
                    }
                    "delete_clip_index" -> {
                        if (clips.size > 1 && op.clipIndex in clips.indices) {
                            clips.removeAt(op.clipIndex)
                            appliedTimelineOps++
                        }
                    }
                    "duplicate_clip_index" -> {
                        if (op.clipIndex in clips.indices && clips.size < 40) {
                            val copyClip = clips[op.clipIndex].copy(id = UUID.randomUUID().toString())
                            clips.add(op.clipIndex + 1, copyClip)
                            appliedTimelineOps++
                        }
                    }
                    "reorder_clips" -> {
                        if (op.clipIndex in clips.indices && op.toIndex in clips.indices && op.clipIndex != op.toIndex) {
                            val moved = clips.removeAt(op.clipIndex)
                            clips.add(op.toIndex, moved)
                            appliedTimelineOps++
                        }
                    }
                    "set_clip_speed" -> {
                        if (op.clipIndex in clips.indices) {
                            val spd = op.speed.coerceIn(0.1f, 4.0f)
                            clips[op.clipIndex] = clips[op.clipIndex].copy(
                                speed = spd,
                                smoothSlowMo = spec.smoothSlowMo || spd < 0.92f
                            )
                            appliedTimelineOps++
                        }
                    }
                    "set_clip_transition" -> {
                        if (op.clipIndex in 0 until clips.lastIndex) {
                            clips[op.clipIndex] = clips[op.clipIndex].copy(
                                transitionOutType = op.transitionType,
                                transitionOutDurationMs = op.transitionMs.coerceIn(150L, 1200L)
                            )
                            appliedTimelineOps++
                        }
                    }
                    "apply_all_transitions" -> {
                        if (clips.size > 1) {
                            val dur = op.transitionMs.coerceIn(150L, 1200L)
                            for (i in 0 until clips.lastIndex) {
                                clips[i] = clips[i].copy(
                                    transitionOutType = op.transitionType,
                                    transitionOutDurationMs = dur
                                )
                            }
                            appliedTimelineOps++
                        }
                    }
                    "set_clip_volume" -> {
                        if (op.clipIndex in clips.indices) {
                            clips[op.clipIndex] = clips[op.clipIndex].copy(
                                volume = if (op.muted) 0f else op.volume.coerceIn(0f, 2f),
                                isMuted = op.muted
                            )
                            appliedTimelineOps++
                        }
                    }
                }
            }
            next = next.copy(videoClips = clips)
        }

        // ------------------------------------------------------------------
        // MODULE 1: Cuts / Splits & Speed Ramps + Smooth Slow-Mo
        // ------------------------------------------------------------------
        val cutPoints = mutableListOf<Long>()
        spec.cuts.forEach { c ->
            if (c.timestampMs in 350L..(safeTotal - 350L)) {
                cutPoints += c.timestampMs
            }
        }
        if (spec.beatSync.enabled && spec.beatSync.autoCut) {
            detectedBeatsMs.forEach { b ->
                if (b in 400L..(safeTotal - 400L)) {
                    cutPoints += b
                }
            }
        }
        val uniqueCuts = cutPoints.sorted().fold(mutableListOf<Long>()) { acc, t ->
            if (acc.isEmpty() || t - acc.last() >= 350L) acc += t
            acc
        }.take(16)

        var appliedCuts = 0
        if (uniqueCuts.isNotEmpty() && next.videoClips.isNotEmpty()) {
            var clips = next.videoClips
            for (cutMs in uniqueCuts) {
                val splitAttempt = splitVideoListAtTime(clips, cutMs)
                if (splitAttempt != null) {
                    clips = splitAttempt
                    appliedCuts++
                }
            }
            next = next.copy(videoClips = clips)
        }

        if (spec.speedRamps.isNotEmpty() && next.videoClips.isNotEmpty()) {
            var cursorMs = 0L
            val rampedClips = next.videoClips.map { clip ->
                val visDur = clip.visibleDurationMs()
                val midMs = cursorMs + visDur / 2L
                cursorMs += visDur
                val targetSpd = EffectsMotionEngine.sampleSpeedRamp(spec.speedRamps, midMs)
                    .coerceIn(0.20f, 4.0f)
                clip.copy(
                    speed = targetSpd,
                    smoothSlowMo = spec.smoothSlowMo || targetSpd < 0.92f
                )
            }
            next = next.copy(
                videoClips = rampedClips,
                smoothSlowMoEnabled = spec.smoothSlowMo || next.smoothSlowMoEnabled
            )
        } else if (spec.smoothSlowMo && next.videoClips.isNotEmpty()) {
            next = next.copy(
                videoClips = next.videoClips.map { it.copy(smoothSlowMo = true) },
                smoothSlowMoEnabled = true
            )
        }

        // ------------------------------------------------------------------
        // MODULE 2, 3, 4 & 6: Expand Beat-Synced Impacts + Collage + Cutout + Motion Graphics
        // ------------------------------------------------------------------
        val expandedVisuals = mutableListOf<EffectsVisualItem>()
        for (fx in spec.visualEffects) {
            if (fx.syncToBeats && detectedBeatsMs.isNotEmpty()) {
                val pulseDur = fx.durationMs.coerceIn(100L, 480L)
                for (b in detectedBeatsMs) {
                    expandedVisuals += fx.copy(startMs = b, durationMs = pulseDur, syncToBeats = false)
                }
            } else {
                expandedVisuals += fx
            }
        }

        val expandedCombos = spec.comboAnimations.toMutableList()
        if (spec.beatSync.enabled && detectedBeatsMs.isNotEmpty()) {
            for (b in detectedBeatsMs) {
                if (spec.beatSync.zoomPunch > 0.02f) {
                    expandedCombos += EffectsComboAnim(
                        type = "zoom_burst",
                        phase = "combo",
                        startMs = b,
                        durationMs = 280L,
                        intensity = spec.beatSync.zoomPunch.coerceIn(0.05f, 1.0f)
                    )
                }
                if (spec.beatSync.shakeIntensity > 1f) {
                    expandedVisuals += EffectsVisualItem(
                        type = "shake",
                        startMs = b,
                        durationMs = 240L,
                        intensity = spec.beatSync.shakeIntensity.coerceIn(1f, 100f),
                        speed = 2.2f
                    )
                }
                if (spec.beatSync.flashIntensity > 1f) {
                    expandedVisuals += EffectsVisualItem(
                        type = "flash",
                        startMs = b,
                        durationMs = 190L,
                        intensity = spec.beatSync.flashIntensity.coerceIn(1f, 100f)
                    )
                }
                if (spec.beatSync.rgbSplitIntensity > 1f) {
                    expandedVisuals += EffectsVisualItem(
                        type = "rgb_split",
                        startMs = b,
                        durationMs = 220L,
                        intensity = spec.beatSync.rgbSplitIntensity.coerceIn(1f, 100f)
                    )
                }
                if (spec.beatSync.invertFlashIntensity > 1f) {
                    expandedVisuals += EffectsVisualItem(
                        type = "invert_flash",
                        startMs = b,
                        durationMs = 180L,
                        intensity = spec.beatSync.invertFlashIntensity.coerceIn(1f, 100f)
                    )
                }
                if (spec.beatSync.ghostEchoIntensity > 1f) {
                    expandedVisuals += EffectsVisualItem(
                        type = "ghost_echo",
                        startMs = b,
                        durationMs = 260L,
                        intensity = spec.beatSync.ghostEchoIntensity.coerceIn(1f, 100f)
                    )
                }
            }
        }

        val expandedTransitions = spec.transitions.toMutableList()
        if (expandedTransitions.size == 1 && uniqueCuts.size > 1 && expandedTransitions.first().atMs == 0L) {
            val tmpl = expandedTransitions.removeAt(0)
            for (c in uniqueCuts) {
                expandedTransitions += tmpl.copy(atMs = c)
            }
        }

        val compiledCollages: List<EffectsCollageCardItem> = spec.collageLayers.map { card ->
            val resolvedStart = if (card.syncToBeatIndex >= 0 && card.syncToBeatIndex < detectedBeatsMs.size) {
                detectedBeatsMs[card.syncToBeatIndex]
            } else {
                card.startMs
            }
            card.copy(
                startMs = resolvedStart,
                cachedImagePath = collageImagePaths[card.id] ?: card.cachedImagePath
            )
        }

        val compiledCutouts: List<EffectsCutoutRevealItem> = spec.cutoutReveals.map { cut ->
            cut.copy(cachedCutoutPath = cutoutImagePaths[cut.id] ?: cut.cachedCutoutPath)
        }

        val expandedGraphics = mutableListOf<EffectsMotionGraphicItem>()
        for (mg in spec.motionGraphics) {
            if (mg.syncToBeats && detectedBeatsMs.isNotEmpty()) {
                for (b in detectedBeatsMs.take(12)) {
                    expandedGraphics += mg.copy(startMs = b, syncToBeats = false)
                }
            } else {
                expandedGraphics += mg
            }
        }

        // ------------------------------------------------------------------
        // MODULE 5: Color Grade & Filter Mapping onto EditSnapshot
        // ------------------------------------------------------------------
        if (spec.colorGrade.enabled) {
            val cg = spec.colorGrade
            val matchedPreset = VideoAdjustEngine.FILTER_PRESETS.firstOrNull { it.id == cg.presetId }?.id ?: "original"
            val combinedBright = (cg.brightness * 0.45f + cg.exposure * 0.35f).coerceIn(-0.6f, 0.6f)
            val combinedContrast = (1.0f + cg.contrast * 0.65f + cg.clarity * 0.22f).coerceIn(0.35f, 2.2f)
            val combinedSat = (1.0f + cg.saturation * 0.85f + cg.vibrance * 0.45f).coerceIn(0f, 2.4f)
            val combinedSharp = (cg.sharpen + cg.clarity * 0.4f).coerceIn(0f, 1f)

            val hList = if (abs(cg.hslHueShift) > 0.005f) List(8) { cg.hslHueShift } else next.hslHue
            val sList = if (abs(cg.hslSatShift) > 0.005f) List(8) { cg.hslSatShift } else next.hslSat
            val lList = if (abs(cg.hslLumShift) > 0.005f) List(8) { cg.hslLumShift } else next.hslLum

            next = next.copy(
                filterPresetId = matchedPreset,
                filterStrength = cg.presetIntensity.coerceIn(0f, 1f),
                brightness = combinedBright,
                contrast = combinedContrast,
                warmth = cg.temperature.coerceIn(-1f, 1f),
                saturation = combinedSat,
                highlight = cg.highlights.coerceIn(-1f, 1f),
                shadow = cg.shadows.coerceIn(-1f, 1f),
                vignette = cg.vignette.coerceIn(0f, 1f),
                sharpness = combinedSharp,
                clarity = cg.clarity.coerceIn(0f, 1f),
                hslHue = hList,
                hslSat = sList,
                hslLum = lList
            )
        }

        // ------------------------------------------------------------------
        // MODULE 7A: Kinetic Texts -> Real Editable TextClipItems
        // ------------------------------------------------------------------
        var addedTexts = 0
        if (spec.kineticTexts.isNotEmpty()) {
            val mergedTexts = next.textClips.toMutableList()
            for (kt in spec.kineticTexts) {
                val resolvedStart = if (kt.syncToBeatIndex >= 0 && kt.syncToBeatIndex < detectedBeatsMs.size) {
                    detectedBeatsMs[kt.syncToBeatIndex]
                } else {
                    kt.startMs
                }.coerceIn(0L, (safeTotal - 300L).coerceAtLeast(0L))

                val dur = kt.durationMs.coerceIn(300L, (safeTotal - resolvedStart).coerceAtLeast(300L))
                val lane = TextTimelineEngine.findFirstFreeLane(mergedTexts, resolvedStart, dur)
                mergedTexts += TextClipItem(
                    id = UUID.randomUUID().toString(),
                    text = kt.text,
                    startMs = resolvedStart,
                    durationMs = dur,
                    laneIndex = lane,
                    posX = kt.posX,
                    posY = kt.posY,
                    fontId = kt.fontId,
                    fontSizeSp = kt.fontSizeSp,
                    textColorHex = kt.textColorHex,
                    borderColorHex = kt.borderColorHex,
                    borderWidthDp = kt.borderWidthDp,
                    shadowEnabled = kt.shadowEnabled,
                    labelBgColorHex = kt.labelBgColorHex,
                    zOrder = kt.zOrder,
                    animIn = kt.animIn,
                    animOut = kt.animOut
                )
                addedTexts++
            }
            next = next.copy(textClips = mergedTexts)
        }

        // ------------------------------------------------------------------
        // MODULE 7B: Audio FX
        // ------------------------------------------------------------------
        if (spec.audioFx.enabled) {
            val af = spec.audioFx
            val bassDb = (af.bassBoost * 10f).coerceIn(0f, 12f)
            val trebleDb = (af.trebleBoost * 9f).coerceIn(0f, 12f)
            val reverbAmt = (if (af.slowedReverb) maxOf(af.reverb, 0.55f) else af.reverb).coerceIn(0f, 1f)
            val targetSpeed = (if (af.slowedReverb && af.speed == 1.0f) 0.85f else af.speed).coerceIn(0.5f, 2.0f)
            val targetPitch = (if (af.slowedReverb && af.pitchSemitones == 0f) -2.0f else af.pitchSemitones).coerceIn(-12f, 12f)
            val fadeInSec = (af.fadeInMs / 1000f).coerceIn(0f, 8f)
            val fadeOutSec = (af.fadeOutMs / 1000f).coerceIn(0f, 8f)

            val updatedAudio = next.audioClips.map { ac ->
                ac.copy(
                    volume = (ac.volume * af.volume).coerceIn(0f, 2f),
                    speed = targetSpeed,
                    keepPitch = !af.slowedReverb,
                    pitchSemitones = targetPitch,
                    fadeInSec = if (fadeInSec > 0f) fadeInSec else ac.fadeInSec,
                    fadeOutSec = if (fadeOutSec > 0f) fadeOutSec else ac.fadeOutSec,
                    fx = ac.fx.copy(
                        presetName = af.presetName.ifBlank { if (af.slowedReverb) "Slowed Reverb" else "AI FX" },
                        bassBoostDb = maxOf(ac.fx.bassBoostDb, bassDb),
                        trebleBoostDb = maxOf(ac.fx.trebleBoostDb, trebleDb),
                        reverb = maxOf(ac.fx.reverb, reverbAmt)
                    )
                )
            }
            val updatedVideos = next.videoClips.map { vc ->
                vc.copy(
                    speed = if (spec.speedRamps.isEmpty()) targetSpeed else vc.speed,
                    smoothSlowMo = vc.smoothSlowMo || spec.smoothSlowMo || targetSpeed < 0.92f,
                    keepPitch = !af.slowedReverb,
                    pitchSemitones = targetPitch,
                    fadeInSec = if (fadeInSec > 0f) fadeInSec else vc.fadeInSec,
                    fadeOutSec = if (fadeOutSec > 0f) fadeOutSec else vc.fadeOutSec,
                    fx = vc.fx.copy(
                        presetName = af.presetName.ifBlank { if (af.slowedReverb) "Slowed Reverb" else "AI FX" },
                        bassBoostDb = maxOf(vc.fx.bassBoostDb, bassDb),
                        trebleBoostDb = maxOf(vc.fx.trebleBoostDb, trebleDb),
                        reverb = maxOf(vc.fx.reverb, reverbAmt)
                    )
                )
            }
            next = next.copy(
                audioClips = updatedAudio,
                videoClips = updatedVideos,
                eqBass = (next.eqBass + bassDb * 0.4f).coerceIn(-12f, 12f),
                pitchSemitones = targetPitch
            )
        }

        // Resolve clip_index -> exact timeline startMs/durationMs for adjustment & subject layers
        val clipRanges = mutableListOf<Pair<Long, Long>>()
        var accMs = 0L
        for (c in next.videoClips) {
            val vDur = c.visibleDurationMs()
            clipRanges += (accMs to vDur)
            accMs += vDur
        }
        val resolvedAdjLayers = spec.adjustmentLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                layer.copy(startMs = cStart, durationMs = cDur)
            } else layer
        }
        val resolvedSubjectLayers = spec.subjectFxLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                layer.copy(startMs = cStart, durationMs = cDur)
            } else layer
        }
        val resolvedOverlayLayers = spec.overlayLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                layer.copy(startMs = cStart, durationMs = cDur)
            } else layer
        }
        val resolvedMaskLayers = spec.maskLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                layer.copy(startMs = cStart, durationMs = cDur)
            } else layer
        }
        val resolvedSfxLayers = spec.sfxLayers.map { sfx ->
            val targetStart = if (sfx.syncToBeatIndex >= 0 && sfx.syncToBeatIndex in detectedBeatsMs.indices) {
                detectedBeatsMs[sfx.syncToBeatIndex]
            } else {
                sfx.startMs
            }
            sfx.copy(startMs = targetStart.coerceIn(0L, safeTotal))
        }

        val prevPlan = current.activeEffectsPlan
        val isMultiPass = (spec.mode == "merge" || spec.mode == "patch") && prevPlan != null
        val delSet = spec.deleteIds.toSet()

        fun <T> mergeById(prev: List<T>, incoming: List<T>, idOf: (T) -> String): List<T> {
            val base = prev.filterNot { idOf(it) in delSet }.toMutableList()
            for (item in incoming) {
                val id = idOf(item)
                val idx = if (id.isNotBlank()) base.indexOfFirst { idOf(it) == id } else -1
                if (idx >= 0) base[idx] = item else base += item
            }
            return base
        }

        val compiledPlan = if (isMultiPass && prevPlan != null) {
            CompiledEffectsPlan(
                schemaVersion = maxOf(prevPlan.schemaVersion, spec.schemaVersion),
                name = if (spec.name != "Custom AI Effect") spec.name else prevPlan.name,
                smoothSlowMo = prevPlan.smoothSlowMo || spec.smoothSlowMo,
                detectedBeatMs = if (detectedBeatsMs.isNotEmpty()) detectedBeatsMs else prevPlan.detectedBeatMs,
                speedRamps = if (spec.speedRamps.isNotEmpty()) spec.speedRamps else prevPlan.speedRamps,
                freezeFrames = if (spec.freezeFrames.isNotEmpty()) spec.freezeFrames else prevPlan.freezeFrames,
                cameraKeyframes = mergeById(prevPlan.cameraKeyframes, spec.cameraKeyframes) { it.id }.sortedBy { it.timeMs },
                comboAnimations = mergeById(prevPlan.comboAnimations, expandedCombos) { it.id },
                visualEffects = mergeById(prevPlan.visualEffects, expandedVisuals) { it.id },
                transitions = mergeById(prevPlan.transitions, expandedTransitions) { it.id }.sortedBy { it.atMs },
                colorGrade = if (spec.colorGrade.enabled) spec.colorGrade else prevPlan.colorGrade,
                adjustmentLayers = mergeById(prevPlan.adjustmentLayers, resolvedAdjLayers) { it.id },
                subjectFx = if (spec.subjectFx.enabled) spec.subjectFx else prevPlan.subjectFx,
                subjectFxLayers = mergeById(prevPlan.subjectFxLayers, resolvedSubjectLayers) { it.id },
                collageLayers = mergeById(prevPlan.collageLayers, compiledCollages) { it.id },
                cutoutReveals = mergeById(prevPlan.cutoutReveals, compiledCutouts) { it.id },
                motionGraphics = mergeById(prevPlan.motionGraphics, expandedGraphics) { "${it.type}_${it.startMs}" },
                overlayLayers = mergeById(prevPlan.overlayLayers, resolvedOverlayLayers) { it.id },
                sfxLayers = mergeById(prevPlan.sfxLayers, resolvedSfxLayers) { it.id },
                maskLayers = mergeById(prevPlan.maskLayers, resolvedMaskLayers) { it.id },
                audioAutomations = mergeById(prevPlan.audioAutomations, spec.audioAutomations) { it.id }
            )
        } else {
            CompiledEffectsPlan(
                schemaVersion = spec.schemaVersion,
                name = spec.name,
                smoothSlowMo = spec.smoothSlowMo,
                detectedBeatMs = detectedBeatsMs,
                speedRamps = spec.speedRamps,
                freezeFrames = spec.freezeFrames,
                cameraKeyframes = spec.cameraKeyframes,
                comboAnimations = expandedCombos,
                visualEffects = expandedVisuals,
                transitions = expandedTransitions,
                colorGrade = spec.colorGrade,
                adjustmentLayers = resolvedAdjLayers,
                subjectFx = spec.subjectFx,
                subjectFxLayers = resolvedSubjectLayers,
                collageLayers = compiledCollages,
                cutoutReveals = compiledCutouts,
                motionGraphics = expandedGraphics,
                overlayLayers = resolvedOverlayLayers,
                sfxLayers = resolvedSfxLayers,
                maskLayers = resolvedMaskLayers,
                audioAutomations = spec.audioAutomations
            )
        }

        // Inject synthesized WAV SFX clips onto a dedicated non-destructive audio lane
        var addedSfxCount = 0
        val shouldTouchAudioSfx = resolvedSfxLayers.isNotEmpty() ||
            (!isMultiPass && next.audioClips.any { it.id.startsWith("ai_sfx_") }) ||
            delSet.any { d -> next.audioClips.any { it.id == d || it.id == "ai_sfx_$d" } }
        if (shouldTouchAudioSfx) {
            val baseAudio = if (isMultiPass) {
                next.audioClips.filterNot { c ->
                    c.id in delSet || c.id.removePrefix("ai_sfx_") in delSet
                }.toMutableList()
            } else {
                next.audioClips.filterNot { it.id.startsWith("ai_sfx_") }.toMutableList()
            }
            val sfxLane = (baseAudio.filterNot { it.id.startsWith("ai_sfx_") }
                .maxOfOrNull { it.laneIndex } ?: -1) + 1
            for (sfx in resolvedSfxLayers) {
                val wavPath = sfxWavPaths[sfx.id] ?: continue
                val clipId = "ai_sfx_${sfx.id}"
                val newClip = AudioClipItem(
                    id = clipId,
                    kind = ClipKind.MUSIC,
                    title = "SFX: ${sfx.asset.replace('_', ' ')}",
                    sourcePathOrUri = wavPath,
                    isUri = false,
                    startMs = sfx.startMs,
                    durationMs = sfx.durationMs,
                    laneIndex = sfxLane,
                    volume = sfx.volume.coerceIn(0.05f, 2.0f),
                    enhanceEngineEnabled = false,
                    voicePreset = "Raw",
                    noiseGate = 0f,
                    deReverb = 0f,
                    eqBass = 0f,
                    eqPresence = 0f,
                    compressorDrive = 0f,
                    pitchSemitones = 0f
                )
                val existingIdx = baseAudio.indexOfFirst { it.id == clipId }
                if (existingIdx >= 0) baseAudio[existingIdx] = newClip else baseAudio += newClip
                addedSfxCount++
            }
            next = next.copy(audioClips = baseAudio)
        }

        next = next.copy(
            activeEffectsPlan = compiledPlan,
            activeEffectsName = spec.name,
            activeEffectsJson = rawJson
        )

        return EffectsCompileSummary(
            updatedSnapshot = next,
            detectedBeatCount = detectedBeatsMs.size,
            appliedCuts = appliedCuts,
            addedTextCount = addedTexts,
            totalFxCount = expandedVisuals.size + expandedCombos.size + expandedTransitions.size +
                spec.cameraKeyframes.size + compiledCollages.size + compiledCutouts.size +
                expandedGraphics.size + resolvedOverlayLayers.size + resolvedMaskLayers.size + spec.audioAutomations.size,
            appliedTimelineOps = appliedTimelineOps,
            addedSfxCount = addedSfxCount
        )
    }

    private fun splitVideoListAtTime(
        clips: List<VideoClipItem>,
        splitGlobalMs: Long
    ): List<VideoClipItem>? {
        var cursorMs = 0L
        for (idx in clips.indices) {
            val clip = clips[idx]
            val visDur = clip.visibleDurationMs()
            val endMs = cursorMs + visDur
            if (splitGlobalMs > cursorMs + 260L && splitGlobalMs < endMs - 260L) {
                val frac = ((splitGlobalMs - cursorMs).toFloat() / visDur.toFloat()).coerceIn(0.05f, 0.95f)
                val splitRatio = clip.trimStartRatio + (clip.trimEndRatio - clip.trimStartRatio) * frac
                val left = clip.copy(trimEndRatio = splitRatio, sourceMaxRatio = splitRatio)
                val right = clip.copy(
                    id = UUID.randomUUID().toString(),
                    label = "${clip.label} (Cut)",
                    trimStartRatio = splitRatio,
                    sourceMinRatio = splitRatio
                )
                return clips.take(idx) + listOf(left, right) + clips.drop(idx + 1)
            }
            cursorMs = endMs
        }
        return null
    }

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = false
    }

    fun exportCurrentPlanJson(plan: CompiledEffectsPlan?): String {
        if (plan == null) return "{\n  \"schema_version\": 3,\n  \"mode\": \"patch\",\n  \"name\": \"Empty Project\"\n}"
        return try {
            prettyJson.encodeToString(plan)
        } catch (_: Exception) {
            "{\n  \"schema_version\": 3,\n  \"mode\": \"patch\",\n  \"name\": \"${plan.name}\"\n}"
        }
    }
}
