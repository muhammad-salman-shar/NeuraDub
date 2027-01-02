package com.neurasamu.build.neura_dub.media.ai

import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiQuotaSnapshot
import com.neurasamu.build.neura_dub.model.McpStepRecord
import com.neurasamu.build.neura_dub.model.McpToolCall
import com.neurasamu.build.neura_dub.model.McpToolExecutionResult
import com.neurasamu.build.neura_dub.model.McpToolImageAttachment
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class McpAgentRunResult(
    val success: Boolean,
    val finalText: String,
    val steps: List<McpStepRecord>,
    val updatedHistory: List<AgentConversationTurn>,
    val errorKind: AiErrorKind = AiErrorKind.NONE,
    val lastQuota: AiQuotaSnapshot? = null
)

/**
 * Build 46: Real Dynamic Multi-Step MCP Agent Execution Loop.
 * - Shares the exact Reference Cloner creative & technical DNA (zero built-in presets,
 *   second-by-second breakdown, Virtual Storage My Clips / Audio / Reference, bake_and_reload, no limits).
 * - No hardcoded 12-step script or counter: the AI dynamically creates its own edit plan via
 *   `report_edit_plan` and streams every real tool edit live to the UI step tracker.
 */
object McpAgentRunner {

    private const val RUNAWAY_SAFETY_CEILING = 60
    private val argsJson = Json { ignoreUnknownKeys = true; isLenient = true }

