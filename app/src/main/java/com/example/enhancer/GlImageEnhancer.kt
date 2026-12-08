package com.example.enhancer

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.data.model.Anime4kMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

class GlImageEnhancer {

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var initialized = false

    var maxTextureSize: Int = 4096
        private set
    var maxFragmentUniformVectors: Int = 128
        private set

    private val quadVertices: FloatBuffer = ByteBuffer.allocateDirect(16 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 0f,
                     1f, -1f, 1f, 0f,
                    -1f,  1f, 0f, 1f,
                     1f,  1f, 1f, 1f
                )
            )
            position(0)
        }

    fun ensureInitialized(): Boolean {
        if (initialized) return true
        return runCatching {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return false
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                return false
            }
            val config = configs[0] ?: return false

            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (context == EGL14.EGL_NO_CONTEXT) return false

            val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, 16, EGL14.EGL_HEIGHT, 16, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) return false

            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return false

            val intBuf = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, intBuf, 0)
            if (intBuf[0] > 0) maxTextureSize = intBuf[0]
            GLES20.glGetIntegerv(GLES20.GL_MAX_FRAGMENT_UNIFORM_VECTORS, intBuf, 0)
            if (intBuf[0] > 0) maxFragmentUniformVectors = intBuf[0]

            initialized = true
            true
        }.getOrDefault(false)
    }

    fun enhanceAnime4k(
        source: Bitmap,
        mode: Anime4kMode,
        thinLines: Boolean,
        darkenLines: Boolean,
        profile: EnhancementRuntimeProfile
    ): Bitmap? {
        if (!ensureInitialized()) return null
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null

        val maxDim = min(profile.maxOutputDim, maxTextureSize)
        val desiredScale = 2.0f
        val safeScale = min(
            desiredScale,
            min(
                maxDim.toFloat() / source.width.coerceAtLeast(1),
                maxDim.toFloat() / source.height.coerceAtLeast(1)
            )
        ).coerceAtLeast(1.0f)

        val outW = (source.width * safeScale).toInt().coerceAtLeast(1)
        val outH = (source.height * safeScale).toInt().coerceAtLeast(1)
        val useHq = mode.isHighQuality && profile.anime4kAllowHq

        val srcTex = uploadTexture(source)
        val createdTextures = mutableListOf(srcTex)
        val createdFbos = mutableListOf<Int>()
        val createdPrograms = mutableListOf<Int>()

        return try {
            // Pass 1: Compute Rec.709 Luma in Alpha
            val (lumaFbo, lumaTex) = createFboAndTexture(source.width, source.height)
            createdFbos.add(lumaFbo); createdTextures.add(lumaTex)
            val lumaProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_LUMA)
            createdPrograms.add(lumaProg)
            renderPass(lumaProg, srcTex, lumaFbo, source.width, source.height)

            var curTex = lumaTex

            // Stage 1: Denoise (C) if C+A, plus Restore (A or B)
            if (mode.stage1 == 'C') {
                val (denFbo, denTex) = createFboAndTexture(source.width, source.height)
                createdFbos.add(denFbo); createdTextures.add(denTex)
                val denProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_ANIME4K_DENOISE_C)
                createdPrograms.add(denProg)
                renderPass(denProg, curTex, denFbo, source.width, source.height) { prog ->
                    GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / source.width, 1f / source.height)
                    GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uSigma"), if (useHq) 0.085f else 0.06f)
                }
                curTex = denTex
            }

            val restoreProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_ANIME4K_RESTORE)
            createdPrograms.add(restoreProg)
            val s1Passes = if (useHq) 2 else 1
            val s1Strength = when (mode.stage1) {
                'B' -> 0.45f
                'C' -> 0.60f
                else -> 0.68f
            }
            val s1SoftBias = if (mode.stage1 == 'B') 0.40f else 0.0f
            repeat(s1Passes) {
                val (rFbo, rTex) = createFboAndTexture(source.width, source.height)
                createdFbos.add(rFbo); createdTextures.add(rTex)
                renderPass(restoreProg, curTex, rFbo, source.width, source.height) { prog ->
                    GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / source.width, 1f / source.height)
                    GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uStrength"), s1Strength)
                    GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uSoftBias"), s1SoftBias)
                }
                curTex = rTex
            }

            // Optional toggle: 细化线条
            if (thinLines) {
                val (thinFbo, thinTex) = createFboAndTexture(source.width, source.height)
                createdFbos.add(thinFbo); createdTextures.add(thinTex)
                val thinProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_ANIME4K_THIN)
                createdPrograms.add(thinProg)
                renderPass(thinProg, curTex, thinFbo, source.width, source.height) { prog ->
                    GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / source.width, 1f / source.height)
                    GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uThinStrength"), if (useHq) 0.65f else 0.50f)
                }
                curTex = thinTex
            }

            // Optional toggle: 线条加黑
            if (darkenLines) {
                val (darkFbo, darkTex) = createFboAndTexture(source.width, source.height)
                createdFbos.add(darkFbo); createdTextures.add(darkTex)
                val darkProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_ANIME4K_DARKEN)
                createdPrograms.add(darkProg)
                renderPass(darkProg, curTex, darkFbo, source.width, source.height) { prog ->
                    GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / source.width, 1f / source.height)
                    GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uDarkenStrength"), if (useHq) 0.70f else 0.55f)
                }
                curTex = darkTex
            }

            // Edge-directed Upscale pass -> outW x outH
            val (upFbo, upTex) = createFboAndTexture(outW, outH)
            createdFbos.add(upFbo); createdTextures.add(upTex)
            val upProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_ANIME4K_UPSCALE)
            createdPrograms.add(upProg)
            val sharpness = if (useHq) 1.15f else 0.85f
            renderPass(upProg, curTex, upFbo, outW, outH) { prog ->
                GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / source.width, 1f / source.height)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uSharpness"), sharpness)
            }
            curTex = upTex

            // Stage 2: Post-upscale refinement (A or B)
            val (s2Fbo, s2Tex) = createFboAndTexture(outW, outH)
            createdFbos.add(s2Fbo); createdTextures.add(s2Tex)
            renderPass(restoreProg, curTex, s2Fbo, outW, outH) { prog ->
                GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / outW, 1f / outH)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uStrength"), if (mode.stage2 == 'B') 0.35f else 0.52f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uSoftBias"), if (mode.stage2 == 'B') 0.35f else 0.0f)
            }
            curTex = s2Tex

            val (finalFbo, finalTex) = createFboAndTexture(outW, outH)
            createdFbos.add(finalFbo); createdTextures.add(finalTex)
            val finProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_FINALIZE_ALPHA)
            createdPrograms.add(finProg)
            renderPass(finProg, curTex, finalFbo, outW, outH)

            readFboToBitmap(finalFbo, outW, outH)
        } catch (_: Throwable) {
            null
        } finally {
            cleanupGl(createdPrograms, createdFbos, createdTextures)
        }
    }

    /**
     * Executes an 8-channel UpConv Waifu2x JSON CNN directly on GPU using RGBA-packed FBOs.
     * Automatically skips excess hidden layers when `profile.waifu2xHiddenLayers` is degraded.
     */
    fun enhanceWaifu2xCnn(
        source: Bitmap,
        model: Waifu2xCnnModel,
        profile: EnhancementRuntimeProfile
    ): Bitmap? {
        if (!ensureInitialized()) return null
        if (maxFragmentUniformVectors < 80) return null
        val layers = Waifu2xCnnEngine.selectActiveLayers(model.layers, profile.waifu2xHiddenLayers)
        if (layers.size < 2) return null
        val first = layers.first()
        val last = layers.last()
        if (first.inPlanes != 3 || first.outPlanes != 8 || last.inPlanes != 8 || last.outPlanes != 12) {
            return null
        }
        for (i in 1 until layers.lastIndex) {
            if (layers[i].inPlanes != 8 || layers[i].outPlanes != 8) return null
        }

        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null

        val maxDim = min(profile.maxOutputDim, maxTextureSize)
        val rawOutW = source.width * 2
        val rawOutH = source.height * 2
        val preScale = min(1f, maxDim.toFloat() / max(rawOutW, rawOutH).coerceAtLeast(1))
        val workingBmp = if (preScale < 0.99f) {
            PlainScaler.scaleBilinear(
                source,
                (source.width * preScale).toInt().coerceAtLeast(1),
                (source.height * preScale).toInt().coerceAtLeast(1)
            )
        } else {
            source
        }

        val w = workingBmp.width
        val h = workingBmp.height
        val outW = w * 2
        val outH = h * 2

        val srcTex = uploadTexture(workingBmp, nearest = true)
        val createdTextures = mutableListOf(srcTex)
        val createdFbos = mutableListOf<Int>()
        val createdPrograms = mutableListOf<Int>()

        return try {
            val layer0Prog = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_W2X_LAYER0_RGB_TO_RGBA)
            val conv8to4Prog = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_W2X_CONV_8TO4)
            val shuffleProg = buildProgram(GlShaders.VERTEX_SHADER, GlShaders.FRAGMENT_W2X_PIXEL_SHUFFLE_2X)
            createdPrograms.addAll(listOf(layer0Prog, conv8to4Prog, shuffleProg))

            // Layer 0: 3 -> 8 (two RGBA textures: g0, g1)
            val (g0Fbo, g0Tex) = createFboAndTexture(w, h, nearest = true)
            val (g1Fbo, g1Tex) = createFboAndTexture(w, h, nearest = true)
            createdFbos.addAll(listOf(g0Fbo, g1Fbo))
            createdTextures.addAll(listOf(g0Tex, g1Tex))

            renderLayer0Group(layer0Prog, srcTex, g0Fbo, w, h, first, outOffset = 0)
            renderLayer0Group(layer0Prog, srcTex, g1Fbo, w, h, first, outOffset = 4)

            var curG0Tex = g0Tex
            var curG1Tex = g1Tex

            // Hidden layers 1 .. layers.lastIndex - 1 (8 -> 8)
            for (li in 1 until layers.lastIndex) {
                val layer = layers[li]
                val (n0Fbo, n0Tex) = createFboAndTexture(w, h, nearest = true)
                val (n1Fbo, n1Tex) = createFboAndTexture(w, h, nearest = true)
                createdFbos.addAll(listOf(n0Fbo, n1Fbo))
                createdTextures.addAll(listOf(n0Tex, n1Tex))

                renderConv8to4Group(conv8to4Prog, curG0Tex, curG1Tex, n0Fbo, w, h, layer, outOffset = 0, applyLeaky = true)
                renderConv8to4Group(conv8to4Prog, curG0Tex, curG1Tex, n1Fbo, w, h, layer, outOffset = 4, applyLeaky = true)
                curG0Tex = n0Tex
                curG1Tex = n1Tex
            }

            // Final layer: 8 -> 12 (three RGBA residual textures: r0, r1, r2 without LeakyReLU)
            val (r0Fbo, r0Tex) = createFboAndTexture(w, h, nearest = true)
            val (r1Fbo, r1Tex) = createFboAndTexture(w, h, nearest = true)
            val (r2Fbo, r2Tex) = createFboAndTexture(w, h, nearest = true)
            createdFbos.addAll(listOf(r0Fbo, r1Fbo, r2Fbo))
            createdTextures.addAll(listOf(r0Tex, r1Tex, r2Tex))

            renderConv8to4Group(conv8to4Prog, curG0Tex, curG1Tex, r0Fbo, w, h, last, outOffset = 0, applyLeaky = false)
            renderConv8to4Group(conv8to4Prog, curG0Tex, curG1Tex, r1Fbo, w, h, last, outOffset = 4, applyLeaky = false)
            renderConv8to4Group(conv8to4Prog, curG0Tex, curG1Tex, r2Fbo, w, h, last, outOffset = 8, applyLeaky = false)

            // PixelShuffle 2x assemble -> outW x outH
            val (outFbo, outTex) = createFboAndTexture(outW, outH, nearest = true)
            createdFbos.add(outFbo); createdTextures.add(outTex)

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, outFbo)
            GLES20.glViewport(0, 0, outW, outH)
            GLES20.glUseProgram(shuffleProg)

            bindSampler(shuffleProg, "uTexSrc", 0, srcTex)
            bindSampler(shuffleProg, "uRes0", 1, r0Tex)
            bindSampler(shuffleProg, "uRes1", 2, r1Tex)
            bindSampler(shuffleProg, "uRes2", 3, r2Tex)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(shuffleProg, "uSrcSize"), w.toFloat(), h.toFloat())
            GLES20.glUniform2f(GLES20.glGetUniformLocation(shuffleProg, "uSrcTexelSize"), 1f / w, 1f / h)

            drawQuad(shuffleProg)
            readFboToBitmap(outFbo, outW, outH)
        } catch (_: Throwable) {
            null
        } finally {
            if (workingBmp !== source) workingBmp.recycle()
            cleanupGl(createdPrograms, createdFbos, createdTextures)
        }
    }

    private fun renderLayer0Group(
        prog: Int,
        srcTex: Int,
        targetFbo: Int,
        w: Int,
        h: Int,
        layer: ConvLayerWeights,
        outOffset: Int
    ) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, targetFbo)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(prog)
        bindSampler(prog, "uTexture", 0, srcTex)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / w, 1f / h)

        val kr = FloatArray(9 * 4)
        val kg = FloatArray(9 * 4)
        val kb = FloatArray(9 * 4)
        for (tap in 0 until 9) {
            for (c in 0 until 4) {
                val o = outOffset + c
                kr[tap * 4 + c] = layer.weights[(o * 3 + 0) * 9 + tap]
                kg[tap * 4 + c] = layer.weights[(o * 3 + 1) * 9 + tap]
                kb[tap * 4 + c] = layer.weights[(o * 3 + 2) * 9 + tap]
            }
        }
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(prog, "uKR"), 9, kr, 0)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(prog, "uKG"), 9, kg, 0)
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(prog, "uKB"), 9, kb, 0)
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(prog, "uBias"),
            layer.bias[outOffset],
            layer.bias[outOffset + 1],
            layer.bias[outOffset + 2],
            layer.bias[outOffset + 3]
        )
        drawQuad(prog)
    }

    private fun renderConv8to4Group(
        prog: Int,
        inG0Tex: Int,
        inG1Tex: Int,
        targetFbo: Int,
        w: Int,
        h: Int,
        layer: ConvLayerWeights,
        outOffset: Int,
        applyLeaky: Boolean
    ) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, targetFbo)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(prog)
        bindSampler(prog, "uTexG0", 0, inG0Tex)
        bindSampler(prog, "uTexG1", 1, inG1Tex)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexelSize"), 1f / w, 1f / h)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uApplyLeaky"), if (applyLeaky) 1f else 0f)

        // Column-major mat4[9]: column `inCol` stores weights for output channels [outOffset..outOffset+3]
        val m0 = FloatArray(9 * 16)
        val m1 = FloatArray(9 * 16)
        for (tap in 0 until 9) {
            val base = tap * 16
            for (inCol in 0 until 4) {
                for (outRow in 0 until 4) {
                    val o = outOffset + outRow
                    m0[base + inCol * 4 + outRow] = layer.weights[(o * 8 + inCol) * 9 + tap]
                    m1[base + inCol * 4 + outRow] = layer.weights[(o * 8 + (4 + inCol)) * 9 + tap]
                }
            }
        }
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uM0"), 9, false, m0, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uM1"), 9, false, m1, 0)
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(prog, "uBias"),
            layer.bias[outOffset],
            layer.bias[outOffset + 1],
            layer.bias[outOffset + 2],
            layer.bias[outOffset + 3]
        )
        drawQuad(prog)
    }

    private fun bindSampler(prog: Int, name: String, unit: Int, texId: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, name), unit)
    }

    private fun uploadTexture(bitmap: Bitmap, nearest: Boolean = false): Int {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        val filter = if (nearest) GLES20.GL_NEAREST else GLES20.GL_LINEAR
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return tex[0]
    }

    private fun createFboAndTexture(width: Int, height: Int, nearest: Boolean = false): Pair<Int, Int> {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        val filter = if (nearest) GLES20.GL_NEAREST else GLES20.GL_LINEAR
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )

        val fbo = IntArray(1)
        GLES20.glGenFramebuffers(1, fbo, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, tex[0], 0
        )
        return fbo[0] to tex[0]
    }

    private fun renderPass(
        program: Int,
        inputTex: Int,
        targetFbo: Int,
        width: Int,
        height: Int,
        setupUniforms: ((Int) -> Unit)? = null
    ) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, targetFbo)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(program)
        bindSampler(program, "uTexture", 0, inputTex)
        setupUniforms?.invoke(program)
        drawQuad(program)
    }

    private fun drawQuad(program: Int) {
        val posLoc = GLES20.glGetAttribLocation(program, "aPosition")
        val texLoc = GLES20.glGetAttribLocation(program, "aTexCoord")

        quadVertices.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)

        quadVertices.position(2)
        GLES20.glEnableVertexAttribArray(texLoc)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(texLoc)
    }

    private fun readFboToBitmap(fbo: Int, width: Int, height: Int): Bitmap {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        val buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
        buffer.rewind()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(buffer)
        return bitmap
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun cleanupGl(programs: List<Int>, fbos: List<Int>, textures: List<Int>) {
        if (programs.isNotEmpty()) {
            programs.forEach { GLES20.glDeleteProgram(it) }
        }
        if (fbos.isNotEmpty()) {
            val arr = fbos.toIntArray()
            GLES20.glDeleteFramebuffers(arr.size, arr, 0)
        }
        if (textures.isNotEmpty()) {
            val arr = textures.toIntArray()
            GLES20.glDeleteTextures(arr.size, arr, 0)
        }
    }

    fun release() {
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
        initialized = false
    }
}
