package com.example.data.cache

import com.example.data.remote.RemoteDirectoryItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Shared GZIP + JSON compression codec used for runtime directory listings and consolidated cover metadata.
 * Reduces storage footprint and eliminates hundreds of tiny filesystem block allocations.
 */
object RuntimeStorageCodec {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    inline fun <reified T> encodeGzip(value: T): ByteArray {
        val raw = json.encodeToString(value).toByteArray(Charsets.UTF_8)
        val baos = ByteArrayOutputStream(maxOf(128, raw.size / 3))
        GZIPOutputStream(baos).use { gz ->
            gz.write(raw)
        }
        return baos.toByteArray()
    }

    inline fun <reified T> decodeGzip(bytes: ByteArray): T? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val text = GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
            json.decodeFromString<T>(text)
        }.getOrNull()
    }

    inline fun <reified T> writeGzipAtomic(targetFile: File, value: T) {
        val parent = targetFile.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${targetFile.name}.tmp")
        val compressed = encodeGzip(value)
        tmp.writeBytes(compressed)
        if (!tmp.renameTo(targetFile)) {
            targetFile.writeBytes(compressed)
            tmp.delete()
        }
    }

    inline fun <reified T> readGzipFile(targetFile: File): T? {
        if (!targetFile.exists() || targetFile.length() <= 0L) return null
        return runCatching { decodeGzip<T>(targetFile.readBytes()) }.getOrNull()
    }
}

@Serializable
data class CoverMetaEntry(
    val sourceId: String,
    val remoteTarget: String,
    val updatedAt: Long = 0L
)

@Serializable
data class CoverMetaIndexPayload(
    val version: Int = 1,
    val entries: Map<String, CoverMetaEntry> = emptyMap()
)

/**
 * Replaces per-cover `<id>.meta` plain-text files with a single GZIP-compressed index (`covers_meta.idx.gz`),
 * automatically migrating any legacy `.meta` files left over from older versions.
 */
class CoverMetadataIndex(private val coversDir: File) {
    private val lock = Any()
    private val indexFile = File(coversDir, INDEX_FILE_NAME)
    private var loaded = false
    private val map = LinkedHashMap<String, CoverMetaEntry>()

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val existing = RuntimeStorageCodec.readGzipFile<CoverMetaIndexPayload>(indexFile)
        if (existing != null) {
            map.putAll(existing.entries)
        }
        migrateLegacyMetaFilesLocked()
    }

    private fun migrateLegacyMetaFilesLocked() {
        val legacyFiles = coversDir.listFiles()?.filter { it.isFile && it.name.endsWith(".meta") }.orEmpty()
        if (legacyFiles.isEmpty()) return
        var changed = false
        for (file in legacyFiles) {
            val coverId = file.name.removeSuffix(".meta")
            val lines = runCatching { file.readLines() }.getOrNull().orEmpty()
            if (lines.size >= 2 && !map.containsKey(coverId)) {
                map[coverId] = CoverMetaEntry(
                    sourceId = lines[0],
                    remoteTarget = lines[1],
                    updatedAt = file.lastModified()
                )
                changed = true
            }
            file.delete()
        }
        if (changed) {
            persistLocked()
        }
    }

    private fun persistLocked() {
        runCatching {
            if (map.isEmpty()) {
                indexFile.delete()
            } else {
                RuntimeStorageCodec.writeGzipAtomic(
                    indexFile,
                    CoverMetaIndexPayload(version = 1, entries = HashMap(map))
                )
            }
        }
    }

    fun put(mangaId: String, sourceId: String, remoteTarget: String) = synchronized(lock) {
        ensureLoadedLocked()
        val prev = map[mangaId]
        if (prev?.sourceId == sourceId && prev.remoteTarget == remoteTarget) return@synchronized
        map[mangaId] = CoverMetaEntry(
            sourceId = sourceId,
            remoteTarget = remoteTarget,
            updatedAt = System.currentTimeMillis()
        )
        persistLocked()
    }

    fun get(mangaId: String): CoverMetaEntry? = synchronized(lock) {
        ensureLoadedLocked()
        map[mangaId]
    }

    fun remove(mangaId: String) = synchronized(lock) {
        ensureLoadedLocked()
        if (map.remove(mangaId) != null) {
            persistLocked()
        }
    }

    fun removeBySource(sourceId: String): List<String> = synchronized(lock) {
        ensureLoadedLocked()
        val removedIds = map.entries.filter { it.value.sourceId == sourceId }.map { it.key }
        if (removedIds.isNotEmpty()) {
            removedIds.forEach { map.remove(it) }
            persistLocked()
        }
        removedIds
    }

    fun retainKeys(liveKeys: Set<String>) = synchronized(lock) {
        ensureLoadedLocked()
        val toRemove = map.keys.filter { it !in liveKeys }
        if (toRemove.isNotEmpty()) {
            toRemove.forEach { map.remove(it) }
            persistLocked()
        }
    }

    fun snapshot(): Map<String, CoverMetaEntry> = synchronized(lock) {
        ensureLoadedLocked()
        HashMap(map)
    }

    fun clear() = synchronized(lock) {
        loaded = true
        map.clear()
        indexFile.delete()
        coversDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".meta")) f.delete()
        }
    }

    companion object {
        const val INDEX_FILE_NAME = "covers_meta.idx.gz"
    }
}

