package com.example.data.cache

import android.os.ParcelFileDescriptor
import com.example.util.NaturalSort
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Native RAR (RAR4 & RAR5) archive extractor powered by `me.zhanghai.android.libarchive`.
 *
 * Uses `Archive.readOpenFd` + `Archive.readDataIntoFd` for local/cached files (zero extra Java heap
 * copies) and `Archive.readOpen` callback streams for progressive `STREAM_PREFETCH` extraction.
 */
object LibarchiveRarExtractor {

    @Volatile
    private var nativeChecked = false

    @Volatile
    private var nativeAvailable = false

    fun isAvailable(): Boolean {
        if (nativeChecked) return nativeAvailable
        val ok = runCatching {
            val ptr = Archive.readNew()
            Archive.readFree(ptr)
            true
        }.getOrDefault(false)
        nativeAvailable = ok
        nativeChecked = true
        return ok
    }

    /**
     * Extracts all image entries from a local/cached RAR archive file into [pagesDir].
     * Returns pairs of `(entryName, extractedFile)` sorted naturally by [NaturalSort].
     */
    fun extractAllToDir(
        archiveFile: File,
        pagesDir: File,
        onProgress: (extractedCount: Int) -> Unit = {}
    ): List<Pair<String, File>> {
        if (!archiveFile.exists() || archiveFile.length() == 0L) {
            error("归档文件不存在或为空: ${archiveFile.name}")
        }
        pagesDir.mkdirs()

        val extracted = mutableListOf<Pair<String, File>>()
        var archive = 0L
        var sawEncryptedImage = false

        val pfd = ParcelFileDescriptor.open(archiveFile, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            archive = Archive.readNew()
            configureArchiveReader(archive)
            Archive.readOpenFd(archive, pfd.fd, 32768L)

            var idx = 0
            while (true) {
                val entry = Archive.readNextHeader(archive)
                if (entry == 0L) break

                val name = readEntryPath(entry)
                val isDir = ArchiveEntry.filetype(entry) == ArchiveEntry.AE_IFDIR
                if (isDir || !NaturalSort.isImageFile(name)) {
                    runCatching { Archive.readDataSkip(archive) }
                    continue
                }
                if (ArchiveEntry.isEncrypted(entry)) {
                    sawEncryptedImage = true
                    runCatching { Archive.readDataSkip(archive) }
                    continue
                }

                val outFile = File(pagesDir, "rar5_entry_${idx.toString().padStart(5, '0')}.img")
                val tmpFile = File(pagesDir, "${outFile.name}.part")
                extractCurrentEntryToFile(archive, tmpFile, outFile)

                if (outFile.exists() && outFile.length() > 0L) {
                    extracted.add(name to outFile)
                    idx++
                    if (idx == 1 || idx % 6 == 0) {
                        onProgress(idx)
                    }
                }
            }
        } finally {
            if (archive != 0L) {
                runCatching { Archive.readClose(archive) }
                runCatching { Archive.readFree(archive) }
            }
            runCatching { pfd.close() }
        }

        if (extracted.isEmpty()) {
            if (sawEncryptedImage) {
                error("该 RAR/CBR 归档已加密，暂不支持无密码直接阅读")
            }
            error("归档内未找到可读取的图片页面")
        }
        return extracted.sortedWith { a, b -> NaturalSort.compare(a.first, b.first) }
    }

    /**
     * Extracts the natural-first image entry bytes for thumbnail/cover generation without
     * unpacking all remaining pages to permanent cache.
     */
    fun extractCoverBytes(archiveFile: File, tempWorkDir: File): ByteArray? {
        if (!archiveFile.exists() || archiveFile.length() == 0L) return null
        tempWorkDir.mkdirs()

        var archive = 0L
        var bestName: String? = null
        var bestTempFile: File? = null
        val pfd = ParcelFileDescriptor.open(archiveFile, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            archive = Archive.readNew()
            configureArchiveReader(archive)
            Archive.readOpenFd(archive, pfd.fd, 32768L)

            var scannedImages = 0
            while (scannedImages < 36) {
                val entry = Archive.readNextHeader(archive)
                if (entry == 0L) break

                val name = readEntryPath(entry)
                val isDir = ArchiveEntry.filetype(entry) == ArchiveEntry.AE_IFDIR
                if (isDir || !NaturalSort.isImageFile(name) || ArchiveEntry.isEncrypted(entry)) {
                    runCatching { Archive.readDataSkip(archive) }
                    continue
                }

                if (bestName == null || NaturalSort.compare(name, bestName) < 0) {
                    val candidateTmp = File(tempWorkDir, "rar5_cov_${System.nanoTime()}.tmp")
                    val candidatePart = File(tempWorkDir, "${candidateTmp.name}.part")
                    extractCurrentEntryToFile(archive, candidatePart, candidateTmp)
                    if (candidateTmp.exists() && candidateTmp.length() > 0L) {
                        bestTempFile?.delete()
                        bestTempFile = candidateTmp
                        bestName = name
                    } else {
                        candidateTmp.delete()
                    }
                } else {
                    runCatching { Archive.readDataSkip(archive) }
                }
                scannedImages++
            }
            return bestTempFile?.takeIf { it.exists() && it.length() > 0L }?.readBytes()
        } finally {
            bestTempFile?.delete()
            if (archive != 0L) {
                runCatching { Archive.readClose(archive) }
                runCatching { Archive.readFree(archive) }
            }
            runCatching { pfd.close() }
        }
    }

