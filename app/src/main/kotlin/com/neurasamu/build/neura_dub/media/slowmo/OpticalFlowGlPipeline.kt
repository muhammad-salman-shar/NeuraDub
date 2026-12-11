package com.neurasamu.build.neura_dub.media.slowmo

import android.opengl.GLES11Ext
import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * CapCut-Grade Crisp, Zero-Wave OpenGL ES 2.0 Motion-Compensated Frame Interpolator.
 *
 * Eliminates the "watery/jelly ripple" artifacts of raw gradient-division optical flow via:
 *  1. Zero-motion-biased compact diamond block SAD matching (static/flat areas stay 100% locked).
 *  2. 3x3 vector-consistency outlier rejection (straight lines stay rigid, no wavy distortions).
 *  3. Strict Warp-Verification Gate: warps ONLY when motion prediction beats raw blend with low residual;
 *     falls back cleanly on occlusions and snaps cleanly across hard cuts.
 */
class OpticalFlowGlPipeline(
    val width: Int,
    val height: Int
) {
    private val flowW: Int = (width / 6).coerceIn(64, 180)
    private val flowH: Int = (height / 6).coerceIn(64, 180)

    private val frameTex = IntArray(2)
    private val frameFbo = IntArray(2)
    val interpTexId: Int
    private val interpFboId: Int

    private val flowTex = IntArray(2)
    private val flowFbo = IntArray(2)

    private val oesCopyProgram: Int
    private val flowEstProgram: Int
    private val flowFilterProgram: Int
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
            precision mediump float;
            uniform samplerExternalOES uTex;
            varying vec2 vUv;
            void main() {
                gl_FragColor = texture2D(uTex, vUv);
            }
        """.trimIndent()

        // Pass 1: Zero-Motion-Biased Multi-Scale Diamond Block Matcher (27 taps, zero watery noise)
        val flowEstFrag = """
            precision mediump float;
            uniform sampler2D uPrevTex;
            uniform sampler2D uCurrTex;
            uniform vec2 uFlowTexel;
            uniform vec2 uMaxSearchUv;
            varying vec2 vUv;

            float patchSad(vec2 dUv) {
                vec2 uvA = clamp(vUv - dUv * 0.5, 0.004, 0.996);
                vec2 uvB = clamp(vUv + dUv * 0.5, 0.004, 0.996);
                vec2 p = uFlowTexel * 0.85;

                vec3 a0 = texture2D(uPrevTex, uvA).rgb;
                vec3 b0 = texture2D(uCurrTex, uvB).rgb;
                vec3 a1 = texture2D(uPrevTex, clamp(uvA + vec2(p.x, p.y), 0.002, 0.998)).rgb;
                vec3 b1 = texture2D(uCurrTex, clamp(uvB + vec2(p.x, p.y), 0.002, 0.998)).rgb;
                vec3 a2 = texture2D(uPrevTex, clamp(uvA - vec2(p.x, p.y), 0.002, 0.998)).rgb;
                vec3 b2 = texture2D(uCurrTex, clamp(uvB - vec2(p.x, p.y), 0.002, 0.998)).rgb;

                float err = length(a0 - b0) + length(a1 - b1) * 0.75 + length(a2 - b2) * 0.75;
                // Regularize strongly toward zero motion so flat/static backgrounds never ripple
                float motionPen = length(dUv / max(uMaxSearchUv, vec2(0.0001))) * 0.055;
                return err + motionPen;
            }

            void main() {
                vec2 bestUv = vec2(0.0);
                float zeroErr = patchSad(vec2(0.0));
                float bestErr = zeroErr;

                // If zero-motion match is already crisp, lock directly to zero (eliminates watery waves on static/skin/sky)
                if (zeroErr > 0.045) {
                    // Coarse 8-direction ring (radius = 0.65 * maxSearch)
                    vec2 r1 = uMaxSearchUv * 0.65;
                    vec2 c0 = vec2( r1.x,  0.0);
                    vec2 c1 = vec2(-r1.x,  0.0);
                    vec2 c2 = vec2( 0.0,  r1.y);
                    vec2 c3 = vec2( 0.0, -r1.y);
                    vec2 c4 = vec2( r1.x,  r1.y) * 0.707;
                    vec2 c5 = vec2(-r1.x,  r1.y) * 0.707;
                    vec2 c6 = vec2( r1.x, -r1.y) * 0.707;
                    vec2 c7 = vec2(-r1.x, -r1.y) * 0.707;

                    float e;
                    e = patchSad(c0); if (e < bestErr) { bestErr = e; bestUv = c0; }
                    e = patchSad(c1); if (e < bestErr) { bestErr = e; bestUv = c1; }
                    e = patchSad(c2); if (e < bestErr) { bestErr = e; bestUv = c2; }
                    e = patchSad(c3); if (e < bestErr) { bestErr = e; bestUv = c3; }
                    e = patchSad(c4); if (e < bestErr) { bestErr = e; bestUv = c4; }
                    e = patchSad(c5); if (e < bestErr) { bestErr = e; bestUv = c5; }
                    e = patchSad(c6); if (e < bestErr) { bestErr = e; bestUv = c6; }
                    e = patchSad(c7); if (e < bestErr) { bestErr = e; bestUv = c7; }

                    // Fine 4-direction refinement around winner (radius = 0.28 * maxSearch)
                    vec2 r2 = uMaxSearchUv * 0.28;
                    vec2 base = bestUv;
                    vec2 f0 = clamp(base + vec2( r2.x,  0.0), -uMaxSearchUv, uMaxSearchUv);
                    vec2 f1 = clamp(base + vec2(-r2.x,  0.0), -uMaxSearchUv, uMaxSearchUv);
                    vec2 f2 = clamp(base + vec2( 0.0,  r2.y), -uMaxSearchUv, uMaxSearchUv);
                    vec2 f3 = clamp(base + vec2( 0.0, -r2.y), -uMaxSearchUv, uMaxSearchUv);

                    e = patchSad(f0); if (e < bestErr) { bestErr = e; bestUv = f0; }
                    e = patchSad(f1); if (e < bestErr) { bestErr = e; bestUv = f1; }
                    e = patchSad(f2); if (e < bestErr) { bestErr = e; bestUv = f2; }
                    e = patchSad(f3); if (e < bestErr) { bestErr = e; bestUv = f3; }
                }

                // Confidence is high ONLY when motion match genuinely beats zero-motion & residual is clean
                float gain = max(0.0, zeroErr - bestErr);
                float conf = clamp((gain / (zeroErr + 0.02)) * 2.2, 0.0, 1.0) * (1.0 - smoothstep(0.28, 0.65, bestErr));
                if (bestErr > zeroErr * 0.90) {
                    bestUv = vec2(0.0);
                    conf = 0.0;
                }

                vec2 enc = clamp((bestUv / max(uMaxSearchUv, vec2(0.0001))) * 0.5 + 0.5, 0.0, 1.0);
                gl_FragColor = vec4(enc.x, enc.y, conf, 1.0);
            }
        """.trimIndent()

        // Pass 2: 3x3 Vector-Consistency Outlier Filter (rigid smooth motion, kills local ripples)
        val flowFilterFrag = """
            precision mediump float;
            uniform sampler2D uFlowTex;
            uniform sampler2D uGuideTex;
            uniform vec2 uFlowTexel;
            varying vec2 vUv;

            void main() {
                vec4 center = texture2D(uFlowTex, vUv);
                vec3 cCol = texture2D(uGuideTex, vUv).rgb;

                // First pass: neighborhood consensus vector
                vec2 avgV = vec2(0.0);
                float avgW = 0.0;
                for (int iy = -1; iy <= 1; iy++) {
                    for (int ix = -1; ix <= 1; ix++) {
                        vec2 suv = clamp(vUv + vec2(float(ix), float(iy)) * uFlowTexel * 1.4, 0.002, 0.998);
                        vec4 sf = texture2D(uFlowTex, suv);
                        vec3 sg = texture2D(uGuideTex, suv).rgb;
                        float colW = exp(-dot(sg - cCol, sg - cCol) * 28.0);
                        float w = colW * (0.15 + sf.b * 0.85);
                        avgV += sf.rg * w;
                        avgW += w;
                    }
                }
                vec2 consensus = (avgW > 0.001) ? (avgV / avgW) : vec2(0.5);

                // Second pass: reject outliers that disagree with consensus
                vec2 cleanV = vec2(0.0);
                float cleanC = 0.0;
                float cleanW = 0.0;
                for (int iy = -1; iy <= 1; iy++) {
                    for (int ix = -1; ix <= 1; ix++) {
                        vec2 suv = clamp(vUv + vec2(float(ix), float(iy)) * uFlowTexel * 1.4, 0.002, 0.998);
                        vec4 sf = texture2D(uFlowTex, suv);
                        float vDiff = length(sf.rg - consensus);
                        float inlier = 1.0 - smoothstep(0.06, 0.22, vDiff);
                        float w = inlier * (0.20 + sf.b * 0.80);
                        cleanV += sf.rg * w;
                        cleanC += sf.b * w;
                        cleanW += w;
                    }
                }
                vec2 outV = (cleanW > 0.001) ? (cleanV / cleanW) : consensus;
                float outC = (cleanW > 0.001) ? (cleanC / cleanW) : (center.b * 0.5);
                gl_FragColor = vec4(outV, outC, 1.0);
            }
        """.trimIndent()

        // Pass 3: Strict Verification-Gated Crisp Frame Synthesis (zero waves, sharp detail)
        val warpFrag = """
            precision mediump float;
            uniform sampler2D uPrevTex;
            uniform sampler2D uCurrTex;
            uniform sampler2D uFlowTex;
            uniform vec2 uMaxSearchUv;
            uniform float uAlpha;
            varying vec2 vUv;

            void main() {
                vec3 rawA = texture2D(uPrevTex, vUv).rgb;
                vec3 rawB = texture2D(uCurrTex, vUv).rgb;
                float rawDiff = length(rawA - rawB);

                // Scene cut or extreme flash: crisp frame snap (never muddy ghosting)
                if (rawDiff > 0.65) {
                    gl_FragColor = vec4((uAlpha < 0.5) ? rawA : rawB, 1.0);
                    return;
                }

                // Static pixel shortcut: 100% razor-sharp zero-warp blend
                if (rawDiff < 0.035) {
                    gl_FragColor = vec4(mix(rawA, rawB, uAlpha), 1.0);
                    return;
                }

                vec4 fs = texture2D(uFlowTex, vUv);
                vec2 flow = (fs.rg * 2.0 - 1.0) * uMaxSearchUv;
                float conf = smoothstep(0.18, 0.65, fs.b);
                vec2 activeFlow = flow * conf;

                vec2 uvA = clamp(vUv - activeFlow * uAlpha, 0.001, 0.999);
                vec2 uvB = clamp(vUv + activeFlow * (1.0 - uAlpha), 0.001, 0.999);
                vec3 warpA = texture2D(uPrevTex, uvA).rgb;
                vec3 warpB = texture2D(uCurrTex, uvB).rgb;
                float warpDiff = length(warpA - warpB);

                // Strict quality gate: ONLY accept warped pixels if they are genuinely MORE consistent than unwarped!
                float improves = smoothstep(rawDiff * 1.02, rawDiff * 0.68, warpDiff);
                float lowResidual = smoothstep(0.32, 0.08, warpDiff);
                float useWarp = conf * improves * lowResidual;

                vec3 warpedMix = mix(warpA, warpB, uAlpha);
                // Fallback on occlusion/disocclusion: crisp temporal mix (biased slightly toward nearer frame to stay sharp)
                float sharpAlpha = smoothstep(0.12, 0.88, uAlpha);
                vec3 crispFallback = mix(rawA, rawB, sharpAlpha);

                vec3 outCol = mix(crispFallback, warpedMix, useWarp);
                gl_FragColor = vec4(clamp(outCol, 0.0, 1.0), 1.0);
            }
        """.trimIndent()

        oesCopyProgram = buildProgram(vShader, oesCopyFrag)
        flowEstProgram = buildProgram(vShader, flowEstFrag)
        flowFilterProgram = buildProgram(vShader, flowFilterFrag)
        warpProgram = buildProgram(vShader, warpFrag)
    }

    fun resetClip() {
        hasPrevFrame = false
        flowComputedForPair = false
    }

    fun pushDecodedOesFrame(oesTexId: Int, stMatrix: FloatArray) {
        if (hasPrevFrame) {
            val tmp = prevSlot
            prevSlot = currSlot
            currSlot = tmp
        }
        drawOesToFbo(frameFbo[currSlot], oesTexId, stMatrix)
        if (!hasPrevFrame) {
            prevSlot = currSlot
            currSlot = 1 - prevSlot
            drawOesToFbo(frameFbo[currSlot], oesTexId, stMatrix)
            hasPrevFrame = true
        }
        flowComputedForPair = false
    }

    private fun drawOesToFbo(fboId: Int, oesTexId: Int, stMatrix: FloatArray) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(oesCopyProgram)
        bindQuad(oesCopyProgram, stMatrix)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(oesCopyProgram, "uTex"), 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
    }

    fun canInterpolate(): Boolean = hasPrevFrame
    fun currentFrameTexId(): Int = frameTex[currSlot]
    fun previousFrameTexId(): Int = frameTex[prevSlot]

    fun synthesizeFrame(alpha: Float): Int {
        val clamped = alpha.coerceIn(0f, 1f)
        if (!hasPrevFrame || clamped <= 0.01f) return frameTex[prevSlot]
        if (clamped >= 0.99f) return frameTex[currSlot]

        val flowTexelX = 1f / flowW.toFloat()
        val flowTexelY = 1f / flowH.toFloat()
        val maxSearchX = flowTexelX * 3.8f
        val maxSearchY = flowTexelY * 3.8f

        if (!flowComputedForPair) {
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

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, flowFbo[1])
            GLES20.glViewport(0, 0, flowW, flowH)
            GLES20.glUseProgram(flowFilterProgram)
            bindQuad(flowFilterProgram, identityMatrix)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, flowTex[0])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(flowFilterProgram, "uFlowTex"), 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTex[prevSlot])
            GLES20.glUniform1i(GLES20.glGetUniformLocation(flowFilterProgram, "uGuideTex"), 1)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(flowFilterProgram, "uFlowTexel"), flowTexelX, flowTexelY)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            flowComputedForPair = true
        }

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
        GLES20.glDeleteProgram(flowFilterProgram)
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
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            max(16, w), max(16, h), 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glGenFramebuffers(1, fbo, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex[0], 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return tex[0] to fbo[0]
    }

    private fun buildProgram(vSrc: String, fSrc: String): Int {
        val vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER).also {
            GLES20.glShaderSource(it, vSrc)
            GLES20.glCompileShader(it)
        }
        val fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER).also {
            GLES20.glShaderSource(it, fSrc)
            GLES20.glCompileShader(it)
        }
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vs)
            GLES20.glAttachShader(it, fs)
            GLES20.glLinkProgram(it)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
        }
    }
}