@Serializable
data class CachedRemoteDirItemDto(
    val name: String,
    val fullPathOrUrl: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L
)

@Serializable
data class DirectoryListingCachePayload(
    val sourceId: String,
    val dirPathOrUrl: String,
    val cachedAtMs: Long,
    val items: List<CachedRemoteDirItemDto>
)

/**
 * GZIP-compressed runtime cache for directory listings (.dir.gz inside dir_runtime)
 * with TTL freshness and strict byte-budget LRU eviction.
 */
class DirectoryRuntimeCache(
    private val runtimeDir: File,
    private val maxTotalBytes: Long = DEFAULT_MAX_BYTES,
    private val defaultTtlMs: Long = DEFAULT_TTL_MS
) {
    private val lock = Any()

    fun getFresh(
        sourceId: String,
        dirPathOrUrl: String,
        ttlMs: Long = defaultTtlMs
    ): List<RemoteDirectoryItem>? = synchronized(lock) {
        val file = cacheFileFor(sourceId, dirPathOrUrl)
        val payload = RuntimeStorageCodec.readGzipFile<DirectoryListingCachePayload>(file) ?: return@synchronized null
        if (System.currentTimeMillis() - payload.cachedAtMs > ttlMs) {
            file.delete()
            return@synchronized null
        }
        payload.items.map { dto ->
            RemoteDirectoryItem(
                name = dto.name,
                fullPathOrUrl = dto.fullPathOrUrl,
                isDirectory = dto.isDirectory,
                sizeBytes = dto.sizeBytes
            )
        }
    }

    fun put(
        sourceId: String,
        dirPathOrUrl: String,
        items: List<RemoteDirectoryItem>
    ) = synchronized(lock) {
        if (!runtimeDir.exists()) runtimeDir.mkdirs()
        val file = cacheFileFor(sourceId, dirPathOrUrl)
        val payload = DirectoryListingCachePayload(
            sourceId = sourceId,
            dirPathOrUrl = dirPathOrUrl,
            cachedAtMs = System.currentTimeMillis(),
            items = items.map { item ->
                CachedRemoteDirItemDto(
                    name = item.name,
                    fullPathOrUrl = item.fullPathOrUrl,
                    isDirectory = item.isDirectory,
                    sizeBytes = item.sizeBytes
                )
            }
        )
        runCatching {
            RuntimeStorageCodec.writeGzipAtomic(file, payload)
        }
        enforceBudgetLocked()
    }

    fun invalidate(sourceId: String, dirPathOrUrl: String) = synchronized(lock) {
        cacheFileFor(sourceId, dirPathOrUrl).delete()
    }

    fun invalidateSource(sourceId: String) = synchronized(lock) {
        val prefix = "${safeSourceKey(sourceId)}_"
        runtimeDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(prefix)) {
                file.delete()
            }
        }
    }

    fun pruneExpired(ttlMs: Long = defaultTtlMs): Int = synchronized(lock) {
        if (!runtimeDir.exists()) return@synchronized 0
        val now = System.currentTimeMillis()
        var deleted = 0
        runtimeDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".dir.gz") && (now - file.lastModified()) > ttlMs) {
                if (file.delete()) deleted++
            }
        }
        enforceBudgetLocked()
        deleted
    }

    fun clearAll() = synchronized(lock) {
        runtimeDir.deleteRecursively()
        runtimeDir.mkdirs()
    }

    private fun enforceBudgetLocked() {
        val files = runtimeDir.listFiles()?.filter { it.isFile && it.name.endsWith(".dir.gz") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxTotalBytes) return
        val target = (maxTotalBytes * 0.75).toLong()
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= target) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    private fun cacheFileFor(sourceId: String, dirPathOrUrl: String): File {
        val hash = sha256Hex("$sourceId::$dirPathOrUrl").take(24)
        return File(runtimeDir, "${safeSourceKey(sourceId)}_$hash.dir.gz")
    }

    private fun safeSourceKey(sourceId: String): String =
        sourceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 6L * 1024L * 1024L
        const val DEFAULT_TTL_MS = 20L * 60L * 1000L
    }
}

