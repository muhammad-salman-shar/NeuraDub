package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.TextClipItem
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

object TextTimelineConstants {
    const val MIN_CLIP_DURATION_MS = 300L
    const val DEFAULT_CLIP_DURATION_MS = 3_000L
    const val MAX_TEXT_TRACKS = 12
    const val MAX_VISIBLE_TRACKS_BEFORE_SCROLL = 4
    const val TEXT_TRACK_HEIGHT_DP = 34f
    const val TEXT_TRACK_SPACING_DP = 5f
    const val TEXT_CLIP_COLOR_HEX = 0xFF8DB482
    const val TEXT_CLIP_SELECTED_HEX = 0xFFA2C997
}

data class TextSplitResult(
    val clips: List<TextClipItem>,
    val secondHalf: TextClipItem
)

data class TextAnimEval(
    val visible: Boolean,
    val alpha: Float,
    val scale: Float,
    val offsetXFraction: Float,
    val offsetYFraction: Float,
    val revealCharFraction: Float,
    val rotationDeltaDeg: Float = 0f
)

object TextTimelineEngine {

    fun hasOverlap(
        clips: List<TextClipItem>,
        laneIndex: Int,
        startMs: Long,
        durationMs: Long,
        excludeId: String? = null
    ): Boolean {
        val endMs = startMs + durationMs.coerceAtLeast(TextTimelineConstants.MIN_CLIP_DURATION_MS)
        return clips.any { other ->
            other.id != excludeId &&
                other.laneIndex == laneIndex &&
                startMs < other.endMs() &&
                endMs > other.startMs
        }
    }

    fun findFirstFreeLane(
        clips: List<TextClipItem>,
        startMs: Long,
        durationMs: Long,
        excludeId: String? = null
    ): Int {
        for (lane in 0 until TextTimelineConstants.MAX_TEXT_TRACKS) {
            if (!hasOverlap(clips, lane, startMs, durationMs, excludeId)) {
                return lane
            }
        }
        return TextTimelineConstants.MAX_TEXT_TRACKS - 1
    }

    fun createNewTextClip(
        existingClips: List<TextClipItem>,
        playheadMs: Long,
        totalDurationMs: Long,
        initialText: String = "Text"
    ): TextClipItem {
        val safeTotal = totalDurationMs.coerceAtLeast(1000L)
        val start = playheadMs.coerceIn(0L, (safeTotal - TextTimelineConstants.MIN_CLIP_DURATION_MS).coerceAtLeast(0L))
        val remaining = (safeTotal - start).coerceAtLeast(TextTimelineConstants.MIN_CLIP_DURATION_MS)
        val dur = min(TextTimelineConstants.DEFAULT_CLIP_DURATION_MS, remaining)
            .coerceAtLeast(TextTimelineConstants.MIN_CLIP_DURATION_MS)
        val lane = findFirstFreeLane(existingClips, start, dur)
        return TextClipItem(
            id = UUID.randomUUID().toString(),
            text = initialText,
            startMs = start,
            durationMs = dur,
            laneIndex = lane
        )
    }

    fun trimLeft(
        clip: TextClipItem,
        deltaMs: Long,
        allClips: List<TextClipItem>
    ): TextClipItem {
        val currentEnd = clip.endMs()
        val maxStart = currentEnd - TextTimelineConstants.MIN_CLIP_DURATION_MS
        var targetStart = (clip.startMs + deltaMs).coerceIn(0L, maxStart)

        val prevInLane = allClips
            .filter { it.id != clip.id && it.laneIndex == clip.laneIndex && it.endMs() <= clip.startMs }
            .maxByOrNull { it.endMs() }
        if (prevInLane != null && targetStart < prevInLane.endMs()) {
            targetStart = prevInLane.endMs()
        }
        val newDur = (currentEnd - targetStart).coerceAtLeast(TextTimelineConstants.MIN_CLIP_DURATION_MS)
        return clip.copy(startMs = targetStart, durationMs = newDur)
    }

