package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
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
import kotlinx.coroutines.flow.Flow

class MangaTypeConverters {
    @TypeConverter fun fromSourceProtocol(value: SourceProtocol): String = value.name
    @TypeConverter fun toSourceProtocol(value: String): SourceProtocol =
        runCatching { SourceProtocol.valueOf(value) }.getOrDefault(SourceProtocol.LOCAL_SAF)

    @TypeConverter fun fromMangaFormat(value: MangaFormat): String = value.name
    @TypeConverter fun toMangaFormat(value: String): MangaFormat =
        runCatching { MangaFormat.valueOf(value) }.getOrDefault(MangaFormat.CBZ_ZIP)

    @TypeConverter fun fromReadingMode(value: ReadingMode): String = value.name
    @TypeConverter fun toReadingMode(value: String): ReadingMode =
        runCatching { ReadingMode.valueOf(value) }.getOrDefault(ReadingMode.PAGED_RTL)

    @TypeConverter fun fromPageLayout(value: PageLayout): String = value.name
    @TypeConverter fun toPageLayout(value: String): PageLayout =
        runCatching { PageLayout.valueOf(value) }.getOrDefault(PageLayout.SINGLE)

    @TypeConverter fun fromScaleFitMode(value: ScaleFitMode): String = value.name
    @TypeConverter fun toScaleFitMode(value: String): ScaleFitMode =
        runCatching { ScaleFitMode.valueOf(value) }.getOrDefault(ScaleFitMode.FIT_SCREEN)

    @TypeConverter fun fromEnhancementType(value: EnhancementType): String = value.name
    @TypeConverter fun toEnhancementType(value: String): EnhancementType =
        runCatching { EnhancementType.valueOf(value) }.getOrDefault(EnhancementType.NONE)

    @TypeConverter fun fromAnime4kMode(value: Anime4kMode): String = value.name
    @TypeConverter fun toAnime4kMode(value: String): Anime4kMode =
        Anime4kMode.parseLegacy(value)

    @TypeConverter fun fromPlainScaleAlgorithm(value: PlainScaleAlgorithm): String = value.name
    @TypeConverter fun toPlainScaleAlgorithm(value: String): PlainScaleAlgorithm =
        runCatching { PlainScaleAlgorithm.valueOf(value) }.getOrDefault(PlainScaleAlgorithm.LANCZOS3)

    @TypeConverter fun fromWaifu2xPreset(value: Waifu2xPreset): String = value.name
    @TypeConverter fun toWaifu2xPreset(value: String): Waifu2xPreset =
        runCatching { Waifu2xPreset.valueOf(value) }.getOrDefault(Waifu2xPreset.MANGA_2X_NOISE1)

    @TypeConverter fun fromNetworkLoadMode(value: NetworkLoadMode): String = value.name
    @TypeConverter fun toNetworkLoadMode(value: String): NetworkLoadMode =
        runCatching { NetworkLoadMode.valueOf(value) }.getOrDefault(NetworkLoadMode.STREAM_PREFETCH)

    @TypeConverter fun fromSmbDialect(value: SmbDialectOption): String = value.name
    @TypeConverter fun toSmbDialect(value: String): SmbDialectOption =
        runCatching { SmbDialectOption.valueOf(value) }.getOrDefault(SmbDialectOption.AUTO_SMB3_1_1)

    @TypeConverter fun fromPdfRenderQuality(value: PdfRenderQuality): String = value.name
    @TypeConverter fun toPdfRenderQuality(value: String): PdfRenderQuality =
        runCatching { PdfRenderQuality.valueOf(value) }.getOrDefault(PdfRenderQuality.HD_CRISP)

    @TypeConverter fun fromBookshelfNodeKind(value: BookshelfNodeKind): String = value.name
    @TypeConverter fun toBookshelfNodeKind(value: String): BookshelfNodeKind =
        runCatching { BookshelfNodeKind.valueOf(value) }.getOrDefault(BookshelfNodeKind.MANGA_ARCHIVE)
}

@Dao
interface LibrarySourceDao {
    @Query("SELECT * FROM library_sources ORDER BY lastSyncedAt DESC")
    fun observeAllSources(): Flow<List<LibrarySourceEntity>>

    @Query("SELECT * FROM library_sources")
    suspend fun getAllSourcesOnce(): List<LibrarySourceEntity>

    @Query("SELECT * FROM library_sources WHERE id = :id")
    suspend fun getSourceById(id: String): LibrarySourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: LibrarySourceEntity)

    @Query("DELETE FROM library_sources WHERE id = :id")
    suspend fun deleteSourceById(id: String)

    @Query("UPDATE library_sources SET itemCount = :count, lastSyncedAt = :syncedAt WHERE id = :id")
    suspend fun updateSyncStats(id: String, count: Int, syncedAt: Long)
}

@Dao
interface MangaItemDao {
    @Query("SELECT * FROM manga_items ORDER BY CASE WHEN lastReadAt > 0 THEN lastReadAt ELSE addedAt END DESC")
    fun observeAllManga(): Flow<List<MangaItemEntity>>

    @Query("SELECT * FROM manga_items WHERE sourceId = :sourceId ORDER BY title ASC")
    fun observeMangaBySource(sourceId: String): Flow<List<MangaItemEntity>>

    @Query("SELECT * FROM manga_items")
    suspend fun getAllMangaOnce(): List<MangaItemEntity>

