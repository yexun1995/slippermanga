package com.example.enhancer

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import com.example.data.model.Anime4kMode
import com.example.data.model.EnhancementType
import com.example.data.model.PerformanceDegradePolicy
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.Waifu2xPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.system.measureTimeMillis

data class EnhancedPageResult(
    val bitmap: Bitmap,
    val elapsedMs: Long,
    val backendLabel: String,
    val outputWidth: Int,
    val outputHeight: Int,
    val isDegraded: Boolean = false
)

class ImageEnhancerManager(context: Context) {

    private val glDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "slipper-gl-enhancer").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val cpuDispatcher = Dispatchers.Default.limitedParallelism(2)

    private val glEnhancer = GlImageEnhancer()
    private val litertRunner = LiteRtWaifu2xRunner()
    val modelRepository = Waifu2xModelRepository(context.applicationContext)
    private val capabilityAdvisor = DeviceCapabilityAdvisor(context.applicationContext)

    private val memoryCache = object : LruCache<String, EnhancedPageResult>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: EnhancedPageResult): Int {
            return value.bitmap.byteCount
        }
    }

    suspend fun enhance(
        cacheKey: String,
        source: Bitmap,
        type: EnhancementType,
        plainScaleAlgorithm: PlainScaleAlgorithm,
        waifu2xPreset: Waifu2xPreset,
        anime4kMode: Anime4kMode,
        anime4kThinLines: Boolean,
        anime4kDarkenLines: Boolean,
        degradePolicy: PerformanceDegradePolicy,
        customModelPath: String?,
        customModelName: String?
    ): EnhancedPageResult {
        val profile = capabilityAdvisor.evaluate(degradePolicy, glEnhancer.maxTextureSize)

        val fullKey = buildString {
            append(cacheKey).append('_')
            append(type.name).append('_')
            append(degradePolicy.name).append('_')
            when (type) {
                EnhancementType.NONE -> append(plainScaleAlgorithm.name)
                EnhancementType.ANIME4K -> append("${anime4kMode.name}_t${anime4kThinLines}_d$anime4kDarkenLines")
                EnhancementType.WAIFU2X -> append("${waifu2xPreset.name}_c${customModelPath.orEmpty().hashCode()}")
            }
        }

        memoryCache.get(fullKey)?.let { cached ->
            if (!cached.bitmap.isRecycled) return cached
        }

        return when (type) {
            EnhancementType.NONE -> withContext(cpuDispatcher) {
                memoryCache.get(fullKey)?.let { cached ->
                    if (!cached.bitmap.isRecycled) return@withContext cached
                }
                var outBmp: Bitmap = source
                val elapsed = measureTimeMillis {
                    val rawW = (source.width * 2f).toInt()
                    val rawH = (source.height * 2f).toInt()
                    val cap = min(1f, profile.maxOutputDim.toFloat() / max(rawW, rawH).coerceAtLeast(1))
                    val targetW = (rawW * cap).toInt().coerceAtLeast(source.width)
                    val targetH = (rawH * cap).toInt().coerceAtLeast(source.height)
                    outBmp = PlainScaler.scale(source, targetW, targetH, plainScaleAlgorithm)
                }
                val result = EnhancedPageResult(
                    bitmap = outBmp,
                    elapsedMs = elapsed,
                    backendLabel = "普通插值 (${plainScaleAlgorithm.shortLabel})",
                    outputWidth = outBmp.width,
                    outputHeight = outBmp.height,
                    isDegraded = profile.isDegraded
                )
                memoryCache.put(fullKey, result)
                result
            }

            EnhancementType.ANIME4K -> withContext(glDispatcher) {
                memoryCache.get(fullKey)?.let { cached ->
                    if (!cached.bitmap.isRecycled) return@withContext cached
                }
                var outBmp: Bitmap? = null
                var backend = if (profile.isDegraded) "Anime4K GLSL (轻量降级)" else "Anime4K GLSL 着色器"
                val elapsed = measureTimeMillis {
                    outBmp = glEnhancer.enhanceAnime4k(
                        source = source,
                        mode = anime4kMode,
                        thinLines = anime4kThinLines,
                        darkenLines = anime4kDarkenLines,
                        profile = profile
                    )
                    if (outBmp == null) {
                        backend = "Anime4K CPU 兼容管线"
                        outBmp = Anime4kCpuFallback.enhance(
                            source = source,
                            mode = anime4kMode,
                            thinLines = anime4kThinLines,
                            darkenLines = anime4kDarkenLines,
                            maxOutputDim = profile.maxOutputDim,
                            allowHq = profile.anime4kAllowHq
                        )
                    }
                }
                val finalBmp = outBmp ?: source
                val extra = buildList {
                    if (anime4kThinLines) add("细线")
                    if (anime4kDarkenLines) add("加黑")
                }.joinToString("+").let { if (it.isNotEmpty()) "[$it]" else "" }

                val result = EnhancedPageResult(
                    bitmap = finalBmp,
                    elapsedMs = elapsed,
                    backendLabel = "$backend $extra".trim(),
                    outputWidth = finalBmp.width,
                    outputHeight = finalBmp.height,
                    isDegraded = profile.isDegraded
                )
                memoryCache.put(fullKey, result)
                result
            }

            EnhancementType.WAIFU2X -> {
                val model = modelRepository.loadModel(waifu2xPreset, customModelPath, customModelName)
                if (model.isTflite && !model.tfliteFilePath.isNullOrBlank()) {
                    var litertResult: LiteRtExecutionResult? = null
                    val elapsed = measureTimeMillis {
                        litertResult = litertRunner.runTiled(
                            modelPath = model.tfliteFilePath,
                            source = source,
                            tileSize = if (profile.isDegraded) 128 else 192
                        )
                    }
                    if (litertResult != null) {
                        val bmp = litertResult!!.bitmap
                        val result = EnhancedPageResult(
                            bitmap = bmp,
                            elapsedMs = elapsed,
                            backendLabel = "${litertResult!!.acceleratorUsed} [${model.name}]",
                            outputWidth = bmp.width,
                            outputHeight = bmp.height,
                            isDegraded = profile.isDegraded
                        )
                        memoryCache.put(fullKey, result)
                        return result
                    }
                }

                // Fallback or JSON UpConv7 multi-layer CNN execution (GPU RGBA-packed CNN -> CPU Tiled CNN)
                val fallbackPreset = if (waifu2xPreset.assetFileName.endsWith(".tflite", ignoreCase = true) ||
                    waifu2xPreset.assetFileName.endsWith(".lite", ignoreCase = true)
                ) {
                    Waifu2xPreset.MANGA_2X_NOISE1
                } else {
                    waifu2xPreset
                }
                val cnnModel = if (model.isTflite) {
                    modelRepository.loadModel(fallbackPreset, null, null)
                } else {
                    model
                }

                withContext(glDispatcher) {
                    memoryCache.get(fullKey)?.let { cached ->
                        if (!cached.bitmap.isRecycled) return@withContext cached
                    }
                    var outBmp: Bitmap? = null
                    val activeDepth = min(cnnModel.layers.size - 1, profile.waifu2xHiddenLayers) + 1
                    var backend = if (profile.isDegraded) {
                        "GPU UpConv CNN (${activeDepth}层降级)"
                    } else {
                        "GPU UpConv CNN (${activeDepth}层)"
                    }
                    val elapsed = measureTimeMillis {
                        outBmp = glEnhancer.enhanceWaifu2xCnn(source, cnnModel, profile)
                        if (outBmp == null) {
                            backend = if (profile.isDegraded) {
                                "CPU 分块 CNN (${activeDepth}层降级)"
                            } else {
                                "CPU 分块 CNN (${activeDepth}层)"
                            }
                            outBmp = Waifu2xCnnEngine.inferTiled(
                                source = source,
                                model = cnnModel,
                                maxOutputDim = profile.maxOutputDim,
                                tileSize = profile.waifu2xTileSize,
                                maxHiddenLayers = profile.waifu2xHiddenLayers
                            )
                        }
                    }
                    val finalBmp = outBmp ?: source
                    val label = if (cnnModel.isCustom) {
                        "$backend · 自定义(${cnnModel.name})"
                    } else {
                        "$backend · ${waifu2xPreset.label}"
                    }
                    val result = EnhancedPageResult(
                        bitmap = finalBmp,
                        elapsedMs = elapsed,
                        backendLabel = label,
                        outputWidth = finalBmp.width,
                        outputHeight = finalBmp.height,
                        isDegraded = profile.isDegraded
                    )
                    memoryCache.put(fullKey, result)
                    result
                }
            }
        }
    }

    fun evaluateRuntimeProfile(policy: PerformanceDegradePolicy): EnhancementRuntimeProfile {
        return capabilityAdvisor.evaluate(policy, glEnhancer.maxTextureSize)
    }

    fun importCustomModel(uri: Uri, previousPath: String?): Result<Pair<String, String>> {
        clearMemoryCache()
        return modelRepository.importCustomModel(uri, previousPath)
    }

    fun clearCustomModel(currentPath: String?) {
        clearMemoryCache()
        modelRepository.clearCustomModel(currentPath)
    }

    fun clearMemoryCache() {
        memoryCache.evictAll()
    }
}
