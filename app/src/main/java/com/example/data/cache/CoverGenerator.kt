package com.example.data.cache

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.graphics.scale
import com.example.data.model.MangaFormat
import com.example.data.model.detectArchiveFormat
import com.example.util.NaturalSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class CoverGenerator(
    private val context: Context,
    private val cacheManager: CacheManager
) {
    fun getExistingCoverPath(mangaId: String): String? {
        return cacheManager.findExistingCoverFile(mangaId)?.absolutePath
    }

    suspend fun saveCoverFromBitmap(mangaId: String, sourceBitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        if (sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) {
            return@withContext null
        }
        runCatching {
            val ratio = minOf(
                COVER_MAX_WIDTH.toFloat() / sourceBitmap.width,
                COVER_MAX_HEIGHT.toFloat() / sourceBitmap.height,
                1f
            )
            val targetW = (sourceBitmap.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (sourceBitmap.height * ratio).toInt().coerceAtLeast(1)
            val scaled = if (ratio < 1f) {
                sourceBitmap.scale(targetW, targetH)
            } else {
                sourceBitmap
            }
            val outFile = writeCompressedWebpCover(mangaId, scaled)
            if (scaled !== sourceBitmap) scaled.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun saveCoverFromBytes(mangaId: String, imageBytes: ByteArray): String? = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeSampledBitmap(
                imageBytes,
                maxWidth = COVER_MAX_WIDTH,
                maxHeight = COVER_MAX_HEIGHT
            ) ?: return@withContext null
            writeBitmapAsCover(mangaId, decoded)
        }.getOrNull()
    }

    suspend fun saveCoverFromZipStream(mangaId: String, zipStream: InputStream): String? = withContext(Dispatchers.IO) {
        runCatching {
            val zis = ZipInputStream(zipStream)
            var bestName: String? = null
            var bestBytes: ByteArray? = null
            var scanned = 0
            while (scanned < 60) {
                val entry = zis.nextEntry ?: break
                if (!entry.isDirectory && NaturalSort.isImageFile(entry.name)) {
                    val bytes = zis.readBytes()
                    if (bestName == null || NaturalSort.compare(entry.name, bestName) < 0) {
                        bestName = entry.name
                        bestBytes = bytes
                    }
                    scanned++
                }
                zis.closeEntry()
            }
            bestBytes?.let { saveCoverFromBytes(mangaId, it) }
        }.getOrNull()
    }

    suspend fun saveCoverFromZipFile(mangaId: String, file: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            ZipFile(file).use { zip ->
                val firstEntry = zip.entries().asSequence()
                    .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                    .minWithOrNull { a, b -> NaturalSort.compare(a.name, b.name) }
                    ?: return@withContext null
                val bytes = zip.getInputStream(firstEntry).use { it.readBytes() }
                saveCoverFromBytes(mangaId, bytes)
            }
        }.getOrNull()
    }

    suspend fun saveCoverFromRarFile(mangaId: String, file: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (!LibarchiveRarExtractor.isAvailable()) return@withContext null
            val bytes = LibarchiveRarExtractor.extractCoverBytes(file, cacheManager.archivesDir)
                ?: return@withContext null
            saveCoverFromBytes(mangaId, bytes)
        }.getOrNull()
    }

    suspend fun saveCoverFromSevenZFile(mangaId: String, file: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            SevenZFile.builder().setFile(file).get().use { sevenZ ->
                var bestName: String? = null
                var bestBytes: ByteArray? = null
                var scanned = 0
                var entry = sevenZ.nextEntry
                while (entry != null && scanned < 40) {
                    val name = entry.name.orEmpty()
                    if (!entry.isDirectory && NaturalSort.isImageFile(name)) {
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (true) {
                            val read = sevenZ.read(buf)
                            if (read <= 0) break
                            baos.write(buf, 0, read)
                        }
                        if (bestName == null || NaturalSort.compare(name, bestName) < 0) {
                            bestName = name
                            bestBytes = baos.toByteArray()
                        }
                        scanned++
                    }
                    entry = sevenZ.nextEntry
                }
                bestBytes?.let { saveCoverFromBytes(mangaId, it) }
            }
        }.getOrNull()
    }

    suspend fun saveCoverFromArchiveFile(mangaId: String, file: File, format: MangaFormat): String? {
        return when (format) {
            MangaFormat.PDF -> saveCoverFromPdfFile(mangaId, file)
            MangaFormat.RAR_CBR -> saveCoverFromRarFile(mangaId, file)
            MangaFormat.SEVENZ_CB7 -> saveCoverFromSevenZFile(mangaId, file)
            else -> saveCoverFromZipFile(mangaId, file)
        }
    }

    suspend fun saveCoverFromLocalUri(mangaId: String, uri: Uri, fileName: String): String? = withContext(Dispatchers.IO) {
        val format = detectArchiveFormat(fileName)
        when (format) {
            MangaFormat.PDF -> saveCoverFromPdfUri(mangaId, uri)
            MangaFormat.CBZ_ZIP -> context.contentResolver.openInputStream(uri)?.use { stream ->
                saveCoverFromZipStream(mangaId, stream)
            }
            MangaFormat.RAR_CBR, MangaFormat.SEVENZ_CB7 -> {
                val ext = NaturalSort.fileExtension(fileName).ifBlank { "tmp" }
                val tmp = File(cacheManager.archivesDir, "cover_tmp_${mangaId.take(12)}.$ext")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmp).use { out -> input.copyTo(out) }
                    } ?: return@withContext null
                    saveCoverFromArchiveFile(mangaId, tmp, format)
                }.also {
                    tmp.delete()
                }.getOrNull()
            }
            else -> null
        }
    }

    suspend fun saveCoverFromPdfUri(mangaId: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                renderPdfFirstPageCover(mangaId, pfd)
            }
        }.getOrNull()
    }

    suspend fun saveCoverFromPdfFile(mangaId: String, file: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                renderPdfFirstPageCover(mangaId, pfd)
            }
        }.getOrNull()
    }

    private fun renderPdfFirstPageCover(mangaId: String, pfd: ParcelFileDescriptor): String? {
        PdfRenderer(pfd).use { renderer ->
            if (renderer.pageCount <= 0) return null
            renderer.openPage(0).use { page ->
                val targetWidth = COVER_MAX_WIDTH
                val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetWidth)
                    .toInt().coerceIn(180, COVER_MAX_HEIGHT)
                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                return writeBitmapAsCover(mangaId, bitmap)
            }
        }
    }

    private fun writeBitmapAsCover(mangaId: String, bitmap: Bitmap): String {
        val ratio = minOf(
            COVER_MAX_WIDTH.toFloat() / bitmap.width,
            COVER_MAX_HEIGHT.toFloat() / bitmap.height,
            1f
        )
        val scaled = if (ratio < 1f) {
            bitmap.scale((bitmap.width * ratio).toInt().coerceAtLeast(1), (bitmap.height * ratio).toInt().coerceAtLeast(1))
        } else {
            bitmap
        }
        val outFile = writeCompressedWebpCover(mangaId, scaled)
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        return outFile.absolutePath
    }

    private fun writeCompressedWebpCover(mangaId: String, bitmap: Bitmap): File {
        val outFile = cacheManager.getCoverFile(mangaId)
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(format, COVER_WEBP_QUALITY, fos)
        }
        cacheManager.getLegacyJpgCoverFile(mangaId).takeIf { it.exists() }?.delete()
        return outFile
    }

    companion object {
        const val COVER_MAX_WIDTH = 320
        const val COVER_MAX_HEIGHT = 460
        const val COVER_WEBP_QUALITY = 75
        fun isRar5File(file: File): Boolean {
            if (!file.exists() || file.length() < 8) return false
            val magic = ByteArray(8)
            FileInputStream(file).use { it.read(magic) }
            // RAR5 magic: 52 61 72 21 1A 07 01 00
            return magic[0] == 0x52.toByte() &&
                magic[1] == 0x61.toByte() &&
                magic[2] == 0x72.toByte() &&
                magic[3] == 0x21.toByte() &&
                magic[4] == 0x1A.toByte() &&
                magic[5] == 0x07.toByte() &&
                magic[6] == 0x01.toByte() &&
                magic[7] == 0x00.toByte()
        }

        fun decodeSampledBitmap(bytes: ByteArray, maxWidth: Int, maxHeight: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var inSampleSize = 1
            while ((bounds.outWidth / inSampleSize) > maxWidth * 2 || (bounds.outHeight / inSampleSize) > maxHeight * 2) {
                inSampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }
    }
}
