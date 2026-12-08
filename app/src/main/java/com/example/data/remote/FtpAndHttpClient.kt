package com.example.data.remote

import com.example.data.remote.NetworkHttpClient.withOptionalBasicAuth
import com.example.util.NaturalSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

class FtpAndHttpClient {

    private fun createConfiguredFtp(host: String): FTPClient {
        val cleanHost = host.trim().removePrefix("ftp://").substringBefore('/').substringBefore(':')
        return FTPClient().apply {
            controlEncoding = "UTF-8"
            autodetectUTF8 = true
            connectTimeout = 12_000
            defaultTimeout = 25_000
            setSocketFactory(LanNetworkHelper.createSmbOrFtpSocketFactory(cleanHost))
        }
    }

    private fun parseFtpHostAndPort(rawHost: String, rawPort: Int): Pair<String, Int> {
        var h = rawHost.trim().removePrefix("ftp://").substringBefore('/')
        var p = if (rawPort > 0) rawPort else 21
        if (h.contains(':') && !h.startsWith("[")) {
            h.substringAfterLast(':').toIntOrNull()?.let {
                p = it
                h = h.substringBeforeLast(':')
            }
        }
        return h to p
    }

    suspend fun listFtpDirectory(
        host: String,
        port: Int,
        remotePath: String,
        username: String,
        password: String
    ): Result<List<RemoteDirectoryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val (actualHost, actualPort) = parseFtpHostAndPort(host, port)
            if (actualHost.isBlank()) error("请填写 FTP 主机地址")
            val ftp = createConfiguredFtp(actualHost)
            try {
                ftp.connect(actualHost, actualPort)
                val user = username.trim().ifBlank { "anonymous" }
                val pass = if (username.isBlank()) "anonymous@" else password
                if (!ftp.login(user, pass)) error("FTP 登录失败: ${ftp.replyString}")
                runCatching { ftp.sendCommand("OPTS UTF8 ON") }
                ftp.enterLocalPassiveMode()
                ftp.setFileType(FTP.BINARY_FILE_TYPE)

                val targetDir = remotePath.trim().ifBlank { "/" }
                val changed = runCatching { ftp.changeWorkingDirectory(targetDir) }.getOrDefault(false)
                val files = if (changed) {
                    ftp.listFiles()
                } else {
                    ftp.listFiles(targetDir)
                }

                files.mapNotNull { f ->
                    val name = f.name ?: return@mapNotNull null
                    if (name == "." || name == ".." || name.startsWith(".")) return@mapNotNull null
                    val fullPath = if (targetDir.endsWith("/")) "$targetDir$name" else "$targetDir/$name"
                    RemoteDirectoryItem(
                        name = name,
                        fullPathOrUrl = fullPath,
                        isDirectory = f.isDirectory,
                        sizeBytes = f.size.coerceAtLeast(0L)
                    )
                }.sortedWith(
                    compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
            } finally {
                runCatching {
                    if (ftp.isConnected) {
                        ftp.logout()
                        ftp.disconnect()
                    }
                }
            }
        }
    }

    suspend fun readFtpFileBytes(
        host: String,
        port: Int,
        filePath: String,
        username: String,
        password: String
    ): ByteArray = withContext(Dispatchers.IO) {
        val (actualHost, actualPort) = parseFtpHostAndPort(host, port)
        val ftp = createConfiguredFtp(actualHost)
        try {
            ftp.connect(actualHost, actualPort)
            val user = username.trim().ifBlank { "anonymous" }
            val pass = if (username.isBlank()) "anonymous@" else password
            if (!ftp.login(user, pass)) error("FTP 登录失败: ${ftp.replyString}")
            runCatching { ftp.sendCommand("OPTS UTF8 ON") }
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            val baos = ByteArrayOutputStream()
            if (!ftp.retrieveFile(filePath, baos)) error("FTP 读取失败: ${ftp.replyString}")
            baos.toByteArray()
        } finally {
            runCatching {
                if (ftp.isConnected) {
                    ftp.logout()
                    ftp.disconnect()
                }
            }
        }
    }

    suspend fun downloadFtpFile(
        host: String,
        port: Int,
        filePath: String,
        username: String,
        password: String,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val (actualHost, actualPort) = parseFtpHostAndPort(host, port)
            val ftp = createConfiguredFtp(actualHost)
            try {
                ftp.connect(actualHost, actualPort)
                val user = username.trim().ifBlank { "anonymous" }
                val pass = if (username.isBlank()) "anonymous@" else password
                if (!ftp.login(user, pass)) error("FTP 登录失败: ${ftp.replyString}")
                runCatching { ftp.sendCommand("OPTS UTF8 ON") }
                ftp.enterLocalPassiveMode()
                ftp.setFileType(FTP.BINARY_FILE_TYPE)
                val tmp = File(destFile.parentFile, "${destFile.name}.part")
                ftp.retrieveFileStream(filePath)?.use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            copied += read
                            onProgress(copied, -1L)
                        }
                    }
                } ?: error("无法打开 FTP 文件流")
                ftp.completePendingCommand()
                if (destFile.exists()) destFile.delete()
                tmp.renameTo(destFile)
                destFile
            } finally {
                runCatching {
                    if (ftp.isConnected) {
                        ftp.logout()
                        ftp.disconnect()
                    }
                }
            }
        }
    }

    suspend fun listHttpDirectory(
        url: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): Result<List<RemoteDirectoryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = LanNetworkHelper.normalizeHttpUrl(url)
            if (base.isBlank()) error("请填写 HTTP 目录地址")
            val normalizedUrl = if (base.endsWith("/")) base else "$base/"
            val httpClient = NetworkHttpClient.clientWithBasicAuth(normalizedUrl, username, password, trustSelfSigned)
            val request = Request.Builder()
                .url(normalizedUrl)
                .withOptionalBasicAuth(username, password)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}: ${response.message}")
                val html = response.body?.string() ?: error("HTTP 目录返回内容为空")
                val baseUri = URI(encodeUnescaped(normalizedUrl))
                val linkRegex = Regex("<a\\s+[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", RegexOption.IGNORE_CASE)
                val items = mutableListOf<RemoteDirectoryItem>()
                for (match in linkRegex.findAll(html)) {
                    val href = match.groupValues[1]
                    if (href == "../" || href == "./" || href.startsWith("?") || href.startsWith("#") || href.startsWith("javascript:", true)) continue
                    val resolved = runCatching { baseUri.resolve(encodeUnescaped(href)).toASCIIString() }.getOrNull() ?: continue
                    val isDir = href.endsWith("/")
                    val rawName = href.trimEnd('/').substringAfterLast('/')
                    val decoded = runCatching { URLDecoder.decode(rawName.replace("+", "%2B"), "UTF-8") }.getOrDefault(rawName)
                    if (decoded.isBlank() || decoded.startsWith(".") || decoded == "..") continue
                    items.add(
                        RemoteDirectoryItem(
                            name = decoded,
                            fullPathOrUrl = resolved,
                            isDirectory = isDir
                        )
                    )
                }
                items.distinctBy { it.fullPathOrUrl }.sortedWith(
                    compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
            }
        }
    }

    private fun encodeUnescaped(raw: String): String {
        val sb = StringBuilder(raw.length + 12)
        for (ch in raw.trim()) {
            when {
                ch == ' ' -> sb.append("%20")
                ch.code > 127 -> sb.append(URLEncoder.encode(ch.toString(), "UTF-8").replace("+", "%20"))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
