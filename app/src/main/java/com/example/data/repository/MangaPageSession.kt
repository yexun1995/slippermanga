package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.ui.components.AnimatedImageCompat
import com.example.util.GifFrameInspector
import com.example.data.cache.CacheManager
import com.example.data.cache.CoverGenerator
import com.example.data.cache.LibarchiveRarExtractor
import com.example.data.cache.ProgressiveArchiveTailStream
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.model.MangaFormat
import com.example.data.model.NetworkLoadMode
import com.example.data.model.PdfRenderQuality
import com.example.data.model.SourceProtocol
import com.example.data.model.detectArchiveFormat
import com.example.data.remote.FtpAndHttpClient
import com.example.data.remote.HttpRangeSeekableByteSource
import com.example.data.remote.LanNetworkHelper
import com.example.data.remote.LanraragiClient
import com.example.data.remote.NetworkHttpClient
import com.example.data.remote.NetworkHttpClient.withOptionalBasicAuth
import com.example.data.remote.OpdsClient
import com.example.data.remote.Rar5EncryptedArchiveException
import com.example.data.remote.RemoteRar5Entry
import com.example.data.remote.RemoteSeekableRar5Reader
import com.example.data.remote.RemoteSeekableZipReader
import com.example.data.remote.RemoteZipEntry
import com.example.data.remote.SeekableByteSource
import com.example.data.remote.SmbMangaClient
import com.example.data.remote.WebDavClient
import com.example.util.NaturalSort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

sealed interface SessionInitProgress {
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long, val label: String) : SessionInitProgress
    data class Preparing(val message: String) : SessionInitProgress
}

sealed interface LoadedPageContent {
    data class StaticBitmap(val bitmap: Bitmap) : LoadedPageContent
    data class AnimatedGif(
        val file: File? = null,
        val uri: Uri? = null,
        val width: Int,
        val height: Int
    ) : LoadedPageContent
}

