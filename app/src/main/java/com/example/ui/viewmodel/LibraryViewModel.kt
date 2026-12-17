package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.db.BookshelfNodeEntity
import com.example.data.local.db.BookshelfNodeKind
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.data.model.DirectorySortOrder
import com.example.data.model.LanraragiFilterMode
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpdsFilterMode
import com.example.data.model.OpdsSortOrder
import com.example.data.model.SmbDialectOption
import com.example.data.model.SourceProtocol
import com.example.data.remote.LanraragiAuthorCandidate
import com.example.data.remote.LanraragiClient
import com.example.data.repository.MangaRepository
import com.example.util.NaturalSort
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Collections
import java.util.UUID

data class BookshelfFolderBreadcrumb(
    val sourceId: String,
    val pathOrUrl: String,
    val name: String
)

data class BookmarkItemUi(
    val manga: MangaItemEntity,
    val pageIndex: Int,
    val updatedAt: Long,
    val sourceName: String
)

data class LibraryUiState(
    val currentNodes: List<BookshelfNodeEntity> = emptyList(),
    val visibleMangaMap: Map<String, MangaItemEntity> = emptyMap(),
    val recentHistory: List<MangaItemEntity> = emptyList(),
    val latestManga: MangaItemEntity? = null,
    val totalIndexedWorksCount: Int = 0,
    val sources: List<LibrarySourceEntity> = emptyList(),
    val allSourcesById: Map<String, LibrarySourceEntity> = emptyMap(),
    val visibleBookshelfSources: List<LibrarySourceEntity> = emptyList(),
    val preferencesMap: Map<String, MangaPreferenceEntity> = emptyMap(),
    val allBookmarks: List<BookmarkItemUi> = emptyList(),
    val showAllBookmarksPage: Boolean = false,
    val appPreferences: AppPreferences = AppPreferences(),
    val searchQuery: String = "",
    val selectedSourceFilter: String? = null,
    val onlyFavorites: Boolean = false,
    val selectedCategorySourceId: String? = null,
    val folderStack: List<BookshelfFolderBreadcrumb> = emptyList(),
    val isRefreshingFolder: Boolean = false,
    val isSyncingSourceId: String? = null,
    val statusMessage: String? = null,
    val testResultMessage: String? = null,
    val isTestingConnection: Boolean = false,
    val lanraragiFilterMode: LanraragiFilterMode = LanraragiFilterMode.ALL,
    val lanraragiAuthorCandidates: List<LanraragiAuthorCandidate> = emptyList(),
    val isLoadingLanraragiAuthors: Boolean = false,
    val opdsFilterMode: OpdsFilterMode = OpdsFilterMode.ALL,
    val opdsAuthorCandidates: List<LanraragiAuthorCandidate> = emptyList(),
    val isLoadingOpdsAuthors: Boolean = false,
    val opdsGroupCandidates: List<Pair<String, Int>> = emptyList(),
    val selectedOpdsGroup: String? = null,
    val isPreferencesLoaded: Boolean = false
) {
    val isCategoryPickerRoot: Boolean
        get() = isPreferencesLoaded &&
            !showAllBookmarksPage &&
            appPreferences.bookshelfMode == BookshelfMode.CATEGORY &&
            selectedCategorySourceId == null

    val isCurrentCategoryLanraragi: Boolean
        get() = !showAllBookmarksPage &&
            appPreferences.bookshelfMode == BookshelfMode.CATEGORY &&
            selectedCategorySourceId != null &&
            allSourcesById[selectedCategorySourceId]?.protocol == SourceProtocol.LANRARAGI

    val activeOpdsSourceId: String?
        get() = when {
            showAllBookmarksPage -> null
            appPreferences.bookshelfMode == BookshelfMode.CATEGORY -> {
                selectedCategorySourceId?.takeIf { allSourcesById[it]?.protocol == SourceProtocol.OPDS }
            }
            folderStack.isEmpty() -> {
                val filtered = selectedSourceFilter?.takeIf { allSourcesById[it]?.protocol == SourceProtocol.OPDS }
                filtered ?: visibleBookshelfSources
                    .takeIf { it.isNotEmpty() && it.all { s -> s.protocol == SourceProtocol.OPDS } }
                    ?.firstOrNull()?.id
            }
            else -> null
        }

    val isCurrentOpdsContext: Boolean
        get() = activeOpdsSourceId != null

    val canNavigateUp: Boolean
        get() = showAllBookmarksPage ||
            folderStack.isNotEmpty() ||
            (appPreferences.bookshelfMode == BookshelfMode.CATEGORY && selectedCategorySourceId != null)
}

