package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.example.data.cache.CacheManager
import com.example.data.cache.CacheStats
import com.example.data.cache.CoverGenerator
import com.example.data.cache.DirectoryRuntimeCache
import com.example.data.cache.LibarchiveRarExtractor
import com.example.data.cache.OpdsBookHintDto
import com.example.data.local.db.BookshelfNodeEntity
import com.example.data.local.db.BookshelfNodeKind
import com.example.data.local.db.KedaMangaDatabase
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.local.prefs.SettingsRepository
import com.example.data.model.AppPreferences
import com.example.data.model.MangaFormat
import com.example.data.model.NetworkLoadMode
import com.example.data.model.SourceProtocol
import com.example.data.model.detectArchiveFormat
import com.example.data.remote.FtpAndHttpClient
import com.example.data.remote.HttpRangeSeekableByteSource
import com.example.data.remote.LanNetworkHelper
import com.example.data.remote.LanraragiArchive
import com.example.data.remote.LanraragiAuthorCandidate
import com.example.data.remote.LanraragiClient
import com.example.data.remote.LocalSafScanner
import com.example.data.remote.OpdsClient
import com.example.data.remote.OpdsEntry
import com.example.data.remote.OpdsFeed
import com.example.data.remote.RemoteDirectoryItem
import com.example.data.remote.RemoteSeekableRar5Reader
import com.example.data.remote.RemoteSeekableZipReader
import com.example.data.remote.SeekableByteSource
import com.example.data.remote.SmbMangaClient
import com.example.data.remote.WebDavClient
import com.example.util.NaturalSort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

data class BookshelfFolderLocation(
    val sourceId: String,
    val pathOrUrl: String,
    val name: String
)

