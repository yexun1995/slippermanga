package com.example

import com.example.data.model.Anime4kMode
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.Waifu2xPreset
import com.example.enhancer.Anime4kCpuFallback
import com.example.enhancer.GlShaders
import com.example.enhancer.PlainScaler
import com.example.enhancer.Waifu2xCnnEngine
import com.example.enhancer.Waifu2xModelRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

class EnhancementJvmAcceptanceTest {

    private fun resolveModelsDir(): File {
        val candidates = listOf(
            File("src/main/assets/models"),
            File("app/src/main/assets/models")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate assets/models directory from ${File(".").absolutePath}")
    }

    private fun createSyntheticMangaPixels(w: Int = 48, h: Int = 48): IntArray {
        val px = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val speckle = if (((x * 17 + y * 31) % 7) == 0 && x < w / 2) -38 else 0
                val isDiag = abs(x - y) <= 1
                val isVert = abs(x - w * 3 / 4) <= 1
                val isHalo = abs(x - w * 3 / 4) == 2
                val base = when {
                    isDiag || isVert -> 24
                    isHalo -> 140
                    else -> (245 + speckle).coerceIn(0, 255)
                }
                val b = if (x >= w / 2 && !isDiag && !isVert && !isHalo) 232 else base
                px[y * w + x] = (0xFF shl 24) or (base shl 16) or (base shl 8) or b
            }
        }
        return px
    }

    private fun meanAbsDiff(a: IntArray, b: IntArray): Double {
        assertEquals(a.size, b.size)
        var sum = 0L
        for (i in a.indices) {
            val c1 = a[i]; val c2 = b[i]
            sum += abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF))
            sum += abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF))
            sum += abs((c1 and 0xFF) - (c2 and 0xFF))
        }
        return sum.toDouble() / (a.size * 3.0)
    }

    private fun patchStdDev(px: IntArray, stride: Int, x0: Int, y0: Int, pw: Int, ph: Int): Double {
        val vals = ArrayList<Double>(pw * ph)
        for (y in y0 until y0 + ph) {
            for (x in x0 until x0 + pw) {
                val c = px[y * stride + x]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                vals.add(0.299 * r + 0.587 * g + 0.114 * b)
            }
        }
        val mean = vals.average()
        val varSum = vals.sumOf { (it - mean) * (it - mean) }
        return sqrt(varSum / vals.size)
    }

    @Test
    fun `criterion 1 - all 11 waifu2x presets (1 TFLite + 10 JSON fallback), 6 anime4k presets, and GLSL shaders load offline`() {
        val modelsDir = resolveModelsDir()
        assertEquals(11, Waifu2xPreset.entries.size)
        assertEquals(Waifu2xPreset.UPCONV7_ANIME_2X, Waifu2xPreset.entries.first())
        assertEquals(6, Anime4kMode.entries.size)
        assertEquals(2, PlainScaleAlgorithm.entries.size)

        Waifu2xPreset.entries.forEach { preset ->
            val file = File(modelsDir, preset.assetFileName)
            assertTrue("Missing asset ${preset.assetFileName}", file.exists())
            if (preset.assetFileName.endsWith(".tflite")) {
                val bytes = file.readBytes()
                assertTrue("TFLite asset too small: ${bytes.size}", bytes.size in 2_000_000..2_600_000)
                assertEquals('T'.code.toByte(), bytes[4])
                assertEquals('F'.code.toByte(), bytes[5])
                assertEquals('L'.code.toByte(), bytes[6])
                assertEquals('3'.code.toByte(), bytes[7])
            } else {
                val model = Waifu2xModelRepository.parseUpConvJson(preset.label, file.readText(), isCustom = false)
                assertFalse(model.isCustom)
                assertEquals("Expected 5-layer UpConv CNN for ${preset.label}", 5, model.layers.size)
                assertEquals(3, model.layers.first().inPlanes)
                assertEquals(8, model.layers.first().outPlanes)
                assertEquals(12, model.layers.last().outPlanes)
            }
        }

        // Verify GLSL shaders for both Anime4K & Waifu2x are present and non-empty
        assertTrue(GlShaders.FRAGMENT_ANIME4K_RESTORE.contains("gl_FragColor"))
        assertTrue(GlShaders.FRAGMENT_ANIME4K_THIN.contains("uThinStrength"))
        assertTrue(GlShaders.FRAGMENT_ANIME4K_DARKEN.contains("uDarkenStrength"))
        assertTrue(GlShaders.FRAGMENT_W2X_LAYER0_RGB_TO_RGBA.contains("uKR"))
        assertTrue(GlShaders.FRAGMENT_W2X_CONV_8TO4.contains("uM0"))
        assertTrue(GlShaders.FRAGMENT_W2X_PIXEL_SHUFFLE_2X.contains("quad"))
    }

    @Test
    fun `criterion 2 and 3 - plain interpolation, anime4k, and waifu2x produce distinct measurable outputs`() {
        val modelsDir = resolveModelsDir()
        val srcW = 48
        val srcH = 48
        val src = createSyntheticMangaPixels(srcW, srcH)

        val bilinear = PlainScaler.scaleBilinearPixels(src, srcW, srcH, srcW * 2, srcH * 2)
        val lanczos = PlainScaler.scaleLanczos3Pixels(src, srcW, srcH, srcW * 2, srcH * 2)

        val a4kBase = Anime4kCpuFallback.enhancePixels(
            pixels = src, w = srcW, h = srcH,
            mode = Anime4kMode.AA_HQ, thinLines = false, darkenLines = false,
            maxOutputDim = 2560, allowHq = true
        )
        val a4kThinDark = Anime4kCpuFallback.enhancePixels(
            pixels = src, w = srcW, h = srcH,
            mode = Anime4kMode.AA_HQ, thinLines = true, darkenLines = true,
            maxOutputDim = 2560, allowHq = true
        )

        val w2xNoNoiseModel = Waifu2xModelRepository.parseUpConvJson(
            "m0", File(modelsDir, Waifu2xPreset.MANGA_2X.assetFileName).readText(), false
        )
        val w2xNoise3Model = Waifu2xModelRepository.parseUpConvJson(
            "m3", File(modelsDir, Waifu2xPreset.MANGA_2X_NOISE3.assetFileName).readText(), false
        )
        val w2xPhoto3Model = Waifu2xModelRepository.parseUpConvJson(
            "p3", File(modelsDir, Waifu2xPreset.PHOTO_2X_NOISE3.assetFileName).readText(), false
        )

        val w2xNoNoise = Waifu2xCnnEngine.inferTiledPixels(src, srcW, srcH, w2xNoNoiseModel, maxOutputDim = 2560)
        val w2xNoise3 = Waifu2xCnnEngine.inferTiledPixels(src, srcW, srcH, w2xNoise3Model, maxOutputDim = 2560)
        val w2xPhoto3 = Waifu2xCnnEngine.inferTiledPixels(src, srcW, srcH, w2xPhoto3Model, maxOutputDim = 2560)

        assertEquals(96, a4kBase.width)
        assertEquals(96, w2xNoise3.width)

        // Criterion 3: Plain Bilinear vs Lanczos3 vs AI routes differ measurably
        assertTrue(meanAbsDiff(bilinear, lanczos) > 0.2)
        assertTrue(meanAbsDiff(bilinear, a4kBase.pixels) > 1.0)
        assertTrue(meanAbsDiff(bilinear, w2xNoNoise.pixels) > 0.5)

        // Criterion 2: Anime4K vs Waifu2x differ; thin+darken alters Anime4K; Noise3 denoises speckle vs MANGA_2X
        assertTrue(meanAbsDiff(a4kBase.pixels, w2xNoise3.pixels) > 1.0)
        assertTrue(meanAbsDiff(a4kBase.pixels, a4kThinDark.pixels) > 0.5)
        assertTrue(meanAbsDiff(w2xNoNoise.pixels, w2xNoise3.pixels) > 0.3)
        assertTrue(meanAbsDiff(w2xNoise3.pixels, w2xPhoto3.pixels) > 0.05)

        // Denoise level 3 must measurably reduce paper speckle variance vs MANGA_2X (no denoise)
        val stdNoNoise = patchStdDev(w2xNoNoise.pixels, 96, 26, 4, 18, 10)
        val stdNoise3 = patchStdDev(w2xNoise3.pixels, 96, 26, 4, 18, 10)
        assertTrue(
            "Expected Waifu2x Noise3 ($stdNoise3) < MANGA_2X ($stdNoNoise) in noisy paper patch",
            stdNoise3 < stdNoNoise
        )
    }

    @Test
    fun `criterion 4 and 5 - low-end degradation bounds output and invalid weights are rejected`() {
        val modelsDir = resolveModelsDir()
        val fullModel = Waifu2xModelRepository.parseUpConvJson(
            "full", File(modelsDir, Waifu2xPreset.MANGA_2X_NOISE1.assetFileName).readText(), false
        )

        // Degrading from 4 hidden layers to 2 hidden layers keeps valid 3->8->8->12 topology
        val degradedLayers = Waifu2xCnnEngine.selectActiveLayers(fullModel.layers, maxHiddenLayers = 2)
        assertEquals(3, degradedLayers.size)
        assertEquals(12, degradedLayers.last().outPlanes)

        // Large synthetic 1000x1200 page under maxOutputDim=1600 caps cleanly without OOM
        val largeW = 1000
        val largeH = 1200
        val largeSrc = IntArray(largeW * largeH) { 0xFFEEEEEE.toInt() }
        val degradedRes = Waifu2xCnnEngine.inferTiledPixels(
            srcPixels = largeSrc,
            srcW = largeW,
            srcH = largeH,
            model = fullModel,
            maxOutputDim = 1600,
            tileSize = 256,
            maxHiddenLayers = 2
        )
        assertTrue("Degraded width ${degradedRes.width} should be <= 1600", degradedRes.width <= 1600)
        assertTrue("Degraded height ${degradedRes.height} should be <= 1600", degradedRes.height <= 1600)

        // Criterion 5: Valid custom JSON parses cleanly, invalid JSON fails cleanly
        val customOk = Waifu2xModelRepository.parseUpConvJson(
            "custom.json", File(modelsDir, Waifu2xPreset.MANGA_2X_NOISE2.assetFileName).readText(), isCustom = true
        )
        assertTrue(customOk.isCustom)
        assertEquals(5, customOk.layers.size)

        val brokenResult = runCatching {
            Waifu2xModelRepository.parseUpConvJson("broken.json", """{"invalid":true}""", isCustom = true)
        }
        assertTrue("Malformed custom JSON model must fail gracefully", brokenResult.isFailure)
    }

    @Test
    fun `criterion 6 - real TFLite UpConv7 model satisfies LiteRT contract and outperforms legacy JSON & plain scaling on PSNR`() {
        val modelsDir = resolveModelsDir()
        val tfliteFile = File(modelsDir, Waifu2xPreset.UPCONV7_ANIME_2X.assetFileName)
        val bytes = tfliteFile.readBytes()
        val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)

        fun readIntVec(off: Int): IntArray {
            val n = bb.getInt(off)
            return IntArray(n) { i -> bb.getInt(off + 4 + i * 4) }
        }
        fun readOffVec(off: Int): IntArray {
            val n = bb.getInt(off)
            return IntArray(n) { i ->
                val elemOff = off + 4 + i * 4
                elemOff + bb.getInt(elemOff)
            }
        }
        fun readTableSlots(tOff: Int): IntArray {
            val vtOff = tOff - bb.getInt(tOff)
            val vSz = bb.getShort(vtOff).toInt() and 0xFFFF
            val count = (vSz - 4) / 2
            return IntArray(count) { i -> bb.getShort(vtOff + 4 + i * 2).toInt() and 0xFFFF }
        }
        fun readFloatBuf(bufTableOff: Int): FloatArray {
            val bs = readTableSlots(bufTableOff)
            val dataVecOff = bufTableOff + bs[0] + bb.getInt(bufTableOff + bs[0])
            val nBytes = bb.getInt(dataVecOff)
            val fArr = FloatArray(nBytes / 4)
            for (i in fArr.indices) {
                fArr[i] = bb.getFloat(dataVecOff + 4 + i * 4)
            }
            return fArr
        }

        val root = bb.getInt(0)
        val mSlots = readTableSlots(root)
        val opcodes = readOffVec(root + mSlots[1] + bb.getInt(root + mSlots[1]))
        assertEquals(4, opcodes.size)
        val sgs = readOffVec(root + mSlots[2] + bb.getInt(root + mSlots[2]))
        val sg = sgs[0]
        val sgSlots = readTableSlots(sg)
        val tensors = readOffVec(sg + sgSlots[0] + bb.getInt(sg + sgSlots[0]))
        val sgInputs = readIntVec(sg + sgSlots[1] + bb.getInt(sg + sgSlots[1]))
        val sgOutputs = readIntVec(sg + sgSlots[2] + bb.getInt(sg + sgSlots[2]))
        val bufOffs = readOffVec(root + mSlots[4] + bb.getInt(root + mSlots[4]))

        // Verify LiteRT runner contract: input [1, 128, 128, 3] FLOAT32, output [1, 256, 256, 3] FLOAT32
        val inSlots = readTableSlots(tensors[sgInputs[0]])
        val inShape = readIntVec(tensors[sgInputs[0]] + inSlots[0] + bb.getInt(tensors[sgInputs[0]] + inSlots[0]))
        assertEquals(listOf(1, 128, 128, 3), inShape.toList())
        val outSlots = readTableSlots(tensors[sgOutputs[0]])
        val outShape = readIntVec(tensors[sgOutputs[0]] + outSlots[0] + bb.getInt(tensors[sgOutputs[0]] + outSlots[0]))
        assertEquals(listOf(1, 256, 256, 3), outShape.toList())

        // Extract all 7 Conv2D weights/biases (buffers 2..15) directly from the .tflite FlatBuffer
        val convWeights = Array(7) { i -> readFloatBuf(bufOffs[2 + i * 2]) }
        val convBiases = Array(7) { i -> readFloatBuf(bufOffs[3 + i * 2]) }

        // Build crisp 256x256 anime-style ink line-art + tone ground truth, downscale 2x to 128x128
        val gtW = 256; val gtH = 256
        val gtPixels = IntArray(gtW * gtH)
        for (y in 0 until gtH) {
            for (x in 0 until gtW) {
                val dx = x - 128
                val dy = y - 128
                val r = sqrt((dx * dx + dy * dy).toDouble())
                val onCircle = abs(r - 74.0) < 2.2
                val onLine1 = abs(y - (0.65 * x + 30.0)) < 2.0
                val onLine2 = abs(x - (0.35 * y + 40.0)) < 1.8
                val onTone = x > 140 && y > 140 && ((x + y) % 4 == 0)
                val lum = when {
                    onCircle || onLine1 || onLine2 -> 24
                    onTone -> 175
                    x < 110 && y > 120 -> 215
                    else -> 246
                }
                gtPixels[y * gtW + x] = (0xFF shl 24) or (lum shl 16) or (lum shl 8) or lum
            }
        }
        // Box-filter 2x downscale -> 128x128 low-res source (plus subtle JPEG-like noise1 rounding)
        val lrW = 128; val lrH = 128
        val lrPixels = IntArray(lrW * lrH)
        for (y in 0 until lrH) {
            for (x in 0 until lrW) {
                var sum = 0
                for (sy in 0..1) for (sx in 0..1) {
                    sum += gtPixels[(y * 2 + sy) * gtW + (x * 2 + sx)] and 0xFF
                }
                val avg = (sum / 4).coerceIn(0, 255)
                lrPixels[y * lrW + x] = (0xFF shl 24) or (avg shl 16) or (avg shl 8) or avg
            }
        }

        val bilinear = PlainScaler.scaleBilinearPixels(lrPixels, lrW, lrH, gtW, gtH)
        val lanczos = PlainScaler.scaleLanczos3Pixels(lrPixels, lrW, lrH, gtW, gtH)
        val legacyModel = Waifu2xModelRepository.parseUpConvJson(
            "legacy", File(modelsDir, Waifu2xPreset.MANGA_2X_NOISE1.assetFileName).readText(), false
        )
        val legacyOut = Waifu2xCnnEngine.inferTiledPixels(lrPixels, lrW, lrH, legacyModel, maxOutputDim = 1024).pixels

        // Execute exact TFLite graph on [1, 128, 128, 3]:
        // MirrorPad(REFLECT, 7) -> 142x142x3 -> 6x(Conv2D VALID + LeakyReLU 0.1) -> Conv2D(12) -> DepthToSpace(2)
        fun mirrorIdx(i: Int, n: Int): Int {
            var v = i
            while (v < 0 || v >= n) {
                if (v < 0) v = -v
                if (v >= n) v = 2 * n - 2 - v
            }
            return v
        }
        val padW = lrW + 14; val padH = lrH + 14
        var feat = FloatArray(padW * padH * 3)
        for (py in 0 until padH) {
            val sy = mirrorIdx(py - 7, lrH)
            for (px in 0 until padW) {
                val sx = mirrorIdx(px - 7, lrW)
                val c = lrPixels[sy * lrW + sx]
                val base = (py * padW + px) * 3
                feat[base] = ((c ushr 16) and 0xFF) / 255f
                feat[base + 1] = ((c ushr 8) and 0xFF) / 255f
                feat[base + 2] = (c and 0xFF) / 255f
            }
        }
        val specs = listOf(
            3 to 16, 16 to 32, 32 to 64, 64 to 128, 128 to 128, 128 to 256, 256 to 12
        )
        var curW = padW; var curH = padH
        for (li in specs.indices) {
            val (inC, outC) = specs[li]
            val outW = curW - 2; val outH = curH - 2
            val wArr = convWeights[li]; val bArr = convBiases[li]
            val next = FloatArray(outW * outH * outC)
            val applyLeaky = li < 6
            for (oy in 0 until outH) {
                for (ox in 0 until outW) {
                    val outBase = (oy * outW + ox) * outC
                    for (oc in 0 until outC) {
                        var acc = bArr[oc]
                        val wOutBase = oc * 9 * inC
                        for (ky in 0 until 3) {
                            val rowBase = ((oy + ky) * curW + ox) * inC
                            val wKyBase = wOutBase + ky * 3 * inC
                            for (kx in 0 until 3) {
                                val inBase = rowBase + kx * inC
                                val wKxBase = wKyBase + kx * inC
                                var s = 0f
                                for (ic in 0 until inC) {
                                    s += feat[inBase + ic] * wArr[wKxBase + ic]
                                }
                                acc += s
                            }
                        }
                        if (applyLeaky && acc < 0f) acc *= 0.1f
                        next[outBase + oc] = acc
                    }
                }
            }
            feat = next
            curW = outW; curH = outH
        }
        // DepthToSpace(2) on [128, 128, 12] -> [256, 256, 3]
        val tfliteOut = IntArray(gtW * gtH)
        for (y in 0 until lrH) {
            for (x in 0 until lrW) {
                val base = (y * lrW + x) * 12
                for (qy in 0..1) for (qx in 0..1) {
                    val ch = (qy * 2 + qx) * 3
                    val r = (feat[base + ch] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val g = (feat[base + ch + 1] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val b = (feat[base + ch + 2] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    tfliteOut[(y * 2 + qy) * gtW + (x * 2 + qx)] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }

        fun psnr(ref: IntArray, test: IntArray): Double {
            var mse = 0.0
            for (i in ref.indices) {
                val dr = ((ref[i] ushr 16) and 0xFF) - ((test[i] ushr 16) and 0xFF)
                val dg = ((ref[i] ushr 8) and 0xFF) - ((test[i] ushr 8) and 0xFF)
                val db = (ref[i] and 0xFF) - (test[i] and 0xFF)
                mse += (dr * dr + dg * dg + db * db) / 3.0
            }
            mse /= ref.size
            return if (mse <= 1e-12) 99.0 else 10.0 * kotlin.math.log10((255.0 * 255.0) / mse)
        }

        val psnrBilinear = psnr(gtPixels, bilinear)
        val psnrLanczos = psnr(gtPixels, lanczos)
        val psnrLegacy = psnr(gtPixels, legacyOut)
        val psnrTflite = psnr(gtPixels, tfliteOut)

        println("PSNR_BENCHMARK Bilinear=%.2f dB | Lanczos3=%.2f dB | LegacyJSON=%.2f dB | RealUpConv7_TFLite=%.2f dB"
            .format(psnrBilinear, psnrLanczos, psnrLegacy, psnrTflite))

        assertTrue(
            "Expected real TFLite UpConv7 ($psnrTflite dB) > Lanczos3 ($psnrLanczos dB) & LegacyJSON ($psnrLegacy dB)",
            psnrTflite > psnrLanczos && psnrTflite > psnrLegacy
        )
    }
}
