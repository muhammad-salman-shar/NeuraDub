package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.LayerBlendMode
import com.neurasamu.build.neura_dub.model.LayerEffect
import com.neurasamu.build.neura_dub.model.LayerEffectType
import com.neurasamu.build.neura_dub.model.MaskConfig
import com.neurasamu.build.neura_dub.model.MediaType
import com.neurasamu.build.neura_dub.model.TimelineClip
import com.neurasamu.build.neura_dub.model.TimelineProject
import com.neurasamu.build.neura_dub.model.TimelineTrack
import com.neurasamu.build.neura_dub.model.TrackType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.abs

data class MultiTrackOpResult(
    val tracks: List<TimelineTrack>,
    val affectedClipId: String? = null,
    val affectedTrackId: String? = null,
    val message: String = ""
)

/**
 * Pure, deterministic Multi-Track Timeline State Manager.
 * Handles Unlimited Tracks, Split with continuous keyframe rebasing,
 * Duplicate-to-Track-Below (with optional stagger), Non-Destructive Replace Media,
 * Auto-Keyframe insertion, Copy/Paste Keyframe curves, and zIndex compositing queries.
 */
object MultiTrackTimelineManager {

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun serializeProject(project: TimelineProject): String = jsonCodec.encodeToString(project)

    fun deserializeProject(rawJson: String): TimelineProject? = try {
        jsonCodec.decodeFromString<TimelineProject>(rawJson)
    } catch (_: Throwable) {
        null
    }

    fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"

    /**
     * Re-assigns contiguous zIndex values (1..N) while preserving list order.
     */
    fun normalizeZIndices(tracks: List<TimelineTrack>): List<TimelineTrack> =
        tracks.mapIndexed { index, track ->
            track.copy(
                zIndex = index + 1,
                clips = track.clips.sortedBy { it.timelineStartMs }
            )
        }

    fun hasOverlap(clips: List<TimelineClip>, startMs: Long, endMs: Long, ignoreClipId: String? = null): Boolean {
        return clips.any { c ->
            c.clipId != ignoreClipId && startMs < c.timelineEndMs && endMs > c.timelineStartMs
        }
    }

    fun findClip(tracks: List<TimelineTrack>, clipId: String?): Pair<TimelineTrack, TimelineClip>? {
        if (clipId == null) return null
        for (t in tracks) {
            val c = t.clips.firstOrNull { it.clipId == clipId }
            if (c != null) return t to c
        }
        return null
    }