class MangaRepository(
    private val context: Context,
    private val db: KedaMangaDatabase,
    private val settingsRepository: SettingsRepository,
    val cacheManager: CacheManager,
    private val coverGenerator: CoverGenerator,
    private val lanraragiClient: LanraragiClient,
    private val opdsClient: OpdsClient,
    private val webDavClient: WebDavClient,
    private val smbClient: SmbMangaClient,
    private val ftpAndHttpClient: FtpAndHttpClient,
    private val localSafScanner: LocalSafScanner
) {
    private val sourceDao = db.librarySourceDao()
    private val mangaDao = db.mangaItemDao()
    private val prefDao = db.mangaPreferenceDao()
    private val nodeDao = db.bookshelfNodeDao()
    private val progressPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val opdsThumbnailHints = ConcurrentHashMap<String, String>()
    private val opdsManifestHints = ConcurrentHashMap<String, String>()

    val allSources: Flow<List<LibrarySourceEntity>> = sourceDao.observeAllSources()
    val allManga: Flow<List<MangaItemEntity>> = mangaDao.observeAllManga()
    val recentHistory: Flow<List<MangaItemEntity>> = mangaDao.observeRecentHistory()
    val favoriteManga: Flow<List<MangaItemEntity>> = mangaDao.observeFavorites()
    val visibleBookshelfRootNodes: Flow<List<BookshelfNodeEntity>> = nodeDao.observeAllVisibleRootNodes()
    val visibleBookshelfAllNodes: Flow<List<BookshelfNodeEntity>> = nodeDao.observeAllVisibleNodes()
    val appPreferences: Flow<AppPreferences> = settingsRepository.preferencesFlow

    fun observeBookshelfNodesInParent(sourceId: String, parentPath: String): Flow<List<BookshelfNodeEntity>> =
        nodeDao.observeNodesInParent(sourceId, parentPath)

    suspend fun countBookshelfChildren(sourceId: String, parentPath: String): Int =
        nodeDao.countNodesInParent(sourceId, parentPath)

    suspend fun getBookshelfNodesBySource(sourceId: String): List<BookshelfNodeEntity> =
        nodeDao.getNodesBySourceOnce(sourceId)

    suspend fun getSource(sourceId: String): LibrarySourceEntity? = sourceDao.getSourceById(sourceId)

    suspend fun resolveContainingFolderTrail(
        source: LibrarySourceEntity,
        manga: MangaItemEntity
    ): List<BookshelfFolderLocation> = withContext(Dispatchers.IO) {
        if (source.protocol == SourceProtocol.OPDS ||
            source.protocol == SourceProtocol.LANRARAGI ||
            source.protocol == SourceProtocol.BUNDLED_DEMO
        ) {
            return@withContext emptyList()
        }
        val nodes = nodeDao.getNodesBySourceOnce(source.id)
        val fromNodes = resolveContainingFolderTrailFromNodes(source, manga, nodes)
        if (fromNodes != null) {
            return@withContext fromNodes
        }
        if (source.protocol == SourceProtocol.LOCAL_SAF) {
            return@withContext resolveSafContainingFolderTrail(source, manga)
        }
        resolveContainingFolderTrailFromPath(source, manga.remoteUriOrPath)
    }

    private fun resolveSafContainingFolderTrail(
        source: LibrarySourceEntity,
        manga: MangaItemEntity
    ): List<BookshelfFolderLocation> {
        return runCatching {
            val treeUri = Uri.parse(source.baseUrl)
            val itemUri = Uri.parse(manga.remoteUriOrPath)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val itemDocId = if (DocumentsContract.isDocumentUri(context, itemUri)) {
                DocumentsContract.getDocumentId(itemUri)
            } else {
                DocumentsContract.getTreeDocumentId(itemUri)
            }
            if (rootDocId.isNullOrBlank() || itemDocId.isNullOrBlank()) return@runCatching emptyList()
            val relDocSegments = extractSafRelativeParentSegments(rootDocId, itemDocId)
            if (relDocSegments.isEmpty()) return@runCatching emptyList()
            var accDocId = rootDocId
            relDocSegments.map { seg ->
                accDocId = if (accDocId.endsWith(":") || accDocId.endsWith("/")) {
                    "$accDocId$seg"
                } else {
                    "$accDocId/$seg"
                }
                val folderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, accDocId).toString()
                BookshelfFolderLocation(
                    sourceId = source.id,
                    pathOrUrl = folderUri,
                    name = seg
                )
            }
        }.getOrElse {
            resolveSafRelativeTrailFromUriStrings(source, manga.remoteUriOrPath)
        }
    }

    /**
     * Deletes any legacy bundled demo records and cached demo covers from earlier builds.
     */
    suspend fun removeLegacyBundledDemoData() = withContext(Dispatchers.IO) {
        val sources = sourceDao.getAllSourcesOnce()
        for (src in sources) {
            if (src.id == "bundled_demo_source" || src.protocol == SourceProtocol.BUNDLED_DEMO) {
                deleteSource(src.id)
            }
        }
        val items = mangaDao.getAllMangaOnce()
        for (item in items) {
            if (item.id == "bundled_starlit_drift" || item.format == MangaFormat.BUNDLED_DEMO) {
                deleteItemAndLocalCaches(item.id)
            }
        }
    }

    /**
     * Ensures any source with showInBookshelf=true that has not yet built its bookshelf_nodes
     * (e.g. after DB v3 -> v4 upgrade) populates its surface directory structure automatically.
     */
    suspend fun ensureMissingBookshelfStructuresBuilt() = withContext(Dispatchers.IO) {
        val sources = sourceDao.getAllSourcesOnce()
        for (src in sources) {
            if (src.showInBookshelf && src.protocol != SourceProtocol.BUNDLED_DEMO) {
                val existingNodes = nodeDao.getNodesBySourceOnce(src.id)
                val needsOpdsUpgrade = src.protocol == SourceProtocol.OPDS &&
                    existingNodes.any { it.nodeKind == BookshelfNodeKind.OPDS_SUBSECTION }
                if (existingNodes.isEmpty()) {
                    syncBookshelfSurfaceForSource(src.id)
                } else if (needsOpdsUpgrade) {
                    syncBookshelfStructureForSource(src.id, maxDepth = 4)
                }
            }
        }
    }

    suspend fun addAndSyncSource(source: LibrarySourceEntity): Result<Int> = withContext(Dispatchers.IO) {
        sourceDao.upsertSource(source)
        if (source.showInBookshelf || source.protocol == SourceProtocol.LOCAL_SAF) {
            syncBookshelfSurfaceForSource(source.id)
        } else {
            nodeDao.deleteBySource(source.id)
            testSourceConnection(source).map { 0 }
        }
    }

    /**
     * Mounts a network directory WITHOUT crawling deep trees or covers upfront.
     * For directory protocols with showInBookshelf=true, performs ONE connection/listing
     * of the top-level surface directory so the source mounts immediately; deeper folders
     * and covers are scanned progressively while browsing.
     */
    suspend fun addNetworkSourceQuick(source: LibrarySourceEntity): Result<String> = withContext(Dispatchers.IO) {
        sourceDao.upsertSource(source)
        if (isDirectoryProtocol(source.protocol)) {
            val rootPath = defaultRootPath(source)
            val listRes = listRemoteDirectory(source, rootPath, forceRefresh = true)
            return@withContext listRes.map { rootItems ->
                if (source.showInBookshelf) {
                    syncBookshelfSurfaceForSource(source.id, preloadedRootEntries = rootItems)
                } else {
                    nodeDao.deleteBySource(source.id)
                    sourceDao.updateSyncStats(source.id, rootItems.size, System.currentTimeMillis())
                }
                buildDirectoryProbeMessage(source, rootItems.size)
            }
        }

        val probe = testSourceConnection(source)
        if (probe.isSuccess) {
            if (source.showInBookshelf) {
                syncBookshelfSurfaceForSource(source.id)
            } else {
                nodeDao.deleteBySource(source.id)
                val rootCount = when (source.protocol) {
                    SourceProtocol.OPDS ->
                        opdsClient.fetchFeed(
                            source.baseUrl, source.username, source.secretCredential, source.trustSelfSignedCert
                        ).getOrNull()?.entries?.size ?: 0
                    SourceProtocol.LANRARAGI -> {
                        val lrrSort = settingsRepository.preferencesFlow.first().lanraragiSortOrder
                        lanraragiClient.searchArchives(
                            baseUrl = source.baseUrl,
                            apiKey = source.secretCredential,
                            start = -1,
                            sortBy = lrrSort.apiSortBy,
                            order = lrrSort.apiOrder,
                            trustSelfSigned = source.trustSelfSignedCert
                        ).getOrNull()?.size ?: 0
                    }
                    else -> 0
                }
                sourceDao.updateSyncStats(source.id, rootCount, System.currentTimeMillis())
            }
        }
        probe
    }

    suspend fun updateNetworkSource(updated: LibrarySourceEntity): Result<String> = withContext(Dispatchers.IO) {
        val existing = sourceDao.getSourceById(updated.id)
        val merged = updated.copy(
            itemCount = existing?.itemCount ?: updated.itemCount,
            lastSyncedAt = existing?.lastSyncedAt ?: updated.lastSyncedAt
        )
        sourceDao.upsertSource(merged)
        val rootChanged = existing == null ||
            defaultRootPath(existing) != defaultRootPath(merged) ||
            existing.protocol != merged.protocol ||
            existing.host != merged.host ||
            existing.shareName != merged.shareName

        if (isDirectoryProtocol(merged.protocol)) {
            val rootPath = defaultRootPath(merged)
            val listRes = listRemoteDirectory(merged, rootPath, forceRefresh = true)
            return@withContext listRes.map { rootItems ->
                if (merged.showInBookshelf) {
                    if (rootChanged) {
                        syncBookshelfSurfaceForSource(merged.id, preloadedRootEntries = rootItems)
                    } else {
                        val existingCount = nodeDao.countNodesInParent(merged.id, "")
                        if (existingCount == 0) {
                            syncBookshelfSurfaceForSource(merged.id, preloadedRootEntries = rootItems)
                        } else {
                            refreshSingleBookshelfFolder(
                                sourceId = merged.id,
                                dirPathOrUrl = rootPath,
                                folderName = merged.name,
                                forceRescanFolders = false,
                                clearSourceCache = false
                            )
                        }
                    }
                } else {
                    nodeDao.deleteBySource(merged.id)
                    sourceDao.updateSyncStats(merged.id, merged.itemCount, System.currentTimeMillis())
                }
                buildDirectoryProbeMessage(merged, rootItems.size)
            }
        }

        val probe = testSourceConnection(merged)
        if (merged.showInBookshelf) {
            if (probe.isSuccess) {
                syncBookshelfSurfaceForSource(merged.id)
            }
        } else {
            nodeDao.deleteBySource(merged.id)
            if (probe.isSuccess) {
                sourceDao.updateSyncStats(merged.id, merged.itemCount, System.currentTimeMillis())
            }
        }
        probe
    }

    suspend fun renameSource(sourceId: String, newName: String) = withContext(Dispatchers.IO) {
        val src = sourceDao.getSourceById(sourceId) ?: return@withContext
        val clean = newName.trim()
        if (clean.isNotBlank()) {
            sourceDao.upsertSource(src.copy(name = clean))
        }
    }

    suspend fun deleteSource(sourceId: String) = withContext(Dispatchers.IO) {
        val items = mangaDao.getMangaBySourceOnce(sourceId)
        for (item in items) {
            deleteItemCachesOnly(item.id)
        }
        val metaRemovedIds = cacheManager.coverMetadataIndex.removeBySource(sourceId)
        metaRemovedIds.forEach { coverId ->
            cacheManager.deleteCoverForManga(coverId)
        }
        cacheManager.directoryRuntimeCache.invalidateSource(sourceId)
        cacheManager.opdsHintsCache.removeSource(sourceId)
        nodeDao.deleteBySource(sourceId)
        mangaDao.deleteBySource(sourceId)
        sourceDao.deleteSourceById(sourceId)
    }

    suspend fun syncSource(sourceId: String): Result<Int> = withContext(Dispatchers.IO) {
        val source = sourceDao.getSourceById(sourceId)
            ?: return@withContext Result.failure(IllegalStateException("书库源不存在"))
        if (source.protocol == SourceProtocol.BUNDLED_DEMO) {
            deleteSource(source.id)
            return@withContext Result.success(0)
        }
        if (source.showInBookshelf || source.protocol == SourceProtocol.LOCAL_SAF) {
            syncBookshelfSurfaceForSource(sourceId)
        } else {
            nodeDao.deleteBySource(sourceId)
            testSourceConnection(source).map { 0 }
        }
    }

    private fun isDirectoryProtocol(protocol: SourceProtocol): Boolean = when (protocol) {
        SourceProtocol.LOCAL_SAF,
        SourceProtocol.SMB,
        SourceProtocol.WEBDAV,
        SourceProtocol.FTP,
        SourceProtocol.HTTP_INDEX -> true
        else -> false
    }

    private fun buildDirectoryProbeMessage(source: LibrarySourceEntity, entryCount: Int): String = when (source.protocol) {
        SourceProtocol.WEBDAV -> "WebDAV 连接成功: 发现 $entryCount 个条目"
        SourceProtocol.SMB -> "${source.smbDialect.label} 连接成功: 发现 $entryCount 个条目"
        SourceProtocol.FTP -> "FTP 连接成功: 发现 $entryCount 个条目"
        SourceProtocol.HTTP_INDEX -> "HTTP 目录索引连接成功: 发现 $entryCount 个条目"
        SourceProtocol.LOCAL_SAF -> "本地目录权限有效"
        else -> "连接成功: 发现 $entryCount 个条目"
    }

    /**
     * Fetches ONLY the top-level surface directory for file/folder sources so mounting
     * completes immediately without multi-level recursive crawling. Subdirectories are saved
     * with `childCountHint = -1` and scanned progressively when the user opens the bookshelf.
     */
    suspend fun syncBookshelfSurfaceForSource(
        sourceId: String,
        preloadedRootEntries: List<RemoteDirectoryItem>? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        val source = sourceDao.getSourceById(sourceId)
            ?: return@withContext Result.failure(IllegalStateException("书库源不存在"))
        if (!source.showInBookshelf && source.protocol != SourceProtocol.LOCAL_SAF) {
            nodeDao.deleteBySource(sourceId)
            return@withContext Result.success(0)
        }
        if (!isDirectoryProtocol(source.protocol)) {
            return@withContext syncBookshelfStructureForSource(sourceId, maxDepth = 4)
        }

        runCatching {
            cacheManager.directoryRuntimeCache.invalidateSource(sourceId)
            val rootPath = defaultRootPath(source)
            val rootEntries = preloadedRootEntries
                ?: listRemoteDirectory(source, rootPath, forceRefresh = true).getOrThrow()
            val existingById = mangaDao.getMangaBySourceOnce(sourceId).associateBy { it.id }
            val surfacePlan = buildSurfaceNodesForDirectory(
                source = source,
                dirPathOrUrl = rootPath,
                dirName = source.name,
                parentKey = "",
                rawEntries = rootEntries,
                existingMangaById = existingById,
                existingNodesByNormPath = emptyMap(),
                forceRescanFolders = false
            ) { id -> coverGenerator.getExistingCoverPath(id) }

            val liveMangaIds = surfacePlan.mangaItems.mapTo(HashSet()) { it.id }
            for (oldId in existingById.keys) {
                if (oldId !in liveMangaIds) {
                    deleteItemAndLocalCaches(oldId)
                }
            }

            db.withTransaction {
                nodeDao.deleteBySource(sourceId)
                nodeDao.upsertAll(surfacePlan.nodes)
                if (surfacePlan.mangaItems.isNotEmpty()) {
                    mangaDao.upsertAll(surfacePlan.mangaItems)
                }
                sourceDao.updateSyncStats(sourceId, surfacePlan.mangaItems.size, System.currentTimeMillis())
            }
            surfacePlan.nodes.size
        }
    }

    /**
     * Fetches lightweight folder/file structure for a source and stores it in bookshelf_nodes
     * according to the user's multi-level mixed-folder rules (WITHOUT crawling covers upfront).
     */
    suspend fun syncBookshelfStructureForSource(
        sourceId: String,
        maxDepth: Int = 4
    ): Result<Int> = withContext(Dispatchers.IO) {
        val source = sourceDao.getSourceById(sourceId)
            ?: return@withContext Result.failure(IllegalStateException("书库源不存在"))
        if (!source.showInBookshelf && source.protocol != SourceProtocol.LOCAL_SAF) {
            nodeDao.deleteBySource(sourceId)
            return@withContext Result.success(0)
        }

        runCatching {
            val existingById = mangaDao.getMangaBySourceOnce(sourceId).associateBy { it.id }
            val collectedNodes = mutableListOf<BookshelfNodeEntity>()
            val collectedManga = mutableListOf<MangaItemEntity>()

            when (source.protocol) {
                SourceProtocol.LOCAL_SAF,
                SourceProtocol.SMB,
                SourceProtocol.WEBDAV,
                SourceProtocol.FTP,
                SourceProtocol.HTTP_INDEX -> {
                    val rootPath = defaultRootPath(source)
                    val rootEntries = listRemoteDirectory(source, rootPath, forceRefresh = true).getOrThrow()
                    buildHierarchyNodesRecursive(
                        source = source,
                        dirPathOrUrl = rootPath,
                        dirName = source.name,
                        parentKey = "",
                        depth = 0,
                        maxDepth = maxDepth,
                        preloadedEntries = rootEntries,
                        existingMangaById = existingById,
                        outNodes = collectedNodes,
                        outManga = collectedManga
                    )
                }
                SourceProtocol.OPDS -> {
                    val crawl = opdsClient.crawlCatalogWorks(
                        rootUrl = source.baseUrl,
                        username = source.username,
                        password = source.secretCredential,
                        trustSelfSigned = source.trustSelfSignedCert
                    ).getOrThrow()
                    populateOpdsCrawledBookshelf(source, crawl.books, existingById, collectedNodes, collectedManga)
                }
                SourceProtocol.LANRARAGI -> {
                    val lrrSort = settingsRepository.preferencesFlow.first().lanraragiSortOrder
                    val arcs = lanraragiClient.searchArchives(
                        baseUrl = source.baseUrl,
                        apiKey = source.secretCredential,
                        start = -1,
                        sortBy = lrrSort.apiSortBy,
                        order = lrrSort.apiOrder,
                        trustSelfSigned = source.trustSelfSignedCert
                    ).getOrThrow()
                    arcs.forEach { arc ->
                        val mangaId = LocalSafScanner.stableId(source.id, arc.arcId)
                        val old = existingById[mangaId]
                        val cover = old?.coverPath?.takeIf { File(it).exists() }
                            ?: coverGenerator.getExistingCoverPath(mangaId)
                        collectedNodes.add(
                            BookshelfNodeEntity(
                                id = LocalSafScanner.stableId(source.id, "node::${arc.arcId}"),
                                sourceId = source.id,
                                parentPath = "",
                                pathOrUrl = arc.arcId,
                                name = arc.title,
                                nodeKind = BookshelfNodeKind.LANRARAGI_BOOK,
                                format = MangaFormat.LANRARAGI_ARCHIVE,
                                sizeBytes = arc.sizeBytes,
                                totalPages = arc.pageCount,
                                linkedMangaId = mangaId,
                                coverPath = cover
                            )
                        )
                        collectedManga.add(
                            MangaItemEntity(
                                id = mangaId,
                                sourceId = source.id,
                                title = arc.title,
                                author = arc.artist,
                                tagsCsv = arc.tags,
                                format = MangaFormat.LANRARAGI_ARCHIVE,
                                remoteUriOrPath = arc.arcId,
                                coverPath = cover,
                                totalPages = arc.pageCount,
                                lastReadPage = old?.lastReadPage ?: (arc.progress - 1).coerceAtLeast(0),
                                lastReadAt = old?.lastReadAt ?: arc.lastReadEpochMs,
                                addedAt = if (arc.dateAddedEpochMs > 0L) arc.dateAddedEpochMs else (old?.addedAt ?: System.currentTimeMillis()),
                                fileSizeBytes = arc.sizeBytes,
                                isFavorite = old?.isFavorite ?: false,
                                isCachedComplete = old?.isCachedComplete ?: false,
                                cachedArchivePath = old?.cachedArchivePath
                            )
                        )
                    }
                }
                SourceProtocol.BUNDLED_DEMO -> Unit
            }

            // Prune deleted items if full structure sync succeeded
            val liveMangaIds = collectedManga.mapTo(HashSet()) { it.id }
            for (oldId in existingById.keys) {
                if (oldId !in liveMangaIds) {
                    deleteItemAndLocalCaches(oldId)
                }
            }

            nodeDao.deleteBySource(sourceId)
            nodeDao.upsertAll(collectedNodes)
            mangaDao.upsertAll(collectedManga)
            sourceDao.updateSyncStats(sourceId, collectedManga.size, System.currentTimeMillis())
            collectedManga.size
        }
    }

    /**
     * Live-refreshes a single folder (used when entering an unexpanded folder or tapping Refresh).
     * Performs ONE direct directory listing so newly added folders/files appear immediately,
     * prunes deleted children/subtrees, and marks folders for progressive background inspection.
     */
    suspend fun refreshSingleBookshelfFolder(
        sourceId: String,
        dirPathOrUrl: String,
        folderName: String,
        forceRescanFolders: Boolean = true,
        clearSourceCache: Boolean = true
    ): Result<List<BookshelfNodeEntity>> = withContext(Dispatchers.IO) {
        val source = sourceDao.getSourceById(sourceId)
            ?: return@withContext Result.failure(IllegalStateException("书库源不存在"))

        runCatching {
            val existingById = mangaDao.getMangaBySourceOnce(sourceId).associateBy { it.id }
            val collectedNodes = mutableListOf<BookshelfNodeEntity>()
            val collectedManga = mutableListOf<MangaItemEntity>()
            val rootNormalized = normalizeNodeKey(source.protocol, defaultRootPath(source))
            val targetNormalized = normalizeNodeKey(source.protocol, dirPathOrUrl)
            val parentKey = if (targetNormalized == rootNormalized) "" else targetNormalized

            when (source.protocol) {
                SourceProtocol.OPDS -> {
                    val crawl = opdsClient.crawlCatalogWorks(
                        rootUrl = source.baseUrl,
                        username = source.username,
                        password = source.secretCredential,
                        trustSelfSigned = source.trustSelfSignedCert
                    ).getOrThrow()
                    populateOpdsCrawledBookshelf(source, crawl.books, existingById, collectedNodes, collectedManga)
                    val liveMangaIds = collectedManga.mapTo(HashSet()) { it.id }
                    for (oldId in existingById.keys) {
                        if (oldId !in liveMangaIds) {
                            deleteItemAndLocalCaches(oldId)
                        }
                    }
                    db.withTransaction {
                        nodeDao.deleteBySource(sourceId)
                        nodeDao.upsertAll(collectedNodes)
                        mangaDao.upsertAll(collectedManga)
                        sourceDao.updateSyncStats(sourceId, collectedManga.size, System.currentTimeMillis())
                    }
                    return@runCatching collectedNodes.filter { it.parentPath == parentKey }
                }
                SourceProtocol.LANRARAGI -> {
                    val lrrSort = settingsRepository.preferencesFlow.first().lanraragiSortOrder
                    val arcs = lanraragiClient.searchArchives(
                        baseUrl = source.baseUrl,
                        apiKey = source.secretCredential,
                        start = -1,
                        sortBy = lrrSort.apiSortBy,
                        order = lrrSort.apiOrder,
                        trustSelfSigned = source.trustSelfSignedCert
                    ).getOrThrow()
                    arcs.forEach { arc ->
                        val mangaId = LocalSafScanner.stableId(source.id, arc.arcId)
                        val old = existingById[mangaId]
                        val cover = old?.coverPath?.takeIf { File(it).exists() }
                            ?: coverGenerator.getExistingCoverPath(mangaId)
                        collectedNodes.add(
                            BookshelfNodeEntity(
                                id = LocalSafScanner.stableId(source.id, "node::${arc.arcId}"),
                                sourceId = source.id,
                                parentPath = "",
                                pathOrUrl = arc.arcId,
                                name = arc.title,
                                nodeKind = BookshelfNodeKind.LANRARAGI_BOOK,
                                format = MangaFormat.LANRARAGI_ARCHIVE,
                                sizeBytes = arc.sizeBytes,
                                totalPages = arc.pageCount,
                                linkedMangaId = mangaId,
                                coverPath = cover
                            )
                        )
                        collectedManga.add(
                            MangaItemEntity(
                                id = mangaId,
                                sourceId = source.id,
                                title = arc.title,
                                author = arc.artist,
                                tagsCsv = arc.tags,
                                format = MangaFormat.LANRARAGI_ARCHIVE,
                                remoteUriOrPath = arc.arcId,
                                coverPath = cover,
                                totalPages = arc.pageCount,
                                lastReadPage = old?.lastReadPage ?: (arc.progress - 1).coerceAtLeast(0),
                                lastReadAt = old?.lastReadAt ?: arc.lastReadEpochMs,
                                addedAt = if (arc.dateAddedEpochMs > 0L) arc.dateAddedEpochMs else (old?.addedAt ?: System.currentTimeMillis()),
                                fileSizeBytes = arc.sizeBytes,
                                isFavorite = old?.isFavorite ?: false,
                                isCachedComplete = old?.isCachedComplete ?: false,
                                cachedArchivePath = old?.cachedArchivePath
                            )
                        )
                    }
                    val liveMangaIds = collectedManga.mapTo(HashSet()) { it.id }
                    for (oldId in existingById.keys) {
                        if (oldId !in liveMangaIds) {
                            deleteItemAndLocalCaches(oldId)
                        }
                    }
                    db.withTransaction {
                        nodeDao.deleteBySource(sourceId)
                        nodeDao.upsertAll(collectedNodes)
                        if (collectedManga.isNotEmpty()) {
                            mangaDao.upsertAll(collectedManga)
                        }
                        sourceDao.updateSyncStats(sourceId, collectedManga.size, System.currentTimeMillis())
                    }
                    return@runCatching collectedNodes.filter { it.parentPath == parentKey }
                }
                else -> {
                    if (clearSourceCache) {
                        cacheManager.directoryRuntimeCache.invalidateSource(sourceId)
                    } else {
                        cacheManager.directoryRuntimeCache.invalidate(sourceId, dirPathOrUrl)
                    }
                    val entries = listRemoteDirectory(source, dirPathOrUrl, forceRefresh = true).getOrThrow()
                    val allSourceNodes = nodeDao.getNodesBySourceOnce(sourceId)
                    val existingParentNodes = allSourceNodes.filter { it.parentPath == parentKey }
                    val existingNodesByNormPath = existingParentNodes
                        .filter { it.nodeKind != BookshelfNodeKind.MANGA_MERGED_IMAGES }
                        .associateBy { normalizeNodeKey(source.protocol, it.pathOrUrl) }

                    val plan = buildSurfaceNodesForDirectory(
                        source = source,
                        dirPathOrUrl = dirPathOrUrl,
                        dirName = folderName,
                        parentKey = parentKey,
                        rawEntries = entries,
                        existingMangaById = existingById,
                        existingNodesByNormPath = existingNodesByNormPath,
                        forceRescanFolders = forceRescanFolders
                    ) { id -> coverGenerator.getExistingCoverPath(id) }

                    val liveNormalizedPaths = entries
                        .filter { !it.name.startsWith(".") && it.name != "@eaDir" && it.name != "#recycle" }
                        .mapTo(HashSet()) { normalizeNodeKey(source.protocol, it.fullPathOrUrl) }
                    val hasDirectMerged = plan.nodes.any { it.nodeKind == BookshelfNodeKind.MANGA_MERGED_IMAGES }

                    val removedSubtreeParentKeys = mutableListOf<String>()
                    val removedMangaIds = mutableListOf<String>()
                    for (oldNode in existingParentNodes) {
                        val normOld = normalizeNodeKey(source.protocol, oldNode.pathOrUrl)
                        when (oldNode.nodeKind) {
                            BookshelfNodeKind.FOLDER, BookshelfNodeKind.MANGA_FOLDER_IMAGES -> {
                                if (normOld !in liveNormalizedPaths) {
                                    oldNode.linkedMangaId?.let { removedMangaIds.add(it) }
                                    val (descParents, descMangaIds) = collectSubtreeDescendants(
                                        rootParentKey = normOld,
                                        protocol = source.protocol,
                                        allSourceNodes = allSourceNodes
                                    )
                                    removedSubtreeParentKeys.addAll(descParents)
                                    removedMangaIds.addAll(descMangaIds)
                                }
                            }
                            BookshelfNodeKind.MANGA_ARCHIVE -> {
                                if (normOld !in liveNormalizedPaths) {
                                    oldNode.linkedMangaId?.let { removedMangaIds.add(it) }
                                }
                            }
                            BookshelfNodeKind.MANGA_MERGED_IMAGES -> {
                                if (!hasDirectMerged) {
                                    oldNode.linkedMangaId?.let { removedMangaIds.add(it) }
                                }
                            }
                            else -> Unit
                        }
                    }

                    removedMangaIds.distinct().forEach { deleteItemAndLocalCaches(it) }
                    pruneMissingItemsInDirectory(source, dirPathOrUrl, entries)

                    db.withTransaction {
                        removedSubtreeParentKeys.distinct().chunked(400).forEach { chunk ->
                            nodeDao.deleteBySourceAndParents(sourceId, chunk)
                        }
                        nodeDao.deleteBySourceAndParent(sourceId, parentKey)
                        if (plan.nodes.isNotEmpty()) {
                            nodeDao.upsertAll(plan.nodes)
                        }
                        if (plan.mangaItems.isNotEmpty()) {
                            mangaDao.upsertAll(plan.mangaItems)
                        }
                        val updatedTotal = mangaDao.getMangaBySourceOnce(sourceId).size
                        sourceDao.updateSyncStats(sourceId, updatedTotal, System.currentTimeMillis())
                    }
                    plan.nodes
                }
            }
        }
    }

    /**
     * Progressively inspects unscanned [BookshelfNodeKind.FOLDER] nodes (with `childCountHint < 0`
     * or when refreshing) in small batches. For SMB sources, reuses ONE SMB session for the
     * whole batch so scanning dozens of folders finishes quickly without hammering handshakes.
     */
    suspend fun progressivelyScanBookshelfFolders(
        source: LibrarySourceEntity,
        folderNodes: List<BookshelfNodeEntity>,
        forceRefresh: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        val targets = folderNodes.filter {
            it.sourceId == source.id && it.nodeKind == BookshelfNodeKind.FOLDER
        }
        if (targets.isEmpty() || !isDirectoryProtocol(source.protocol)) return@withContext 0

        val listingsByNodeId = LinkedHashMap<String, List<RemoteDirectoryItem>>(targets.size)
        if (source.protocol == SourceProtocol.SMB) {
            val uncached = mutableListOf<BookshelfNodeEntity>()
            for (node in targets) {
                val cached = if (!forceRefresh) {
                    cacheManager.directoryRuntimeCache.getFresh(
                        source.id, node.pathOrUrl, DirectoryRuntimeCache.DEFAULT_TTL_MS
                    )
                } else null
                if (cached != null) {
                    listingsByNodeId[node.id] = cached
                } else {
                    uncached.add(node)
                }
            }
            if (uncached.isNotEmpty()) {
                smbClient.withShareSession(
                    host = source.host,
                    port = source.port,
                    shareName = source.shareName,
                    remotePath = defaultRootPath(source),
                    username = source.username,
                    password = source.secretCredential,
                    dialect = source.smbDialect
                ) { session ->
                    for (node in uncached) {
                        session.listDirectory(node.pathOrUrl).onSuccess { items ->
                            cacheManager.directoryRuntimeCache.put(source.id, node.pathOrUrl, items)
                            listingsByNodeId[node.id] = items
                        }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                }
            }
        } else {
            for (node in targets) {
                listRemoteDirectory(source, node.pathOrUrl, forceRefresh = forceRefresh)
                    .getOrNull()
                    ?.let { listingsByNodeId[node.id] = it }
            }
        }

        if (listingsByNodeId.isEmpty()) return@withContext 0

        val existingById = mangaDao.getMangaBySourceOnce(source.id).associateBy { it.id }
        val allSourceNodes = nodeDao.getNodesBySourceOnce(source.id)
        val liveFolderIds = allSourceNodes
            .filter { it.nodeKind == BookshelfNodeKind.FOLDER }
            .mapTo(HashSet()) { it.id }

        val nodeIdsToDelete = mutableListOf<String>()
        val parentPathsToClear = mutableListOf<String>()
        val nodesToUpsert = mutableListOf<BookshelfNodeEntity>()
        val mangaToUpsert = mutableListOf<MangaItemEntity>()
        val mangaIdsToDelete = mutableListOf<String>()

        for (node in targets) {
            if (node.id !in liveFolderIds) continue
            val rawEntries = listingsByNodeId[node.id] ?: continue
            val stepPlan = planProgressiveFolderStep(
                source = source,
                folderNode = node,
                rawEntries = rawEntries,
                existingMangaById = existingById,
                allSourceNodes = allSourceNodes,
                forceRescanGrandchildren = forceRefresh
            ) { id -> coverGenerator.getExistingCoverPath(id) }

            nodeIdsToDelete.addAll(stepPlan.nodeIdsToDelete)
            parentPathsToClear.addAll(stepPlan.parentPathsToClear)
            nodesToUpsert.addAll(stepPlan.nodesToUpsert)
            mangaToUpsert.addAll(stepPlan.mangaToUpsert)
            mangaIdsToDelete.addAll(stepPlan.mangaIdsToDelete)
        }

        if (nodeIdsToDelete.isEmpty() && parentPathsToClear.isEmpty() && nodesToUpsert.isEmpty()) {
            return@withContext 0
        }

        mangaIdsToDelete.distinct().forEach { deleteItemAndLocalCaches(it) }
        db.withTransaction {
            nodeIdsToDelete.distinct().chunked(400).forEach { chunk ->
                nodeDao.deleteByIds(chunk)
            }
            parentPathsToClear.distinct().chunked(400).forEach { chunk ->
                nodeDao.deleteBySourceAndParents(source.id, chunk)
            }
            if (nodesToUpsert.isNotEmpty()) {
                nodeDao.upsertAll(nodesToUpsert)
            }
            if (mangaToUpsert.isNotEmpty()) {
                mangaDao.upsertAll(mangaToUpsert)
            }
            val updatedTotal = mangaDao.getMangaBySourceOnce(source.id).size
            sourceDao.updateSyncStats(source.id, updatedTotal, System.currentTimeMillis())
        }
        listingsByNodeId.size
    }

    private suspend fun buildHierarchyNodesRecursive(
        source: LibrarySourceEntity,
        dirPathOrUrl: String,
        dirName: String,
        parentKey: String,
        depth: Int,
        maxDepth: Int,
        preloadedEntries: List<RemoteDirectoryItem>?,
        existingMangaById: Map<String, MangaItemEntity>,
        outNodes: MutableList<BookshelfNodeEntity>,
        outManga: MutableList<MangaItemEntity>
    ) {
        val rawEntries = preloadedEntries
            ?: listRemoteDirectory(source, dirPathOrUrl).getOrNull()
            ?: return

        val entries = rawEntries.filter { !it.name.startsWith(".") && it.name != "@eaDir" && it.name != "#recycle" }
        val childImages = entries.filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
            .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
        val childArchives = entries.filter { !it.isDirectory && NaturalSort.isArchiveFile(it.name) }
            .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
        val childDirs = entries.filter { it.isDirectory }
            .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

        // Rule: Inside directory D, if there are direct images, combine all direct images as 1 work
        if (childImages.isNotEmpty()) {
            val mangaId = LocalSafScanner.stableId(source.id, dirPathOrUrl)
            val old = existingMangaById[mangaId]
            val cover = old?.coverPath?.takeIf { File(it).exists() }
                ?: coverGenerator.getExistingCoverPath(mangaId)
            val displayName = if (parentKey.isEmpty()) {
                if (childDirs.isEmpty() && childArchives.isEmpty()) source.name else "${source.name}（散图合集）"
            } else {
                "$dirName（散图合集）"
            }
            outNodes.add(
                BookshelfNodeEntity(
                    id = LocalSafScanner.stableId(source.id, "$parentKey::merged::$dirPathOrUrl"),
                    sourceId = source.id,
                    parentPath = parentKey,
                    pathOrUrl = dirPathOrUrl,
                    name = displayName,
                    nodeKind = BookshelfNodeKind.MANGA_MERGED_IMAGES,
                    format = MangaFormat.FOLDER_IMAGES,
                    sizeBytes = childImages.sumOf { it.sizeBytes },
                    totalPages = childImages.size,
                    linkedMangaId = mangaId,
                    coverPath = cover
                )
            )
            outManga.add(
                MangaItemEntity(
                    id = mangaId,
                    sourceId = source.id,
                    title = displayName,
                    format = MangaFormat.FOLDER_IMAGES,
                    remoteUriOrPath = dirPathOrUrl,
                    coverPath = cover,
                    totalPages = childImages.size,
                    fileSizeBytes = childImages.sumOf { it.sizeBytes },
                    lastReadPage = old?.lastReadPage ?: 0,
                    lastReadAt = old?.lastReadAt ?: 0L,
                    isFavorite = old?.isFavorite ?: false,
                    isCachedComplete = old?.isCachedComplete ?: false,
                    cachedArchivePath = old?.cachedArchivePath
                )
            )
        }

        // Rule: Archives and PDFs are individual manga works
        for (arc in childArchives) {
            val mangaId = LocalSafScanner.stableId(source.id, arc.fullPathOrUrl)
            val old = existingMangaById[mangaId]
            val format = detectArchiveFormat(arc.name)
            val title = arc.name.substringBeforeLast('.')
            val cover = old?.coverPath?.takeIf { File(it).exists() }
                ?: coverGenerator.getExistingCoverPath(mangaId)
            outNodes.add(
                BookshelfNodeEntity(
                    id = LocalSafScanner.stableId(source.id, "$parentKey::arc::${arc.fullPathOrUrl}"),
                    sourceId = source.id,
                    parentPath = parentKey,
                    pathOrUrl = arc.fullPathOrUrl,
                    name = title,
                    nodeKind = BookshelfNodeKind.MANGA_ARCHIVE,
                    format = format,
                    sizeBytes = arc.sizeBytes,
                    linkedMangaId = mangaId,
                    coverPath = cover
                )
            )
            outManga.add(
                MangaItemEntity(
                    id = mangaId,
                    sourceId = source.id,
                    title = title,
                    format = format,
                    remoteUriOrPath = arc.fullPathOrUrl,
                    coverPath = cover,
                    totalPages = old?.totalPages ?: 0,
                    fileSizeBytes = arc.sizeBytes,
                    lastReadPage = old?.lastReadPage ?: 0,
                    lastReadAt = old?.lastReadAt ?: 0L,
                    isFavorite = old?.isFavorite ?: false,
                    isCachedComplete = old?.isCachedComplete ?: false,
                    cachedArchivePath = old?.cachedArchivePath
                )
            )
        }

        // Rule: Evaluate each subdirectory S
        // - If S has images AND no subdirs AND no archives -> S itself is a single MANGA_FOLDER_IMAGES
        // - Otherwise (no images OR has subdirs/archives alongside images) -> S is a FOLDER
        for (subDir in childDirs) {
            val subRaw = listRemoteDirectory(source, subDir.fullPathOrUrl).getOrNull()
            if (subRaw == null) {
                // Fallback: treat as expandable Folder so user can open it later
                outNodes.add(
                    BookshelfNodeEntity(
                        id = LocalSafScanner.stableId(source.id, "$parentKey::dir::${subDir.fullPathOrUrl}"),
                        sourceId = source.id,
                        parentPath = parentKey,
                        pathOrUrl = subDir.fullPathOrUrl,
                        name = subDir.name,
                        nodeKind = BookshelfNodeKind.FOLDER,
                        format = MangaFormat.FOLDER_IMAGES
                    )
                )
                continue
            }

            val subClean = subRaw.filter { !it.name.startsWith(".") && it.name != "@eaDir" && it.name != "#recycle" }
            val subImages = subClean.filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
            val subArchives = subClean.filter { !it.isDirectory && NaturalSort.isArchiveFile(it.name) }
            val subSubDirs = subClean.filter { it.isDirectory }

            if (subImages.isNotEmpty() && subArchives.isEmpty() && subSubDirs.isEmpty()) {
                val mangaId = LocalSafScanner.stableId(source.id, subDir.fullPathOrUrl)
                val old = existingMangaById[mangaId]
                val cover = old?.coverPath?.takeIf { File(it).exists() }
                    ?: coverGenerator.getExistingCoverPath(mangaId)
                outNodes.add(
                    BookshelfNodeEntity(
                        id = LocalSafScanner.stableId(source.id, "$parentKey::leafimg::${subDir.fullPathOrUrl}"),
                        sourceId = source.id,
                        parentPath = parentKey,
                        pathOrUrl = subDir.fullPathOrUrl,
                        name = subDir.name,
                        nodeKind = BookshelfNodeKind.MANGA_FOLDER_IMAGES,
                        format = MangaFormat.FOLDER_IMAGES,
                        sizeBytes = subImages.sumOf { it.sizeBytes },
                        totalPages = subImages.size,
                        linkedMangaId = mangaId,
                        coverPath = cover
                    )
                )
                outManga.add(
                    MangaItemEntity(
                        id = mangaId,
                        sourceId = source.id,
                        title = subDir.name,
                        format = MangaFormat.FOLDER_IMAGES,
                        remoteUriOrPath = subDir.fullPathOrUrl,
                        coverPath = cover,
                        totalPages = subImages.size,
                        fileSizeBytes = subImages.sumOf { it.sizeBytes },
                        lastReadPage = old?.lastReadPage ?: 0,
                        lastReadAt = old?.lastReadAt ?: 0L,
                        isFavorite = old?.isFavorite ?: false,
                        isCachedComplete = old?.isCachedComplete ?: false,
                        cachedArchivePath = old?.cachedArchivePath
                    )
                )
            } else {
                val childCountHint = subSubDirs.size + subArchives.size + (if (subImages.isNotEmpty()) 1 else 0)
                outNodes.add(
                    BookshelfNodeEntity(
                        id = LocalSafScanner.stableId(source.id, "$parentKey::dir::${subDir.fullPathOrUrl}"),
                        sourceId = source.id,
                        parentPath = parentKey,
                        pathOrUrl = subDir.fullPathOrUrl,
                        name = subDir.name,
                        nodeKind = BookshelfNodeKind.FOLDER,
                        format = MangaFormat.FOLDER_IMAGES,
                        childCountHint = childCountHint
                    )
                )
                if (depth < maxDepth) {
                    val childParentKey = normalizeNodeKey(source.protocol, subDir.fullPathOrUrl)
                    buildHierarchyNodesRecursive(
                        source = source,
                        dirPathOrUrl = subDir.fullPathOrUrl,
                        dirName = subDir.name,
                        parentKey = childParentKey,
                        depth = depth + 1,
                        maxDepth = maxDepth,
                        preloadedEntries = subRaw, // Reuse already-listed entries!
                        existingMangaById = existingMangaById,
                        outNodes = outNodes,
                        outManga = outManga
                    )
                }
            }
        }
    }

    private fun populateOpdsCrawledBookshelf(
        source: LibrarySourceEntity,
        books: List<OpdsEntry>,
        existingById: Map<String, MangaItemEntity>,
        outNodes: MutableList<BookshelfNodeEntity>,
        outManga: MutableList<MangaItemEntity>
    ) {
        val seenNodeIds = outNodes.mapTo(HashSet()) { it.id }
        val seenMangaIds = outManga.mapTo(HashSet()) { it.id }
        val hintBatch = LinkedHashMap<String, OpdsBookHintDto>()

        books.forEach { entry ->
            val targetUrl = entry.acquisitionUrl ?: entry.publicationManifestUrl ?: return@forEach
            val mangaId = LocalSafScanner.stableId(source.id, targetUrl)
            val nodeId = LocalSafScanner.stableId(source.id, "opdsnode::$targetUrl")
            val hintImg = entry.thumbnailUrl ?: entry.coverUrl
            if (!hintImg.isNullOrBlank()) {
                opdsThumbnailHints[mangaId] = hintImg
            }
            if (!entry.publicationManifestUrl.isNullOrBlank()) {
                opdsManifestHints[mangaId] = entry.publicationManifestUrl
            }
            if (!hintImg.isNullOrBlank() || !entry.publicationManifestUrl.isNullOrBlank() || entry.groupTitle.isNotBlank()) {
                hintBatch[mangaId] = OpdsBookHintDto(
                    thumbnailUrl = hintImg,
                    manifestUrl = entry.publicationManifestUrl,
                    groupTitle = entry.groupTitle
                )
            }
            val old = existingById[mangaId]
            val cover = old?.coverPath?.takeIf { File(it).exists() }
                ?: coverGenerator.getExistingCoverPath(mangaId)
            val tagsCsv = buildOpdsTagsCsv(entry)

            if (seenNodeIds.add(nodeId)) {
                outNodes.add(
                    BookshelfNodeEntity(
                        id = nodeId,
                        sourceId = source.id,
                        parentPath = "",
                        pathOrUrl = targetUrl,
                        name = entry.title,
                        nodeKind = BookshelfNodeKind.OPDS_BOOK,
                        format = MangaFormat.OPDS_ENTRY,
                        sizeBytes = entry.sizeBytes.takeIf { it > 0L } ?: (old?.fileSizeBytes ?: 0L),
                        totalPages = old?.totalPages ?: 0,
                        linkedMangaId = mangaId,
                        coverPath = cover
                    )
                )
            }
            if (seenMangaIds.add(mangaId)) {
                val addedTime = when {
                    entry.updatedEpochMs > 0L -> entry.updatedEpochMs
                    old != null && old.addedAt > 0L -> old.addedAt
                    else -> System.currentTimeMillis()
                }
                outManga.add(
                    MangaItemEntity(
                        id = mangaId,
                        sourceId = source.id,
                        title = entry.title,
                        author = entry.author.ifBlank { old?.author.orEmpty() },
                        tagsCsv = tagsCsv.ifBlank { old?.tagsCsv.orEmpty() },
                        format = MangaFormat.OPDS_ENTRY,
                        remoteUriOrPath = targetUrl,
                        coverPath = cover,
                        totalPages = old?.totalPages ?: 0,
                        lastReadPage = old?.lastReadPage ?: 0,
                        lastReadAt = old?.lastReadAt ?: 0L,
                        addedAt = addedTime,
                        fileSizeBytes = entry.sizeBytes.takeIf { it > 0L } ?: (old?.fileSizeBytes ?: 0L),
                        isFavorite = old?.isFavorite ?: false,
                        isCachedComplete = old?.isCachedComplete ?: false,
                        cachedArchivePath = old?.cachedArchivePath
                    )
                )
            }
        }
        if (hintBatch.isNotEmpty()) {
            cacheManager.opdsHintsCache.putAll(source.id, hintBatch)
        }
    }

    private fun buildOpdsTagsCsv(entry: OpdsEntry): String {
        val parts = LinkedHashSet<String>()
        entry.groupTitles.forEach { g ->
            val cleanG = g.trim()
            if (cleanG.isNotBlank()) parts.add("group:$cleanG")
        }
        if (entry.groupTitle.isNotBlank()) {
            parts.add("group:${entry.groupTitle.trim()}")
        }
        entry.tags.forEach { t ->
            val clean = t.trim()
            if (clean.isNotBlank()) parts.add(clean)
        }
        return parts.joinToString(", ")
    }

    /**
     * Actively fetches cover ONLY for a readable node in the currently viewed bookshelf directory,
     * saving locally and updating both bookshelf_nodes and manga_items.
     */
    suspend fun acquireCoverForBookshelfNode(
        source: LibrarySourceEntity,
        node: BookshelfNodeEntity
    ): String? = withContext(Dispatchers.IO) {
        val mangaId = node.linkedMangaId ?: return@withContext null
        coverGenerator.getExistingCoverPath(mangaId)?.let { existing ->
            if (node.coverPath != existing) {
                nodeDao.updateCoverPathByMangaId(mangaId, existing)
                if (mangaDao.getMangaById(mangaId) != null) {
                    mangaDao.updateCoverPath(mangaId, existing)
                }
            }
            writeCoverMeta(mangaId, source.id, node.pathOrUrl)
            return@withContext existing
        }
        if (!source.autoGenerateCovers) return@withContext null

        val generated: String? = when (node.nodeKind) {
            BookshelfNodeKind.FOLDER, BookshelfNodeKind.OPDS_SUBSECTION -> null
            BookshelfNodeKind.LANRARAGI_BOOK -> {
                val bytes = lanraragiClient.downloadThumbnailBytes(
                    source.baseUrl, source.secretCredential, node.pathOrUrl, source.trustSelfSignedCert
                )
                bytes?.let { coverGenerator.saveCoverFromBytes(mangaId, it) }
            }
            BookshelfNodeKind.OPDS_BOOK -> {
                val persistedHint = cacheManager.opdsHintsCache.get(source.id, mangaId)
                val thumbUrl = opdsThumbnailHints[mangaId] ?: persistedHint?.thumbnailUrl
                val thumbCover = if (!thumbUrl.isNullOrBlank()) {
                    opdsClient.downloadBytes(
                        thumbUrl, source.username, source.secretCredential, source.trustSelfSignedCert
                    )?.let { coverGenerator.saveCoverFromBytes(mangaId, it) }
                } else null

                val hasManifest = opdsManifestHints.containsKey(mangaId) || !persistedHint?.manifestUrl.isNullOrBlank()
                if (thumbCover != null) {
                    thumbCover
                } else if (!hasManifest) {
                    val formatHint = detectArchiveFormat(node.pathOrUrl)
                    val seekable = tryExtractSeekableRemoteCover(source, mangaId, node.pathOrUrl, formatHint)
                    if (seekable != null) {
                        seekable
                    } else {
                        val bytes = opdsClient.downloadBytes(
                            node.pathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
                        )
                        if (bytes != null && bytes.size <= 24 * 1024 * 1024) {
                            coverGenerator.saveCoverFromZipStream(mangaId, bytes.inputStream())
                        } else null
                    }
                } else {
                    null
                }
            }
            BookshelfNodeKind.MANGA_FOLDER_IMAGES, BookshelfNodeKind.MANGA_MERGED_IMAGES -> {
                acquireCoverLazilyForBrowserItem(
                    source,
                    RemoteDirectoryItem(
                        name = node.name,
                        fullPathOrUrl = node.pathOrUrl,
                        isDirectory = true,
                        sizeBytes = node.sizeBytes
                    )
                )
            }
            BookshelfNodeKind.MANGA_ARCHIVE -> {
                val fileName = "${node.name}.${extFromFormat(node.format, node.pathOrUrl)}"
                acquireCoverLazilyForBrowserItem(
                    source,
                    RemoteDirectoryItem(
                        name = fileName,
                        fullPathOrUrl = node.pathOrUrl,
                        isDirectory = false,
                        sizeBytes = node.sizeBytes
                    )
                )
            }
        }

        if (generated != null) {
            writeCoverMeta(mangaId, source.id, node.pathOrUrl)
            nodeDao.updateCoverPathByMangaId(mangaId, generated)
            if (mangaDao.getMangaById(mangaId) != null) {
                mangaDao.updateCoverPath(mangaId, generated)
            }
        }
        generated
    }

    suspend fun ensureMangaItemForBookshelfNode(node: BookshelfNodeEntity): String =
        withContext(Dispatchers.IO) {
            val mangaId = node.linkedMangaId ?: LocalSafScanner.stableId(node.sourceId, node.pathOrUrl)
            val existing = mangaDao.getMangaById(mangaId)
            val cover = existing?.coverPath?.takeIf { File(it).exists() }
                ?: node.coverPath?.takeIf { File(it).exists() }
                ?: coverGenerator.getExistingCoverPath(mangaId)
            val persistedManifest = cacheManager.opdsHintsCache.get(node.sourceId, mangaId)?.manifestUrl
            val knownManifest = opdsManifestHints[mangaId] ?: persistedManifest
            if (existing != null) {
                if (cover != null && existing.coverPath != cover) {
                    mangaDao.updateCoverPath(mangaId, cover)
                }
                if (node.nodeKind == BookshelfNodeKind.OPDS_BOOK &&
                    knownManifest != null &&
                    existing.remoteUriOrPath == knownManifest
                ) {
                    val src = sourceDao.getSourceById(node.sourceId)
                    if (src != null) {
                        val resolved = opdsClient.resolvePublicationAcquisition(
                            existing.remoteUriOrPath, src.username, src.secretCredential, src.trustSelfSignedCert
                        ).getOrNull()
                        if (resolved?.acquisitionUrl != null && resolved.acquisitionUrl != existing.remoteUriOrPath) {
                            mangaDao.upsert(existing.copy(remoteUriOrPath = resolved.acquisitionUrl))
                            opdsManifestHints.remove(mangaId)
                            cacheManager.opdsHintsCache.put(
                                node.sourceId,
                                mangaId,
                                OpdsBookHintDto(
                                    thumbnailUrl = opdsThumbnailHints[mangaId]
                                        ?: cacheManager.opdsHintsCache.get(node.sourceId, mangaId)?.thumbnailUrl,
                                    manifestUrl = null,
                                    groupTitle = cacheManager.opdsHintsCache.get(node.sourceId, mangaId)?.groupTitle.orEmpty()
                                )
                            )
                        }
                    }
                }
                return@withContext existing.id
            }
            var targetPath = node.pathOrUrl
            if (node.nodeKind == BookshelfNodeKind.OPDS_BOOK && knownManifest != null && targetPath == knownManifest) {
                val src = sourceDao.getSourceById(node.sourceId)
                if (src != null) {
                    val resolved = opdsClient.resolvePublicationAcquisition(
                        targetPath, src.username, src.secretCredential, src.trustSelfSignedCert
                    ).getOrNull()
                    if (resolved?.acquisitionUrl != null) {
                        targetPath = resolved.acquisitionUrl
                        opdsManifestHints.remove(mangaId)
                    }
                }
            }
            val item = MangaItemEntity(
                id = mangaId,
                sourceId = node.sourceId,
                title = node.name,
                format = node.format,
                remoteUriOrPath = targetPath,
                coverPath = cover,
                totalPages = node.totalPages,
                fileSizeBytes = node.sizeBytes
            )
            mangaDao.upsert(item)
            mangaId
        }

    suspend fun listRemoteDirectory(
        source: LibrarySourceEntity,
        pathOrUrl: String,
        forceRefresh: Boolean = false
    ): Result<List<RemoteDirectoryItem>> {
        val ttlMs = if (source.protocol == SourceProtocol.LOCAL_SAF) {
            2L * 60L * 1000L
        } else {
            DirectoryRuntimeCache.DEFAULT_TTL_MS
        }
        if (!forceRefresh) {
            cacheManager.directoryRuntimeCache.getFresh(source.id, pathOrUrl, ttlMs)?.let { cached ->
                return Result.success(cached)
            }
        }
        val liveResult = when (source.protocol) {
            SourceProtocol.LOCAL_SAF -> listLocalSafDirectory(pathOrUrl)
            SourceProtocol.WEBDAV -> webDavClient.listDirectory(
                pathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            )
            SourceProtocol.SMB -> smbClient.listDirectory(
                source.host, source.port, source.shareName, pathOrUrl,
                source.username, source.secretCredential, source.smbDialect
            )
            SourceProtocol.FTP -> ftpAndHttpClient.listFtpDirectory(
                source.host, source.port, pathOrUrl, source.username, source.secretCredential
            )
            SourceProtocol.HTTP_INDEX -> ftpAndHttpClient.listHttpDirectory(
                pathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            )
            else -> Result.success(emptyList())
        }
        liveResult.onSuccess { items ->
            if (source.protocol in setOf(
                    SourceProtocol.LOCAL_SAF,
                    SourceProtocol.WEBDAV,
                    SourceProtocol.SMB,
                    SourceProtocol.FTP,
                    SourceProtocol.HTTP_INDEX
                )
            ) {
                cacheManager.directoryRuntimeCache.put(source.id, pathOrUrl, items)
            }
        }
        return liveResult
    }

    private suspend fun listLocalSafDirectory(uriString: String): Result<List<RemoteDirectoryItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                LocalSafScanner.listDirectChildrenFast(context, uri)
            }
        }

    /**
     * Reads already-cached covers from local disk immediately (zero network/source-disk reads).
     */
    suspend fun getCachedCoversForItems(
        sourceId: String,
        items: List<RemoteDirectoryItem>
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val result = HashMap<String, String>()
        for (item in items) {
            val id = LocalSafScanner.stableId(sourceId, item.fullPathOrUrl)
            val existing = coverGenerator.getExistingCoverPath(id)
            if (existing != null) {
                result[item.fullPathOrUrl] = existing
            }
        }
        result
    }

    /**
     * Naturally acquires and caches a cover for a visible directory item during browsing,
     * saving it locally with source metadata so future views never re-hit the source drive.
     */
    suspend fun acquireCoverLazilyForBrowserItem(
        source: LibrarySourceEntity,
        item: RemoteDirectoryItem
    ): String? = withContext(Dispatchers.IO) {
        val id = LocalSafScanner.stableId(source.id, item.fullPathOrUrl)
        coverGenerator.getExistingCoverPath(id)?.let { existing ->
            writeCoverMeta(id, source.id, item.fullPathOrUrl)
            return@withContext existing
        }
        if (!source.autoGenerateCovers) return@withContext null

        val format = if (item.isDirectory) MangaFormat.FOLDER_IMAGES else detectArchiveFormat(item.name)
        if (!item.isDirectory && !NaturalSort.isArchiveFile(item.name)) {
            return@withContext null
        }

        val generatedPath = when (source.protocol) {
            SourceProtocol.LOCAL_SAF -> runCatching {
                val uri = Uri.parse(item.fullPathOrUrl)
                if (item.isDirectory) {
                    val firstImg = listLocalSafDirectory(item.fullPathOrUrl).getOrNull().orEmpty()
                        .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                        .minWithOrNull { a, b -> NaturalSort.compare(a.name, b.name) }
                    firstImg?.let { img ->
                        context.contentResolver.openInputStream(Uri.parse(img.fullPathOrUrl))?.use { st ->
                            coverGenerator.saveCoverFromBytes(id, st.readBytes())
                        }
                    }
                } else {
                    coverGenerator.saveCoverFromLocalUri(id, uri, item.name)
                }
            }.getOrNull()

            SourceProtocol.WEBDAV, SourceProtocol.SMB, SourceProtocol.FTP, SourceProtocol.HTTP_INDEX -> {
                if (item.isDirectory) {
                    val sub = listRemoteDirectory(source, item.fullPathOrUrl).getOrNull().orEmpty()
                        .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                        .minWithOrNull { a, b -> NaturalSort.compare(a.name, b.name) }
                    if (sub != null) {
                        runCatching {
                            val bytes = readRemoteBytes(source, sub.fullPathOrUrl)
                            coverGenerator.saveCoverFromBytes(id, bytes)
                        }.getOrNull()
                    } else null
                } else if (item.sizeBytes in 1..(24L * 1024 * 1024) || format == MangaFormat.CBZ_ZIP || format == MangaFormat.RAR_CBR) {
                    extractCoverFromRemoteArchive(source, id, item.name, item.fullPathOrUrl, format, item.sizeBytes)
                } else {
                    null
                }
            }
            else -> null
        }

        if (generatedPath != null) {
            writeCoverMeta(id, source.id, item.fullPathOrUrl)
            nodeDao.updateCoverPathByMangaId(id, generatedPath)
            if (mangaDao.getMangaById(id) != null) {
                mangaDao.updateCoverPath(id, generatedPath)
            }
        }
        generatedPath
    }

    suspend fun acquireOpdsCoverLazily(source: LibrarySourceEntity, entry: OpdsEntry): String? =
        withContext(Dispatchers.IO) {
            val targetUrl = entry.acquisitionUrl ?: entry.subsectionUrl ?: return@withContext null
            val id = LocalSafScanner.stableId(source.id, targetUrl)
            coverGenerator.getExistingCoverPath(id)?.let { return@withContext it }
            if (!source.autoGenerateCovers) return@withContext null
            val imgUrl = entry.thumbnailUrl ?: entry.coverUrl ?: return@withContext null
            val bytes = opdsClient.downloadBytes(
                imgUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            ) ?: return@withContext null
            val path = coverGenerator.saveCoverFromBytes(id, bytes)
            if (path != null) {
                writeCoverMeta(id, source.id, targetUrl)
                nodeDao.updateCoverPathByMangaId(id, path)
                if (mangaDao.getMangaById(id) != null) mangaDao.updateCoverPath(id, path)
            }
            path
        }

    suspend fun acquireLanraragiCoverLazily(source: LibrarySourceEntity, arc: LanraragiArchive): String? =
        withContext(Dispatchers.IO) {
            val id = LocalSafScanner.stableId(source.id, arc.arcId)
            coverGenerator.getExistingCoverPath(id)?.let { return@withContext it }
            if (!source.autoGenerateCovers) return@withContext null
            val bytes = lanraragiClient.downloadThumbnailBytes(
                source.baseUrl, source.secretCredential, arc.arcId, source.trustSelfSignedCert
            ) ?: return@withContext null
            val path = coverGenerator.saveCoverFromBytes(id, bytes)
            if (path != null) {
                writeCoverMeta(id, source.id, arc.arcId)
                nodeDao.updateCoverPathByMangaId(id, path)
                if (mangaDao.getMangaById(id) != null) mangaDao.updateCoverPath(id, path)
            }
            path
        }

    suspend fun ensureCoverFromPageBitmap(mangaId: String, bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        val manga = mangaDao.getMangaById(mangaId) ?: return@withContext null
        val src = sourceDao.getSourceById(manga.sourceId)
        if (src?.autoGenerateCovers == false) return@withContext null
        val existing = manga.coverPath?.takeIf { File(it).exists() } ?: coverGenerator.getExistingCoverPath(mangaId)
        if (existing != null) {
            if (manga.coverPath != existing) mangaDao.updateCoverPath(mangaId, existing)
            nodeDao.updateCoverPathByMangaId(mangaId, existing)
            return@withContext existing
        }
        val path = coverGenerator.saveCoverFromBitmap(mangaId, bitmap) ?: return@withContext null
        writeCoverMeta(mangaId, manga.sourceId, manga.remoteUriOrPath)
        mangaDao.updateCoverPath(mangaId, path)
        nodeDao.updateCoverPathByMangaId(mangaId, path)
        path
    }

    /**
     * When a directory listing succeeds, immediately prunes any cached covers / DB items
     * that were direct children of this directory but are now deleted on the source disk.
     */
    suspend fun pruneMissingItemsInDirectory(
        source: LibrarySourceEntity,
        dirPathOrUrl: String,
        liveItems: List<RemoteDirectoryItem>
    ) = withContext(Dispatchers.IO) {
        val liveSet = liveItems.mapTo(HashSet()) { normalizePathForCompare(source.protocol, it.fullPathOrUrl) }
        val normalizedDir = normalizePathForCompare(source.protocol, dirPathOrUrl)

        val dbItems = mangaDao.getMangaBySourceOnce(source.id)
        for (item in dbItems) {
            val normItem = normalizePathForCompare(source.protocol, item.remoteUriOrPath)
            val isDirectChild = when (source.protocol) {
                SourceProtocol.SMB, SourceProtocol.FTP, SourceProtocol.WEBDAV, SourceProtocol.HTTP_INDEX -> {
                    val parent = normItem.substringBeforeLast('/', "")
                    parent == normalizedDir && normItem != normalizedDir
                }
                else -> false
            }
            if (isDirectChild && normItem !in liveSet) {
                deleteItemAndLocalCaches(item.id)
            }
        }

        for ((coverId, metaEntry) in cacheManager.coverMetadataIndex.snapshot()) {
            if (metaEntry.sourceId == source.id) {
                val normTarget = normalizePathForCompare(source.protocol, metaEntry.remoteTarget)
                val parent = normTarget.substringBeforeLast('/', "")
                if (parent == normalizedDir && normTarget != normalizedDir && normTarget !in liveSet) {
                    deleteItemCachesOnly(coverId)
                    mangaDao.deleteById(coverId)
                }
            }
        }
    }

    /**
     * Automatically & periodically detects missing source files or deleted sources
     * and removes stale local cover files to reclaim disk space.
     */
    suspend fun pruneInvalidCoversPeriodic(force: Boolean = false): Int = withContext(Dispatchers.IO) {
        val prefs = settingsRepository.preferencesFlow.first()
        val now = System.currentTimeMillis()
        if (!force && (now - prefs.lastCoverCleanupAt) < 12L * 60 * 60 * 1000L) {
            return@withContext 0
        }

        var cleanedCount = 0
        val sources = sourceDao.getAllSourcesOnce().associateBy { it.id }
        val dbItems = mangaDao.getAllMangaOnce()
        val dbItemsById = dbItems.associateBy { it.id }

        val reachableSafRoots = mutableMapOf<String, Boolean>()
        for (item in dbItems) {
            val src = sources[item.sourceId]
            if (src == null) {
                deleteItemAndLocalCaches(item.id)
                cleanedCount++
                continue
            }
            if (src.protocol == SourceProtocol.LOCAL_SAF) {
                val rootOk = reachableSafRoots.getOrPut(src.id) {
                    runCatching { DocumentFile.fromTreeUri(context, Uri.parse(src.baseUrl))?.exists() == true }
                        .getOrDefault(false)
                }
                if (rootOk) {
                    val targetUri = Uri.parse(item.remoteUriOrPath)
                    val stillExists = runCatching {
                        val doc = DocumentFile.fromSingleUri(context, targetUri)
                        doc?.exists() ?: true
                    }.getOrDefault(true)
                    if (!stillExists) {
                        deleteItemAndLocalCaches(item.id)
                        cleanedCount++
                        continue
                    }
                }
            }
            val cp = item.coverPath
            if (!cp.isNullOrBlank() && !File(cp).exists()) {
                val resolved = coverGenerator.getExistingCoverPath(item.id).orEmpty()
                mangaDao.updateCoverPath(item.id, resolved)
                nodeDao.updateCoverPathByMangaId(item.id, resolved.ifBlank { null })
            }
        }

        val coverFiles = cacheManager.coversDir.listFiles().orEmpty()
        var remoteProbesUsed = 0
        val maxRemoteProbes = if (force) 60 else 25
        val liveCoverIds = HashSet<String>()

        for (file in coverFiles) {
            if (!file.isFile) continue
            if (!file.name.endsWith(".webp") && !file.name.endsWith(".jpg")) continue

            val id = file.name.substringBeforeLast('.')
            val metaEntry = cacheManager.coverMetadataIndex.get(id)
            val dbItem = dbItemsById[id]

            val sourceId = metaEntry?.sourceId ?: dbItem?.sourceId
            val remoteTarget = metaEntry?.remoteTarget ?: dbItem?.remoteUriOrPath

            if (sourceId == null) {
                file.delete()
                cacheManager.coverMetadataIndex.remove(id)
                cleanedCount++
                continue
            }
            val src = sources[sourceId]
            if (src == null) {
                deleteItemCachesOnly(id)
                cleanedCount++
                continue
            }
            if (remoteTarget != null && src.protocol == SourceProtocol.LOCAL_SAF) {
                val rootOk = reachableSafRoots.getOrPut(src.id) {
                    runCatching { DocumentFile.fromTreeUri(context, Uri.parse(src.baseUrl))?.exists() == true }
                        .getOrDefault(false)
                }
                if (rootOk) {
                    val exists = runCatching {
                        DocumentFile.fromSingleUri(context, Uri.parse(remoteTarget))?.exists() ?: true
                    }.getOrDefault(true)
                    if (!exists) {
                        deleteItemAndLocalCaches(id)
                        cleanedCount++
                        continue
                    }
                }
            } else if (
                remoteTarget != null &&
                remoteProbesUsed < maxRemoteProbes &&
                (force || (now - file.lastModified()) > 24L * 60 * 60 * 1000L)
            ) {
                val exists: Boolean? = when (src.protocol) {
                    SourceProtocol.WEBDAV -> {
                        remoteProbesUsed++
                        webDavClient.checkExists(
                            remoteTarget, src.username, src.secretCredential, src.trustSelfSignedCert
                        )
                    }
                    SourceProtocol.SMB -> {
                        remoteProbesUsed++
                        smbClient.checkExists(
                            src.host, src.port, src.shareName, remoteTarget,
                            src.username, src.secretCredential, src.smbDialect
                        )
                    }
                    else -> null
                }
                if (exists == false) {
                    deleteItemAndLocalCaches(id)
                    cleanedCount++
                    continue
                }
            }
            liveCoverIds.add(id)
        }

        cacheManager.coverMetadataIndex.retainKeys(liveCoverIds)
        cacheManager.directoryRuntimeCache.pruneExpired()
        cacheManager.enforceCoverBudget()
        if (force) {
            db.compactDatabase()
        }
        settingsRepository.updatePreferences { it.copy(lastCoverCleanupAt = now) }
        cleanedCount
    }

    suspend fun listLanraragiForBrowser(source: LibrarySourceEntity): Result<List<LanraragiArchive>> {
        val lrrSort = settingsRepository.preferencesFlow.first().lanraragiSortOrder
        return lanraragiClient.searchArchives(
            baseUrl = source.baseUrl,
            apiKey = source.secretCredential,
            start = -1,
            sortBy = lrrSort.apiSortBy,
            order = lrrSort.apiOrder,
            trustSelfSigned = source.trustSelfSignedCert
        )
    }

    suspend fun fetchLanraragiAuthors(sourceId: String): Result<List<LanraragiAuthorCandidate>> =
        withContext(Dispatchers.IO) {
            val source = sourceDao.getSourceById(sourceId)
                ?: return@withContext Result.failure(IllegalStateException("书库源不存在"))
            val remote = lanraragiClient.fetchAuthorCandidates(
                baseUrl = source.baseUrl,
                apiKey = source.secretCredential,
                trustSelfSigned = source.trustSelfSignedCert
            )
            if (remote.isSuccess && !remote.getOrNull().isNullOrEmpty()) {
                return@withContext remote
            }
            val localCounts = LinkedHashMap<String, Pair<String, Int>>()
            mangaDao.getMangaBySourceOnce(sourceId).forEach { item ->
                val authors = buildSet {
                    item.author.split(',').map { it.trim() }.filter { it.isNotBlank() }.forEach { add(it) }
                    LanraragiClient.extractArtistsFromTags(item.tagsCsv).forEach { add(it) }
                }
                authors.forEach { name ->
                    val key = name.lowercase()
                    val prev = localCounts[key]
                    localCounts[key] = if (prev == null) name to 1 else prev.first to (prev.second + 1)
                }
            }
            val localCandidates = localCounts.values
                .map { (name, count) -> LanraragiAuthorCandidate(name = name, namespace = "artist", weight = count) }
                .sortedWith(
                    compareByDescending<LanraragiAuthorCandidate> { it.weight }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
            if (localCandidates.isNotEmpty()) {
                Result.success(localCandidates)
            } else {
                remote
            }
        }

    suspend fun importLanraragiArchive(
        source: LibrarySourceEntity,
        arc: LanraragiArchive
    ): MangaItemEntity {
        val id = LocalSafScanner.stableId(source.id, arc.arcId)
        val existing = mangaDao.getMangaById(id)
        if (existing != null) return existing
        val coverPath = coverGenerator.getExistingCoverPath(id)
            ?: acquireLanraragiCoverLazily(source, arc)
        val entity = MangaItemEntity(
            id = id,
            sourceId = source.id,
            title = arc.title,
            author = arc.artist,
            tagsCsv = arc.tags,
            format = MangaFormat.LANRARAGI_ARCHIVE,
            remoteUriOrPath = arc.arcId,
            coverPath = coverPath,
            totalPages = arc.pageCount,
            lastReadPage = (arc.progress - 1).coerceAtLeast(0),
            lastReadAt = arc.lastReadEpochMs,
            addedAt = if (arc.dateAddedEpochMs > 0L) arc.dateAddedEpochMs else System.currentTimeMillis(),
            fileSizeBytes = arc.sizeBytes
        )
        mangaDao.upsert(entity)
        return entity
    }

    private suspend fun extractCoverFromRemoteArchive(
        source: LibrarySourceEntity,
        id: String,
        fileName: String,
        remotePathOrUrl: String,
        format: MangaFormat,
        knownSizeBytes: Long
    ): String? {
        if (source.protocol in setOf(SourceProtocol.SMB, SourceProtocol.WEBDAV, SourceProtocol.HTTP_INDEX, SourceProtocol.OPDS)) {
            val seekableCover = tryExtractSeekableRemoteCover(source, id, remotePathOrUrl, format)
            if (seekableCover != null) return seekableCover
        }
        if (knownSizeBytes > 24L * 1024 * 1024) return null
        return runCatching {
            val bytes = readRemoteBytes(source, remotePathOrUrl)
            when (format) {
                MangaFormat.CBZ_ZIP -> coverGenerator.saveCoverFromZipStream(id, bytes.inputStream())
                MangaFormat.RAR_CBR, MangaFormat.SEVENZ_CB7, MangaFormat.PDF -> {
                    val ext = NaturalSort.fileExtension(fileName).ifBlank { "tmp" }
                    val tmpFile = cacheManager.getArchiveCacheFile("${id}_covertmp", ext)
                    try {
                        tmpFile.writeBytes(bytes)
                        coverGenerator.saveCoverFromArchiveFile(id, tmpFile, format)
                    } finally {
                        tmpFile.delete()
                    }
                }
                else -> null
            }
        }.getOrNull()
    }

    private suspend fun tryExtractSeekableRemoteCover(
        source: LibrarySourceEntity,
        id: String,
        remotePathOrUrl: String,
        format: MangaFormat
    ): String? {
        suspend fun openSource(requireZip: Boolean): SeekableByteSource? {
            val res = when (source.protocol) {
                SourceProtocol.SMB -> smbClient.openSeekableSource(
                    source.host, source.port, source.shareName, remotePathOrUrl,
                    source.username, source.secretCredential, source.smbDialect
                )
                SourceProtocol.WEBDAV, SourceProtocol.HTTP_INDEX, SourceProtocol.OPDS ->
                    HttpRangeSeekableByteSource.open(
                        remotePathOrUrl,
                        source.username,
                        source.secretCredential,
                        source.trustSelfSignedCert,
                        requireZipSignature = requireZip
                    )
                else -> return null
            }
            return res.getOrNull()
        }

        if (format == MangaFormat.CBZ_ZIP) {
            return runCatching {
                val src = openSource(requireZip = true) ?: return@runCatching null
                RemoteSeekableZipReader.open(src).use { zip ->
                    val first = zip.entries
                        .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) && (it.flags and 0x0001) == 0 }
                        .minWithOrNull { a, b -> NaturalSort.compare(a.name, b.name) }
                        ?: return@use null
                    val bytes = zip.readEntryBytes(first)
                    coverGenerator.saveCoverFromBytes(id, bytes)
                }
            }.getOrNull()
        }

        if (format == MangaFormat.RAR_CBR) {
            return runCatching {
                val src = openSource(requireZip = false) ?: return@runCatching null
                RemoteSeekableRar5Reader.open(src).use { rar5 ->
                    val first = rar5.entries
                        .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) && !it.isEncrypted }
                        .minWithOrNull { a, b -> NaturalSort.compare(a.name, b.name) }
                        ?: return@use null
                    if (rar5.canRandomAccess(first)) {
                        val bytes = rar5.readStoredEntryBytes(first)
                        return@use coverGenerator.saveCoverFromBytes(id, bytes)
                    }
                    // Compressed/solid RAR5: fetch only the prefix covering the first sorted image (capped at 12 MB)
                    if (!LibarchiveRarExtractor.isAvailable()) return@use null
                    val neededEnd = first.dataOffset + first.packedSize + 1024L
                    val capBytes = 12L * 1024 * 1024
                    if (neededEnd !in 1..capBytes) return@use null
                    val prefixBytes = src.readRange(0L, minOf(src.size, neededEnd).toInt())
                    var extractedFile: File? = null
                    var cancelled = false
                    try {
                        LibarchiveRarExtractor.streamExtractFromInputStream(
                            inputStream = prefixBytes.inputStream(),
                            tempWorkDir = cacheManager.archivesDir,
                            isCancelled = { cancelled }
                        ) { entryName, tmpFile ->
                            if (entryName.replace('\\', '/') == first.name.replace('\\', '/') || extractedFile == null) {
                                extractedFile?.delete()
                                extractedFile = tmpFile
                                if (entryName.replace('\\', '/') == first.name.replace('\\', '/')) {
                                    cancelled = true
                                }
                            } else {
                                tmpFile.delete()
                            }
                        }
                        val target = extractedFile ?: return@use null
                        coverGenerator.saveCoverFromBytes(id, target.readBytes())
                    } finally {
                        extractedFile?.delete()
                    }
                }
            }.getOrNull()
        }
        return null
    }

    private suspend fun readRemoteBytes(source: LibrarySourceEntity, pathOrUrl: String): ByteArray {
        return when (source.protocol) {
            SourceProtocol.WEBDAV -> webDavClient.downloadBytes(
                pathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            )
            SourceProtocol.SMB -> smbClient.readFileBytes(
                source.host, source.port, source.shareName, pathOrUrl,
                source.username, source.secretCredential, source.smbDialect
            )
            SourceProtocol.FTP -> ftpAndHttpClient.readFtpFileBytes(
                source.host, source.port, pathOrUrl, source.username, source.secretCredential
            )
            SourceProtocol.HTTP_INDEX, SourceProtocol.OPDS -> {
                opdsClient.downloadBytes(
                    pathOrUrl, source.username, source.secretCredential, source.trustSelfSignedCert
                ) ?: error("下载失败")
            }
            else -> error("不支持读取")
        }
    }

    suspend fun fetchOpdsAuthors(sourceId: String): List<LanraragiAuthorCandidate> =
        withContext(Dispatchers.IO) {
            val localCounts = LinkedHashMap<String, Pair<String, Int>>()
            mangaDao.getMangaBySourceOnce(sourceId).forEach { item ->
                item.author.split(',', '、', ';')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .forEach { name ->
                        val key = name.lowercase()
                        val prev = localCounts[key]
                        localCounts[key] = if (prev == null) name to 1 else prev.first to (prev.second + 1)
                    }
            }
            localCounts.values
                .map { (name, count) -> LanraragiAuthorCandidate(name = name, namespace = "author", weight = count) }
                .sortedWith(
                    compareByDescending<LanraragiAuthorCandidate> { it.weight }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
        }

    suspend fun fetchOpdsGroups(sourceId: String): List<Pair<String, Int>> =
        withContext(Dispatchers.IO) {
            val counts = LinkedHashMap<String, Pair<String, Int>>()
            mangaDao.getMangaBySourceOnce(sourceId).forEach { item ->
                item.tagsCsv.split(',')
                    .map { it.trim() }
                    .filter { it.startsWith("group:", ignoreCase = true) }
                    .map { it.substringAfter(':').trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .forEach { grp ->
                        val key = grp.lowercase()
                        val prev = counts[key]
                        counts[key] = if (prev == null) grp to 1 else prev.first to (prev.second + 1)
                    }
            }
            counts.values
                .sortedWith(
                    compareByDescending<Pair<String, Int>> { it.second }
                        .thenComparator { a, b -> NaturalSort.compare(a.first, b.first) }
                )
        }

    suspend fun browseOpdsFeed(source: LibrarySourceEntity, feedUrl: String): Result<OpdsFeed> {
        return opdsClient.fetchFeed(
            feedUrl, source.username, source.secretCredential, source.trustSelfSignedCert
        )
    }

    suspend fun browseOpdsFeedForBrowser(
        source: LibrarySourceEntity,
        feedUrl: String,
        isRootEntry: Boolean
    ): Result<OpdsFeed> {
        return opdsClient.fetchFeedForBrowser(
            feedUrl = feedUrl,
            username = source.username,
            password = source.secretCredential,
            trustSelfSigned = source.trustSelfSignedCert,
            isRootEntry = isRootEntry
        )
    }

    suspend fun importOpdsEntry(source: LibrarySourceEntity, entry: OpdsEntry): MangaItemEntity {
        val resolvedEntry = if (!entry.publicationManifestUrl.isNullOrBlank()) {
            opdsClient.resolvePublicationAcquisition(
                entry.publicationManifestUrl,
                source.username,
                source.secretCredential,
                source.trustSelfSignedCert
            ).getOrNull() ?: entry
        } else {
            entry
        }
        val acqUrl = resolvedEntry.acquisitionUrl ?: entry.acquisitionUrl ?: entry.subsectionUrl ?: source.baseUrl
        val id = LocalSafScanner.stableId(source.id, acqUrl)
        val existing = mangaDao.getMangaById(id)
        if (existing != null) return existing
        val coverPath = coverGenerator.getExistingCoverPath(id) ?: acquireOpdsCoverLazily(source, resolvedEntry)
        val hintImg = resolvedEntry.thumbnailUrl ?: resolvedEntry.coverUrl ?: entry.thumbnailUrl ?: entry.coverUrl
        if (!hintImg.isNullOrBlank()) {
            opdsThumbnailHints[id] = hintImg
            cacheManager.opdsHintsCache.put(
                source.id,
                id,
                OpdsBookHintDto(
                    thumbnailUrl = hintImg,
                    manifestUrl = null,
                    groupTitle = resolvedEntry.groupTitle.ifBlank { entry.groupTitle }
                )
            )
        }
        val tagsCsv = buildOpdsTagsCsv(
            resolvedEntry.copy(
                groupTitle = resolvedEntry.groupTitle.ifBlank { entry.groupTitle },
                tags = (entry.tags + resolvedEntry.tags).distinct()
            )
        )
        val addedTime = when {
            resolvedEntry.updatedEpochMs > 0L -> resolvedEntry.updatedEpochMs
            entry.updatedEpochMs > 0L -> entry.updatedEpochMs
            else -> System.currentTimeMillis()
        }
        val entity = MangaItemEntity(
            id = id,
            sourceId = source.id,
            title = resolvedEntry.title.ifBlank { entry.title },
            author = resolvedEntry.author.ifBlank { entry.author },
            tagsCsv = tagsCsv,
            format = MangaFormat.OPDS_ENTRY,
            remoteUriOrPath = acqUrl,
            coverPath = coverPath,
            addedAt = addedTime,
            fileSizeBytes = maxOf(resolvedEntry.sizeBytes, entry.sizeBytes)
        )
        mangaDao.upsert(entity)
        return entity
    }

    suspend fun importRemoteItemAsManga(
        source: LibrarySourceEntity,
        item: RemoteDirectoryItem
    ): MangaItemEntity {
        val id = LocalSafScanner.stableId(source.id, item.fullPathOrUrl)
        val existing = mangaDao.getMangaById(id)
        val format = if (item.isDirectory) {
            MangaFormat.FOLDER_IMAGES
        } else {
            detectArchiveFormat(item.name)
        }
        val coverPath = existing?.coverPath?.takeIf { File(it).exists() }
            ?: coverGenerator.getExistingCoverPath(id)
            ?: acquireCoverLazilyForBrowserItem(source, item)

        val entity = existing?.copy(coverPath = coverPath ?: existing.coverPath) ?: MangaItemEntity(
            id = id,
            sourceId = source.id,
            title = if (item.isDirectory) item.name else item.name.substringBeforeLast('.'),
            format = format,
            remoteUriOrPath = item.fullPathOrUrl,
            coverPath = coverPath,
            fileSizeBytes = item.sizeBytes
        )
        mangaDao.upsert(entity)
        return entity
    }

    suspend fun testSourceConnection(source: LibrarySourceEntity): Result<String> {
        return when (source.protocol) {
            SourceProtocol.LANRARAGI -> lanraragiClient.testConnection(
                source.baseUrl, source.secretCredential, source.trustSelfSignedCert
            ).map { "连接成功: ${it.name} (${it.version})" }
            SourceProtocol.OPDS -> opdsClient.fetchFeed(
                source.baseUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            ).map { feed ->
                val countSummary = if (feed.isOpds2) {
                    "分类 ${feed.navigationItems.size} · 分组 ${feed.groups.size} · 书籍 ${feed.publications.size}"
                } else {
                    "${feed.entries.size} 项"
                }
                "OPDS 目录连接成功: ${feed.title} ($countSummary)"
            }
            SourceProtocol.WEBDAV -> webDavClient.listDirectory(
                source.baseUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            ).map { "WebDAV 连接成功: 发现 ${it.size} 个条目" }
            SourceProtocol.SMB -> smbClient.listDirectory(
                source.host, source.port, source.shareName, source.remotePath,
                source.username, source.secretCredential, source.smbDialect
            ).map { "${source.smbDialect.label} 连接成功: 发现 ${it.size} 个条目" }
            SourceProtocol.FTP -> ftpAndHttpClient.listFtpDirectory(
                source.host, source.port, source.remotePath, source.username, source.secretCredential
            ).map { "FTP 连接成功: 发现 ${it.size} 个条目" }
            SourceProtocol.HTTP_INDEX -> ftpAndHttpClient.listHttpDirectory(
                source.baseUrl, source.username, source.secretCredential, source.trustSelfSignedCert
            ).map { "HTTP 目录索引连接成功: 发现 ${it.size} 个条目" }
            SourceProtocol.LOCAL_SAF -> Result.success("本地目录权限有效")
            SourceProtocol.BUNDLED_DEMO -> Result.success("已移除内置示例")
        }
    }

    suspend fun createPageSession(
        mangaId: String,
        overrideLoadMode: NetworkLoadMode? = null
    ): Result<MangaPageSession> = withContext(Dispatchers.IO) {
        runCatching {
            val manga = mangaDao.getMangaById(mangaId) ?: error("漫画记录不存在")
            val source = sourceDao.getSourceById(manga.sourceId)
            val appPrefs = settingsRepository.preferencesFlow.first()
            val mangaPrefs = prefDao.getPreference(mangaId)
            val loadMode = overrideLoadMode
                ?: mangaPrefs?.networkLoadMode
                ?: source?.networkLoadMode
                ?: appPrefs.defaultNetworkLoadMode

            val pdfQuality = mangaPrefs?.pdfRenderQuality ?: appPrefs.defaultPdfQuality

            MangaPageSession(
                context = context,
                manga = manga,
                source = source,
                loadMode = loadMode,
                prefetchCount = appPrefs.prefetchPageCount,
                initialPdfQuality = pdfQuality,
                cacheManager = cacheManager,
                lanraragiClient = lanraragiClient,
                webDavClient = webDavClient,
                smbClient = smbClient,
                ftpAndHttpClient = ftpAndHttpClient,
                opdsClient = opdsClient
            )
        }
    }

    fun observeManga(mangaId: String): Flow<MangaItemEntity?> = mangaDao.observeMangaById(mangaId)

    fun observeMangaPreference(mangaId: String): Flow<MangaPreferenceEntity?> =
        prefDao.observePreference(mangaId)

    suspend fun getOrCreateMangaPreference(mangaId: String): MangaPreferenceEntity {
        val existing = prefDao.getPreference(mangaId)
        if (existing != null) return existing
        val appPrefs = settingsRepository.preferencesFlow.first()
        val manga = mangaDao.getMangaById(mangaId)
        val src = manga?.let { sourceDao.getSourceById(it.sourceId) }
        val defaultPref = MangaPreferenceEntity(
            mangaId = mangaId,
            readingMode = appPrefs.defaultReadingMode,
            pageLayout = appPrefs.defaultPageLayout,
            scaleFitMode = appPrefs.defaultScaleFitMode,
            enhancementType = appPrefs.defaultEnhancementType,
            plainScaleAlgorithm = appPrefs.defaultPlainScaleAlgorithm,
            waifu2xPreset = appPrefs.defaultWaifu2xPreset,
            waifu2xNoiseLevel = appPrefs.defaultWaifu2xPreset.noiseLevel ?: appPrefs.defaultWaifu2xNoise,
            waifu2xScale = appPrefs.defaultWaifu2xPreset.scale,
            anime4kMode = appPrefs.defaultAnime4kMode,
            anime4kThinLines = appPrefs.defaultAnime4kThinLines,
            anime4kDarkenLines = appPrefs.defaultAnime4kDarkenLines,
            networkLoadMode = src?.networkLoadMode ?: appPrefs.defaultNetworkLoadMode,
            cropWhiteMargins = appPrefs.defaultCropMargins,
            pdfRenderQuality = appPrefs.defaultPdfQuality,
            warmEyeCareAmount = appPrefs.defaultWarmEyeCare,
            invertColors = appPrefs.defaultInvertColors
        )
        prefDao.upsertPreference(defaultPref)
        return defaultPref
    }

    suspend fun saveMangaPreference(pref: MangaPreferenceEntity) {
        prefDao.upsertPreference(pref.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun getMangaOnce(mangaId: String): MangaItemEntity? = mangaDao.getMangaById(mangaId)

    fun observeReadingProgressCount(): Flow<Int> = mangaDao.observeReadingProgressCount()

    suspend fun clearMangaProgress(mangaId: String) {
        mangaDao.clearMangaProgress(mangaId)
    }

    suspend fun clearAllReadingProgress() {
        mangaDao.clearAllReadingProgress()
    }

    suspend fun removeBookmarkPage(mangaId: String, pageIndex: Int) {
        val pref = getOrCreateMangaPreference(mangaId)
        val updated = pref.bookmarkSet().filter { it != pageIndex }.sorted().joinToString(",")
        saveMangaPreference(pref.copy(bookmarksCsv = updated))
    }

    suspend fun updateReadProgress(mangaId: String, page: Int, totalPages: Int) {
        mangaDao.updateReadProgress(mangaId, page, totalPages, System.currentTimeMillis())
        val manga = mangaDao.getMangaById(mangaId)
        if (manga?.format == MangaFormat.LANRARAGI_ARCHIVE) {
            val src = sourceDao.getSourceById(manga.sourceId)
            if (src != null) {
                lanraragiClient.syncProgress(
                    src.baseUrl, src.secretCredential, manga.remoteUriOrPath, page + 1, src.trustSelfSignedCert
                )
            }
        }
    }

    fun flushReadProgressAsync(mangaId: String, page: Int, totalPages: Int) {
        if (totalPages <= 0) return
        progressPersistScope.launch {
            runCatching { updateReadProgress(mangaId, page, totalPages) }
        }
    }

    suspend fun toggleFavorite(mangaId: String, favorite: Boolean) {
        mangaDao.setFavorite(mangaId, favorite)
    }

    suspend fun updateAppPreferences(transform: (AppPreferences) -> AppPreferences) {
        settingsRepository.updatePreferences(transform)
    }

    suspend fun getCacheStats(): CacheStats = cacheManager.computeStats()

    suspend fun enforceCacheBudget() {
        val prefs = settingsRepository.preferencesFlow.first()
        cacheManager.enforceCacheLimit(prefs.maxCacheSizeMb)
    }

    suspend fun compactRuntimeStorage(): Int = withContext(Dispatchers.IO) {
        val cleaned = pruneInvalidCoversPeriodic(force = true)
        enforceCacheBudget()
        db.compactDatabase()
        cleaned
    }

    suspend fun clearPagesAndArchivesCache() {
        cacheManager.clearPagesAndArchives()
        mangaDao.clearAllCachedArchiveFlags()
    }

    suspend fun clearCoversCache() {
        cacheManager.clearCoversCache()
        mangaDao.clearGeneratedCoverPaths()
        nodeDao.clearAllCoverPaths()
    }

    suspend fun clearAllCache() {
        cacheManager.clearAllCache()
        mangaDao.clearAllCachedArchiveFlags()
        mangaDao.clearGeneratedCoverPaths()
        nodeDao.clearAllCoverPaths()
        db.compactDatabase()
    }

    fun defaultRootPath(source: LibrarySourceEntity): String = defaultRootPathStatic(source)

    fun normalizeNodeKey(protocol: SourceProtocol, raw: String): String =
        normalizeNodeKeyStatic(protocol, raw)

    private fun extFromFormat(format: MangaFormat, fallbackPath: String): String {
        val ext = NaturalSort.fileExtension(fallbackPath)
        if (ext.isNotBlank()) return ext
        return when (format) {
            MangaFormat.PDF -> "pdf"
            MangaFormat.RAR_CBR -> "cbr"
            MangaFormat.SEVENZ_CB7 -> "cb7"
            else -> "cbz"
        }
    }

    private fun writeCoverMeta(mangaId: String, sourceId: String, remoteUriOrPath: String) {
        cacheManager.coverMetadataIndex.put(mangaId, sourceId, remoteUriOrPath)
    }

    private fun deleteItemCachesOnly(mangaId: String) {
        cacheManager.deleteCoverForManga(mangaId)
        runCatching { cacheManager.getMangaPageCacheDir(mangaId).deleteRecursively() }
        val safeId = mangaId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        cacheManager.archivesDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("$safeId.")) f.delete()
        }
    }

    private suspend fun deleteItemAndLocalCaches(mangaId: String) {
        deleteItemCachesOnly(mangaId)
        mangaDao.deleteById(mangaId)
    }

    private fun normalizePathForCompare(protocol: SourceProtocol, raw: String): String {
        return when (protocol) {
            SourceProtocol.WEBDAV, SourceProtocol.HTTP_INDEX ->
                LanNetworkHelper.normalizeHttpUrl(raw).trimEnd('/')
            SourceProtocol.SMB -> raw.replace('\\', '/').trim('/')
            SourceProtocol.FTP -> "/" + raw.trim('/')
            else -> raw.trimEnd('/')
        }
    }

    companion object {
        fun defaultRootPathStatic(source: LibrarySourceEntity): String = when (source.protocol) {
            SourceProtocol.SMB -> SmbMangaClient.resolveEffectiveRemotePath(
                source.host, source.shareName, source.remotePath
            )
            SourceProtocol.FTP -> source.remotePath.ifBlank { "/" }
            else -> LanNetworkHelper.normalizeHttpUrl(source.baseUrl)
        }

        fun normalizeNodeKeyStatic(protocol: SourceProtocol, raw: String): String {
            return when (protocol) {
                SourceProtocol.OPDS -> LanNetworkHelper.normalizeHttpUrl(raw).let { u ->
                    if (u.contains('?')) u else u.trimEnd('/')
                }
                SourceProtocol.WEBDAV, SourceProtocol.HTTP_INDEX ->
                    LanNetworkHelper.normalizeHttpUrl(raw).trimEnd('/')
                SourceProtocol.SMB -> raw.replace('\\', '/').trim('/')
                SourceProtocol.FTP -> "/" + raw.trim('/')
                else -> raw.trimEnd('/')
            }
        }

        fun resolveContainingFolderTrailFromNodes(
            source: LibrarySourceEntity,
            manga: MangaItemEntity,
            nodes: List<BookshelfNodeEntity>
        ): List<BookshelfFolderLocation>? {
            if (nodes.isEmpty()) return null
            val targetNorm = normalizeNodeKeyStatic(source.protocol, manga.remoteUriOrPath)
            val matched = nodes.firstOrNull { it.linkedMangaId == manga.id }
                ?: nodes.firstOrNull {
                    it.nodeKind != BookshelfNodeKind.FOLDER &&
                        normalizeNodeKeyStatic(source.protocol, it.pathOrUrl) == targetNorm
                }
                ?: return null

            if (matched.parentPath.isBlank()) return emptyList()

            val folderByNorm = nodes
                .filter { it.nodeKind == BookshelfNodeKind.FOLDER }
                .associateBy { normalizeNodeKeyStatic(source.protocol, it.pathOrUrl) }

            val trail = ArrayDeque<BookshelfFolderLocation>()
            val visited = HashSet<String>()
            var curKey = matched.parentPath
            while (curKey.isNotBlank() && visited.add(curKey)) {
                val folder = folderByNorm[curKey] ?: return null
                trail.addFirst(
                    BookshelfFolderLocation(
                        sourceId = source.id,
                        pathOrUrl = folder.pathOrUrl,
                        name = folder.name
                    )
                )
                curKey = folder.parentPath
            }
            return trail.toList()
        }

        fun resolveContainingFolderTrailFromPath(
            source: LibrarySourceEntity,
            itemPathOrUrl: String
        ): List<BookshelfFolderLocation> {
            if (source.protocol == SourceProtocol.OPDS ||
                source.protocol == SourceProtocol.LANRARAGI ||
                source.protocol == SourceProtocol.BUNDLED_DEMO
            ) {
                return emptyList()
            }
            if (source.protocol == SourceProtocol.LOCAL_SAF) {
                return resolveSafRelativeTrailFromUriStrings(source, itemPathOrUrl)
            }
            val rootNorm = normalizeNodeKeyStatic(source.protocol, defaultRootPathStatic(source))
            val itemNorm = normalizeNodeKeyStatic(source.protocol, itemPathOrUrl)
            if (itemNorm.isBlank() || itemNorm == rootNorm) return emptyList()

            val relative = when {
                rootNorm.isEmpty() -> itemNorm.trimStart('/')
                rootNorm == "/" -> itemNorm.trimStart('/')
                itemNorm.startsWith("$rootNorm/") -> itemNorm.removePrefix("$rootNorm/")
                itemNorm.startsWith(rootNorm, ignoreCase = true) ->
                    itemNorm.substring(rootNorm.length).trimStart('/')
                else -> return emptyList()
            }

            val segments = relative.split('/').filter { it.isNotBlank() }
            if (segments.size <= 1) return emptyList()

            val parentSegments = segments.dropLast(1)
            var acc = rootNorm
            return parentSegments.map { seg ->
                acc = when {
                    acc.isEmpty() -> seg
                    acc == "/" -> "/$seg"
                    else -> "$acc/$seg"
                }
                val displayName = decodeSegmentName(seg)
                BookshelfFolderLocation(
                    sourceId = source.id,
                    pathOrUrl = acc,
                    name = displayName
                )
            }
        }

        internal fun extractSafRelativeParentSegments(rootDocId: String, itemDocId: String): List<String> {
            if (itemDocId == rootDocId || !itemDocId.startsWith(rootDocId)) return emptyList()
            val rel = itemDocId.removePrefix(rootDocId).trimStart('/')
            val parts = rel.split('/').filter { it.isNotBlank() }
            return if (parts.size <= 1) emptyList() else parts.dropLast(1)
        }

        internal fun resolveSafRelativeTrailFromUriStrings(
            source: LibrarySourceEntity,
            itemUriString: String
        ): List<BookshelfFolderLocation> {
            val treeMarker = "/tree/"
            val docMarker = "/document/"
            val treeEncoded = source.baseUrl.substringAfter(treeMarker, "").substringBefore('/')
            val docEncoded = itemUriString.substringAfter(docMarker, "")
            if (treeEncoded.isBlank() || docEncoded.isBlank()) return emptyList()
            val rootDocId = decodeSegmentName(treeEncoded)
            val itemDocId = decodeSegmentName(docEncoded)
            val segments = extractSafRelativeParentSegments(rootDocId, itemDocId)
            if (segments.isEmpty()) return emptyList()
            val baseTreePrefix = source.baseUrl.substringBefore(docMarker).trimEnd('/')
            var accDocId = rootDocId
            return segments.map { seg ->
                accDocId = if (accDocId.endsWith(":") || accDocId.endsWith("/")) {
                    "$accDocId$seg"
                } else {
                    "$accDocId/$seg"
                }
                val encodedAcc = java.net.URLEncoder.encode(accDocId, "UTF-8").replace("+", "%20")
                BookshelfFolderLocation(
                    sourceId = source.id,
                    pathOrUrl = "$baseTreePrefix/document/$encodedAcc",
                    name = seg
                )
            }
        }

        internal data class DirectorySurfacePlan(
            val nodes: List<BookshelfNodeEntity>,
            val mangaItems: List<MangaItemEntity>
        )

        internal data class ProgressiveFolderPlan(
            val nodeIdsToDelete: List<String>,
            val parentPathsToClear: List<String>,
            val nodesToUpsert: List<BookshelfNodeEntity>,
            val mangaToUpsert: List<MangaItemEntity>,
            val mangaIdsToDelete: List<String>
        )

        internal fun buildSurfaceNodesForDirectory(
            source: LibrarySourceEntity,
            dirPathOrUrl: String,
            dirName: String,
            parentKey: String,
            rawEntries: List<RemoteDirectoryItem>,
            existingMangaById: Map<String, MangaItemEntity>,
            existingNodesByNormPath: Map<String, BookshelfNodeEntity>,
            forceRescanFolders: Boolean,
            existingCoverLookup: (String) -> String?
        ): DirectorySurfacePlan {
            val entries = rawEntries.filter {
                !it.name.startsWith(".") && it.name != "@eaDir" && it.name != "#recycle"
            }
            val childImages = entries.filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
            val childArchives = entries.filter { !it.isDirectory && NaturalSort.isArchiveFile(it.name) }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
            val childDirs = entries.filter { it.isDirectory }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

            val outNodes = mutableListOf<BookshelfNodeEntity>()
            val outManga = mutableListOf<MangaItemEntity>()

            if (childImages.isNotEmpty()) {
                val mangaId = LocalSafScanner.stableId(source.id, dirPathOrUrl)
                val old = existingMangaById[mangaId]
                val cover = old?.coverPath?.takeIf { File(it).exists() } ?: existingCoverLookup(mangaId)
                val displayName = if (parentKey.isEmpty()) {
                    if (childDirs.isEmpty() && childArchives.isEmpty()) source.name else "${source.name}（散图合集）"
                } else {
                    "$dirName（散图合集）"
                }
                outNodes.add(
                    BookshelfNodeEntity(
                        id = LocalSafScanner.stableId(source.id, "$parentKey::merged::$dirPathOrUrl"),
                        sourceId = source.id,
                        parentPath = parentKey,
                        pathOrUrl = dirPathOrUrl,
                        name = displayName,
                        nodeKind = BookshelfNodeKind.MANGA_MERGED_IMAGES,
                        format = MangaFormat.FOLDER_IMAGES,
                        sizeBytes = childImages.sumOf { it.sizeBytes },
                        totalPages = childImages.size,
                        linkedMangaId = mangaId,
                        coverPath = cover
                    )
                )
                outManga.add(
                    MangaItemEntity(
                        id = mangaId,
                        sourceId = source.id,
                        title = displayName,
                        format = MangaFormat.FOLDER_IMAGES,
                        remoteUriOrPath = dirPathOrUrl,
                        coverPath = cover,
                        totalPages = childImages.size,
                        fileSizeBytes = childImages.sumOf { it.sizeBytes },
                        lastReadPage = old?.lastReadPage ?: 0,
                        lastReadAt = old?.lastReadAt ?: 0L,
                        isFavorite = old?.isFavorite ?: false,
                        isCachedComplete = old?.isCachedComplete ?: false,
                        cachedArchivePath = old?.cachedArchivePath
                    )
                )
            }

            for (arc in childArchives) {
                val mangaId = LocalSafScanner.stableId(source.id, arc.fullPathOrUrl)
                val old = existingMangaById[mangaId]
                val format = detectArchiveFormat(arc.name)
                val title = arc.name.substringBeforeLast('.')
                val cover = old?.coverPath?.takeIf { File(it).exists() } ?: existingCoverLookup(mangaId)
                outNodes.add(
                    BookshelfNodeEntity(
                        id = LocalSafScanner.stableId(source.id, "$parentKey::arc::${arc.fullPathOrUrl}"),
                        sourceId = source.id,
                        parentPath = parentKey,
                        pathOrUrl = arc.fullPathOrUrl,
                        name = title,
                        nodeKind = BookshelfNodeKind.MANGA_ARCHIVE,
                        format = format,
                        sizeBytes = arc.sizeBytes,
                        linkedMangaId = mangaId,
                        coverPath = cover
                    )
                )
                outManga.add(
                    MangaItemEntity(
                        id = mangaId,
                        sourceId = source.id,
                        title = title,
                        format = format,
                        remoteUriOrPath = arc.fullPathOrUrl,
                        coverPath = cover,
                        totalPages = old?.totalPages ?: 0,
                        fileSizeBytes = arc.sizeBytes,
                        lastReadPage = old?.lastReadPage ?: 0,
                        lastReadAt = old?.lastReadAt ?: 0L,
                        isFavorite = old?.isFavorite ?: false,
                        isCachedComplete = old?.isCachedComplete ?: false,
                        cachedArchivePath = old?.cachedArchivePath
                    )
                )
            }

            for (subDir in childDirs) {
                val normSubPath = normalizeNodeKeyStatic(source.protocol, subDir.fullPathOrUrl)
                val existingSub = existingNodesByNormPath[normSubPath]
                if (existingSub != null && existingSub.nodeKind == BookshelfNodeKind.MANGA_FOLDER_IMAGES) {
                    val mangaId = existingSub.linkedMangaId ?: LocalSafScanner.stableId(source.id, subDir.fullPathOrUrl)
                    val old = existingMangaById[mangaId]
                    val cover = old?.coverPath?.takeIf { File(it).exists() }
                        ?: existingSub.coverPath?.takeIf { File(it).exists() }
                        ?: existingCoverLookup(mangaId)
                    outNodes.add(existingSub.copy(name = subDir.name, coverPath = cover))
                    outManga.add(
                        old?.copy(coverPath = cover ?: old.coverPath) ?: MangaItemEntity(
                            id = mangaId,
                            sourceId = source.id,
                            title = subDir.name,
                            format = MangaFormat.FOLDER_IMAGES,
                            remoteUriOrPath = subDir.fullPathOrUrl,
                            coverPath = cover,
                            totalPages = existingSub.totalPages,
                            fileSizeBytes = existingSub.sizeBytes
                        )
                    )
                } else {
                    val hint = if (
                        forceRescanFolders ||
                        existingSub == null ||
                        existingSub.nodeKind != BookshelfNodeKind.FOLDER
                    ) {
                        -1
                    } else {
                        existingSub.childCountHint
                    }
                    outNodes.add(
                        BookshelfNodeEntity(
                            id = LocalSafScanner.stableId(source.id, "$parentKey::dir::${subDir.fullPathOrUrl}"),
                            sourceId = source.id,
                            parentPath = parentKey,
                            pathOrUrl = subDir.fullPathOrUrl,
                            name = subDir.name,
                            nodeKind = BookshelfNodeKind.FOLDER,
                            format = MangaFormat.FOLDER_IMAGES,
                            childCountHint = hint
                        )
                    )
                }
            }

            return DirectorySurfacePlan(nodes = outNodes, mangaItems = outManga)
        }

        internal fun planProgressiveFolderStep(
            source: LibrarySourceEntity,
            folderNode: BookshelfNodeEntity,
            rawEntries: List<RemoteDirectoryItem>,
            existingMangaById: Map<String, MangaItemEntity>,
            allSourceNodes: List<BookshelfNodeEntity>,
            forceRescanGrandchildren: Boolean,
            existingCoverLookup: (String) -> String?
        ): ProgressiveFolderPlan {
            val clean = rawEntries.filter {
                !it.name.startsWith(".") && it.name != "@eaDir" && it.name != "#recycle"
            }
            val subImages = clean.filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
            val subArchives = clean.filter { !it.isDirectory && NaturalSort.isArchiveFile(it.name) }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
            val subDirs = clean.filter { it.isDirectory }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

            val parentKey = folderNode.parentPath
            val childParentKey = normalizeNodeKeyStatic(source.protocol, folderNode.pathOrUrl)

            val nodeIdsToDelete = mutableListOf<String>()
            val parentPathsToClear = mutableListOf<String>()
            val nodesToUpsert = mutableListOf<BookshelfNodeEntity>()
            val mangaToUpsert = mutableListOf<MangaItemEntity>()
            val mangaIdsToDelete = mutableListOf<String>()

            if (subImages.isNotEmpty() && subArchives.isEmpty() && subDirs.isEmpty()) {
                val mangaId = LocalSafScanner.stableId(source.id, folderNode.pathOrUrl)
                val old = existingMangaById[mangaId]
                val cover = old?.coverPath?.takeIf { File(it).exists() } ?: existingCoverLookup(mangaId)
                nodeIdsToDelete.add(folderNode.id)
                val (descParents, descMangaIds) = collectSubtreeDescendants(
                    rootParentKey = childParentKey,
                    protocol = source.protocol,
                    allSourceNodes = allSourceNodes
                )
                parentPathsToClear.addAll(descParents)
                mangaIdsToDelete.addAll(descMangaIds.filter { it != mangaId })

                nodesToUpsert.add(
                    BookshelfNodeEntity(
                        id = LocalSafScanner.stableId(source.id, "$parentKey::leafimg::${folderNode.pathOrUrl}"),
                        sourceId = source.id,
                        parentPath = parentKey,
                        pathOrUrl = folderNode.pathOrUrl,
                        name = folderNode.name,
                        nodeKind = BookshelfNodeKind.MANGA_FOLDER_IMAGES,
                        format = MangaFormat.FOLDER_IMAGES,
                        sizeBytes = subImages.sumOf { it.sizeBytes },
                        totalPages = subImages.size,
                        linkedMangaId = mangaId,
                        coverPath = cover
                    )
                )
                mangaToUpsert.add(
                    MangaItemEntity(
                        id = mangaId,
                        sourceId = source.id,
                        title = folderNode.name,
                        format = MangaFormat.FOLDER_IMAGES,
                        remoteUriOrPath = folderNode.pathOrUrl,
                        coverPath = cover,
                        totalPages = subImages.size,
                        fileSizeBytes = subImages.sumOf { it.sizeBytes },
                        lastReadPage = old?.lastReadPage ?: 0,
                        lastReadAt = old?.lastReadAt ?: 0L,
                        isFavorite = old?.isFavorite ?: false,
                        isCachedComplete = old?.isCachedComplete ?: false,
                        cachedArchivePath = old?.cachedArchivePath
                    )
                )
            } else {
                val childCountHint = subDirs.size + subArchives.size + (if (subImages.isNotEmpty()) 1 else 0)
                nodesToUpsert.add(folderNode.copy(childCountHint = childCountHint))
                nodeIdsToDelete.add(
                    LocalSafScanner.stableId(source.id, "$parentKey::leafimg::${folderNode.pathOrUrl}")
                )

                val existingChildren = allSourceNodes.filter { it.parentPath == childParentKey }
                val existingChildrenByNorm = existingChildren
                    .filter { it.nodeKind != BookshelfNodeKind.MANGA_MERGED_IMAGES }
                    .associateBy { normalizeNodeKeyStatic(source.protocol, it.pathOrUrl) }
                val childPlan = buildSurfaceNodesForDirectory(
                    source = source,
                    dirPathOrUrl = folderNode.pathOrUrl,
                    dirName = folderNode.name,
                    parentKey = childParentKey,
                    rawEntries = clean,
                    existingMangaById = existingMangaById,
                    existingNodesByNormPath = existingChildrenByNorm,
                    forceRescanFolders = forceRescanGrandchildren,
                    existingCoverLookup = existingCoverLookup
                )

                val liveChildNormPaths = clean.mapTo(HashSet()) {
                    normalizeNodeKeyStatic(source.protocol, it.fullPathOrUrl)
                }
                val hasDirectMerged = childPlan.nodes.any { it.nodeKind == BookshelfNodeKind.MANGA_MERGED_IMAGES }
                for (oldChild in existingChildren) {
                    val normOld = normalizeNodeKeyStatic(source.protocol, oldChild.pathOrUrl)
                    when (oldChild.nodeKind) {
                        BookshelfNodeKind.FOLDER, BookshelfNodeKind.MANGA_FOLDER_IMAGES -> {
                            if (normOld !in liveChildNormPaths) {
                                oldChild.linkedMangaId?.let { mangaIdsToDelete.add(it) }
                                val (descParents, descMangaIds) = collectSubtreeDescendants(
                                    rootParentKey = normOld,
                                    protocol = source.protocol,
                                    allSourceNodes = allSourceNodes
                                )
                                parentPathsToClear.addAll(descParents)
                                mangaIdsToDelete.addAll(descMangaIds)
                            }
                        }
                        BookshelfNodeKind.MANGA_ARCHIVE -> {
                            if (normOld !in liveChildNormPaths) {
                                oldChild.linkedMangaId?.let { mangaIdsToDelete.add(it) }
                            }
                        }
                        BookshelfNodeKind.MANGA_MERGED_IMAGES -> {
                            if (!hasDirectMerged) {
                                oldChild.linkedMangaId?.let { mangaIdsToDelete.add(it) }
                            }
                        }
                        else -> Unit
                    }
                }

                parentPathsToClear.add(childParentKey)
                nodesToUpsert.addAll(childPlan.nodes)
                mangaToUpsert.addAll(childPlan.mangaItems)
            }

            return ProgressiveFolderPlan(
                nodeIdsToDelete = nodeIdsToDelete,
                parentPathsToClear = parentPathsToClear,
                nodesToUpsert = nodesToUpsert,
                mangaToUpsert = mangaToUpsert,
                mangaIdsToDelete = mangaIdsToDelete
            )
        }

        internal fun collectSubtreeDescendants(
            rootParentKey: String,
            protocol: SourceProtocol,
            allSourceNodes: List<BookshelfNodeEntity>
        ): Pair<List<String>, List<String>> {
            val byParent = allSourceNodes.groupBy { it.parentPath }
            val parentKeys = mutableListOf<String>()
            val mangaIds = mutableListOf<String>()
            val queue = ArrayDeque<String>()
            val visited = HashSet<String>()
            if (rootParentKey.isNotBlank() && visited.add(rootParentKey)) {
                queue.addLast(rootParentKey)
            }
            while (queue.isNotEmpty()) {
                val key = queue.removeFirst()
                parentKeys.add(key)
                val children = byParent[key].orEmpty()
                for (child in children) {
                    child.linkedMangaId?.let { mangaIds.add(it) }
                    if (child.nodeKind == BookshelfNodeKind.FOLDER ||
                        child.nodeKind == BookshelfNodeKind.MANGA_FOLDER_IMAGES
                    ) {
                        val nextKey = normalizeNodeKeyStatic(protocol, child.pathOrUrl)
                        if (nextKey.isNotBlank() && visited.add(nextKey)) {
                            queue.addLast(nextKey)
                        }
                    }
                }
            }
            return parentKeys to mangaIds
        }

        private fun decodeSegmentName(raw: String): String =
            runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)
    }
}
