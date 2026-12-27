package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.data.local.db.KedaMangaDatabase
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.local.prefs.SettingsRepository
import com.example.data.model.Anime4kMode
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.data.model.DirectorySortOrder
import com.example.data.model.EnhancementType
import com.example.data.model.GestureSettings
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.MangaFormat
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpdsBrowserViewMode
import com.example.data.model.OpdsSortOrder
import com.example.data.model.OrientationPolicy
import com.example.data.model.PageLayout
import com.example.data.model.PageTurnStyle
import com.example.data.model.PdfRenderQuality
import com.example.data.model.PerformanceDegradePolicy
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.ReaderBackground
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.SmbDialectOption
import com.example.data.model.SourceProtocol
import com.example.data.model.Waifu2xPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupDataSelection(
    val includeSources: Boolean = true,
    val includeProgressAndBookmarks: Boolean = true,
    val includeAppPreferences: Boolean = true
) {
    val hasAnySelected: Boolean
        get() = includeSources || includeProgressAndBookmarks || includeAppPreferences
}

@Serializable
data class BackupManifest(
    val formatVersion: Int = 1,
    val appVersion: String = "1.0.3",
    val exportedAtEpochMs: Long = 0L,
    val hasSources: Boolean = false,
    val hasProgressAndBookmarks: Boolean = false,
    val hasAppPreferences: Boolean = false,
    val sourceCount: Int = 0,
    val mangaProgressCount: Int = 0,
    val bookmarkMangaCount: Int = 0
)

