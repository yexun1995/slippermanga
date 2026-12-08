package com.example.data.cache

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CacheStats(
    val coversBytes: Long = 0L,
    val pagesBytes: Long = 0L,
    val archivesBytes: Long = 0L,
    val enhancedBytes: Long = 0L,
    val runtimeBytes: Long = 0L
) {
    val totalBytes: Long
        get() = coversBytes + pagesBytes + archivesBytes + enhancedBytes + runtimeBytes
}

class CacheManager(private val context: Context) {

    val coversDir: File by lazy { File(context.cacheDir, "manga_covers").apply { mkdirs() } }
    val pagesDir: File by lazy { File(context.cacheDir, "manga_pages").apply { mkdirs() } }
    val archivesDir: File by lazy { File(context.cacheDir, "manga_archives").apply { mkdirs() } }
    val enhancedDir: File by lazy { File(context.cacheDir, "manga_enhanced").apply { mkdirs() } }
    val runtimeDir: File by lazy { File(context.cacheDir, "dir_runtime").apply { mkdirs() } }

    val coverMetadataIndex: CoverMetadataIndex by lazy { CoverMetadataIndex(coversDir) }
    val directoryRuntimeCache: DirectoryRuntimeCache by lazy { DirectoryRuntimeCache(runtimeDir) }
    val opdsHintsCache: OpdsBookHintsCache by lazy { OpdsBookHintsCache(runtimeDir) }

    fun getMangaPageCacheDir(mangaId: String): File {
        return File(pagesDir, sanitize(mangaId)).apply { mkdirs() }
    }

    fun getCachedPageFile(mangaId: String, pageIndex: Int): File {
        return File(getMangaPageCacheDir(mangaId), "page_${pageIndex.toString().padStart(5, '0')}.img")
    }

    fun getArchiveCacheFile(mangaId: String, extension: String = "cbz"): File {
        return File(archivesDir, "${sanitize(mangaId)}.$extension")
    }

    fun getCoverFile(mangaId: String): File {
        return File(coversDir, "${sanitize(mangaId)}.webp")
    }

    fun getLegacyJpgCoverFile(mangaId: String): File {
        return File(coversDir, "${sanitize(mangaId)}.jpg")
    }

    fun findExistingCoverFile(mangaId: String): File? {
        val webp = getCoverFile(mangaId)
        if (webp.exists() && webp.length() > 0L) return webp
        val legacyJpg = getLegacyJpgCoverFile(mangaId)
        if (legacyJpg.exists() && legacyJpg.length() > 0L) return legacyJpg
        return null
    }

    fun deleteCoverForManga(mangaId: String) {
        runCatching { getCoverFile(mangaId).delete() }
        runCatching { getLegacyJpgCoverFile(mangaId).delete() }
        runCatching { coverMetadataIndex.remove(mangaId) }
    }

    suspend fun computeStats(): CacheStats = withContext(Dispatchers.IO) {
        CacheStats(
            coversBytes = dirSize(coversDir),
            pagesBytes = dirSize(pagesDir),
            archivesBytes = dirSize(archivesDir),
            enhancedBytes = dirSize(enhancedDir),
            runtimeBytes = dirSize(runtimeDir)
        )
    }

    suspend fun enforceCacheLimit(maxCacheMb: Long) = withContext(Dispatchers.IO) {
        directoryRuntimeCache.pruneExpired()
        val maxCoverBudget = if (maxCacheMb > 0L) {
            maxOf(16L * 1024L * 1024L, minOf(64L * 1024L * 1024L, (maxCacheMb * 1024L * 1024L) / 5L))
        } else {
            64L * 1024L * 1024L
        }
        enforceCoverBudget(maxCoverBudget)

        if (maxCacheMb <= 0L) return@withContext
        val maxBytes = maxCacheMb * 1024L * 1024L
        var currentBytes = dirSize(pagesDir) + dirSize(archivesDir) + dirSize(enhancedDir) + dirSize(runtimeDir)
        if (currentBytes <= maxBytes) return@withContext

        val candidates = (collectFiles(pagesDir) + collectFiles(archivesDir) + collectFiles(enhancedDir) + collectFiles(runtimeDir))
            .sortedBy { it.lastModified() }

        for (file in candidates) {
            if (currentBytes <= (maxBytes * 0.85).toLong()) break
            val len = file.length()
            if (file.delete()) {
                currentBytes -= len
            }
        }
    }

    suspend fun enforceCoverBudget(maxCoverBytes: Long = 64L * 1024L * 1024L) = withContext(Dispatchers.IO) {
        val files = coversDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".webp") || it.name.endsWith(".jpg")) }
            ?: return@withContext
        var current = files.sumOf { it.length() }
        if (current <= maxCoverBytes) return@withContext
        val target = (maxCoverBytes * 0.8).toLong()
        for (file in files.sortedBy { it.lastModified() }) {
            if (current <= target) break
            val len = file.length()
            val coverId = file.name.substringBeforeLast('.')
            if (file.delete()) {
                current -= len
                coverMetadataIndex.remove(coverId)
            }
        }
    }

    suspend fun clearPagesAndArchives() = withContext(Dispatchers.IO) {
        pagesDir.deleteRecursively()
        archivesDir.deleteRecursively()
        pagesDir.mkdirs()
        archivesDir.mkdirs()
    }

    suspend fun clearEnhancedCache() = withContext(Dispatchers.IO) {
        enhancedDir.deleteRecursively()
        enhancedDir.mkdirs()
    }

    suspend fun clearCoversCache() = withContext(Dispatchers.IO) {
        coverMetadataIndex.clear()
        coversDir.deleteRecursively()
        coversDir.mkdirs()
    }

    suspend fun clearRuntimeCache() = withContext(Dispatchers.IO) {
        directoryRuntimeCache.clearAll()
        opdsHintsCache.clearAll()
    }

    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        clearPagesAndArchives()
        clearEnhancedCache()
        clearCoversCache()
        clearRuntimeCache()
    }

    private fun sanitize(input: String): String =
        input.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun collectFiles(dir: File): List<File> {
        if (!dir.exists()) return emptyList()
        return dir.walkTopDown().filter { it.isFile }.toList()
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format("%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format("%.2f GB", gb)
        }
    }
}
