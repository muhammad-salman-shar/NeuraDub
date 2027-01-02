package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.audio.AudioTimelineConstants

import com.neurasamu.build.neura_dub.model.parseAspectRatioOrNull

import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver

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
import com.neurasamu.build.neura_dub.model.StickyClipItem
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
    val addedSfxCount: Int = 0,
    val appliedAudioOps: Int = 0,
    val appliedCanvasOps: Boolean = false,
    val effectiveTotalDurationMs: Long = 1000L,
    val warnings: List<String> = emptyList(),
    val pendingReverseClipIds: List<String> = emptyList(),
    val pendingPipCutouts: List<Pair<String, String>> = emptyList(),
    val pendingClipCutouts: List<Pair<Int, String>> = emptyList()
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
        sfxWavPaths: Map<String, String> = emptyMap(),
        timelineMediaPaths: Map<Int, String> = emptyMap(),
        storageItems: List<VirtualStorageItem> = emptyList()
    ): EffectsCompileSummary {
        var next = current
        val compilerWarnings = mutableListOf<String>()
        val pendingReverseIds = LinkedHashSet<String>()
        val pendingPipCutouts = mutableListOf<Pair<String, String>>()
        val pendingClipCutouts = mutableListOf<Pair<Int, String>>()

        // ------------------------------------------------------------------
        // MODULE 0A: Canvas Operations (Aspect Ratio, Background Fill, Fit/Fill/Crop)
        // ------------------------------------------------------------------
        var appliedCanvasOps = false
        if (spec.canvasOps.enabled) {
            val co = spec.canvasOps
            var nextAr = next.aspectRatio
            var nextPreset = next.canvasPresetId
            if (co.presetId.isNotEmpty()) {
                val (presetId, label) = mapAspectRatioToPreset(co.presetId)
                nextPreset = presetId
                nextAr = label
                appliedCanvasOps = true
            } else if (co.aspectRatio.isNotEmpty()) {
                val (presetId, label) = mapAspectRatioToPreset(co.aspectRatio)
                nextPreset = presetId
                nextAr = label
                appliedCanvasOps = true
            }
            var nextBgMode = next.canvasBgMode
            var nextBgColor = next.canvasBgColorHex
            var nextBgGradEnd = next.canvasBgGradientEndHex
            var nextBgImageUri = next.canvasBgImageUri
            if (co.clearBg) {
                nextBgMode = "black"
                nextBgColor = 0xFF000000
                nextBgGradEnd = 0xFF000000
                nextBgImageUri = null
                appliedCanvasOps = true
            } else {
                if (co.bgMode.isNotEmpty()) {
                    nextBgMode = co.bgMode
                    appliedCanvasOps = true
                }
                if (co.hasBgColor) {
                    nextBgColor = co.bgColorHex
                    if (nextBgMode != "solid_color" && nextBgMode != "gradient") nextBgMode = "solid_color"
                    appliedCanvasOps = true
                }
                if (co.hasBgGradientEnd) {
                    nextBgGradEnd = co.bgGradientEndHex
                    if (nextBgMode != "gradient") nextBgMode = "gradient"
                    appliedCanvasOps = true
                }
                if (co.bgImageUri.isNotEmpty()) {
                    val resolvedStorage = if (co.bgImageUri.startsWith("storage://")) {
                        VirtualStorageUriResolver.resolve(co.bgImageUri, storageItems)?.uriString
                    } else co.bgImageUri
                    if (!resolvedStorage.isNullOrBlank()) {
                        nextBgImageUri = resolvedStorage
                        nextBgMode = "image"
                        appliedCanvasOps = true
                    } else {
                        compilerWarnings += "canvas_ops.bg_image_uri('${co.bgImageUri}') skipped: image not found in Virtual Storage"
                    }
                }
            }

            var nextFitMode = next.canvasFitMode
            if (co.fitMode.isNotEmpty()) {
                nextFitMode = co.fitMode
                appliedCanvasOps = true
            }
            var nextRot = next.rotationDeg
            if (co.hasRotation && co.clipIndex < 0) {
                nextRot = co.rotationDeg
                appliedCanvasOps = true
            }
            if (co.cropRotate90Steps > 0) {
                nextRot = (nextRot + co.cropRotate90Steps * 90) % 360
                appliedCanvasOps = true
            }
            var nextZoom = next.canvasZoom
            if (co.hasZoom) {
                nextZoom = co.zoom.coerceIn(0.1f, 5.0f)
                appliedCanvasOps = true
            }
            var nextPanX = next.canvasPanX
            if (co.hasPanX) {
                nextPanX = co.panX.coerceIn(-1.5f, 1.5f)
                appliedCanvasOps = true
            }
            var nextPanY = next.canvasPanY
            if (co.hasPanY) {
                nextPanY = co.panY.coerceIn(-1.5f, 1.5f)
                appliedCanvasOps = true
            }
            var nextFlip = next.flipHorizontal
            if (co.hasFlipHorizontal && co.clipIndex < 0) {
                nextFlip = co.flipHorizontal
                appliedCanvasOps = true
            }
            if (co.toggleFlipHorizontal) {
                nextFlip = !nextFlip
                appliedCanvasOps = true
            }
            var nextMirrorEdges = next.canvasMirrorEdges
            if (co.hasMirrorEdges) {
                nextMirrorEdges = co.mirrorEdges
                appliedCanvasOps = true
            }
            var nextCL = next.cropLeft
            var nextCT = next.cropTop
            var nextCR = next.cropRight
            var nextCB = next.cropBottom
            var nextCP = next.cropAspectPreset
            if (co.resetCrop) {
                nextCL = 0f; nextCT = 0f; nextCR = 1f; nextCB = 1f; nextCP = "free"
                appliedCanvasOps = true
            } else if (co.hasCrop) {
                if (co.hasCropExplicitBounds) {
                    nextCL = co.cropLeft.coerceIn(0f, 0.92f)
                    nextCT = co.cropTop.coerceIn(0f, 0.92f)
                    nextCR = co.cropRight.coerceIn((nextCL + 0.06f).coerceAtMost(1f), 1f)
                    nextCB = co.cropBottom.coerceIn((nextCT + 0.06f).coerceAtMost(1f), 1f)
                    nextCP = if (co.hasCropPreset) co.cropAspectPreset else "free"
                } else if (co.hasCropPreset) {
                    nextCP = co.cropAspectPreset
                    if (co.cropAspectPreset != "free") {
                        val refClip = next.videoClips.getOrNull(co.clipIndex.coerceAtLeast(0)) ?: next.videoClips.firstOrNull()
                        val srcAr = refClip?.nativeAspectRatio() ?: (16f / 9f)
                        val box = computeCenteredCropBox(co.cropAspectPreset, srcAr)
                        nextCL = box[0]; nextCT = box[1]; nextCR = box[2]; nextCB = box[3]
                    }
                }
                appliedCanvasOps = true
            }
            var nextWmEnabled = next.watermarkEnabled
            if (co.hasWatermarkEnabled) { nextWmEnabled = co.watermarkEnabled; appliedCanvasOps = true }
            var nextWmX = next.watermarkX
            if (co.hasWatermarkX) { nextWmX = co.watermarkX.coerceIn(0f, 0.95f); appliedCanvasOps = true }
            var nextWmY = next.watermarkY
            if (co.hasWatermarkY) { nextWmY = co.watermarkY.coerceIn(0f, 0.95f); appliedCanvasOps = true }
            var nextWmScale = next.watermarkScale
            if (co.hasWatermarkScale) { nextWmScale = co.watermarkScale.coerceIn(0.4f, 2.2f); appliedCanvasOps = true }
            var nextWmOpacity = next.watermarkOpacity
            if (co.hasWatermarkOpacity) { nextWmOpacity = co.watermarkOpacity.coerceIn(0.1f, 1.0f); appliedCanvasOps = true }

            // Build 32 CRITICAL FIX: Sync per-clip VideoClipItem framing (StudioMediaPlayer & StudioExportEngine read per-clip!)
            val needsPerClipFramingUpdate = co.resetFraming || co.fitMode.isNotEmpty() || co.toggleFitFill ||
                co.hasZoom || co.hasPanX || co.hasPanY || co.align.isNotEmpty() ||
                co.hasFlipVertical || co.hasFlipHorizontal || (co.hasRotation && co.clipIndex >= 0)

            var updatedVideoClips = next.videoClips
            if (needsPerClipFramingUpdate && updatedVideoClips.isNotEmpty()) {
                val resolvedCanvasAr = parseAspectRatioOrNull(nextAr)
                    ?: updatedVideoClips.first().nativeAspectRatio().coerceIn(0.15f, 4.0f)

                val isMergeOrPatch = spec.mode == "merge" || spec.mode == "patch"
                val wantsFramingOverwrite = co.toggleFitFill || co.hasZoom || co.hasPanX || co.hasPanY ||
                    co.hasFlipHorizontal || co.hasFlipVertical || co.align.isNotEmpty()
                updatedVideoClips = updatedVideoClips.mapIndexed { idx, clip ->
                    val targeted = (co.clipIndex < 0 || co.applyAll || co.clipIndex == idx)
                    if (!targeted) clip
                    else {
                        val hasCustomClipFraming = abs(clip.canvasZoom - 1.0f) > 0.005f ||
                            abs(clip.canvasPanX) > 0.005f || abs(clip.canvasPanY) > 0.005f ||
                            abs(clip.canvasRotationDeg) > 0.05f || clip.flipX || clip.flipY
                        val protectPerClipFraming = !spec.resetTimeline && co.clipIndex < 0 && !co.applyAll && !co.resetFraming && hasCustomClipFraming
                        var c = clip
                        if (co.resetFraming) {
                            c = c.copy(
                                canvasZoom = 1.0f,
                                canvasPanX = 0f,
                                canvasPanY = 0f,
                                canvasRotationDeg = 0f,
                                canvasFitMode = "fit",
                                flipX = false,
                                flipY = false
                            )
                        }
                        if (co.fitMode.isNotEmpty()) {
                            c = c.copy(canvasFitMode = co.fitMode)
                        }
                        if (protectPerClipFraming) {
                            if (wantsFramingOverwrite) {
                                compilerWarnings += "canvas_ops (${spec.mode}): preserved custom per-clip camera/flip on clip #$idx (pass apply_all=true, reset_framing=true, or clip_index=$idx to override)."
                            }
                        } else {
                        if (co.toggleFitFill) {
                            val clipRatio = c.nativeAspectRatio().coerceIn(0.15f, 4.0f)
                            val currentlyFilled = c.canvasFitMode != "fit" || c.canvasZoom > 1.04f
                            c = if (currentlyFilled) {
                                c.copy(canvasFitMode = "fit", canvasZoom = 1.0f, canvasPanX = 0f, canvasPanY = 0f)
                            } else {
                                val fillRatio = maxOf(resolvedCanvasAr / clipRatio, clipRatio / resolvedCanvasAr)
                                val targetZ = if (fillRatio > 1.03f) fillRatio.coerceIn(1.0f, 3.0f) else 1.35f
                                c.copy(canvasFitMode = "fit", canvasZoom = targetZ, canvasPanX = 0f, canvasPanY = 0f)
                            }
                        }
                        if (co.hasZoom) c = c.copy(canvasZoom = co.zoom.coerceIn(0.1f, 5.0f))
                        if (co.hasPanX) c = c.copy(canvasPanX = co.panX.coerceIn(-1.5f, 1.5f))
                        if (co.hasPanY) c = c.copy(canvasPanY = co.panY.coerceIn(-1.5f, 1.5f))
                        if (co.hasRotation && co.clipIndex >= 0) c = c.copy(canvasRotationDeg = co.rotationDeg.toFloat())
                        if (co.hasFlipHorizontal) {
                            // Global flip=true sets editState.flipHorizontal; preserve per-clip flipX when global flip=false unless explicitly targeting clip/reset!
                            if (co.clipIndex >= 0) {
                                c = c.copy(flipX = co.flipHorizontal)
                            } else if (co.flipHorizontal || co.resetFraming || spec.resetTimeline) {
                                c = c.copy(flipX = false)
                            }
                        }
                        if (co.hasFlipVertical) c = c.copy(flipY = co.flipVertical)

                        if (co.align.isNotEmpty()) {
                            val clipRatio = c.nativeAspectRatio().coerceIn(0.15f, 4.0f)
                            val z = c.canvasZoom.coerceIn(0.5f, 3.0f)
                            val isVert = clipRatio > resolvedCanvasAr + 0.015f
                            val drawnH = (resolvedCanvasAr / clipRatio) * z
                            val drawnW = (clipRatio / resolvedCanvasAr).coerceAtMost(1f) * z
                            val startY = if (drawnH <= 1f) -((1f - drawnH) * 0.5f) else ((drawnH - 1f) * 0.5f)
                            val endY = -startY
                            val startX = if (drawnW <= 1f) -((1f - drawnW) * 0.5f) else ((drawnW - 1f) * 0.5f)
                            val endX = -startX
                            c = when (co.align) {
                                "center", "middle" -> c.copy(canvasPanX = 0f, canvasPanY = 0f)
                                "top" -> c.copy(canvasPanY = startY.coerceIn(-1.5f, 1.5f))
                                "bottom" -> c.copy(canvasPanY = endY.coerceIn(-1.5f, 1.5f))
                                "left" -> c.copy(canvasPanX = startX.coerceIn(-1.5f, 1.5f))
                                "right" -> c.copy(canvasPanX = endX.coerceIn(-1.5f, 1.5f))
                                "start" -> if (isVert) c.copy(canvasPanY = startY.coerceIn(-1.5f, 1.5f)) else c.copy(canvasPanX = startX.coerceIn(-1.5f, 1.5f))
                                "end" -> if (isVert) c.copy(canvasPanY = endY.coerceIn(-1.5f, 1.5f)) else c.copy(canvasPanX = endX.coerceIn(-1.5f, 1.5f))
                                else -> c
                            }
                        }
                        }
                        c
                    }
                }
                if (co.resetFraming && co.clipIndex < 0) {
                    nextZoom = 1.0f; nextPanX = 0f; nextPanY = 0f; nextRot = 0; nextFlip = false; nextFitMode = "fit"
                } else if (co.align.isNotEmpty() && updatedVideoClips.isNotEmpty()) {
                    val sample = updatedVideoClips[co.clipIndex.coerceIn(0, updatedVideoClips.lastIndex)]
                    nextPanX = sample.canvasPanX
                    nextPanY = sample.canvasPanY
                } else if (co.toggleFitFill && updatedVideoClips.isNotEmpty()) {
                    val sample = updatedVideoClips[co.clipIndex.coerceIn(0, updatedVideoClips.lastIndex)]
                    nextZoom = sample.canvasZoom
                    nextFitMode = sample.canvasFitMode
                }
                appliedCanvasOps = true
            }

            if (appliedCanvasOps) {
                next = next.copy(
                    videoClips = updatedVideoClips,
                    aspectRatio = nextAr,
                    canvasPresetId = nextPreset,
                    canvasBgMode = nextBgMode,
                    canvasBgColorHex = nextBgColor,
                    canvasBgGradientEndHex = nextBgGradEnd,
                    canvasBgImageUri = nextBgImageUri,
                    canvasFitMode = nextFitMode,
                    canvasMirrorEdges = nextMirrorEdges,
                    rotationDeg = nextRot,
                    canvasZoom = nextZoom,
                    canvasPanX = nextPanX,
                    canvasPanY = nextPanY,
                    flipHorizontal = nextFlip,
                    cropLeft = nextCL,
                    cropTop = nextCT,
                    cropRight = nextCR,
                    cropBottom = nextCB,
                    cropAspectPreset = nextCP,
                    watermarkEnabled = nextWmEnabled,
                    watermarkX = nextWmX,
                    watermarkY = nextWmY,
                    watermarkScale = nextWmScale,
                    watermarkOpacity = nextWmOpacity
                )
            }
        }

        // ------------------------------------------------------------------
        // MODULE 0B: Full-Control Timeline Commander (Runs BEFORE duration lock!)
        // ------------------------------------------------------------------
        var appliedTimelineOps = 0
        if (spec.resetTimeline && next.videoClips.isNotEmpty()) {
            val base = next.videoClips.first()
            next = next.copy(
                videoClips = listOf(
                    base.copy(
                        trimStartRatio = 0f,
                        trimEndRatio = 1f,
                        sourceMinRatio = 0f,
                        sourceMaxRatio = 1f,
                        speed = 1.0f,
                        transitionOutType = "none"
                    )
                )
            )
            appliedTimelineOps++
        }
        if (spec.timelineOps.isNotEmpty() && next.videoClips.isNotEmpty()) {
            var clips = next.videoClips.toMutableList()
            spec.timelineOps.forEachIndexed { opIdx, op ->
                when (op.op) {
                    "reset_timeline" -> {
                        if (clips.isNotEmpty()) {
                            val base = clips.first()
                            clips = mutableListOf(
                                base.copy(
                                    trimStartRatio = 0f,
                                    trimEndRatio = 1f,
                                    sourceMinRatio = 0f,
                                    sourceMaxRatio = 1f,
                                    speed = 1.0f,
                                    transitionOutType = "none"
                                )
                            )
                            appliedTimelineOps++
                        }
                    }
                    "set_photo_duration" -> {
                        if (op.clipIndex in clips.indices && clips[op.clipIndex].isPhoto) {
                            val dur = op.durationMs.coerceIn(100L, 600_000L)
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
                    "apply_canvas_to_all" -> {
                        if (clips.isNotEmpty()) {
                            val srcIdx = op.clipIndex.coerceIn(0, clips.lastIndex)
                            val src = clips[srcIdx]
                            for (i in clips.indices) {
                                clips[i] = clips[i].copy(
                                    canvasZoom = src.canvasZoom,
                                    canvasPanX = src.canvasPanX,
                                    canvasPanY = src.canvasPanY,
                                    canvasFitMode = src.canvasFitMode,
                                    canvasRotationDeg = src.canvasRotationDeg
                                )
                            }
                            appliedTimelineOps++
                        }
                    }
                    "reset_canvas_framing" -> {
                        if (clips.isNotEmpty()) {
                            if (op.clipIndex < 0) {
                                for (i in clips.indices) {
                                    clips[i] = clips[i].copy(
                                        canvasZoom = 1.0f, canvasPanX = 0f, canvasPanY = 0f,
                                        canvasRotationDeg = 0f, canvasFitMode = "fit",
                                        flipX = false, flipY = false
                                    )
                                }
                            } else if (op.clipIndex in clips.indices) {
                                clips[op.clipIndex] = clips[op.clipIndex].copy(
                                    canvasZoom = 1.0f, canvasPanX = 0f, canvasPanY = 0f,
                                    canvasRotationDeg = 0f, canvasFitMode = "fit",
                                    flipX = false, flipY = false
                                )
                            }
                            appliedTimelineOps++
                        }
                    }
                    "apply_all_photo_duration" -> {
                        val dur = op.durationMs.coerceIn(100L, 600_000L)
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
                            val curVis = c.visibleDurationMs().coerceAtLeast(80L)
                            val span = (c.trimEndRatio - c.trimStartRatio).coerceAtLeast(0.0005f)
                            val sR = when {
                                op.startRatio >= 0f -> op.startRatio.coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                                op.startMs > 0L -> (c.trimStartRatio + span * (op.startMs.toDouble() / curVis.toDouble()).toFloat().coerceIn(0f, 0.98f))
                                    .coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                                else -> c.trimStartRatio
                            }
                            val eR = when {
                                op.endRatio >= 0f -> op.endRatio.coerceIn((sR + 0.0005f).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                                op.endMs > 0L -> (c.trimStartRatio + span * (op.endMs.toDouble() / curVis.toDouble()).toFloat().coerceIn(0.01f, 1f))
                                    .coerceIn((sR + 0.0005f).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                                else -> c.trimEndRatio.coerceAtLeast((sR + 0.0005f).coerceAtMost(c.sourceMaxRatio))
                            }
                            if (eR > sR + 0.0004f) {
                                clips[op.clipIndex] = c.copy(trimStartRatio = sR, trimEndRatio = eR)
                                appliedTimelineOps++
                            } else {
                                compilerWarnings += "trim_clip(${op.clipIndex}) skipped: invalid range"
                            }
                        } else {
                            compilerWarnings += "trim_clip(${op.clipIndex}) skipped: clip index out of bounds (0..${clips.lastIndex})"
                        }
                    }
                    "split_at_ms" -> {
                        val splitRes = splitVideoListAtTime(clips, op.atMs, pendingReverseIds)
                        if (splitRes != null) {
                            clips = splitRes.toMutableList()
                            appliedTimelineOps++
                        } else {
                            val totalNow = clips.sumOf { it.visibleDurationMs() }
                            compilerWarnings += "split_at_ms(${op.atMs}) skipped: within 90ms of clip edge or outside timeline (${totalNow}ms)"
                        }
                    }
                    "delete_clip_index" -> {
                        if (clips.size > 1 && op.clipIndex in clips.indices) {
                            val removed = clips.removeAt(op.clipIndex)
                            pendingReverseIds.remove(removed.id)
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "delete_clip_index(${op.clipIndex}) skipped: invalid index or last remaining clip"
                        }
                    }
                    "delete_range_ms" -> {
                        val rangeStart = op.startMs.coerceAtLeast(0L)
                        val rangeEnd = op.endMs.coerceAtLeast(0L)
                        if (rangeEnd > rangeStart + 80L) {
                            val res = deleteVideoRangeMs(clips, rangeStart, rangeEnd)
                            if (res != null) {
                                clips = res.toMutableList()
                                appliedTimelineOps++
                            } else {
                                compilerWarnings += "delete_range_ms(${rangeStart}..${rangeEnd}) skipped: no matching span"
                            }
                        } else {
                            compilerWarnings += "delete_range_ms(${rangeStart}..${rangeEnd}) skipped: span < 80ms"
                        }
                    }
                    "copy_clip_index" -> {
                        if (op.clipIndex in clips.indices && clips.size < 64) {
                            val srcClip = clips[op.clipIndex]
                            val copyClip = srcClip.copy(id = UUID.randomUUID().toString())
                            if (srcClip.id in pendingReverseIds) pendingReverseIds.add(copyClip.id)
                            clips.add(op.clipIndex + 1, copyClip)
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "copy_clip_index(${op.clipIndex}) skipped: index invalid or clip limit (64) reached"
                        }
                    }
                    "duplicate_clip_index" -> {
                        if (op.clipIndex in clips.indices && clips.size < 64) {
                            val srcClip = clips[op.clipIndex]
                            val dupClip = srcClip.copy(id = UUID.randomUUID().toString())
                            if (srcClip.id in pendingReverseIds) pendingReverseIds.add(dupClip.id)
                            clips.add(dupClip) // Appends duplicate at the end of all clips
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "duplicate_clip_index(${op.clipIndex}) skipped: index invalid or clip limit (64) reached"
                        }
                    }
                    "reverse_clip" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        var marked = 0
                        for (idx in targets) {
                            val c = clips[idx]
                            if (!c.isPhoto) {
                                if (!pendingReverseIds.add(c.id)) pendingReverseIds.remove(c.id)
                                marked++
                            }
                        }
                        if (marked > 0) {
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "reverse_clip(${op.clipIndex}) skipped: invalid index or photo clip"
                        }
                    }
                    "flip_clip_horizontal" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            val c = clips[idx]
                            val newFlipX = if (op.hasCameraFlipX) op.cameraFlipX else !c.flipX
                            clips[idx] = c.copy(flipX = newFlipX)
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                        else compilerWarnings += "flip_clip_horizontal(${op.clipIndex}) skipped: index out of bounds"
                    }
                    "flip_clip_vertical" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            val c = clips[idx]
                            val newFlipY = if (op.hasCameraFlipY) op.cameraFlipY else !c.flipY
                            clips[idx] = c.copy(flipY = newFlipY)
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                        else compilerWarnings += "flip_clip_vertical(${op.clipIndex}) skipped: index out of bounds"
                    }
                    "add_blank_clip" -> {
                        val path = timelineMediaPaths[opIdx]
                        if (!path.isNullOrBlank() && clips.size < 64) {
                            val hex = String.format(java.util.Locale.US, "#%06X", op.chromaColorHex and 0xFFFFFFL)
                            val blankClip = VideoClipItem(
                                id = UUID.randomUUID().toString(),
                                uriString = android.net.Uri.fromFile(java.io.File(path)).toString(),
                                label = "Blank $hex",
                                durationMs = op.durationMs.coerceIn(100L, 600_000L),
                                width = 1080,
                                height = 1920,
                                isPhoto = true,
                                canvasFitMode = next.canvasFitMode
                            )
                            val insertIdx = if (op.clipIndex in 0..clips.size) op.clipIndex else clips.size
                            clips.add(insertIdx, blankClip)
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "add_blank_clip skipped: failed to generate color clip or clip limit reached"
                        }
                    }
                    "add_clip_from_storage" -> {
                        val item = VirtualStorageUriResolver.resolve(op.storageUri, storageItems)
                        if (item != null && item.kind != VirtualMediaKind.AUDIO && clips.size < 64) {
                            val isPhotoItem = item.kind == VirtualMediaKind.PHOTO
                            val resolvedDur = when {
                                isPhotoItem -> op.durationMs.coerceIn(100L, 600_000L)
                                item.durationMs > 0L -> item.durationMs.coerceIn(100L, 3_600_000L)
                                else -> op.durationMs.coerceIn(100L, 600_000L)
                            }
                            val newClip = VideoClipItem(
                                id = UUID.randomUUID().toString(),
                                uriString = item.uriString,
                                label = item.name,
                                durationMs = resolvedDur,
                                width = if (item.width > 0) item.width else 1080,
                                height = if (item.height > 0) item.height else 1920,
                                isPhoto = isPhotoItem,
                                canvasFitMode = next.canvasFitMode,
                                originSlotNumber = item.originClipNumber
                            )
                            val insertIdx = if (op.clipIndex in 0..clips.size) op.clipIndex else clips.size
                            clips.add(insertIdx, newClip)
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "add_clip_from_storage('${op.storageUri}') skipped: not found in Virtual Storage or clip limit reached"
                        }
                    }
                    "screenshot_at_ms" -> {
                        val path = timelineMediaPaths[opIdx]
                        if (!path.isNullOrBlank() && clips.size < 64) {
                            val shotClip = VideoClipItem(
                                id = UUID.randomUUID().toString(),
                                uriString = android.net.Uri.fromFile(java.io.File(path)).toString(),
                                label = "Screenshot ${op.atMs}ms",
                                durationMs = op.durationMs.coerceIn(100L, 600_000L),
                                width = clips.firstOrNull()?.width?.coerceAtLeast(1) ?: 1080,
                                height = clips.firstOrNull()?.height?.coerceAtLeast(1) ?: 1920,
                                isPhoto = true,
                                canvasFitMode = next.canvasFitMode
                            )
                            val splitRes = splitVideoListAtTime(clips, op.atMs, pendingReverseIds)
                            if (splitRes != null) {
                                var cur = 0L
                                var insertAt = splitRes.size
                                for (i in splitRes.indices) {
                                    cur += splitRes[i].visibleDurationMs()
                                    if (kotlin.math.abs(cur - op.atMs) <= 120L) {
                                        insertAt = i + 1
                                        break
                                    }
                                }
                                clips = splitRes.toMutableList()
                                clips.add(insertAt.coerceIn(0, clips.size), shotClip)
                            } else {
                                val insertIdx = if (op.clipIndex in 0..clips.size) op.clipIndex else clips.size
                                clips.add(insertIdx, shotClip)
                            }
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "screenshot_at_ms(${op.atMs}) skipped: frame capture failed"
                        }
                    }
                    "set_clip_order", "reorder_clips" -> {
                        if (op.order.isNotEmpty() && clips.size > 1) {
                            val seen = LinkedHashSet<Int>()
                            val reordered = mutableListOf<com.neurasamu.build.neura_dub.model.VideoClipItem>()
                            for (idx in op.order) {
                                if (idx in clips.indices && seen.add(idx)) {
                                    reordered.add(clips[idx])
                                }
                            }
                            for (i in clips.indices) {
                                if (seen.add(i)) reordered.add(clips[i])
                            }
                            if (reordered.size == clips.size) {
                                clips = reordered
                                appliedTimelineOps++
                            }
                        } else if (op.op == "reorder_clips" && op.clipIndex in clips.indices && op.toIndex in clips.indices && op.clipIndex != op.toIndex) {
                            val moved = clips.removeAt(op.clipIndex)
                            clips.add(op.toIndex, moved)
                            appliedTimelineOps++
                        }
                    }
                    "set_clip_chroma_key" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            val c = clips[idx]
                            val autoEnable = op.hasChromaColor || op.hasChromaStrength || op.hasChromaFeather || op.hasChromaShadow || op.hasChromaSpill
                            clips[idx] = c.copy(
                                chromaKeyEnabled = if (op.hasChromaEnabled) op.chromaEnabled else if (autoEnable) true else op.chromaEnabled,
                                chromaKeyColorHex = if (op.hasChromaColor) op.chromaColorHex else c.chromaKeyColorHex,
                                chromaKeyStrength = if (op.hasChromaStrength) op.chromaStrength.coerceIn(0f, 1f) else c.chromaKeyStrength,
                                chromaKeyFeather = if (op.hasChromaFeather) op.chromaFeather.coerceIn(0f, 1f) else c.chromaKeyFeather,
                                chromaKeyShadow = if (op.hasChromaShadow) op.chromaShadow.coerceIn(0f, 1f) else c.chromaKeyShadow,
                                chromaKeySpill = if (op.hasChromaSpill) op.chromaSpill.coerceIn(0f, 1f) else c.chromaKeySpill
                            )
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                    }
                    "reset_clip_chroma_key" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            clips[idx] = clips[idx].copy(
                                chromaKeyEnabled = false,
                                chromaKeyColorHex = 0xFF00FF00L,
                                chromaKeyStrength = 0.36f,
                                chromaKeyFeather = 0.22f,
                                chromaKeyShadow = 0.35f,
                                chromaKeySpill = 0.55f
                            )
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                    }
                    "enable_cutout" -> {
                        val cIdx = op.clipIndex.coerceIn(0, (clips.size - 1).coerceAtLeast(0))
                        val mode = if (op.style.lowercase() in setOf("background", "clean_background", "bg")) "background" else "person"
                        pendingClipCutouts += (cIdx to mode)
                        appliedTimelineOps++
                    }
                    "clear_cutouts" -> {
                        appliedTimelineOps++
                    }
                    "set_background" -> {
                        val normMode = when (op.bgMode) {
                            "solid", "color", "solid_color" -> "solid_color"
                            "gradient", "grad" -> "gradient"
                            "blur" -> "blur"
                            "image", "photo" -> "image"
                            "black", "none" -> "black"
                            else -> when {
                                op.storageUri.isNotBlank() -> "image"
                                op.hasBgGradientEnd -> "gradient"
                                op.hasBgColor -> "solid_color"
                                else -> "black"
                            }
                        }
                        val resolvedImg = if (op.storageUri.startsWith("storage://")) {
                            VirtualStorageUriResolver.resolve(op.storageUri, storageItems)?.uriString
                        } else op.storageUri.ifBlank { null }
                        next = next.copy(
                            canvasBgMode = normMode,
                            canvasBgColorHex = if (op.hasBgColor) op.bgColorHex else next.canvasBgColorHex,
                            canvasBgGradientEndHex = if (op.hasBgGradientEnd) op.bgGradientEndHex else next.canvasBgGradientEndHex,
                            canvasBgImageUri = if (normMode == "image" && !resolvedImg.isNullOrBlank()) resolvedImg else if (normMode == "black") null else next.canvasBgImageUri
                        )
                        appliedTimelineOps++
                    }
                    "reset_background" -> {
                        next = next.copy(
                            canvasBgMode = "black",
                            canvasBgColorHex = 0xFF000000L,
                            canvasBgGradientEndHex = 0xFF000000L,
                            canvasBgImageUri = null
                        )
                        appliedTimelineOps++
                    }
                    "reset_filter" -> {
                        next = next.copy(
                            filterPresetId = "original",
                            filterStrength = 1.0f,
                            brightness = 0f,
                            contrast = 1f,
                            warmth = 0f,
                            saturation = 1f,
                            highlight = 0f,
                            shadow = 0f,
                            vignette = 0f,
                            sharpness = 0f,
                            clarity = 0f,
                            hslHue = List(8) { 0f },
                            hslSat = List(8) { 0f },
                            hslLum = List(8) { 0f },
                            curveMaster = VideoAdjustEngine.DEFAULT_CURVE,
                            curveRed = VideoAdjustEngine.DEFAULT_CURVE,
                            curveGreen = VideoAdjustEngine.DEFAULT_CURVE,
                            curveBlue = VideoAdjustEngine.DEFAULT_CURVE,
                            lutPath = null,
                            lutName = "",
                            lutStrength = 1.0f
                        )
                        appliedTimelineOps++
                    }
                    "reset_clip_camera" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            clips[idx] = clips[idx].copy(
                                canvasPanX = 0f,
                                canvasPanY = 0f,
                                canvasZoom = 1.0f,
                                canvasRotationDeg = 0f,
                                flipX = false,
                                flipY = false
                            )
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                    }
                    "set_clip_camera" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            val c = clips[idx]
                            clips[idx] = c.copy(
                                canvasPanX = if (op.hasCameraPanX) op.cameraPanX.coerceIn(-1.5f, 1.5f) else c.canvasPanX,
                                canvasPanY = if (op.hasCameraPanY) op.cameraPanY.coerceIn(-1.5f, 1.5f) else c.canvasPanY,
                                canvasZoom = if (op.hasCameraZoom) op.cameraZoom.coerceIn(0.1f, 5.0f) else c.canvasZoom,
                                canvasRotationDeg = if (op.hasCameraRotation) op.cameraRotationDeg.coerceIn(-180f, 180f) else c.canvasRotationDeg,
                                flipX = if (op.hasCameraFlipX) op.cameraFlipX else c.flipX,
                                flipY = if (op.hasCameraFlipY) op.cameraFlipY else c.flipY
                            )
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                    }
                    "set_crop" -> {
                        val targetingPip = op.pipId.isNotBlank() || op.pipIndex >= 0
                        if (targetingPip && next.pipClips.isNotEmpty()) {
                            val pIdx = if (op.pipId.isNotBlank()) next.pipClips.indexOfFirst { it.id == op.pipId }
                            else op.pipIndex
                            if (pIdx in next.pipClips.indices) {
                                val pc = next.pipClips[pIdx]
                                var nL = pc.cropLeft; var nT = pc.cropTop; var nR = pc.cropRight; var nB = pc.cropBottom
                                var nP = pc.cropAspectPreset
                                if (op.hasCropBounds) {
                                    nL = op.cropLeft.coerceIn(0f, 0.92f)
                                    nT = op.cropTop.coerceIn(0f, 0.92f)
                                    nR = op.cropRight.coerceIn((nL + 0.06f).coerceAtMost(1f), 1f)
                                    nB = op.cropBottom.coerceIn((nT + 0.06f).coerceAtMost(1f), 1f)
                                    nP = op.cropPreset.ifBlank { "free" }
                                } else if (op.cropPreset.isNotBlank()) {
                                    nP = op.cropPreset
                                    if (nP != "free") {
                                        val box = computeCenteredCropBox(nP, pc.aspectRatio)
                                        nL = box[0]; nT = box[1]; nR = box[2]; nB = box[3]
                                    }
                                }
                                var nRot = if (op.hasCameraRotation) op.cameraRotationDeg else pc.rotationDeg
                                if (op.cropRotate90Steps > 0) nRot = (nRot + op.cropRotate90Steps * 90f) % 360f
                                var nFlip = if (op.hasCameraFlipX) op.cameraFlipX else pc.flipHorizontal
                                if (op.toggleFlipHorizontal) nFlip = !nFlip
                                val updPips = next.pipClips.toMutableList()
                                updPips[pIdx] = pc.copy(
                                    cropLeft = nL, cropTop = nT, cropRight = nR, cropBottom = nB,
                                    cropAspectPreset = nP, rotationDeg = nRot, flipHorizontal = nFlip
                                )
                                next = next.copy(pipClips = updPips)
                                appliedTimelineOps++
                            }
                        } else {
                            var nL = next.cropLeft; var nT = next.cropTop; var nR = next.cropRight; var nB = next.cropBottom
                            var nP = next.cropAspectPreset
                            if (op.hasCropBounds) {
                                nL = op.cropLeft.coerceIn(0f, 0.92f)
                                nT = op.cropTop.coerceIn(0f, 0.92f)
                                nR = op.cropRight.coerceIn((nL + 0.06f).coerceAtMost(1f), 1f)
                                nB = op.cropBottom.coerceIn((nT + 0.06f).coerceAtMost(1f), 1f)
                                nP = op.cropPreset.ifBlank { "free" }
                            } else if (op.cropPreset.isNotBlank()) {
                                nP = op.cropPreset
                                if (nP != "free") {
                                    val refClip = clips.getOrNull(op.clipIndex.coerceAtLeast(0)) ?: clips.firstOrNull()
                                    val srcAr = refClip?.nativeAspectRatio() ?: (16f / 9f)
                                    val box = computeCenteredCropBox(nP, srcAr)
                                    nL = box[0]; nT = box[1]; nR = box[2]; nB = box[3]
                                }
                            }
                            var nRot = if (op.hasCameraRotation) (((op.cameraRotationDeg.toInt() % 360) + 360) % 360) else next.rotationDeg
                            if (op.cropRotate90Steps > 0) nRot = (nRot + op.cropRotate90Steps * 90) % 360
                            var nFlip = if (op.hasCameraFlipX) op.cameraFlipX else next.flipHorizontal
                            if (op.toggleFlipHorizontal) nFlip = !nFlip
                            next = next.copy(
                                cropLeft = nL, cropTop = nT, cropRight = nR, cropBottom = nB,
                                cropAspectPreset = nP, rotationDeg = nRot, flipHorizontal = nFlip
                            )
                            appliedTimelineOps++
                        }
                    }
                    "reset_crop" -> {
                        val targetingPip = op.pipId.isNotBlank() || op.pipIndex >= 0
                        if (targetingPip && next.pipClips.isNotEmpty()) {
                            val pIdx = if (op.pipId.isNotBlank()) next.pipClips.indexOfFirst { it.id == op.pipId }
                            else op.pipIndex
                            if (pIdx in next.pipClips.indices) {
                                val updPips = next.pipClips.toMutableList()
                                updPips[pIdx] = updPips[pIdx].copy(
                                    cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f, cropAspectPreset = "free"
                                )
                                next = next.copy(pipClips = updPips)
                                appliedTimelineOps++
                            }
                        } else {
                            next = next.copy(
                                cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f, cropAspectPreset = "free"
                            )
                            appliedTimelineOps++
                        }
                    }
                    "set_clip_speed" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        for (idx in targets) {
                            val c = clips[idx]
                            val spd = op.speed.coerceIn(0.1f, 4.0f)
                            clips[idx] = c.copy(
                                speed = spd,
                                keepPitch = if (op.hasKeepPitch) op.keepPitch else c.keepPitch,
                                smoothSlowMo = if (op.hasSmoothSlowMo) op.smoothSlowMo else (spec.smoothSlowMo || spd < 0.92f)
                            )
                        }
                        if (targets.isNotEmpty()) appliedTimelineOps++
                    }
                    "set_clip_stabilize" -> {
                        val targets = if (op.clipIndex < 0) clips.indices.toList()
                        else if (op.clipIndex in clips.indices) listOf(op.clipIndex) else emptyList()
                        val lvl = op.stabilizeLevel.ifBlank { "standard" }
                        var touched = 0
                        for (idx in targets) {
                            val c = clips[idx]
                            if (!c.isPhoto) {
                                clips[idx] = c.copy(stabilizeLevel = lvl)
                                touched++
                            }
                        }
                        if (touched > 0) appliedTimelineOps++
                        else compilerWarnings += "set_clip_stabilize(${op.clipIndex}) skipped: photo clip or invalid index"
                    }
                    "set_clip_transition" -> {
                        if (op.clipIndex in 0 until clips.lastIndex) {
                            clips[op.clipIndex] = clips[op.clipIndex].copy(
                                transitionOutType = op.transitionType,
                                transitionOutDurationMs = op.transitionMs.coerceIn(120L, 1500L),
                                transitionOutCustomJson = op.customTransitionJson
                            )
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "set_clip_transition(${op.clipIndex}) skipped: needs valid seam index (0..${(clips.lastIndex - 1).coerceAtLeast(0)})"
                        }
                    }
                    "apply_all_transitions" -> {
                        if (clips.size > 1) {
                            val dur = op.transitionMs.coerceIn(120L, 1500L)
                            for (i in 0 until clips.lastIndex) {
                                clips[i] = clips[i].copy(
                                    transitionOutType = op.transitionType,
                                    transitionOutDurationMs = dur,
                                    transitionOutCustomJson = op.customTransitionJson
                                )
                            }
                            appliedTimelineOps++
                        } else {
                            compilerWarnings += "apply_all_transitions skipped: fewer than 2 clips"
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
        // MODULE 0C: Audio Track Operations (Split, Trim, Delete Range, Shift, Volume, Speed, Sync Video)
        // ------------------------------------------------------------------
        var appliedAudioOps = 0
        if (spec.audioOps.isNotEmpty()) {
            val (updatedAfterAudio, audioOpCount) = applyAudioOps(next, spec.audioOps, storageItems, compilerWarnings)
            next = updatedAfterAudio
            appliedAudioOps = audioOpCount
        }

        // CRITICAL FIX: Recalculate true timeline duration AFTER timeline_ops & audio_ops!
        var safeTotal = computeEffectiveDurationMs(next, totalDurationMs)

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
            val existingBounds = mutableListOf<Long>()
            var bAcc = 0L
            for (c in clips) {
                bAcc += c.visibleDurationMs()
                existingBounds += bAcc
            }
            for (cutMs in uniqueCuts) {
                if (existingBounds.any { kotlin.math.abs(it - cutMs) < 150L }) continue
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

        // Refresh true timeline duration after cuts & speed ramps before compiling texts, SFX & effects
        safeTotal = computeEffectiveDurationMs(next, safeTotal)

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
        // MODULE 5: Color Grade & Filter Mapping onto EditSnapshot (100% Atomic UI Parity)
        // ------------------------------------------------------------------
        next = applyColorGradeToSnapshot(next, spec)
        val prevPlan = current.activeEffectsPlan
        val isMultiPass = (spec.mode == "merge" || spec.mode == "patch") && prevPlan != null
        val delSet = spec.deleteIds.toSet()

        // ------------------------------------------------------------------
        // MODULE 7A: Kinetic Texts -> Real Editable TextClipItems (Single-Lane Horizontal Packing)
        // ------------------------------------------------------------------
        var addedTexts = 0
        val wantsClearTexts = spec.timelineOps.any { it.op == "clear_texts" }
        val shouldTouchTexts = wantsClearTexts || spec.kineticTexts.isNotEmpty() ||
            (!isMultiPass && next.textClips.any { it.isAiGenerated || it.id.startsWith("ai_txt_") }) ||
            delSet.any { d -> next.textClips.any { it.id == d || it.id == "ai_txt_$d" } }
        if (shouldTouchTexts) {
            val mergedTexts = when {
                wantsClearTexts -> mutableListOf()
                isMultiPass -> next.textClips.filterNot { tc ->
                    tc.id in delSet || tc.id.removePrefix("ai_txt_") in delSet
                }.toMutableList()
                else -> next.textClips.filterNot { it.isAiGenerated || it.id.startsWith("ai_txt_") }.toMutableList()
            }

            // Resolve timestamps against TRUE post-op safeTotal, then sort chronologically for clean Lane-0 packing
            val resolvedInputs = spec.kineticTexts.mapIndexed { idx, kt ->
                val rawStart = if (kt.syncToBeatIndex >= 0 && kt.syncToBeatIndex < detectedBeatsMs.size) {
                    detectedBeatsMs[kt.syncToBeatIndex]
                } else {
                    kt.startMs
                }
                val resolvedStart = rawStart.coerceIn(0L, (safeTotal - 300L).coerceAtLeast(0L))
                val dur = kt.durationMs.coerceIn(300L, (safeTotal - resolvedStart).coerceAtLeast(300L))
                Triple(idx, kt, resolvedStart to dur)
            }.sortedBy { it.third.first }

            for ((idx, kt, span) in resolvedInputs) {
                val (resolvedStart, dur) = span
                val rawId = kt.id.trim()
                // Phase 2 Fix: Preserve user/AI supplied text ID verbatim without mutating with 'ai_txt_' prefix
                val stableId = rawId.ifBlank { "ai_txt_t_$idx" }
                mergedTexts.removeAll { it.id == stableId || it.id == "ai_txt_$stableId" }
                val lane = TextTimelineEngine.findFirstFreeLane(mergedTexts, resolvedStart, dur)
                mergedTexts += TextClipItem(
                    id = stableId,
                    isAiGenerated = true,
                    text = kt.text,
                    startMs = resolvedStart,
                    durationMs = dur,
                    laneIndex = lane,
                    posX = kt.posX.coerceIn(-1.5f, 2.5f),
                    posY = kt.posY.coerceIn(-1.5f, 2.5f),
                    fontId = kt.fontId,
                    fontSizeSp = kt.fontSizeSp,
                    textColorHex = kt.textColorHex,
                    borderColorHex = kt.borderColorHex,
                    borderWidthDp = kt.borderWidthDp,
                    shadowEnabled = kt.shadowEnabled,
                    labelBgColorHex = kt.labelBgColorHex,
                    alignment = kt.alignment.coerceIn(0, 2),
                    maxWidthRatio = kt.maxWidthRatio.coerceIn(0.30f, 0.95f),
                    zOrder = kt.zOrder,
                    animIn = if (kt.customAnimInJson.isNotBlank()) "custom_json" else kt.animIn,
                    animOut = if (kt.customAnimOutJson.isNotBlank()) "custom_json" else kt.animOut,
                    animInDurationMs = kt.animInDurationMs,
                    animOutDurationMs = kt.animOutDurationMs,
                    isBold = kt.isBold,
                    isItalic = kt.isItalic,
                    isUnderline = kt.isUnderline,
                    isAllCaps = kt.isAllCaps,
                    letterSpacing = kt.letterSpacing,
                    lineHeightMult = kt.lineHeightMult,
                    shadowColorHex = kt.shadowColorHex,
                    shadowRadius = kt.shadowRadius,
                    shadowOffsetX = kt.shadowOffsetX,
                    shadowOffsetY = kt.shadowOffsetY,
                    labelCornerDp = kt.labelCornerDp,
                    gradientEnabled = kt.gradientEnabled,
                    gradientStartHex = kt.gradientStartHex,
                    gradientMidHex = kt.gradientMidHex,
                    gradientEndHex = kt.gradientEndHex,
                    gradientAngleDeg = kt.gradientAngleDeg,
                    glowEnabled = kt.glowEnabled,
                    glowColorHex = kt.glowColorHex,
                    glowRadius = kt.glowRadius,
                    skewX = kt.skewX,
                    customStyleName = kt.customStyleName,
                    customAnimInJson = kt.customAnimInJson,
                    customAnimOutJson = kt.customAnimOutJson,
                    customAnimName = kt.customAnimName,
                    scale = kt.scale.coerceIn(0.15f, 14.0f),
                    rotationDeg = kt.rotationDeg,
                    opacity = kt.opacity.coerceIn(0f, 1f),
                    wrapEnabled = kt.wrapEnabled,
                    rotateXDeg = kt.rotateXDeg.coerceIn(-360f, 360f),
                    rotateYDeg = kt.rotateYDeg.coerceIn(-360f, 360f),
                    cameraPerspective = kt.cameraPerspective.coerceIn(4f, 30f),
                    keyframeChannels = kt.keyframeChannels
                )
                addedTexts++
            }
            next = next.copy(textClips = mergedTexts)
        }

        // MODULE 7A-1A: Hybrid Sticky Clips (Animated Vectors, Emojis, GIF/PNG, AI Stickers + 3D Camera + Keyframes)
        if (spec.stickyClips.isNotEmpty()) {
            val mergedStickies = if (spec.mode.equals("merge", ignoreCase = true)) next.stickyClips.toMutableList() else next.stickyClips.filterNot { it.isAiGenerated }.toMutableList()
            for ((idx, sk) in spec.stickyClips.withIndex()) {
                val sid = sk.id.trim().ifBlank { "ai_stk_$idx" }
                mergedStickies.removeAll { it.id == sid }
                val lane = StickyTimelineEngine.findFirstFreeLane(mergedStickies, sk.startMs, sk.durationMs)
                mergedStickies += StickyClipItem(
                    id = sid,
                    kind = sk.kind,
                    label = sk.label,
                    emoji = sk.emoji,
                    vectorPresetId = sk.vectorPresetId,
                    customVectorJson = sk.customVectorJson,
                    filePath = sk.filePath,
                    startMs = sk.startMs.coerceIn(0L, totalDurationMs.coerceAtLeast(1000L)),
                    durationMs = sk.durationMs.coerceIn(250L, 600_000L),
                    laneIndex = lane,
                    posX = sk.posX.coerceIn(-1.5f, 2.5f),
                    posY = sk.posY.coerceIn(-1.5f, 2.5f),
                    scale = sk.scale.coerceIn(0.15f, 12.0f),
                    rotationDeg = sk.rotationDeg,
                    rotateXDeg = sk.rotateXDeg.coerceIn(-360f, 360f),
                    rotateYDeg = sk.rotateYDeg.coerceIn(-360f, 360f),
                    cameraPerspective = sk.cameraPerspective.coerceIn(4f, 30f),
                    flipX = sk.flipX,
                    flipY = sk.flipY,
                    opacity = sk.opacity.coerceIn(0f, 1f),
                    accentColorHex = sk.accentColorHex,
                    secondaryColorHex = sk.secondaryColorHex,
                    animIn = sk.animIn,
                    animOut = sk.animOut,
                    loopAnim = sk.loopAnim,
                    animSpeed = sk.animSpeed.coerceIn(0.25f, 3.0f),
                    isAiGenerated = true,
                    keyframeChannels = sk.keyframeChannels
                )
            }
            next = next.copy(stickyClips = mergedStickies)
        }

        // MODULE 7A-1B: Build 19 Virtual Storage PiP & Canvas Background Ops
        val storagePipOps = spec.timelineOps.filter { it.op == "add_pip_from_storage" }
        if (storagePipOps.isNotEmpty()) {
            val updatedPips = next.pipClips.toMutableList()
            for (op in storagePipOps) {
                val item = VirtualStorageUriResolver.resolve(op.storageUri, storageItems)
                if (item != null && item.kind != VirtualMediaKind.AUDIO && updatedPips.size < 24) {
                    val isPhotoItem = item.kind == VirtualMediaKind.PHOTO
                    val srcDur = if (item.durationMs > 0L) item.durationMs else op.durationMs.coerceIn(200L, 600_000L)
                    val dur = op.durationMs.coerceIn(200L, if (isPhotoItem) 600_000L else srcDur.coerceAtLeast(200L))
                    val ratio = if (item.width > 0 && item.height > 0) {
                        (item.width.toFloat() / item.height.toFloat()).coerceIn(0.25f, 4.0f)
                    } else 1.0f
                    updatedPips += PipClipItem(
                        id = "pip_vs_${UUID.randomUUID().toString().take(8)}",
                        uriString = item.uriString,
                        isPhoto = isPhotoItem,
                        label = item.name,
                        startTimeMs = op.startMs.coerceAtLeast(0L),
                        durationMs = dur,
                        sourceDurationMs = srcDur,
                        x = op.pipX,
                        y = op.pipY,
                        widthFrac = op.pipWidth,
                        aspectRatio = ratio,
                        opacity = op.pipOpacity,
                        blendMode = op.pipBlendMode
                    )
                } else {
                    compilerWarnings += "add_pip_from_storage('${op.storageUri}') skipped: not found in Virtual Storage"
                }
            }
            next = next.copy(pipClips = updatedPips)
        }
        spec.timelineOps.lastOrNull { it.op == "set_canvas_bg_from_storage" }?.let { bgOp ->
            val item = VirtualStorageUriResolver.resolve(bgOp.storageUri, storageItems)
            if (item != null && item.kind == VirtualMediaKind.PHOTO) {
                next = next.copy(canvasBgMode = "image", canvasBgImageUri = item.uriString)
            } else {
                compilerWarnings += "set_canvas_bg_from_storage('${bgOp.storageUri}') skipped: photo not found in Virtual Storage"
            }
        }

        // MODULE 7A-2: AI PIP Ops & Keyframes -> Full 100% Atomic Control onto PIP overlay clips
        next = applyPipOpsToSnapshot(next, spec, delSet, safeTotal, storageItems, compilerWarnings, pendingPipCutouts = pendingPipCutouts)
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
        fun bindWindowToClip(
            cStart: Long,
            cDur: Long,
            rawStartMs: Long,
            rawDurMs: Long,
            hasExplicitStart: Boolean,
            hasExplicitDur: Boolean,
            minDurMs: Long = 16L
        ): Pair<Long, Long> {
            val cEnd = cStart + cDur
            val resolvedStart = if (hasExplicitStart) {
                val candidate = if (rawStartMs in cStart until cEnd) rawStartMs
                else if (rawStartMs in 0L until cDur) cStart + rawStartMs
                else rawStartMs.coerceIn(cStart, (cEnd - minDurMs).coerceAtLeast(cStart))
                candidate.coerceIn(cStart, (cEnd - minDurMs).coerceAtLeast(cStart))
            } else {
                cStart
            }
            val avail = (cEnd - resolvedStart).coerceAtLeast(minDurMs)
            val resolvedDur = if (hasExplicitDur) {
                rawDurMs.coerceIn(minDurMs, avail)
            } else {
                avail
            }
            return resolvedStart to resolvedDur
        }
        val resolvedAdjLayers = spec.adjustmentLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                val (st, du) = bindWindowToClip(cStart, cDur, layer.startMs, layer.durationMs, layer.hasExplicitStartMs, layer.hasExplicitDurationMs, 16L)
                layer.copy(startMs = st, durationMs = du)
            } else layer
        }
        val resolvedSubjectLayers = spec.subjectFxLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                val (st, du) = bindWindowToClip(cStart, cDur, layer.startMs, layer.durationMs, layer.hasExplicitStartMs, layer.hasExplicitDurationMs, 16L)
                layer.copy(startMs = st, durationMs = du)
            } else layer
        }
        val resolvedOverlayLayers = spec.overlayLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                val (st, du) = bindWindowToClip(cStart, cDur, layer.startMs, layer.durationMs, layer.hasExplicitStartMs, layer.hasExplicitDurationMs, 16L)
                layer.copy(startMs = st, durationMs = du)
            } else layer
        }
        val resolvedMaskLayers = spec.maskLayers.map { layer ->
            if (layer.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[layer.clipIndex]
                val (st, du) = bindWindowToClip(cStart, cDur, layer.startMs, layer.durationMs, layer.hasExplicitStartMs, layer.hasExplicitDurationMs, 16L)
                layer.copy(startMs = st, durationMs = du)
            } else layer
        }
        val boundCombos = expandedCombos.map { cb ->
            if (cb.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[cb.clipIndex]
                val (st, du) = bindWindowToClip(cStart, cDur, cb.startMs, cb.durationMs, cb.hasExplicitStartMs, cb.hasExplicitDurationMs || cb.durationMs != 500L, 120L)
                cb.copy(startMs = st, durationMs = du)
            } else cb
        }
        val boundVisuals = expandedVisuals.map { fx ->
            if (fx.clipIndex in clipRanges.indices) {
                val (cStart, cDur) = clipRanges[fx.clipIndex]
                val rel = if (fx.startMs < cDur) fx.startMs else 0L
                val dur = fx.durationMs.coerceIn(120L, (cDur - rel).coerceAtLeast(120L))
                fx.copy(startMs = cStart + rel, durationMs = dur)
            } else fx
        }
        val boundTransitions = expandedTransitions.map { tr ->
            if (tr.clipIndex in clipRanges.indices) {
                val (cStart, _) = clipRanges[tr.clipIndex]
                tr.copy(atMs = cStart)
            } else tr
        }
        val resolvedSfxLayers = spec.sfxLayers.map { sfx ->
            val targetStart = if (sfx.syncToBeatIndex >= 0 && sfx.syncToBeatIndex in detectedBeatsMs.indices) {
                detectedBeatsMs[sfx.syncToBeatIndex]
            } else {
                sfx.startMs
            }
            sfx.copy(startMs = targetStart.coerceIn(0L, safeTotal))
        }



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
                motionTile = if (spec.hasMotionTile) spec.motionTile else prevPlan.motionTile,
                motionTileMirror = if (spec.hasMotionTile) spec.motionTileMirror else prevPlan.motionTileMirror,
                autoMotionBlur = if (spec.hasAutoMotionBlur) spec.autoMotionBlur else prevPlan.autoMotionBlur,
                shutterAngle = if (spec.hasShutterAngle) spec.shutterAngle else prevPlan.shutterAngle,
                perspectiveFov = if (spec.hasPerspectiveFov) spec.perspectiveFov else prevPlan.perspectiveFov,
                detectedBeatMs = if (detectedBeatsMs.isNotEmpty()) detectedBeatsMs else prevPlan.detectedBeatMs,
                speedRamps = if (spec.timelineOps.any { it.op == "clear_speed_ramps" }) spec.speedRamps else if (spec.speedRamps.isNotEmpty()) spec.speedRamps else prevPlan.speedRamps,
                freezeFrames = if (spec.freezeFrames.isNotEmpty()) spec.freezeFrames else prevPlan.freezeFrames,
                cameraKeyframes = if (spec.timelineOps.any { it.op == "clear_camera_keyframes" }) {
                    spec.cameraKeyframes.sortedBy { it.timeMs }
                } else {
                    mergeById(prevPlan.cameraKeyframes, spec.cameraKeyframes) { it.id }.sortedBy { it.timeMs }
                },
                comboAnimations = if (spec.timelineOps.any { it.op == "clear_combo_animations" }) {
                    boundCombos
                } else {
                    mergeById(prevPlan.comboAnimations, boundCombos) { it.id }
                },
                visualEffects = if (spec.timelineOps.any { it.op == "clear_visual_effects" }) {
                    boundVisuals
                } else {
                    mergeById(prevPlan.visualEffects, boundVisuals) { it.id }
                },
                transitions = mergeById(prevPlan.transitions, boundTransitions) { it.id }.sortedBy { it.atMs },
                colorGrade = when {
                    spec.timelineOps.any { it.op == "reset_filter" } || spec.colorGrade.reset -> com.neurasamu.build.neura_dub.model.EffectsColorGradeSpec(enabled = false)
                    spec.colorGrade.enabled -> spec.colorGrade
                    else -> prevPlan.colorGrade
                },
                adjustmentLayers = if (spec.timelineOps.any { it.op == "clear_adjustment_layers" }) {
                    resolvedAdjLayers
                } else {
                    mergeById(prevPlan.adjustmentLayers, resolvedAdjLayers) { it.id }
                },
                subjectFx = when {
                    spec.timelineOps.any { it.op == "clear_subject_fx" } -> com.neurasamu.build.neura_dub.model.EffectsSubjectFxSpec(enabled = false)
                    spec.hasSubjectFx -> spec.subjectFx
                    else -> prevPlan.subjectFx
                },
                subjectFxLayers = if (spec.timelineOps.any { it.op == "clear_subject_fx" }) {
                    resolvedSubjectLayers
                } else {
                    mergeById(prevPlan.subjectFxLayers, resolvedSubjectLayers) { it.id }
                },
                collageLayers = mergeById(prevPlan.collageLayers, compiledCollages) { it.id },
                cutoutReveals = run {
                    val clearCutOps = spec.timelineOps.filter { it.op == "clear_cutouts" }
                    val baseCutouts = if (clearCutOps.isNotEmpty()) {
                        if (clearCutOps.any { it.clipIndex < 0 }) emptyList()
                        else {
                            val clearIndices = clearCutOps.map { it.clipIndex }.toSet()
                            prevPlan.cutoutReveals.filterNot { it.clipIndex in clearIndices }
                        }
                    } else prevPlan.cutoutReveals
                    mergeById(baseCutouts, compiledCutouts) { it.id }
                },
                motionGraphics = mergeById(prevPlan.motionGraphics, expandedGraphics) { "${it.type}_${it.startMs}" },
                overlayLayers = if (spec.timelineOps.any { it.op == "clear_overlay_layers" }) {
                    resolvedOverlayLayers
                } else {
                    mergeById(prevPlan.overlayLayers, resolvedOverlayLayers) { it.id }
                },
                sfxLayers = mergeById(prevPlan.sfxLayers, resolvedSfxLayers) { it.id },
                maskLayers = run {
                    val clearMasks = spec.clearMaskLayers || spec.timelineOps.any { it.op == "clear_masks" }
                    val resetMask = spec.timelineOps.any { it.op == "reset_mask" }
                    when {
                        clearMasks -> resolvedMaskLayers
                        resetMask -> prevPlan.maskLayers.map {
                            it.copy(x = 0.5f, y = 0.5f, width = 0.65f, height = 0.65f, rotationDeg = 0f, feather = 0.08f, cornerRadius = 0.08f, invert = false)
                        }
                        else -> mergeById(prevPlan.maskLayers, resolvedMaskLayers) { it.id }
                    }
                },
                audioAutomations = mergeById(prevPlan.audioAutomations, spec.audioAutomations) { it.id }
            )
        } else {
            CompiledEffectsPlan(
                schemaVersion = spec.schemaVersion,
                name = spec.name,
                smoothSlowMo = spec.smoothSlowMo,
                motionTile = spec.motionTile,
                motionTileMirror = spec.motionTileMirror,
                autoMotionBlur = spec.autoMotionBlur,
                shutterAngle = spec.shutterAngle,
                perspectiveFov = spec.perspectiveFov,
                detectedBeatMs = detectedBeatsMs,
                speedRamps = spec.speedRamps,
                freezeFrames = spec.freezeFrames,
                cameraKeyframes = spec.cameraKeyframes,
                comboAnimations = boundCombos,
                visualEffects = boundVisuals,
                transitions = boundTransitions,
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
            val sfxBaseLane = (baseAudio.filterNot { it.id.startsWith("ai_sfx_") }
                .maxOfOrNull { it.laneIndex } ?: -1) + 1
            for (sfx in resolvedSfxLayers.sortedBy { it.startMs }) {
                val wavPath = sfxWavPaths[sfx.id] ?: continue
                val clipId = "ai_sfx_${sfx.id}"
                baseAudio.removeAll { it.id == clipId }
                val targetLane = findFirstFreeAudioLane(
                    clips = baseAudio,
                    minLane = sfxBaseLane,
                    startMs = sfx.startMs,
                    durationMs = sfx.durationMs
                )
                val newClip = AudioClipItem(
                    id = clipId,
                    kind = ClipKind.MUSIC,
                    title = "SFX: ${sfx.asset.replace('_', ' ')}",
                    sourcePathOrUri = wavPath,
                    isUri = false,
                    startMs = sfx.startMs,
                    durationMs = sfx.durationMs,
                    laneIndex = targetLane,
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
                baseAudio += newClip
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
            addedSfxCount = addedSfxCount,
            appliedAudioOps = appliedAudioOps,
            appliedCanvasOps = appliedCanvasOps,
            effectiveTotalDurationMs = computeEffectiveDurationMs(next, safeTotal),
            warnings = compilerWarnings,
            pendingReverseClipIds = pendingReverseIds.toList(),
            pendingPipCutouts = pendingPipCutouts.distinctBy { it.first },
            pendingClipCutouts = pendingClipCutouts.distinctBy { it.first }
        )
    }


    private fun applyColorGradeToSnapshot(
        initial: EditSnapshot,
        spec: MakeEffectsSpec
    ): EditSnapshot {
        var next = initial
        if (spec.colorGrade.enabled || spec.colorGrade.reset) {
            val cg = spec.colorGrade
            if (cg.reset) {
                next = next.copy(
                    filterPresetId = "original",
                    filterStrength = 1.0f,
                    brightness = 0f,
                    contrast = 1f,
                    warmth = 0f,
                    saturation = 1f,
                    highlight = 0f,
                    shadow = 0f,
                    vignette = 0f,
                    sharpness = 0f,
                    clarity = 0f,
                    hslHue = List(8) { 0f },
                    hslSat = List(8) { 0f },
                    hslLum = List(8) { 0f },
                    curveMaster = VideoAdjustEngine.DEFAULT_CURVE,
                    curveRed = VideoAdjustEngine.DEFAULT_CURVE,
                    curveGreen = VideoAdjustEngine.DEFAULT_CURVE,
                    curveBlue = VideoAdjustEngine.DEFAULT_CURVE,
                    lutPath = null,
                    lutName = "",
                    lutStrength = 1.0f
                )
            }
            if (cg.enabled) {
                val matchedPreset = if (cg.hasPreset || cg.presetId != "original") {
                    VideoAdjustEngine.FILTER_PRESETS.firstOrNull { it.id == cg.presetId }?.id ?: "original"
                } else next.filterPresetId
                val nextFilterStrength = if (cg.hasPresetIntensity || cg.presetIntensity != 1.0f) cg.presetIntensity.coerceIn(0f, 1f) else next.filterStrength
                val touchBright = cg.hasBrightness || cg.hasExposure || abs(cg.brightness) > 0.0001f || abs(cg.exposure) > 0.0001f
                val combinedBright = if (touchBright) (cg.brightness * 0.45f + cg.exposure * 0.35f).coerceIn(-0.6f, 0.6f) else next.brightness
                val touchContrast = cg.hasContrast || cg.hasClarity || abs(cg.contrast) > 0.0001f || abs(cg.clarity) > 0.0001f
                val combinedContrast = if (touchContrast) (1.0f + cg.contrast * 0.65f + cg.clarity * 0.22f).coerceIn(0.35f, 2.2f) else next.contrast
                val touchSat = cg.hasSaturation || cg.hasVibrance || abs(cg.saturation) > 0.0001f || abs(cg.vibrance) > 0.0001f
                val combinedSat = if (touchSat) (1.0f + cg.saturation * 0.85f + cg.vibrance * 0.45f).coerceIn(0f, 2.4f) else next.saturation
                val touchSharp = cg.hasSharpen || cg.hasClarity || abs(cg.sharpen) > 0.0001f || abs(cg.clarity) > 0.0001f
                val combinedSharp = if (touchSharp) (cg.sharpen + cg.clarity * 0.4f).coerceIn(0f, 1f) else next.sharpness

                val hList = when {
                    cg.hasHslHue -> cg.hslHue
                    abs(cg.hslHueShift) > 0.005f -> List(8) { cg.hslHueShift }
                    else -> next.hslHue
                }
                val sList = when {
                    cg.hasHslSat -> cg.hslSat
                    abs(cg.hslSatShift) > 0.005f -> List(8) { cg.hslSatShift }
                    else -> next.hslSat
                }
                val lList = when {
                    cg.hasHslLum -> cg.hslLum
                    abs(cg.hslLumShift) > 0.005f -> List(8) { cg.hslLumShift }
                    else -> next.hslLum
                }
                val nextLutPath = when {
                    cg.clearLut -> null
                    cg.hasLut -> cg.lutPath
                    else -> next.lutPath
                }
                val nextLutName = when {
                    cg.clearLut -> ""
                    cg.hasLut -> cg.lutName.ifBlank { cg.lutPath?.substringAfterLast('/') ?: "" }
                    else -> next.lutName
                }
                val nextLutStrength = when {
                    cg.clearLut -> 1.0f
                    cg.hasLutStrength -> cg.lutStrength.coerceIn(0f, 1f)
                    else -> next.lutStrength
                }

                next = next.copy(
                    filterPresetId = matchedPreset,
                    filterStrength = nextFilterStrength,
                    brightness = combinedBright,
                    contrast = combinedContrast,
                    warmth = if (cg.hasTemperature || abs(cg.temperature) > 0.0001f) cg.temperature.coerceIn(-1f, 1f) else next.warmth,
                    saturation = combinedSat,
                    highlight = if (cg.hasHighlights || abs(cg.highlights) > 0.0001f) cg.highlights.coerceIn(-1f, 1f) else next.highlight,
                    shadow = if (cg.hasShadows || abs(cg.shadows) > 0.0001f) cg.shadows.coerceIn(-1f, 1f) else next.shadow,
                    vignette = if (cg.hasVignette || abs(cg.vignette) > 0.0001f) cg.vignette.coerceIn(0f, 1f) else next.vignette,
                    sharpness = combinedSharp,
                    clarity = if (cg.hasClarity || abs(cg.clarity) > 0.0001f) cg.clarity.coerceIn(0f, 1f) else next.clarity,
                    hslHue = hList,
                    hslSat = sList,
                    hslLum = lList,
                    curveMaster = if (cg.hasCurveMaster) cg.curveMaster else next.curveMaster,
                    curveRed = if (cg.hasCurveRed) cg.curveRed else next.curveRed,
                    curveGreen = if (cg.hasCurveGreen) cg.curveGreen else next.curveGreen,
                    curveBlue = if (cg.hasCurveBlue) cg.curveBlue else next.curveBlue,
                    lutPath = nextLutPath,
                    lutName = nextLutName,
                    lutStrength = nextLutStrength
                )
            }
        }
        return next
    }

    private fun applyPipOpsToSnapshot(
        initial: EditSnapshot,
        spec: MakeEffectsSpec,
        delSet: Set<String>,
        safeTotal: Long,
        storageItems: List<VirtualStorageItem>,
        compilerWarnings: MutableList<String> = mutableListOf(),
        pendingPipCutouts: MutableList<Pair<String, String>> = mutableListOf()
    ): EditSnapshot {
        var next = initial
        val pipTimelineOps = spec.timelineOps.filter { it.op in setOf("split_pip", "copy_pip", "duplicate_pip", "delete_pip") }
        val hasPipDeleteIds = delSet.any { d -> next.pipClips.any { it.id == d } }
        if ((spec.pipKeyframes.isNotEmpty() || pipTimelineOps.isNotEmpty() || hasPipDeleteIds) && next.pipClips.isNotEmpty()) {
            val updatedPips = next.pipClips.filterNot { it.id in delSet }.toMutableList()
            fun findPipIdx(pipId: String, pipIdx: Int): Int = when {
                pipId.isNotBlank() -> updatedPips.indexOfFirst { it.id == pipId }
                pipIdx in updatedPips.indices -> pipIdx
                else -> -1
            }
            fun executePipAction(idx: Int, action: String, atMs: Long) {
                if (idx !in updatedPips.indices) return
                val src = updatedPips[idx]
                when (action) {
                    "delete" -> updatedPips.removeAt(idx)
                    "split" -> {
                        if (src.durationMs >= 500L && updatedPips.size < 24) {
                            val splitAt = if (atMs > src.startTimeMs + 200L && atMs < src.startTimeMs + src.durationMs - 200L) {
                                atMs
                            } else {
                                src.startTimeMs + (src.durationMs / 2L)
                            }
                            val leftDur = (splitAt - src.startTimeMs).coerceAtLeast(200L)
                            val rightDur = (src.startTimeMs + src.durationMs - splitAt).coerceAtLeast(200L)
                            val left = src.copy(durationMs = leftDur)
                            val right = src.copy(
                                id = "pip_${UUID.randomUUID().toString().take(8)}",
                                startTimeMs = splitAt,
                                durationMs = rightDur,
                                trimStartMs = src.trimStartMs + (leftDur * src.speed).toLong()
                            )
                            updatedPips[idx] = left
                            updatedPips.add(idx + 1, right)
                        }
                    }
                    "copy" -> {
                        if (updatedPips.size < 24) {
                            val startAt = (if (atMs >= 0L) atMs else src.startTimeMs).coerceIn(0L, (safeTotal - 200L).coerceAtLeast(0L))
                            val copied = src.copy(
                                id = "pip_${UUID.randomUUID().toString().take(8)}",
                                startTimeMs = startAt,
                                laneIndex = (src.laneIndex + 1).coerceAtMost(12),
                                x = (src.x + 0.03f).coerceAtMost(0.92f),
                                y = (src.y + 0.03f).coerceAtMost(0.92f)
                            )
                            updatedPips += copied
                        }
                    }
                    "duplicate" -> {
                        if (updatedPips.size < 24) {
                            val nextStart = (src.startTimeMs + src.durationMs + 40L).coerceAtMost((safeTotal - 200L).coerceAtLeast(0L))
                            val dup = src.copy(
                                id = "pip_${UUID.randomUUID().toString().take(8)}",
                                startTimeMs = nextStart,
                                laneIndex = (src.laneIndex + 1).coerceAtMost(12),
                                x = (src.x + 0.04f).coerceAtMost(0.90f),
                                y = (src.y + 0.04f).coerceAtMost(0.90f)
                            )
                            updatedPips += dup
                        }
                    }
                }
            }
            for (pk in spec.pipKeyframes) {
                val targetIdx = findPipIdx(pk.pipId, pk.pipIndex)
                if (targetIdx >= 0) {
                    val prev = updatedPips[targetIdx]
                    val mergedChannels = prev.keyframeChannels.toMutableMap().apply {
                        putAll(pk.keyframeChannels)
                    }
                    var nextPanX = if (pk.resetCamera) 0f else prev.canvasPanX
                    var nextPanY = if (pk.resetCamera) 0f else prev.canvasPanY
                    var nextZoom = if (pk.resetCamera) 1.0f else prev.canvasZoom
                    var nextCamRot = if (pk.resetCamera) 0f else prev.canvasRotationDeg
                    if (pk.hasCameraPanX) nextPanX = pk.cameraPanX.coerceIn(-1.5f, 1.5f)
                    if (pk.hasCameraPanY) nextPanY = pk.cameraPanY.coerceIn(-1.5f, 1.5f)
                    if (pk.hasCameraZoom) nextZoom = pk.cameraZoom.coerceIn(0.1f, 5.0f)
                    if (pk.hasCameraRotation) nextCamRot = pk.cameraRotationDeg.coerceIn(-180f, 180f)

                    var nextPipPlan = prev.effectsPlan
                    if (pk.clearCameraKeyframes || pk.cameraKeyframes.isNotEmpty() ||
                        pk.clearComboAnimations || pk.comboAnimations.isNotEmpty() ||
                        pk.clearVisualEffects || pk.visualEffects.isNotEmpty() ||
                        pk.clearOverlayLayers || pk.overlayLayers.isNotEmpty() ||
                        pk.clearMaskLayers || pk.maskLayers.isNotEmpty() ||
                        pk.clearAdjustmentLayers || pk.adjustmentLayers.isNotEmpty() ||
                        pk.clearSpeedRamps || pk.speedRamps.isNotEmpty()
                    ) {
                        val basePlan = nextPipPlan ?: CompiledEffectsPlan()
                        fun <T> mergePipItems(oldList: List<T>, incoming: List<T>, clear: Boolean, idOf: (T) -> String): List<T> {
                            if (clear) return incoming
                            if (incoming.isEmpty()) return oldList
                            val list = oldList.toMutableList()
                            for (it in incoming) {
                                val id = idOf(it)
                                val idx = if (id.isNotBlank()) list.indexOfFirst { x -> idOf(x) == id } else -1
                                if (idx >= 0) list[idx] = it else list += it
                            }
                            return list
                        }
                        nextPipPlan = basePlan.copy(
                            cameraKeyframes = mergePipItems(basePlan.cameraKeyframes, pk.cameraKeyframes, pk.clearCameraKeyframes) { it.id }.sortedBy { it.timeMs },
                            comboAnimations = mergePipItems(basePlan.comboAnimations, pk.comboAnimations, pk.clearComboAnimations) { it.id },
                            visualEffects = mergePipItems(basePlan.visualEffects, pk.visualEffects, pk.clearVisualEffects) { it.id },
                            overlayLayers = mergePipItems(basePlan.overlayLayers, pk.overlayLayers, pk.clearOverlayLayers) { it.id },
                            maskLayers = mergePipItems(basePlan.maskLayers, pk.maskLayers, pk.clearMaskLayers) { it.id },
                            adjustmentLayers = mergePipItems(basePlan.adjustmentLayers, pk.adjustmentLayers, pk.clearAdjustmentLayers) { it.id },
                            speedRamps = when {
                                pk.clearSpeedRamps -> pk.speedRamps
                                pk.speedRamps.isNotEmpty() -> pk.speedRamps
                                else -> basePlan.speedRamps
                            }
                        )
                    }

                    var pCL = prev.cropLeft; var pCT = prev.cropTop; var pCR = prev.cropRight; var pCB = prev.cropBottom
                    var pCP = prev.cropAspectPreset
                    if (pk.resetCrop) {
                        pCL = 0f; pCT = 0f; pCR = 1f; pCB = 1f; pCP = "free"
                    } else if (pk.hasCrop) {
                        if (pk.hasCropExplicitBounds) {
                            pCL = pk.cropLeft.coerceIn(0f, 0.92f)
                            pCT = pk.cropTop.coerceIn(0f, 0.92f)
                            pCR = pk.cropRight.coerceIn((pCL + 0.06f).coerceAtMost(1f), 1f)
                            pCB = pk.cropBottom.coerceIn((pCT + 0.06f).coerceAtMost(1f), 1f)
                            pCP = pk.cropAspectPreset.ifBlank { "free" }
                        } else {
                            pCP = pk.cropAspectPreset.ifBlank { "free" }
                            if (pCP != "free") {
                                val box = computeCenteredCropBox(pCP, prev.aspectRatio)
                                pCL = box[0]; pCT = box[1]; pCR = box[2]; pCB = box[3]
                            }
                        }
                    }
                    var pRot = if (pk.hasRotation) pk.rotationDeg else prev.rotationDeg
                    if (pk.rotate90Steps > 0) pRot = (pRot + pk.rotate90Steps * 90f) % 360f
                    var pFlip = if (pk.hasFlipHorizontal) pk.flipHorizontal else prev.flipHorizontal
                    if (pk.toggleFlipHorizontal) pFlip = !pFlip

                    updatedPips[targetIdx] = prev.copy(
                        blendMode = if (pk.blendMode.isNotBlank()) pk.blendMode else prev.blendMode,
                        blurRadius = pk.blurRadius ?: prev.blurRadius,
                        keyframeChannels = mergedChannels,
                        canvasPanX = nextPanX,
                        canvasPanY = nextPanY,
                        canvasZoom = nextZoom,
                        canvasRotationDeg = nextCamRot,
                        effectsPlan = nextPipPlan,
                        cropLeft = pCL,
                        cropTop = pCT,
                        cropRight = pCR,
                        cropBottom = pCB,
                        cropAspectPreset = pCP,
                        rotationDeg = pRot,
                        flipHorizontal = pFlip,
                        animationIn = if (pk.animationIn.isNotEmpty()) pk.animationIn else prev.animationIn,
                        animationOut = if (pk.animationOut.isNotEmpty()) pk.animationOut else prev.animationOut,
                        maskShape = when {
                            pk.resetMask -> "none"
                            pk.hasMaskShape -> pk.maskShape
                            else -> prev.maskShape
                        },
                        maskFeather = when {
                            pk.resetMask -> 0.05f
                            pk.hasMaskFeather -> pk.maskFeather
                            else -> prev.maskFeather
                        },
                        maskPosX = when {
                            pk.resetMask -> 0.5f
                            pk.hasMaskPosX -> pk.maskPosX
                            else -> prev.maskPosX
                        },
                        maskPosY = when {
                            pk.resetMask -> 0.5f
                            pk.hasMaskPosY -> pk.maskPosY
                            else -> prev.maskPosY
                        },
                        maskRotationDeg = when {
                            pk.resetMask -> 0f
                            pk.hasMaskRotation -> pk.maskRotationDeg
                            else -> prev.maskRotationDeg
                        },
                        maskSpace = when {
                            pk.resetMask -> "local"
                            pk.hasMaskSpace -> pk.maskSpace
                            else -> prev.maskSpace
                        },
                        chromaKeyEnabled = when {
                            pk.resetChromaKey -> false
                            pk.hasChromaEnabled -> pk.chromaEnabled
                            pk.hasChromaColor || pk.hasChromaStrength || pk.hasChromaFeather || pk.hasChromaShadow || pk.hasChromaSpill -> true
                            else -> prev.chromaKeyEnabled
                        },
                        chromaKeyColorHex = when {
                            pk.resetChromaKey -> 0xFF00FF00L
                            pk.hasChromaColor -> pk.chromaColorHex
                            else -> prev.chromaKeyColorHex
                        },
                        chromaKeyStrength = when {
                            pk.resetChromaKey -> 0.36f
                            pk.hasChromaStrength -> pk.chromaStrength
                            else -> prev.chromaKeyStrength
                        },
                        chromaKeyFeather = when {
                            pk.resetChromaKey -> 0.22f
                            pk.hasChromaFeather -> pk.chromaFeather
                            else -> prev.chromaKeyFeather
                        },
                        chromaKeyShadow = when {
                            pk.resetChromaKey -> 0.35f
                            pk.hasChromaShadow -> pk.chromaShadow
                            else -> prev.chromaKeyShadow
                        },
                        chromaKeySpill = when {
                            pk.resetChromaKey -> 0.55f
                            pk.hasChromaSpill -> pk.chromaSpill
                            else -> prev.chromaKeySpill
                        },
                        cutoutPath = when {
                            pk.clearCutout -> null
                            pk.hasCutoutPath -> pk.cutoutPath
                            else -> prev.cutoutPath
                        },
                        backgroundColorHex = when {
                            pk.clearBackground -> 0x00000000L
                            pk.hasBgColor -> pk.backgroundColorHex
                            else -> prev.backgroundColorHex
                        },
                        filterPresetId = when {
                            pk.clearAdjustmentLayers && !pk.hasFilterPreset -> "original"
                            pk.hasFilterPreset -> VideoAdjustEngine.FILTER_PRESETS.firstOrNull { it.id == pk.filterPresetId }?.id ?: "original"
                            else -> prev.filterPresetId
                        },
                        x = if (pk.hasPosX) pk.posX else prev.x,
                        y = if (pk.hasPosY) pk.posY else prev.y,
                        widthFrac = if (pk.hasWidthFrac) pk.widthFrac else prev.widthFrac,
                        opacity = if (pk.hasOpacity) pk.opacity else prev.opacity,
                        cornerRadius = if (pk.hasCornerRadius) pk.cornerRadius else prev.cornerRadius,
                        borderWidthDp = if (pk.hasBorderWidth) pk.borderWidthDp else prev.borderWidthDp,
                        borderColorHex = if (pk.hasBorderColor) pk.borderColorHex else prev.borderColorHex,
                        startTimeMs = if (pk.hasStartTimeMs) pk.startTimeMs else prev.startTimeMs,
                        durationMs = if (pk.hasDurationMs) pk.durationMs else prev.durationMs,
                        trimStartMs = if (pk.hasTrimStartMs) pk.trimStartMs else prev.trimStartMs,
                        laneIndex = if (pk.hasLaneIndex) pk.laneIndex else prev.laneIndex,
                        speed = if (pk.hasSpeed) pk.speed else prev.speed,
                        volume = if (pk.hasVolume) pk.volume else prev.volume,
                        isReversed = when {
                            pk.toggleReverse -> !prev.isReversed
                            pk.hasIsReversed -> pk.isReversed
                            else -> prev.isReversed
                        },
                        uriString = if (pk.replaceStorageUri.isNotBlank()) {
                            val repl = if (pk.replaceStorageUri.startsWith("storage://")) {
                                VirtualStorageUriResolver.resolve(pk.replaceStorageUri, storageItems)?.uriString
                            } else pk.replaceStorageUri
                            repl ?: prev.uriString
                        } else prev.uriString
                    )
                    if (pk.enableCutout && !pk.clearCutout && !pk.hasCutoutPath) {
                        pendingPipCutouts += (updatedPips[targetIdx].id to pk.cutoutMode)
                    }
                    if (pk.pipAction.isNotEmpty()) {
                        executePipAction(targetIdx, pk.pipAction, pk.actionAtMs)
                    }
                } else {
                    compilerWarnings += "pip_ops target '${pk.pipId.ifBlank { "index=${pk.pipIndex}" }}' skipped: PiP clip not found (total=${updatedPips.size})."
                }
            }
            for (pOp in pipTimelineOps) {
                val pIdx = findPipIdx(pOp.pipId, if (pOp.pipIndex >= 0) pOp.pipIndex else pOp.clipIndex)
                val act = pOp.op.removeSuffix("_pip")
                executePipAction(pIdx, act, pOp.atMs)
            }
            next = next.copy(pipClips = updatedPips)
        }
        return next
    }

    private fun computeEffectiveDurationMs(snapshot: EditSnapshot, fallbackMs: Long): Long {
        val videoDur = snapshot.videoClips.sumOf { it.visibleDurationMs() }
        val audioMaxEnd = snapshot.audioClips.maxOfOrNull { it.endMs() } ?: 0L
        return maxOf(videoDur, audioMaxEnd, if (videoDur > 0L) 1000L else fallbackMs).coerceAtLeast(1000L)
    }

    private fun mapAspectRatioToPreset(ratio: String): Pair<String, String> = when (ratio.trim().lowercase()) {
        "16:9", "16_9" -> "16_9" to "16:9"
        "tiktok_9_16", "tiktok" -> "tiktok_9_16" to "9:16"
        "9:16", "9_16" -> "9_16" to "9:16"
        "1:1", "1_1" -> "1_1" to "1:1"
        "4:5", "4_5" -> "4_5" to "4:5"
        "3:4", "3_4" -> "3_4" to "3:4"
        "4:3", "4_3" -> "4_3" to "4:3"
        "2:3", "2_3" -> "2_3" to "2:3"
        "3:2", "3_2" -> "3_2" to "3:2"
        "2.35:1", "235_1" -> "235_1" to "2.35:1"
        "2:1", "2_1" -> "2_1" to "2:1"
        "1:2", "1_2" -> "1_2" to "1:2"
        "original", "fit" -> "fit" to "Fit"
        else -> "fit" to "Fit"
    }

    private fun findFirstFreeAudioLane(
        clips: List<AudioClipItem>,
        minLane: Int,
        startMs: Long,
        durationMs: Long
    ): Int {
        val endMs = startMs + durationMs.coerceAtLeast(100L)
        for (lane in minLane until (minLane + 16)) {
            val overlaps = clips.any { other ->
                other.laneIndex == lane && startMs < other.endMs() && endMs > other.startMs
            }
            if (!overlaps) return lane
        }
        return minLane
    }

    private fun deleteVideoRangeMs(
        clips: List<VideoClipItem>,
        startMs: Long,
        endMs: Long
    ): List<VideoClipItem>? {
        if (clips.isEmpty() || endMs <= startMs + 100L) return null
        var working = clips
        splitVideoListAtTime(working, endMs)?.let { working = it }
        splitVideoListAtTime(working, startMs)?.let { working = it }
        val kept = mutableListOf<VideoClipItem>()
        var cursor = 0L
        var removedAny = false
        for (c in working) {
            val vis = c.visibleDurationMs()
            val cEnd = cursor + vis
            val mid = cursor + vis / 2L
            if (mid in startMs..endMs && (kept.isNotEmpty() || cEnd < working.sumOf { it.visibleDurationMs() })) {
                removedAny = true
            } else {
                kept += c
            }
            cursor = cEnd
        }
        return if (removedAny && kept.isNotEmpty()) kept else null
    }

    private fun applyAudioOps(
        snapshot: EditSnapshot,
        ops: List<com.neurasamu.build.neura_dub.model.EffectsAudioOp>,
        storageItems: List<VirtualStorageItem> = emptyList(),
        compilerWarnings: MutableList<String> = mutableListOf()
    ): Pair<EditSnapshot, Int> {
        var videoClips = snapshot.videoClips.toMutableList()
        var audioClips = snapshot.audioClips.toMutableList()
        var applied = 0

        fun findTargetIndices(op: com.neurasamu.build.neura_dub.model.EffectsAudioOp): List<Int> {
            if (op.trackId.isNotBlank()) {
                val exact = audioClips.indexOfFirst { it.id == op.trackId || it.title.equals(op.trackId, ignoreCase = true) }
                if (exact >= 0) return listOf(exact)
            }
            return if (op.clipIndex in audioClips.indices) listOf(op.clipIndex) else emptyList()
        }

        for (op in ops) {
            when (op.op) {
                "add_audio_from_storage" -> {
                    val item = VirtualStorageUriResolver.resolve(op.storageUri, storageItems)
                    if (item != null && audioClips.size < 40) {
                        val rawDur = when {
                            item.durationMs > 0L -> item.durationMs.coerceIn(100L, 3_600_000L)
                            op.endMs > op.startMs -> (op.endMs - op.startMs).coerceIn(100L, 3_600_000L)
                            else -> 10_000L
                        }
                        val targetEndRatio = if (op.endMs > op.startMs && op.endMs - op.startMs < rawDur) {
                            ((op.endMs - op.startMs).toFloat() / rawDur.toFloat()).coerceIn(0.01f, 1.0f)
                        } else if (op.endRatio in 0.02f..1.0f) {
                            op.endRatio
                        } else 1.0f
                        val targetStartRatio = if (op.startRatio in 0f..0.98f && op.startRatio < targetEndRatio) op.startRatio else 0f
                        val effDur = ((rawDur * (targetEndRatio - targetStartRatio)) / op.speed.coerceIn(0.25f, 4.0f)).toLong().coerceAtLeast(100L)
                        val lane = if (op.laneIndex in 0 until AudioTimelineConstants.MAX_AUDIO_TRACKS) {
                            op.laneIndex
                        } else {
                            findFirstFreeAudioLane(audioClips, 0, op.startMs.coerceAtLeast(0L), effDur)
                        }
                        val addedAudio = AudioClipItem(
                            id = op.trackId.ifBlank { "aud_${UUID.randomUUID().toString().take(8)}" },
                            kind = ClipKind.MUSIC,
                            title = item.name.substringBeforeLast('.').ifBlank { item.name },
                            sourcePathOrUri = item.uriString,
                            isUri = true,
                            startMs = op.startMs.coerceAtLeast(0L),
                            durationMs = rawDur,
                            trimStartRatio = targetStartRatio,
                            trimEndRatio = targetEndRatio,
                            laneIndex = lane,
                            volume = if (op.muted) 0f else op.volume.coerceIn(0f, 4.0f),
                            isMuted = op.muted,
                            speed = op.speed.coerceIn(0.25f, 4.0f),
                            fadeInSec = op.fadeInSec.coerceIn(0f, 15f),
                            fadeOutSec = op.fadeOutSec.coerceIn(0f, 15f),
                            enhanceEngineEnabled = false
                        )
                        audioClips.add(addedAudio)
                        applied++
                    } else {
                        compilerWarnings += "add_audio_from_storage('${op.storageUri}') skipped: not found in Virtual Storage or audio limit reached"
                    }
                }
                "duplicate_audio" -> {
                    val idx = findTargetIndices(op).firstOrNull()
                    if (idx != null && idx in audioClips.indices && audioClips.size < 40) {
                        val orig = audioClips[idx]
                        val copyStart = if (op.atMs > 0L) op.atMs else orig.endMs()
                        audioClips.add(
                            orig.copy(
                                id = UUID.randomUUID().toString(),
                                title = "${orig.title} (Copy)",
                                startMs = copyStart
                            )
                        )
                        applied++
                    }
                }
                "delete_audio_index" -> {
                    val idx = findTargetIndices(op).firstOrNull()
                    if (idx != null && idx in audioClips.indices) {
                        audioClips.removeAt(idx)
                        applied++
                    }
                }
                "split_audio_at_ms" -> {
                    val splitAt = op.atMs
                    val targetIdx = if (op.trackId.isNotBlank()) {
                        audioClips.indexOfFirst { it.id == op.trackId && splitAt > it.startMs + 120L && splitAt < it.endMs() - 120L }
                    } else {
                        audioClips.indexOfFirst { splitAt > it.startMs + 120L && splitAt < it.endMs() - 120L }
                    }
                    if (targetIdx >= 0) {
                        val c = audioClips[targetIdx]
                        val effDur = c.effectiveDurationMs().coerceAtLeast(100L)
                        val frac = ((splitAt - c.startMs).toFloat() / effDur.toFloat()).coerceIn(0.02f, 0.98f)
                        val splitRatio = c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * frac
                        val left = c.copy(trimEndRatio = splitRatio)
                        val right = c.copy(
                            id = UUID.randomUUID().toString(),
                            title = "${c.title} (2)",
                            startMs = splitAt,
                            trimStartRatio = splitRatio
                        )
                        audioClips.removeAt(targetIdx)
                        audioClips.add(targetIdx, right)
                        audioClips.add(targetIdx, left)
                        applied++
                    }
                }
                "trim_audio" -> {
                    for (idx in findTargetIndices(op)) {
                        val c = audioClips[idx]
                        val newStartR = if (op.startRatio >= 0f) {
                            op.startRatio.coerceIn(0f, 0.98f)
                        } else if (op.startMs > c.startMs && c.effectiveDurationMs() > 100L) {
                            val frac = ((op.startMs - c.startMs).toFloat() / c.effectiveDurationMs().toFloat()).coerceIn(0f, 0.96f)
                            c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * frac
                        } else c.trimStartRatio
                        val newEndR = if (op.endRatio >= 0f) {
                            op.endRatio.coerceIn((newStartR + 0.01f).coerceAtMost(1f), 1f)
                        } else if (op.endMs > c.startMs && op.endMs < c.endMs() && c.effectiveDurationMs() > 100L) {
                            val frac = ((op.endMs - c.startMs).toFloat() / c.effectiveDurationMs().toFloat()).coerceIn(0.02f, 1f)
                            (c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * frac).coerceIn((newStartR + 0.01f).coerceAtMost(1f), 1f)
                        } else c.trimEndRatio
                        val newStartMs = if (op.startMs > c.startMs && op.startRatio < 0f) op.startMs else c.startMs
                        audioClips[idx] = c.copy(startMs = newStartMs, trimStartRatio = newStartR, trimEndRatio = newEndR)
                        applied++
                    }
                }
                "delete_audio_range" -> {
                    val rStart = op.startMs.coerceAtLeast(0L)
                    val rEnd = op.endMs.coerceAtLeast(0L)
                    if (rEnd > rStart + 80L) {
                        val delSpan = rEnd - rStart
                        val targetLane = if (op.trackId.isNotBlank()) {
                            audioClips.firstOrNull { it.id == op.trackId }?.laneIndex
                        } else {
                            audioClips.getOrNull(op.clipIndex)?.laneIndex
                        }
                        val nextAud = mutableListOf<AudioClipItem>()
                        var changed = false
                        for (c in audioClips) {
                            val matches = (op.trackId.isBlank() && (targetLane == null || c.laneIndex == targetLane)) ||
                                (op.trackId.isNotBlank() && (c.id == op.trackId || (targetLane != null && c.laneIndex == targetLane)))
                            if (!matches) {
                                nextAud += c
                                continue
                            }
                            val cStart = c.startMs
                            val cEnd = c.endMs()
                            val cEff = c.effectiveDurationMs().coerceAtLeast(100L)
                            when {
                                // Clip completely after deleted range
                                cStart >= rEnd -> {
                                    nextAud += if (op.ripple) c.copy(startMs = (cStart - delSpan).coerceAtLeast(0L)) else c
                                }
                                // Clip completely before deleted range
                                cEnd <= rStart -> nextAud += c
                                // Clip completely inside deleted range -> drop
                                cStart >= rStart && cEnd <= rEnd -> {
                                    changed = true
                                }
                                // Range cuts inside clip -> split into left & right
                                cStart < rStart && cEnd > rEnd -> {
                                    val fracL = ((rStart - cStart).toFloat() / cEff.toFloat()).coerceIn(0.01f, 0.98f)
                                    val fracR = ((rEnd - cStart).toFloat() / cEff.toFloat()).coerceIn((fracL + 0.01f).coerceAtMost(0.99f), 0.99f)
                                    val ratioL = c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * fracL
                                    val ratioR = c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * fracR
                                    nextAud += c.copy(trimEndRatio = ratioL)
                                    nextAud += c.copy(
                                        id = UUID.randomUUID().toString(),
                                        title = "${c.title} (Cut)",
                                        startMs = if (op.ripple) rStart else rEnd,
                                        trimStartRatio = ratioR
                                    )
                                    changed = true
                                }
                                // Range trims clip tail
                                cStart < rStart && cEnd > rStart -> {
                                    val fracL = ((rStart - cStart).toFloat() / cEff.toFloat()).coerceIn(0.02f, 0.99f)
                                    val ratioL = c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * fracL
                                    nextAud += c.copy(trimEndRatio = ratioL)
                                    changed = true
                                }
                                // Range trims clip head
                                else -> {
                                    val fracR = ((rEnd - cStart).toFloat() / cEff.toFloat()).coerceIn(0.01f, 0.98f)
                                    val ratioR = c.trimStartRatio + (c.trimEndRatio - c.trimStartRatio) * fracR
                                    nextAud += c.copy(
                                        startMs = if (op.ripple) rStart else rEnd,
                                        trimStartRatio = ratioR
                                    )
                                    changed = true
                                }
                            }
                        }
                        if (changed) {
                            audioClips = nextAud
                            applied++
                        }
                    }
                }
                "shift_audio_start_ms" -> {
                    for (idx in findTargetIndices(op)) {
                        val c = audioClips[idx]
                        val newStart = if (op.deltaMs != 0L) {
                            (c.startMs + op.deltaMs).coerceAtLeast(0L)
                        } else {
                            op.startMs.coerceAtLeast(0L)
                        }
                        audioClips[idx] = c.copy(startMs = newStart)
                        applied++
                    }
                }
                "set_audio_volume" -> {
                    for (idx in findTargetIndices(op)) {
                        val c = audioClips[idx]
                        audioClips[idx] = c.copy(
                            volume = if (op.muted) 0f else op.volume.coerceIn(0f, 4.0f),
                            isMuted = op.muted
                        )
                        applied++
                    }
                }
                "set_audio_speed" -> {
                    for (idx in findTargetIndices(op)) {
                        val c = audioClips[idx]
                        audioClips[idx] = c.copy(speed = op.speed.coerceIn(0.25f, 4.0f))
                        applied++
                    }
                }
                "clamp_audio_to_video" -> {
                    val videoEndMs = videoClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
                    val targetIds = if (op.trackId.isNotBlank() || op.clipIndex >= 0) {
                        findTargetIndices(op).map { audioClips[it].id }.toSet()
                    } else {
                        audioClips.map { it.id }.toSet()
                    }
                    val clampedList = mutableListOf<AudioClipItem>()
                    var changed = false
                    for (ac in audioClips) {
                        if (ac.id !in targetIds) {
                            clampedList += ac
                            continue
                        }
                        if (ac.startMs >= videoEndMs - 40L) {
                            changed = true
                            continue
                        }
                        val curEnd = ac.endMs()
                        if (curEnd > videoEndMs) {
                            val curEff = ac.effectiveDurationMs().coerceAtLeast(80L)
                            val desiredEff = (videoEndMs - ac.startMs).coerceAtLeast(80L)
                            val frac = (desiredEff.toDouble() / curEff.toDouble()).coerceIn(0.002, 1.0)
                            val newEndR = (ac.trimStartRatio.toDouble() + (ac.trimEndRatio - ac.trimStartRatio).toDouble() * frac)
                                .toFloat()
                                .coerceIn((ac.trimStartRatio + 0.001f).coerceAtMost(1f), 1f)
                            clampedList += ac.copy(trimEndRatio = newEndR)
                            changed = true
                        } else {
                            clampedList += ac
                        }
                    }
                    if (changed) {
                        audioClips = clampedList
                        applied++
                    }
                }
                "sync_video_to_audio_duration" -> {
                    val targetAudioDur = if (op.trackId.isNotBlank()) {
                        audioClips.firstOrNull { it.id == op.trackId }?.endMs() ?: 0L
                    } else {
                        audioClips.filterNot { it.id.startsWith("ai_sfx_") }.maxOfOrNull { it.endMs() }
                            ?: audioClips.maxOfOrNull { it.endMs() } ?: 0L
                    }
                    if (targetAudioDur > 100L && videoClips.isNotEmpty()) {
                        val currentVideoDur = videoClips.sumOf { it.visibleDurationMs() }
                        val photoIndices = videoClips.indices.filter { videoClips[it].isPhoto }
                        if (photoIndices.isNotEmpty() && targetAudioDur != currentVideoDur) {
                            if (photoIndices.size == 1) {
                                val pi = photoIndices.first()
                                val otherDur = currentVideoDur - videoClips[pi].visibleDurationMs()
                                val desiredPhotoDur = (targetAudioDur - otherDur).coerceIn(100L, 600_000L)
                                videoClips[pi] = videoClips[pi].copy(
                                    durationMs = desiredPhotoDur,
                                    trimStartRatio = 0f,
                                    trimEndRatio = 1f,
                                    sourceMinRatio = 0f,
                                    sourceMaxRatio = 1f,
                                    speed = 1.0f
                                )
                                applied++
                            } else {
                                val lastPi = photoIndices.last()
                                val otherDur = currentVideoDur - videoClips[lastPi].visibleDurationMs()
                                if (targetAudioDur > otherDur + 100L) {
                                    val desired = (targetAudioDur - otherDur).coerceIn(100L, 600_000L)
                                    videoClips[lastPi] = videoClips[lastPi].copy(
                                        durationMs = desired,
                                        trimStartRatio = 0f,
                                        trimEndRatio = 1f,
                                        sourceMinRatio = 0f,
                                        sourceMaxRatio = 1f,
                                        speed = 1.0f
                                    )
                                    applied++
                                }
                            }
                        }
                    }
                }
            }
        }
        return snapshot.copy(videoClips = videoClips, audioClips = audioClips) to applied
    }

    private fun splitVideoListAtTime(
        clips: List<VideoClipItem>,
        splitGlobalMs: Long,
        pendingReverseIds: MutableSet<String>? = null
    ): List<VideoClipItem>? {
        var cursorMs = 0L
        val minSegMs = 90L
        for (idx in clips.indices) {
            val clip = clips[idx]
            val visDur = clip.visibleDurationMs()
            val endMs = cursorMs + visDur
            if (splitGlobalMs >= cursorMs + minSegMs && splitGlobalMs <= endMs - minSegMs) {
                val frac = ((splitGlobalMs - cursorMs).toDouble() / visDur.toDouble()).coerceIn(0.001, 0.999)
                val span = (clip.trimEndRatio.toDouble() - clip.trimStartRatio.toDouble()).coerceAtLeast(0.0005)
                val splitRatio = (clip.trimStartRatio.toDouble() + span * frac).toFloat()
                    .coerceIn(clip.trimStartRatio + 0.0002f, clip.trimEndRatio - 0.0002f)
                val left = clip.copy(trimEndRatio = splitRatio, sourceMaxRatio = splitRatio)
                val right = clip.copy(
                    id = UUID.randomUUID().toString(),
                    label = "${clip.label} (Cut)",
                    trimStartRatio = splitRatio,
                    sourceMinRatio = splitRatio
                )
                if (pendingReverseIds != null && clip.id in pendingReverseIds) {
                    pendingReverseIds.add(right.id)
                }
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

    internal fun computeCenteredCropBox(presetId: String, sourceAspectRatio: Float): FloatArray {
        val safeSrc = sourceAspectRatio.coerceIn(0.15f, 4.0f)
        val targetRatio = when (presetId) {
            "original" -> safeSrc
            "1_1" -> 1f
            "4_5" -> 4f / 5f
            "9_16" -> 9f / 16f
            "16_9" -> 16f / 9f
            "3_4" -> 3f / 4f
            "4_3" -> 4f / 3f
            "2_3" -> 2f / 3f
            "3_2" -> 3f / 2f
            else -> return floatArrayOf(0f, 0f, 1f, 1f)
        }
        val normRatio = (targetRatio / safeSrc).coerceIn(0.1f, 10f)
        val cw: Float
        val ch: Float
        if (normRatio >= 1f) {
            cw = 1f
            ch = (1f / normRatio).coerceIn(0.08f, 1f)
        } else {
            ch = 1f
            cw = normRatio.coerceIn(0.08f, 1f)
        }
        val l = (1f - cw) * 0.5f
        val t = (1f - ch) * 0.5f
        return floatArrayOf(l, t, l + cw, t + ch)
    }
}