@Serializable
data class LibrarySourceBackupDto(
    val id: String,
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

@Serializable
data class MangaProgressBackupDto(
    val id: String,
    val sourceId: String,
    val title: String,
    val author: String = "",
    val tagsCsv: String = "",
    val format: MangaFormat,
    val remoteUriOrPath: String,
    val totalPages: Int = 0,
    val lastReadPage: Int = 0,
    val lastReadAt: Long = 0L,
    val addedAt: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val isFavorite: Boolean = false
)

@Serializable
data class MangaPreferenceBackupDto(
    val mangaId: String,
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
    val updatedAt: Long = 0L
)

@Serializable
data class ProgressAndBookmarksBundleDto(
    val mangaRecords: List<MangaProgressBackupDto> = emptyList(),
    val preferenceRecords: List<MangaPreferenceBackupDto> = emptyList()
)

@Serializable
data class AppPreferencesBackupDto(
    val conciseMode: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.ZH,
    val bookshelfMode: BookshelfMode = BookshelfMode.CLASSIC,
    val libraryGridColumns: Int = 0,
    val showLibraryHeroBanner: Boolean = true,
    val showLibraryHeroImage: Boolean = true,
    val rememberLastDirectory: Boolean = true,
    val directorySortOrder: DirectorySortOrder = DirectorySortOrder.NAME_ASC,
    val lanraragiSortOrder: LanraragiSortOrder = LanraragiSortOrder.NAME_ASC,
    val opdsSortOrder: OpdsSortOrder = OpdsSortOrder.NAME_ASC,
    val opdsBrowserViewMode: OpdsBrowserViewMode = OpdsBrowserViewMode.DETAILED_LIST,
    val showHiddenFiles: Boolean = false,
    val autoGenerateCoversDefault: Boolean = true,
    val defaultReadingMode: ReadingMode = ReadingMode.PAGED_RTL,
    val defaultPageLayout: PageLayout = PageLayout.SINGLE,
    val dualPageSeparateCover: Boolean = true,
    val defaultScaleFitMode: ScaleFitMode = ScaleFitMode.FIT_SCREEN,
    val readerBackground: ReaderBackground = ReaderBackground.AMOLED_BLACK,
    val orientationPolicy: OrientationPolicy = OrientationPolicy.SYSTEM,
    val defaultCropMargins: Boolean = false,
    val defaultPdfQuality: PdfRenderQuality = PdfRenderQuality.HD_CRISP,
    val defaultWarmEyeCare: Float = 0f,
    val defaultInvertColors: Boolean = false,
    val defaultEnhancementType: EnhancementType = EnhancementType.NONE,
    val defaultPlainScaleAlgorithm: PlainScaleAlgorithm = PlainScaleAlgorithm.LANCZOS3,
    val defaultWaifu2xPreset: Waifu2xPreset = Waifu2xPreset.UPCONV7_ANIME_2X,
    val defaultWaifu2xNoise: Int = 1,
    val defaultWaifu2xScale: Float = 2.0f,
    val defaultAnime4kMode: Anime4kMode = Anime4kMode.AA_FAST,
    val defaultAnime4kThinLines: Boolean = false,
    val defaultAnime4kDarkenLines: Boolean = false,
    val enhancementTransitionEnabled: Boolean = true,
    val enhancementIntervalMs: Int = 250,
    val performanceDegradePolicy: PerformanceDegradePolicy = PerformanceDegradePolicy.AUTO,
    val defaultNetworkLoadMode: NetworkLoadMode = NetworkLoadMode.STREAM_PREFETCH,
    val prefetchPageCount: Int = 3,
    val maxCacheSizeMb: Long = 1024L,
    val keepScreenOn: Boolean = true,
    val showReaderStatusOverlay: Boolean = true,
    val pageTurnAnimation: Boolean = true,
    val pageTurnStyle: PageTurnStyle = PageTurnStyle.SLIDE,
    val pageTurnDurationMs: Int = 280,
    val gestureSettings: GestureSettings = GestureSettings()
)

data class ParsedBackupArchive(
    val manifest: BackupManifest,
    val sources: List<LibrarySourceBackupDto>?,
    val progressAndBookmarks: ProgressAndBookmarksBundleDto?,
    val appPreferences: AppPreferencesBackupDto?
)

data class BackupExportOutcome(
    val fileName: String,
    val manifest: BackupManifest
)

data class BackupImportOutcome(
    val restoredSourcesCount: Int,
    val restoredProgressCount: Int,
    val restoredPreferenceCount: Int,
    val restoredPreferences: Boolean,
    val restoredLocalSafCount: Int
)

object BackupArchiveCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private const val ENTRY_MANIFEST = "manifest.json"
    private const val ENTRY_SOURCES = "sources.json"
    private const val ENTRY_PROGRESS = "progress_and_bookmarks.json"
    private const val ENTRY_PREFS = "app_preferences.json"

    fun buildExportFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        return "SlipperManga_Backup_$stamp.zip"
    }

    fun writeBackupZip(
        outputStream: OutputStream,
        appVersion: String,
        selection: BackupDataSelection,
        sources: List<LibrarySourceEntity>,
        mangaItems: List<MangaItemEntity>,
        mangaPreferences: List<MangaPreferenceEntity>,
        appPreferences: AppPreferences,
        exportedAtMs: Long = System.currentTimeMillis()
    ): BackupManifest {
        val exportSources = if (selection.includeSources) {
            sources.filter { it.protocol != SourceProtocol.BUNDLED_DEMO }.map { it.toDto() }
        } else null

        val exportProgress = if (selection.includeProgressAndBookmarks) {
            val activeManga = mangaItems.filter {
                it.format != MangaFormat.BUNDLED_DEMO &&
                    (it.lastReadAt > 0L || it.lastReadPage > 0 || it.isFavorite ||
                        mangaPreferences.any { p -> p.mangaId == it.id && p.bookmarksCsv.isNotBlank() })
            }.map { it.toProgressDto() }
            val activePrefs = mangaPreferences.map { it.toDto() }
            ProgressAndBookmarksBundleDto(
                mangaRecords = activeManga,
                preferenceRecords = activePrefs
            )
        } else null

        val exportPrefs = if (selection.includeAppPreferences) {
            appPreferences.toBackupDto()
        } else null

        val manifest = BackupManifest(
            formatVersion = 1,
            appVersion = appVersion,
            exportedAtEpochMs = exportedAtMs,
            hasSources = exportSources != null,
            hasProgressAndBookmarks = exportProgress != null,
            hasAppPreferences = exportPrefs != null,
            sourceCount = exportSources?.size ?: 0,
            mangaProgressCount = exportProgress?.mangaRecords?.size ?: 0,
            bookmarkMangaCount = exportProgress?.preferenceRecords?.count { it.bookmarksCsv.isNotBlank() } ?: 0
        )

        ZipOutputStream(outputStream.buffered()).use { zip ->
            writeZipEntry(zip, ENTRY_MANIFEST, json.encodeToString(manifest))
            if (exportSources != null) {
                writeZipEntry(zip, ENTRY_SOURCES, json.encodeToString(exportSources))
            }
            if (exportProgress != null) {
                writeZipEntry(zip, ENTRY_PROGRESS, json.encodeToString(exportProgress))
            }
            if (exportPrefs != null) {
                writeZipEntry(zip, ENTRY_PREFS, json.encodeToString(exportPrefs))
            }
        }
        return manifest
    }

    fun readBackupPayload(inputStream: InputStream): Result<ParsedBackupArchive> = runCatching {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(inputStream.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val baos = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (zip.read(buffer).also { read = it } != -1) {
                        baos.write(buffer, 0, read)
                    }
                    entries[entry.name] = baos.toString(Charsets.UTF_8.name())
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val sources = entries[ENTRY_SOURCES]?.let { json.decodeFromString<List<LibrarySourceBackupDto>>(it) }
        val progress = entries[ENTRY_PROGRESS]?.let { json.decodeFromString<ProgressAndBookmarksBundleDto>(it) }
        val prefs = entries[ENTRY_PREFS]?.let { json.decodeFromString<AppPreferencesBackupDto>(it) }

        val manifest = entries[ENTRY_MANIFEST]?.let {
            json.decodeFromString<BackupManifest>(it)
        } ?: BackupManifest(
            formatVersion = 1,
            appVersion = "unknown",
            exportedAtEpochMs = 0L,
            hasSources = sources != null,
            hasProgressAndBookmarks = progress != null,
            hasAppPreferences = prefs != null,
            sourceCount = sources?.size ?: 0,
            mangaProgressCount = progress?.mangaRecords?.size ?: 0,
            bookmarkMangaCount = progress?.preferenceRecords?.count { it.bookmarksCsv.isNotBlank() } ?: 0
        )

        require(sources != null || progress != null || prefs != null) {
            "备份压缩包中未检测到有效的数据文件"
        }

        ParsedBackupArchive(
            manifest = manifest,
            sources = sources,
            progressAndBookmarks = progress,
            appPreferences = prefs
        )
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}

class BackupManager(
    private val context: Context,
    private val db: KedaMangaDatabase,
    private val settingsRepository: SettingsRepository
) {
    suspend fun exportToTreeUri(
        treeUriString: String,
        selection: BackupDataSelection
    ): Result<BackupExportOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            require(selection.hasAnySelected) { "请至少选择一种要导出的数据类型" }
            val treeUri = Uri.parse(treeUriString)
            val dir = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("无法访问所选导出目录，请重新选择文件夹")
            require(dir.canWrite()) { "导出目录没有写入权限，请重新授权选择" }

            val fileName = BackupArchiveCodec.buildExportFileName()
            val outDoc = dir.createFile("application/zip", fileName)
                ?: error("无法在目标目录创建备份文件")

            val sources = db.librarySourceDao().getAllSourcesOnce()
            val mangaItems = db.mangaItemDao().getAllMangaOnce()
            val prefsList = db.mangaPreferenceDao().observeAllPreferences().first()
            val appPrefs = settingsRepository.preferencesFlow.first()

            val manifest = context.contentResolver.openOutputStream(outDoc.uri)?.use { out ->
                BackupArchiveCodec.writeBackupZip(
                    outputStream = out,
                    appVersion = BuildConfig.VERSION_NAME,
                    selection = selection,
                    sources = sources,
                    mangaItems = mangaItems,
                    mangaPreferences = prefsList,
                    appPreferences = appPrefs
                )
            } ?: error("无法打开备份输出流")

            BackupExportOutcome(fileName = outDoc.name ?: fileName, manifest = manifest)
        }
    }

    suspend fun inspectBackupUri(fileUri: Uri): Result<BackupManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = context.contentResolver.openInputStream(fileUri)?.use { input ->
                BackupArchiveCodec.readBackupPayload(input).getOrThrow()
            } ?: error("无法读取所选备份文件")
            payload.manifest
        }
    }

    suspend fun importFromUri(
        fileUri: Uri,
        selection: BackupDataSelection
    ): Result<BackupImportOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            require(selection.hasAnySelected) { "请至少选择一种要导入的数据类型" }
            val payload = context.contentResolver.openInputStream(fileUri)?.use { input ->
                BackupArchiveCodec.readBackupPayload(input).getOrThrow()
            } ?: error("无法读取所选备份文件")

            var restoredSources = 0
            var restoredSafCount = 0
            var restoredProgress = 0
            var restoredPrefsCount = 0

            db.withTransaction {
                if (selection.includeSources && payload.sources != null) {
                    val sourceDao = db.librarySourceDao()
                    for (dto in payload.sources) {
                        if (dto.protocol == SourceProtocol.LOCAL_SAF) {
                            restoredSafCount++
                        }
                        sourceDao.upsertSource(dto.toEntity())
                        restoredSources++
                    }
                }

                if (selection.includeProgressAndBookmarks && payload.progressAndBookmarks != null) {
                    val mangaDao = db.mangaItemDao()
                    val prefDao = db.mangaPreferenceDao()
                    val existingManga = mangaDao.getAllMangaOnce().associateBy { it.id }

                    for (record in payload.progressAndBookmarks.mangaRecords) {
                        val current = existingManga[record.id]
                        if (current != null) {
                            mangaDao.upsert(
                                current.copy(
                                    lastReadPage = record.lastReadPage,
                                    totalPages = if (record.totalPages > 0) record.totalPages else current.totalPages,
                                    lastReadAt = record.lastReadAt,
                                    isFavorite = record.isFavorite
                                )
                            )
                        } else {
                            mangaDao.upsert(record.toEntity())
                        }
                        restoredProgress++
                    }

                    for (prefDto in payload.progressAndBookmarks.preferenceRecords) {
                        prefDao.upsertPreference(prefDto.toEntity())
                        restoredPrefsCount++
                    }
                }
            }

            val restoreAppPrefs = selection.includeAppPreferences && payload.appPreferences != null

            if (restoreAppPrefs) {
                settingsRepository.updatePreferences { cur ->
                    payload.appPreferences!!.applyTo(cur)
                }
            }

            BackupImportOutcome(
                restoredSourcesCount = restoredSources,
                restoredProgressCount = restoredProgress,
                restoredPreferenceCount = restoredPrefsCount,
                restoredPreferences = restoreAppPrefs,
                restoredLocalSafCount = restoredSafCount
            )
        }
    }
}