class LibraryViewModel(
    private val repository: MangaRepository,
    private val prefDaoFlow: kotlinx.coroutines.flow.Flow<List<MangaPreferenceEntity>>
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedSourceFilter = MutableStateFlow<String?>(null)
    private val onlyFavorites = MutableStateFlow(false)
    private val selectedCategorySourceId = MutableStateFlow<String?>(null)
    private val folderStack = MutableStateFlow<List<BookshelfFolderBreadcrumb>>(emptyList())
    private val isRefreshingFolder = MutableStateFlow(false)
    private val isSyncingSourceId = MutableStateFlow<String?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val testResultMessage = MutableStateFlow<String?>(null)
    private val isTestingConnection = MutableStateFlow(false)
    private val showAllBookmarksPage = MutableStateFlow(false)
    private val lanraragiFilterMode = MutableStateFlow(LanraragiFilterMode.ALL)
    private val lanraragiAuthorCandidates = MutableStateFlow<List<LanraragiAuthorCandidate>>(emptyList())
    private val isLoadingLanraragiAuthors = MutableStateFlow(false)
    private val opdsFilterMode = MutableStateFlow(OpdsFilterMode.ALL)
    private val opdsAuthorCandidates = MutableStateFlow<List<LanraragiAuthorCandidate>>(emptyList())
    private val isLoadingOpdsAuthors = MutableStateFlow(false)
    private val opdsGroupCandidates = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    private val selectedOpdsGroup = MutableStateFlow<String?>(null)

    private val scrollPositions = mutableMapOf<String, Pair<Int, Int>>()

    private var activeCoverJob: Job? = null
    private val attemptedCoverNodeIds = Collections.synchronizedSet(HashSet<String>())
    private var activeDirectoryScanJob: Job? = null
    private val attemptedScanNodeIds = Collections.synchronizedSet(HashSet<String>())
    private val manualRefreshTrigger = MutableStateFlow(0)

    private data class CoverWatchSnapshot(
        val isPickerRoot: Boolean,
        val dirKey: String,
        val sourcesById: Map<String, LibrarySourceEntity>,
        val nodes: List<BookshelfNodeEntity>
    )

    private data class ScanWatchSnapshot(
        val isPickerRoot: Boolean,
        val dirKey: String,
        val refreshNonce: Int,
        val sourcesById: Map<String, LibrarySourceEntity>,
        val pendingFolders: List<BookshelfNodeEntity>
    )

    private data class FilterBundle(
        val query: String,
        val sourceFilter: String?,
        val onlyFavorites: Boolean,
        val categorySourceId: String?,
        val stack: List<BookshelfFolderBreadcrumb>
    )

    private data class OpdsMetaBundle(
        val filterMode: OpdsFilterMode,
        val authors: List<LanraragiAuthorCandidate>,
        val authorsLoading: Boolean,
        val groups: List<Pair<String, Int>>,
        val selectedGroup: String?
    )

    private data class SyncStatusBundle(
        val refreshingFolder: Boolean,
        val syncingId: String?,
        val statusMsg: String?,
        val testMsg: String?,
        val testing: Boolean,
        val showBookmarks: Boolean,
        val lrrFilterMode: LanraragiFilterMode,
        val lrrAuthors: List<LanraragiAuthorCandidate>,
        val lrrAuthorsLoading: Boolean,
        val opdsMeta: OpdsMetaBundle
    )

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(
            repository.allManga,
            repository.allSources,
            repository.visibleBookshelfAllNodes
        ) { m, s, nodes -> Triple(m, s, nodes) },
        prefDaoFlow,
        repository.appPreferences,
        combine(
            searchQuery,
            selectedSourceFilter,
            onlyFavorites,
            selectedCategorySourceId,
            folderStack
        ) { q, src, fav, catId, stack ->
            FilterBundle(q, src, fav, catId, stack)
        },
        combine(
            combine(isRefreshingFolder, isSyncingSourceId, statusMessage) { a, b, c -> Triple(a, b, c) },
            combine(testResultMessage, isTestingConnection, showAllBookmarksPage) { a, b, c -> Triple(a, b, c) },
            combine(lanraragiFilterMode, lanraragiAuthorCandidates, isLoadingLanraragiAuthors) { a, b, c -> Triple(a, b, c) },
            combine(
                opdsFilterMode,
                opdsAuthorCandidates,
                isLoadingOpdsAuthors,
                opdsGroupCandidates,
                selectedOpdsGroup
            ) { mode, authors, loading, groups, grp ->
                OpdsMetaBundle(mode, authors, loading, groups, grp)
            }
        ) { (refreshing, syncingId, statusMsg), (testMsg, testing, showBookmarks), (lrrMode, lrrAuthors, lrrLoading), opdsMeta ->
            SyncStatusBundle(
                refreshingFolder = refreshing,
                syncingId = syncingId,
                statusMsg = statusMsg,
                testMsg = testMsg,
                testing = testing,
                showBookmarks = showBookmarks,
                lrrFilterMode = lrrMode,
                lrrAuthors = lrrAuthors,
                lrrAuthorsLoading = lrrLoading,
                opdsMeta = opdsMeta
            )
        }
    ) { (manga, allSources, allVisibleNodes), prefsList, appPrefs, filters, status ->
        val cleanSources = allSources.filter { it.protocol != SourceProtocol.BUNDLED_DEMO }
        val allSourceById = cleanSources.associateBy { it.id }
        val visibleBookshelfSources = cleanSources.filter {
            it.protocol == SourceProtocol.LOCAL_SAF || it.showInBookshelf
        }
        val visibleSourceIds = visibleBookshelfSources.mapTo(HashSet()) { it.id }
        val sourceById = visibleBookshelfSources.associateBy { it.id }

        val allMangaById = manga.associateBy { it.id }
        val recentHistory = manga.filter { it.lastReadAt > 0L }.sortedByDescending { it.lastReadAt }
        val visibleManga = manga.filter { it.sourceId in visibleSourceIds }
        val mangaById = visibleManga.associateBy { it.id }
        val latestManga = visibleManga.firstOrNull { it.lastReadAt > 0L } ?: visibleManga.firstOrNull()

        val allBookmarks = prefsList
            .flatMap { pref ->
                val m = allMangaById[pref.mangaId] ?: return@flatMap emptyList()
                val srcName = allSourceById[m.sourceId]?.name ?: "未知目录"
                pref.bookmarkSet().sorted().map { pg ->
                    BookmarkItemUi(
                        manga = m,
                        pageIndex = pg,
                        updatedAt = pref.updatedAt,
                        sourceName = srcName
                    )
                }
            }
            .sortedWith(
                compareByDescending<BookmarkItemUi> { it.updatedAt }
                    .thenComparator { a, b -> NaturalSort.compare(a.manga.title, b.manga.title) }
                    .thenBy { it.pageIndex }
            )

        val effectiveCategorySourceId = if (appPrefs.bookshelfMode == BookshelfMode.CATEGORY) {
            filters.categorySourceId?.takeIf { it in visibleSourceIds }
        } else {
            null
        }
        val effectiveStack = if (appPrefs.bookshelfMode == BookshelfMode.CATEGORY && effectiveCategorySourceId == null) {
            emptyList()
        } else {
            filters.stack.filter { it.sourceId in visibleSourceIds }
        }

        val isCurrentCategoryLrr = appPrefs.bookshelfMode == BookshelfMode.CATEGORY &&
            effectiveCategorySourceId != null &&
            sourceById[effectiveCategorySourceId]?.protocol == SourceProtocol.LANRARAGI
        val effectiveLrrFilterMode = if (isCurrentCategoryLrr) status.lrrFilterMode else LanraragiFilterMode.ALL

        val query = filters.query.trim()
        val srcFilter = filters.sourceFilter?.takeIf { it in visibleSourceIds }
        val favOnly = filters.onlyFavorites

        val activeOpdsSourceId = when {
            status.showBookmarks -> null
            appPrefs.bookshelfMode == BookshelfMode.CATEGORY -> {
                effectiveCategorySourceId?.takeIf { sourceById[it]?.protocol == SourceProtocol.OPDS }
            }
            effectiveStack.isEmpty() -> {
                val filtered = srcFilter?.takeIf { sourceById[it]?.protocol == SourceProtocol.OPDS }
                filtered ?: visibleBookshelfSources
                    .takeIf { it.isNotEmpty() && it.all { s -> s.protocol == SourceProtocol.OPDS } }
                    ?.firstOrNull()?.id
            }
            else -> null
        }
        val isCurrentOpds = activeOpdsSourceId != null
        val effectiveOpdsFilterMode = if (isCurrentOpds) status.opdsMeta.filterMode else OpdsFilterMode.ALL
        val effectiveOpdsGroup = if (isCurrentOpds) status.opdsMeta.selectedGroup?.takeIf { it.isNotBlank() } else null

        val hasActiveWorkFilter = query.isNotEmpty() || favOnly || effectiveOpdsGroup != null

        val rawNodes: List<BookshelfNodeEntity> = when {
            appPrefs.bookshelfMode == BookshelfMode.CATEGORY && effectiveCategorySourceId == null -> {
                emptyList()
            }
            effectiveStack.isNotEmpty() -> {
                val crumb = effectiveStack.last()
                val src = sourceById[crumb.sourceId]
                val parentKey = if (src != null) {
                    repository.normalizeNodeKey(src.protocol, crumb.pathOrUrl)
                } else {
                    crumb.pathOrUrl
                }
                allVisibleNodes.filter { node ->
                    node.sourceId == crumb.sourceId &&
                        node.parentPath == parentKey &&
                        matchesNodeFilters(node, query, favOnly, effectiveLrrFilterMode, effectiveOpdsFilterMode, effectiveOpdsGroup, mangaById)
                }
            }
            appPrefs.bookshelfMode == BookshelfMode.CATEGORY && effectiveCategorySourceId != null -> {
                if (hasActiveWorkFilter) {
                    allVisibleNodes.filter { node ->
                        node.sourceId == effectiveCategorySourceId &&
                            node.nodeKind != BookshelfNodeKind.FOLDER &&
                            node.nodeKind != BookshelfNodeKind.OPDS_SUBSECTION &&
                            matchesNodeFilters(node, query, favOnly, effectiveLrrFilterMode, effectiveOpdsFilterMode, effectiveOpdsGroup, mangaById)
                    }
                } else {
                    allVisibleNodes.filter { node ->
                        node.sourceId == effectiveCategorySourceId && node.parentPath == ""
                    }
                }
            }
            else -> {
                // Classic Mode root
                if (hasActiveWorkFilter) {
                    allVisibleNodes.filter { node ->
                        (srcFilter == null || node.sourceId == srcFilter) &&
                            node.nodeKind != BookshelfNodeKind.FOLDER &&
                            node.nodeKind != BookshelfNodeKind.OPDS_SUBSECTION &&
                            matchesNodeFilters(node, query, favOnly, LanraragiFilterMode.ALL, effectiveOpdsFilterMode, effectiveOpdsGroup, mangaById)
                    }
                } else {
                    allVisibleNodes.filter { node ->
                        node.parentPath == "" && (srcFilter == null || node.sourceId == srcFilter)
                    }
                }
            }
        }

        val sortedNodes = when {
            isCurrentCategoryLrr -> sortBookshelfNodesLanraragi(rawNodes, appPrefs.lanraragiSortOrder, mangaById)
            isCurrentOpds -> sortBookshelfNodesOpds(rawNodes, appPrefs.opdsSortOrder, mangaById)
            else -> sortBookshelfNodes(rawNodes, appPrefs.directorySortOrder)
        }
        val indexedWorksCount = allVisibleNodes.count {
            it.nodeKind != BookshelfNodeKind.FOLDER && it.nodeKind != BookshelfNodeKind.OPDS_SUBSECTION
        }

        LibraryUiState(
            currentNodes = sortedNodes,
            visibleMangaMap = mangaById,
            recentHistory = recentHistory,
            latestManga = latestManga,
            totalIndexedWorksCount = indexedWorksCount,
            sources = cleanSources,
            allSourcesById = allSourceById,
            visibleBookshelfSources = visibleBookshelfSources,
            preferencesMap = prefsList.associateBy { it.mangaId },
            allBookmarks = allBookmarks,
            showAllBookmarksPage = status.showBookmarks,
            appPreferences = appPrefs,
            searchQuery = filters.query,
            selectedSourceFilter = srcFilter,
            onlyFavorites = favOnly,
            selectedCategorySourceId = effectiveCategorySourceId,
            folderStack = effectiveStack,
            isRefreshingFolder = status.refreshingFolder,
            isSyncingSourceId = status.syncingId,
            statusMessage = status.statusMsg,
            testResultMessage = status.testMsg,
            isTestingConnection = status.testing,
            lanraragiFilterMode = effectiveLrrFilterMode,
            lanraragiAuthorCandidates = if (isCurrentCategoryLrr) status.lrrAuthors else emptyList(),
            isLoadingLanraragiAuthors = if (isCurrentCategoryLrr) status.lrrAuthorsLoading else false,
            opdsFilterMode = effectiveOpdsFilterMode,
            opdsAuthorCandidates = if (isCurrentOpds) status.opdsMeta.authors else emptyList(),
            isLoadingOpdsAuthors = if (isCurrentOpds) status.opdsMeta.authorsLoading else false,
            opdsGroupCandidates = if (isCurrentOpds) status.opdsMeta.groups else emptyList(),
            selectedOpdsGroup = effectiveOpdsGroup,
            isPreferencesLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LibraryUiState()
    )

    init {
        viewModelScope.launch {
            repository.removeLegacyBundledDemoData()
            repository.ensureMissingBookshelfStructuresBuilt()
            repository.pruneInvalidCoversPeriodic(force = false)
        }

        viewModelScope.launch {
            uiState
                .map { it.activeOpdsSourceId }
                .distinctUntilChanged()
                .collectLatest { opdsSourceId ->
                    if (opdsSourceId != null) {
                        loadOpdsMetadataForSource(opdsSourceId)
                    }
                }
        }

        // Actively fetch covers ONLY for readable nodes inside the currently viewed bookshelf folder
        viewModelScope.launch {
            uiState
                .map { state ->
                    CoverWatchSnapshot(
                        isPickerRoot = state.isCategoryPickerRoot,
                        dirKey = "${state.appPreferences.bookshelfMode}|${state.selectedCategorySourceId}|${state.folderStack.lastOrNull()?.pathOrUrl}",
                        sourcesById = state.visibleBookshelfSources.associateBy { it.id },
                        nodes = state.currentNodes
                    )
                }
                .distinctUntilChanged { a, b ->
                    a.isPickerRoot == b.isPickerRoot &&
                        a.dirKey == b.dirKey &&
                        a.nodes.map { Triple(it.id, it.nodeKind, it.coverPath) } ==
                        b.nodes.map { Triple(it.id, it.nodeKind, it.coverPath) }
                }
                .collectLatest { snap ->
                    activeCoverJob?.cancel()
                    if (snap.isPickerRoot || snap.nodes.isEmpty()) return@collectLatest
                    activeCoverJob = launch {
                        val targets = snap.nodes.filter { node ->
                            node.nodeKind != BookshelfNodeKind.FOLDER &&
                                node.nodeKind != BookshelfNodeKind.OPDS_SUBSECTION &&
                                (node.coverPath.isNullOrBlank() || !File(node.coverPath).exists()) &&
                                node.id !in attemptedCoverNodeIds &&
                                snap.sourcesById[node.sourceId]?.autoGenerateCovers == true
                        }.take(24)

                        if (targets.isEmpty()) return@launch
                        val semaphore = Semaphore(2)
                        coroutineScope {
                            targets.map { node ->
                                async {
                                    semaphore.withPermit {
                                        val src = snap.sourcesById[node.sourceId]
                                        if (src != null) {
                                            repository.acquireCoverForBookshelfNode(src, node)
                                            attemptedCoverNodeIds.add(node.id)
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
        }

        // Progressively scan unscanned surface FOLDER nodes in the currently viewed folder
        // using batched single-session listings (reusing SMB connections)
        viewModelScope.launch {
            combine(uiState, manualRefreshTrigger) { state, nonce ->
                val sourcesMap = state.visibleBookshelfSources.associateBy { it.id }
                val pending = if (state.isCategoryPickerRoot) {
                    emptyList()
                } else {
                    state.currentNodes.filter { node ->
                        node.nodeKind == BookshelfNodeKind.FOLDER &&
                            node.childCountHint < 0 &&
                            node.id !in attemptedScanNodeIds &&
                            sourcesMap[node.sourceId] != null
                    }
                }
                ScanWatchSnapshot(
                    isPickerRoot = state.isCategoryPickerRoot,
                    dirKey = "${state.appPreferences.bookshelfMode}|${state.selectedCategorySourceId}|${state.folderStack.lastOrNull()?.pathOrUrl}",
                    refreshNonce = nonce,
                    sourcesById = sourcesMap,
                    pendingFolders = pending
                )
            }
                .distinctUntilChanged { a, b ->
                    a.isPickerRoot == b.isPickerRoot &&
                        a.dirKey == b.dirKey &&
                        a.refreshNonce == b.refreshNonce &&
                        a.pendingFolders.map { it.id } == b.pendingFolders.map { it.id }
                }
                .collectLatest { snap ->
                    activeDirectoryScanJob?.cancel()
                    if (snap.isPickerRoot || snap.pendingFolders.isEmpty()) return@collectLatest
                    activeDirectoryScanJob = launch {
                        val groupedBySource = snap.pendingFolders.groupBy { it.sourceId }
                        coroutineScope {
                            groupedBySource.map { (sourceId, nodesForSource) ->
                                async {
                                    val src = snap.sourcesById[sourceId] ?: return@async
                                    val chunk = nodesForSource.take(8)
                                    val processed = repository.progressivelyScanBookshelfFolders(
                                        source = src,
                                        folderNodes = chunk,
                                        forceRefresh = false
                                    )
                                    // Mark attempted after scan attempt completes (so cancellation keeps items scannable)
                                    if (processed >= 0) {
                                        attemptedScanNodeIds.addAll(chunk.map { it.id })
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
        }
    }

    private fun matchesNodeFilters(
        node: BookshelfNodeEntity,
        query: String,
        favOnly: Boolean,
        lrrFilterMode: LanraragiFilterMode,
        opdsFilterMode: OpdsFilterMode,
        selectedOpdsGroup: String?,
        mangaById: Map<String, MangaItemEntity>
    ): Boolean {
        val linked = node.linkedMangaId?.let { mangaById[it] }
        val matchFav = !favOnly || (linked?.isFavorite == true)
        if (!matchFav) return false
        if (!selectedOpdsGroup.isNullOrBlank()) {
            val targetTag = "group:$selectedOpdsGroup"
            val hasGroup = linked?.tagsCsv
                ?.split(',')
                ?.any { it.trim().equals(targetTag, ignoreCase = true) }
                ?: false
            if (!hasGroup) return false
        }
        if (query.isEmpty()) return true
        if (lrrFilterMode == LanraragiFilterMode.AUTHOR || opdsFilterMode == OpdsFilterMode.AUTHOR) {
            val authors = buildSet {
                linked?.author
                    ?.split(',', '、', ';')
                    ?.map { it.trim() }
                    ?.filter { it.isNotBlank() }
                    ?.forEach { add(it) }
                LanraragiClient.extractArtistsFromTags(linked?.tagsCsv.orEmpty()).forEach { add(it) }
            }
            return authors.any { it.contains(query, ignoreCase = true) }
        }
        return node.name.contains(query, ignoreCase = true) ||
            (linked?.title?.contains(query, ignoreCase = true) == true) ||
            (linked?.author?.contains(query, ignoreCase = true) == true) ||
            (linked?.tagsCsv?.contains(query, ignoreCase = true) == true)
    }

    private fun sortBookshelfNodes(
        nodes: List<BookshelfNodeEntity>,
        order: DirectorySortOrder
    ): List<BookshelfNodeEntity> {
        val isFolderFn: (BookshelfNodeEntity) -> Boolean = {
            it.nodeKind == BookshelfNodeKind.FOLDER || it.nodeKind == BookshelfNodeKind.OPDS_SUBSECTION
        }
        return nodes.sortedWith { a, b ->
            val af = isFolderFn(a)
            val bf = isFolderFn(b)
            if (af != bf) return@sortedWith if (af) -1 else 1
            when (order) {
                DirectorySortOrder.NAME_ASC -> NaturalSort.compare(a.name, b.name)
                DirectorySortOrder.NAME_DESC -> NaturalSort.compare(b.name, a.name)
                DirectorySortOrder.SIZE_DESC -> {
                    val cmp = b.sizeBytes.compareTo(a.sizeBytes)
                    if (cmp != 0) cmp else NaturalSort.compare(a.name, b.name)
                }
            }
        }
    }

    private fun sortBookshelfNodesLanraragi(
        nodes: List<BookshelfNodeEntity>,
        order: LanraragiSortOrder,
        mangaById: Map<String, MangaItemEntity>
    ): List<BookshelfNodeEntity> {
        return nodes.sortedWith { a, b ->
            when (order) {
                LanraragiSortOrder.NAME_ASC -> NaturalSort.compare(a.name, b.name)
                LanraragiSortOrder.NAME_DESC -> NaturalSort.compare(b.name, a.name)
                LanraragiSortOrder.SIZE_DESC -> {
                    val cmp = b.sizeBytes.compareTo(a.sizeBytes)
                    if (cmp != 0) cmp else NaturalSort.compare(a.name, b.name)
                }
                LanraragiSortOrder.UPDATED_DESC -> {
                    val aTime = a.linkedMangaId?.let { mangaById[it]?.addedAt } ?: 0L
                    val bTime = b.linkedMangaId?.let { mangaById[it]?.addedAt } ?: 0L
                    val cmp = bTime.compareTo(aTime)
                    if (cmp != 0) cmp else NaturalSort.compare(a.name, b.name)
                }
            }
        }
    }

    private fun sortBookshelfNodesOpds(
        nodes: List<BookshelfNodeEntity>,
        order: OpdsSortOrder,
        mangaById: Map<String, MangaItemEntity>
    ): List<BookshelfNodeEntity> {
        val isFolderFn: (BookshelfNodeEntity) -> Boolean = {
            it.nodeKind == BookshelfNodeKind.FOLDER || it.nodeKind == BookshelfNodeKind.OPDS_SUBSECTION
        }
        return nodes.sortedWith { a, b ->
            val af = isFolderFn(a)
            val bf = isFolderFn(b)
            if (af != bf) return@sortedWith if (af) -1 else 1
            when (order) {
                OpdsSortOrder.NAME_ASC -> NaturalSort.compare(a.name, b.name)
                OpdsSortOrder.NAME_DESC -> NaturalSort.compare(b.name, a.name)
                OpdsSortOrder.UPDATED_DESC -> {
                    val aTime = a.linkedMangaId?.let { mangaById[it]?.addedAt } ?: 0L
                    val bTime = b.linkedMangaId?.let { mangaById[it]?.addedAt } ?: 0L
                    val cmp = bTime.compareTo(aTime)
                    if (cmp != 0) cmp else NaturalSort.compare(a.name, b.name)
                }
                OpdsSortOrder.AUTHOR_ASC -> {
                    val aAuthor = a.linkedMangaId?.let { mangaById[it]?.author }?.trim().orEmpty()
                    val bAuthor = b.linkedMangaId?.let { mangaById[it]?.author }?.trim().orEmpty()
                    if (aAuthor.isBlank() != bAuthor.isBlank()) {
                        if (aAuthor.isBlank()) 1 else -1
                    } else {
                        val cmp = NaturalSort.compare(aAuthor, bAuthor)
                        if (cmp != 0) cmp else NaturalSort.compare(a.name, b.name)
                    }
                }
                OpdsSortOrder.SIZE_DESC -> {
                    val cmp = b.sizeBytes.compareTo(a.sizeBytes)
                    if (cmp != 0) cmp else NaturalSort.compare(a.name, b.name)
                }
            }
        }
    }

    fun getScrollPosition(key: String): Pair<Int, Int> = scrollPositions[key] ?: (0 to 0)
    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        scrollPositions[key] = index to offset
    }

    fun openAllBookmarksPage() { showAllBookmarksPage.value = true }
    fun closeAllBookmarksPage() { showAllBookmarksPage.value = false }
    fun removeBookmark(mangaId: String, pageIndex: Int) {
        viewModelScope.launch {
            repository.removeBookmarkPage(mangaId, pageIndex)
            statusMessage.value = "已移除第 ${pageIndex + 1} 页书签"
        }
    }

    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun setSourceFilter(sourceId: String?) {
        selectedSourceFilter.value = sourceId
        opdsFilterMode.value = OpdsFilterMode.ALL
        selectedOpdsGroup.value = null
    }
    fun toggleOnlyFavorites() { onlyFavorites.value = !onlyFavorites.value }
    fun clearStatusMessage() { statusMessage.value = null }
    fun clearTestMessage() { testResultMessage.value = null }

    fun setLanraragiFilterMode(mode: LanraragiFilterMode) {
        lanraragiFilterMode.value = mode
        if (mode == LanraragiFilterMode.AUTHOR && lanraragiAuthorCandidates.value.isEmpty()) {
            refreshLanraragiAuthors()
        }
    }

    fun refreshLanraragiAuthors(sourceIdOverride: String? = null) {
        val targetId = sourceIdOverride ?: selectedCategorySourceId.value ?: return
        viewModelScope.launch {
            isLoadingLanraragiAuthors.value = true
            val res = repository.fetchLanraragiAuthors(targetId)
            isLoadingLanraragiAuthors.value = false
            res.onSuccess { list ->
                if (selectedCategorySourceId.value == targetId) {
                    lanraragiAuthorCandidates.value = list
                }
            }
        }
    }

    fun setLanraragiSortOrder(order: LanraragiSortOrder) {
        viewModelScope.launch {
            repository.updateAppPreferences { it.copy(lanraragiSortOrder = order) }
            val catId = selectedCategorySourceId.value
            val catSource = catId?.let { uiState.value.allSourcesById[it] }
            if (catSource?.protocol == SourceProtocol.LANRARAGI) {
                isRefreshingFolder.value = true
                repository.refreshSingleBookshelfFolder(
                    sourceId = catSource.id,
                    dirPathOrUrl = repository.defaultRootPath(catSource),
                    folderName = catSource.name
                )
                isRefreshingFolder.value = false
            }
        }
    }

    fun setOpdsFilterMode(mode: OpdsFilterMode) {
        opdsFilterMode.value = mode
        if (mode == OpdsFilterMode.AUTHOR && opdsAuthorCandidates.value.isEmpty()) {
            refreshOpdsAuthors()
        }
    }

    fun setSelectedOpdsGroup(group: String?) {
        selectedOpdsGroup.value = group?.takeIf { it.isNotBlank() }
    }

    fun setOpdsSortOrder(order: OpdsSortOrder) {
        viewModelScope.launch {
            repository.updateAppPreferences { it.copy(opdsSortOrder = order) }
        }
    }

    fun refreshOpdsAuthors(sourceIdOverride: String? = null) {
        val targetId = sourceIdOverride ?: uiState.value.activeOpdsSourceId ?: return
        viewModelScope.launch {
            loadOpdsMetadataForSource(targetId)
        }
    }

    private suspend fun loadOpdsMetadataForSource(sourceId: String) {
        isLoadingOpdsAuthors.value = true
        val authors = repository.fetchOpdsAuthors(sourceId)
        val groups = repository.fetchOpdsGroups(sourceId)
        isLoadingOpdsAuthors.value = false
        opdsAuthorCandidates.value = authors
        opdsGroupCandidates.value = groups
    }

    fun selectCategorySource(source: LibrarySourceEntity) {
        selectedCategorySourceId.value = source.id
        folderStack.value = emptyList()
        searchQuery.value = ""
        selectedSourceFilter.value = null
        lanraragiFilterMode.value = LanraragiFilterMode.ALL
        lanraragiAuthorCandidates.value = emptyList()
        opdsFilterMode.value = OpdsFilterMode.ALL
        opdsAuthorCandidates.value = emptyList()
        opdsGroupCandidates.value = emptyList()
        selectedOpdsGroup.value = null
        viewModelScope.launch {
            val childCount = repository.countBookshelfChildren(source.id, "")
            if (childCount == 0) {
                isRefreshingFolder.value = true
                val res = repository.refreshSingleBookshelfFolder(
                    sourceId = source.id,
                    dirPathOrUrl = repository.defaultRootPath(source),
                    folderName = source.name
                )
                isRefreshingFolder.value = false
                res.onFailure {
                    statusMessage.value = "读取目录失败: ${it.localizedMessage ?: "请检查连接"}"
                }
            }
            if (source.protocol == SourceProtocol.OPDS) {
                loadOpdsMetadataForSource(source.id)
            }
        }
        if (source.protocol == SourceProtocol.LANRARAGI) {
            refreshLanraragiAuthors(source.id)
        }
    }

    fun openBookshelfFolder(node: BookshelfNodeEntity) {
        folderStack.value = folderStack.value + BookshelfFolderBreadcrumb(
            sourceId = node.sourceId,
            pathOrUrl = node.pathOrUrl,
            name = node.name
        )
        viewModelScope.launch {
            val src = repository.getSource(node.sourceId)
            val parentKey = if (src != null) {
                repository.normalizeNodeKey(src.protocol, node.pathOrUrl)
            } else {
                node.pathOrUrl
            }
            val existingChildCount = repository.countBookshelfChildren(node.sourceId, parentKey)
            if (existingChildCount == 0 || node.childCountHint < 0) {
                isRefreshingFolder.value = true
                val res = repository.refreshSingleBookshelfFolder(
                    sourceId = node.sourceId,
                    dirPathOrUrl = node.pathOrUrl,
                    folderName = node.name,
                    forceRescanFolders = false,
                    clearSourceCache = false
                )
                isRefreshingFolder.value = false
                res.onFailure {
                    statusMessage.value = "读取子目录失败: ${it.localizedMessage ?: "请检查连接"}"
                }
            }
        }
    }

    fun navigateBackInBookshelf(): Boolean {
        if (showAllBookmarksPage.value) {
            showAllBookmarksPage.value = false
            return true
        }
        val stack = folderStack.value
        if (stack.isNotEmpty()) {
            folderStack.value = stack.dropLast(1)
            return true
        }
        if (uiState.value.appPreferences.bookshelfMode == BookshelfMode.CATEGORY &&
            selectedCategorySourceId.value != null
        ) {
            selectedCategorySourceId.value = null
            searchQuery.value = ""
            onlyFavorites.value = false
            lanraragiFilterMode.value = LanraragiFilterMode.ALL
            lanraragiAuthorCandidates.value = emptyList()
            opdsFilterMode.value = OpdsFilterMode.ALL
            opdsAuthorCandidates.value = emptyList()
            opdsGroupCandidates.value = emptyList()
            selectedOpdsGroup.value = null
            return true
        }
        return false
    }

    fun refreshCurrentBookshelfLocation() {
        val state = uiState.value
        viewModelScope.launch {
            isRefreshingFolder.value = true
            attemptedScanNodeIds.clear()
            state.currentNodes.forEach { attemptedCoverNodeIds.remove(it.id) }
            val stack = state.folderStack
            val failures = mutableListOf<String>()

            if (stack.isNotEmpty()) {
                val crumb = stack.last()
                val res = repository.refreshSingleBookshelfFolder(
                    sourceId = crumb.sourceId,
                    dirPathOrUrl = crumb.pathOrUrl,
                    folderName = crumb.name,
                    forceRescanFolders = true,
                    clearSourceCache = true
                )
                res.onFailure {
                    failures.add(it.localizedMessage ?: "请检查连接")
                }
            } else if (state.selectedCategorySourceId != null) {
                val src = state.visibleBookshelfSources.find { it.id == state.selectedCategorySourceId }
                if (src != null) {
                    val res = repository.refreshSingleBookshelfFolder(
                        sourceId = src.id,
                        dirPathOrUrl = repository.defaultRootPath(src),
                        folderName = src.name,
                        forceRescanFolders = true,
                        clearSourceCache = true
                    )
                    res.onFailure {
                        failures.add("${src.name}: ${it.localizedMessage ?: "请检查连接"}")
                    }
                }
            } else {
                val targetSources = state.selectedSourceFilter?.let { filterId ->
                    state.visibleBookshelfSources.filter { it.id == filterId }
                } ?: state.visibleBookshelfSources

                coroutineScope {
                    targetSources.map { src ->
                        async {
                            src.name to repository.refreshSingleBookshelfFolder(
                                sourceId = src.id,
                                dirPathOrUrl = repository.defaultRootPath(src),
                                folderName = src.name,
                                forceRescanFolders = true,
                                clearSourceCache = true
                            )
                        }
                    }.awaitAll().forEach { (name, res) ->
                        res.onFailure {
                            failures.add("$name: ${it.localizedMessage ?: "请检查连接"}")
                        }
                    }
                }
            }
            isRefreshingFolder.value = false
            manualRefreshTrigger.value += 1
            if (failures.isNotEmpty()) {
                statusMessage.value = "刷新目录失败: ${failures.joinToString("；")}"
            }
        }
    }

    fun openBookshelfWork(
        node: BookshelfNodeEntity,
        loadMode: NetworkLoadMode? = null,
        onOpenMangaId: (String) -> Unit
    ) {
        viewModelScope.launch {
            val mangaId = repository.ensureMangaItemForBookshelfNode(node)
            if (loadMode != null) {
                val pref = repository.getOrCreateMangaPreference(mangaId)
                repository.saveMangaPreference(pref.copy(networkLoadMode = loadMode))
            }
            onOpenMangaId(mangaId)
        }
    }

    fun openBookshelfWorkFromBeginning(
        node: BookshelfNodeEntity,
        loadMode: NetworkLoadMode? = null,
        onOpenMangaId: (String) -> Unit
    ) {
        viewModelScope.launch {
            val mangaId = repository.ensureMangaItemForBookshelfNode(node)
            repository.clearMangaProgress(mangaId)
            if (loadMode != null) {
                val pref = repository.getOrCreateMangaPreference(mangaId)
                repository.saveMangaPreference(pref.copy(networkLoadMode = loadMode))
            }
            onOpenMangaId(mangaId)
        }
    }

    fun restartMangaFromBeginning(
        mangaId: String,
        onOpenMangaId: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.clearMangaProgress(mangaId)
            onOpenMangaId(mangaId)
        }
    }

    fun removeFromRecentHistory(mangaId: String) {
        viewModelScope.launch {
            repository.clearMangaProgress(mangaId)
            statusMessage.value = "已移除该漫画的阅读进度记录"
        }
    }

    fun clearAllRecentHistory() {
        viewModelScope.launch {
            repository.clearAllReadingProgress()
            statusMessage.value = "已清空阅读进度与最近阅读历史"
        }
    }

    fun openFileLocationForManga(
        manga: MangaItemEntity,
        onOpenLibraryTab: () -> Unit,
        onFallbackOpenBrowser: (LibrarySourceEntity, MangaItemEntity) -> Unit
    ) {
        viewModelScope.launch {
            val source = repository.getSource(manga.sourceId)
            if (source == null || source.protocol == SourceProtocol.BUNDLED_DEMO) {
                statusMessage.value = "未找到该书籍所属的已挂载目录"
                return@launch
            }
            val isVisibleInBookshelf = source.showInBookshelf || source.protocol == SourceProtocol.LOCAL_SAF
            if (!isVisibleInBookshelf) {
                onFallbackOpenBrowser(source, manga)
                return@launch
            }

            val trail = repository.resolveContainingFolderTrail(source, manga)
            val breadcrumbs = trail.map {
                BookshelfFolderBreadcrumb(
                    sourceId = it.sourceId,
                    pathOrUrl = it.pathOrUrl,
                    name = it.name
                )
            }

            showAllBookmarksPage.value = false
            searchQuery.value = ""
            onlyFavorites.value = false
            lanraragiFilterMode.value = LanraragiFilterMode.ALL
            opdsFilterMode.value = OpdsFilterMode.ALL
            selectedOpdsGroup.value = null

            if (uiState.value.appPreferences.bookshelfMode == BookshelfMode.CATEGORY) {
                selectedCategorySourceId.value = source.id
                selectedSourceFilter.value = null
            } else {
                selectedSourceFilter.value = source.id
            }
            folderStack.value = breadcrumbs

            val targetParentKey = breadcrumbs.lastOrNull()?.let {
                repository.normalizeNodeKey(source.protocol, it.pathOrUrl)
            } ?: ""
            val targetDirPathOrUrl = breadcrumbs.lastOrNull()?.pathOrUrl ?: repository.defaultRootPath(source)
            val targetDirName = breadcrumbs.lastOrNull()?.name ?: source.name

            onOpenLibraryTab()

            if (repository.countBookshelfChildren(source.id, targetParentKey) == 0) {
                isRefreshingFolder.value = true
                val res = repository.refreshSingleBookshelfFolder(
                    sourceId = source.id,
                    dirPathOrUrl = targetDirPathOrUrl,
                    folderName = targetDirName
                )
                isRefreshingFolder.value = false
                res.onFailure {
                    statusMessage.value = "读取所在目录失败: ${it.localizedMessage ?: "请检查连接"}"
                }
            }
        }
    }

    fun toggleNodeFavorite(node: BookshelfNodeEntity) {
        viewModelScope.launch {
            val mangaId = repository.ensureMangaItemForBookshelfNode(node)
            val currentFav = uiState.value.visibleMangaMap[mangaId]?.isFavorite ?: false
            repository.toggleFavorite(mangaId, !currentFav)
        }
    }

    fun toggleFavorite(item: MangaItemEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(item.id, !item.isFavorite)
        }
    }

    fun addLocalSafSource(name: String, treeUri: Uri, autoGenerateCovers: Boolean = true) {
        viewModelScope.launch {
            val id = "saf_${UUID.randomUUID().toString().take(8)}"
            isSyncingSourceId.value = id
            val source = LibrarySourceEntity(
                id = id,
                name = name.ifBlank { "本地漫画目录" },
                protocol = SourceProtocol.LOCAL_SAF,
                baseUrl = treeUri.toString(),
                autoGenerateCovers = autoGenerateCovers,
                showInBookshelf = true
            )
            val res = repository.addAndSyncSource(source)
            isSyncingSourceId.value = null
            statusMessage.value = res.fold(
                onSuccess = { "本地目录扫描完成，已加入书架并索引 $it 部作品" },
                onFailure = { "扫描失败: ${it.localizedMessage}" }
            )
        }
    }

    fun addOrUpdateNetworkSource(
        existingSourceId: String? = null,
        name: String,
        protocol: SourceProtocol,
        baseUrl: String,
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        username: String,
        secretCredential: String,
        smbDialect: SmbDialectOption,
        networkLoadMode: NetworkLoadMode,
        autoGenerateCovers: Boolean,
        trustSelfSignedCert: Boolean,
        showInBookshelf: Boolean
    ) {
        viewModelScope.launch {
            val id = existingSourceId ?: "${protocol.name.lowercase()}_${UUID.randomUUID().toString().take(8)}"
            isSyncingSourceId.value = id
            val source = LibrarySourceEntity(
                id = id,
                name = name.ifBlank { "${protocol.shortBadge} 书库" },
                protocol = protocol,
                baseUrl = baseUrl.trim(),
                host = host.trim(),
                port = if (port > 0) port else protocol.defaultPort,
                shareName = shareName.trim(),
                remotePath = remotePath.trim().ifBlank { "/" },
                username = username.trim(),
                secretCredential = secretCredential,
                smbDialect = smbDialect,
                networkLoadMode = networkLoadMode,
                autoGenerateCovers = autoGenerateCovers,
                trustSelfSignedCert = trustSelfSignedCert,
                showInBookshelf = showInBookshelf
            )
            val res = if (existingSourceId == null) {
                repository.addNetworkSourceQuick(source)
            } else {
                repository.updateNetworkSource(source)
            }
            isSyncingSourceId.value = null
            statusMessage.value = res.fold(
                onSuccess = { msg ->
                    val bookshelfHint = if (showInBookshelf) "并已获取目录结构展示在书架" else "仅保留在目录浏览中"
                    if (existingSourceId == null) {
                        "已挂载「${source.name}」，$msg，$bookshelfHint"
                    } else {
                        "已更新「${source.name}」，$msg，$bookshelfHint"
                    }
                },
                onFailure = { e ->
                    val prefix = if (existingSourceId == null) "已保存「${source.name}」" else "已更新「${source.name}」"
                    "$prefix，但连接测试未通过: ${e.localizedMessage ?: "请检查网络参数"}"
                }
            )
        }
    }

    fun renameSource(sourceId: String, newName: String) {
        viewModelScope.launch {
            repository.renameSource(sourceId, newName)
            statusMessage.value = "已更新目录名称"
        }
    }

    fun testConnection(
        protocol: SourceProtocol,
        baseUrl: String,
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        username: String,
        secretCredential: String,
        smbDialect: SmbDialectOption,
        trustSelfSignedCert: Boolean
    ) {
        viewModelScope.launch {
            isTestingConnection.value = true
            testResultMessage.value = null
            val probe = LibrarySourceEntity(
                id = "probe",
                name = "Test",
                protocol = protocol,
                baseUrl = baseUrl.trim(),
                host = host.trim(),
                port = if (port > 0) port else protocol.defaultPort,
                shareName = shareName.trim(),
                remotePath = remotePath.trim().ifBlank { "/" },
                username = username.trim(),
                secretCredential = secretCredential,
                smbDialect = smbDialect,
                trustSelfSignedCert = trustSelfSignedCert
            )
            val res = repository.testSourceConnection(probe)
            isTestingConnection.value = false
            testResultMessage.value = res.fold(
                onSuccess = { it },
                onFailure = { "连接失败: ${it.localizedMessage ?: it.javaClass.simpleName}" }
            )
        }
    }

    fun syncSource(sourceId: String) {
        viewModelScope.launch {
            isSyncingSourceId.value = sourceId
            val res = repository.syncSource(sourceId)
            isSyncingSourceId.value = null
            statusMessage.value = res.fold(
                onSuccess = { "目录结构同步完成，索引 $it 部作品" },
                onFailure = { "同步失败: ${it.localizedMessage}" }
            )
        }
    }

    fun deleteSource(sourceId: String) {
        viewModelScope.launch {
            if (selectedCategorySourceId.value == sourceId) {
                selectedCategorySourceId.value = null
                folderStack.value = emptyList()
            } else if (folderStack.value.any { it.sourceId == sourceId }) {
                folderStack.value = emptyList()
            }
            repository.deleteSource(sourceId)
            statusMessage.value = "已移除书库源及关联本地封面缓存"
        }
    }

    fun updateMangaNetworkMode(mangaId: String, mode: NetworkLoadMode) {
        viewModelScope.launch {
            val pref = repository.getOrCreateMangaPreference(mangaId)
            repository.saveMangaPreference(pref.copy(networkLoadMode = mode))
            statusMessage.value = "已更新加载模式: ${mode.label}"
        }
    }

    class Factory(
        private val repository: MangaRepository,
        private val prefDaoFlow: kotlinx.coroutines.flow.Flow<List<MangaPreferenceEntity>>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository, prefDaoFlow) as T
        }
    }
}