    fun trimRight(
        clip: TextClipItem,
        deltaMs: Long,
        allClips: List<TextClipItem>,
        totalDurationMs: Long
    ): TextClipItem {
        val minEnd = clip.startMs + TextTimelineConstants.MIN_CLIP_DURATION_MS
        val maxEnd = max(totalDurationMs, minEnd)
        var targetEnd = (clip.endMs() + deltaMs).coerceIn(minEnd, maxEnd)

        val nextInLane = allClips
            .filter { it.id != clip.id && it.laneIndex == clip.laneIndex && it.startMs >= clip.endMs() }
            .minByOrNull { it.startMs }
        if (nextInLane != null && targetEnd > nextInLane.startMs) {
            targetEnd = nextInLane.startMs
        }
        val newDur = (targetEnd - clip.startMs).coerceAtLeast(TextTimelineConstants.MIN_CLIP_DURATION_MS)
        return clip.copy(durationMs = newDur)
    }

    fun moveClip(
        clip: TextClipItem,
        requestedStartMs: Long,
        requestedLane: Int,
        allClips: List<TextClipItem>,
        totalDurationMs: Long
    ): TextClipItem? {
        val targetLane = requestedLane.coerceIn(0, TextTimelineConstants.MAX_TEXT_TRACKS - 1)
        val maxStart = (totalDurationMs - clip.durationMs).coerceAtLeast(0L)
        val targetStart = requestedStartMs.coerceIn(0L, max(maxStart, requestedStartMs.coerceAtLeast(0L)))
        if (hasOverlap(allClips, targetLane, targetStart, clip.durationMs, excludeId = clip.id)) {
            return null
        }
        return clip.copy(startMs = targetStart, laneIndex = targetLane)
    }

    fun splitAtPlayhead(
        allClips: List<TextClipItem>,
        selectedId: String?,
        playheadMs: Long
    ): TextSplitResult? {
        val target = if (selectedId != null) {
            allClips.find { it.id == selectedId }
        } else {
            allClips.firstOrNull { playheadMs > it.startMs + 150L && playheadMs < it.endMs() - 150L }
        } ?: return null

        val minPart = 150L
        if (playheadMs <= target.startMs + minPart || playheadMs >= target.endMs() - minPart) {
            return null
        }
        val firstDur = playheadMs - target.startMs
        val secondDur = target.endMs() - playheadMs
        val first = target.copy(durationMs = firstDur)
        val second = target.copy(
            id = UUID.randomUUID().toString(),
            startMs = playheadMs,
            durationMs = secondDur
        )
        val updated = allClips.flatMap { c ->
            if (c.id == target.id) listOf(first, second) else listOf(c)
        }
        return TextSplitResult(clips = updated, secondHalf = second)
    }