private fun LibrarySourceEntity.toDto() = LibrarySourceBackupDto(
    id = id,
    name = name,
    protocol = protocol,
    baseUrl = baseUrl,
    host = host,
    port = port,
    shareName = shareName,
    remotePath = remotePath,
    username = username,
    secretCredential = secretCredential,
    smbDialect = smbDialect,
    networkLoadMode = networkLoadMode,
    autoGenerateCovers = autoGenerateCovers,
    trustSelfSignedCert = trustSelfSignedCert,
    showInBookshelf = showInBookshelf,
    lastSyncedAt = lastSyncedAt,
    itemCount = itemCount
)

private fun LibrarySourceBackupDto.toEntity() = LibrarySourceEntity(
    id = id,
    name = name,
    protocol = protocol,
    baseUrl = baseUrl,
    host = host,
    port = port,
    shareName = shareName,
    remotePath = remotePath,
    username = username,
    secretCredential = secretCredential,
    smbDialect = smbDialect,
    networkLoadMode = networkLoadMode,
    autoGenerateCovers = autoGenerateCovers,
    trustSelfSignedCert = trustSelfSignedCert,
    showInBookshelf = showInBookshelf,
    lastSyncedAt = lastSyncedAt,
    itemCount = itemCount
)

private fun MangaItemEntity.toProgressDto() = MangaProgressBackupDto(
    id = id,
    sourceId = sourceId,
    title = title,
    author = author,
    tagsCsv = tagsCsv,
    format = format,
    remoteUriOrPath = remoteUriOrPath,
    totalPages = totalPages,
    lastReadPage = lastReadPage,
    lastReadAt = lastReadAt,
    addedAt = addedAt,
    fileSizeBytes = fileSizeBytes,
    isFavorite = isFavorite
)