@Serializable
data class OpdsBookHintDto(
    val thumbnailUrl: String? = null,
    val manifestUrl: String? = null,
    val groupTitle: String = ""
)

@Serializable
data class OpdsBookHintsPayload(
    val sourceId: String,
    val hints: Map<String, OpdsBookHintDto> = emptyMap()
)

/**
 * GZIP-compressed per-source persistence for OPDS book cover/manifest/group hints
 * so lazy cover loading and indirect acquisition work reliably across app restarts.
 */
class OpdsBookHintsCache(private val runtimeDir: File) {
    private val lock = Any()
    private val mem = LinkedHashMap<String, MutableMap<String, OpdsBookHintDto>>()

    fun putAll(sourceId: String, entries: Map<String, OpdsBookHintDto>) = synchronized(lock) {
        if (entries.isEmpty()) return@synchronized
        val map = loadSourceLocked(sourceId)
        var changed = false
        entries.forEach { (mangaId, dto) ->
            if (map[mangaId] != dto) {
                map[mangaId] = dto
                changed = true
            }
        }
        if (changed) {
            persistSourceLocked(sourceId, map)
        }
    }

    fun put(sourceId: String, mangaId: String, dto: OpdsBookHintDto) = synchronized(lock) {
        val map = loadSourceLocked(sourceId)
        if (map[mangaId] == dto) return@synchronized
        map[mangaId] = dto
        persistSourceLocked(sourceId, map)
    }

    fun get(sourceId: String, mangaId: String): OpdsBookHintDto? = synchronized(lock) {
        loadSourceLocked(sourceId)[mangaId]
    }

    fun getAllForSource(sourceId: String): Map<String, OpdsBookHintDto> = synchronized(lock) {
        HashMap(loadSourceLocked(sourceId))
    }

    fun removeSource(sourceId: String) = synchronized(lock) {
        mem.remove(sourceId)
        fileFor(sourceId).delete()
    }

    fun clearAll() = synchronized(lock) {
        mem.clear()
        runtimeDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("opds_hints_")) {
                file.delete()
            }
        }
    }

    private fun loadSourceLocked(sourceId: String): MutableMap<String, OpdsBookHintDto> {
        mem[sourceId]?.let { return it }
        val loaded = RuntimeStorageCodec.readGzipFile<OpdsBookHintsPayload>(fileFor(sourceId))
        val map = LinkedHashMap<String, OpdsBookHintDto>()
        if (loaded != null) {
            map.putAll(loaded.hints)
        }
        mem[sourceId] = map
        return map
    }

    private fun persistSourceLocked(sourceId: String, map: Map<String, OpdsBookHintDto>) {
        if (!runtimeDir.exists()) runtimeDir.mkdirs()
        runCatching {
            if (map.isEmpty()) {
                fileFor(sourceId).delete()
            } else {
                RuntimeStorageCodec.writeGzipAtomic(
                    fileFor(sourceId),
                    OpdsBookHintsPayload(sourceId = sourceId, hints = HashMap(map))
                )
            }
        }
    }

    private fun fileFor(sourceId: String): File {
        val safe = sourceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        return File(runtimeDir, "opds_hints_$safe.gz")
    }
}