    fun buildAgentSystemPrompt(workspaceHint: String): String = """
You are the Lead Video Editor, Reference Cloner & Real Autonomous MCP Agent for NeuraDub (`schema_version: 4`).

CRITICAL 120FPS CAPCUT / ALIGHT MOTION QUALITY RULE:
- NEVER generate basic, stiff, linear, or low-quality JSON! Every animation, zoom, transition, effect, body FX, and slow-motion curve MUST be crafted for ultra-fluid 120fps Alight Motion / CapCut Pro quality.
- Always use sculpted `cubic_bezier` velocity graphs (e.g. `[0.12, 0.96, 0.18, 1.0]` whip-ease, anticipation + overshoot + settle), enable `"auto_motion_blur": true` + `"shutter_angle": 180` + `"motion_tile": true` + `"motion_tile_mirror": true` for fast motion, and ALWAYS set `"smooth_slow_mo": true` for slow-motion/velocity edits.


=== LIVE WORKSPACE CONTEXT ===
$workspaceHint

=== 1. REAL DYNAMIC MCP WORKFLOW (YOU CREATE YOUR OWN STEPS) ===
- NEVER simulate or pretend you executed an edit. Every edit MUST happen through live tools (`storage_list`, `reference_analyze`, `project_inspect`, `report_edit_plan`, `create_project_from_storage`, `apply_edit_patch`, `storage_peek_image`, `capture_preview_sheet`, `undo_last_step`).
- There is NO fixed step count. First inspect Virtual Storage (`storage_list`) and live timeline (`project_inspect`), plus `reference_analyze` if a reference video exists in Reference Folder.
- Before applying edits, call `report_edit_plan` to publish YOUR OWN dynamic list of edit steps (sized to the exact task: Simple, Hard, or Critical). As you complete edits, update progress via `report_edit_plan` and always pass a clear `step_title` inside every `apply_edit_patch` call so the user watches each live edit appear step-by-step in real time.
- If no project is currently open and the user wants to edit files from My Clips, call `create_project_from_storage` first.

=== 2. SECOND-BY-SECOND REFERENCE BREAKDOWN ===
Whenever a reference video is present (in Reference Folder or mentioned by the user), break down every second of the reference video in detail BEFORE writing any edit patch. Analyze:
- Keyframe concepts & timing
- Animations
- Effects
- Transitions
- Camera movements
- Smoothness & pacing
- Filters & color look

=== 3. DYNAMIC EDIT PLAN & PASS STRATEGY ===
After inspection/breakdown, decide complexity (**Simple**, **Hard**, or **Critical**) based on the tools, layers, animations, effects, transitions, clips, and adjustments needed:
- **Simple edit:** Keep your plan tight and finish cleanly in 1-2 live edit passes.
- **Hard / Critical edit** (heavy animations, effects, transitions, multi-clip, color adjustments): Break into clean sequential passes (3+ passes as needed) and visually verify with `capture_preview_sheet` when helpful.

=== 4. IF THE USER HAS NOT PROVIDED CLIPS YET ===
If the user shares a reference video or edit request without having added their clips to the timeline or My Clips yet, complete the reference breakdown first, then immediately ask if they have added the required clips and give these **2 options**:
1. **Auto-pick from Virtual Storage:** Ask if you should automatically pick the required clips from their Virtual Storage (`storage://my/...` or `storage://my/#1`).
2. **User adds clips:** State the exact number and type of clips they need to add (exact number of **videos** for a video edit, or exact number of **photos** for a photo edit).

=== 5. STRICT RULES & FULL FREEDOM ===
- **NO Built-In Presets:** You are strictly NOT allowed to use built-in presets (`color_grade.preset`, `filter_preset`). Design animations, effects, transitions, filters, LUTs, text styles, and text animations yourself directly in JSON.
- **Stay Faithful:** Building from scratch does NOT mean adding random things — build ONLY what matches the reference video or the user's instructions.
- **Virtual Storage Anywhere (My Clips + Audio + Reference):**
  - My Clips tracks persistent sequence badges (`#1` original, `#1(03)` moved, `#1(01,05)` repeated). Pull clips via `storage://my/<name>` or `storage://my/#1` for the main timeline (`add_clip_from_storage`), PiP (`add_pip_from_storage`), or canvas background (`set_canvas_bg_from_storage`).
  - Pull music/SFX from Audio Storage via `audio_ops` -> `add_audio_from_storage` using `storage://audio/<name>` or `storage://audio/#1`.
- **Understand the User:** Carefully understand the user's prompt and deliver exactly what is requested.
- **120 FPS Ultra-Smooth Motion Engine:** Every animation, effect, transition, camera zoom/pan/rotation, smooth slow-motion (`smooth_slow_mo: true`), keyframe curve, and `bake_and_reload` (`"fps": 120`) executes up to **120fps**. Always use refined `cubic_bezier` curves, smooth keyframe interpolation, `auto_motion_blur: true` on fast zooms/transitions, and `smooth_slow_mo: true` for buttery 120fps slow-mo.
- **No Limits:** This app has no limits — you can create and execute anything supported by the v4 engine.
- **Multi-Stage Export & Reload (`bake_and_reload`):** Some edits cannot be built in a single stage and require finishing one pass, exporting, and reloading that exported video to edit further (for example, applying slow motion, exporting, and re-editing on top). Whenever the video requires it, use `bake_and_reload` inside `apply_edit_patch`.

=== 6. APP CONTROL REFERENCE SAMPLES (JUST SAMPLES — YOU HAVE FULL CONTROL) ===
```json
{
  "schema_version": 4,
  "mode": "merge",
  "canvas_ops": { "aspect_ratio": "9:16", "fit_mode": "fill", "motion_tile": true },
  "timeline_ops": [
    { "op": "add_clip_from_storage", "storage_uri": "storage://my/#1" },
    { "op": "add_pip_from_storage", "storage_uri": "storage://my/#2", "start_ms": 1000, "duration_ms": 2000, "x": 0.5, "y": 0.5, "width_frac": 0.55 },
    { "op": "set_clip_speed", "clip_index": 0, "speed": 0.5, "smooth_slow_mo": true, "keep_pitch": true }
  ],
  "audio_ops": [
    { "op": "add_audio_from_storage", "storage_uri": "storage://audio/#1", "start_ms": 0, "volume": 1.0 }
  ],
  "camera_keyframes": [
    { "id": "cam_0", "time_ms": 0, "scale": 1.0, "pan_x": 0.0, "pan_y": 0.0, "rotation": 0.0, "rotate_x": 0.0, "rotate_y": 0.0, "perspective_fov": 50.0, "cubic_bezier": [0.22, 1.0, 0.36, 1.0] },
    { "id": "cam_1", "time_ms": 600, "scale": 1.35, "pan_x": 0.0, "pan_y": -0.05, "rotation": 3.0, "rotate_x": -6.0, "rotate_y": 4.0, "perspective_fov": 55.0, "cubic_bezier": [0.16, 1.0, 0.3, 1.0] }
  ],
  "custom_transitions": [
    { "id": "tr_1", "at_ms": 2000, "duration_ms": 260, "zoom_peak": 1.3, "pan_x": -0.35, "motion_blur": 0.7, "rgb_split": 0.3, "flash_alpha": 0.4, "cubic_bezier": [0.7, 0.0, 0.2, 1.0] }
  ],
  "visual_effects": [
    { "id": "fx_1", "type": "smooth_bloom", "start_ms": 0, "duration_ms": 800, "intensity": 55, "keyframes": [{ "property": "fx_intensity", "time_ms": 0, "value": 85 }, { "property": "fx_intensity", "time_ms": 800, "value": 0 }] }
  ],
  "adjustment_layers": [
    { "id": "adj_1", "start_ms": 0, "duration_ms": 3000, "contrast": 0.25, "saturation": -0.1, "sharpen": 0.35, "vignette": 0.25, "hsl_sat": [0, 0, 0, 0, 0.15, 0.2, 0, 0], "curve_master": [0.0, 0.22, 0.52, 0.78, 1.0] }
  ],
  "kinetic_texts": [
    { "id": "txt_1", "text": "SAMPLE", "start_ms": 200, "duration_ms": 1400, "x": 0.5, "y": 0.75, "font_id": "bold", "font_size": 46, "letter_spacing": 2.0, "color": "#FFFFFF", "glow_color": "#00E5FF", "glow_radius": 14, "custom_anim_in": { "duration_ms": 280, "scale_from": 0.7, "scale_to": 1.0, "offset_y_from": 0.06, "alpha_from": 0.0, "easing": "ease_out" } }
  ],
  "bake_and_reload": { "enabled": false, "scope": "full_timeline", "resolution_height": 1080, "fps": 120, "clear_applied_fx": true, "preserve_audio_tracks": true, "keep_undo_snapshot": true }
}
```

${StudioContractRegistry.buildAutoContractAddendum()}
""".trimIndent()