private fun MangaProgressBackupDto.toEntity() = MangaItemEntity(
    id = id,
    sourceId = sourceId,
    title = title,
    author = author,
    tagsCsv = tagsCsv,
    format = format,
    remoteUriOrPath = remoteUriOrPath,
    coverPath = null,
    totalPages = totalPages,
    lastReadPage = lastReadPage,
    lastReadAt = lastReadAt,
    addedAt = addedAt,
    fileSizeBytes = fileSizeBytes,
    isFavorite = isFavorite
)

private fun MangaPreferenceEntity.toDto() = MangaPreferenceBackupDto(
    mangaId = mangaId,
    readingMode = readingMode,
    pageLayout = pageLayout,
    scaleFitMode = scaleFitMode,
    enhancementType = enhancementType,
    plainScaleAlgorithm = plainScaleAlgorithm,
    waifu2xPreset = waifu2xPreset,
    waifu2xNoiseLevel = waifu2xNoiseLevel,
    waifu2xScale = waifu2xScale,
    anime4kMode = anime4kMode,
    anime4kThinLines = anime4kThinLines,
    anime4kDarkenLines = anime4kDarkenLines,
    networkLoadMode = networkLoadMode,
    cropWhiteMargins = cropWhiteMargins,
    pdfRenderQuality = pdfRenderQuality,
    brightnessOverride = brightnessOverride,
    warmEyeCareAmount = warmEyeCareAmount,
    invertColors = invertColors,
    pageGapDp = pageGapDp,
    bookmarksCsv = bookmarksCsv,
    updatedAt = updatedAt
)

