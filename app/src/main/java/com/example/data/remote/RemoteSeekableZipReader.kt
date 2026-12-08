package com.example.data.remote

import com.example.data.remote.NetworkHttpClient.withOptionalBasicAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.nio.charset.Charset
import java.util.zip.Inflater

/**
 * Random-access byte source over SMB, HTTP Range (WebDAV/OPDS/HTTP), or test mocks.
 */
interface SeekableByteSource : Closeable {
    val size: Long
    suspend fun readRange(offset: Long, length: Int): ByteArray
}

data class RemoteZipEntry(
    val name: String,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val compressionMethod: Int,
    val localHeaderOffset: Long,
    val isDirectory: Boolean,
    val flags: Int
)

/**
 * Lightweight random-access ZIP/CBZ reader that parses only the End-of-Central-Directory (EOCD)
 * and Central Directory on open, then extracts individual image pages via single range reads.
 */
class RemoteSeekableZipReader private constructor(
    private val source: SeekableByteSource,
    val entries: List<RemoteZipEntry>
) : Closeable {

    private val readMutex = Mutex()

    suspend fun readEntryBytes(entry: RemoteZipEntry): ByteArray = withContext(Dispatchers.IO) {
        if (entry.compressedSize <= 0L) return@withContext ByteArray(0)
        if ((entry.flags and 0x0001) != 0) {
            error("暂不支持加密压缩包按页流式读取: ${entry.name}")
        }
        val maxReadSize = 32L * 1024 * 1024
        if (entry.compressedSize > maxReadSize) {
            error("单页图片体积过大 (${entry.compressedSize} B): ${entry.name}")
        }

        // Single round-trip optimization: fetch Local File Header + up to 512B extra + compressed payload at once
        val estimatedSpan = (30L + entry.name.toByteArray(Charsets.UTF_8).size + 512L + entry.compressedSize)
            .coerceAtMost(source.size - entry.localHeaderOffset)
            .toInt()
            .coerceAtLeast(30)

        var buf = readMutex.withLock {
            source.readRange(entry.localHeaderOffset, estimatedSpan)
        }
        if (buf.size < 30) error("ZIP 本地文件头读取不完整: ${entry.name}")

        val lfhSig = u32LE(buf, 0)
        if (lfhSig != 0x04034b50L) {
            error("无效的 ZIP 本地文件头签名: 0x${lfhSig.toString(16)}")
        }
        val nameLen = u16LE(buf, 26)
        val extraLen = u16LE(buf, 28)
        val payloadOffsetInBuf = 30 + nameLen + extraLen
        val compLen = entry.compressedSize.toInt()

        val compressedBytes = if (payloadOffsetInBuf + compLen <= buf.size) {
            buf.copyOfRange(payloadOffsetInBuf, payloadOffsetInBuf + compLen)
        } else {
            val exactPayloadOffset = entry.localHeaderOffset + payloadOffsetInBuf
            readMutex.withLock {
                source.readRange(exactPayloadOffset, compLen)
            }
        }

        when (entry.compressionMethod) {
            0 -> compressedBytes // STORED
            8 -> inflateRaw(compressedBytes, entry.uncompressedSize.toInt().coerceIn(0, 64 * 1024 * 1024)) // DEFLATED
            else -> error("不支持的 ZIP 压缩方式 (${entry.compressionMethod}): ${entry.name}")
        }
    }

    override fun close() {
        runCatching { source.close() }
    }

    companion object {
        private const val EOCD_SIG = 0x06054b50L
        private const val ZIP64_EOCD_LOCATOR_SIG = 0x07064b50L
        private const val ZIP64_EOCD_SIG = 0x06064b50L
        private const val CD_HEADER_SIG = 0x02014b50L

        suspend fun open(source: SeekableByteSource): RemoteSeekableZipReader = withContext(Dispatchers.IO) {
            val fileSize = source.size
            if (fileSize < 22L) error("文件过小，不是有效的 ZIP/CBZ 压缩包")

            val tailLen = minOf(fileSize, 65558L).toInt()
            val tailStart = fileSize - tailLen
            val tail = source.readRange(tailStart, tailLen)

            var eocdLocalPos = -1
            for (pos in (tail.size - 22) downTo 0) {
                if (tail[pos] == 0x50.toByte() &&
                    tail[pos + 1] == 0x4B.toByte() &&
                    tail[pos + 2] == 0x05.toByte() &&
                    tail[pos + 3] == 0x06.toByte()
                ) {
                    val commentLen = u16LE(tail, pos + 20)
                    if (pos + 22 + commentLen == tail.size) {
                        eocdLocalPos = pos
                        break
                    }
                }
            }
            if (eocdLocalPos < 0) error("未找到 ZIP 中央目录结束标记 (EOCD)")

            var cdSize = u32LE(tail, eocdLocalPos + 12)
            var cdOffset = u32LE(tail, eocdLocalPos + 16)
            val totalEntries16 = u16LE(tail, eocdLocalPos + 10)
            val eocdAbsOffset = tailStart + eocdLocalPos

            // Check ZIP64 if markers saturate 32-bit / 16-bit limits
            if (cdOffset == 0xFFFFFFFFL || cdSize == 0xFFFFFFFFL || totalEntries16 == 0xFFFF) {
                val locatorOffset = eocdAbsOffset - 20L
                if (locatorOffset >= 0L) {
                    val locBuf = if (locatorOffset >= tailStart) {
                        val locIdx = (locatorOffset - tailStart).toInt()
                        tail.copyOfRange(locIdx, locIdx + 20)
                    } else {
                        source.readRange(locatorOffset, 20)
                    }
                    if (locBuf.size == 20 && u32LE(locBuf, 0) == ZIP64_EOCD_LOCATOR_SIG) {
                        val zip64EocdOffset = u64LE(locBuf, 8)
                        val z64Buf = source.readRange(zip64EocdOffset, 56)
                        if (z64Buf.size >= 56 && u32LE(z64Buf, 0) == ZIP64_EOCD_SIG) {
                            cdSize = u64LE(z64Buf, 40)
                            cdOffset = u64LE(z64Buf, 48)
                        }
                    }
                }
            }

            if (cdSize <= 0L || cdSize > 64L * 1024 * 1024 || cdOffset < 0L || cdOffset + cdSize > fileSize) {
                error("ZIP 中央目录偏移异常: offset=$cdOffset, size=$cdSize, total=$fileSize")
            }

            val cdBuf = if (cdOffset >= tailStart && cdOffset + cdSize <= fileSize) {
                val startInTail = (cdOffset - tailStart).toInt()
                tail.copyOfRange(startInTail, startInTail + cdSize.toInt())
            } else {
                source.readRange(cdOffset, cdSize.toInt())
            }

            val entries = parseCentralDirectory(cdBuf)
            RemoteSeekableZipReader(source, entries)
        }

        private fun parseCentralDirectory(cd: ByteArray): List<RemoteZipEntry> {
            val result = ArrayList<RemoteZipEntry>(128)
            var pos = 0
            while (pos + 46 <= cd.size) {
                val sig = u32LE(cd, pos)
                if (sig != CD_HEADER_SIG) break

                val flags = u16LE(cd, pos + 8)
                val method = u16LE(cd, pos + 10)
                var compSize = u32LE(cd, pos + 20)
                var uncompSize = u32LE(cd, pos + 24)
                val nameLen = u16LE(cd, pos + 28)
                val extraLen = u16LE(cd, pos + 30)
                val commentLen = u16LE(cd, pos + 32)
                var localHeaderOffset = u32LE(cd, pos + 42)

                val nameStart = pos + 46
                val extraStart = nameStart + nameLen
                val nextEntry = extraStart + extraLen + commentLen
                if (nextEntry > cd.size) break

                val rawNameBytes = cd.copyOfRange(nameStart, nameStart + nameLen)
                val name = decodeEntryName(rawNameBytes, flags)

                // Handle ZIP64 extra field if needed
                if (extraLen >= 4 && (uncompSize == 0xFFFFFFFFL || compSize == 0xFFFFFFFFL || localHeaderOffset == 0xFFFFFFFFL)) {
                    var ep = extraStart
                    val extraEnd = extraStart + extraLen
                    while (ep + 4 <= extraEnd) {
                        val headerId = u16LE(cd, ep)
                        val dataSize = u16LE(cd, ep + 2)
                        val dataPos = ep + 4
                        if (dataPos + dataSize > extraEnd) break
                        if (headerId == 0x0001) {
                            var zp = dataPos
                            if (uncompSize == 0xFFFFFFFFL && zp + 8 <= dataPos + dataSize) {
                                uncompSize = u64LE(cd, zp)
                                zp += 8
                            }
                            if (compSize == 0xFFFFFFFFL && zp + 8 <= dataPos + dataSize) {
                                compSize = u64LE(cd, zp)
                                zp += 8
                            }
                            if (localHeaderOffset == 0xFFFFFFFFL && zp + 8 <= dataPos + dataSize) {
                                localHeaderOffset = u64LE(cd, zp)
                            }
                            break
                        }
                        ep = dataPos + dataSize
                    }
                }

                result.add(
                    RemoteZipEntry(
                        name = name,
                        compressedSize = compSize,
                        uncompressedSize = uncompSize,
                        compressionMethod = method,
                        localHeaderOffset = localHeaderOffset,
                        isDirectory = name.endsWith("/") || name.endsWith("\\"),
                        flags = flags
                    )
                )
                pos = nextEntry
            }
            return result
        }

        private fun decodeEntryName(bytes: ByteArray, flags: Int): String {
            if ((flags and 0x0800) != 0) {
                return String(bytes, Charsets.UTF_8)
            }
            val utf8 = String(bytes, Charsets.UTF_8)
            // If UTF-8 produced replacement character U+FFFD, try GBK/CP936 then Shift_JIS
            if (!utf8.contains('\uFFFD')) return utf8
            for (charsetName in listOf("GBK", "Shift_JIS", "ISO-8859-1")) {
                val cs = runCatching { Charset.forName(charsetName) }.getOrNull() ?: continue
                val decoded = String(bytes, cs)
                if (!decoded.contains('\uFFFD')) return decoded
            }
            return utf8
        }

        private fun inflateRaw(compressed: ByteArray, expectedSize: Int): ByteArray {
            val inflater = Inflater(true)
            return try {
                inflater.setInput(compressed)
                val out = ByteArrayOutputStream(expectedSize.coerceIn(4096, 1024 * 1024))
                val buf = ByteArray(16384)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count > 0) {
                        out.write(buf, 0, count)
                    } else if (inflater.needsInput() || inflater.needsDictionary()) {
                        break
                    }
                }
                out.toByteArray()
            } finally {
                inflater.end()
            }
        }

        private fun u16LE(b: ByteArray, o: Int): Int =
            (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

        private fun u32LE(b: ByteArray, o: Int): Long =
            (b[o].toLong() and 0xFF) or
                ((b[o + 1].toLong() and 0xFF) shl 8) or
                ((b[o + 2].toLong() and 0xFF) shl 16) or
                ((b[o + 3].toLong() and 0xFF) shl 24)

        private fun u64LE(b: ByteArray, o: Int): Long {
            val lo = u32LE(b, o)
            val hi = u32LE(b, o + 4)
            return lo or (hi shl 32)
        }
    }
}