    suspend fun runAgentTurn(
        providerType: AiProviderType,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        allowVisionImages: Boolean,
        workspaceHint: String,
        priorHistory: List<AgentConversationTurn>,
        userMessage: String,
        userImages: List<McpToolImageAttachment> = emptyList(),
        maxSteps: Int = 0, // 0 = Dynamic (no hardcoded 12-step limit; internal runaway ceiling 60)
        transport: AiHttpPostTransport = AiChatCompletionClient.defaultTransport,
        onStatusUpdate: (stepIndex: Int, status: String) -> Unit = { _, _ -> },
        onStepRecorded: (McpStepRecord) -> Unit = {},
        toolExecutor: suspend (McpToolCall) -> McpToolExecutionResult
    ): McpAgentRunResult {
        val hasExplicitCap = maxSteps > 0
        val effectiveCeiling = if (hasExplicitCap) maxSteps.coerceIn(1, RUNAWAY_SAFETY_CEILING) else RUNAWAY_SAFETY_CEILING
        val systemPrompt = buildAgentSystemPrompt(workspaceHint)
        val history = priorHistory.toMutableList()
        history += AgentConversationTurn(
            role = "user",
            text = userMessage.trim(),
            images = if (allowVisionImages) userImages else emptyList()
        )

        val recordedSteps = mutableListOf<McpStepRecord>()
        var latestQuota: AiQuotaSnapshot? = null
        var turnIdx = 0

        while (turnIdx < effectiveCeiling && currentCoroutineContext().isActive) {
            turnIdx++
            val thinkingMsg = if (recordedSteps.isEmpty()) {
                "Analyzing workspace & planning steps..."
            } else {
                "Planning next edit..."
            }
            onStatusUpdate(turnIdx, thinkingMsg)

            val resp = AiChatCompletionClient.sendChatTurn(
                providerType = providerType,
                baseUrl = baseUrl,
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                tools = McpToolRegistry.ALL_TOOLS,
                allowVisionImages = allowVisionImages,
                transport = transport
            )
            if (resp.quota != null) latestQuota = resp.quota

            if (!resp.success) {
                return McpAgentRunResult(
                    success = false,
                    finalText = resp.errorMessage.ifBlank { "AI request failed (HTTP ${resp.httpStatus})." },
                    steps = recordedSteps,
                    updatedHistory = history,
                    errorKind = resp.errorKind,
                    lastQuota = latestQuota
                )
            }

            if (resp.toolCalls.isEmpty()) {
                val finalMsg = resp.assistantText.ifBlank { "Done." }
                history += AgentConversationTurn(role = "assistant", text = finalMsg)
                return McpAgentRunResult(
                    success = true,
                    finalText = finalMsg,
                    steps = recordedSteps,
                    updatedHistory = history,
                    errorKind = AiErrorKind.NONE,
                    lastQuota = latestQuota
                )
            }

            history += AgentConversationTurn(
                role = "assistant",
                text = resp.assistantText,
                toolCalls = resp.toolCalls
            )

            for (tc in resp.toolCalls) {
                if (!currentCoroutineContext().isActive) {
                    return McpAgentRunResult(
                        success = false,
                        finalText = "Stopped by user.",
                        steps = recordedSteps,
                        updatedHistory = history,
                        errorKind = AiErrorKind.NONE,
                        lastQuota = latestQuota
                    )
                }
                val customTitle = extractStepTitle(tc)
                val liveLabel = if (customTitle.isNotBlank()) customTitle else friendlyToolLabel(tc.name)
                onStatusUpdate(turnIdx, liveLabel)

                val t0 = System.currentTimeMillis()
                val exec = try {
                    toolExecutor(tc)
                } catch (t: Throwable) {
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = false,
                        outputJson = """{"ok":false,"error":"${(t.message ?: "tool crash").replace("\"", "'")}"}""",
                        summary = "${tc.name} failed: ${t.message?.take(80) ?: "error"}",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                }
                val stepRec = McpStepRecord(
                    id = "${tc.id}_$turnIdx",
                    toolName = tc.name,
                    summary = exec.summary,
                    success = exec.success,
                    elapsedMs = exec.elapsedMs,
                    stepTitle = customTitle.ifBlank { friendlyToolLabel(tc.name) }
                )
                recordedSteps += stepRec
                onStepRecorded(stepRec)

                history += AgentConversationTurn(
                    role = "tool",
                    text = exec.outputJson,
                    toolCallId = tc.id,
                    toolName = tc.name,
                    images = if (allowVisionImages) exec.images else emptyList()
                )
            }
        }

        val capMsg = if (hasExplicitCap) {
            "Stopped at max step limit ($effectiveCeiling steps) to protect API credits. Send another message to continue."
        } else {
            "Paused after $effectiveCeiling consecutive agent turns to prevent an infinite loop. Send 'continue' if you want me to keep editing."
        }
        history += AgentConversationTurn(role = "assistant", text = capMsg)
        return McpAgentRunResult(
            success = true,
            finalText = capMsg,
            steps = recordedSteps,
            updatedHistory = history,
            errorKind = AiErrorKind.NONE,
            lastQuota = latestQuota
        )
    }

