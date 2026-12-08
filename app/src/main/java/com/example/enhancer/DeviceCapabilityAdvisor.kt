package com.example.enhancer

import android.app.ActivityManager
import android.content.Context
import com.example.data.model.PerformanceDegradePolicy

data class EnhancementRuntimeProfile(
    val policy: PerformanceDegradePolicy,
    val isLowEndDevice: Boolean,
    val isDegraded: Boolean,
    val degradeReason: String?,
    val maxOutputDim: Int,
    val waifu2xTileSize: Int,
    val waifu2xHiddenLayers: Int,
    val anime4kAllowHq: Boolean,
    val totalRamMb: Long,
    val cpuCores: Int
)

class DeviceCapabilityAdvisor(private val context: Context) {

    fun evaluate(
        policy: PerformanceDegradePolicy,
        glMaxTextureSize: Int = 4096
    ): EnhancementRuntimeProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = runCatching {
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        }.getOrDefault(4096L)

        val isLowRamFlag = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val isLowEndHardware = isLowRamFlag ||
            totalRamMb in 1L..3200L ||
            cpuCores <= 4 ||
            glMaxTextureSize < 2048

        val texCap = glMaxTextureSize.coerceIn(1024, 4096)

        return when (policy) {
            PerformanceDegradePolicy.QUALITY_FIRST -> {
                EnhancementRuntimeProfile(
                    policy = policy,
                    isLowEndDevice = isLowEndHardware,
                    isDegraded = false,
                    degradeReason = null,
                    maxOutputDim = minOf(2880, texCap),
                    waifu2xTileSize = 512,
                    waifu2xHiddenLayers = 4,
                    anime4kAllowHq = true,
                    totalRamMb = totalRamMb,
                    cpuCores = cpuCores
                )
            }
            PerformanceDegradePolicy.LOW_END_SAFE -> {
                EnhancementRuntimeProfile(
                    policy = policy,
                    isLowEndDevice = isLowEndHardware,
                    isDegraded = true,
                    degradeReason = "省电降级模式：限制输出分辨率 ≤1600px 并精简 CNN 深度",
                    maxOutputDim = minOf(1600, texCap),
                    waifu2xTileSize = 256,
                    waifu2xHiddenLayers = 2,
                    anime4kAllowHq = false,
                    totalRamMb = totalRamMb,
                    cpuCores = cpuCores
                )
            }
            PerformanceDegradePolicy.AUTO -> {
                if (isLowEndHardware) {
                    val reason = buildString {
                        append("检测到轻量设备 (")
                        append("${totalRamMb}MB / ${cpuCores}核")
                        append(")，已自动降级分块与通道")
                    }
                    EnhancementRuntimeProfile(
                        policy = policy,
                        isLowEndDevice = true,
                        isDegraded = true,
                        degradeReason = reason,
                        maxOutputDim = minOf(1600, texCap),
                        waifu2xTileSize = 256,
                        waifu2xHiddenLayers = 2,
                        anime4kAllowHq = false,
                        totalRamMb = totalRamMb,
                        cpuCores = cpuCores
                    )
                } else {
                    EnhancementRuntimeProfile(
                        policy = policy,
                        isLowEndDevice = false,
                        isDegraded = false,
                        degradeReason = null,
                        maxOutputDim = minOf(2560, texCap),
                        waifu2xTileSize = 512,
                        waifu2xHiddenLayers = 4,
                        anime4kAllowHq = true,
                        totalRamMb = totalRamMb,
                        cpuCores = cpuCores
                    )
                }
            }
        }
    }
}
