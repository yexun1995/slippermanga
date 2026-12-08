package com.example.data.remote

import android.util.Xml
import com.example.data.remote.NetworkHttpClient.withOptionalBasicAuth
import com.example.util.NaturalSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

data class RemoteDirectoryItem(
    val name: String,
    val fullPathOrUrl: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L
)

class WebDavClient {

    suspend fun listDirectory(
        url: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): Result<List<RemoteDirectoryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseNormalized = LanNetworkHelper.normalizeHttpUrl(url)
            if (baseNormalized.isBlank()) error("请填写 WebDAV 地址")
            val primaryUrl = if (baseNormalized.endsWith("/")) baseNormalized else "$baseNormalized/"

            val propfindXml = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:displayname/><D:resourcetype/><D:getcontentlength/></D:prop></D:propfind>"""
            val httpClient = NetworkHttpClient.clientWithBasicAuth(primaryUrl, username, password, trustSelfSigned)

            fun buildPropfind(targetUrl: String, digestHeader: String? = null): Request {
                return Request.Builder()
                    .url(targetUrl)
                    .apply {
                        if (digestHeader != null) {
                            header("Authorization", digestHeader)
                        } else {
                            withOptionalBasicAuth(username, password)
                        }
                    }
                    .header("Depth", "1")
                    .header("Brief", "t")
                    .method("PROPFIND", propfindXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                    .build()
            }

            var targetUrl = primaryUrl
            httpClient.newCall(buildPropfind(targetUrl)).execute().use { response ->
                val actualResp = if (response.code == 401 && response.header("WWW-Authenticate")?.startsWith("Digest", ignoreCase = true) == true && username.isNotBlank()) {
                    val challenge = response.header("WWW-Authenticate").orEmpty()
                    response.close()
                    val digestAuth = buildDigestAuthHeader("PROPFIND", targetUrl, username, password, challenge)
                    httpClient.newCall(buildPropfind(targetUrl, digestAuth)).execute()
                } else if ((response.code == 404 || response.code == 405) && targetUrl.endsWith("/")) {
                    response.close()
                    targetUrl = targetUrl.trimEnd('/')
                    httpClient.newCall(buildPropfind(targetUrl)).execute()
                } else {
                    response
                }

                actualResp.use { resp ->
                    if (!resp.isSuccessful && resp.code != 207) {
                        val hint = when (resp.code) {
                            401, 403 -> "WebDAV 认证失败 (${resp.code})，请检查用户名/密码或应用专用密码"
                            404 -> "找不到 WebDAV 目录路径 (404)"
                            405 -> "服务器不支持 WebDAV PROPFIND (405)，请确认填写的是 WebDAV 挂载地址"
                            else -> "WebDAV HTTP ${resp.code}: ${resp.message}"
                        }
                        error(hint)
                    }
                    val xml = resp.body?.string() ?: error("WebDAV 返回内容为空")
                    parsePropfindResponse(primaryUrl, xml)
                }
            }
        }
    }

    suspend fun downloadBytes(
        url: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): ByteArray = withContext(Dispatchers.IO) {
        val normalized = LanNetworkHelper.normalizeHttpUrl(url)
        val httpClient = NetworkHttpClient.clientWithBasicAuth(normalized, username, password, trustSelfSigned)
        val request = Request.Builder()
            .url(normalized)
            .withOptionalBasicAuth(username, password)
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            val resp = if (response.code == 401 && response.header("WWW-Authenticate")?.startsWith("Digest", ignoreCase = true) == true && username.isNotBlank()) {
                val ch = response.header("WWW-Authenticate").orEmpty()
                response.close()
                val digestAuth = buildDigestAuthHeader("GET", normalized, username, password, ch)
                httpClient.newCall(
                    Request.Builder().url(normalized).header("Authorization", digestAuth).get().build()
                ).execute()
            } else {
                response
            }
            resp.use { r ->
                if (!r.isSuccessful) error("WebDAV GET HTTP ${r.code}")
                r.body?.bytes() ?: error("Empty WebDAV body")
            }
        }
    }

    suspend fun downloadFile(
        url: String,
        username: String = "",
        password: String = "",
        destFile: File,
        trustSelfSigned: Boolean = true,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = LanNetworkHelper.normalizeHttpUrl(url)
            val httpClient = NetworkHttpClient.clientWithBasicAuth(normalized, username, password, trustSelfSigned)
            val request = Request.Builder()
                .url(normalized)
                .withOptionalBasicAuth(username, password)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                val resp = if (response.code == 401 && response.header("WWW-Authenticate")?.startsWith("Digest", ignoreCase = true) == true && username.isNotBlank()) {
                    val ch = response.header("WWW-Authenticate").orEmpty()
                    response.close()
                    val digestAuth = buildDigestAuthHeader("GET", normalized, username, password, ch)
                    httpClient.newCall(
                        Request.Builder().url(normalized).header("Authorization", digestAuth).get().build()
                    ).execute()
                } else {
                    response
                }
                resp.use { r ->
                    if (!r.isSuccessful) error("WebDAV HTTP ${r.code}")
                    val body = r.body ?: error("Empty body")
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
    }

    private fun parsePropfindResponse(baseUrl: String, xml: String): List<RemoteDirectoryItem> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        val baseUri = URI(encodeUnescapedUriChars(baseUrl))
        val basePathDecoded = decodePathSafe(baseUri.rawPath.orEmpty()).trimEnd('/')
        val results = mutableListOf<RemoteDirectoryItem>()

        var inResponse = false
        var inPropstat = false
        var propstatStatus = ""
        var currentTag = ""
        var href = ""
        var displayName = ""
        var isCollection = false
        var contentLength = 0L

        // Per-propstat buffer so 404 propstats don't overwrite 200 OK values
        var psDisplayName = ""
        var psIsCollection = false
        var psContentLength = 0L

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfterLast(':').lowercase()
                    currentTag = tag
                    when (tag) {
                        "response" -> {
                            inResponse = true
                            href = ""
                            displayName = ""
                            isCollection = false
                            contentLength = 0L
                        }
                        "propstat" -> if (inResponse) {
                            inPropstat = true
                            propstatStatus = ""
                            psDisplayName = ""
                            psIsCollection = false
                            psContentLength = 0L
                        }
                        "collection" -> if (inResponse) {
                            if (inPropstat) psIsCollection = true else isCollection = true
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.orEmpty()
                    if (inResponse && text.isNotEmpty()) {
                        when (currentTag) {
                            "href" -> href += text.trim()
                            "displayname" -> {
                                val t = text.trim()
                                if (inPropstat) psDisplayName += t else displayName += t
                            }
                            "getcontentlength" -> {
                                val len = text.trim().toLongOrNull() ?: 0L
                                if (inPropstat) {
                                    if (len > 0L) psContentLength = len
                                } else if (len > 0L) {
                                    contentLength = len
                                }
                            }
                            "status" -> if (inPropstat) propstatStatus += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfterLast(':').lowercase()
                    if (tag == "propstat" && inPropstat) {
                        inPropstat = false
                        val isOk = propstatStatus.isBlank() || propstatStatus.contains("200")
                        if (isOk) {
                            if (psDisplayName.isNotBlank()) displayName = psDisplayName
                            if (psIsCollection) isCollection = true
                            if (psContentLength > 0L) contentLength = psContentLength
                        }
                    } else if (tag == "response" && inResponse) {
                        inResponse = false
                        val resolved = safeResolveHref(baseUri, href)
                        if (resolved != null) {
                            val resolvedPathDecoded = decodePathSafe(resolved.rawPath.orEmpty()).trimEnd('/')
                            if (resolvedPathDecoded != basePathDecoded) {
                                val decodedName = displayName.ifBlank {
                                    val seg = resolvedPathDecoded.substringAfterLast('/')
                                    seg
                                }
                                if (decodedName.isNotBlank() && !decodedName.startsWith(".")) {
                                    val finalUrl = preserveProxyScheme(baseUri, resolved)
                                    results.add(
                                        RemoteDirectoryItem(
                                            name = decodedName,
                                            fullPathOrUrl = finalUrl,
                                            isDirectory = isCollection || href.endsWith("/"),
                                            sizeBytes = contentLength
                                        )
                                    )
                                }
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }

        return results.distinctBy { it.fullPathOrUrl }.sortedWith(
            compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
        )
    }

    private fun safeResolveHref(baseUri: URI, rawHref: String): URI? {
        val trimmed = rawHref.trim()
        if (trimmed.isBlank()) return null
        return runCatching {
            val encoded = encodeUnescapedUriChars(trimmed)
            baseUri.resolve(encoded)
        }.getOrNull()
    }

    private fun preserveProxyScheme(baseUri: URI, resolved: URI): String {
        // Keep baseUri scheme/port when reverse proxy downgrades internal href from https -> http
        if (baseUri.scheme.equals("https", ignoreCase = true) &&
            resolved.scheme.equals("http", ignoreCase = true) &&
            resolved.host.equals(baseUri.host, ignoreCase = true)
        ) {
            return runCatching {
                URI(
                    baseUri.scheme,
                    resolved.userInfo,
                    baseUri.host,
                    baseUri.port,
                    resolved.path,
                    resolved.query,
                    resolved.fragment
                ).toASCIIString()
            }.getOrDefault(resolved.toASCIIString())
        }
        return resolved.toASCIIString()
    }

    private fun encodeUnescapedUriChars(raw: String): String {
        val sb = StringBuilder(raw.length + 16)
        for (ch in raw) {
            when {
                ch == ' ' -> sb.append("%20")
                ch.code > 127 -> sb.append(URLEncoder.encode(ch.toString(), "UTF-8").replace("+", "%20"))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun decodePathSafe(rawPath: String): String {
        return runCatching {
            URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(rawPath)
    }

    private fun buildDigestAuthHeader(
        method: String,
        fullUrl: String,
        username: String,
        password: String,
        challengeHeader: String
    ): String {
        fun param(key: String): String {
            val regex = Regex("""$key=(?:"([^"]*)"|([^,\s]+))""", RegexOption.IGNORE_CASE)
            val m = regex.find(challengeHeader) ?: return ""
            return m.groupValues[1].ifEmpty { m.groupValues[2] }
        }
        fun md5(input: String): String = MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val realm = param("realm")
        val nonce = param("nonce")
        val qop = param("qop")
        val opaque = param("opaque")
        val uriPath = runCatching {
            val u = URI(fullUrl)
            (u.rawPath ?: "/") + (u.rawQuery?.let { "?$it" } ?: "")
        }.getOrDefault("/")
        val ha1 = md5("$username:$realm:$password")
        val ha2 = md5("$method:$uriPath")
        val nc = "00000001"
        val cnonce = md5(System.nanoTime().toString()).take(16)
        val responseDigest = if (qop.contains("auth", ignoreCase = true)) {
            md5("$ha1:$nonce:$nc:$cnonce:auth:$ha2")
        } else {
            md5("$ha1:$nonce:$ha2")
        }
        return buildString {
            append("""Digest username="$username", realm="$realm", nonce="$nonce", uri="$uriPath", response="$responseDigest"""")
            if (qop.contains("auth", ignoreCase = true)) {
                append(""", qop=auth, nc=$nc, cnonce="$cnonce"""")
            }
            if (opaque.isNotBlank()) {
                append(""", opaque="$opaque"""")
            }
        }
    }

    suspend fun checkExists(
        url: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): Boolean? = withContext(Dispatchers.IO) {
        try {
            val normalized = LanNetworkHelper.normalizeHttpUrl(url)
            if (normalized.isBlank()) return@withContext null
            val httpClient = NetworkHttpClient.clientWithBasicAuth(normalized, username, password, trustSelfSigned)
            val propReq = Request.Builder()
                .url(normalized)
                .withOptionalBasicAuth(username, password)
                .header("Depth", "0")
                .method("PROPFIND", "".toRequestBody(null))
                .build()
            httpClient.newCall(propReq).execute().use { resp ->
                when (resp.code) {
                    in 200..299 -> true
                    404, 410 -> false
                    405 -> {
                        val headReq = Request.Builder()
                            .url(normalized)
                            .withOptionalBasicAuth(username, password)
                            .head()
                            .build()
                        httpClient.newCall(headReq).execute().use { hr ->
                            when (hr.code) {
                                in 200..299 -> true
                                404, 410 -> false
                                else -> null
                            }
                        }
                    }
                    else -> null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}