private fun MangaPreferenceBackupDto.toEntity() = MangaPreferenceEntity(
    mangaId = mangaId,
    readingMode = readingMode,
    pageLayout = pageLayout,
    scaleFitMode = scaleFitMode,
    enhancementType = enhancementType,
    plainScaleAlgorithm = plainScaleAlgorithm,
    waifu2xPreset = waifu2xPreset,
    waifu2xNoiseLevel = waifu2xNoiseLevel,
    waifu2xScale = waifu2xScale,
    anime4kMode = anime4kMode,
    anime4kThinLines = anime4kThinLines,
    anime4kDarkenLines = anime4kDarkenLines,
    networkLoadMode = networkLoadMode,
    cropWhiteMargins = cropWhiteMargins,
    pdfRenderQuality = pdfRenderQuality,
    brightnessOverride = brightnessOverride,
    warmEyeCareAmount = warmEyeCareAmount,
    invertColors = invertColors,
    pageGapDp = pageGapDp,
    bookmarksCsv = bookmarksCsv,
    updatedAt = updatedAt
)

private fun AppPreferences.toBackupDto() = AppPreferencesBackupDto(
    conciseMode = conciseMode,
    appLanguage = appLanguage,
    bookshelfMode = bookshelfMode,
    libraryGridColumns = libraryGridColumns,
    showLibraryHeroBanner = showLibraryHeroBanner,
    showLibraryHeroImage = showLibraryHeroImage,
    rememberLastDirectory = rememberLastDirectory,
    directorySortOrder = directorySortOrder,
    lanraragiSortOrder = lanraragiSortOrder,
    opdsSortOrder = opdsSortOrder,
    opdsBrowserViewMode = opdsBrowserViewMode,
    showHiddenFiles = showHiddenFiles,
    autoGenerateCoversDefault = autoGenerateCoversDefault,
    defaultReadingMode = defaultReadingMode,
    defaultPageLayout = defaultPageLayout,
    dualPageSeparateCover = dualPageSeparateCover,
    defaultScaleFitMode = defaultScaleFitMode,
    readerBackground = readerBackground,
    orientationPolicy = orientationPolicy,
    defaultCropMargins = defaultCropMargins,
    defaultPdfQuality = defaultPdfQuality,
    defaultWarmEyeCare = defaultWarmEyeCare,
    defaultInvertColors = defaultInvertColors,
    defaultEnhancementType = defaultEnhancementType,
    defaultPlainScaleAlgorithm = defaultPlainScaleAlgorithm,
    defaultWaifu2xPreset = defaultWaifu2xPreset,
    defaultWaifu2xNoise = defaultWaifu2xNoise,
    defaultWaifu2xScale = defaultWaifu2xScale,
    defaultAnime4kMode = defaultAnime4kMode,
    defaultAnime4kThinLines = defaultAnime4kThinLines,
    defaultAnime4kDarkenLines = defaultAnime4kDarkenLines,
    enhancementTransitionEnabled = enhancementTransitionEnabled,
    enhancementIntervalMs = enhancementIntervalMs,
    performanceDegradePolicy = performanceDegradePolicy,
    defaultNetworkLoadMode = defaultNetworkLoadMode,
    prefetchPageCount = prefetchPageCount,
    maxCacheSizeMb = maxCacheSizeMb,
    keepScreenOn = keepScreenOn,
    showReaderStatusOverlay = showReaderStatusOverlay,
    pageTurnAnimation = pageTurnAnimation,
    pageTurnStyle = pageTurnStyle,
    pageTurnDurationMs = pageTurnDurationMs,
    gestureSettings = gestureSettings
)

