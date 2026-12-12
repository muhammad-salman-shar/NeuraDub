package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.neurasamu.build.neura_dub.media.KeyframeEvaluator
import com.neurasamu.build.neura_dub.media.MultiTrackLayerCompositor
import com.neurasamu.build.neura_dub.media.MultiTrackTimelineManager
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.MaskShapeType
import com.neurasamu.build.neura_dub.model.MaskSpace
import com.neurasamu.build.neura_dub.model.TimelineTrack
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class MultiTrackStageBridge(
    val tracks: List<TimelineTrack>,
    val selectedClipId: String?,
    val isMaskEditActive: Boolean = false,
    val onSelectClip: (String?) -> Unit,
    val onUpdateTracks: (List<TimelineTrack>) -> Unit
)

/**
 * Zero-Recomposition Multi-Track Stage Renderer & Direct Canvas Auto-Keyframe Controller.
 * Reads live playhead time ONLY inside the Canvas draw phase so 60fps playback never recomposes EditorScreen.
 */
@Composable
fun MultiTrackStageOverlay(
    bridge: MultiTrackStageBridge,
    currentTimeMsState: StateFlow<Long>,
    modifier: Modifier = Modifier
) {
    val tracks = bridge.tracks
    if (tracks.isEmpty()) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val liveTimeState = remember { mutableLongStateOf(currentTimeMsState.value) }
    var frameDecodeTick by remember { mutableIntStateOf(0) }

    val latestTracks by rememberUpdatedState(tracks)
    val latestSelectedId by rememberUpdatedState(bridge.selectedClipId)
    val latestMaskEdit by rememberUpdatedState(bridge.isMaskEditActive)
    val latestOnSelect by rememberUpdatedState(bridge.onSelectClip)
    val latestOnUpdate by rememberUpdatedState(bridge.onUpdateTracks)

    // Collect playhead ticks inside coroutine (0 recompositions!) and async-decode any missing frames on Dispatchers.IO
    LaunchedEffect(currentTimeMsState, tracks) {
        currentTimeMsState.collect { tMs ->
            liveTimeState.longValue = tMs
            val active = MultiTrackTimelineManager.queryActiveClipsAt(latestTracks, tMs)
            var decodedAny = false
            for ((_, clip) in active) {
                val eval = KeyframeEvaluator.evaluateClipAt(clip, tMs)
                if (MultiTrackLayerCompositor.getCachedFrameNonBlocking(clip, eval.sourceTimeMs) == null) {
                    val bmp = withContext(Dispatchers.IO) {
                        MultiTrackLayerCompositor.loadFrameBlocking(context, clip, eval.sourceTimeMs, maxDim = 720)
                    }
                    if (bmp != null) decodedAny = true
                }
            }
            if (decodedAny) frameDecodeTick++
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val gestureModifier = if (bridge.selectedClipId != null) {
            Modifier
                .pointerInput(boxW, boxH, bridge.selectedClipId, bridge.isMaskEditActive) {
                    detectTransformGestures { _, pan, zoom, rotation ->
                        val selId = latestSelectedId ?: return@detectTransformGestures
                        val curTracks = latestTracks
                        val found = MultiTrackTimelineManager.findClip(curTracks, selId) ?: return@detectTransformGestures
                        val (track, clip) = found
                        if (track.isLocked) return@detectTransformGestures
                        val tMs = liveTimeState.longValue
                        val eval = KeyframeEvaluator.evaluateClipAt(clip, tMs)

                        var next = curTracks
                        if (latestMaskEdit && clip.maskConfig.shape != MaskShapeType.NONE) {
                            if (abs(pan.x) > 0.05f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.MASK_POS_X, tMs,
                                    (eval.maskPosX + pan.x / boxW).coerceIn(-0.5f, 1.5f)
                                ).tracks
                            }
                            if (abs(pan.y) > 0.05f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.MASK_POS_Y, tMs,
                                    (eval.maskPosY + pan.y / boxH).coerceIn(-0.5f, 1.5f)
                                ).tracks
                            }
                            if (abs(zoom - 1f) > 0.002f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.MASK_SCALE, tMs,
                                    (eval.maskScale * zoom).coerceIn(0.05f, 2.0f)
                                ).tracks
                            }
                            if (abs(rotation) > 0.05f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.MASK_ROTATION, tMs,
                                    (eval.maskRotationDeg + rotation).coerceIn(-180f, 180f)
                                ).tracks
                            }
                        } else {
                            // Transform gestures with automatic Smart Auto-Keyframe!
                            if (abs(pan.x) > 0.05f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.POS_X, tMs,
                                    (eval.posX + pan.x / boxW).coerceIn(-1.5f, 2.5f)
                                ).tracks
                            }
                            if (abs(pan.y) > 0.05f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.POS_Y, tMs,
                                    (eval.posY + pan.y / boxH).coerceIn(-1.5f, 2.5f)
                                ).tracks
                            }
                            if (abs(zoom - 1f) > 0.002f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.SCALE_X, tMs,
                                    (eval.scaleX * zoom).coerceIn(0.05f, 8.0f)
                                ).tracks
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.SCALE_Y, tMs,
                                    (eval.scaleY * zoom).coerceIn(0.05f, 8.0f)
                                ).tracks
                            }
                            if (abs(rotation) > 0.05f) {
                                next = MultiTrackTimelineManager.setOrAutoKeyframeProperty(
                                    next, selId, AnimatableProperty.ROTATION, tMs,
                                    (eval.rotationDeg + rotation).coerceIn(-1440f, 1440f)
                                ).tracks
                            }
                        }
                        if (next !== curTracks) latestOnUpdate(next)
                    }
                }
        } else {
            Modifier.pointerInput(boxW, boxH) {
                detectTapGestures { tap ->
                    val tMs = liveTimeState.longValue
                    val active = MultiTrackTimelineManager.queryActiveClipsAt(latestTracks, tMs).asReversed()
                    val hit = active.firstOrNull { (_, clip) ->
                        val ev = KeyframeEvaluator.evaluateClipAt(clip, tMs)
                        val cx = ev.posX * boxW
                        val cy = ev.posY * boxH
                        val aspect = (clip.width.coerceAtLeast(1).toFloat() / clip.height.coerceAtLeast(1).toFloat()).coerceIn(0.2f, 5f)
                        val halfW = (boxW * ev.scaleX * 0.5f).coerceAtLeast(24f)
                        val halfH = ((boxW / aspect) * ev.scaleY * 0.5f).coerceAtLeast(24f)
                        abs(tap.x - cx) <= halfW && abs(tap.y - cy) <= halfH
                    }
                    if (hit != null) {
                        latestOnSelect(hit.second.clipId)
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            val tMs = liveTimeState.longValue
            @Suppress("UNUSED_VARIABLE")
            val tick = frameDecodeTick // Ensures redraw right when background decode finishes
            val wInt = size.width.toInt().coerceAtLeast(1)
            val hInt = size.height.toInt().coerceAtLeast(1)

            drawIntoCanvas { composeCanvas ->
                MultiTrackLayerCompositor.drawAllActiveTracks(
                    context = context,
                    masterCanvas = composeCanvas.nativeCanvas,
                    tracks = latestTracks,
                    globalTimeMs = tMs,
                    canvasW = wInt,
                    canvasH = hInt,
                    isExport = false
                )
            }

            // Draw clean selection bounding frame & World/Local mask guide line for selected clip
            val selId = latestSelectedId
            if (selId != null) {
                val found = MultiTrackTimelineManager.findClip(latestTracks, selId)
                if (found != null) {
                    val clip = found.second
                    if (tMs in clip.timelineStartMs..clip.timelineEndMs) {
                        val ev = KeyframeEvaluator.evaluateClipAt(clip, tMs)
                        val cx = ev.posX * size.width
                        val cy = ev.posY * size.height
                        val aspect = (clip.width.coerceAtLeast(1).toFloat() / clip.height.coerceAtLeast(1).toFloat()).coerceIn(0.2f, 5f)
                        val cw = (size.width * ev.scaleX).coerceAtLeast(12f)
                        val ch = ((size.width / aspect) * ev.scaleY).coerceAtLeast(12f)

                        rotate(degrees = ev.rotationDeg, pivot = Offset(cx, cy)) {
                            drawRect(
                                color = StudioCyan,
                                topLeft = Offset(cx - cw * 0.5f, cy - ch * 0.5f),
                                size = androidx.compose.ui.geometry.Size(cw, ch),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f)
                            )
                        }

                        if (latestMaskEdit && ev.maskShape != MaskShapeType.NONE) {
                            val isWorld = ev.maskSpace == MaskSpace.WORLD
                            val mCx = if (isWorld) ev.maskPosX * size.width else cx + (ev.maskPosX - 0.5f) * cw
                            val mCy = if (isWorld) ev.maskPosY * size.height else cy + (ev.maskPosY - 0.5f) * ch
                            val rad = (ev.maskRotationDeg * PI / 180.0).toFloat()
                            val lineHalf = min(size.width, size.height) * 0.45f
                            val dx = cos(rad) * lineHalf
                            val dy = sin(rad) * lineHalf
                            drawLine(
                                color = if (isWorld) StudioAmber else StudioCyan,
                                start = Offset(mCx - dx, mCy - dy),
                                end = Offset(mCx + dx, mCy + dy),
                                strokeWidth = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                            )
                            drawCircle(
                                color = if (isWorld) StudioAmber else StudioCyan,
                                radius = 9f,
                                center = Offset(mCx, mCy)
                            )
                        }
                    }
                }
            }
        }
    }
}
