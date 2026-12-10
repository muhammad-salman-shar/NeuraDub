package com.neurasamu.build.neura_dub.media.slowmo

import android.opengl.GLES11Ext
import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * Hardware OpenGL ES 2.0 Bidirectional Optical Flow & Motion-Compensated Frame Interpolator.
 *
 * Replaces fake blur with real intermediate frame synthesis between consecutive decoded frames:
 *  1. Captures OES video frames into full-resolution ping-pong GL_TEXTURE_2D FBOs (prev & curr).
 *  2. Estimates a 1/4-resolution bidirectional motion-vector field (coarse + fine block matching
 *     with parabolic sub-pixel refinement) + confidence score.
 *  3. Applies an edge-aware bilateral smoothing pass to keep moving objects coherent.
 *  4. Synthesizes razor-sharp intermediate frames at any alpha in (0, 1) using bidirectional
 *     motion-compensated warping with occlusion & scene-cut protection.
 */
class OpticalFlowGlPipeline(
    val width: Int,
    val height: Int
) {
    private val flowW: Int = (width / 4).coerceIn(96, 320)
    private val flowH: Int = (height / 4).coerceIn(96, 320)

    // Full-resolution ping-pong frame buffers + synthesized output buffer
    private val frameTex = IntArray(2)
    private val frameFbo = IntArray(2)
    val interpTexId: Int
    private val interpFboId: Int

    // 1/4-resolution optical flow field buffers (raw + bilaterally smoothed)
    private val flowTex = IntArray(2)
    private val flowFbo = IntArray(2)

    private val oesCopyProgram: Int
    private val flowEstProgram: Int
    private val flowSmoothProgram: Int
    private val warpProgram: Int

    private val quadBuf: FloatBuffer
    private val identityMatrix = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private var prevSlot = 0
    private var currSlot = 1
    private var hasPrevFrame = false
    private var flowComputedForPair = false

    init {
        val quad = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )
        quadBuf = ByteBuffer.allocateDirect(quad.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(quad)
                position(0)
            }

        for (i in 0..1) {
            val pair = createFboTexture(width, height)
            frameTex[i] = pair.first
            frameFbo[i] = pair.second
        }
        val interpPair = createFboTexture(width, height)
        interpTexId = interpPair.first
        interpFboId = interpPair.second

        for (i in 0..1) {
            val pair = createFboTexture(flowW, flowH)
            flowTex[i] = pair.first
            flowFbo[i] = pair.second
        }

        val vShader = """
            attribute vec2 aPos;
            attribute vec2 aTex;
            uniform mat4 uTexMatrix;
            varying vec2 vUv;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                vUv = (uTexMatrix * vec4(aTex, 0.0, 1.0)).xy;
            }
        """.trimIndent()

        val oesCopyFrag = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES uTex;
            varying vec2 vUv;
            void main() {
                gl_FragColor = texture2D(uTex, vUv);
            }
        """.trimIndent()

        // Pass 1: Coarse-to-Fine Block-Matching Optical Flow with Sub-Pixel Refinement
        val flowEstFrag = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uPrevTex;
            uniform sampler2D uCurrTex;
            uniform vec2 uFlowTexel;
            uniform vec2 uMaxSearchUv;
            varying vec2 vUv;

            float patchCost(vec2 uvA, vec2 uvB) {
                vec2 d = uFlowTexel * 0.85;
                vec3 a0 = texture2D(uPrevTex, clamp(uvA, 0.002, 0.998)).rgb;
                vec3 b0 = texture2D(uCurrTex, clamp(uvB, 0.002, 0.998)).rgb;
                vec3 a1 = texture2D(uPrevTex, clamp(uvA + vec2(d.x, 0.0), 0.002, 0.998)).rgb;
                vec3 b1 = texture2D(uCurrTex, clamp(uvB + vec2(d.x, 0.0), 0.002, 0.998)).rgb;
                vec3 a2 = texture2D(uPrevTex, clamp(uvA - vec2(d.x, 0.0), 0.002, 0.998)).rgb;
                vec3 b2 = texture2D(uCurrTex, clamp(uvB - vec2(d.x, 0.0), 0.002, 0.998)).rgb;
                vec3 a3 = texture2D(uPrevTex, clamp(uvA + vec2(0.0, d.y), 0.002, 0.998)).rgb;
                vec3 b3 = texture2D(uCurrTex, clamp(uvB + vec2(0.0, d.y), 0.002, 0.998)).rgb;
                vec3 a4 = texture2D(uPrevTex, clamp(uvA - vec2(0.0, d.y), 0.002, 0.998)).rgb;
                vec3 b4 = texture2D(uCurrTex, clamp(uvB - vec2(0.0, d.y), 0.002, 0.998)).rgb;

                vec3 diff = abs(a0 - b0) * 1.6 + abs(a1 - b1) + abs(a2 - b2) + abs(a3 - b3) + abs(a4 - b4);
                return (diff.r * 0.30 + diff.g * 0.59 + diff.b * 0.11) / 5.6;
            }

            void main() {
                // Zero-motion baseline with tiny bias so static backgrounds stay rock-steady
                float zeroCost = patchCost(vUv, vUv);
                float bestCost = zeroCost * 0.96;
                vec2 bestVec = vec2(0.0);

                // Coarse search: 5x5 grid covering +/- 6 flow-texels (~ +/- 24 full-res pixels)
                vec2 coarseStep = uFlowTexel * 3.0;
                for (int iy = -2; iy <= 2; iy++) {
                    for (int ix = -2; ix <= 2; ix++) {
                        if (ix == 0 && iy == 0) continue;
                        vec2 cand = vec2(float(ix), float(iy)) * coarseStep;
                        float c = patchCost(vUv - cand * 0.5, vUv + cand * 0.5);
                        if (c < bestCost) {
                            bestCost = c;
                            bestVec = cand;
                        }
                    }
                }

                // Fine search: 3x3 around best coarse vector (+/- 1 flow-texel)
                vec2 fineBase = bestVec;
                for (int iy = -1; iy <= 1; iy++) {
                    for (int ix = -1; ix <= 1; ix++) {
                        if (ix == 0 && iy == 0) continue;
                        vec2 cand = fineBase + vec2(float(ix), float(iy)) * uFlowTexel;
                        float c = patchCost(vUv - cand * 0.5, vUv + cand * 0.5);
                        if (c < bestCost) {
                            bestCost = c;
                            bestVec = cand;
                        }
                    }
                }

                // Parabolic sub-pixel refinement along X and Y
                float cL = patchCost(vUv - (bestVec - vec2(uFlowTexel.x, 0.0)) * 0.5, vUv + (bestVec - vec2(uFlowTexel.x, 0.0)) * 0.5);
                float cR = patchCost(vUv - (bestVec + vec2(uFlowTexel.x, 0.0)) * 0.5, vUv + (bestVec + vec2(uFlowTexel.x, 0.0)) * 0.5);
                float cD = patchCost(vUv - (bestVec - vec2(0.0, uFlowTexel.y)) * 0.5, vUv + (bestVec - vec2(0.0, uFlowTexel.y)) * 0.5);
                float cU = patchCost(vUv - (bestVec + vec2(0.0, uFlowTexel.y)) * 0.5, vUv + (bestVec + vec2(0.0, uFlowTexel.y)) * 0.5);
                float denomX = (cL - 2.0 * bestCost + cR);
                float denomY = (cD - 2.0 * bestCost + cU);
                float subX = abs(denomX) > 0.0005 ? clamp(0.5 * (cL - cR) / denomX, -0.5, 0.5) : 0.0;
                float subY = abs(denomY) > 0.0005 ? clamp(0.5 * (cD - cU) / denomY, -0.5, 0.5) : 0.0;
                bestVec += vec2(subX, subY) * uFlowTexel;

                // Confidence drops on scene cuts or severe occlusions
                float conf = clamp(1.0 - bestCost * 4.2, 0.0, 1.0);
                // If zero-motion is already nearly identical, suppress spurious noise vectors
                if (zeroCost < 0.014) {
                    bestVec *= 0.25;
                }

                vec2 encoded = clamp((bestVec / uMaxSearchUv) * 0.5 + 0.5, 0.0, 1.0);
                gl_FragColor = vec4(encoded.x, encoded.y, conf, 1.0);
            }
        """.trimIndent()

        // Pass 2: Confidence-Weighted Edge-Aware Spatial Smoothing of Motion Vectors
        val flowSmoothFrag = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uFlowTex;
            uniform sampler2D uGuideTex;
            uniform vec2 uFlowTexel;
            varying vec2 vUv;

            void main() {
                vec4 centerFlow = texture2D(uFlowTex, vUv);
                vec3 centerGuide = texture2D(uGuideTex, vUv).rgb;

                vec2 sumVec = vec2(0.0);
                float sumConf = 0.0;
                float sumW = 0.0;

                for (int iy = -2; iy <= 2; iy++) {
                    for (int ix = -2; ix <= 2; ix++) {
                        vec2 off = vec2(float(ix), float(iy)) * uFlowTexel;
                        vec2 suv = clamp(vUv + off, 0.002, 0.998);
                        vec4 sf = texture2D(uFlowTex, suv);
                        vec3 sg = texture2D(uGuideTex, suv).rgb;

                        float spatialW = exp(-float(ix * ix + iy * iy) * 0.22);
                        float colorDiff = length(sg - centerGuide);
                        float edgeW = exp(-colorDiff * colorDiff * 24.0);
                        float confW = 0.15 + sf.b * 0.85;
                        float w = spatialW * edgeW * confW;

                        sumVec += sf.rg * w;
                        sumConf += sf.b * w;
                        sumW += w;
                    }
                }

                vec2 outVec = sumW > 0.0001 ? (sumVec / sumW) : centerFlow.rg;
                float outConf = sumW > 0.0001 ? (sumConf / sumW) : centerFlow.b;
                gl_FragColor = vec4(outVec, outConf, 1.0);
            }
        """.trimIndent()

        // Pass 3: Bidirectional Motion-Compensated Frame Synthesis with Occlusion Protection
        val warpFrag = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uPrevTex;
            uniform sampler2D uCurrTex;
            uniform sampler2D uFlowTex;
            uniform vec2 uMaxSearchUv;
            uniform float uAlpha;
            varying vec2 vUv;

            void main() {
                vec4 flowSample = texture2D(uFlowTex, vUv);
                vec2 flow = (flowSample.rg * 2.0 - 1.0) * uMaxSearchUv;
                float conf = flowSample.b;

                // Protect against hard scene cuts: compare unwarped vs warped consistency
                vec3 rawA = texture2D(uPrevTex, vUv).rgb;
                vec3 rawB = texture2D(uCurrTex, vUv).rgb;
                float rawDiff = length(rawA - rawB);

                // Scale flow cleanly by confidence so occluded/cut regions never tear
                float safeConf = smoothstep(0.08, 0.45, conf);
                vec2 activeFlow = flow * safeConf;

                vec2 uvA = clamp(vUv - activeFlow * uAlpha, 0.001, 0.999);
                vec2 uvB = clamp(vUv + activeFlow * (1.0 - uAlpha), 0.001, 0.999);
                vec3 warpA = texture2D(uPrevTex, uvA).rgb;
                vec3 warpB = texture2D(uCurrTex, uvB).rgb;

                float warpDiff = length(warpA - warpB);
                // If scene cut detected (huge global mismatch), snap cleanly to nearest frame
                if (rawDiff > 0.72 && warpDiff > 0.58) {
                    vec3 cutCol = (uAlpha < 0.5) ? rawA : rawB;
                    gl_FragColor = vec4(cutCol, 1.0);
                    return;
                }

                // Occlusion-aware adaptive blending:
                // When warpA and warpB agree tightly, use crisp linear blend;
                // When one side is occluded (warpDiff high), lean smoothly toward the closer frame to avoid ghosting
                float occlusion = smoothstep(0.10, 0.36, warpDiff);
                float sharpAlpha = mix(uAlpha, smoothstep(0.28, 0.72, uAlpha), occlusion * 0.75);
                vec3 synth = mix(warpA, warpB, sharpAlpha);

                gl_FragColor = vec4(clamp(synth, 0.0, 1.0), 1.0);
            }
        """.trimIndent()

        oesCopyProgram = buildProgram(vShader, oesCopyFrag)
        flowEstProgram = buildProgram(vShader, flowEstFrag)
        flowSmoothProgram = buildProgram(vShader, flowSmoothFrag)
        warpProgram = buildProgram(vShader, warpFrag)
    }

    fun resetClip() {
        hasPrevFrame = false
        flowComputedForPair = false
    }

    /**
     * Captures a newly decoded OES video frame into the current full-resolution FBO slot.
     * Previous frame automatically moves to prevSlot so we can synthesize intermediate frames.
     */
    fun pushDecodedOesFrame(oesTexId: Int, stMatrix: FloatArray) {
        if (hasPrevFrame) {
            val tmp = prevSlot
            prevSlot = currSlot
            currSlot = tmp
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frameFbo[currSlot])
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(oesCopyProgram)
        bindQuad(oesCopyProgram, stMatrix)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(oesCopyProgram, "uTex"), 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)

        if (!hasPrevFrame) {
            // Mirror first frame into prevSlot so pair is immediately valid
            prevSlot = currSlot
            currSlot = 1 - prevSlot
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frameFbo[currSlot])
            GLES20.glViewport(0, 0, width, height)
            GLES20.glUseProgram(oesCopyProgram)
            bindQuad(oesCopyProgram, stMatrix)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(oesCopyProgram, "uTex"), 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, width, height)
            hasPrevFrame = true
        }
        flowComputedForPair = false
    }

    fun canInterpolate(): Boolean = hasPrevFrame

    fun currentFrameTexId(): Int = frameTex[currSlot]
    fun previousFrameTexId(): Int = frameTex[prevSlot]

    /**
     * Synthesizes an intermediate frame at fraction [alpha] in (0, 1) between prevSlot and currSlot.
     * Flow estimation runs ONCE per frame pair and is reused for all intermediate sub-frames.
     */
    fun synthesizeFrame(alpha: Float): Int {
        val clamped = alpha.coerceIn(0f, 1f)
        if (!hasPrevFrame || clamped <= 0.01f) return frameTex[prevSlot]
        if (clamped >= 0.99f) return frameTex[currSlot]

        val flowTexelX = 1f / flowW.toFloat()
        val flowTexelY = 1f / flowH.toFloat()
        val maxSearchX = flowTexelX * 7.5f
        val maxSearchY = flowTexelY * 7.5f

        if (!flowComputedForPair) {
            // Pass 1: Estimate raw bidirectional optical flow at 1/4 resolution
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, flowFbo[0])
            GLES20.glViewport(0, 0, flowW, flowH)
            GLES20.glUseProgram(flowEstProgram)
            bindQuad(flowEstProgram, identityMatrix)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTex[prevSlot])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(flowEstProgram, "uPrevTex"), 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTex[currSlot])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(flowEstProgram, "uCurrTex"), 1)

            GLES20.glUniform2f(GLES20.glGetUniformLocation(flowEstProgram, "uFlowTexel"), flowTexelX, flowTexelY)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(flowEstProgram, "uMaxSearchUv"), maxSearchX, maxSearchY)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            // Pass 2: Edge-aware bilateral smoothing of flow vectors
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, flowFbo[1])
            GLES20.glViewport(0, 0, flowW, flowH)
            GLES20.glUseProgram(flowSmoothProgram)
            bindQuad(flowSmoothProgram, identityMatrix)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, flowTex[0])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(flowSmoothProgram, "uFlowTex"), 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTex[prevSlot])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(flowSmoothProgram, "uGuideTex"), 1)

            GLES20.glUniform2f(GLES20.glGetUniformLocation(flowSmoothProgram, "uFlowTexel"), flowTexelX, flowTexelY)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            flowComputedForPair = true
        }

        // Pass 3: Full-resolution bidirectional motion-compensated warp & occlusion-aware blend
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, interpFboId)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(warpProgram)
        bindQuad(warpProgram, identityMatrix)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTex[prevSlot])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(warpProgram, "uPrevTex"), 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTex[currSlot])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(warpProgram, "uCurrTex"), 1)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, flowTex[1])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(warpProgram, "uFlowTex"), 2)

        GLES20.glUniform2f(GLES20.glGetUniformLocation(warpProgram, "uMaxSearchUv"), maxSearchX, maxSearchY)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(warpProgram, "uAlpha"), clamped)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        // Restore default encoder framebuffer & active texture unit 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
        return interpTexId
    }

    fun release() {
        GLES20.glDeleteFramebuffers(2, frameFbo, 0)
        GLES20.glDeleteTextures(2, frameTex, 0)
        GLES20.glDeleteFramebuffers(1, intArrayOf(interpFboId), 0)
        GLES20.glDeleteTextures(1, intArrayOf(interpTexId), 0)
        GLES20.glDeleteFramebuffers(2, flowFbo, 0)
        GLES20.glDeleteTextures(2, flowTex, 0)
        GLES20.glDeleteProgram(oesCopyProgram)
        GLES20.glDeleteProgram(flowEstProgram)
        GLES20.glDeleteProgram(flowSmoothProgram)
        GLES20.glDeleteProgram(warpProgram)
    }

    private fun bindQuad(program: Int, matrix: FloatArray) {
        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        val aTex = GLES20.glGetAttribLocation(program, "aTex")
        val uMat = GLES20.glGetUniformLocation(program, "uTexMatrix")
        quadBuf.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quadBuf)
        GLES20.glEnableVertexAttribArray(aPos)
        quadBuf.position(2)
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, quadBuf)
        GLES20.glEnableVertexAttribArray(aTex)
        GLES20.glUniformMatrix4fv(uMat, 1, false, matrix, 0)
    }

    private fun createFboTexture(w: Int, h: Int): Pair<Int, Int> {
        val tex = IntArray(1)
        val fbo = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            max(16, w),
            max(16, h),
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )

        GLES20.glGenFramebuffers(1, fbo, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            tex[0],
            0
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return tex[0] to fbo[0]
    }

    private fun buildProgram(vSrc: String, fSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        return id
    }
}