/**
 * HTTP / WebDAV / OPDS Range-based SeekableByteSource supporting Basic & Digest auth.
 */
class HttpRangeSeekableByteSource private constructor(
    private val url: String,
    private val username: String,
    private val password: String,
    private val trustSelfSigned: Boolean,
    override val size: Long
) : SeekableByteSource {

    private val httpClient = NetworkHttpClient.clientWithBasicAuth(url, username, password, trustSelfSigned)

    override suspend fun readRange(offset: Long, length: Int): ByteArray = withContext(Dispatchers.IO) {
        if (length <= 0 || offset >= size) return@withContext ByteArray(0)
        val end = minOf(size - 1L, offset + length.toLong() - 1L)
        executeRangeGet(offset, end).bytes
    }

    private data class RangeResult(val bytes: ByteArray, val totalSize: Long)

    private fun executeRangeGet(start: Long, end: Long): RangeResult {
        fun buildReq(digestAuth: String? = null): Request {
            return Request.Builder()
                .url(url)
                .apply {
                    if (digestAuth != null) {
                        header("Authorization", digestAuth)
                    } else {
                        withOptionalBasicAuth(username, password)
                    }
                }
                .header("Range", "bytes=$start-$end")
                .header("Accept-Encoding", "identity")
                .get()
                .build()
        }

        httpClient.newCall(buildReq()).execute().use { initial ->
            val resp = if (
                initial.code == 401 &&
                initial.header("WWW-Authenticate")?.startsWith("Digest", ignoreCase = true) == true &&
                username.isNotBlank()
            ) {
                val challenge = initial.header("WWW-Authenticate").orEmpty()
                initial.close()
                val digest = NetworkHttpClient.buildDigestAuthHeader("GET", url, username, password, challenge)
                httpClient.newCall(buildReq(digest)).execute()
            } else {
                initial
            }

            resp.use { r ->
                if (r.code != 206) {
                    error("服务器不支持 Range 分段读取 (HTTP ${r.code})")
                }
                val contentRange = r.header("Content-Range").orEmpty()
                val total = contentRange.substringAfterLast('/').trim().toLongOrNull() ?: -1L
                val bytes = r.body?.bytes() ?: ByteArray(0)
                return RangeResult(bytes, total)
            }
        }
    }

    override fun close() = Unit

    companion object {
        suspend fun open(
            rawUrl: String,
            username: String,
            password: String,
            trustSelfSigned: Boolean,
            requireZipSignature: Boolean = true
        ): Result<HttpRangeSeekableByteSource> = withContext(Dispatchers.IO) {
            runCatching {
                val url = LanNetworkHelper.normalizeHttpUrl(rawUrl)
                val probeSource = HttpRangeSeekableByteSource(url, username, password, trustSelfSigned, Long.MAX_VALUE)
                val probe = probeSource.executeRangeGet(0L, 15L)
                if (probe.totalSize < 22L) {
                    error("无法获取远程文件大小或文件过小")
                }
                if (requireZipSignature) {
                    // Quick magic check: ZIP/CBZ files start with PK (0x50, 0x4B)
                    if (probe.bytes.size < 2 || probe.bytes[0] != 0x50.toByte() || probe.bytes[1] != 0x4B.toByte()) {
                        error("远程文件不是标准 ZIP/CBZ 格式")
                    }
                }
                HttpRangeSeekableByteSource(url, username, password, trustSelfSigned, probe.totalSize)
            }
        }
    }
}
