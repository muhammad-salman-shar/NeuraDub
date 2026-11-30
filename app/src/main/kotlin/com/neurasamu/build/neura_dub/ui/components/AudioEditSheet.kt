package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.audio.AudioTimelineConstants
import com.neurasamu.build.neura_dub.audio.AudioTimelineEngine
import com.neurasamu.build.neura_dub.audio.WaveformPeakCache
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import java.util.Locale
import kotlin.math.roundToInt

private val EditSheetBg = Color(0xFF141418)
private val EditSheetCard = Color(0xFF1D1D24)
private val EditSheetPurple = Color(0xFFB388FF)
private val EditSheetPurpleDeep = Color(0xFF7C4DFF)
private val EditSheetCoral = Color(0xFFFF7575)

@Composable
fun AudioEditSheet(
    clip: AudioClipItem,
    soloTimeMs: Long,
    isSoloPlaying: Boolean,
    onToggleSoloPlay: () -> Unit,
    onSeekSoloMs: (Long) -> Unit,
    onLiveUpdateClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onConfirm: () -> Unit,
    onDiscard: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestClip by rememberUpdatedState(clip)
    val latestOnUpdate by rememberUpdatedState(onLiveUpdateClip)

    val effectiveDurMs = clip.effectiveDurationMs()
    val maxFadeSec = AudioTimelineEngine.maxFadeSecForClip(clip).coerceAtLeast(0.1f)
    val fullPeaks = WaveformPeakCache.getCached(clip.sourcePathOrUri)
        ?: clip.waveformPeaks.ifEmpty { List(72) { idx -> 0.25f + ((idx * 17) % 10) * 0.07f } }
    val waveAccent = if (clip.kind == ClipKind.RECORD) EditSheetCoral else EditSheetPurple

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(EditSheetBg)
            .border(1.dp, Color(0xFF2B2B36), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: Clip Name (purple) + Solo PLAY/PAUSE button | Right: ✓ Confirm
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = clip.title,
                    color = EditSheetPurple,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(EditSheetPurpleDeep.copy(alpha = 0.25f))
                        .border(1.dp, EditSheetPurple.copy(alpha = 0.7f), CircleShape)
                        .clickable(onClick = onToggleSoloPlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSoloPlaying) StudioIcons.Pause else StudioIcons.Play,
                        contentDescription = if (isSoloPlaying) "Pause Solo" else "Play Solo",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF262630))
                        .clickable(onClick = onDiscard),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✕",
                        color = Color(0xFFB5B5C5),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(EditSheetPurpleDeep)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✓",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Current Time (0:03.0) & Duration (underlined purple)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatEditSheetTime(soloTimeMs),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Duration ${formatEditSheetTime(effectiveDurMs)}",
                color = EditSheetPurple,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline
            )
        }

        // Full Source Waveform with White Handles (< >), Dimmed Outer Regions, Fade Ramps & Inner Playhead
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(EditSheetCard)
                .border(1.dp, Color(0xFF2E2E3B), RoundedCornerShape(10.dp))
        ) {
            val handleWidthDp = 16.dp
            val handleWidthPx = with(density) { handleWidthDp.toPx() }
            val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val usableWidthPx = (totalWidthPx - handleWidthPx * 2f).coerceAtLeast(1f)

            val trimStartRatio = clip.trimStartRatio.coerceIn(0f, 0.995f)
            val trimEndRatio = clip.trimEndRatio.coerceIn(trimStartRatio + 0.005f, 1f)
            val leftEdgePx = handleWidthPx + trimStartRatio * usableWidthPx
            val rightEdgePx = handleWidthPx + trimEndRatio * usableWidthPx
            val activeSpanPx = (rightEdgePx - leftEdgePx).coerceAtLeast(1f)

            val playheadFrac = if (effectiveDurMs > 0L) {
                (soloTimeMs.toFloat() / effectiveDurMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val playheadX = leftEdgePx + playheadFrac * activeSpanPx

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(clip.id, usableWidthPx) {
                        detectTapGestures { offset ->
                            val c = latestClip
                            val lPx = handleWidthPx + c.trimStartRatio * usableWidthPx
                            val rPx = handleWidthPx + c.trimEndRatio * usableWidthPx
                            val span = (rPx - lPx).coerceAtLeast(1f)
                            val frac = ((offset.x - lPx) / span).coerceIn(0f, 1f)
                            onSeekSoloMs((frac * c.effectiveDurationMs()).toLong())
                        }
                    }
            ) {
                val cy = size.height / 2f
                val maxBarH = size.height * 0.78f
                val count = fullPeaks.size.coerceAtLeast(1)
                val step = usableWidthPx / count.toFloat()

                for (i in 0 until count) {
                    val x = handleWidthPx + i * step + step * 0.5f
                    val barH = (fullPeaks[i] * maxBarH).coerceAtLeast(4f)
                    val inside = x >= leftEdgePx && x <= rightEdgePx
                    drawLine(
                        color = if (inside) waveAccent else waveAccent.copy(alpha = 0.22f),
                        start = Offset(x, cy - barH / 2f),
                        end = Offset(x, cy + barH / 2f),
                        strokeWidth = (step * 0.55f).coerceIn(1.5f, 4f),
                        cap = StrokeCap.Round
                    )
                }

                // Dimmed curtains outside [leftEdgePx..rightEdgePx]
                if (leftEdgePx > 0f) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.58f),
                        topLeft = Offset.Zero,
                        size = Size(leftEdgePx, size.height)
                    )
                }
                if (rightEdgePx < size.width) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.58f),
                        topLeft = Offset(rightEdgePx, 0f),
                        size = Size(size.width - rightEdgePx, size.height)
                    )
                }

                // Active trim border top/bottom
                drawLine(
                    color = Color.White,
                    start = Offset(leftEdgePx, 1.5f),
                    end = Offset(rightEdgePx, 1.5f),
                    strokeWidth = 3f
                )
                drawLine(
                    color = Color.White,
                    start = Offset(leftEdgePx, size.height - 1.5f),
                    end = Offset(rightEdgePx, size.height - 1.5f),
                    strokeWidth = 3f
                )

                // Fade-In & Fade-Out visual ramps on waveform
                val effSec = (effectiveDurMs / 1000f).coerceAtLeast(0.1f)
                if (clip.fadeInSec > 0.01f) {
                    val fiPx = ((clip.fadeInSec / effSec).coerceIn(0f, 0.5f)) * activeSpanPx
                    val fiPath = Path().apply {
                        moveTo(leftEdgePx, size.height)
                        lineTo(leftEdgePx + fiPx, 4f)
                        lineTo(leftEdgePx, 4f)
                        close()
                    }
                    drawPath(fiPath, color = EditSheetPurple.copy(alpha = 0.22f))
                    drawLine(
                        color = Color.White.copy(alpha = 0.9f),
                        start = Offset(leftEdgePx, size.height - 4f),
                        end = Offset(leftEdgePx + fiPx, 4f),
                        strokeWidth = 2.5f
                    )
                }
                if (clip.fadeOutSec > 0.01f) {
                    val foPx = ((clip.fadeOutSec / effSec).coerceIn(0f, 0.5f)) * activeSpanPx
                    val foPath = Path().apply {
                        moveTo(rightEdgePx - foPx, 4f)
                        lineTo(rightEdgePx, size.height)
                        lineTo(rightEdgePx, 4f)
                        close()
                    }
                    drawPath(foPath, color = EditSheetPurple.copy(alpha = 0.22f))
                    drawLine(
                        color = Color.White.copy(alpha = 0.9f),
                        start = Offset(rightEdgePx - foPx, 4f),
                        end = Offset(rightEdgePx, size.height - 4f),
                        strokeWidth = 2.5f
                    )
                }

                // Inner Playhead line
                drawLine(
                    color = Color.White,
                    start = Offset(playheadX, 2f),
                    end = Offset(playheadX, size.height - 2f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }

            // Left White Trim Handle (<)
            Box(
                modifier = Modifier
                    .offset { IntOffset((leftEdgePx - handleWidthPx).roundToInt(), 0) }
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, usableWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val c = latestClip
                                val dRatio = dragAmount / usableWidthPx
                                val minSpan = (AudioTimelineConstants.MIN_CLIP_DURATION_MS * c.speed / c.durationMs.coerceAtLeast(100L).toFloat())
                                    .coerceIn(0.005f, 0.5f)
                                val nextStartRatio = (c.trimStartRatio + dRatio)
                                    .coerceIn(0f, (c.trimEndRatio - minSpan).coerceAtLeast(0f))
                                val actualSrcDeltaMs = (nextStartRatio - c.trimStartRatio) * c.durationMs
                                val timelineDeltaMs = (actualSrcDeltaMs / c.speed.coerceIn(0.25f, 4f)).toLong()
                                latestOnUpdate { cur ->
                                    cur.copy(
                                        startMs = (cur.startMs + timelineDeltaMs).coerceAtLeast(0L),
                                        trimStartRatio = nextStartRatio
                                    )
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("<", color = Color(0xFF141418), fontSize = 11.sp, fontWeight = FontWeight.Black)
            }

            // Right White Trim Handle (>)
            Box(
                modifier = Modifier
                    .offset { IntOffset(rightEdgePx.roundToInt(), 0) }
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 7.dp, bottomEnd = 7.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, usableWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val c = latestClip
                                val dRatio = dragAmount / usableWidthPx
                                val minSpan = (AudioTimelineConstants.MIN_CLIP_DURATION_MS * c.speed / c.durationMs.coerceAtLeast(100L).toFloat())
                                    .coerceIn(0.005f, 0.5f)
                                val nextEndRatio = (c.trimEndRatio + dRatio)
                                    .coerceIn((c.trimStartRatio + minSpan).coerceAtMost(1f), 1f)
                                latestOnUpdate { cur -> cur.copy(trimEndRatio = nextEndRatio) }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(">", color = Color(0xFF141418), fontSize = 11.sp, fontWeight = FontWeight.Black)
            }
        }

        // Fade In & Fade Out Sliders (0.0S .. half clip duration)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompactSheetSlider(
                modifier = Modifier.weight(1f),
                label = "Fade In",
                valueLabel = String.format(Locale.US, "%.1fS", clip.fadeInSec),
                value = clip.fadeInSec.coerceIn(0f, maxFadeSec),
                range = 0f..maxFadeSec,
                accent = EditSheetPurple,
                onValueChange = { v -> onLiveUpdateClip { it.copy(fadeInSec = v) } }
            )
            CompactSheetSlider(
                modifier = Modifier.weight(1f),
                label = "Fade Out",
                valueLabel = String.format(Locale.US, "%.1fS", clip.fadeOutSec),
                value = clip.fadeOutSec.coerceIn(0f, maxFadeSec),
                range = 0f..maxFadeSec,
                accent = EditSheetPurple,
                onValueChange = { v -> onLiveUpdateClip { it.copy(fadeOutSec = v) } }
            )
        }

        // Bottom Volume Slider (0% .. 200%)
        CompactSheetSlider(
            modifier = Modifier.fillMaxWidth(),
            label = "Volume",
            valueLabel = if (clip.isMuted || clip.volume <= 0.005f) "🔇0%" else "🔈${(clip.volume * 100f).roundToInt()}%",
            value = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 2f),
            range = 0f..2f,
            accent = EditSheetPurple,
            onValueChange = { v ->
                onLiveUpdateClip {
                    it.copy(volume = v, isMuted = v <= 0.005f)
                }
            }
        )
    }
}

@Composable
private fun CompactSheetSlider(
    modifier: Modifier = Modifier,
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = Color(0xFFC8C8D6),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accent,
                inactiveTrackColor = Color(0xFF323240)
            )
        )
    }
}

private fun formatEditSheetTime(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalTenths = clamped / 100L
    val mins = totalTenths / 600L
    val secs = (totalTenths % 600L) / 10L
    val tenths = totalTenths % 10L
    return String.format(Locale.US, "%d:%02d.%d", mins, secs, tenths)
}
