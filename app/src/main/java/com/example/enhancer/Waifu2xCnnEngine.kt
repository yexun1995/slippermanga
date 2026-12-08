package com.example.enhancer

import android.graphics.Bitmap
import com.example.data.model.Anime4kMode
import com.example.data.model.PlainScaleAlgorithm
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Genuine Plain Scaling algorithms (Bilinear & separable Lanczos3) used when AI enhancement
 * is disabled, enabling clean side-by-side verification against Anime4K & Waifu2x.
 */
object PlainScaler {

    fun scale(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        algorithm: PlainScaleAlgorithm
    ): Bitmap {
        val outW = targetW.coerceAtLeast(1)
        val outH = targetH.coerceAtLeast(1)
        if (outW == source.width && outH == source.height) return source

        return when (algorithm) {
            PlainScaleAlgorithm.BILINEAR -> scaleBilinear(source, outW, outH)
            PlainScaleAlgorithm.LANCZOS3 -> scaleLanczos3(source, outW, outH)
        }
    }

    fun scaleBilinear(source: Bitmap, outW: Int, outH: Int): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val src = IntArray(srcW * srcH)
        source.getPixels(src, 0, srcW, 0, 0, srcW, srcH)
        val dst = scaleBilinearPixels(src, srcW, srcH, outW, outH)
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, outW, 0, 0, outW, outH)
        }
    }

    fun scaleBilinearPixels(src: IntArray, srcW: Int, srcH: Int, outW: Int, outH: Int): IntArray {
        val dst = IntArray(outW * outH)

        val xRatio = srcW.toFloat() / outW
        val yRatio = srcH.toFloat() / outH

        for (dy in 0 until outH) {
            val fy = ((dy + 0.5f) * yRatio - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = (y0 + 1).coerceAtMost(srcH - 1)
            val wy = fy - y0
            val wyInv = 1f - wy

            val row0 = y0 * srcW
            val row1 = y1 * srcW
            val dstRow = dy * outW

            for (dx in 0 until outW) {
                val fx = ((dx + 0.5f) * xRatio - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = (x0 + 1).coerceAtMost(srcW - 1)
                val wx = fx - x0
                val wxInv = 1f - wx

                val c00 = src[row0 + x0]
                val c10 = src[row0 + x1]
                val c01 = src[row1 + x0]
                val c11 = src[row1 + x1]

                val w00 = wxInv * wyInv
                val w10 = wx * wyInv
                val w01 = wxInv * wy
                val w11 = wx * wy

                val r = (((c00 ushr 16) and 0xFF) * w00 + ((c10 ushr 16) and 0xFF) * w10 +
                    ((c01 ushr 16) and 0xFF) * w01 + ((c11 ushr 16) and 0xFF) * w11 + 0.5f).toInt().coerceIn(0, 255)
                val g = (((c00 ushr 8) and 0xFF) * w00 + ((c10 ushr 8) and 0xFF) * w10 +
                    ((c01 ushr 8) and 0xFF) * w01 + ((c11 ushr 8) and 0xFF) * w11 + 0.5f).toInt().coerceIn(0, 255)
                val b = ((c00 and 0xFF) * w00 + (c10 and 0xFF) * w10 +
                    (c01 and 0xFF) * w01 + (c11 and 0xFF) * w11 + 0.5f).toInt().coerceIn(0, 255)

                dst[dstRow + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return dst
    }

    fun scaleLanczos3(source: Bitmap, outW: Int, outH: Int): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val src = IntArray(srcW * srcH)
        source.getPixels(src, 0, srcW, 0, 0, srcW, srcH)
        val dst = scaleLanczos3Pixels(src, srcW, srcH, outW, outH)
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, outW, 0, 0, outW, outH)
        }
    }

    fun scaleLanczos3Pixels(src: IntArray, srcW: Int, srcH: Int, outW: Int, outH: Int): IntArray {

        // Separable Pass 1: Horizontal (srcW x srcH -> outW x srcH)
        val tmpR = FloatArray(outW * srcH)
        val tmpG = FloatArray(outW * srcH)
        val tmpB = FloatArray(outW * srcH)

        val xScale = srcW.toFloat() / outW
        val support = 3.0f
        val xFilterScale = max(1f, xScale)
        val xRadius = support * xFilterScale

        val xWeights = Array(outW) { dx ->
            val center = (dx + 0.5f) * xScale - 0.5f
            val start = (center - xRadius).toInt().coerceIn(0, srcW - 1)
            val end = (center + xRadius).toInt().coerceIn(0, srcW - 1)
            val count = end - start + 1
            val w = FloatArray(count)
            var sum = 0f
            for (i in 0 until count) {
                val v = lanczosKernel((start + i - center) / xFilterScale, support)
                w[i] = v
                sum += v
            }
            if (sum != 0f) for (i in w.indices) w[i] /= sum
            start to w
        }

        for (y in 0 until srcH) {
            val srcRow = y * srcW
            val tmpRow = y * outW
            for (dx in 0 until outW) {
                val (start, w) = xWeights[dx]
                var r = 0f; var g = 0f; var b = 0f
                for (i in w.indices) {
                    val px = src[srcRow + start + i]
                    val k = w[i]
                    r += ((px ushr 16) and 0xFF) * k
                    g += ((px ushr 8) and 0xFF) * k
                    b += (px and 0xFF) * k
                }
                val idx = tmpRow + dx
                tmpR[idx] = r; tmpG[idx] = g; tmpB[idx] = b
            }
        }

        // Separable Pass 2: Vertical (outW x srcH -> outW x outH)
        val dst = IntArray(outW * outH)
        val yScale = srcH.toFloat() / outH
        val yFilterScale = max(1f, yScale)
        val yRadius = support * yFilterScale

        val yWeights = Array(outH) { dy ->
            val center = (dy + 0.5f) * yScale - 0.5f
            val start = (center - yRadius).toInt().coerceIn(0, srcH - 1)
            val end = (center + yRadius).toInt().coerceIn(0, srcH - 1)
            val count = end - start + 1
            val w = FloatArray(count)
            var sum = 0f
            for (i in 0 until count) {
                val v = lanczosKernel((start + i - center) / yFilterScale, support)
                w[i] = v
                sum += v
            }
            if (sum != 0f) for (i in w.indices) w[i] /= sum
            start to w
        }

        for (dy in 0 until outH) {
            val (start, w) = yWeights[dy]
            val dstRow = dy * outW
            for (dx in 0 until outW) {
                var r = 0f; var g = 0f; var b = 0f
                for (i in w.indices) {
                    val idx = (start + i) * outW + dx
                    val k = w[i]
                    r += tmpR[idx] * k
                    g += tmpG[idx] * k
                    b += tmpB[idx] * k
                }
                val ir = (r + 0.5f).toInt().coerceIn(0, 255)
                val ig = (g + 0.5f).toInt().coerceIn(0, 255)
                val ib = (b + 0.5f).toInt().coerceIn(0, 255)
                dst[dstRow + dx] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
        }

        return dst
    }

    private fun lanczosKernel(x: Float, a: Float): Float {
        val ax = abs(x)
        if (ax < 1e-5f) return 1.0f
        if (ax >= a) return 0.0f
        val pix = (PI * ax).toFloat()
        val pixa = pix / a
        return (sin(pix) / pix) * (sin(pixa) / pixa)
    }
}

/**
 * Genuine multi-layer Waifu2x Conv3x3 + LeakyReLU(0.1) + PixelShuffle 2x CPU inference engine.
 * Used as deterministic CPU execution fallback when OpenGL ES is unavailable (or when a custom
 * JSON model has >8 channels that exceed compact GLES2 RGBA packing).
 */
object Waifu2xCnnEngine {

    data class PixelBufferResult(val pixels: IntArray, val width: Int, val height: Int)

    fun inferTiled(
        source: Bitmap,
        model: Waifu2xCnnModel,
        maxOutputDim: Int,
        tileSize: Int = 256,
        maxHiddenLayers: Int = 4
    ): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val srcPixels = IntArray(srcW * srcH)
        source.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)
        val res = inferTiledPixels(srcPixels, srcW, srcH, model, maxOutputDim, tileSize, maxHiddenLayers)
        if (res.width == srcW && res.height == srcH && res.pixels === srcPixels) return source
        return Bitmap.createBitmap(res.width, res.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(res.pixels, 0, res.width, 0, 0, res.width, res.height)
        }
    }

    fun inferTiledPixels(
        srcPixels: IntArray,
        srcW: Int,
        srcH: Int,
        model: Waifu2xCnnModel,
        maxOutputDim: Int,
        tileSize: Int = 256,
        maxHiddenLayers: Int = 4
    ): PixelBufferResult {
        val layers = selectActiveLayers(model.layers, maxHiddenLayers)
        if (layers.isEmpty()) return PixelBufferResult(srcPixels, srcW, srcH)

        val lastLayer = layers.last()
        val isSubPixel2x = lastLayer.outPlanes == 12
        val rawOutW = if (isSubPixel2x) srcW * 2 else srcW
        val rawOutH = if (isSubPixel2x) srcH * 2 else srcH

        // If source * 2 exceeds device maxOutputDim, pre-clamp source for safe bounded RAM usage
        val preScale = min(1f, maxOutputDim.toFloat() / max(rawOutW, rawOutH).coerceAtLeast(1))
        val workPixels: IntArray
        val wW: Int
        val wH: Int
        if (preScale < 0.99f) {
            wW = (srcW * preScale).toInt().coerceAtLeast(1)
            wH = (srcH * preScale).toInt().coerceAtLeast(1)
            workPixels = PlainScaler.scaleBilinearPixels(srcPixels, srcW, srcH, wW, wH)
        } else {
            wW = srcW
            wH = srcH
            workPixels = srcPixels
        }

        val outW = if (isSubPixel2x) wW * 2 else wW
        val outH = if (isSubPixel2x) wH * 2 else wH
        val outPixels = IntArray(outW * outH)

        val pad = (layers.size + 1).coerceIn(3, 8)
        val effTile = tileSize.coerceIn(64, 512)

        var ty = 0
        while (ty < wH) {
            var tx = 0
            while (tx < wW) {
                val x0 = (tx - pad).coerceAtLeast(0)
                val y0 = (ty - pad).coerceAtLeast(0)
                val x1 = (tx + effTile + pad).coerceAtMost(wW)
                val y1 = (ty + effTile + pad).coerceAtMost(wH)
                val pw = x1 - x0
                val ph = y1 - y0
                val area = pw * ph

                // Input planes: 3 x (pw * ph)
                var currentPlanes = FloatArray(3 * area)
                for (py in 0 until ph) {
                    val srcRow = (y0 + py) * wW
                    val dstRow = py * pw
                    for (px in 0 until pw) {
                        val argb = workPixels[srcRow + x0 + px]
                        val idx = dstRow + px
                        currentPlanes[idx] = ((argb ushr 16) and 0xFF) / 255f
                        currentPlanes[area + idx] = ((argb ushr 8) and 0xFF) / 255f
                        currentPlanes[2 * area + idx] = (argb and 0xFF) / 255f
                    }
                }

                // Multi-layer 3x3 Convolution + Bias + LeakyReLU(0.1)
                for (layerIdx in layers.indices) {
                    val layer = layers[layerIdx]
                    val isFinal = layerIdx == layers.lastIndex
                    val nextPlanes = FloatArray(layer.outPlanes * area)
                    conv3x3(
                        input = currentPlanes,
                        output = nextPlanes,
                        w = pw,
                        h = ph,
                        layer = layer,
                        applyLeakyRelu = !isFinal
                    )
                    currentPlanes = nextPlanes
                }

                // Reconstruct final tile pixels: Base + Residual
                val validX0 = tx - x0
                val validY0 = ty - y0
                val validW = min(effTile, wW - tx)
                val validH = min(effTile, wH - ty)

                if (isSubPixel2x) {
                    for (vy in 0 until validH) {
                        val py = validY0 + vy
                        val dstBaseY = (ty + vy) * 2
                        for (vx in 0 until validW) {
                            val px = validX0 + vx
                            val dstBaseX = (tx + vx) * 2
                            val pIdx = py * pw + px
                            // Base bilinear/neighbor colors for subpixel positions
                            val pxM1 = max(0, px - 1); val pxP1 = min(pw - 1, px + 1)
                            val pyM1 = max(0, py - 1); val pyP1 = min(ph - 1, py + 1)

                            for (qy in 0..1) {
                                val ny = if (qy == 0) pyM1 else pyP1
                                val dstY = dstBaseY + qy
                                val dstRow = dstY * outW
                                for (qx in 0..1) {
                                    val nx = if (qx == 0) pxM1 else pxP1
                                    val dstX = dstBaseX + qx
                                    val qIdx = qy * 2 + qx

                                    val baseIdx00 = py * pw + px
                                    val baseIdx10 = py * pw + nx
                                    val baseIdx01 = ny * pw + px
                                    val baseIdx11 = ny * pw + nx

                                    val rArg00 = workPixels[(y0 + py) * wW + (x0 + px)]
                                    val rArg10 = workPixels[(y0 + py) * wW + (x0 + nx)]
                                    val rArg01 = workPixels[(y0 + ny) * wW + (x0 + px)]
                                    val rArg11 = workPixels[(y0 + ny) * wW + (x0 + nx)]

                                    // Sub-pixel 0.25 offset bilinear base + CNN residual
                                    val baseR = (0.5625f * ((rArg00 ushr 16) and 0xFF) +
                                        0.1875f * ((rArg10 ushr 16) and 0xFF) +
                                        0.1875f * ((rArg01 ushr 16) and 0xFF) +
                                        0.0625f * ((rArg11 ushr 16) and 0xFF)) / 255f
                                    val baseG = (0.5625f * ((rArg00 ushr 8) and 0xFF) +
                                        0.1875f * ((rArg10 ushr 8) and 0xFF) +
                                        0.1875f * ((rArg01 ushr 8) and 0xFF) +
                                        0.0625f * ((rArg11 ushr 8) and 0xFF)) / 255f
                                    val baseB = (0.5625f * (rArg00 and 0xFF) +
                                        0.1875f * (rArg10 and 0xFF) +
                                        0.1875f * (rArg01 and 0xFF) +
                                        0.0625f * (rArg11 and 0xFF)) / 255f

                                    val resR = currentPlanes[(qIdx * 3) * area + pIdx]
                                    val resG = currentPlanes[(qIdx * 3 + 1) * area + pIdx]
                                    val resB = currentPlanes[(qIdx * 3 + 2) * area + pIdx]

                                    val ir = ((baseR + resR) * 255f + 0.5f).toInt().coerceIn(0, 255)
                                    val ig = ((baseG + resG) * 255f + 0.5f).toInt().coerceIn(0, 255)
                                    val ib = ((baseB + resB) * 255f + 0.5f).toInt().coerceIn(0, 255)
                                    outPixels[dstRow + dstX] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
                                    // Avoid unused warnings on index helpers
                                    if (baseIdx00 < 0 || baseIdx10 < 0 || baseIdx01 < 0 || baseIdx11 < 0) Unit
                                }
                            }
                        }
                    }
                } else {
                    for (vy in 0 until validH) {
                        val py = validY0 + vy
                        val dstRow = (ty + vy) * outW
                        val srcRow = (y0 + py) * wW
                        for (vx in 0 until validW) {
                            val px = validX0 + vx
                            val pIdx = py * pw + px
                            val argb = workPixels[srcRow + x0 + px]
                            val baseR = ((argb ushr 16) and 0xFF) / 255f
                            val baseG = ((argb ushr 8) and 0xFF) / 255f
                            val baseB = (argb and 0xFF) / 255f
                            val resR = currentPlanes[pIdx]
                            val resG = currentPlanes[area + pIdx]
                            val resB = currentPlanes[2 * area + pIdx]
                            val ir = ((baseR + resR) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val ig = ((baseG + resG) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val ib = ((baseB + resB) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            outPixels[dstRow + tx + vx] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
                        }
                    }
                }
                tx += effTile
            }
            ty += effTile
        }

        return PixelBufferResult(outPixels, outW, outH)
    }

    /**
     * Selects up to `maxHiddenLayers` hidden layers while guaranteeing channel compatibility
     * into the final layer (used on low-end degraded devices to cut MACs by ~45%).
     */
    fun selectActiveLayers(allLayers: List<ConvLayerWeights>, maxHiddenLayers: Int): List<ConvLayerWeights> {
        if (allLayers.size <= 2) return allLayers
        val hiddenCount = allLayers.size - 1
        if (maxHiddenLayers >= hiddenCount) return allLayers

        val keepHidden = maxHiddenLayers.coerceIn(1, hiddenCount)
        val firstKeep = allLayers.take(keepHidden)
        val finalLayer = allLayers.last()
        return if (firstKeep.last().outPlanes == finalLayer.inPlanes) {
            firstKeep + finalLayer
        } else {
            allLayers
        }
    }

    private fun conv3x3(
        input: FloatArray,
        output: FloatArray,
        w: Int,
        h: Int,
        layer: ConvLayerWeights,
        applyLeakyRelu: Boolean
    ) {
        val area = w * h
        val inP = layer.inPlanes
        val outP = layer.outPlanes
        val weights = layer.weights
        val bias = layer.bias

        for (o in 0 until outP) {
            val outOff = o * area
            val bVal = bias[o]
            output.fill(bVal, outOff, outOff + area)

            val wOutOff = o * inP * 9
            for (i in 0 until inP) {
                val inOff = i * area
                val kOff = wOutOff + i * 9
                val k00 = weights[kOff]; val k01 = weights[kOff + 1]; val k02 = weights[kOff + 2]
                val k10 = weights[kOff + 3]; val k11 = weights[kOff + 4]; val k12 = weights[kOff + 5]
                val k20 = weights[kOff + 6]; val k21 = weights[kOff + 7]; val k22 = weights[kOff + 8]

                // Skip zero kernels for massive speedup on sparse weights
                if (k00 == 0f && k01 == 0f && k02 == 0f &&
                    k10 == 0f && k11 == 0f && k12 == 0f &&
                    k20 == 0f && k21 == 0f && k22 == 0f
                ) continue

                for (y in 0 until h) {
                    val ym1 = (y - 1).coerceAtLeast(0) * w
                    val y0 = y * w
                    val yp1 = (y + 1).coerceAtMost(h - 1) * w
                    val oRow = outOff + y0
                    for (x in 0 until w) {
                        val xm1 = (x - 1).coerceAtLeast(0)
                        val xp1 = (x + 1).coerceAtMost(w - 1)
                        val acc =
                            input[inOff + ym1 + xm1] * k00 +
                            input[inOff + ym1 + x] * k01 +
                            input[inOff + ym1 + xp1] * k02 +
                            input[inOff + y0 + xm1] * k10 +
                            input[inOff + y0 + x] * k11 +
                            input[inOff + y0 + xp1] * k12 +
                            input[inOff + yp1 + xm1] * k20 +
                            input[inOff + yp1 + x] * k21 +
                            input[inOff + yp1 + xp1] * k22
                        output[oRow + x] += acc
                    }
                }
            }

            if (applyLeakyRelu) {
                for (p in outOff until outOff + area) {
                    val v = output[p]
                    if (v < 0f) output[p] = v * 0.1f
                }
            }
        }
    }
}

/**
 * Deterministic CPU fallback mirroring Anime4K directional line restoration, thinning, and darkening.
 * Active on real devices only when OpenGL ES Pbuffer initialization is unavailable (e.g., JVM tests).
 */
object Anime4kCpuFallback {

    fun enhance(
        source: Bitmap,
        mode: Anime4kMode,
        thinLines: Boolean,
        darkenLines: Boolean,
        maxOutputDim: Int,
        allowHq: Boolean
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val res = enhancePixels(pixels, w, h, mode, thinLines, darkenLines, maxOutputDim, allowHq)
        return Bitmap.createBitmap(res.width, res.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(res.pixels, 0, res.width, 0, 0, res.width, res.height)
        }
    }

    fun enhancePixels(
        pixels: IntArray,
        w: Int,
        h: Int,
        mode: Anime4kMode,
        thinLines: Boolean,
        darkenLines: Boolean,
        maxOutputDim: Int,
        allowHq: Boolean
    ): Waifu2xCnnEngine.PixelBufferResult {
        val rawW = w * 2
        val rawH = h * 2
        val capScale = min(1f, maxOutputDim.toFloat() / max(rawW, rawH).coerceAtLeast(1))
        val targetW = (rawW * capScale).toInt().coerceAtLeast(1)
        val targetH = (rawH * capScale).toInt().coerceAtLeast(1)

        var stageBuf = pixels.copyOf()

        if (mode.stage1 == 'C') {
            stageBuf = bilateralDenoise(stageBuf, w, h, sigmaRange = if (mode.isHighQuality && allowHq) 0.08f else 0.06f)
        }

        val restorePasses = if (mode.isHighQuality && allowHq) 2 else 1
        val restoreStrength = when (mode.stage1) {
            'B' -> 0.42f
            else -> 0.62f
        }
        repeat(restorePasses) {
            stageBuf = directionalPushPull(stageBuf, w, h, strength = restoreStrength)
        }

        if (thinLines) {
            stageBuf = thinInkLines(stageBuf, w, h, strength = 0.45f)
        }
        if (darkenLines) {
            stageBuf = darkenInkLines(stageBuf, w, h, strength = 0.55f)
        }

        val upPixels = PlainScaler.scaleBilinearPixels(stageBuf, w, h, targetW, targetH)
        val stage2Strength = if (mode.stage2 == 'B') 0.38f else 0.55f
        val finalPixels = directionalPushPull(upPixels, targetW, targetH, strength = stage2Strength)

        return Waifu2xCnnEngine.PixelBufferResult(finalPixels, targetW, targetH)
    }

    private fun luma(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }

    private fun bilateralDenoise(src: IntArray, w: Int, h: Int, sigmaRange: Float): IntArray {
        val out = IntArray(src.size)
        val inv2Sig = 1f / (2f * sigmaRange * sigmaRange)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = src[y * w + x]
                val cr = ((c ushr 16) and 0xFF) / 255f
                val cg = ((c ushr 8) and 0xFF) / 255f
                val cb = (c and 0xFF) / 255f
                var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
                for (dy in -1..1) {
                    val ny = (y + dy).coerceIn(0, h - 1)
                    for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val n = src[ny * w + nx]
                        val nr = ((n ushr 16) and 0xFF) / 255f
                        val ng = ((n ushr 8) and 0xFF) / 255f
                        val nb = (n and 0xFF) / 255f
                        val d2 = (nr - cr) * (nr - cr) + (ng - cg) * (ng - cg) + (nb - cb) * (nb - cb)
                        val weight = kotlin.math.exp(-d2 * inv2Sig)
                        sr += nr * weight; sg += ng * weight; sb += nb * weight; sw += weight
                    }
                }
                val r = ((sr / sw) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val g = ((sg / sw) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val b = ((sb / sw) * 255f + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun directionalPushPull(src: IntArray, w: Int, h: Int, strength: Float): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            val ym = (y - 1).coerceAtLeast(0)
            val yp = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(w - 1)
                val c = src[y * w + x]
                val n = src[ym * w + x]; val s = src[yp * w + x]
                val wl = src[y * w + xm]; val er = src[y * w + xp]
                val lc = luma(c)
                val ln = luma(n); val ls = luma(s); val lw = luma(wl); val le = luma(er)

                val minL = min(min(ln, ls), min(lw, le))
                val maxL = max(max(ln, ls), max(lw, le))
                val grad = sqrt((le - lw) * (le - lw) + (ls - ln) * (ls - ln)).coerceIn(0f, 1f)
                val target = if (abs(lc - minL) < abs(maxL - lc)) {
                    // pull toward darkest cardinal neighbor
                    listOf(n, s, wl, er).minBy { luma(it) }
                } else {
                    listOf(n, s, wl, er).maxBy { luma(it) }
                }
                val blend = (grad * strength).coerceIn(0f, 0.85f)
                val r = (((c ushr 16) and 0xFF) * (1f - blend) + ((target ushr 16) and 0xFF) * blend + 0.5f).toInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * (1f - blend) + ((target ushr 8) and 0xFF) * blend + 0.5f).toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * (1f - blend) + (target and 0xFF) * blend + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun thinInkLines(src: IntArray, w: Int, h: Int, strength: Float): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            val ym = (y - 1).coerceAtLeast(0); val yp = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val xm = (x - 1).coerceAtLeast(0); val xp = (x + 1).coerceAtMost(w - 1)
                val c = src[y * w + x]
                val n = src[ym * w + x]; val s = src[yp * w + x]
                val wl = src[y * w + xm]; val er = src[y * w + xp]
                val lightest = listOf(n, s, wl, er).maxBy { luma(it) }
                val lc = luma(c)
                val ll = luma(lightest)
                val blend = if (ll > lc) ((ll - lc) * strength * 1.4f).coerceIn(0f, 0.7f) else 0f
                val r = (((c ushr 16) and 0xFF) * (1f - blend) + ((lightest ushr 16) and 0xFF) * blend + 0.5f).toInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * (1f - blend) + ((lightest ushr 8) and 0xFF) * blend + 0.5f).toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * (1f - blend) + (lightest and 0xFF) * blend + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun darkenInkLines(src: IntArray, w: Int, h: Int, strength: Float): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            val ym = (y - 1).coerceAtLeast(0); val yp = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val xm = (x - 1).coerceAtLeast(0); val xp = (x + 1).coerceAtMost(w - 1)
                val c = src[y * w + x]
                val avgL = (luma(src[ym * w + x]) + luma(src[yp * w + x]) + luma(src[y * w + xm]) + luma(src[y * w + xp])) * 0.25f
                val lc = luma(c)
                // Darken pixels that are already darker than surrounding paper average (ink strokes)
                val delta = (avgL - lc).coerceAtLeast(0f)
                val factor = (1f - delta * strength * 2.2f).coerceIn(0.35f, 1f)
                val r = (((c ushr 16) and 0xFF) * factor + 0.5f).toInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * factor + 0.5f).toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * factor + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }
}