    /**
     * Adds an unlimited new Overlay / Media track via Browse / Picker at [playheadMs].
     */
    fun addOverlayClipAsNewTrack(
        tracks: List<TimelineTrack>,
        mediaUri: String,
        mediaType: MediaType,
        label: String,
        playheadMs: Long,
        durationMs: Long,
        width: Int = 1080,
        height: Int = 1080,
        trackType: TrackType = when (mediaType) {
            MediaType.TEXT -> TrackType.TEXT
            else -> TrackType.OVERLAY_MEDIA
        }
    ): MultiTrackOpResult {
        val safeStart = playheadMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(300L)
        val clip = TimelineClip(
            clipId = newId("clip"),
            mediaUri = mediaUri,
            mediaType = mediaType,
            label = label.ifBlank { "Layer ${tracks.size + 1}" },
            timelineStartMs = safeStart,
            timelineEndMs = safeStart + safeDur,
            sourceInMs = 0L,
            sourceOutMs = safeDur,
            sourceDurationMs = safeDur,
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1)
        )
        val newTrack = TimelineTrack(
            trackId = newId("trk"),
            name = "Overlay ${tracks.size + 1}",
            zIndex = tracks.size + 1,
            trackType = trackType,
            clips = listOf(clip)
        )
        val updated = normalizeZIndices(tracks + newTrack)
        return MultiTrackOpResult(
            tracks = updated,
            affectedClipId = clip.clipId,
            affectedTrackId = newTrack.trackId,
            message = "Added '${clip.label}' on Track ${updated.size}"
        )
    }

    /**
     * Splits any clip at [globalSplitMs] while preserving exact continuity of every keyframe channel:
     * inserts boundary keyframes at the exact evaluated value at the split point and rebases
     * all right-hand keyframe timestamps cleanly relative to the new right clip start.
     */
    fun splitClipAt(
        tracks: List<TimelineTrack>,
        clipId: String,
        globalSplitMs: Long,
        minSegmentMs: Long = 150L
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks, message = "Clip not found")
        val (track, clip) = found
        if (track.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")

        val splitMs = globalSplitMs.coerceIn(clip.timelineStartMs + minSegmentMs, clip.timelineEndMs - minSegmentMs)
        if (splitMs <= clip.timelineStartMs + minSegmentMs - 1 || splitMs >= clip.timelineEndMs - minSegmentMs + 1) {
            return MultiTrackOpResult(tracks, message = "Clip too short to split here")
        }

        val localSplitMs = splitMs - clip.timelineStartMs
        val sourceSplitMs = (clip.sourceInMs + (localSplitMs.toDouble() * clip.speed.coerceIn(0.1f, 10f)).toLong())
            .coerceIn(clip.sourceInMs + 50L, (clip.sourceOutMs - 50L).coerceAtLeast(clip.sourceInMs + 50L))

        val leftChannels = mutableMapOf<AnimatableProperty, KeyframeChannel>()
        val rightChannels = mutableMapOf<AnimatableProperty, KeyframeChannel>()

        clip.keyframeChannels.forEach { (prop, ch) ->
            val sortedKfs = ch.keyframes.sortedBy { it.timeOffsetMs }
            if (sortedKfs.isEmpty()) return@forEach

            val boundaryVal = KeyframeEvaluator.evaluateChannel(ch, localSplitMs, clip.baseValueOf(prop))
            val activeSeg = KeyframeEvaluator.findActiveSegmentAt(clip, splitMs, prop)
            val splitEasing = activeSeg?.startKeyframe?.easingOut ?: EasingCurve.LINEAR

            val leftList = sortedKfs.filter { it.timeOffsetMs < localSplitMs }.toMutableList()
            leftList.add(
                Keyframe(
                    id = newId("kf"),
                    timeOffsetMs = localSplitMs,
                    value = boundaryVal,
                    easingOut = EasingCurve.LINEAR
                )
            )
            leftChannels[prop] = KeyframeChannel(prop, leftList)

            val rightList = mutableListOf(
                Keyframe(
                    id = newId("kf"),
                    timeOffsetMs = 0L,
                    value = boundaryVal,
                    easingOut = splitEasing
                )
            )
            sortedKfs.filter { it.timeOffsetMs > localSplitMs }.forEach { kf ->
                rightList.add(
                    kf.copy(
                        id = newId("kf"),
                        timeOffsetMs = kf.timeOffsetMs - localSplitMs
                    )
                )
            }
            rightChannels[prop] = KeyframeChannel(prop, rightList)
        }

        val leftClip = clip.copy(
            timelineEndMs = splitMs,
            sourceOutMs = sourceSplitMs,
            keyframeChannels = leftChannels
        )
        val rightClip = clip.copy(
            clipId = newId("clip"),
            timelineStartMs = splitMs,
            sourceInMs = sourceSplitMs,
            keyframeChannels = rightChannels,
            layerEffects = clip.layerEffects.map { it.copy(id = newId("fx")) }
        )

        val updatedTracks = tracks.map { t ->
            if (t.trackId != track.trackId) t
            else t.copy(
                clips = t.clips.flatMap { c -> if (c.clipId == clip.clipId) listOf(leftClip, rightClip) else listOf(c) }
                    .sortedBy { it.timelineStartMs }
            )
        }
        return MultiTrackOpResult(
            tracks = normalizeZIndices(updatedTracks),
            affectedClipId = rightClip.clipId,
            affectedTrackId = track.trackId,
            message = "Split '${clip.label}'"
        )
    }

    /**
     * Deep-clones [clipId] (exact trim, keyframes, easing curves, mask, blend mode, layer effects)
     * and places it on the track directly below (higher index in visual stack / next row).
     * Automatically inserts a brand-new Track directly below if no free space exists at that timestamp.
     * Supports optional [staggerOffsetMs] (e.g. +150ms for stacked card/bundle reveals).
     */
    fun duplicateClipToTrackBelow(
        tracks: List<TimelineTrack>,
        clipId: String,
        staggerOffsetMs: Long = 0L
    ): MultiTrackOpResult {
        val trackIdx = tracks.indexOfFirst { t -> t.clips.any { it.clipId == clipId } }
        if (trackIdx < 0) return MultiTrackOpResult(tracks, message = "Clip not found")
        val srcTrack = tracks[trackIdx]
        val srcClip = srcTrack.clips.first { it.clipId == clipId }

        val clonedChannels = srcClip.keyframeChannels.mapValues { (prop, ch) ->
            KeyframeChannel(
                property = prop,
                keyframes = ch.keyframes.map { kf -> kf.copy(id = newId("kf")) }
            )
        }
        val safeOffset = staggerOffsetMs.coerceAtLeast(0L)
        val clonedClip = srcClip.copy(
            clipId = newId("clip"),
            label = if (srcClip.label.endsWith(" Copy")) srcClip.label else "${srcClip.label} Copy",
            timelineStartMs = srcClip.timelineStartMs + safeOffset,
            timelineEndMs = srcClip.timelineEndMs + safeOffset,
            keyframeChannels = clonedChannels,
            layerEffects = srcClip.layerEffects.map { it.copy(id = newId("fx")) }
        )

        val mutable = tracks.toMutableList()
        val belowIdx = trackIdx + 1
        val canReuseBelow = belowIdx < mutable.size &&
            !mutable[belowIdx].isLocked &&
            mutable[belowIdx].trackType == TrackType.OVERLAY_MEDIA &&
            !hasOverlap(mutable[belowIdx].clips, clonedClip.timelineStartMs, clonedClip.timelineEndMs)

        val targetTrackId: String
        if (canReuseBelow) {
            val below = mutable[belowIdx]
            mutable[belowIdx] = below.copy(clips = (below.clips + clonedClip).sortedBy { it.timelineStartMs })
            targetTrackId = below.trackId
        } else {
            val newTrack = TimelineTrack(
                trackId = newId("trk"),
                name = "Overlay ${mutable.size + 1}",
                zIndex = belowIdx + 1,
                trackType = if (srcTrack.trackType == TrackType.MAIN_VIDEO) TrackType.OVERLAY_MEDIA else srcTrack.trackType,
                clips = listOf(clonedClip)
            )
            mutable.add(belowIdx, newTrack)
            targetTrackId = newTrack.trackId
        }

        val normalized = normalizeZIndices(mutable)
        return MultiTrackOpResult(
            tracks = normalized,
            affectedClipId = clonedClip.clipId,
            affectedTrackId = targetTrackId,
            message = if (safeOffset > 0L) "Duplicated (+${safeOffset}ms) to track below" else "Duplicated to track below"
        )
    }

    /**
     * Non-destructive Replace Media: swaps the underlying media URI & source metadata
     * while preserving 100% of keyframeChannels, maskConfig, blendMode, layerEffects, and timeline placement.
     */
    fun replaceClipMedia(
        tracks: List<TimelineTrack>,
        clipId: String,
        newMediaUri: String,
        newMediaType: MediaType,
        newLabel: String? = null,
        newSourceDurationMs: Long? = null,
        newWidth: Int? = null,
        newHeight: Int? = null
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks, message = "Clip not found")
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")

        val updated = tracks.map { t ->
            t.copy(
                clips = t.clips.map { c ->
                    if (c.clipId != clipId) c
                    else {
                        val srcDur = (newSourceDurationMs ?: c.sourceDurationMs).coerceAtLeast(c.durationMs)
                        c.copy(
                            mediaUri = newMediaUri,
                            mediaType = newMediaType,
                            label = newLabel?.takeIf { it.isNotBlank() } ?: c.label,
                            sourceInMs = 0L,
                            sourceOutMs = c.durationMs.coerceAtMost(srcDur),
                            sourceDurationMs = srcDur,
                            width = (newWidth ?: c.width).coerceAtLeast(1),
                            height = (newHeight ?: c.height).coerceAtLeast(1),
                            cutoutPath = null
                        )
                    }
                }
            )
        }
        return MultiTrackOpResult(
            tracks = updated,
            affectedClipId = clipId,
            affectedTrackId = found.first.trackId,
            message = "Media replaced (keyframes & mask preserved)"
        )
    }

    /**
     * Toggle Keyframe Diamond (◇ -> ◆ or ◆ -> ◇) at [globalTimeMs] for [property].
     */
    fun toggleKeyframeAt(
        tracks: List<TimelineTrack>,
        clipId: String,
        property: AnimatableProperty,
        globalTimeMs: Long,
        explicitValue: Float? = null,
        defaultEasing: EasingCurve = EasingCurve.EASE_OUT_1,
        snapToleranceMs: Long = 25L
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks, message = "Clip not found")
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        val clip = found.second
        val localMs = (globalTimeMs - clip.timelineStartMs).coerceIn(0L, clip.durationMs)

        val existingCh = clip.keyframeChannels[property] ?: KeyframeChannel(property)
        val near = existingCh.keyframes.firstOrNull { abs(it.timeOffsetMs - localMs) <= snapToleranceMs }

        val newList = if (near != null) {
            existingCh.keyframes.filterNot { it.id == near.id }
        } else {
            val v = explicitValue ?: KeyframeEvaluator.evaluateProperty(clip, property, localMs)
            (existingCh.keyframes + Keyframe(newId("kf"), localMs, v, defaultEasing))
                .sortedBy { it.timeOffsetMs }
        }

        val updated = updateClip(tracks, clipId) { c ->
            val nextMap = c.keyframeChannels.toMutableMap()
            if (newList.isEmpty()) nextMap.remove(property) else nextMap[property] = KeyframeChannel(property, newList)
            c.copy(keyframeChannels = nextMap)
        }
        return MultiTrackOpResult(
            tracks = updated,
            affectedClipId = clipId,
            affectedTrackId = found.first.trackId,
            message = if (near != null) "Removed ${property.label} keyframe" else "Added ${property.label} keyframe"
        )
    }

    /**
     * Smart Auto-Keyframe Mode:
     * - If the clip ALREADY has >= 1 keyframe on [property] (or [forceCreateKeyframe] is true),
     *   automatically inserts or updates a keyframe at [globalTimeMs] without requiring re-click.
     * - Otherwise updates the clip's static base property cleanly.
     */
    fun setOrAutoKeyframeProperty(
        tracks: List<TimelineTrack>,
        clipId: String,
        property: AnimatableProperty,
        globalTimeMs: Long,
        newValue: Float,
        forceCreateKeyframe: Boolean = false,
        defaultEasing: EasingCurve = EasingCurve.EASE_OUT_1,
        snapToleranceMs: Long = 25L
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks, message = "Clip not found")
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        val clip = found.second
        val clampedVal = newValue.coerceIn(property.minValue, property.maxValue)
        val localMs = (globalTimeMs - clip.timelineStartMs).coerceIn(0L, clip.durationMs)

        val existingCh = clip.keyframeChannels[property]
        val shouldAutoKey = forceCreateKeyframe || (existingCh != null && existingCh.keyframes.isNotEmpty())

        val updated = updateClip(tracks, clipId) { c ->
            if (shouldAutoKey) {
                val list = (c.keyframeChannels[property]?.keyframes ?: emptyList()).toMutableList()
                val nearIdx = list.indexOfFirst { abs(it.timeOffsetMs - localMs) <= snapToleranceMs }
                if (nearIdx >= 0) {
                    list[nearIdx] = list[nearIdx].copy(value = clampedVal)
                } else {
                    list.add(Keyframe(newId("kf"), localMs, clampedVal, defaultEasing))
                }
                val nextMap = c.keyframeChannels.toMutableMap()
                nextMap[property] = KeyframeChannel(property, list.sortedBy { it.timeOffsetMs })
                applyBaseProperty(c, property, clampedVal).copy(keyframeChannels = nextMap)
            } else {
                applyBaseProperty(c, property, clampedVal)
            }
        }
        return MultiTrackOpResult(
            tracks = updated,
            affectedClipId = clipId,
            affectedTrackId = found.first.trackId,
            message = if (shouldAutoKey) "Auto-keyframed ${property.label}" else "Updated ${property.label}"
        )
    }

    /**
     * Updates the outgoing easing curve of a keyframe (for the Curve/Graph Editor).
     */
    fun setKeyframeEasing(
        tracks: List<TimelineTrack>,
        clipId: String,
        property: AnimatableProperty,
        keyframeId: String,
        easingCurve: EasingCurve
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks, message = "Clip not found")
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        val updated = updateClip(tracks, clipId) { c ->
            val ch = c.keyframeChannels[property] ?: return@updateClip c
            val nextKfs = ch.keyframes.map { kf -> if (kf.id == keyframeId) kf.copy(easingOut = easingCurve) else kf }
            val nextMap = c.keyframeChannels.toMutableMap()
            nextMap[property] = ch.copy(keyframes = nextKfs)
            c.copy(keyframeChannels = nextMap)
        }
        return MultiTrackOpResult(
            tracks = updated,
            affectedClipId = clipId,
            affectedTrackId = found.first.trackId,
            message = "Curve set to ${easingCurve.preset.label}"
        )
    }

    /**
     * Copies all keyframe channels from [sourceClip] onto [targetClipId],
     * optionally scaling timestamps proportionally to fit the target clip duration.
     */
    fun pasteKeyframeChannels(
        tracks: List<TimelineTrack>,
        targetClipId: String,
        copiedChannels: Map<AnimatableProperty, KeyframeChannel>,
        sourceDurationMs: Long,
        scaleToTargetDuration: Boolean = false
    ): MultiTrackOpResult {
        val found = findClip(tracks, targetClipId) ?: return MultiTrackOpResult(tracks, message = "Target clip not found")
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        val targetDur = found.second.durationMs.coerceAtLeast(100L)
        val srcDur = sourceDurationMs.coerceAtLeast(100L)

        val remapped = copiedChannels.mapValues { (prop, ch) ->
            KeyframeChannel(
                property = prop,
                keyframes = ch.keyframes.map { kf ->
                    val offset = if (scaleToTargetDuration) {
                        ((kf.timeOffsetMs.toDouble() / srcDur.toDouble()) * targetDur.toDouble()).toLong()
                    } else {
                        kf.timeOffsetMs
                    }.coerceIn(0L, targetDur)
                    kf.copy(id = newId("kf"), timeOffsetMs = offset)
                }.sortedBy { it.timeOffsetMs }
            )
        }
        val updated = updateClip(tracks, targetClipId) { c ->
            c.copy(keyframeChannels = remapped)
        }
        return MultiTrackOpResult(
            tracks = updated,
            affectedClipId = targetClipId,
            affectedTrackId = found.first.trackId,
            message = "Pasted ${remapped.size} keyframe channel(s)"
        )
    }

    fun updateClipBlendMode(
        tracks: List<TimelineTrack>,
        clipId: String,
        blendMode: LayerBlendMode
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks)
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        return MultiTrackOpResult(
            tracks = updateClip(tracks, clipId) { it.copy(blendMode = blendMode) },
            affectedClipId = clipId,
            affectedTrackId = found.first.trackId,
            message = "Blend: ${blendMode.label}"
        )
    }

    fun updateClipMask(
        tracks: List<TimelineTrack>,
        clipId: String,
        transform: (MaskConfig) -> MaskConfig
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks)
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        return MultiTrackOpResult(
            tracks = updateClip(tracks, clipId) { it.copy(maskConfig = transform(it.maskConfig)) },
            affectedClipId = clipId,
            affectedTrackId = found.first.trackId
        )
    }

    fun updateTrackFlags(
        tracks: List<TimelineTrack>,
        trackId: String,
        isVisible: Boolean? = null,
        isMuted: Boolean? = null,
        isLocked: Boolean? = null
    ): List<TimelineTrack> {
        return tracks.map { t ->
            if (t.trackId != trackId) t
            else t.copy(
                isVisible = isVisible ?: t.isVisible,
                isMuted = isMuted ?: t.isMuted,
                isLocked = isLocked ?: t.isLocked
            )
        }
    }

    fun moveClip(
        tracks: List<TimelineTrack>,
        clipId: String,
        newStartMs: Long,
        targetTrackId: String? = null
    ): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks)
        val (srcTrack, clip) = found
        if (srcTrack.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        val safeStart = newStartMs.coerceAtLeast(0L)
        val safeEnd = safeStart + clip.durationMs
        val destId = targetTrackId ?: srcTrack.trackId
        val destTrack = tracks.firstOrNull { it.trackId == destId } ?: return MultiTrackOpResult(tracks)
        if (destTrack.isLocked) return MultiTrackOpResult(tracks, message = "Destination track is locked")
        if (hasOverlap(destTrack.clips, safeStart, safeEnd, ignoreClipId = clip.clipId)) {
            return MultiTrackOpResult(tracks, message = "Space occupied on track")
        }
        val movedClip = clip.copy(timelineStartMs = safeStart, timelineEndMs = safeEnd)
        val updated = tracks.map { t ->
            when {
                t.trackId == srcTrack.trackId && srcTrack.trackId == destId -> {
                    t.copy(clips = t.clips.map { if (it.clipId == clipId) movedClip else it }.sortedBy { it.timelineStartMs })
                }
                t.trackId == srcTrack.trackId -> t.copy(clips = t.clips.filterNot { it.clipId == clipId })
                t.trackId == destId -> t.copy(clips = (t.clips + movedClip).sortedBy { it.timelineStartMs })
                else -> t
            }
        }
        return MultiTrackOpResult(tracks = updated, affectedClipId = clipId, affectedTrackId = destId)
    }

    fun deleteClip(tracks: List<TimelineTrack>, clipId: String, removeEmptyOverlayTrack: Boolean = true): MultiTrackOpResult {
        val found = findClip(tracks, clipId) ?: return MultiTrackOpResult(tracks)
        if (found.first.isLocked) return MultiTrackOpResult(tracks, message = "Track is locked")
        val updated = tracks.mapNotNull { t ->
            val rem = t.clips.filterNot { it.clipId == clipId }
            if (removeEmptyOverlayTrack && rem.isEmpty() && t.trackType != TrackType.MAIN_VIDEO) null
            else t.copy(clips = rem)
        }
        return MultiTrackOpResult(
            tracks = normalizeZIndices(updated),
            message = "Deleted '${found.second.label}'"
        )
    }

    /**
     * Queries all active clips across visible tracks at [globalTimeMs] sorted in ascending zIndex order
     * (bottom layer first -> top layer last) for deterministic multi-track compositing.
     */
    fun queryActiveClipsAt(tracks: List<TimelineTrack>, globalTimeMs: Long): List<Pair<TimelineTrack, TimelineClip>> {
        return tracks
            .filter { it.isVisible }
            .sortedBy { it.zIndex }
            .flatMap { track ->
                track.clips
                    .filter { globalTimeMs >= it.timelineStartMs && globalTimeMs <= it.timelineEndMs }
                    .map { clip -> track to clip }
            }
    }

    private fun updateClip(
        tracks: List<TimelineTrack>,
        clipId: String,
        transform: (TimelineClip) -> TimelineClip
    ): List<TimelineTrack> {
        return tracks.map { t ->
            if (t.clips.none { it.clipId == clipId }) t
            else t.copy(clips = t.clips.map { c -> if (c.clipId == clipId) transform(c) else c })
        }
    }

    private fun applyBaseProperty(clip: TimelineClip, property: AnimatableProperty, value: Float): TimelineClip {
        return when (property) {
            AnimatableProperty.POS_X -> clip.copy(basePosX = value)
            AnimatableProperty.POS_Y -> clip.copy(basePosY = value)
            AnimatableProperty.SCALE_X -> clip.copy(baseScaleX = value)
            AnimatableProperty.SCALE_Y -> clip.copy(baseScaleY = value)
            AnimatableProperty.ROTATION -> clip.copy(baseRotationDeg = value)
            AnimatableProperty.ROTATE_X -> clip
            AnimatableProperty.ROTATE_Y -> clip
            AnimatableProperty.OPACITY -> clip.copy(baseOpacity = value)
            AnimatableProperty.MASK_POS_X -> clip.copy(maskConfig = clip.maskConfig.copy(posX = value))
            AnimatableProperty.MASK_POS_Y -> clip.copy(maskConfig = clip.maskConfig.copy(posY = value))
            AnimatableProperty.MASK_ROTATION -> clip.copy(maskConfig = clip.maskConfig.copy(rotationDeg = value))
            AnimatableProperty.MASK_SCALE -> clip.copy(maskConfig = clip.maskConfig.copy(scale = value))
            AnimatableProperty.MASK_WIDTH -> clip.copy(maskConfig = clip.maskConfig.copy(scale = value))
            AnimatableProperty.MASK_HEIGHT -> clip.copy(maskConfig = clip.maskConfig.copy(scale = value))
            AnimatableProperty.MASK_FEATHER -> clip.copy(maskConfig = clip.maskConfig.copy(feather = value))
            AnimatableProperty.BLUR_RADIUS -> upsertLayerEffectIntensity(clip, LayerEffectType.BLUR, value).copy(baseBlurRadius = value)
            AnimatableProperty.GLOW_INTENSITY -> upsertLayerEffectIntensity(clip, LayerEffectType.GLOW, value).copy(baseGlowIntensity = value)
            AnimatableProperty.CHROMA_STRENGTH -> upsertLayerEffectIntensity(clip, LayerEffectType.CHROMA_KEY, value).copy(baseChromaStrength = value)
            AnimatableProperty.FX_INTENSITY -> clip
            AnimatableProperty.VOLUME -> clip.copy(baseVolume = value)
            AnimatableProperty.TEXT_TRACKING -> clip.copy(baseTextTracking = value)
            AnimatableProperty.TEXT_COLOR_ALPHA -> clip.copy(baseTextColorAlpha = value)
        }
    }

    private fun upsertLayerEffectIntensity(clip: TimelineClip, type: LayerEffectType, intensity: Float): TimelineClip {
        val existingIdx = clip.layerEffects.indexOfFirst { it.type == type }
        val nextEffects = clip.layerEffects.toMutableList()
        if (existingIdx >= 0) {
            nextEffects[existingIdx] = nextEffects[existingIdx].copy(enabled = intensity > 0.01f, intensity = intensity)
        } else if (intensity > 0.01f) {
            nextEffects.add(LayerEffect(id = newId("fx"), type = type, enabled = true, intensity = intensity))
        }
        return clip.copy(layerEffects = nextEffects)
    }
}
