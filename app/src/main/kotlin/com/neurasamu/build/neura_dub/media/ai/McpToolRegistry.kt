package com.neurasamu.build.neura_dub.media.ai

import com.neurasamu.build.neura_dub.model.McpToolParamSpec
import com.neurasamu.build.neura_dub.model.McpToolSpec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Build 21: Native MCP-Compatible Tool Registry.
 * Single source of truth for all agentic editing tools — exports cleanly to OpenAI `tools`,
 * Gemini `functionDeclarations`, Anthropic `tools`, and standard MCP JSON-RPC `tools/list`.
 */
object McpToolRegistry {

    const val TOOL_STORAGE_LIST = "storage_list"
    const val TOOL_STORAGE_PEEK_IMAGE = "storage_peek_image"
    const val TOOL_REFERENCE_ANALYZE = "reference_analyze"
    const val TOOL_PROJECT_INSPECT = "project_inspect"
    const val TOOL_CREATE_PROJECT = "create_project_from_storage"
    const val TOOL_APPLY_EDIT_PATCH = "apply_edit_patch"
    const val TOOL_CAPTURE_PREVIEW = "capture_preview_sheet"
    const val TOOL_REPORT_PLAN = "report_edit_plan"
    const val TOOL_UNDO_LAST = "undo_last_step"

    val ALL_TOOLS: List<McpToolSpec> = listOf(
        McpToolSpec(
            name = TOOL_STORAGE_LIST,
            description = "List all media files in Virtual Storage (My Clips with #1/#1(03) tags, Audio Storage, and Reference Folder) with exact storage:// URIs, clip_tag, timeline_slots, duration_ms, and dimensions.",
            params = listOf(
                McpToolParamSpec(
                    name = "folder",
                    type = "string",
                    description = "Optional filter: 'all', 'my', 'audio', or 'reference'. Defaults to 'all'.",
                    required = false,
                    enumValues = listOf("all", "my", "audio", "reference")
                )
            )
        ),
        McpToolSpec(
            name = TOOL_STORAGE_PEEK_IMAGE,
            description = "Visually inspect a specific photo or video frame from Virtual Storage using its storage:// URI. Returns a compressed frame image for vision analysis.",
            params = listOf(
                McpToolParamSpec(
                    name = "storage_uri",
                    type = "string",
                    description = "Exact Virtual Storage URI such as 'storage://my/photo.jpg' or 'storage://reference/ref.mp4'.",
                    required = true
                ),
                McpToolParamSpec(
                    name = "time_ms",
                    type = "integer",
                    description = "For video files, timestamp in milliseconds to sample (default 0).",
                    required = false
                )
            )
        ),
        McpToolSpec(
            name = TOOL_REFERENCE_ANALYZE,
            description = "Analyze a reference video in Reference Folder: extracts duration, aspect ratio, detected audio beat timestamps, approximate scene cut timestamps, and a 3x2 visual contact sheet.",
            params = listOf(
                McpToolParamSpec(
                    name = "storage_uri",
                    type = "string",
                    description = "Reference video URI (e.g. 'storage://reference/viral.mp4'). If omitted, analyzes the first video in Reference Folder.",
                    required = false
                )
            )
        ),
        McpToolSpec(
            name = TOOL_PROJECT_INSPECT,
            description = "Inspect the live NeuraDub editor timeline, clips, camera keyframes, effects, audio tracks, beats, text, PiP, virtual_storage, and engine capabilities.",
            params = listOf(
                McpToolParamSpec(
                    name = "scope",
                    type = "string",
                    description = "Inspection scope: 'all', 'timeline', 'canvas', 'camera', 'crop', 'animation', 'effects', 'mask', 'cutout', 'background', 'filter', 'audio', 'text', 'pip', 'storage', or 'tools'. Defaults to 'all'.",
                    required = false
                )
            )
        ),
        McpToolSpec(
            name = TOOL_CREATE_PROJECT,
            description = "Create and open a live video editing project from one or more video/photo files in Virtual Storage My Folder when no project is currently open.",
            params = listOf(
                McpToolParamSpec(
                    name = "storage_uris_csv",
                    type = "string",
                    description = "Comma-separated storage://my/... URIs to load in order. If empty, loads all videos/photos from My Folder.",
                    required = false
                ),
                McpToolParamSpec(
                    name = "title",
                    type = "string",
                    description = "Optional project title.",
                    required = false
                )
            )
        ),
        McpToolSpec(
            name = TOOL_REPORT_PLAN,
            description = "Publish or update your dynamic step-by-step edit plan to the user's live UI before and during editing. Create only the exact steps this specific edit needs — never use a fixed step count.",
            params = listOf(
                McpToolParamSpec(
                    name = "complexity",
                    type = "string",
                    description = "Edit complexity tier: 'Simple', 'Hard', or 'Critical'.",
                    required = false,
                    enumValues = listOf("Simple", "Hard", "Critical")
                ),
                McpToolParamSpec(
                    name = "steps_json",
                    type = "string",
                    description = "JSON array of concise step titles you planned for this edit (e.g. [\"Cut clips to beat drop\", \"Animate 3D camera zoom & motion blur\", \"Grade dark cinematic look\"]).",
                    required = true
                ),
                McpToolParamSpec(
                    name = "active_step",
                    type = "integer",
                    description = "1-based index of the step currently being executed (0 if all completed).",
                    required = false
                ),
                McpToolParamSpec(
                    name = "completed_steps",
                    type = "integer",
                    description = "How many steps from the start of steps_json are already completed (0..N).",
                    required = false
                )
            )
        ),
        McpToolSpec(
            name = TOOL_APPLY_EDIT_PATCH,
            description = "Execute a real NeuraDub v4 JSON edit patch on the live timeline (canvas_ops, timeline_ops, audio_ops including add_audio_from_storage, crop, camera_keyframes, combo_animations, custom_transitions, pip_ops, visual_effects, adjustment_layers, overlay_layers, kinetic_texts, bake_and_reload, storage://my/#1 clips/PiP/bg, auto_reframe, motion_track). Automatically saves an Undo checkpoint.",
            params = listOf(
                McpToolParamSpec(
                    name = "step_title",
                    type = "string",
                    description = "Short human-readable label for this live edit step shown in the user's step tracker (e.g. 'Sync cuts + 0.5x smooth slow-mo').",
                    required = false
                ),
                McpToolParamSpec(
                    name = "patch_json",
                    type = "string",
                    description = "Valid NeuraDub v4 JSON string (e.g. {\"schema_version\":4,\"mode\":\"merge\",\"timeline_ops\":[...]}).",
                    required = true
                )
            )
        ),
        McpToolSpec(
            name = TOOL_CAPTURE_PREVIEW,
            description = "Render a 2x2 timestamped preview contact sheet of the current live edited timeline so you can visually verify framing, text, colors, and pacing.",
            params = emptyList()
        ),
        McpToolSpec(
            name = TOOL_UNDO_LAST,
            description = "Undo the most recent edit step on the live timeline using the editor's real Undo stack.",
            params = emptyList()
        )
    )