    @Query("SELECT * FROM manga_items WHERE sourceId = :sourceId")
    suspend fun getMangaBySourceOnce(sourceId: String): List<MangaItemEntity>

    @Query("SELECT * FROM manga_items WHERE isFavorite = 1 ORDER BY lastReadAt DESC, title ASC")
    fun observeFavorites(): Flow<List<MangaItemEntity>>

    @Query("SELECT * FROM manga_items WHERE id = :id")
    suspend fun getMangaById(id: String): MangaItemEntity?

    @Query("SELECT * FROM manga_items WHERE id = :id")
    fun observeMangaById(id: String): Flow<MangaItemEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MangaItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MangaItemEntity)

    @Query("UPDATE manga_items SET lastReadPage = :page, totalPages = CASE WHEN :totalPages > 0 THEN :totalPages ELSE totalPages END, lastReadAt = :readAt WHERE id = :id")
    suspend fun updateReadProgress(id: String, page: Int, totalPages: Int, readAt: Long)

    @Query("UPDATE manga_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE manga_items SET coverPath = :coverPath WHERE id = :id")
    suspend fun updateCoverPath(id: String, coverPath: String)

    @Query("UPDATE manga_items SET isCachedComplete = :cached, cachedArchivePath = :archivePath WHERE id = :id")
    suspend fun updateCachedArchive(id: String, cached: Boolean, archivePath: String?)

    @Query("UPDATE manga_items SET isCachedComplete = 0, cachedArchivePath = NULL")
    suspend fun clearAllCachedArchiveFlags()

    @Query("UPDATE manga_items SET coverPath = NULL WHERE coverPath NOT LIKE 'drawable://%'")
    suspend fun clearGeneratedCoverPaths()

    @Query("SELECT * FROM manga_items WHERE lastReadAt > 0 ORDER BY lastReadAt DESC")
    fun observeRecentHistory(): Flow<List<MangaItemEntity>>

    @Query("UPDATE manga_items SET lastReadPage = 0, lastReadAt = 0 WHERE id = :id")
    suspend fun clearMangaProgress(id: String)

    @Query("UPDATE manga_items SET lastReadPage = 0, lastReadAt = 0")
    suspend fun clearAllReadingProgress()

    @Query("SELECT COUNT(*) FROM manga_items WHERE lastReadAt > 0 OR lastReadPage > 0")
    fun observeReadingProgressCount(): Flow<Int>

    @Query("DELETE FROM manga_items WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM manga_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MangaPreferenceDao {
    @Query("SELECT * FROM manga_preferences WHERE mangaId = :mangaId")
    fun observePreference(mangaId: String): Flow<MangaPreferenceEntity?>

    @Query("SELECT * FROM manga_preferences WHERE mangaId = :mangaId")
    suspend fun getPreference(mangaId: String): MangaPreferenceEntity?

    @Query("SELECT * FROM manga_preferences")
    fun observeAllPreferences(): Flow<List<MangaPreferenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreference(pref: MangaPreferenceEntity)
}

@Dao
interface BookshelfNodeDao {
    @Query("SELECT * FROM bookshelf_nodes WHERE sourceId = :sourceId AND parentPath = :parentPath")
    fun observeNodesInParent(sourceId: String, parentPath: String): Flow<List<BookshelfNodeEntity>>

    @Query("SELECT bn.* FROM bookshelf_nodes bn INNER JOIN library_sources ls ON bn.sourceId = ls.id WHERE ls.showInBookshelf = 1 AND bn.parentPath = ''")
    fun observeAllVisibleRootNodes(): Flow<List<BookshelfNodeEntity>>

    @Query("SELECT bn.* FROM bookshelf_nodes bn INNER JOIN library_sources ls ON bn.sourceId = ls.id WHERE ls.showInBookshelf = 1")
    fun observeAllVisibleNodes(): Flow<List<BookshelfNodeEntity>>

    @Query("SELECT * FROM bookshelf_nodes WHERE sourceId = :sourceId AND parentPath = :parentPath")
    suspend fun getNodesInParentOnce(sourceId: String, parentPath: String): List<BookshelfNodeEntity>

    @Query("SELECT COUNT(*) FROM bookshelf_nodes WHERE sourceId = :sourceId AND parentPath = :parentPath")
    suspend fun countNodesInParent(sourceId: String, parentPath: String): Int

    @Query("SELECT * FROM bookshelf_nodes WHERE sourceId = :sourceId")
    suspend fun getNodesBySourceOnce(sourceId: String): List<BookshelfNodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(nodes: List<BookshelfNodeEntity>)

    @Query("DELETE FROM bookshelf_nodes WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM bookshelf_nodes WHERE sourceId = :sourceId AND parentPath = :parentPath")
    suspend fun deleteBySourceAndParent(sourceId: String, parentPath: String)

    @Query("DELETE FROM bookshelf_nodes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM bookshelf_nodes WHERE sourceId = :sourceId AND parentPath IN (:parentPaths)")
    suspend fun deleteBySourceAndParents(sourceId: String, parentPaths: List<String>)

    @Query("UPDATE bookshelf_nodes SET coverPath = :coverPath WHERE linkedMangaId = :mangaId")
    suspend fun updateCoverPathByMangaId(mangaId: String, coverPath: String?)

    @Query("UPDATE bookshelf_nodes SET coverPath = NULL")
    suspend fun clearAllCoverPaths()
}
