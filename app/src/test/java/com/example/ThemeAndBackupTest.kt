package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.backup.BackupArchiveCodec
import com.example.data.backup.BackupDataSelection
import com.example.data.cache.CoverMetadataIndex
import com.example.data.cache.DirectoryRuntimeCache
import com.example.data.cache.RuntimeStorageCodec
import com.example.data.local.db.BookshelfNodeEntity
import com.example.data.local.db.BookshelfNodeKind
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.repository.MangaRepository
import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.MangaFormat
import com.example.data.model.PageTurnStyle
import com.example.data.model.SourceProtocol
import com.example.data.model.ThemeMode
import com.example.data.model.ThemePreset
import com.example.data.remote.RemoteDirectoryItem
import com.example.ui.theme.buildSlipperColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.TimeZone

class ThemeAndBackupTest {

    @Test
    fun `theme mode bookshelf mode and page turn labels match design spec`() {
        assertEquals(4, ThemeMode.entries.size)
        assertEquals("深色", ThemeMode.DARK.label)
        assertEquals("浅色", ThemeMode.LIGHT.label)
        assertEquals("OLED 纯黑", ThemeMode.AMOLED.label)
        assertEquals("跟随系统", ThemeMode.SYSTEM.label)

        assertEquals("经典模式", BookshelfMode.CLASSIC.label)
        assertEquals("分类模式", BookshelfMode.CATEGORY.label)

        assertEquals(4, PageTurnStyle.entries.size)
        assertEquals("水平滑入", PageTurnStyle.SLIDE.label)
        assertEquals("仿真翻页", PageTurnStyle.CURL_TURN.label)
        assertEquals("柔和淡入淡出", PageTurnStyle.FADE.label)
        assertEquals("层叠缩放", PageTurnStyle.STACK_ZOOM.label)

        ThemePreset.entries.forEach { preset ->
            assertFalse(
                "Preset name ${preset.name} should not contain Yokai",
                preset.name.contains("YOKAI", ignoreCase = true)
            )
            assertFalse(
                "Preset label ${preset.label} should not contain Yokai",
                preset.label.contains("yokai", ignoreCase = true) || preset.label.contains("yōkai", ignoreCase = true)
            )
        }
        assertEquals("靛蓝夜幕", ThemePreset.INDIGO_NIGHT.label)
        assertEquals(ThemePreset.INDIGO_NIGHT, ThemePreset.parseLegacy("YOKAI_INDIGO"))
    }

    @Test
    fun `all theme presets build valid light dark and oled pure black schemes`() {
        ThemePreset.entries.forEach { preset ->
            val light = buildSlipperColorScheme(
                appPreferences = AppPreferences(
                    themeMode = ThemeMode.LIGHT,
                    themePreset = preset,
                    oledPureBlack = true
                ),
                systemInDarkTheme = false
            )
            assertTrue("Light mode background must not be pure black", light.background != Color.Black)

            val dark = buildSlipperColorScheme(
                appPreferences = AppPreferences(
                    themeMode = ThemeMode.DARK,
                    themePreset = preset,
                    oledPureBlack = false
                ),
                systemInDarkTheme = false
            )
            assertTrue("Standard dark mode should retain tinted background", dark.background != Color.Black)

            val oled = buildSlipperColorScheme(
                appPreferences = AppPreferences(
                    themeMode = ThemeMode.AMOLED,
                    themePreset = preset,
                    oledPureBlack = false
                ),
                systemInDarkTheme = false
            )
            assertEquals(Color.Black, oled.background)
            assertEquals(Color.Black, oled.surface)
        }
    }