class MangaPageSession(
    private val context: Context,
    val manga: MangaItemEntity,
    val source: LibrarySourceEntity?,
    val loadMode: NetworkLoadMode,
    private val prefetchCount: Int,
    initialPdfQuality: PdfRenderQuality,
    private val cacheManager: CacheManager,
    private val lanraragiClient: LanraragiClient,
    private val webDavClient: WebDavClient,
    private val smbClient: SmbMangaClient,
    private val ftpAndHttpClient: FtpAndHttpClient,
    private val opdsClient: OpdsClient
) {
    private val initMutex = Mutex()
    private val pageMutex = Mutex()
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pdfQuality: PdfRenderQuality = initialPdfQuality

    private var pageDescriptors: List<PageDescriptor> = emptyList()
    private var localZipFile: ZipFile? = null
    private var remoteZipReader: RemoteSeekableZipReader? = null
    private var remoteRar5Reader: RemoteSeekableRar5Reader? = null
    private var progressiveTailStream: ProgressiveArchiveTailStream? = null
    private val progressivePageSignals = ConcurrentHashMap<Int, CompletableDeferred<File>>()
    private val progressiveJobs = mutableListOf<Job>()
    private var pdfFileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var initialized = false

    @Volatile
    private var closed = false

    @Volatile
    private var prefetchAnchor = 0
    private var prefetchLoopJob: Job? = null
    private val prefetchSignal = Channel<Unit>(Channel.CONFLATED)

    private val inFlightLock = Any()
    private val inFlightPageDownloads = ConcurrentHashMap<Int, Deferred<File>>()

    sealed interface PageDescriptor {
        data class ZipEntryPage(val entryName: String) : PageDescriptor
        data class RemoteZipPage(val entry: RemoteZipEntry) : PageDescriptor
        data class RemoteRar5Page(val entry: RemoteRar5Entry) : PageDescriptor
        data class ProgressiveRar5Page(val pageIndex: Int) : PageDescriptor
        data class CachedFilePage(val file: File) : PageDescriptor
        data class PdfPage(val pageIndex: Int) : PageDescriptor
        data class LocalUriPage(val uri: Uri) : PageDescriptor
        data class LanraragiPage(val pagePath: String) : PageDescriptor
        data class RemoteImagePage(val pathOrUrl: String) : PageDescriptor
    }

    val pageCount: Int get() = pageDescriptors.size

    fun updatePdfQuality(quality: PdfRenderQuality) {
        pdfQuality = quality
    }

    suspend fun initialize(
        onProgress: (SessionInitProgress) -> Unit
    ): Result<Int> = initMutex.withLock {
        if (initialized) return@withLock Result.success(pageDescriptors.size)

        runCatching {
            withContext(Dispatchers.IO) {
                when (manga.format) {
                    MangaFormat.BUNDLED_DEMO -> {
                        error("示例漫画已移除，请从本地或网络目录选择漫画打开")
                    }
                    MangaFormat.LANRARAGI_ARCHIVE -> {
                        val src = source ?: error("未找到 LANraragi 服务器配置")
                        if (loadMode == NetworkLoadMode.DOWNLOAD_FULL) {
                            val archiveFile = cacheManager.getArchiveCacheFile(manga.id, "cbz")
                            if (!archiveFile.exists() || archiveFile.length() == 0L) {
                                onProgress(SessionInitProgress.Downloading(0L, -1L, "正在完整下载归档..."))
                                lanraragiClient.downloadFullArchive(
                                    baseUrl = src.baseUrl,
                                    apiKey = src.secretCredential,
                                    arcId = manga.remoteUriOrPath,
                                    destFile = archiveFile,
                                    trustSelfSigned = src.trustSelfSignedCert
                                ) { dl, total ->
                                    onProgress(SessionInitProgress.Downloading(dl, total, "正在下载完整漫画文件..."))
                                }.getOrThrow()
                            }
                            openArchiveByFileHeaderOrFormat(archiveFile, MangaFormat.CBZ_ZIP, onProgress)
                        } else {
                            onProgress(SessionInitProgress.Preparing("正在获取 LANraragi 页面索引..."))
                            val pages = lanraragiClient.fetchArchiveFiles(
                                baseUrl = src.baseUrl,
                                apiKey = src.secretCredential,
                                arcId = manga.remoteUriOrPath,
                                trustSelfSigned = src.trustSelfSignedCert
                            ).getOrThrow()
                            pageDescriptors = pages.map { PageDescriptor.LanraragiPage(it) }
                        }
                    }
                    MangaFormat.FOLDER_IMAGES -> {
                        if (source?.protocol == SourceProtocol.LOCAL_SAF) {
                            val imgs = com.example.data.remote.LocalSafScanner
                                .listDirectChildrenFast(context, Uri.parse(manga.remoteUriOrPath))
                                .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
                            pageDescriptors = imgs.map { PageDescriptor.LocalUriPage(Uri.parse(it.fullPathOrUrl)) }
                        } else {
                            onProgress(SessionInitProgress.Preparing("正在读取局域网图片目录..."))
                            val items = listRemoteDir(manga.remoteUriOrPath)
                            val imgs = items.filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
                            pageDescriptors = imgs.map { PageDescriptor.RemoteImagePage(it.fullPathOrUrl) }
                            if (loadMode == NetworkLoadMode.DOWNLOAD_FULL) {
                                imgs.forEachIndexed { idx, img ->
                                    onProgress(
                                        SessionInitProgress.Downloading(
                                            idx.toLong(),
                                            imgs.size.toLong(),
                                            "正在完整缓存第 ${idx + 1}/${imgs.size} 页"
                                        )
                                    )
                                    ensureStreamPageCached(idx, PageDescriptor.RemoteImagePage(img.fullPathOrUrl))
                                }
                            }
                        }
                    }
                    MangaFormat.CBZ_ZIP, MangaFormat.RAR_CBR, MangaFormat.SEVENZ_CB7, MangaFormat.OPDS_ENTRY -> {
                        val effectiveFormat = if (manga.format == MangaFormat.OPDS_ENTRY) {
                            detectArchiveFormat(manga.remoteUriOrPath)
                        } else {
                            manga.format
                        }
                        val defaultExt = when (effectiveFormat) {
                            MangaFormat.PDF -> "pdf"
                            MangaFormat.RAR_CBR -> "cbr"
                            MangaFormat.SEVENZ_CB7 -> "cb7"
                            else -> "cbz"
                        }
                        val cachedFile = cacheManager.getArchiveCacheFile(manga.id, defaultExt)
                        val isRangeCapableProtocol = source?.protocol in setOf(
                            SourceProtocol.SMB,
                            SourceProtocol.WEBDAV,
                            SourceProtocol.OPDS,
                            SourceProtocol.HTTP_INDEX
                        )
                        val canTryStreamRemote = loadMode == NetworkLoadMode.STREAM_PREFETCH &&
                            isRangeCapableProtocol &&
                            !(cachedFile.exists() && cachedFile.length() > 0L)

                        var openedRemoteStream = false
                        if (canTryStreamRemote && (effectiveFormat == MangaFormat.CBZ_ZIP || manga.format == MangaFormat.OPDS_ENTRY)) {
                            onProgress(SessionInitProgress.Preparing("正在读取压缩包索引 (边看边缓存模式)..."))
                            openedRemoteStream = tryOpenRemoteSeekableZip()
                        }
                        if (!openedRemoteStream && canTryStreamRemote && (effectiveFormat == MangaFormat.RAR_CBR || manga.format == MangaFormat.OPDS_ENTRY)) {
                            onProgress(SessionInitProgress.Preparing("正在索引 RAR5 漫画结构 (边看边缓存模式)..."))
                            openedRemoteStream = tryOpenRemoteSeekableRar5(cachedFile, onProgress)
                        }

                        if (!openedRemoteStream) {
                            val file = prepareLocalOrRemoteArchiveFile(defaultExt, onProgress)
                            val resolvedFile = if (manga.format == MangaFormat.OPDS_ENTRY) {
                                resolveOpdsManifestFileIfNeeded(file, defaultExt, onProgress)
                            } else {
                                file
                            }
                            openArchiveByFileHeaderOrFormat(resolvedFile, effectiveFormat, onProgress)
                        }
                    }
                    MangaFormat.PDF -> {
                        if (source?.protocol == SourceProtocol.LOCAL_SAF) {
                            val uri = Uri.parse(manga.remoteUriOrPath)
                            pdfFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
                                ?: error("无法打开本地 PDF")
                            pdfRenderer = PdfRenderer(pdfFileDescriptor!!)
                            pageDescriptors = (0 until (pdfRenderer?.pageCount ?: 0)).map { PageDescriptor.PdfPage(it) }
                        } else {
                            val cachedFile = cacheManager.getArchiveCacheFile(manga.id, "pdf")
                            if (!cachedFile.exists() || cachedFile.length() == 0L) {
                                onProgress(SessionInitProgress.Downloading(0L, manga.fileSizeBytes, "正在缓存 PDF 文件..."))
                                downloadRemoteArchive(cachedFile, onProgress)
                            }
                            openPdfFile(cachedFile)
                        }
                    }
                }
                initialized = true
                pageDescriptors.size
            }
        }
    }

    private suspend fun openRemoteSeekableSource(requireZipSignature: Boolean): SeekableByteSource? {
        val src = source ?: return null
        val sourceRes = when (src.protocol) {
            SourceProtocol.SMB -> smbClient.openSeekableSource(
                src.host, src.port, src.shareName, manga.remoteUriOrPath,
                src.username, src.secretCredential, src.smbDialect
            )
            SourceProtocol.WEBDAV, SourceProtocol.OPDS, SourceProtocol.HTTP_INDEX ->
                HttpRangeSeekableByteSource.open(
                    manga.remoteUriOrPath,
                    src.username,
                    src.secretCredential,
                    src.trustSelfSignedCert,
                    requireZipSignature = requireZipSignature
                )
            else -> return null
        }
        return sourceRes.getOrNull()
    }

    private suspend fun tryOpenRemoteSeekableZip(): Boolean {
        var seekableSource: SeekableByteSource? = null
        var reader: RemoteSeekableZipReader? = null
        return try {
            seekableSource = openRemoteSeekableSource(requireZipSignature = true) ?: return false
            reader = RemoteSeekableZipReader.open(seekableSource)
            val imageEntries = reader.entries
                .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) && (it.flags and 0x0001) == 0 }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
            if (imageEntries.isEmpty()) {
                reader.close()
                return false
            }
            remoteZipReader = reader
            pageDescriptors = imageEntries.map { PageDescriptor.RemoteZipPage(it) }
            true
        } catch (_: Throwable) {
            runCatching { reader?.close() }
            if (reader == null) runCatching { seekableSource?.close() }
            false
        }
    }

    private suspend fun tryOpenRemoteSeekableRar5(
        destArchiveFile: File,
        onProgress: (SessionInitProgress) -> Unit
    ): Boolean {
        var seekableSource: SeekableByteSource? = null
        var reader: RemoteSeekableRar5Reader? = null
        return try {
            seekableSource = openRemoteSeekableSource(requireZipSignature = false) ?: return false
            reader = RemoteSeekableRar5Reader.open(seekableSource)
            val allImages = reader.entries
                .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
            if (allImages.isEmpty()) {
                reader.close()
                return false
            }
            val readableImages = allImages.filter { !it.isEncrypted }
            if (readableImages.isEmpty()) {
                reader.close()
                throw Rar5EncryptedArchiveException("该 RAR5 归档已加密，暂不支持无密码打开")
            }

            if (readableImages.all { reader.canRandomAccess(it) }) {
                remoteRar5Reader = reader
                pageDescriptors = readableImages.map { PageDescriptor.RemoteRar5Page(it) }
                return true
            }

            // Compressed or solid RAR5: close header-probe source and start progressive streaming + native decode
            reader.close()
            reader = null
            seekableSource = null
            if (!LibarchiveRarExtractor.isAvailable()) {
                return false
            }
            onProgress(SessionInitProgress.Preparing("正在启动 RAR5 边下边解流式会话..."))
            startProgressiveRar5Stream(destArchiveFile, readableImages)
            pageDescriptors = readableImages.indices.map { PageDescriptor.ProgressiveRar5Page(it) }
            true
        } catch (e: Rar5EncryptedArchiveException) {
            runCatching { reader?.close() }
            if (reader == null) runCatching { seekableSource?.close() }
            throw e
        } catch (_: Throwable) {
            runCatching { reader?.close() }
            if (reader == null) runCatching { seekableSource?.close() }
            false
        }
    }

    private fun startProgressiveRar5Stream(
        destArchiveFile: File,
        sortedImages: List<RemoteRar5Entry>
    ) {
        destArchiveFile.parentFile?.mkdirs()
        val partFile = File(destArchiveFile.parentFile, "${destArchiveFile.name}.part")
        partFile.delete()

        val pagesDir = cacheManager.getMangaPageCacheDir(manga.id)
        val tail = ProgressiveArchiveTailStream(partFile, destArchiveFile)
        progressiveTailStream = tail

        val pendingSignals = ConcurrentHashMap<Int, CompletableDeferred<File>>()
        val nameQueues = HashMap<String, ArrayDeque<Int>>()
        sortedImages.forEachIndexed { idx, entry ->
            val cached = cacheManager.getCachedPageFile(manga.id, idx)
            val signal = CompletableDeferred<File>()
            if (cached.exists() && cached.length() > 0L) {
                signal.complete(cached)
            }
            pendingSignals[idx] = signal
            progressivePageSignals[idx] = signal
            val norm = entry.name.replace('\\', '/').trimStart('/')
            nameQueues.getOrPut(norm) { ArrayDeque() }.addLast(idx)
        }

        val dlJob = sessionScope.launch {
            try {
                downloadRemoteArchive(destArchiveFile) { progress ->
                    if (closed) throw CancellationException("会话已关闭")
                    if (progress is SessionInitProgress.Downloading) {
                        tail.onBytesWritten(progress.downloadedBytes)
                    }
                }
                tail.onCompleted(destArchiveFile)
            } catch (t: Throwable) {
                partFile.delete()
                tail.onFailed(t)
            }
        }

        val extractJob = sessionScope.launch {
            try {
                LibarchiveRarExtractor.streamExtractFromInputStream(
                    inputStream = tail,
                    tempWorkDir = pagesDir,
                    isCancelled = { closed }
                ) { entryName, tmpExtracted ->
                    val norm = entryName.replace('\\', '/').trimStart('/')
                    val pageIdx = nameQueues[norm]?.removeFirstOrNull()
                    if (pageIdx == null) {
                        tmpExtracted.delete()
                        return@streamExtractFromInputStream
                    }
                    val targetPageFile = cacheManager.getCachedPageFile(manga.id, pageIdx)
                    if (targetPageFile.exists() && targetPageFile.length() > 0L) {
                        tmpExtracted.delete()
                        pendingSignals[pageIdx]?.complete(targetPageFile)
                        return@streamExtractFromInputStream
                    }
                    if (!tmpExtracted.renameTo(targetPageFile)) {
                        tmpExtracted.copyTo(targetPageFile, overwrite = true)
                        tmpExtracted.delete()
                    }
                    pendingSignals[pageIdx]?.complete(targetPageFile)
                }
                val eofErr = IllegalStateException("RAR5 流式解包提前结束")
                pendingSignals.values.forEach { sig ->
                    if (!sig.isCompleted) sig.completeExceptionally(eofErr)
                }
            } catch (t: Throwable) {
                pendingSignals.values.forEach { sig ->
                    if (!sig.isCompleted) sig.completeExceptionally(t)
                }
            }
        }
        progressiveJobs.add(dlJob)
        progressiveJobs.add(extractJob)
    }

    private suspend fun prepareLocalOrRemoteArchiveFile(
        ext: String,
        onProgress: (SessionInitProgress) -> Unit
    ): File {
        val cachedFile = cacheManager.getArchiveCacheFile(manga.id, ext)
        if (cachedFile.exists() && cachedFile.length() > 0L) {
            cachedFile.setLastModified(System.currentTimeMillis())
            return cachedFile
        }
        if (source?.protocol == SourceProtocol.LOCAL_SAF) {
            onProgress(SessionInitProgress.Preparing("正在读取本地归档文件..."))
            val uri = Uri.parse(manga.remoteUriOrPath)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cachedFile).use { out -> input.copyTo(out) }
            } ?: error("无法读取本地文件")
        } else {
            val label = if (loadMode == NetworkLoadMode.STREAM_PREFETCH) {
                "正在拉取归档文件..."
            } else {
                "正在下载完整漫画归档..."
            }
            onProgress(SessionInitProgress.Downloading(0L, manga.fileSizeBytes, label))
            downloadRemoteArchive(cachedFile, onProgress)
        }
        return cachedFile
    }

    private suspend fun resolveOpdsManifestFileIfNeeded(
        file: File,
        defaultExt: String,
        onProgress: (SessionInitProgress) -> Unit
    ): File {
        if (!file.exists() || file.length() <= 0L || file.length() > 1024L * 1024L) return file
        val head = ByteArray(16)
        val readCount = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (readCount <= 0) return file
        val preview = String(head, 0, readCount).trimStart()
        if (!preview.startsWith("{")) return file

        val rawJson = runCatching { file.readText() }.getOrNull() ?: return file
        val parsed = runCatching {
            OpdsClient.parseFeedForTest(
                baseUrl = manga.remoteUriOrPath,
                contentType = "application/opds-publication+json",
                body = rawJson
            )
        }.getOrNull() ?: return file

        val resolvedUrl = parsed.entries
            .firstOrNull { it.isAcquisitionBook && !it.acquisitionUrl.isNullOrBlank() }
            ?.acquisitionUrl
            ?: return file

        val src = source ?: return file
        val freshFile = cacheManager.getArchiveCacheFile("${manga.id}_resolved", defaultExt)
        if (freshFile.exists() && freshFile.length() > 0L) {
            return freshFile
        }
        onProgress(SessionInitProgress.Downloading(0L, manga.fileSizeBytes, "正在解析并下载 OPDS 漫画文件..."))
        opdsClient.downloadAcquisitionFile(
            resolvedUrl, src.username, src.secretCredential, freshFile, src.trustSelfSignedCert
        ) { dl, total ->
            onProgress(SessionInitProgress.Downloading(dl, total, "正在解析并下载 OPDS 漫画文件..."))
        }.getOrThrow()
        file.delete()
        return freshFile
    }

    private fun openArchiveByFileHeaderOrFormat(
        file: File,
        hintFormat: MangaFormat,
        onProgress: (SessionInitProgress) -> Unit
    ) {
        val magic = ByteArray(12)
        val readCount = runCatching { file.inputStream().use { it.read(magic) } }.getOrDefault(0)
        val isPdfMagic = readCount >= 4 && magic[0] == '%'.code.toByte() && magic[1] == 'P'.code.toByte() &&
            magic[2] == 'D'.code.toByte() && magic[3] == 'F'.code.toByte()
        val isZipMagic = readCount >= 2 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
        val isRarMagic = readCount >= 4 && magic[0] == 0x52.toByte() && magic[1] == 0x61.toByte() &&
            magic[2] == 0x72.toByte() && magic[3] == 0x21.toByte()
        val is7zMagic = readCount >= 4 && magic[0] == 0x37.toByte() && magic[1] == 0x7A.toByte() &&
            magic[2] == 0xBC.toByte() && magic[3] == 0xAF.toByte()
        val isSingleImageMagic = GifFrameInspector.isSupportedSingleImageMagic(magic, readCount)

        when {
            isPdfMagic || hintFormat == MangaFormat.PDF -> openPdfFile(file)
            isSingleImageMagic && !isZipMagic && !isRarMagic && !is7zMagic -> {
                pageDescriptors = listOf(PageDescriptor.CachedFilePage(file))
            }
            isRarMagic || (!isZipMagic && !is7zMagic && hintFormat == MangaFormat.RAR_CBR) -> openRarArchive(file, onProgress)
            is7zMagic || (!isZipMagic && !isRarMagic && hintFormat == MangaFormat.SEVENZ_CB7) -> openSevenZArchive(file, onProgress)
            else -> openZipArchive(file)
        }
    }

    private fun openZipArchive(file: File) {
        val zip = ZipFile(file)
        localZipFile = zip
        val entries = zip.entries().asSequence()
            .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
            .map { it.name }
            .sortedWith(NaturalSort)
            .toList()
        pageDescriptors = entries.map { PageDescriptor.ZipEntryPage(it) }
    }

    private fun openRarArchive(file: File, onProgress: (SessionInitProgress) -> Unit) {
        val pagesDir = cacheManager.getMangaPageCacheDir(manga.id)
        val manifestFile = File(pagesDir, ".rar_manifest_${file.length()}")
        if (manifestFile.exists()) {
            val cachedPages = manifestFile.readLines()
                .filter { it.isNotBlank() }
                .map { File(pagesDir, it) }
                .filter { it.exists() && it.length() > 0L }
            if (cachedPages.isNotEmpty()) {
                pageDescriptors = cachedPages.map { PageDescriptor.CachedFilePage(it) }
                return
            }
        }

        if (!LibarchiveRarExtractor.isAvailable()) {
            error("原生 RAR 解码组件 (libarchive) 不可用，无法打开该归档")
        }
        val formatLabel = if (CoverGenerator.isRar5File(file)) "RAR5" else "RAR"
        onProgress(SessionInitProgress.Preparing("正在解包 $formatLabel / CBR 漫画页面..."))
        val extracted = LibarchiveRarExtractor.extractAllToDir(file, pagesDir) { extractedCount ->
            onProgress(SessionInitProgress.Preparing("正在提取 $formatLabel 第 $extractedCount 页..."))
        }
        manifestFile.writeText(extracted.joinToString("\n") { it.second.name })
        pageDescriptors = extracted.map { PageDescriptor.CachedFilePage(it.second) }
    }

    private fun openSevenZArchive(file: File, onProgress: (SessionInitProgress) -> Unit) {
        val pagesDir = cacheManager.getMangaPageCacheDir(manga.id)
        val manifestFile = File(pagesDir, ".7z_manifest_${file.length()}")
        if (manifestFile.exists()) {
            val cachedPages = manifestFile.readLines()
                .filter { it.isNotBlank() }
                .map { File(pagesDir, it) }
                .filter { it.exists() && it.length() > 0L }
            if (cachedPages.isNotEmpty()) {
                pageDescriptors = cachedPages.map { PageDescriptor.CachedFilePage(it) }
                return
            }
        }

        onProgress(SessionInitProgress.Preparing("正在解包 7Z / CB7 固实压缩包..."))
        val extracted = mutableListOf<Pair<String, File>>()
        SevenZFile.builder().setFile(file).get().use { sevenZ ->
            val buf = ByteArray(16384)
            var idx = 0
            var entry = sevenZ.nextEntry
            while (entry != null) {
                val name = entry.name.orEmpty()
                if (!entry.isDirectory && NaturalSort.isImageFile(name)) {
                    if (idx % 5 == 0) {
                        onProgress(SessionInitProgress.Preparing("正在提取 CB7/7Z 第 ${idx + 1} 页..."))
                    }
                    val outFile = File(pagesDir, "7z_entry_${idx.toString().padStart(5, '0')}.img")
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val read = sevenZ.read(buf)
                            if (read <= 0) break
                            fos.write(buf, 0, read)
                        }
                    }
                    if (outFile.length() > 0L) {
                        extracted.add(name to outFile)
                    } else {
                        outFile.delete()
                    }
                    idx++
                }
                entry = sevenZ.nextEntry
            }
        }
        val sorted = extracted.sortedWith { a, b -> NaturalSort.compare(a.first, b.first) }
        manifestFile.writeText(sorted.joinToString("\n") { it.second.name })
        pageDescriptors = sorted.map { PageDescriptor.CachedFilePage(it.second) }
    }

    private fun openPdfFile(file: File) {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        pdfFileDescriptor = pfd
        val renderer = PdfRenderer(pfd)
        pdfRenderer = renderer
        pageDescriptors = (0 until renderer.pageCount).map { PageDescriptor.PdfPage(it) }
    }

    private suspend fun listRemoteDir(remotePathOrUrl: String) = when (source?.protocol) {
        SourceProtocol.WEBDAV -> webDavClient.listDirectory(
            remotePathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
        ).getOrThrow()
        SourceProtocol.SMB -> smbClient.listDirectory(
            source.host, source.port, source.shareName, remotePathOrUrl,
            source.username, source.secretCredential, source.smbDialect
        ).getOrThrow()
        SourceProtocol.FTP -> ftpAndHttpClient.listFtpDirectory(
            source.host, source.port, remotePathOrUrl, source.username, source.secretCredential
        ).getOrThrow()
        SourceProtocol.HTTP_INDEX -> ftpAndHttpClient.listHttpDirectory(
            remotePathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
        ).getOrThrow()
        else -> emptyList()
    }

    private suspend fun downloadRemoteArchive(
        destFile: File,
        onProgress: (SessionInitProgress) -> Unit
    ) {
        val src = source ?: error("缺少远程源配置")
        val label = if (loadMode == NetworkLoadMode.DOWNLOAD_FULL) "正在下载完整文件..." else "正在缓冲归档文件..."
        when (src.protocol) {
            SourceProtocol.WEBDAV -> webDavClient.downloadFile(
                manga.remoteUriOrPath, src.username, src.secretCredential, destFile, src.trustSelfSignedCert
            ) { dl, total -> onProgress(SessionInitProgress.Downloading(dl, total, label)) }.getOrThrow()

            SourceProtocol.SMB -> smbClient.downloadFile(
                src.host, src.port, src.shareName, manga.remoteUriOrPath,
                src.username, src.secretCredential, src.smbDialect, destFile
            ) { dl, total -> onProgress(SessionInitProgress.Downloading(dl, total, label)) }.getOrThrow()

            SourceProtocol.FTP -> ftpAndHttpClient.downloadFtpFile(
                src.host, src.port, manga.remoteUriOrPath, src.username, src.secretCredential, destFile
            ) { dl, total -> onProgress(SessionInitProgress.Downloading(dl, total, label)) }.getOrThrow()

            SourceProtocol.OPDS, SourceProtocol.HTTP_INDEX -> opdsClient.downloadAcquisitionFile(
                manga.remoteUriOrPath, src.username, src.secretCredential, destFile, src.trustSelfSignedCert
            ) { dl, total -> onProgress(SessionInitProgress.Downloading(dl, total, label)) }.getOrThrow()

            else -> error("不支持的网络协议: ${src.protocol}")
        }
    }

    suspend fun loadPageBitmap(index: Int, scope: CoroutineScope? = null): Bitmap? {
        return when (val content = loadPageContent(index, scope)) {
            is LoadedPageContent.StaticBitmap -> content.bitmap
            is LoadedPageContent.AnimatedGif -> decodeAnimatedFirstFrameBitmap(content)
            null -> null
        }
    }

    suspend fun loadPageContent(index: Int, scope: CoroutineScope? = null): LoadedPageContent? = withContext(Dispatchers.IO) {
        if (closed || index !in pageDescriptors.indices) return@withContext null

        // Schedule continuous background prefetch around the active page WITHOUT cancelling in-flight downloads
        if (loadMode == NetworkLoadMode.STREAM_PREFETCH && prefetchCount > 0) {
            schedulePrefetchAround(index)
        }

        val descriptor = pageDescriptors[index]
        when (descriptor) {
            is PageDescriptor.ZipEntryPage -> {
                val cachedGif = cacheManager.getCachedPageFile(manga.id, index)
                if (cachedGif.exists() && cachedGif.length() > 0L && GifFrameInspector.isAnimatedGif(cachedGif)) {
                    cachedGif.setLastModified(System.currentTimeMillis())
                    val (w, h) = readImageBounds(cachedGif)
                    if (w > 0 && h > 0) {
                        return@withContext LoadedPageContent.AnimatedGif(file = cachedGif, width = w, height = h)
                    }
                }
                pageMutex.withLock {
                    val zip = localZipFile ?: return@withLock null
                    val entry = zip.getEntry(descriptor.entryName) ?: return@withLock null
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    if (GifFrameInspector.isAnimatedGif(bytes)) {
                        writeFileAtomic(cachedGif, bytes)
                        val (w, h) = readImageBounds(bytes)
                        if (w > 0 && h > 0) {
                            return@withLock LoadedPageContent.AnimatedGif(file = cachedGif, width = w, height = h)
                        }
                    }
                    decodeFullPage(bytes)?.let { LoadedPageContent.StaticBitmap(it) }
                }
            }
            is PageDescriptor.RemoteZipPage -> {
                val file = ensureStreamPageCached(index, descriptor)
                decodeFileAsPageContent(file)
            }
            is PageDescriptor.RemoteRar5Page -> {
                val file = ensureStreamPageCached(index, descriptor)
                decodeFileAsPageContent(file)
            }
            is PageDescriptor.ProgressiveRar5Page -> {
                val cached = cacheManager.getCachedPageFile(manga.id, descriptor.pageIndex)
                val file = if (cached.exists() && cached.length() > 0L) {
                    cached.setLastModified(System.currentTimeMillis())
                    cached
                } else {
                    progressivePageSignals[descriptor.pageIndex]?.await()
                        ?: error("RAR5 流式页面等待异常: ${descriptor.pageIndex}")
                }
                decodeFileAsPageContent(file)
            }
            is PageDescriptor.CachedFilePage -> {
                descriptor.file.setLastModified(System.currentTimeMillis())
                decodeFileAsPageContent(descriptor.file)
            }
            is PageDescriptor.PdfPage -> {
                pageMutex.withLock {
                    val renderer = pdfRenderer ?: return@withLock null
                    val q = pdfQuality
                    renderer.openPage(descriptor.pageIndex).use { page ->
                        val pageW = page.width.coerceAtLeast(1)
                        val pageH = page.height.coerceAtLeast(1)
                        val aspect = pageH.toFloat() / pageW.toFloat()
                        var targetW = q.targetWidthPx
                        var targetH = (targetW * aspect).toInt().coerceAtLeast(1)
                        val maxDim = q.maxDimensionPx
                        if (targetW > maxDim || targetH > maxDim) {
                            val ratio = minOf(maxDim.toFloat() / targetW, maxDim.toFloat() / targetH)
                            targetW = (targetW * ratio).toInt().coerceAtLeast(1)
                            targetH = (targetH * ratio).toInt().coerceAtLeast(1)
                        }
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        val renderMode = if (q.usePrintRenderMode) {
                            PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                        } else {
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        }
                        page.render(bmp, null, null, renderMode)
                        LoadedPageContent.StaticBitmap(bmp)
                    }
                }
            }
            is PageDescriptor.LocalUriPage -> {
                val isAnim = runCatching {
                    context.contentResolver.openInputStream(descriptor.uri)?.use { stream ->
                        GifFrameInspector.isAnimatedGif(stream)
                    }
                }.getOrDefault(false) ?: false
                if (isAnim) {
                    val (w, h) = readUriImageBounds(descriptor.uri)
                    if (w > 0 && h > 0) {
                        return@withContext LoadedPageContent.AnimatedGif(uri = descriptor.uri, width = w, height = h)
                    }
                }
                context.contentResolver.openInputStream(descriptor.uri)?.use { stream ->
                    decodeFullPage(stream.readBytes())?.let { LoadedPageContent.StaticBitmap(it) }
                }
            }
            is PageDescriptor.LanraragiPage -> {
                val file = ensureStreamPageCached(index, descriptor)
                decodeFileAsPageContent(file)
            }
            is PageDescriptor.RemoteImagePage -> {
                val file = ensureStreamPageCached(index, descriptor)
                decodeFileAsPageContent(file)
            }
        }
    }

    suspend fun decodeGifDrawable(animated: LoadedPageContent.AnimatedGif): Drawable? = withContext(Dispatchers.IO) {
        AnimatedImageCompat.decodeGifDrawable(
            context = context,
            file = animated.file,
            uri = animated.uri
        )
    }

    suspend fun decodeAnimatedFirstFrameBitmap(animated: LoadedPageContent.AnimatedGif): Bitmap? = withContext(Dispatchers.IO) {
        when {
            animated.file != null -> decodeFullPageFile(animated.file)
            animated.uri != null -> context.contentResolver.openInputStream(animated.uri)?.use { stream ->
                decodeFullPage(stream.readBytes())
            }
            else -> null
        }
    }

    private fun decodeFileAsPageContent(file: File): LoadedPageContent? {
        if (GifFrameInspector.isAnimatedGif(file)) {
            val (w, h) = readImageBounds(file)
            if (w > 0 && h > 0) {
                return LoadedPageContent.AnimatedGif(file = file, width = w, height = h)
            }
        }
        return decodeFullPageFile(file)?.let { LoadedPageContent.StaticBitmap(it) }
    }

    private fun readImageBounds(bytes: ByteArray): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return bounds.outWidth to bounds.outHeight
    }

    private fun readImageBounds(file: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return bounds.outWidth to bounds.outHeight
    }

    private fun readUriImageBounds(uri: Uri): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
        return bounds.outWidth to bounds.outHeight
    }

    private fun writeFileAtomic(targetFile: File, bytes: ByteArray) {
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.part_${Thread.currentThread().id}")
        FileOutputStream(tmpFile).use { it.write(bytes) }
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    /**
     * Persistent, non-thrashing background prefetcher for STREAM_PREFETCH mode.
     * Downloads upcoming pages ahead of [prefetchAnchor] in batches of 2 concurrent streams
     * while immediately re-prioritizing if the user jumps to another page.
     */
    private fun schedulePrefetchAround(currentIndex: Int) {
        if (closed) return
        prefetchAnchor = currentIndex
        if (prefetchLoopJob?.isActive != true) {
            prefetchLoopJob = sessionScope.launch {
                val immediateWindow = maxOf(prefetchCount, 5)
                val extendedWindow = maxOf(prefetchCount * 3, 15)
                val concurrencyGate = Semaphore(2)

                while (!closed) {
                    val anchor = prefetchAnchor
                    val candidateIndices = buildList {
                        for (offset in 1..immediateWindow) {
                            val idx = anchor + offset
                            if (idx in pageDescriptors.indices) add(idx)
                        }
                        if (anchor - 1 in pageDescriptors.indices) add(anchor - 1)
                        for (offset in (immediateWindow + 1)..extendedWindow) {
                            val idx = anchor + offset
                            if (idx in pageDescriptors.indices) add(idx)
                        }
                    }

                    val pending = candidateIndices.filter { idx ->
                        val desc = pageDescriptors[idx]
                        isRemoteStreamableDescriptor(desc) && !isPageCachedOnDisk(idx)
                    }

                    if (pending.isNotEmpty()) {
                        // Prefetch in small prioritized waves so jumps react almost immediately
                        val wave = pending.take(4)
                        coroutineScope {
                            wave.map { nextIdx ->
                                async {
                                    concurrencyGate.withPermit {
                                        if (!closed) {
                                            runCatching {
                                                ensureStreamPageCached(nextIdx, pageDescriptors[nextIdx])
                                            }
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                        continue
                    }

                    // All upcoming pages in extended window are cached; sleep until anchor shifts
                    prefetchSignal.receiveCatching().getOrNull() ?: break
                }
            }
        }
        prefetchSignal.trySend(Unit)
    }

    private fun isRemoteStreamableDescriptor(desc: PageDescriptor): Boolean =
        desc is PageDescriptor.RemoteZipPage ||
            desc is PageDescriptor.RemoteRar5Page ||
            desc is PageDescriptor.LanraragiPage ||
            desc is PageDescriptor.RemoteImagePage

    private fun isPageCachedOnDisk(index: Int): Boolean {
        val file = cacheManager.getCachedPageFile(manga.id, index)
        return file.exists() && file.length() > 0L
    }

    private suspend fun ensureStreamPageCached(index: Int, descriptor: PageDescriptor): File {
        val targetFile = cacheManager.getCachedPageFile(manga.id, index)
        if (targetFile.exists() && targetFile.length() > 0L) {
            targetFile.setLastModified(System.currentTimeMillis())
            return targetFile
        }

        val deferred: Deferred<File> = synchronized(inFlightLock) {
            inFlightPageDownloads[index]?.let { return@synchronized it }
            val created = CompletableDeferred<File>()
            inFlightPageDownloads[index] = created
            sessionScope.launch {
                try {
                    val file = downloadStreamPageAtomic(index, descriptor, targetFile)
                    created.complete(file)
                } catch (t: Throwable) {
                    created.completeExceptionally(t)
                } finally {
                    inFlightPageDownloads.remove(index)
                }
            }
            created
        }
        return deferred.await()
    }

    private suspend fun downloadStreamPageAtomic(
        index: Int,
        descriptor: PageDescriptor,
        targetFile: File
    ): File {
        if (targetFile.exists() && targetFile.length() > 0L) {
            targetFile.setLastModified(System.currentTimeMillis())
            return targetFile
        }
        val bytes: ByteArray = when (descriptor) {
            is PageDescriptor.RemoteZipPage -> {
                val reader = remoteZipReader ?: error("远程压缩包流会话已关闭")
                reader.readEntryBytes(descriptor.entry)
            }
            is PageDescriptor.RemoteRar5Page -> {
                val reader = remoteRar5Reader ?: error("远程 RAR5 流会话已关闭")
                reader.readStoredEntryBytes(descriptor.entry)
            }
            is PageDescriptor.LanraragiPage -> {
                val src = source ?: error("Missing LANraragi source")
                lanraragiClient.downloadPageBytes(
                    src.baseUrl, src.secretCredential, descriptor.pagePath, src.trustSelfSignedCert
                )
            }
            is PageDescriptor.RemoteImagePage -> {
                val src = source ?: error("Missing remote source")
                val pathOrUrl = descriptor.pathOrUrl
                when (src.protocol) {
                    SourceProtocol.WEBDAV -> webDavClient.downloadBytes(
                        pathOrUrl, src.username, src.secretCredential, src.trustSelfSignedCert
                    )
                    SourceProtocol.SMB -> smbClient.readFileBytes(
                        src.host, src.port, src.shareName, pathOrUrl,
                        src.username, src.secretCredential, src.smbDialect
                    )
                    SourceProtocol.FTP -> ftpAndHttpClient.readFtpFileBytes(
                        src.host, src.port, pathOrUrl, src.username, src.secretCredential
                    )
                    SourceProtocol.HTTP_INDEX -> {
                        val normalizedUrl = LanNetworkHelper.normalizeHttpUrl(pathOrUrl)
                        val req = Request.Builder()
                            .url(normalizedUrl)
                            .withOptionalBasicAuth(src.username, src.secretCredential)
                            .get()
                            .build()
                        val httpClient = NetworkHttpClient.clientWithBasicAuth(
                            normalizedUrl, src.username, src.secretCredential, src.trustSelfSignedCert
                        )
                        httpClient.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) error("HTTP ${res.code}")
                            res.body?.bytes() ?: error("Empty image")
                        }
                    }
                    else -> error("Unsupported streaming protocol")
                }
            }
            else -> error("Non-streamable descriptor at page $index")
        }

        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.part_${Thread.currentThread().id}")
        FileOutputStream(tmpFile).use { it.write(bytes) }
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
        return targetFile
    }

    private fun decodeFullPage(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 3200 || bounds.outHeight / sample > 4096) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun decodeFullPageFile(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 3200 || bounds.outHeight / sample > 4096) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    fun close() {
        closed = true
        prefetchLoopJob?.cancel()
        prefetchSignal.close()
        progressiveJobs.forEach { it.cancel() }
        runCatching { progressiveTailStream?.close() }
        progressivePageSignals.values.forEach { sig ->
            if (!sig.isCompleted) sig.cancel()
        }
        sessionScope.cancel()
        runCatching { remoteZipReader?.close() }
        runCatching { remoteRar5Reader?.close() }
        runCatching { localZipFile?.close() }
        runCatching { pdfRenderer?.close() }
        runCatching { pdfFileDescriptor?.close() }
    }
}
