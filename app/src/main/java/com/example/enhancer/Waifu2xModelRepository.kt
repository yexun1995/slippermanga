package com.example.enhancer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.Waifu2xPreset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class ConvLayerWeights(
    val inPlanes: Int,
    val outPlanes: Int,
    val kW: Int,
    val kH: Int,
    // Row-major flattened [out][in][kH][kW]
    val weights: FloatArray,
    val bias: FloatArray
)

data class Waifu2xCnnModel(
    val name: String,
    val layers: List<ConvLayerWeights>,
    val isCustom: Boolean,
    val isTflite: Boolean = false,
    val tfliteFilePath: String? = null
)

class Waifu2xModelRepository(private val context: Context) {

    private val modelCache = ConcurrentHashMap<String, Waifu2xCnnModel>()

    private val customModelDir: File by lazy {
        File(context.filesDir, "custom_models").apply { mkdirs() }
    }

    fun loadModel(
        preset: Waifu2xPreset,
        customModelPath: String?,
        customModelName: String?
    ): Waifu2xCnnModel {
        if (!customModelPath.isNullOrBlank()) {
            val file = File(customModelPath)
            if (file.exists() && file.length() > 64L) {
                val lower = file.name.lowercase()
                if (lower.endsWith(".tflite") || lower.endsWith(".lite")) {
                    return Waifu2xCnnModel(
                        name = customModelName ?: file.name,
                        layers = emptyList(),
                        isCustom = true,
                        isTflite = true,
                        tfliteFilePath = file.absolutePath
                    )
                }
                if (lower.endsWith(".json")) {
                    val key = "custom:${file.absolutePath}:${file.lastModified()}"
                    modelCache[key]?.let { return it }
                    val parsed = runCatching {
                        parseUpConvJson(
                            name = customModelName ?: file.name,
                            jsonText = file.readText(),
                            isCustom = true
                        )
                    }.getOrNull()
                    if (parsed != null) {
                        modelCache[key] = parsed
                        return parsed
                    }
                }
            }
        }

        val assetKey = "asset:${preset.assetFileName}"
        modelCache[assetKey]?.let { return it }

        if (preset.assetFileName.endsWith(".tflite", ignoreCase = true) ||
            preset.assetFileName.endsWith(".lite", ignoreCase = true)
        ) {
            val builtinTflite = loadBuiltinTfliteModel(preset)
            if (builtinTflite != null) {
                modelCache[assetKey] = builtinTflite
                return builtinTflite
            }
            return loadBuiltinJsonModel(Waifu2xPreset.MANGA_2X_NOISE1)
        }

        val model = loadBuiltinJsonModel(preset)
        modelCache[assetKey] = model
        return model
    }

