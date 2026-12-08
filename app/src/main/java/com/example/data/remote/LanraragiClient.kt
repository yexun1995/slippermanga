package com.example.data.remote

import com.example.data.remote.NetworkHttpClient.withOptionalLanraragiAuth
import com.example.util.NaturalSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder

data class LanraragiServerInfo(
    val name: String,
    val version: String,
    val totalPagesRead: Int
)

data class LanraragiArchive(
    val arcId: String,
    val title: String,
    val tags: String,
    val pageCount: Int,
    val progress: Int,
    val sizeBytes: Long = 0L,
    val dateAddedEpochMs: Long = 0L,
    val lastReadEpochMs: Long = 0L,
    val artist: String = ""
)

data class LanraragiCategory(
    val id: String,
    val name: String,
    val archiveCount: Int
)

data class LanraragiAuthorCandidate(
    val name: String,
    val namespace: String = "artist",
    val weight: Int = 1
)

class LanraragiClient {

    private fun cleanBase(baseUrl: String): String =
        LanNetworkHelper.normalizeHttpUrl(baseUrl).trimEnd('/')

    private fun httpClientFor(url: String, trustSelfSigned: Boolean = true) =
        NetworkHttpClient.clientFor(url, trustSelfSigned)

    suspend fun testConnection(
        baseUrl: String,
        apiKey: String,
        trustSelfSigned: Boolean = true
    ): Result<LanraragiServerInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = cleanBase(baseUrl)
                if (base.isBlank()) error("请填写 LANraragi 服务器地址")
                val url = "$base/api/info"
                val request = Request.Builder()
                    .url(url)
                    .withOptionalLanraragiAuth(apiKey)
                    .get()
                    .build()
                httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}: ${response.message}")
                    val body = response.body?.string() ?: error("Empty response")
                    val json = JSONObject(body)
                    LanraragiServerInfo(
                        name = json.optString("name", "LANraragi"),
                        version = json.optString("version_desc", json.optString("version", "")),
                        totalPagesRead = json.optInt("total_pages_read", 0)
                    )
                }
            }
        }

    suspend fun fetchCategories(
        baseUrl: String,
        apiKey: String,
        trustSelfSigned: Boolean = true
    ): Result<List<LanraragiCategory>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBase(baseUrl)}/api/categories"
                val request = Request.Builder()
                    .url(url)
                    .withOptionalLanraragiAuth(apiKey)
                    .get()
                    .build()
                httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val arr = JSONArray(response.body?.string() ?: "[]")
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val archives = obj.optJSONArray("archives")
                            add(
                                LanraragiCategory(
                                    id = obj.optString("id"),
                                    name = obj.optString("name", "Category"),
                                    archiveCount = archives?.length() ?: 0
                                )
                            )
                        }
                    }
                }
            }
        }

    /**
     * Fetches tag statistics from LANraragi's official `/api/database/stats` endpoint
     * and extracts `artist` (and fallback `author`) namespace entries sorted by weight descending.
     */
    suspend fun fetchAuthorCandidates(
        baseUrl: String,
        apiKey: String,
        trustSelfSigned: Boolean = true
    ): Result<List<LanraragiAuthorCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = cleanBase(baseUrl)
            if (base.isBlank()) error("请填写 LANraragi 服务器地址")
            val url = "$base/api/database/stats?minweight=1"
            val request = Request.Builder()
                .url(url)
                .withOptionalLanraragiAuth(apiKey)
                .get()
                .build()
            httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}: ${response.message}")
                val raw = response.body?.string() ?: "[]"
                parseAuthorStatsJson(raw)
            }
        }
    }

    suspend fun searchArchives(
        baseUrl: String,
        apiKey: String,
        filter: String = "",
        categoryId: String = "",
        start: Int = -1,
        sortBy: String? = null,
        order: String = "asc",
        trustSelfSigned: Boolean = true
    ): Result<List<LanraragiArchive>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = cleanBase(baseUrl)
            if (base.isBlank()) error("请填写 LANraragi 服务器地址")
            val useSearchEndpoint = filter.isNotBlank() ||
                categoryId.isNotBlank() ||
                !sortBy.isNullOrBlank() ||
                start >= 0

            val url = buildString {
                if (!useSearchEndpoint) {
                    append("$base/api/archives")
                } else {
                    append("$base/api/search?filter=${URLEncoder.encode(filter, "UTF-8")}&start=$start")
                    if (categoryId.isNotBlank()) {
                        append("&category=${URLEncoder.encode(categoryId, "UTF-8")}")
                    }
                    if (!sortBy.isNullOrBlank()) {
                        append("&sortby=${URLEncoder.encode(sortBy, "UTF-8")}")
                        append("&order=${URLEncoder.encode(order, "UTF-8")}")
                    }
                }
            }
            val request = Request.Builder()
                .url(url)
                .withOptionalLanraragiAuth(apiKey)
                .get()
                .build()
            httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}: ${response.message}")
                val raw = response.body?.string() ?: "[]"
                parseArchivesJson(raw)
            }
        }
    }

    suspend fun fetchArchiveFiles(
        baseUrl: String,
        apiKey: String,
        arcId: String,
        trustSelfSigned: Boolean = true
    ): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBase(baseUrl)}/api/archives/$arcId/files?force=false"
                val request = Request.Builder()
                    .url(url)
                    .withOptionalLanraragiAuth(apiKey)
                    .get()
                    .build()
                httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val obj = JSONObject(response.body?.string() ?: "{}")
                    val pages = obj.optJSONArray("pages") ?: JSONArray()
                    buildList {
                        for (i in 0 until pages.length()) {
                            add(pages.getString(i))
                        }
                    }
                }
            }
        }

    suspend fun downloadPageBytes(
        baseUrl: String,
        apiKey: String,
        pagePath: String,
        trustSelfSigned: Boolean = true
    ): ByteArray = withContext(Dispatchers.IO) {
        val base = cleanBase(baseUrl)
        val fullUrl = if (pagePath.startsWith("http")) {
            pagePath
        } else {
            val normalized = if (pagePath.startsWith("./")) pagePath.drop(1) else pagePath
            if (normalized.startsWith("/")) "$base$normalized" else "$base/$normalized"
        }
        val request = Request.Builder()
            .url(fullUrl)
            .withOptionalLanraragiAuth(apiKey)
            .get()
            .build()
        httpClientFor(fullUrl, trustSelfSigned).newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.bytes() ?: error("Empty page body")
        }
    }

    suspend fun downloadThumbnailBytes(
        baseUrl: String,
        apiKey: String,
        arcId: String,
        trustSelfSigned: Boolean = true
    ): ByteArray? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBase(baseUrl)}/api/archives/$arcId/thumbnail"
                val request = Request.Builder()
                    .url(url)
                    .withOptionalLanraragiAuth(apiKey)
                    .get()
                    .build()
                httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    response.body?.bytes()
                }
            }.getOrNull()
        }

    suspend fun downloadFullArchive(
        baseUrl: String,
        apiKey: String,
        arcId: String,
        destFile: File,
        trustSelfSigned: Boolean = true,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${cleanBase(baseUrl)}/api/archives/$arcId/download"
            val request = Request.Builder()
                .url(url)
                .withOptionalLanraragiAuth(apiKey)
                .get()
                .build()
            httpClientFor(url, trustSelfSigned).newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty archive body")
                val total = body.contentLength()
                val tmp = File(destFile.parentFile, "${destFile.name}.part")
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            copied += read
                            onProgress(copied, total)
                        }
                    }
                }
                if (destFile.exists()) destFile.delete()
                tmp.renameTo(destFile)
                destFile
            }
        }
    }

    suspend fun syncProgress(
        baseUrl: String,
        apiKey: String,
        arcId: String,
        pageOneBased: Int,
        trustSelfSigned: Boolean = true
    ) =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${cleanBase(baseUrl)}/api/archives/$arcId/progress/$pageOneBased"
                val request = Request.Builder()
                    .url(url)
                    .withOptionalLanraragiAuth(apiKey)
                    .put(ByteArray(0).toRequestBody(null))
                    .build()
                httpClientFor(url, trustSelfSigned).newCall(request).execute().close()
            }
        }

    companion object {
        private val lrrJson = Json { ignoreUnknownKeys = true }

        fun parseArchivesJson(raw: String): List<LanraragiArchive> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val rootEl = runCatching { lrrJson.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
            val array = when (rootEl) {
                is JsonArray -> rootEl
                is JsonObject -> rootEl["data"] as? JsonArray ?: JsonArray(emptyList())
                else -> JsonArray(emptyList())
            }
            return buildList {
                for (el in array) {
                    val obj = el as? JsonObject ?: continue
                    val arcId = (obj["arcid"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (arcId.isBlank()) continue
                    val tags = (obj["tags"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    val lastReadSec = (obj["lastreadtime"] as? JsonPrimitive)?.longOrNull ?: 0L
                    val lastReadMs = normalizeEpochToMs(lastReadSec)
                    val dateAddedMs = extractDateAddedEpochMs(tags)
                    val artist = extractArtistsFromTags(tags).joinToString(", ")
                    add(
                        LanraragiArchive(
                            arcId = arcId,
                            title = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: arcId,
                            tags = tags,
                            pageCount = (obj["pagecount"] as? JsonPrimitive)?.intOrNull ?: 0,
                            progress = (obj["progress"] as? JsonPrimitive)?.intOrNull ?: 0,
                            sizeBytes = ((obj["size"] as? JsonPrimitive)?.longOrNull ?: 0L).coerceAtLeast(0L),
                            dateAddedEpochMs = dateAddedMs,
                            lastReadEpochMs = lastReadMs,
                            artist = artist
                        )
                    )
                }
            }
        }

        fun parseAuthorStatsJson(raw: String): List<LanraragiAuthorCandidate> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val arr = runCatching { lrrJson.parseToJsonElement(trimmed) as? JsonArray }.getOrNull()
                ?: return emptyList()
            val merged = LinkedHashMap<String, LanraragiAuthorCandidate>()
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                val ns = (obj["namespace"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim().lowercase()
                if (ns != "artist" && ns != "author") continue
                val text = (obj["text"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
                if (text.isBlank()) continue
                val weight = ((obj["weight"] as? JsonPrimitive)?.intOrNull ?: 1).coerceAtLeast(1)
                val key = text.lowercase()
                val existing = merged[key]
                if (existing == null) {
                    merged[key] = LanraragiAuthorCandidate(name = text, namespace = ns, weight = weight)
                } else {
                    val preferArtist = if (ns == "artist" && existing.namespace != "artist") "artist" else existing.namespace
                    merged[key] = existing.copy(
                        namespace = preferArtist,
                        weight = maxOf(existing.weight, weight)
                    )
                }
            }
            return merged.values.sortedWith(
                compareByDescending<LanraragiAuthorCandidate> { it.namespace == "artist" }
                    .thenByDescending { it.weight }
                    .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
            )
        }

        fun extractArtistsFromTags(tagsCsv: String): List<String> {
            if (tagsCsv.isBlank()) return emptyList()
            val results = LinkedHashSet<String>()
            val fallbackAuthors = LinkedHashSet<String>()
            tagsCsv.split(',').forEach { rawTag ->
                val trimmed = rawTag.trim()
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx <= 0) return@forEach
                val ns = trimmed.substring(0, colonIdx).trim().lowercase()
                val value = trimmed.substring(colonIdx + 1).trim()
                if (value.isBlank()) return@forEach
                if (ns == "artist") {
                    results.add(value)
                } else if (ns == "author") {
                    fallbackAuthors.add(value)
                }
            }
            return if (results.isNotEmpty()) results.toList() else fallbackAuthors.toList()
        }

        fun extractDateAddedEpochMs(tagsCsv: String): Long {
            if (tagsCsv.isBlank()) return 0L
            for (rawTag in tagsCsv.split(',')) {
                val trimmed = rawTag.trim()
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx <= 0) continue
                val ns = trimmed.substring(0, colonIdx).trim().lowercase()
                if (ns == "date_added") {
                    val num = trimmed.substring(colonIdx + 1).trim().toLongOrNull() ?: continue
                    return normalizeEpochToMs(num)
                }
            }
            return 0L
        }

        private fun normalizeEpochToMs(raw: Long): Long {
            if (raw <= 0L) return 0L
            return if (raw < 10_000_000_000L) raw * 1000L else raw
        }
    }
}
