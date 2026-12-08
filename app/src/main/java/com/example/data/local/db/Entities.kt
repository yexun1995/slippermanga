package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.Anime4kMode
import com.example.data.model.EnhancementType
import com.example.data.model.MangaFormat
import com.example.data.model.NetworkLoadMode
import com.example.data.model.PageLayout
import com.example.data.model.PdfRenderQuality
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.SmbDialectOption
import com.example.data.model.SourceProtocol
import com.example.data.model.Waifu2xPreset

enum class BookshelfNodeKind {
    FOLDER,
    MANGA_ARCHIVE,
    MANGA_FOLDER_IMAGES,
    MANGA_MERGED_IMAGES,
    OPDS_BOOK,
    OPDS_SUBSECTION,
    LANRARAGI_BOOK
}

@Entity(tableName = "library_sources")
data class LibrarySourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val protocol: SourceProtocol,
    val baseUrl: String,
    val host: String = "",
    val port: Int = 0,
    val shareName: String = "",
    val remotePath: String = "/",
    val username: String = "",
    val secretCredential: String = "",
    val smbDialect: SmbDialectOption = SmbDialectOption.AUTO_SMB3_1_1,
    val networkLoadMode: NetworkLoadMode = NetworkLoadMode.STREAM_PREFETCH,
    val autoGenerateCovers: Boolean = true,
    val trustSelfSignedCert: Boolean = true,
    val showInBookshelf: Boolean = true,
    val lastSyncedAt: Long = 0L,
    val itemCount: Int = 0
)

@Entity(tableName = "bookshelf_nodes")
data class BookshelfNodeEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val parentPath: String,
    val pathOrUrl: String,
    val name: String,
    val nodeKind: BookshelfNodeKind,
    val format: MangaFormat = MangaFormat.CBZ_ZIP,
    val sizeBytes: Long = 0L,
    val totalPages: Int = 0,
    val childCountHint: Int = 0,
    val linkedMangaId: String? = null,
    val coverPath: String? = null
)

@Entity(tableName = "manga_items")
data class MangaItemEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val title: String,
    val author: String = "",
    val tagsCsv: String = "",
    val format: MangaFormat,
    val remoteUriOrPath: String,
    val coverPath: String? = null,
    val totalPages: Int = 0,
    val lastReadPage: Int = 0,
    val lastReadAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L,
    val isFavorite: Boolean = false,
    val isCachedComplete: Boolean = false,
    val cachedArchivePath: String? = null
)

@Entity(tableName = "manga_preferences")
data class MangaPreferenceEntity(
    @PrimaryKey val mangaId: String,
    val readingMode: ReadingMode = ReadingMode.PAGED_RTL,
    val pageLayout: PageLayout = PageLayout.SINGLE,
    val scaleFitMode: ScaleFitMode = ScaleFitMode.FIT_SCREEN,
    val enhancementType: EnhancementType = EnhancementType.NONE,
    val plainScaleAlgorithm: PlainScaleAlgorithm = PlainScaleAlgorithm.LANCZOS3,
    val waifu2xPreset: Waifu2xPreset = Waifu2xPreset.MANGA_2X_NOISE1,
    val waifu2xNoiseLevel: Int = 1,
    val waifu2xScale: Float = 2.0f,
    val anime4kMode: Anime4kMode = Anime4kMode.AA_FAST,
    val anime4kThinLines: Boolean = false,
    val anime4kDarkenLines: Boolean = false,
    val networkLoadMode: NetworkLoadMode = NetworkLoadMode.STREAM_PREFETCH,
    val cropWhiteMargins: Boolean = false,
    val pdfRenderQuality: PdfRenderQuality = PdfRenderQuality.HD_CRISP,
    val brightnessOverride: Float = -1f,
    val warmEyeCareAmount: Float = 0f,
    val invertColors: Boolean = false,
    val pageGapDp: Int = 4,
    val bookmarksCsv: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun bookmarkSet(): Set<Int> = bookmarksCsv
        .split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .toSet()
}