    fun duplicateClip(
        allClips: List<TextClipItem>,
        selectedId: String
    ): Pair<List<TextClipItem>, TextClipItem>? {
        val src = allClips.find { it.id == selectedId } ?: return null
        val freeLane = findFirstFreeLane(allClips, src.startMs, src.durationMs)
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            laneIndex = freeLane,
            posY = (src.posY - 0.06f).coerceIn(0.12f, 0.90f)
        )
        return (allClips + copy) to copy
    }

    fun evaluateAnimation(clip: TextClipItem, globalTimeMs: Long): TextAnimEval {
        val start = clip.startMs
        val end = clip.endMs()
        if (globalTimeMs < start || globalTimeMs > end) {
            return TextAnimEval(false, 0f, 1f, 0f, 0f, 1f)
        }
        val dur = (end - start).coerceAtLeast(1L)
        val local = globalTimeMs - start
        val remaining = end - globalTimeMs

        var alpha = 1f
        var scale = 1f
        var offX = 0f
        var offY = 0f
        var reveal = 1f
        var rotDelta = 0f

        val inDur = clip.animInDurationMs.coerceIn(100L, (dur / 2L).coerceAtLeast(100L))
        if (clip.animIn == "custom_json" && clip.customAnimInJson.isNotBlank()) {
            val spec = TextAnimAiJsonEngine.parseCustomAnimSpec(clip.customAnimInJson).getOrNull()
            if (spec != null) {
                val cDur = clip.animInDurationMs.coerceIn(120L, (dur * 3L / 4L).coerceAtLeast(120L))
                if (local < cDur) {
                    val t = (local.toFloat() / cDur.toFloat()).coerceIn(0f, 1f)
                    val e = TextAnimAiJsonEngine.applyEasing(t, spec.easing)
                    alpha *= (spec.alphaFrom + (spec.alphaTo - spec.alphaFrom) * e)
                    scale *= (spec.scaleFrom + (spec.scaleTo - spec.scaleFrom) * e)
                    offX += (spec.offsetXFrom + (spec.offsetXTo - spec.offsetXFrom) * e)
                    offY += (spec.offsetYFrom + (spec.offsetYTo - spec.offsetYFrom) * e)
                    rotDelta += (spec.rotationFrom + (spec.rotationTo - spec.rotationFrom) * e)
                    if (spec.typewriter) reveal = t.coerceIn(0.05f, 1f)
                    if (spec.shakeAmp > 0.0005f) {
                        val decay = (1f - t)
                        offX += kotlin.math.sin(t * 36f) * spec.shakeAmp * decay
                        offY += kotlin.math.cos(t * 29f) * spec.shakeAmp * decay
                    }
                }
                if (spec.pulseAmp > 0.001f) {
                    scale *= (1f + kotlin.math.sin((local / 1000f) * 6.283f * (spec.waveFreq.coerceAtLeast(1.2f))) * spec.pulseAmp)
                } else if (spec.waveFreq > 0.05f) {
                    offY += kotlin.math.sin((local / 1000f) * 6.283f * spec.waveFreq) * 0.025f
                }
            }
        } else if (clip.animIn != "none" && local < inDur) {
            val t = (local.toFloat() / inDur.toFloat()).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            when (clip.animIn) {
                "fade" -> alpha *= ease
                "pop" -> {
                    alpha *= (t * 2f).coerceIn(0f, 1f)
                    scale *= 0.35f + 0.65f * ease
                }
                "slide_left" -> {
                    alpha *= ease
                    offX -= (1f - ease) * 0.28f
                }
                "slide_right" -> {
                    alpha *= ease
                    offX += (1f - ease) * 0.28f
                }
                "slide_up" -> {
                    alpha *= ease
                    offY += (1f - ease) * 0.16f
                }
                "slide_down" -> {
                    alpha *= ease
                    offY -= (1f - ease) * 0.16f
                }
                "typewriter" -> {
                    reveal = t.coerceIn(0.05f, 1f)
                }
            }
        }

        val outDur = clip.animOutDurationMs.coerceIn(100L, (dur / 2L).coerceAtLeast(100L))
        if (clip.animOut == "custom_json" && clip.customAnimOutJson.isNotBlank()) {
            val spec = TextAnimAiJsonEngine.parseCustomAnimSpec(clip.customAnimOutJson).getOrNull()
            if (spec != null) {
                val cDur = clip.animOutDurationMs.coerceIn(120L, (dur * 3L / 4L).coerceAtLeast(120L))
                if (remaining < cDur) {
                    val progressOut = (1f - (remaining.toFloat() / cDur.toFloat())).coerceIn(0f, 1f)
                    val e = TextAnimAiJsonEngine.applyEasing(progressOut, spec.easing)
                    alpha *= (spec.alphaFrom + (spec.alphaTo - spec.alphaFrom) * e)
                    scale *= (spec.scaleFrom + (spec.scaleTo - spec.scaleFrom) * e)
                    offX += (spec.offsetXFrom + (spec.offsetXTo - spec.offsetXFrom) * e)
                    offY += (spec.offsetYFrom + (spec.offsetYTo - spec.offsetYFrom) * e)
                    rotDelta += (spec.rotationFrom + (spec.rotationTo - spec.rotationFrom) * e)
                }
            }
        } else if (clip.animOut != "none" && remaining < outDur) {
            val t = (remaining.toFloat() / outDur.toFloat()).coerceIn(0f, 1f)
            val ease = t * t
            when (clip.animOut) {
                "fade" -> alpha *= ease
                "pop" -> {
                    alpha *= ease
                    scale *= 0.45f + 0.55f * ease
                }
                "slide_left" -> {
                    alpha *= ease
                    offX -= (1f - ease) * 0.28f
                }
                "slide_right" -> {
                    alpha *= ease
                    offX += (1f - ease) * 0.28f
                }
                "slide_up" -> {
                    alpha *= ease
                    offY -= (1f - ease) * 0.16f
                }
                "slide_down" -> {
                    alpha *= ease
                    offY += (1f - ease) * 0.16f
                }
            }
        }

        return TextAnimEval(
            visible = true,
            alpha = alpha.coerceIn(0f, 1f),
            scale = scale.coerceIn(0.1f, 3.5f),
            offsetXFraction = offX,
            offsetYFraction = offY,
            revealCharFraction = reveal,
            rotationDeltaDeg = rotDelta
        )
    }
}