    private fun buildParametersSchema(params: List<McpToolParamSpec>, uppercaseTypes: Boolean = false): JsonObject =
        buildJsonObject {
            put("type", if (uppercaseTypes) "OBJECT" else "object")
            put("properties", buildJsonObject {
                for (p in params) {
                    put(p.name, buildJsonObject {
                        put("type", if (uppercaseTypes) p.type.uppercase() else p.type.lowercase())
                        put("description", p.description)
                        if (p.enumValues.isNotEmpty()) {
                            put("enum", buildJsonArray {
                                p.enumValues.forEach { add(JsonPrimitive(it)) }
                            })
                        }
                    })
                }
            })
            val req = params.filter { it.required }
            if (req.isNotEmpty()) {
                put("required", buildJsonArray {
                    req.forEach { add(JsonPrimitive(it.name)) }
                })
            }
        }

    fun toOpenAiToolsJson(tools: List<McpToolSpec> = ALL_TOOLS): JsonArray = buildJsonArray {
        for (t in tools) {
            add(buildJsonObject {
                put("type", "function")
                put("function", buildJsonObject {
                    put("name", t.name)
                    put("description", t.description)
                    put("parameters", buildParametersSchema(t.params, uppercaseTypes = false))
                })
            })
        }
    }

    fun toGeminiFunctionDeclarationsJson(tools: List<McpToolSpec> = ALL_TOOLS): JsonArray = buildJsonArray {
        for (t in tools) {
            add(buildJsonObject {
                put("name", t.name)
                put("description", t.description)
                if (t.params.isNotEmpty()) {
                    put("parameters", buildParametersSchema(t.params, uppercaseTypes = true))
                }
            })
        }
    }

    fun toAnthropicToolsJson(tools: List<McpToolSpec> = ALL_TOOLS): JsonArray = buildJsonArray {
        for (t in tools) {
            add(buildJsonObject {
                put("name", t.name)
                put("description", t.description)
                put("input_schema", buildParametersSchema(t.params, uppercaseTypes = false))
            })
        }
    }

    /** Standard MCP JSON-RPC `tools/list` payload for future external MCP client bridges. */
    fun toMcpListToolsJson(tools: List<McpToolSpec> = ALL_TOOLS): JsonObject = buildJsonObject {
        put("tools", buildJsonArray {
            for (t in tools) {
                add(buildJsonObject {
                    put("name", t.name)
                    put("description", t.description)
                    put("inputSchema", buildParametersSchema(t.params, uppercaseTypes = false))
                })
            }
        })
    }
}
