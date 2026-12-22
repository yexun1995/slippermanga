package com.example.util

import android.content.Context
import android.os.Build
import java.io.File
import java.util.zip.ZipFile

object AbiInfoHelper {
    private val KNOWN_ORDER = listOf("arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86")
    private val STANDARD_UNIVERSAL_ABIS = listOf("arm64", "arm32", "x86_64", "x86")

    fun normalizeAbiName(rawAbi: String): String = when (rawAbi.lowercase().trim()) {
        "arm64-v8a", "arm64", "arm64_v8a" -> "arm64"
        "armeabi-v7a", "armeabi", "arm32", "arm" -> "arm32"
        "x86_64", "x64" -> "x86_64"
        "x86" -> "x86"
        else -> rawAbi.trim()
    }

    fun formatAbiSet(rawAbis: Collection<String>): String {
        if (rawAbis.isEmpty()) return ""
        val orderedNormalized = rawAbis
            .map { it.lowercase().trim() }
            .filter { it.isNotEmpty() }
            .sortedBy { abi ->
                val idx = KNOWN_ORDER.indexOf(abi)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
            .map(::normalizeAbiName)
            .distinct()

        if (orderedNormalized.isEmpty()) return ""

        return if (orderedNormalized.containsAll(STANDARD_UNIVERSAL_ABIS)) {
            "universal"
        } else {
            orderedNormalized.joinToString(" / ")
        }
    }

    fun formatBuildAbiFallback(buildAbiTarget: String): String = when (buildAbiTarget.lowercase().trim()) {
        "arm64" -> "arm64"
        "arm32" -> "arm32"
        "arm" -> "arm64 / arm32"
        "x86_64" -> "x86_64"
        "x86" -> "x86"
        "all" -> "universal"
        else -> ""
    }

    fun detectApkAbis(apkPaths: Collection<String>): Set<String> {
        val found = linkedSetOf<String>()
        for (path in apkPaths) {
            val file = File(path)
            if (!file.isFile) continue
            runCatching {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (name.startsWith("lib/") && name.endsWith(".so")) {
                            val parts = name.split('/')
                            if (parts.size >= 3 && parts[1].isNotBlank()) {
                                found.add(parts[1])
                            }
                        }
                    }
                }
            }
        }
        return found
    }

    fun resolveInstalledAbiLabel(context: Context, buildAbiTarget: String): String {
        val appInfo = context.applicationInfo
        val apkPaths = buildList {
            if (!appInfo.sourceDir.isNullOrBlank()) add(appInfo.sourceDir)
            appInfo.splitSourceDirs?.forEach { if (!it.isNullOrBlank()) add(it) }
        }
        val apkLabel = formatAbiSet(detectApkAbis(apkPaths))
        if (apkLabel.isNotEmpty()) return apkLabel

        val nativeLibDirName = appInfo.nativeLibraryDir?.let { File(it).name }?.lowercase()?.trim()
        if (!nativeLibDirName.isNullOrEmpty() && nativeLibDirName != "lib") {
            val normalized = normalizeAbiName(nativeLibDirName)
            if (normalized.isNotEmpty()) return normalized
        }

        val buildFallback = formatBuildAbiFallback(buildAbiTarget)
        if (buildFallback.isNotEmpty()) return buildFallback

        val deviceAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return if (deviceAbi.isNotBlank()) normalizeAbiName(deviceAbi) else "unknown"
    }
}