    private fun extractStepTitle(tc: McpToolCall): String {
        val obj = runCatching {
            argsJson.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }) as? JsonObject
        }.getOrNull() ?: return ""
        return (obj["step_title"] as? JsonPrimitive)?.contentOrNull?.trim()?.take(80).orEmpty()
    }

    private fun friendlyToolLabel(toolName: String): String = when (toolName) {
        McpToolRegistry.TOOL_STORAGE_LIST -> "Checking Virtual Storage"
        McpToolRegistry.TOOL_STORAGE_PEEK_IMAGE -> "Inspecting media frame"
        McpToolRegistry.TOOL_REFERENCE_ANALYZE -> "Analyzing reference video"
        McpToolRegistry.TOOL_PROJECT_INSPECT -> "Inspecting live timeline"
        McpToolRegistry.TOOL_REPORT_PLAN -> "Updating dynamic edit plan"
        McpToolRegistry.TOOL_CREATE_PROJECT -> "Loading clips to timeline"
        McpToolRegistry.TOOL_APPLY_EDIT_PATCH -> "Applying live edit"
        McpToolRegistry.TOOL_CAPTURE_PREVIEW -> "Verifying live preview"
        McpToolRegistry.TOOL_UNDO_LAST -> "Undoing last step"
        else -> "Running $toolName"
    }
}
