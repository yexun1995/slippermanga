package com.example.enhancer

import android.graphics.Bitmap
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.LiteRtException
import com.google.ai.edge.litert.TensorBuffer
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

data class LiteRtExecutionResult(
    val bitmap: Bitmap,
    val acceleratorUsed: String
)

/**
 * Runs user-supplied Waifu2x `.tflite` models via Google AI Edge LiteRT (`CompiledModel`).
 * Strictly executes model create/run/close on a dedicated single-thread dispatcher and
 * degrades cleanly from GPU delegate to CPU XNNPACK on unsupported devices.
 */
class LiteRtWaifu2xRunner {

    private val litertDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "slipper-litert-runner").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private var cachedPath: String? = null
    private var compiledModel: CompiledModel? = null
    private var activeAccelerator: String = "LiteRT CPU"

    suspend fun runTiled(
        modelPath: String,
        source: Bitmap,
        tileSize: Int = 128,
        padSize: Int = 8
    ): LiteRtExecutionResult? = withContext(litertDispatcher) {
        val model = ensureModelLoaded(modelPath) ?: return@withContext null

        val srcW = source.width
        val srcH = source.height
        val outW = srcW * 2
        val outH = srcH * 2

        val srcPixels = IntArray(srcW * srcH)
        source.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)

        // Probe expected input/output buffer sizes using first tile
        val outPixels = IntArray(outW * outH)
        val effTile = tileSize.coerceIn(64, 256)

        val stepX = (effTile - padSize * 2).coerceAtLeast(32)
        val stepY = (effTile - padSize * 2).coerceAtLeast(32)

        var inputBuffers: List<TensorBuffer>? = null
        var outputBuffers: List<TensorBuffer>? = null

        try {
            inputBuffers = model.createInputBuffers()
            outputBuffers = model.createOutputBuffers()
            if (inputBuffers.isEmpty() || outputBuffers.isEmpty()) return@withContext null

            val inBuf = inputBuffers[0]
            val outBuf = outputBuffers[0]

            // Determine tile spatial dimension from buffer float count (H * W * 3)
            val probeIn = inBuf.readFloat()
            val probeOut = outBuf.readFloat()
            val expectedInPixels = probeIn.size / 3
            val modelTileSide = kotlin.math.sqrt(expectedInPixels.toDouble()).toInt().coerceAtLeast(1)
            val isFixedSquare = modelTileSide * modelTileSide * 3 == probeIn.size && probeIn.size >= 3 * 32 * 32
            val inSide = if (isFixedSquare) modelTileSide else effTile
            val outScale = if (probeOut.size == probeIn.size * 4) 2 else 1
            val outSide = inSide * outScale
            val validPad = if (outScale == 2) padSize.coerceAtMost(inSide / 4) else 0
            val tileStep = (inSide - validPad * 2).coerceAtLeast(16)

            val inFloats = FloatArray(inSide * inSide * 3)

            var ty = 0
            while (ty < srcH) {
                var tx = 0
                while (tx < srcW) {
                    val x0 = (tx - validPad).coerceAtLeast(0)
                    val y0 = (ty - validPad).coerceAtLeast(0)

                    for (ly in 0 until inSide) {
                        val sy = (y0 + ly).coerceIn(0, srcH - 1)
                        val rowOff = sy * srcW
                        for (lx in 0 until inSide) {
                            val sx = (x0 + lx).coerceIn(0, srcW - 1)
                            val px = srcPixels[rowOff + sx]
                            val base = (ly * inSide + lx) * 3
                            inFloats[base] = ((px ushr 16) and 0xFF) / 255f
                            inFloats[base + 1] = ((px ushr 8) and 0xFF) / 255f
                            inFloats[base + 2] = (px and 0xFF) / 255f
                        }
                    }

                    if (inFloats.size == probeIn.size) {
                        inBuf.writeFloat(inFloats)
                    } else {
                        val adapted = FloatArray(probeIn.size)
                        inFloats.copyInto(adapted, endIndex = minOf(inFloats.size, adapted.size))
                        inBuf.writeFloat(adapted)
                    }

                    model.run(inputBuffers, outputBuffers)
                    val outFloats = outBuf.readFloat()

                    val copyXStart = (tx - x0) * outScale
                    val copyYStart = (ty - y0) * outScale
                    val copyW = (minOf(tx + tileStep, srcW) - tx) * outScale
                    val copyH = (minOf(ty + tileStep, srcH) - ty) * outScale

                    val dstStartX = tx * 2
                    val dstStartY = ty * 2

                    for (oy in 0 until copyH) {
                        val srcRow = (copyYStart + oy).coerceIn(0, outSide - 1)
                        val dstY = dstStartY + oy
                        if (dstY >= outH) continue
                        for (ox in 0 until copyW) {
                            val srcCol = (copyXStart + ox).coerceIn(0, outSide - 1)
                            val dstX = dstStartX + ox
                            if (dstX >= outW) continue
                            val idx = (srcRow * outSide + srcCol) * 3
                            if (idx + 2 >= outFloats.size) continue
                            val r = (outFloats[idx] * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val g = (outFloats[idx + 1] * 255f + 0.5f).toInt().coerceIn(0, 255)
                            val b = (outFloats[idx + 2] * 255f + 0.5f).toInt().coerceIn(0, 255)
                            outPixels[dstY * outW + dstX] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    }
                    tx += tileStep
                }
                ty += tileStep
            }

            val resultBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            resultBmp.setPixels(outPixels, 0, outW, 0, 0, outW, outH)
            LiteRtExecutionResult(resultBmp, activeAccelerator)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { inputBuffers?.forEach { it.close() } }
            runCatching { outputBuffers?.forEach { it.close() } }
        }
    }

    private fun ensureModelLoaded(modelPath: String): CompiledModel? {
        if (cachedPath == modelPath && compiledModel != null) return compiledModel
        releaseInternal()
        return try {
            val gpuModel = try {
                activeAccelerator = "LiteRT GPU"
                CompiledModel.create(modelPath, CompiledModel.Options(Accelerator.GPU))
            } catch (_: LiteRtException) {
                activeAccelerator = "LiteRT CPU"
                CompiledModel.create(modelPath, CompiledModel.Options(Accelerator.CPU))
            }
            compiledModel = gpuModel
            cachedPath = modelPath
            gpuModel
        } catch (_: Throwable) {
            try {
                activeAccelerator = "LiteRT CPU"
                val cpuModel = CompiledModel.create(modelPath, CompiledModel.Options(Accelerator.CPU))
                compiledModel = cpuModel
                cachedPath = modelPath
                cpuModel
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun releaseInternal() {
        runCatching { compiledModel?.close() }
        compiledModel = null
        cachedPath = null
    }

    suspend fun release() = withContext(litertDispatcher) {
        releaseInternal()
    }
}
