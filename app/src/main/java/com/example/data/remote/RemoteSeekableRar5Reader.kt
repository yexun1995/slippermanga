package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable

data class RemoteRar5Entry(
    val name: String,
    val dataOffset: Long,
    val packedSize: Long,
    val unpackedSize: Long,
    val compressionMethod: Int,
    val isSolid: Boolean,
    val isDirectory: Boolean,
    val isEncrypted: Boolean,
    val isSplit: Boolean
)

class Rar5EncryptedArchiveException(message: String) : IllegalStateException(message)
class Rar5UnsupportedFormatException(message: String) : IllegalStateException(message)

/**
 * Pure-Kotlin RAR 5.0 header indexer and zero-download STORED entry reader over [SeekableByteSource].
 *
 * - Walks ONLY block headers (`offset += headerSize + dataSize`), skipping image payloads completely.
 * - For non-solid STORED (`compressionMethod == 0`) RAR5 archives, reads individual pages on demand via
 *   single Range / SMB positional reads.
 * - For compressed or solid RAR5 archives, supplies exact entry count and sorted filenames up front so
 *   progressive native streaming extraction can start rendering Page 1 before the full download finishes.
 */
class RemoteSeekableRar5Reader private constructor(
    private val source: SeekableByteSource,
    val entries: List<RemoteRar5Entry>,
    val isSolidArchive: Boolean,
    val isMultiVolume: Boolean
) : Closeable {

    private val readMutex = Mutex()

    fun canRandomAccess(entry: RemoteRar5Entry): Boolean =
        !entry.isDirectory &&
            !entry.isEncrypted &&
            !entry.isSolid &&
            !entry.isSplit &&
            entry.compressionMethod == 0

    suspend fun readStoredEntryBytes(entry: RemoteRar5Entry): ByteArray = withContext(Dispatchers.IO) {
        if (!canRandomAccess(entry)) {
            error("条目 ${entry.name} 为压缩/固实或加密块，需通过流式解压管线读取")
        }
        if (entry.packedSize <= 0L) return@withContext ByteArray(0)
        val maxReadSize = 32L * 1024 * 1024
        if (entry.packedSize > maxReadSize) {
            error("单页图片体积过大 (${entry.packedSize} B): ${entry.name}")
        }
        readMutex.withLock {
            source.readRange(entry.dataOffset, entry.packedSize.toInt())
        }
    }

    override fun close() {
        runCatching { source.close() }
    }

    private class WindowedReader(private val source: SeekableByteSource) {
        private var winStart = -1L
        private var winData = ByteArray(0)

        suspend fun readAt(offset: Long, length: Int): ByteArray {
            if (length <= 0 || offset >= source.size) return ByteArray(0)
            val clampedLen = minOf(length.toLong(), source.size - offset).toInt()
            if (winStart >= 0L && offset >= winStart && offset + clampedLen <= winStart + winData.size) {
                val from = (offset - winStart).toInt()
                return winData.copyOfRange(from, from + clampedLen)
            }
            val fetchLen = minOf(maxOf(clampedLen, 4096).toLong(), source.size - offset).toInt()
            val fetched = source.readRange(offset, fetchLen)
            winStart = offset
            winData = fetched
            val actual = minOf(clampedLen, fetched.size)
            return if (actual == fetched.size) fetched else fetched.copyOfRange(0, actual)
        }
    }

    private data class VintResult(val value: Long, val nextPos: Int)

    companion object {
        private val RAR5_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        private val RAR4_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)

        private const val HEAD_MAIN = 1L
        private const val HEAD_FILE = 2L
        private const val HEAD_CRYPT = 4L
        private const val HEAD_ENDARC = 5L

        private const val HFL_EXTRA = 0x0001L
        private const val HFL_DATA = 0x0002L
        private const val HFL_SPLITBEFORE = 0x0008L
        private const val HFL_SPLITAFTER = 0x0010L

        private const val FHEXTRA_CRYPT = 0x01L

        fun isRar5Signature(bytes: ByteArray): Boolean {
            if (bytes.size < RAR5_SIGNATURE.size) return false
            for (i in RAR5_SIGNATURE.indices) {
                if (bytes[i] != RAR5_SIGNATURE[i]) return false
            }
            return true
        }

        fun isRar4Signature(bytes: ByteArray): Boolean {
            if (bytes.size < RAR4_SIGNATURE.size) return false
            for (i in RAR4_SIGNATURE.indices) {
                if (bytes[i] != RAR4_SIGNATURE[i]) return false
            }
            return true
        }

        suspend fun open(source: SeekableByteSource): RemoteSeekableRar5Reader = withContext(Dispatchers.IO) {
            val fileSize = source.size
            if (fileSize < 16L) {
                throw Rar5UnsupportedFormatException("文件过小，不是有效的 RAR5 归档")
            }

            val reader = WindowedReader(source)
            val sig = reader.readAt(0L, 8)
            if (isRar4Signature(sig)) {
                throw Rar5UnsupportedFormatException("检测到 RAR4 归档，跳过 RAR5 索引")
            }
            if (!isRar5Signature(sig)) {
                throw Rar5UnsupportedFormatException("文件头不是 RAR5 签名")
            }

            val entries = ArrayList<RemoteRar5Entry>(128)
            var isSolidArchive = false
            var isMultiVolume = false
            var offset = 8L
            var guardSteps = 0

            while (offset + 7L <= fileSize && guardSteps < 100_000) {
                guardSteps++
                // Read CRC32 (4B) + HeaderSize vint (up to 4B) + start of block
                val lead = reader.readAt(offset, 16)
                if (lead.size < 7) break

                val headerSizeVint = parseVint(lead, 4, lead.size)
                val headerSize = headerSizeVint.value
                if (headerSize <= 0L || headerSize > 2L * 1024 * 1024) {
                    error("RAR5 块头大小异常: $headerSize @ $offset")
                }

                val bodyStart = offset + headerSizeVint.nextPos
                val headerEnd = bodyStart + headerSize
                if (headerEnd > fileSize) break

                val hb = reader.readAt(bodyStart, headerSize.toInt())
                if (hb.size < headerSize.toInt()) break

                var pos = 0
                val typeV = parseVint(hb, pos, hb.size); val headerType = typeV.value; pos = typeV.nextPos
                val flagsV = parseVint(hb, pos, hb.size); val headerFlags = flagsV.value; pos = flagsV.nextPos

                val extraSize = if ((headerFlags and HFL_EXTRA) != 0L) {
                    val v = parseVint(hb, pos, hb.size); pos = v.nextPos; v.value
                } else 0L

                val dataSize = if ((headerFlags and HFL_DATA) != 0L) {
                    val v = parseVint(hb, pos, hb.size); pos = v.nextPos; v.value
                } else 0L

                if (dataSize < 0L || headerEnd + dataSize > fileSize) break
                val isSplit = (headerFlags and HFL_SPLITBEFORE) != 0L || (headerFlags and HFL_SPLITAFTER) != 0L
                if (isSplit) isMultiVolume = true

                when (headerType) {
                    HEAD_CRYPT -> {
                        throw Rar5EncryptedArchiveException("该 RAR5 归档已启用文件头加密，暂不支持无密码直接打开")
                    }
                    HEAD_MAIN -> {
                        val arcFlagsV = parseVint(hb, pos, hb.size)
                        val arcFlags = arcFlagsV.value
                        if ((arcFlags and 0x0001L) != 0L) isMultiVolume = true
                        if ((arcFlags and 0x0004L) != 0L) isSolidArchive = true
                    }
                    HEAD_FILE -> {
                        val fileFlagsV = parseVint(hb, pos, hb.size); val fileFlags = fileFlagsV.value; pos = fileFlagsV.nextPos
                        val unpackedV = parseVint(hb, pos, hb.size); val unpackedSize = unpackedV.value; pos = unpackedV.nextPos
                        val attrV = parseVint(hb, pos, hb.size); pos = attrV.nextPos

                        if ((fileFlags and 0x0002L) != 0L) pos += 4 // mtime uint32
                        if ((fileFlags and 0x0004L) != 0L) pos += 4 // data CRC32 uint32

                        if (pos >= hb.size) {
                            offset = headerEnd + dataSize
                            continue
                        }

                        val compV = parseVint(hb, pos, hb.size); val compInfo = compV.value; pos = compV.nextPos
                        val hostV = parseVint(hb, pos, hb.size); pos = hostV.nextPos
                        val nameLenV = parseVint(hb, pos, hb.size); val nameLen = nameLenV.value.toInt(); pos = nameLenV.nextPos

                        if (nameLen < 0 || pos + nameLen > hb.size) {
                            offset = headerEnd + dataSize
                            continue
                        }
                        val name = String(hb, pos, nameLen, Charsets.UTF_8)

                        val isEntryEncrypted = hasEncryptionExtraRecord(hb, hb.size - extraSize.toInt(), hb.size)
                        val isEntrySolid = isSolidArchive || (compInfo and 0x0040L) != 0L
                        val method = ((compInfo ushr 7) and 0x07L).toInt()
                        val isDir = (fileFlags and 0x0001L) != 0L

                        entries.add(
                            RemoteRar5Entry(
                                name = name,
                                dataOffset = headerEnd,
                                packedSize = dataSize,
                                unpackedSize = unpackedSize,
                                compressionMethod = method,
                                isSolid = isEntrySolid,
                                isDirectory = isDir,
                                isEncrypted = isEntryEncrypted,
                                isSplit = isSplit
                            )
                        )
                    }
                    HEAD_ENDARC -> {
                        break
                    }
                }

                offset = headerEnd + dataSize
            }

            RemoteSeekableRar5Reader(
                source = source,
                entries = entries,
                isSolidArchive = isSolidArchive,
                isMultiVolume = isMultiVolume
            )
        }

        private fun hasEncryptionExtraRecord(hb: ByteArray, extraStart: Int, extraEnd: Int): Boolean {
            if (extraStart < 0 || extraStart >= extraEnd || extraEnd > hb.size) return false
            var p = extraStart
            while (p < extraEnd) {
                val recSizeV = runCatching { parseVint(hb, p, extraEnd) }.getOrNull() ?: break
                val recSize = recSizeV.value
                val bodyStart = recSizeV.nextPos
                if (recSize <= 0L || bodyStart + recSize > extraEnd) break
                val recTypeV = runCatching { parseVint(hb, bodyStart, (bodyStart + recSize).toInt()) }.getOrNull() ?: break
                if (recTypeV.value == FHEXTRA_CRYPT) return true
                p = (bodyStart + recSize).toInt()
            }
            return false
        }

        private fun parseVint(buf: ByteArray, startPos: Int, end: Int): VintResult {
            var pos = startPos
            var value = 0L
            var shift = 0
            var count = 0
            while (pos < end && count < 10) {
                val b = buf[pos++].toInt() and 0xFF
                value = value or ((b.toLong() and 0x7FL) shl shift)
                if ((b and 0x80) == 0) {
                    return VintResult(value, pos)
                }
                shift += 7
                count++
            }
            error("无效的 RAR5 VINT 编码 (start=$startPos, end=$end)")
        }
    }
}