    fun loadBuiltinTfliteModel(preset: Waifu2xPreset): Waifu2xCnnModel? {
        return runCatching {
            val destFile = File(customModelDir, "builtin_${preset.assetFileName}")
            if (!destFile.exists() || destFile.length() <= 64L) {
                val tmpFile = File(customModelDir, "builtin_${preset.assetFileName}.tmp")
                context.assets.open("models/${preset.assetFileName}").use { input ->
                    tmpFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (tmpFile.length() <= 64L) {
                    tmpFile.delete()
                    return null
                }
                if (destFile.exists()) destFile.delete()
                if (!tmpFile.renameTo(destFile)) {
                    tmpFile.copyTo(destFile, overwrite = true)
                    tmpFile.delete()
                }
            }
            Waifu2xCnnModel(
                name = preset.label,
                layers = emptyList(),
                isCustom = false,
                isTflite = true,
                tfliteFilePath = destFile.absolutePath
            )
        }.getOrNull()
    }

    private fun loadBuiltinJsonModel(preset: Waifu2xPreset): Waifu2xCnnModel {
        val assetKey = "asset:${preset.assetFileName}"
        modelCache[assetKey]?.let { return it }
        val jsonText = context.assets.open("models/${preset.assetFileName}").bufferedReader().use { it.readText() }
        val model = parseUpConvJson(
            name = preset.label,
            jsonText = jsonText,
            isCustom = false
        )
        modelCache[assetKey] = model
        return model
    }

    fun importCustomModel(uri: Uri, previousPath: String?): Result<Pair<String, String>> = runCatching {
        val displayName = resolveDisplayName(uri) ?: "custom_waifu2x.json"
        val lower = displayName.lowercase()
        val isTflite = lower.endsWith(".tflite") || lower.endsWith(".lite")
        val isJson = lower.endsWith(".json")
        require(isTflite || isJson) {
            "仅支持导入 .tflite (LiteRT) 或 .json (Waifu2x UpConv7/VGG7 权重) 模型文件"
        }

        val ext = if (isTflite) "tflite" else "json"
        val destFile = File(customModelDir, "user_waifu2x_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("无法读取所选模型文件")

        if (destFile.length() < 64L) {
            destFile.delete()
            error("模型文件为空或已损坏")
        }

        if (isJson) {
            val check = runCatching { parseUpConvJson(displayName, destFile.readText(), isCustom = true) }
            if (check.isFailure) {
                destFile.delete()
                throw IllegalArgumentException("JSON 权重格式不符合 Waifu2x 标准架构：${check.exceptionOrNull()?.message}")
            }
        } else {
            // Basic FlatBuffer TFLite validation (identifier 'TFL3' usually appears at bytes 4..7)
            val header = ByteArray(16)
            destFile.inputStream().use { it.read(header) }
            val hasTflMagic = header.size >= 8 &&
                header[4] == 'T'.code.toByte() &&
                header[5] == 'F'.code.toByte() &&
                header[6] == 'L'.code.toByte()
            if (!hasTflMagic && destFile.length() < 1024L) {
                destFile.delete()
                throw IllegalArgumentException("无效的 TFLite/LiteRT 模型文件")
            }
        }

        if (!previousPath.isNullOrBlank() && previousPath != destFile.absolutePath) {
            runCatching { File(previousPath).delete() }
        }
        destFile.absolutePath to displayName
    }

    fun clearCustomModel(currentPath: String?) {
        if (!currentPath.isNullOrBlank()) {
            runCatching { File(currentPath).delete() }
        }
        customModelDir.listFiles()
            ?.filter { !it.name.startsWith("builtin_") }
            ?.forEach { runCatching { it.delete() } }
        modelCache.keys.filter { it.startsWith("custom:") }.forEach { modelCache.remove(it) }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        fun parseUpConvJson(
            name: String,
            jsonText: String,
            isCustom: Boolean
        ): Waifu2xCnnModel {
            val arr = Json.parseToJsonElement(jsonText).jsonArray
            require(arr.size >= 2) { "模型卷积层数不足 (${arr.size})" }
            val layers = ArrayList<ConvLayerWeights>(arr.size)
            for (i in arr.indices) {
                val obj = arr[i].jsonObject
                val inP = obj["nInputPlane"]!!.jsonPrimitive.int
                val outP = obj["nOutputPlane"]!!.jsonPrimitive.int
                val kW = obj["kW"]?.jsonPrimitive?.int ?: 3
                val kH = obj["kH"]?.jsonPrimitive?.int ?: 3
                val wArr = obj["weight"]!!.jsonArray
                val bArr = obj["bias"]!!.jsonArray
                require(wArr.size == outP && bArr.size == outP) {
                    "第 $i 层卷积通道数与权重维度不匹配"
                }

                val weights = FloatArray(outP * inP * kH * kW)
                var idx = 0
                for (o in 0 until outP) {
                    val inArr = wArr[o].jsonArray
                    for (inp in 0 until inP) {
                        val khArr = inArr[inp].jsonArray
                        for (ky in 0 until kH) {
                            val kwArr = khArr[ky].jsonArray
                            for (kx in 0 until kW) {
                                weights[idx++] = kwArr[kx].jsonPrimitive.double.toFloat()
                            }
                        }
                    }
                }
                val bias = FloatArray(outP) { o -> bArr[o].jsonPrimitive.double.toFloat() }
                layers.add(ConvLayerWeights(inP, outP, kW, kH, weights, bias))
            }
            return Waifu2xCnnModel(
                name = name,
                layers = layers,
                isCustom = isCustom,
                isTflite = false,
                tfliteFilePath = null
            )
        }
    }
}