    /**
     * Streams archive bytes sequentially from [inputStream] through libarchive and emits
     * extracted image pages via [onImageEntry] immediately as each entry completes.
     * Useful for progressive `STREAM_PREFETCH` of compressed/solid RAR5 archives.
     */
    fun streamExtractFromInputStream(
        inputStream: InputStream,
        tempWorkDir: File,
        isCancelled: () -> Boolean,
        onImageEntry: (entryName: String, extractedTempFile: File) -> Unit
    ): Int {
        tempWorkDir.mkdirs()
        val state = StreamCallbackState(inputStream, isCancelled)
        var archive = 0L
        var count = 0
        var sawEncryptedImage = false

        try {
            archive = Archive.readNew()
            configureArchiveReader(archive)
            Archive.readOpen(
                archive,
                state,
                Archive.OpenCallback { _, _ -> },
                Archive.ReadCallback { _, cbState -> cbState.readNextChunk() },
                Archive.CloseCallback { _, cbState -> cbState.closeStream() }
            )

            var seq = 0
            while (!isCancelled()) {
                val entry = Archive.readNextHeader(archive)
                if (entry == 0L) break

                val name = readEntryPath(entry)
                val isDir = ArchiveEntry.filetype(entry) == ArchiveEntry.AE_IFDIR
                if (isDir || !NaturalSort.isImageFile(name)) {
                    runCatching { Archive.readDataSkip(archive) }
                    continue
                }
                if (ArchiveEntry.isEncrypted(entry)) {
                    sawEncryptedImage = true
                    runCatching { Archive.readDataSkip(archive) }
                    continue
                }

                val outFile = File(tempWorkDir, "rar5_stream_${seq.toString().padStart(5, '0')}_${System.nanoTime()}.img")
                val tmpFile = File(tempWorkDir, "${outFile.name}.part")
                extractCurrentEntryToFile(archive, tmpFile, outFile)
                seq++
                if (outFile.exists() && outFile.length() > 0L) {
                    count++
                    onImageEntry(name, outFile)
                } else {
                    outFile.delete()
                }
            }
        } finally {
            state.closeStream()
            if (archive != 0L) {
                runCatching { Archive.readClose(archive) }
                runCatching { Archive.readFree(archive) }
            }
        }

        if (count == 0 && !isCancelled() && sawEncryptedImage) {
            error("该 RAR/CBR 归档已加密，暂不支持无密码直接阅读")
        }
        return count
    }

    /**
     * Reads current archive entry directly into [outFile] using POSIX fd copy inside native code.
     */
    private fun extractCurrentEntryToFile(archive: Long, tmpFile: File, outFile: File) {
        tmpFile.delete()
        val outPfd = ParcelFileDescriptor.open(
            tmpFile,
            ParcelFileDescriptor.MODE_CREATE or
                ParcelFileDescriptor.MODE_WRITE_ONLY or
                ParcelFileDescriptor.MODE_TRUNCATE
        )
        try {
            Archive.readDataIntoFd(archive, outPfd.fd)
        } catch (t: Throwable) {
            runCatching { outPfd.close() }
            tmpFile.delete()
            throw t
        }
        outPfd.close()

        if (tmpFile.exists() && tmpFile.length() > 0L) {
            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
        } else {
            tmpFile.delete()
        }
    }

    /**
     * Reads current entry into a ByteArray via direct ByteBuffer (for callers needing in-memory bytes).
     */
    @Suppress("unused")
    private fun readCurrentEntryBytes(archive: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val directBuf = ByteBuffer.allocateDirect(64 * 1024)
        val scratch = ByteArray(64 * 1024)
        while (true) {
            directBuf.clear()
            Archive.readData(archive, directBuf)
            val bytesRead = directBuf.position()
            if (bytesRead <= 0) break
            directBuf.flip()
            directBuf.get(scratch, 0, bytesRead)
            baos.write(scratch, 0, bytesRead)
        }
        return baos.toByteArray()
    }

