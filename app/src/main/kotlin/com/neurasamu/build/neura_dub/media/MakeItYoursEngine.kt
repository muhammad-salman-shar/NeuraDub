package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.model.MakeItYoursInstantiationResult
import com.neurasamu.build.neura_dub.model.MakeItYoursTemplate
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.TemplateAudioBlueprint
import com.neurasamu.build.neura_dub.model.TemplateAudioOverride
import com.neurasamu.build.neura_dub.model.TemplateClipAnchor
import com.neurasamu.build.neura_dub.model.TemplateCutBlueprint
import com.neurasamu.build.neura_dub.model.TemplateMediaSlot
import com.neurasamu.build.neura_dub.model.TemplatePickedClip
import com.neurasamu.build.neura_dub.model.TemplatePipBlueprint
import com.neurasamu.build.neura_dub.model.TemplateTextBlueprint
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver
import java.util.UUID
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Build 45: CapCut-grade "Make It Yours" template extraction & instantiation engine.
 * Implements:
 * - Persistent #1 -> #1(01,05) slot deduplication & auto-repeat
 * - Video <-> Photo mismatch fallback (Ken Burns zoom on photo, mute+trim on video, smooth slow-down on short clips)
 * - Smart Portrait/Landscape aspect auto-fill + face-safe pan bias
 * - Editable text filtering + safe-zone font auto-shrink
 * - Clip-Relative Anchoring + optional Audio Beat Re-Snap (+-25% beat lock)
 * - User-slot PiP substitution & stale cutout cache stripping
 */
object MakeItYoursEngine {

    private data class CutSpan(val cutIndex: Int, val startMs: Long, val durationMs: Long) {
        val endMs: Long get() = startMs + durationMs
    }