private fun AppPreferencesBackupDto.applyTo(current: AppPreferences): AppPreferences = current.copy(
    conciseMode = conciseMode,
    appLanguage = appLanguage,
    bookshelfMode = bookshelfMode,
    libraryGridColumns = libraryGridColumns,
    showLibraryHeroBanner = showLibraryHeroBanner,
    showLibraryHeroImage = showLibraryHeroImage,
    rememberLastDirectory = rememberLastDirectory,
    directorySortOrder = directorySortOrder,
    lanraragiSortOrder = lanraragiSortOrder,
    opdsSortOrder = opdsSortOrder,
    opdsBrowserViewMode = opdsBrowserViewMode,
    showHiddenFiles = showHiddenFiles,
    autoGenerateCoversDefault = autoGenerateCoversDefault,
    defaultReadingMode = defaultReadingMode,
    defaultPageLayout = defaultPageLayout,
    dualPageSeparateCover = dualPageSeparateCover,
    defaultScaleFitMode = defaultScaleFitMode,
    readerBackground = readerBackground,
    orientationPolicy = orientationPolicy,
    defaultCropMargins = defaultCropMargins,
    defaultPdfQuality = defaultPdfQuality,
    defaultWarmEyeCare = defaultWarmEyeCare,
    defaultInvertColors = defaultInvertColors,
    defaultEnhancementType = defaultEnhancementType,
    defaultPlainScaleAlgorithm = defaultPlainScaleAlgorithm,
    defaultWaifu2xPreset = defaultWaifu2xPreset,
    defaultWaifu2xNoise = defaultWaifu2xNoise,
    defaultWaifu2xScale = defaultWaifu2xScale,
    defaultAnime4kMode = defaultAnime4kMode,
    defaultAnime4kThinLines = defaultAnime4kThinLines,
    defaultAnime4kDarkenLines = defaultAnime4kDarkenLines,
    enhancementTransitionEnabled = enhancementTransitionEnabled,
    enhancementIntervalMs = enhancementIntervalMs,
    performanceDegradePolicy = performanceDegradePolicy,
    defaultNetworkLoadMode = defaultNetworkLoadMode,
    prefetchPageCount = prefetchPageCount,
    maxCacheSizeMb = maxCacheSizeMb,
    keepScreenOn = keepScreenOn,
    showReaderStatusOverlay = showReaderStatusOverlay,
    pageTurnAnimation = pageTurnAnimation,
    pageTurnStyle = pageTurnStyle,
    pageTurnDurationMs = pageTurnDurationMs,
    gestureSettings = gestureSettings
)