    @Test
    fun `backup zip roundtrip preserves full data and excludes bundled demo source`() {
        val sources = listOf(
            LibrarySourceEntity(
                id = "demo_bundled",
                name = "Built-in",
                protocol = SourceProtocol.BUNDLED_DEMO,
                baseUrl = "asset://demo"
            ),
            LibrarySourceEntity(
                id = "src_smb_1",
                name = "NAS Manga",
                protocol = SourceProtocol.SMB,
                baseUrl = "smb://192.168.1.10/manga",
                host = "192.168.1.10",
                port = 445,
                shareName = "manga",
                remotePath = "/comics"
            )
        )
        val items = listOf(
            MangaItemEntity(
                id = "manga_1",
                sourceId = "src_smb_1",
                title = "Volume 01",
                format = MangaFormat.CBZ_ZIP,
                remoteUriOrPath = "/comics/vol01.cbz",
                totalPages = 120,
                lastReadPage = 45,
                lastReadAt = 1_700_000_000_000L,
                isFavorite = true
            )
        )
        val mangaPrefs = listOf(
            MangaPreferenceEntity(
                mangaId = "manga_1",
                bookmarksCsv = "12,45,88"
            )
        )
        val appPrefs = AppPreferences(
            themeMode = ThemeMode.DARK,
            themePreset = ThemePreset.TIDAL_WAVE,
            oledPureBlack = true,
            bookshelfMode = BookshelfMode.CATEGORY,
            lanraragiSortOrder = LanraragiSortOrder.UPDATED_DESC,
            pageTurnAnimation = true,
            pageTurnStyle = PageTurnStyle.CURL_TURN,
            pageTurnDurationMs = 360
        )

        val baos = ByteArrayOutputStream()
        val manifest = BackupArchiveCodec.writeBackupZip(
            outputStream = baos,
            appVersion = "1.0.1",
            selection = BackupDataSelection(
                includeSources = true,
                includeProgressAndBookmarks = true,
                includeAppPreferences = true
            ),
            sources = sources,
            mangaItems = items,
            mangaPreferences = mangaPrefs,
            appPreferences = appPrefs,
            exportedAtMs = 1_750_000_000_000L
        )

        assertEquals(1, manifest.sourceCount)
        assertEquals(1, manifest.mangaProgressCount)
        assertEquals(1, manifest.bookmarkMangaCount)
        assertTrue(manifest.hasSources)
        assertTrue(manifest.hasProgressAndBookmarks)
        assertTrue(manifest.hasAppPreferences)

        val zipBytes = baos.toByteArray()
        val entryNames = mutableListOf<String>()
        val prefsEntryTextBuilder = StringBuilder()
        java.util.zip.ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryNames.add(entry.name)
                if (entry.name == "app_preferences.json") {
                    prefsEntryTextBuilder.append(zis.readBytes().toString(Charsets.UTF_8))
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertFalse("Theme settings file must not be exported", entryNames.contains("theme_settings.json"))
        assertFalse("Legacy theme file must not be exported", entryNames.contains("custom_theme.json"))
        val prefsJsonText = prefsEntryTextBuilder.toString()
        assertFalse(prefsJsonText.contains("themeMode"))
        assertFalse(prefsJsonText.contains("themePreset"))
        assertFalse(prefsJsonText.contains("oledPureBlack"))

        val parsed = BackupArchiveCodec.readBackupPayload(ByteArrayInputStream(zipBytes)).getOrThrow()
        assertEquals(1, parsed.sources?.size)
        assertEquals("src_smb_1", parsed.sources?.first()?.id)
        assertEquals(45, parsed.progressAndBookmarks?.mangaRecords?.first()?.lastReadPage)
        assertEquals("12,45,88", parsed.progressAndBookmarks?.preferenceRecords?.first()?.bookmarksCsv)
        assertEquals(BookshelfMode.CATEGORY, parsed.appPreferences?.bookshelfMode)
        assertEquals(LanraragiSortOrder.UPDATED_DESC, parsed.appPreferences?.lanraragiSortOrder)
        assertEquals(PageTurnStyle.CURL_TURN, parsed.appPreferences?.pageTurnStyle)
        assertEquals(360, parsed.appPreferences?.pageTurnDurationMs)
    }

    @Test
    fun `selective backup omits unselected categories and builds timestamp filename`() {
        val prevTz = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val fileName = BackupArchiveCodec.buildExportFileName(1_700_000_000_000L)
            assertTrue(fileName.startsWith("SlipperManga_Backup_"))
            assertTrue(fileName.endsWith(".zip"))
        } finally {
            TimeZone.setDefault(prevTz)
        }

        val baos = ByteArrayOutputStream()
        val manifest = BackupArchiveCodec.writeBackupZip(
            outputStream = baos,
            appVersion = "1.0.1",
            selection = BackupDataSelection(
                includeSources = false,
                includeProgressAndBookmarks = false,
                includeAppPreferences = true
            ),
            sources = listOf(
                LibrarySourceEntity(
                    id = "src_1",
                    name = "WebDAV",
                    protocol = SourceProtocol.WEBDAV,
                    baseUrl = "https://nas.local/dav"
                )
            ),
            mangaItems = emptyList(),
            mangaPreferences = emptyList(),
            appPreferences = AppPreferences(
                bookshelfMode = BookshelfMode.CATEGORY,
                themeMode = ThemeMode.AMOLED,
                themePreset = ThemePreset.TAKO
            )
        )

        assertFalse(manifest.hasSources)
        assertFalse(manifest.hasProgressAndBookmarks)
        assertTrue(manifest.hasAppPreferences)

        val parsed = BackupArchiveCodec.readBackupPayload(ByteArrayInputStream(baos.toByteArray())).getOrThrow()
        assertNull(parsed.sources)
        assertNull(parsed.progressAndBookmarks)
        assertNotNull(parsed.appPreferences)
        assertEquals(BookshelfMode.CATEGORY, parsed.appPreferences?.bookshelfMode)
    }