    private fun configureArchiveReader(archive: Long) {
        Archive.readSupportFilterAll(archive)
        Archive.readSupportFormatAll(archive)
        runCatching { Archive.setCharset(archive, "UTF-8".toByteArray(Charsets.UTF_8)) }
    }

    private fun readEntryPath(entry: Long): String {
        val utf8 = ArchiveEntry.pathnameUtf8(entry)
        if (!utf8.isNullOrBlank()) return utf8
        val raw = ArchiveEntry.pathname(entry) ?: return ""
        val decodedUtf8 = String(raw, Charsets.UTF_8)
        if (!decodedUtf8.contains('\uFFFD')) return decodedUtf8
        for (csName in listOf("GBK", "Shift_JIS", "ISO-8859-1")) {
            val cs = runCatching { Charset.forName(csName) }.getOrNull() ?: continue
            val candidate = String(raw, cs)
            if (!candidate.contains('\uFFFD')) return candidate
        }
        return decodedUtf8
    }

    private class StreamCallbackState(
        private val inputStream: InputStream,
        private val isCancelled: () -> Boolean
    ) {
        private val byteArray = ByteArray(65536)
        private val buffer: ByteBuffer = ByteBuffer.wrap(byteArray)

        fun readNextChunk(): ByteBuffer? {
            if (isCancelled()) return null
            val n = inputStream.read(byteArray, 0, byteArray.size)
            if (n <= 0) return null
            buffer.position(0)
            buffer.limit(n)
            return buffer
        }

        fun closeStream() {
            runCatching { inputStream.close() }
        }
    }
}

/**
 * Thread-safe tailing [InputStream] backed by a growing `.part` file being written concurrently
 * by a network downloader. Enables libarchive to unpack Page 1 immediately as the first ~1–2 MB
 * arrives over SMB/WebDAV/HTTP/OPDS/FTP while the rest of the archive caches in the background.
 */
class ProgressiveArchiveTailStream(
    private val partFile: File,
    private val finalFile: File
) : InputStream() {

    private val lock = ReentrantLock()
    private val dataAvailable = lock.newCondition()

    private var availableBytes: Long = 0L
    private var completed: Boolean = false
    private var failure: Throwable? = null
    private var aborted: Boolean = false

    private var readOffset: Long = 0L
    private var raf: java.io.RandomAccessFile? = null
    private var openedFinalFile = false

    fun onBytesWritten(totalWritten: Long) {
        lock.withLock {
            if (totalWritten > availableBytes) {
                availableBytes = totalWritten
                dataAvailable.signalAll()
            }
        }
    }

    fun onCompleted(resolvedFinalFile: File) {
        lock.withLock {
            availableBytes = maxOf(availableBytes, resolvedFinalFile.length())
            completed = true
            dataAvailable.signalAll()
        }
    }

    fun onFailed(t: Throwable) {
        lock.withLock {
            failure = t
            completed = true
            dataAvailable.signalAll()
        }
    }

    fun abort() {
        lock.withLock {
            aborted = true
            completed = true
            dataAvailable.signalAll()
        }
    }

    override fun read(): Int {
        val single = ByteArray(1)
        val n = read(single, 0, 1)
        return if (n <= 0) -1 else single[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (true) {
            val bytesReady: Long
            var isDone: Boolean
            var err: Throwable?
            lock.withLock {
                while (!aborted && !completed && readOffset >= availableBytes) {
                    dataAvailable.await()
                }
                if (aborted) return -1
                err = failure
                bytesReady = availableBytes
                isDone = completed
            }

            if (err != null && readOffset >= bytesReady) {
                throw java.io.IOException(err.message ?: "流式下载中断", err)
            }
            if (isDone && readOffset >= bytesReady) {
                return -1
            }

            val handle = ensureOpenHandle(isDone)
            if (handle == null) {
                if (isDone) return -1
                continue
            }
            val toRead = minOf(len.toLong(), bytesReady - readOffset).toInt().coerceAtLeast(1)
            handle.seek(readOffset)
            val n = handle.read(b, off, toRead)
            if (n > 0) {
                readOffset += n
                return n
            }
            if (isDone && readOffset >= bytesReady) return -1
        }
    }

    private fun ensureOpenHandle(isDone: Boolean): java.io.RandomAccessFile? {
        if (isDone && !openedFinalFile && finalFile.exists()) {
            runCatching { raf?.close() }
            raf = java.io.RandomAccessFile(finalFile, "r")
            openedFinalFile = true
            return raf
        }
        raf?.let { return it }
        val candidate = when {
            finalFile.exists() -> {
                openedFinalFile = true
                finalFile
            }
            partFile.exists() -> partFile
            else -> return null
        }
        raf = java.io.RandomAccessFile(candidate, "r")
        return raf
    }

    override fun close() {
        abort()
        runCatching { raf?.close() }
        raf = null
    }
}