    fun extractFromProject(
        project: StudioProject,
        customTitle: String? = null,
        storageItems: List<VirtualStorageItem> = emptyList()
    ): MakeItYoursTemplate {
        val snap = project.editState
        val clips = project.effectiveVideoClips()

        // 1. Deduplicate unique source slots using originSlotNumber / URI so repeated clips share one slot (#1)
        val uriToSlot = linkedMapOf<String, Int>()
        val originToSlot = linkedMapOf<Int, Int>()
        var nextSlot = 1
        val cutSlots = mutableListOf<Int>()

        clips.forEachIndexed { idx, clip ->
            val uriKey = clip.uriString?.trim().orEmpty()
            val slot = when {
                clip.originSlotNumber > 0 && originToSlot.containsKey(clip.originSlotNumber) ->
                    originToSlot.getValue(clip.originSlotNumber)
                uriKey.isNotEmpty() && uriToSlot.containsKey(uriKey) ->
                    uriToSlot.getValue(uriKey)
                else -> {
                    val assigned = nextSlot++
                    if (clip.originSlotNumber > 0) originToSlot[clip.originSlotNumber] = assigned
                    if (uriKey.isNotEmpty()) uriToSlot[uriKey] = assigned
                    assigned
                }
            }
            if (uriKey.isNotEmpty() && !uriToSlot.containsKey(uriKey)) uriToSlot[uriKey] = slot
            cutSlots += slot
        }

        // 2. Build ordered timelineBlueprint + CutSpans
        val blueprint = mutableListOf<TemplateCutBlueprint>()
        val spans = mutableListOf<CutSpan>()
        var cursorMs = 0L
        clips.forEachIndexed { idx, c ->
            val visMs = c.visibleDurationMs().coerceAtLeast(100L)
            val srcOffset = (c.trimStartRatio.coerceIn(0f, 0.99f) * c.durationMs.toFloat()).roundToLong().coerceAtLeast(0L)
            blueprint += TemplateCutBlueprint(
                cutIndex = idx,
                sourceSlotNumber = cutSlots[idx],
                preferredKind = if (c.isPhoto) "photo" else "video",
                targetDurationMs = visMs,
                sourceOffsetMs = srcOffset,
                speed = c.speed.coerceIn(0.1f, 4.0f),
                keepPitch = c.keepPitch,
                smoothSlowMo = c.smoothSlowMo && !c.isPhoto,
                isReversed = c.isReversed && !c.isPhoto,
                volume = c.volume,
                isMuted = c.isMuted,
                canvasZoom = c.canvasZoom,
                canvasPanX = c.canvasPanX,
                canvasPanY = c.canvasPanY,
                canvasRotationDeg = c.canvasRotationDeg,
                flipX = c.flipX,
                flipY = c.flipY,
                canvasFitMode = c.canvasFitMode,
                transitionOutType = c.transitionOutType,
                transitionOutDurationMs = c.transitionOutDurationMs,
                transitionOutCustomJson = c.transitionOutCustomJson,
                chromaKeyEnabled = c.chromaKeyEnabled,
                chromaKeyColorHex = c.chromaKeyColorHex,
                chromaKeyStrength = c.chromaKeyStrength,
                chromaKeyFeather = c.chromaKeyFeather,
                chromaKeyShadow = c.chromaKeyShadow,
                chromaKeySpill = c.chromaKeySpill,
                fx = c.fx
            )
            spans += CutSpan(idx, cursorMs, visMs)
            cursorMs += visMs
        }
        val totalDur = cursorMs.coerceAtLeast(1_000L)

        // 3. Build requiredSlots summary
        val requiredSlots = (1 until nextSlot).map { slotNum ->
            val matchingCuts = blueprint.filter { it.sourceSlotNumber == slotNum }
            val hasVideo = matchingCuts.any { it.preferredKind == "video" }
            val hasPhoto = matchingCuts.any { it.preferredKind == "photo" }
            val prefKind = when {
                hasVideo && !hasPhoto -> "video"
                hasPhoto && !hasVideo -> "photo"
                else -> "any"
            }
            val minNeeded = matchingCuts.maxOfOrNull { (it.targetDurationMs * it.speed).roundToLong() } ?: 1_000L
            TemplateMediaSlot(
                slotNumber = slotNum,
                preferredKind = prefKind,
                minDurationMs = minNeeded.coerceAtLeast(500L),
                usageCount = matchingCuts.size,
                usedCutIndices = matchingCuts.map { it.cutIndex + 1 },
                label = "Clip #$slotNum"
            )
        }

        // 4. Build Clip-Relative Anchors for activeEffectsPlan layers
        val anchors = mutableListOf<TemplateClipAnchor>()
        val plan = snap.activeEffectsPlan
        if (plan != null && spans.isNotEmpty()) {
            fun addAnchor(type: String, id: String, startMs: Long, durMs: Long) {
                val sp = findSpanForTime(spans, startMs)
                val offset = ((startMs - sp.startMs).toFloat() / sp.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val durR = (durMs.toFloat() / sp.durationMs.coerceAtLeast(1L).toFloat()).coerceAtLeast(0.01f)
                anchors += TemplateClipAnchor(type, id, sp.cutIndex, offset, durR)
            }
            plan.visualEffects.forEach { addAnchor("visual_fx", it.id, it.startMs, it.durationMs) }
            plan.overlayLayers.forEach { addAnchor("overlay", it.id, it.startMs, it.durationMs) }
            plan.adjustmentLayers.forEach { addAnchor("adjustment", it.id, it.startMs, it.durationMs) }
            plan.maskLayers.forEach { addAnchor("mask", it.id, it.startMs, it.durationMs) }
            plan.subjectFxLayers.forEach { addAnchor("subject_fx", it.id, it.startMs, it.durationMs) }
            plan.cutoutReveals.forEach { addAnchor("cutout", it.id, it.startMs, it.durationMs) }
            plan.comboAnimations.forEach { addAnchor("combo", it.id, it.startMs, it.durationMs) }
            plan.cameraKeyframes.forEachIndexed { i, kf ->
                addAnchor("camera_kf", kf.id.ifBlank { "ckf_$i" }, kf.timeMs, 0L)
            }
            plan.transitions.forEach { addAnchor("transition", it.id, it.atMs, it.durationMs) }
        }

        // 5. Text blueprints (decorative vs editable heuristic)
        val textSlots = snap.textClips.mapIndexed { idx, tc ->
            val sp = findSpanForTime(spans, tc.startMs)
            val offset = ((tc.startMs - sp.startMs).toFloat() / sp.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val durR = (tc.durationMs.toFloat() / sp.durationMs.coerceAtLeast(1L).toFloat()).coerceAtLeast(0.05f)
            val editable = isTextEditableByDefault(tc.text)
            TemplateTextBlueprint(
                clip = tc,
                editableInTemplate = editable,
                slotHint = if (idx == 0) "Main Title" else "Caption ${idx + 1}",
                anchorCutIndex = sp.cutIndex,
                offsetRatio = offset,
                durationRatio = durR
            )
        }

        // 6. PiP blueprints (user-slot PiP vs decorative asset, strip stale cutout cache)
        val pipSlots = snap.pipClips.map { pc ->
            val sp = findSpanForTime(spans, pc.startTimeMs)
            val offset = ((pc.startTimeMs - sp.startMs).toFloat() / sp.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val matchedSlot = uriToSlot[pc.uriString.trim()] ?: 0
            val matchedStorage = storageItems.firstOrNull { it.uriString == pc.uriString }?.storageUri().orEmpty()
            TemplatePipBlueprint(
                clip = pc.copy(cutoutPath = null),
                sourceSlotNumber = matchedSlot,
                assetStorageUri = matchedStorage,
                needsCutout = !pc.cutoutPath.isNullOrBlank(),
                anchorCutIndex = sp.cutIndex,
                offsetRatio = offset
            )
        }

        // 7. Primary Audio Blueprint (ignore synthetic AI SFX tracks)
        val mainAudio = snap.audioClips.firstOrNull { !it.id.startsWith("ai_sfx_") }
        val audioBp = mainAudio?.let { ac ->
            val storageMatch = storageItems.firstOrNull {
                it.folder == VirtualFolder.AUDIO && it.uriString == ac.sourcePathOrUri
            } ?: storageItems.firstOrNull { it.uriString == ac.sourcePathOrUri }
            TemplateAudioBlueprint(
                title = ac.title,
                storageUri = storageMatch?.storageUri().orEmpty(),
                fallbackUri = ac.sourcePathOrUri,
                startMs = ac.startMs,
                durationMs = ac.durationMs,
                trimStartRatio = ac.trimStartRatio,
                trimEndRatio = ac.trimEndRatio,
                volume = ac.volume,
                speed = ac.speed,
                fadeInSec = ac.fadeInSec,
                fadeOutSec = ac.fadeOutSec,
                beatTimestampsMs = plan?.detectedBeatMs.orEmpty()
            )
        }

        return MakeItYoursTemplate(
            version = 1,
            id = "tpl_${UUID.randomUUID().toString().take(10)}",
            title = customTitle?.trim()?.ifBlank { null } ?: project.title.ifBlank { "NeuraDub Template" },
            createdAtMs = System.currentTimeMillis(),
            aspectRatio = snap.aspectRatio,
            canvasPresetId = snap.canvasPresetId,
            canvasBgMode = snap.canvasBgMode,
            canvasBgColorHex = snap.canvasBgColorHex,
            canvasBgGradientEndHex = snap.canvasBgGradientEndHex,
            canvasFitMode = snap.canvasFitMode,
            totalDurationMs = totalDur,
            requiredSlots = requiredSlots,
            timelineBlueprint = blueprint,
            effectsPlan = plan,
            anchoredLayers = anchors,
            textSlots = textSlots,
            pipSlots = pipSlots,
            audioBlueprint = audioBp
        )
    }

    fun instantiate(
        template: MakeItYoursTemplate,
        pickedMedia: List<TemplatePickedClip>,
        textOverrides: Map<String, String> = emptyMap(),
        replacementAudio: TemplateAudioOverride? = null,
        storageItems: List<VirtualStorageItem> = emptyList()
    ): MakeItYoursInstantiationResult {
        val warnings = mutableListOf<String>()
        val pendingCutoutPipIds = mutableListOf<String>()

        require(pickedMedia.isNotEmpty()) { "At least one clip or photo is required." }

        // 1. Compute target durations for each cut (with optional Audio Beat Re-Snap within +-25%)
        val oldCutSpans = mutableListOf<CutSpan>()
        var oldCursor = 0L
        template.timelineBlueprint.forEachIndexed { idx, cut ->
            val d = cut.targetDurationMs.coerceAtLeast(100L)
            oldCutSpans += CutSpan(idx, oldCursor, d)
            oldCursor += d
        }

        val targetCutDurations = template.timelineBlueprint.map { it.targetDurationMs.coerceAtLeast(100L) }.toMutableList()
        var beatResnappedCuts = 0
        if (replacementAudio != null && replacementAudio.beatResnap && replacementAudio.detectedBeatsMs.size >= 2 && targetCutDurations.size >= 2) {
            val beats = replacementAudio.detectedBeatsMs.sorted()
            var running = 0L
            for (i in 0 until targetCutDurations.lastIndex) {
                val origDur = targetCutDurations[i]
                val expectedBoundary = running + origDur
                val minAllowed = running + (origDur * 0.75f).roundToLong().coerceAtLeast(120L)
                val maxAllowed = running + (origDur * 1.25f).roundToLong()
                val nearest = beats.minByOrNull { abs(it - expectedBoundary) }
                if (nearest != null && nearest in minAllowed..maxAllowed) {
                    val snappedDur = (nearest - running).coerceAtLeast(120L)
                    if (abs(snappedDur - origDur) >= 15L) {
                        targetCutDurations[i] = snappedDur
                        beatResnappedCuts++
                    }
                }
                running += targetCutDurations[i]
            }
        }

        val newCutSpans = mutableListOf<CutSpan>()
        var newCursor = 0L
        targetCutDurations.forEachIndexed { idx, d ->
            newCutSpans += CutSpan(idx, newCursor, d)
            newCursor += d
        }
        val finalTotalDurMs = newCursor.coerceAtLeast(1_000L)

        // 2. Materialize videoClips with Video/Photo mismatch + short-clip + framing rules
        val templateIsVertical = isVerticalAspect(template.aspectRatio, template.canvasPresetId)
        val templateIsLandscape = isLandscapeAspect(template.aspectRatio, template.canvasPresetId)
        val autoKenBurnsCuts = mutableListOf<CutSpan>()
        val builtClips = mutableListOf<VideoClipItem>()

        template.timelineBlueprint.forEachIndexed { idx, cut ->
            val slotIdx0 = (cut.sourceSlotNumber - 1).coerceAtLeast(0) % pickedMedia.size
            val picked = pickedMedia[slotIdx0]
            val targetMs = targetCutDurations[idx]

            val clipIsLandscape = picked.width > picked.height && picked.height > 0
            val clipIsPortrait = picked.height > picked.width && picked.width > 0
            val aspectMismatch = (templateIsVertical && clipIsLandscape) || (templateIsLandscape && clipIsPortrait)
            val resolvedFitMode = if (aspectMismatch) "fill" else cut.canvasFitMode.ifBlank { "fill" }
            val resolvedPanY = if (clipIsPortrait && abs(cut.canvasPanY) < 0.001f) -0.05f else cut.canvasPanY

            val clipItem = if (picked.isPhoto) {
                // Rule: Photo in a Video or Photo slot -> exact targetMs, speed=1.0, no optical slow-mo/reverse
                if (cut.preferredKind == "video") {
                    autoKenBurnsCuts += newCutSpans[idx]
                }
                VideoClipItem(
                    id = UUID.randomUUID().toString(),
                    uriString = picked.uriString,
                    label = picked.label,
                    durationMs = targetMs,
                    trimStartRatio = 0f,
                    trimEndRatio = 1f,
                    width = picked.width.coerceAtLeast(1),
                    height = picked.height.coerceAtLeast(1),
                    isPhoto = true,
                    speed = 1.0f,
                    keepPitch = true,
                    smoothSlowMo = false,
                    isReversed = false,
                    volume = 0f,
                    isMuted = true,
                    canvasZoom = cut.canvasZoom,
                    canvasPanX = cut.canvasPanX,
                    canvasPanY = resolvedPanY,
                    canvasRotationDeg = cut.canvasRotationDeg,
                    flipX = cut.flipX,
                    flipY = cut.flipY,
                    canvasFitMode = resolvedFitMode,
                    transitionOutType = cut.transitionOutType,
                    transitionOutDurationMs = cut.transitionOutDurationMs,
                    transitionOutCustomJson = cut.transitionOutCustomJson,
                    chromaKeyEnabled = cut.chromaKeyEnabled,
                    chromaKeyColorHex = cut.chromaKeyColorHex,
                    chromaKeyStrength = cut.chromaKeyStrength,
                    chromaKeyFeather = cut.chromaKeyFeather,
                    chromaKeyShadow = cut.chromaKeyShadow,
                    chromaKeySpill = cut.chromaKeySpill,
                    fx = cut.fx,
                    originSlotNumber = cut.sourceSlotNumber
                )
            } else {
                // User supplied a Video
                val sourceDur = picked.durationMs.coerceAtLeast(250L)
                var resolvedSpeed = if (cut.preferredKind == "photo") 1.0f else cut.speed.coerceIn(0.1f, 4.0f)
                var neededSourceMs = (targetMs.toDouble() * resolvedSpeed.toDouble()).roundToLong().coerceAtLeast(100L)
                var resolvedDurationMs = sourceDur

                if (sourceDur < neededSourceMs) {
                    // Short clip guard: slow down smoothly down to 0.5x before clamping
                    val autoSpeed = (sourceDur.toDouble() / targetMs.toDouble()).toFloat()
                    if (autoSpeed >= 0.5f) {
                        resolvedSpeed = autoSpeed.coerceIn(0.5f, 4.0f)
                        neededSourceMs = sourceDur
                    } else {
                        resolvedSpeed = 0.5f
                        resolvedDurationMs = (targetMs * 0.5f).roundToLong().coerceAtLeast(sourceDur)
                        neededSourceMs = resolvedDurationMs
                        warnings += "Clip #${cut.sourceSlotNumber} was shorter than Cut ${idx + 1} (${sourceDur}ms vs ${targetMs}ms); slowed to 0.5x to keep sync."
                    }
                }

                // Repeated clip offset slicing: pick template sourceOffsetMs if clip is long enough, else wrap safely
                val maxStartOffset = (resolvedDurationMs - neededSourceMs).coerceAtLeast(0L)
                val startOffsetMs = if (cut.sourceOffsetMs <= maxStartOffset) {
                    cut.sourceOffsetMs
                } else if (maxStartOffset > 0L) {
                    cut.sourceOffsetMs % maxStartOffset
                } else 0L

                val startRatio = (startOffsetMs.toFloat() / resolvedDurationMs.toFloat()).coerceIn(0f, 0.99f)
                val spanRatio = (neededSourceMs.toFloat() / resolvedDurationMs.toFloat()).coerceIn(0.005f, 1f)
                val endRatio = (startRatio + spanRatio).coerceIn((startRatio + 0.002f).coerceAtMost(1f), 1f)
                val forceMute = cut.preferredKind == "photo" || cut.isMuted

                VideoClipItem(
                    id = UUID.randomUUID().toString(),
                    uriString = picked.uriString,
                    label = picked.label,
                    durationMs = resolvedDurationMs,
                    trimStartRatio = startRatio,
                    trimEndRatio = endRatio,
                    width = picked.width.coerceAtLeast(1),
                    height = picked.height.coerceAtLeast(1),
                    isPhoto = false,
                    speed = resolvedSpeed,
                    keepPitch = cut.keepPitch,
                    smoothSlowMo = cut.smoothSlowMo && resolvedSpeed < 0.98f,
                    isReversed = cut.isReversed && cut.preferredKind != "photo",
                    volume = if (forceMute) 0f else cut.volume,
                    isMuted = forceMute,
                    canvasZoom = cut.canvasZoom,
                    canvasPanX = cut.canvasPanX,
                    canvasPanY = resolvedPanY,
                    canvasRotationDeg = cut.canvasRotationDeg,
                    flipX = cut.flipX,
                    flipY = cut.flipY,
                    canvasFitMode = resolvedFitMode,
                    transitionOutType = cut.transitionOutType,
                    transitionOutDurationMs = cut.transitionOutDurationMs,
                    transitionOutCustomJson = cut.transitionOutCustomJson,
                    chromaKeyEnabled = cut.chromaKeyEnabled,
                    chromaKeyColorHex = cut.chromaKeyColorHex,
                    chromaKeyStrength = cut.chromaKeyStrength,
                    chromaKeyFeather = cut.chromaKeyFeather,
                    chromaKeyShadow = cut.chromaKeyShadow,
                    chromaKeySpill = cut.chromaKeySpill,
                    fx = cut.fx,
                    originSlotNumber = cut.sourceSlotNumber
                )
            }
            builtClips += clipItem
        }

        // 3. Remap CompiledEffectsPlan via Clip-Relative Anchoring + add Ken Burns on photo-in-video slots
        val remappedPlan = remapEffectsPlan(
            plan = template.effectsPlan,
            anchors = template.anchoredLayers,
            oldSpans = oldCutSpans,
            newSpans = newCutSpans,
            autoKenBurnsCuts = autoKenBurnsCuts
        )

        // 4. Remap TextClips with overrides + safe-zone font auto-shrink
        val builtTexts = template.textSlots.map { bp ->
            val sp = newCutSpans.getOrElse(bp.anchorCutIndex) { newCutSpans.last() }
            val newStart = (sp.startMs + (sp.durationMs * bp.offsetRatio).roundToLong()).coerceIn(0L, finalTotalDurMs)
            val newDur = (sp.durationMs * bp.durationRatio).roundToLong().coerceAtLeast(150L)
            val overrideText = if (bp.editableInTemplate) textOverrides[bp.clip.id]?.takeIf { it.isNotBlank() } else null
            val finalText = overrideText ?: bp.clip.text
            val fittedSize = computeAutoFitFontSize(
                originalText = bp.clip.text,
                newText = finalText,
                originalSizeSp = bp.clip.fontSizeSp
            )
            bp.clip.copy(
                id = UUID.randomUUID().toString(),
                text = finalText,
                startMs = newStart,
                durationMs = newDur,
                fontSizeSp = fittedSize
            )
        }

        // 5. Remap PiPs (user-slot PiP swap vs decorative asset; fresh cutout marker)
        val builtPips = template.pipSlots.mapNotNull { bp ->
            val sp = newCutSpans.getOrElse(bp.anchorCutIndex) { newCutSpans.last() }
            val newStart = (sp.startMs + (sp.durationMs * bp.offsetRatio).roundToLong()).coerceIn(0L, finalTotalDurMs)
            val newPipId = UUID.randomUUID().toString()
            if (bp.sourceSlotNumber > 0) {
                val picked = pickedMedia[(bp.sourceSlotNumber - 1).coerceAtLeast(0) % pickedMedia.size]
                if (bp.needsCutout) {
                    pendingCutoutPipIds += newPipId
                    warnings += "PiP from Clip #${bp.sourceSlotNumber} requires fresh on-device cutout extraction."
                }
                bp.clip.copy(
                    id = newPipId,
                    uriString = picked.uriString,
                    isPhoto = picked.isPhoto,
                    label = picked.label,
                    startTimeMs = newStart,
                    sourceDurationMs = picked.durationMs.coerceAtLeast(500L),
                    cutoutPath = null
                )
            } else {
                val resolvedAsset = VirtualStorageUriResolver.resolve(bp.assetStorageUri, storageItems)
                val uri = resolvedAsset?.uriString ?: bp.clip.uriString
                if (uri.isBlank()) {
                    warnings += "Skipped decorative PiP '${bp.clip.label}': asset not available locally."
                    null
                } else {
                    bp.clip.copy(id = newPipId, uriString = uri, startTimeMs = newStart, cutoutPath = null)
                }
            }
        }

        // 6. Attach Audio (replacement override OR template locked audio)
        val builtAudios = mutableListOf<AudioClipItem>()
        if (replacementAudio != null && replacementAudio.uriString.isNotBlank()) {
            val rawDur = replacementAudio.durationMs.coerceAtLeast(500L)
            val trimEnd = (finalTotalDurMs.toFloat() / rawDur.toFloat()).coerceIn(0.01f, 1.0f)
            builtAudios += AudioClipItem(
                id = UUID.randomUUID().toString(),
                kind = ClipKind.MUSIC,
                title = replacementAudio.title.ifBlank { "Custom Audio" },
                sourcePathOrUri = replacementAudio.uriString,
                isUri = true,
                startMs = 0L,
                durationMs = rawDur,
                trimStartRatio = 0f,
                trimEndRatio = trimEnd,
                laneIndex = 0,
                volume = 1.0f,
                enhanceEngineEnabled = false
            )
        } else if (template.audioBlueprint != null) {
            val ab = template.audioBlueprint
            val resolvedAudio = VirtualStorageUriResolver.resolve(ab.storageUri, storageItems)
            val audioUri = resolvedAudio?.uriString ?: ab.fallbackUri
            if (audioUri.isNotBlank()) {
                builtAudios += AudioClipItem(
                    id = UUID.randomUUID().toString(),
                    kind = ClipKind.MUSIC,
                    title = ab.title,
                    sourcePathOrUri = audioUri,
                    isUri = true,
                    startMs = ab.startMs,
                    durationMs = ab.durationMs.coerceAtLeast(500L),
                    trimStartRatio = ab.trimStartRatio,
                    trimEndRatio = ab.trimEndRatio,
                    laneIndex = 0,
                    volume = ab.volume,
                    speed = ab.speed,
                    fadeInSec = ab.fadeInSec,
                    fadeOutSec = ab.fadeOutSec,
                    enhanceEngineEnabled = false
                )
            } else {
                warnings += "Template audio '${ab.title}' was not bundled locally — add your own track from Audio Storage."
            }
        }

        val snapshot = EditSnapshot(
            videoClips = builtClips,
            aspectRatio = template.aspectRatio,
            canvasPresetId = template.canvasPresetId,
            canvasBgMode = template.canvasBgMode,
            canvasBgColorHex = template.canvasBgColorHex,
            canvasBgGradientEndHex = template.canvasBgGradientEndHex,
            canvasFitMode = template.canvasFitMode,
            audioClips = builtAudios,
            textClips = builtTexts,
            pipClips = builtPips,
            activeEffectsPlan = remappedPlan
        )
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            title = "${template.title} (Mine)",
            mode = ProjectMode.VIDEO,
            mediaUri = builtClips.firstOrNull()?.uriString,
            mediaLabel = builtClips.firstOrNull()?.label ?: template.title,
            durationMs = finalTotalDurMs,
            updatedAt = System.currentTimeMillis(),
            isDraft = true,
            editState = snapshot
        )
        return MakeItYoursInstantiationResult(
            project = project,
            warnings = warnings,
            pendingCutoutPipIds = pendingCutoutPipIds,
            beatResnappedCuts = beatResnappedCuts
        )
    }

    fun computeAutoFitFontSize(originalText: String, newText: String, originalSizeSp: Float): Float {
        val origLen = originalText.trim().length.coerceAtLeast(1)
        val newLen = newText.trim().length.coerceAtLeast(1)
        if (newLen <= origLen || newLen <= 6) return originalSizeSp
        val ratio = (origLen.toDouble() / newLen.toDouble()).pow(0.75).toFloat()
        return (originalSizeSp * ratio).coerceIn(14f, originalSizeSp)
    }

    private fun isTextEditableByDefault(text: String): Boolean {
        val t = text.trim()
        if (t.length < 3) return false
        val upper = t.uppercase()
        if (upper in setOf("REC", "FPS", "HD", "4K", "00:00", "PLAY", "PAUSE")) return false
        if (t.all { it.isDigit() || it in setOf(':', '.', '/', '-', '#', ' ') }) return false
        return true
    }

    private fun isVerticalAspect(aspectRatio: String, presetId: String): Boolean {
        val a = aspectRatio.lowercase()
        val p = presetId.lowercase()
        return a in setOf("9:16", "4:5", "3:4", "2:3", "1:2") || p in setOf("9_16", "tiktok_9_16", "4_5", "3_4", "2_3", "1_2")
    }

    private fun isLandscapeAspect(aspectRatio: String, presetId: String): Boolean {
        val a = aspectRatio.lowercase()
        val p = presetId.lowercase()
        return a in setOf("16:9", "4:3", "3:2", "2.35:1", "2:1") || p in setOf("16_9", "4_3", "3_2", "235_1", "2_1")
    }

    private fun findSpanForTime(spans: List<CutSpan>, timeMs: Long): CutSpan {
        if (spans.isEmpty()) return CutSpan(0, 0L, 1_000L)
        return spans.firstOrNull { timeMs in it.startMs until it.endMs }
            ?: if (timeMs < spans.first().startMs) spans.first() else spans.last()
    }

    private fun remapEffectsPlan(
        plan: CompiledEffectsPlan?,
        anchors: List<TemplateClipAnchor>,
        oldSpans: List<CutSpan>,
        newSpans: List<CutSpan>,
        autoKenBurnsCuts: List<CutSpan>
    ): CompiledEffectsPlan? {
        if (plan == null && autoKenBurnsCuts.isEmpty()) return null
        val base = plan ?: CompiledEffectsPlan(schemaVersion = 4, name = "Make It Yours")
        val anchorMap = anchors.associateBy { "${it.layerType}:${it.layerId}" }
        val spansChanged = oldSpans.size == newSpans.size &&
            oldSpans.zip(newSpans).any { (o, n) -> o.startMs != n.startMs || o.durationMs != n.durationMs }

        fun remapInterval(type: String, id: String, origStart: Long, origDur: Long): Pair<Long, Long> {
            if (!spansChanged || newSpans.isEmpty()) return origStart to origDur
            val a = anchorMap["$type:$id"]
            if (a != null && a.anchorCutIndex in newSpans.indices) {
                val sp = newSpans[a.anchorCutIndex]
                val ns = sp.startMs + (sp.durationMs * a.offsetRatio).roundToLong()
                val nd = (sp.durationMs * a.durationRatio).roundToLong().coerceAtLeast(40L)
                return ns to nd
            }
            val oldSp = findSpanForTime(oldSpans, origStart)
            val newSp = newSpans.getOrElse(oldSp.cutIndex) { newSpans.last() }
            val off = ((origStart - oldSp.startMs).toFloat() / oldSp.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val scale = newSp.durationMs.toFloat() / oldSp.durationMs.coerceAtLeast(1L).toFloat()
            return (newSp.startMs + (newSp.durationMs * off).roundToLong()) to (origDur * scale).roundToLong().coerceAtLeast(40L)
        }

        val remappedCam = base.cameraKeyframes.mapIndexed { i, kf ->
            val keyId = kf.id.ifBlank { "ckf_$i" }
            val (ns, _) = remapInterval("camera_kf", keyId, kf.timeMs, 0L)
            kf.copy(timeMs = ns)
        }.toMutableList()

        // Add subtle auto Ken Burns (1.0 -> 1.06) on photo-in-video cuts that have no camera keyframes
        for (kbSpan in autoKenBurnsCuts) {
            val hasKfInside = remappedCam.any { it.timeMs in kbSpan.startMs..kbSpan.endMs }
            if (!hasKfInside) {
                remappedCam += EffectsCameraKeyframe(
                    id = "miy_kb_start_${kbSpan.cutIndex}",
                    timeMs = kbSpan.startMs,
                    scale = 1.0f
                )
                remappedCam += EffectsCameraKeyframe(
                    id = "miy_kb_end_${kbSpan.cutIndex}",
                    timeMs = (kbSpan.endMs - 20L).coerceAtLeast(kbSpan.startMs + 40L),
                    scale = 1.06f
                )
            }
        }

        return base.copy(
            cameraKeyframes = remappedCam.sortedBy { it.timeMs },
            visualEffects = base.visualEffects.map { fx ->
                val (ns, nd) = remapInterval("visual_fx", fx.id, fx.startMs, fx.durationMs)
                fx.copy(startMs = ns, durationMs = nd)
            },
            overlayLayers = base.overlayLayers.map { ov ->
                val (ns, nd) = remapInterval("overlay", ov.id, ov.startMs, ov.durationMs)
                ov.copy(startMs = ns, durationMs = nd)
            },
            adjustmentLayers = base.adjustmentLayers.map { adj ->
                val (ns, nd) = remapInterval("adjustment", adj.id, adj.startMs, adj.durationMs)
                adj.copy(startMs = ns, durationMs = nd)
            },
            maskLayers = base.maskLayers.map { m ->
                val (ns, nd) = remapInterval("mask", m.id, m.startMs, m.durationMs)
                m.copy(startMs = ns, durationMs = nd)
            },
            subjectFxLayers = base.subjectFxLayers.map { s ->
                val (ns, nd) = remapInterval("subject_fx", s.id, s.startMs, s.durationMs)
                s.copy(startMs = ns, durationMs = nd)
            },
            cutoutReveals = base.cutoutReveals.map { c ->
                val (ns, nd) = remapInterval("cutout", c.id, c.startMs, c.durationMs)
                c.copy(startMs = ns, durationMs = nd)
            },
            comboAnimations = base.comboAnimations.map { a ->
                val (ns, nd) = remapInterval("combo", a.id, a.startMs, a.durationMs)
                a.copy(startMs = ns, durationMs = nd)
            },
            transitions = base.transitions.map { tr ->
                val (ns, _) = remapInterval("transition", tr.id, tr.atMs, tr.durationMs)
                tr.copy(atMs = ns)
            }
        )
    }
}