    @Test
    fun `cover metadata index migrates legacy meta files into gzipped index`() {
        val tempRoot = Files.createTempDirectory("slipper_cover_idx_test").toFile()
        try {
            val legacyMeta = File(tempRoot, "manga_legacy_01.meta")
            legacyMeta.writeText("src_smb_1\n/comics/vol01.cbz\n")

            val index = CoverMetadataIndex(tempRoot)
            val migrated = index.get("manga_legacy_01")
            assertNotNull(migrated)
            assertEquals("src_smb_1", migrated?.sourceId)
            assertEquals("/comics/vol01.cbz", migrated?.remoteTarget)
            assertFalse("Legacy plain-text .meta file should be removed after migration", legacyMeta.exists())
            assertTrue(File(tempRoot, CoverMetadataIndex.INDEX_FILE_NAME).exists())

            index.put("manga_new_02", "src_smb_1", "/comics/vol02.cbz")
            val reloaded = CoverMetadataIndex(tempRoot)
            assertEquals(2, reloaded.snapshot().size)
            assertEquals("/comics/vol02.cbz", reloaded.get("manga_new_02")?.remoteTarget)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `directory runtime cache compresses entries and enforces ttl and byte budget`() {
        val tempRoot = Files.createTempDirectory("slipper_dir_cache_test").toFile()
        try {
            val items = (1..40).map { i ->
                RemoteDirectoryItem(
                    name = "Chapter_%03d_Long_Title_For_Compression_Test.cbz".format(i),
                    fullPathOrUrl = "/library/series_a/chapter_%03d_very_long_path.cbz".format(i),
                    isDirectory = false,
                    sizeBytes = 1024L * i
                )
            }
            val rawJsonSize = RuntimeStorageCodec.json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(
                    com.example.data.cache.CachedRemoteDirItemDto.serializer()
                ),
                items.map {
                    com.example.data.cache.CachedRemoteDirItemDto(
                        name = it.name,
                        fullPathOrUrl = it.fullPathOrUrl,
                        isDirectory = it.isDirectory,
                        sizeBytes = it.sizeBytes
                    )
                }
            ).toByteArray().size
            val gzipBytes = RuntimeStorageCodec.encodeGzip(items.map { it.fullPathOrUrl })
            assertTrue("GZIP payload should be significantly smaller than raw JSON", gzipBytes.size < rawJsonSize)

            val cache = DirectoryRuntimeCache(
                runtimeDir = tempRoot,
                maxTotalBytes = 1200L,
                defaultTtlMs = 60_000L
            )
            cache.put("src_1", "/dir_a", items)
            val hit = cache.getFresh("src_1", "/dir_a")
            assertNotNull(hit)
            assertEquals(40, hit?.size)

            // Exceed byte budget so older entries get pruned
            cache.put("src_1", "/dir_b", items)
            Thread.sleep(15)
            cache.put("src_1", "/dir_c", items)
            val totalFilesSize = tempRoot.listFiles()?.sumOf { it.length() } ?: 0L
            assertTrue("Cache size ($totalFilesSize) should stay under budget (1200B)", totalFilesSize <= 1200L)

            // Expired TTL returns null and cleans up entry
            val expired = cache.getFresh("src_1", "/dir_c", ttlMs = -1L)
            assertNull(expired)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `resolveContainingFolderTrail reconstructs multi-level folder chain from indexed bookshelf nodes`() {
        val source = LibrarySourceEntity(
            id = "src_smb",
            name = "NAS",
            protocol = SourceProtocol.SMB,
            baseUrl = "smb://nas/share",
            host = "nas",
            port = 445,
            shareName = "share",
            remotePath = "/manga"
        )
        val nodes = listOf(
            BookshelfNodeEntity(
                id = "n_folder_action",
                sourceId = "src_smb",
                parentPath = "",
                pathOrUrl = "manga/Action",
                name = "Action",
                nodeKind = BookshelfNodeKind.FOLDER
            ),
            BookshelfNodeEntity(
                id = "n_folder_series",
                sourceId = "src_smb",
                parentPath = "manga/Action",
                pathOrUrl = "manga/Action/SeriesA",
                name = "SeriesA",
                nodeKind = BookshelfNodeKind.FOLDER
            ),
            BookshelfNodeEntity(
                id = "n_book_vol2",
                sourceId = "src_smb",
                parentPath = "manga/Action/SeriesA",
                pathOrUrl = "manga/Action/SeriesA/Vol02.cbz",
                name = "Vol02",
                nodeKind = BookshelfNodeKind.MANGA_ARCHIVE,
                linkedMangaId = "manga_vol2"
            )
        )
        val manga = MangaItemEntity(
            id = "manga_vol2",
            sourceId = "src_smb",
            title = "Vol02",
            format = MangaFormat.CBZ_ZIP,
            remoteUriOrPath = "manga/Action/SeriesA/Vol02.cbz"
        )

        val trail = MangaRepository.resolveContainingFolderTrailFromNodes(source, manga, nodes)
        assertNotNull(trail)
        assertEquals(2, trail?.size)
        assertEquals("Action", trail?.get(0)?.name)
        assertEquals("manga/Action", trail?.get(0)?.pathOrUrl)
        assertEquals("SeriesA", trail?.get(1)?.name)
        assertEquals("manga/Action/SeriesA", trail?.get(1)?.pathOrUrl)
    }

    @Test
    fun `resolveContainingFolderTrailFromPath falls back cleanly for unindexed WebDAV SAF and root items`() {
        val webDavSource = LibrarySourceEntity(
            id = "src_dav",
            name = "WebDAV",
            protocol = SourceProtocol.WEBDAV,
            baseUrl = "https://nas.local/dav/comics"
        )
        val nestedTrail = MangaRepository.resolveContainingFolderTrailFromPath(
            webDavSource,
            "https://nas.local/dav/comics/Sci%20Fi/Dune/Ch01.cbz"
        )
        assertEquals(2, nestedTrail.size)
        assertEquals("Sci Fi", nestedTrail[0].name)
        assertEquals("https://nas.local/dav/comics/Sci%20Fi", nestedTrail[0].pathOrUrl)
        assertEquals("Dune", nestedTrail[1].name)
        assertEquals("https://nas.local/dav/comics/Sci%20Fi/Dune", nestedTrail[1].pathOrUrl)

        val rootItemTrail = MangaRepository.resolveContainingFolderTrailFromPath(
            webDavSource,
            "https://nas.local/dav/comics/OneShot.cbz"
        )
        assertTrue(rootItemTrail.isEmpty())

        val safSource = LibrarySourceEntity(
            id = "src_saf",
            name = "Local",
            protocol = SourceProtocol.LOCAL_SAF,
            baseUrl = "content://com.android.externalstorage.documents/tree/primary%3AManga"
        )
        val safTrail = MangaRepository.resolveContainingFolderTrailFromPath(
            safSource,
            "content://com.android.externalstorage.documents/tree/primary%3AManga/document/primary%3AManga%2FComedy%2FVol1.cbz"
        )
        assertEquals(1, safTrail.size)
        assertEquals("Comedy", safTrail[0].name)
        assertTrue(safTrail[0].pathOrUrl.endsWith("primary%3AManga%2FComedy"))
    }
}
