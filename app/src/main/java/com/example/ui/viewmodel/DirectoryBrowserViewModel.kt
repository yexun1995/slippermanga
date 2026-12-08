package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.model.AppPreferences
import com.example.data.model.DirectorySortOrder
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpdsBrowserLocalSort
import com.example.data.model.OpdsBrowserViewMode
import com.example.data.model.SourceProtocol
import com.example.data.remote.LanraragiArchive
import com.example.data.remote.OpdsClient
import com.example.data.remote.OpdsEntry
import com.example.data.remote.OpdsFeed
import com.example.data.remote.OpdsSectionGroup
import com.example.data.remote.RemoteDirectoryItem
import com.example.data.repository.MangaRepository
import com.example.util.NaturalSort
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class DirectoryBrowserUiState(
    val activeSource: LibrarySourceEntity? = null,
    val pathStack: List<String> = emptyList(),
    val directoryItems: List<RemoteDirectoryItem> = emptyList(),
    val itemCovers: Map<String, String> = emptyMap(),
    val opdsFeed: OpdsFeed? = null,
    val opdsLocalSort: OpdsBrowserLocalSort = OpdsBrowserLocalSort.DEFAULT,
    val opdsBooksOnly: Boolean = false,
    val isLoadingMoreOpds: Boolean = false,
    val loadingMoreOpdsGroupId: String? = null,
    val lanraragiArchives: List<LanraragiArchive> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val importingMessage: String? = null
)

class DirectoryBrowserViewModel(
    private val repository: MangaRepository
) : ViewModel() {

    val sources: StateFlow<List<LibrarySourceEntity>> = repository.allSources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appPreferences: StateFlow<AppPreferences> = repository.appPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _uiState = MutableStateFlow(DirectoryBrowserUiState())
    val uiState: StateFlow<DirectoryBrowserUiState> = _uiState.asStateFlow()

    private var restoredOnce = false
    private var lazyCoverJob: Job? = null
    private val scrollPositions = mutableMapOf<String, Pair<Int, Int>>()

    fun getScrollPosition(key: String): Pair<Int, Int> = scrollPositions[key] ?: (0 to 0)
    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        scrollPositions[key] = index to offset
    }

    init {
        restoreLastVisitedDirectoryIfEnabled()
        observeActiveSourceEdits()
    }

    private fun observeActiveSourceEdits() {
        viewModelScope.launch {
            repository.allSources.collect { latestSources ->
                val curActive = _uiState.value.activeSource ?: return@collect
                val updated = latestSources.find { it.id == curActive.id }
                if (updated == null) {
                    exitToRoot()
                } else if (updated != curActive) {
                    _uiState.update { it.copy(activeSource = updated) }
                }
            }
        }
    }

    private fun restoreLastVisitedDirectoryIfEnabled() {
        if (restoredOnce) return
        restoredOnce = true
        viewModelScope.launch {
            val prefs = repository.appPreferences.first()
            if (prefs.rememberLastDirectory && !prefs.lastDirectorySourceId.isNullOrBlank()) {
                val src = repository.getSource(prefs.lastDirectorySourceId)
                if (src != null && src.protocol != SourceProtocol.BUNDLED_DEMO) {
                    val stack = prefs.lastDirectoryStack.ifEmpty {
                        listOf(defaultRootPath(src))
                    }
                    _uiState.update { it.copy(activeSource = src, pathStack = stack) }
                    loadSourceLocation(src, stack.last())
                }
            }
        }
    }

    fun openSourceRoot(source: LibrarySourceEntity) {
        val rootPath = defaultRootPath(source)
        val newStack = listOf(rootPath)
        _uiState.update {
            it.copy(
                activeSource = source,
                pathStack = newStack,
                directoryItems = emptyList(),
                itemCovers = emptyMap(),
                opdsFeed = null,
                opdsLocalSort = OpdsBrowserLocalSort.DEFAULT,
                opdsBooksOnly = false,
                isLoadingMoreOpds = false,
                loadingMoreOpdsGroupId = null,
                lanraragiArchives = emptyList(),
                error = null
            )
        }
        persistDirectoryPosition(source.id, newStack)
        loadSourceLocation(source, rootPath)
    }

    fun openContainingDirectoryForManga(source: LibrarySourceEntity, manga: MangaItemEntity) {
        if (source.protocol == SourceProtocol.OPDS ||
            source.protocol == SourceProtocol.LANRARAGI ||
            source.protocol == SourceProtocol.BUNDLED_DEMO
        ) {
            openSourceRoot(source)
            return
        }
        viewModelScope.launch {
            val trail = repository.resolveContainingFolderTrail(source, manga)
            val rootPath = defaultRootPath(source)
            val newStack = buildList {
                add(rootPath)
                trail.forEach { step ->
                    if (step.pathOrUrl.isNotBlank() && lastOrNull() != step.pathOrUrl) {
                        add(step.pathOrUrl)
                    }
                }
            }
            val target = newStack.last()
            _uiState.update {
                it.copy(
                    activeSource = source,
                    pathStack = newStack,
                    directoryItems = emptyList(),
                    itemCovers = emptyMap(),
                    opdsFeed = null,
                    opdsLocalSort = OpdsBrowserLocalSort.DEFAULT,
                    opdsBooksOnly = false,
                    isLoadingMoreOpds = false,
                    loadingMoreOpdsGroupId = null,
                    lanraragiArchives = emptyList(),
                    error = null
                )
            }
            persistDirectoryPosition(source.id, newStack)
            loadSourceLocation(source, target)
        }
    }

    fun openSubDirectory(pathOrUrl: String) {
        val src = _uiState.value.activeSource ?: return
        val currentTop = _uiState.value.pathStack.lastOrNull()
        val newStack = if (currentTop == pathOrUrl) {
            _uiState.value.pathStack
        } else {
            _uiState.value.pathStack + pathOrUrl
        }
        _uiState.update {
            it.copy(
                pathStack = newStack,
                isLoadingMoreOpds = false,
                loadingMoreOpdsGroupId = null,
                error = null
            )
        }
        persistDirectoryPosition(src.id, newStack)
        loadSourceLocation(src, pathOrUrl, forceRefresh = currentTop == pathOrUrl)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        val src = state.activeSource ?: return false
        return if (state.pathStack.size > 1) {
            val newStack = state.pathStack.dropLast(1)
            _uiState.update {
                it.copy(
                    pathStack = newStack,
                    isLoadingMoreOpds = false,
                    loadingMoreOpdsGroupId = null,
                    error = null
                )
            }
            persistDirectoryPosition(src.id, newStack)
            loadSourceLocation(src, newStack.last())
            true
        } else {
            exitToRoot()
            true
        }
    }

    fun navigateOpdsHome() {
        val state = _uiState.value
        val src = state.activeSource ?: return
        if (src.protocol != SourceProtocol.OPDS) return
        val homeUrl = state.opdsFeed?.startUrl?.takeIf { it.isNotBlank() } ?: defaultRootPath(src)
        val newStack = listOf(homeUrl)
        _uiState.update {
            it.copy(
                pathStack = newStack,
                isLoadingMoreOpds = false,
                loadingMoreOpdsGroupId = null,
                error = null
            )
        }
        persistDirectoryPosition(src.id, newStack)
        loadSourceLocation(src, homeUrl)
    }

    fun navigateOpdsUp() {
        val state = _uiState.value
        val src = state.activeSource ?: return
        if (state.pathStack.size > 1) {
            navigateUp()
            return
        }
        val upUrl = state.opdsFeed?.upUrl?.takeIf { it.isNotBlank() && it != state.pathStack.lastOrNull() }
        if (upUrl != null) {
            val newStack = listOf(upUrl)
            _uiState.update {
                it.copy(
                    pathStack = newStack,
                    isLoadingMoreOpds = false,
                    loadingMoreOpdsGroupId = null,
                    error = null
                )
            }
            persistDirectoryPosition(src.id, newStack)
            loadSourceLocation(src, upUrl)
        } else {
            exitToRoot()
        }
    }

    fun exitToRoot() {
        lazyCoverJob?.cancel()
        _uiState.update { DirectoryBrowserUiState() }
        persistDirectoryPosition(null, emptyList())
    }

    fun refreshCurrent() {
        val state = _uiState.value
        val src = state.activeSource ?: return
        val target = state.pathStack.lastOrNull() ?: defaultRootPath(src)
        loadSourceLocation(src, target, forceRefresh = true)
    }

    fun setOpdsBrowserViewMode(mode: OpdsBrowserViewMode) {
        viewModelScope.launch {
            repository.updateAppPreferences { it.copy(opdsBrowserViewMode = mode) }
        }
    }

    fun setOpdsLocalSort(sort: OpdsBrowserLocalSort) {
        _uiState.update { it.copy(opdsLocalSort = sort) }
    }

    fun toggleOpdsBooksOnly() {
        _uiState.update { it.copy(opdsBooksOnly = !it.opdsBooksOnly) }
    }

    fun loadMoreOpdsFeed() {
        val state = _uiState.value
        val src = state.activeSource ?: return
        val currentFeed = state.opdsFeed ?: return
        val nextUrl = currentFeed.nextPageUrl ?: return
        if (src.protocol != SourceProtocol.OPDS || state.isLoadingMoreOpds) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreOpds = true, error = null) }
            val res = repository.browseOpdsFeedForBrowser(src, nextUrl, isRootEntry = false)
            res.fold(
                onSuccess = { nextFeed ->
                    val existingPubKeys = currentFeed.publications.mapTo(HashSet()) { opdsPubDedupKey(it) }
                    val mergedPubs = currentFeed.publications + nextFeed.publications.filter {
                        existingPubKeys.add(opdsPubDedupKey(it))
                    }
                    val existingNavKeys = currentFeed.navigationItems.mapTo(HashSet()) { opdsNavDedupKey(it) }
                    val mergedNavs = currentFeed.navigationItems + nextFeed.navigationItems.filter {
                        existingNavKeys.add(opdsNavDedupKey(it))
                    }
                    val existingSubKeys = currentFeed.subsections.mapTo(HashSet()) { opdsNavDedupKey(it) }
                    val mergedSubs = currentFeed.subsections + nextFeed.subsections.filter {
                        existingSubKeys.add(opdsNavDedupKey(it))
                    }
                    val mergedGroups = mergeOpdsGroups(currentFeed.groups, nextFeed.groups)
                    val mergedEntries = if (currentFeed.isOpds2) {
                        if (mergedPubs.isEmpty() && mergedGroups.isEmpty() && mergedNavs.isNotEmpty()) {
                            mergedNavs.filter { !it.isAcquisitionBook }
                        } else {
                            emptyList()
                        }
                    } else {
                        mergedSubs + mergedPubs
                    }
                    val resolvedNext = nextFeed.nextPageUrl?.takeUnless { it == nextUrl }
                    val updatedFeed = currentFeed.copy(
                        entries = mergedEntries,
                        navigationItems = mergedNavs,
                        subsections = mergedSubs,
                        publications = mergedPubs,
                        groups = mergedGroups,
                        nextPageUrl = resolvedNext
                    )
                    _uiState.update {
                        it.copy(
                            isLoadingMoreOpds = false,
                            opdsFeed = updatedFeed
                        )
                    }
                    val newTargets = nextFeed.allBooks + nextFeed.navigationItems + nextFeed.subsections
                    startLazyOpdsCoverAcquisitionForEntries(src, newTargets, replaceExistingJob = false)
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isLoadingMoreOpds = false,
                            error = e.localizedMessage ?: "加载更多 OPDS 内容失败"
                        )
                    }
                }
            )
        }
    }

    fun loadMoreOpdsGroup(groupId: String) {
        val state = _uiState.value
        val src = state.activeSource ?: return
        val currentFeed = state.opdsFeed ?: return
        if (src.protocol != SourceProtocol.OPDS || state.loadingMoreOpdsGroupId != null) return
        val targetIndex = currentFeed.groups.indexOfFirst { it.id == groupId }
        if (targetIndex < 0) return
        val targetGroup = currentFeed.groups[targetIndex]
        val nextUrl = targetGroup.nextPageUrl ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(loadingMoreOpdsGroupId = groupId) }
            val res = repository.browseOpdsFeedForBrowser(src, nextUrl, isRootEntry = false)
            res.fold(
                onSuccess = { pageFeed ->
                    val matchingIncomingGroup = pageFeed.groups.firstOrNull {
                        it.id == targetGroup.id || it.title.equals(targetGroup.title, ignoreCase = true)
                    }
                    val rawIncomingPubs = buildList {
                        addAll(pageFeed.publications)
                        if (matchingIncomingGroup != null) addAll(matchingIncomingGroup.publications)
                    }.map { pub ->
                        val mergedGroupTitles = (pub.groupTitles + targetGroup.title)
                            .filter { it.isNotBlank() }
                            .distinct()
                        pub.copy(
                            groupTitle = pub.groupTitle.ifBlank { targetGroup.title },
                            groupTitles = mergedGroupTitles
                        )
                    }
                    val existingKeys = targetGroup.publications.mapTo(HashSet()) { opdsPubDedupKey(it) }
                    val addedPubs = rawIncomingPubs.filter { existingKeys.add(opdsPubDedupKey(it)) }

                    val rawIncomingNavs = matchingIncomingGroup?.navigationItems
                        ?: if (pageFeed.publications.isEmpty() && targetGroup.navigationItems.isNotEmpty()) {
                            pageFeed.navigationItems
                        } else {
                            emptyList()
                        }
                    val existingNavKeys = targetGroup.navigationItems.mapTo(HashSet()) { opdsNavDedupKey(it) }
                    val addedNavs = rawIncomingNavs.filter {
                        !it.isAcquisitionBook && existingNavKeys.add(opdsNavDedupKey(it))
                    }

                    val nextGroupUrl = (matchingIncomingGroup?.nextPageUrl ?: pageFeed.nextPageUrl)
                        ?.takeUnless { it == nextUrl }
                    val updatedGroup = targetGroup.copy(
                        publications = targetGroup.publications + addedPubs,
                        navigationItems = targetGroup.navigationItems + addedNavs,
                        nextPageUrl = nextGroupUrl
                    )
                    val updatedGroups = currentFeed.groups.toMutableList().apply {
                        set(targetIndex, updatedGroup)
                    }
                    _uiState.update { cur ->
                        val latestFeed = cur.opdsFeed ?: currentFeed
                        cur.copy(
                            loadingMoreOpdsGroupId = null,
                            opdsFeed = latestFeed.copy(groups = updatedGroups)
                        )
                    }
                    startLazyOpdsCoverAcquisitionForEntries(src, addedPubs + addedNavs, replaceExistingJob = false)
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            loadingMoreOpdsGroupId = null,
                            error = e.localizedMessage ?: "加载分组分页失败"
                        )
                    }
                }
            )
        }
    }

    private fun mergeOpdsGroups(
        existing: List<OpdsSectionGroup>,
        incoming: List<OpdsSectionGroup>
    ): List<OpdsSectionGroup> {
        if (incoming.isEmpty()) return existing
        val result = existing.toMutableList()
        incoming.forEach { inc ->
            val idx = result.indexOfFirst {
                it.id == inc.id || (it.title.isNotBlank() && it.title.equals(inc.title, ignoreCase = true))
            }
            if (idx < 0) {
                result.add(inc)
            } else {
                val cur = result[idx]
                val pubKeys = cur.publications.mapTo(HashSet()) { opdsPubDedupKey(it) }
                val navKeys = cur.navigationItems.mapTo(HashSet()) { opdsNavDedupKey(it) }
                result[idx] = cur.copy(
                    publications = cur.publications + inc.publications.filter { pubKeys.add(opdsPubDedupKey(it)) },
                    navigationItems = cur.navigationItems + inc.navigationItems.filter { navKeys.add(opdsNavDedupKey(it)) },
                    nextPageUrl = inc.nextPageUrl ?: cur.nextPageUrl,
                    moreUrl = cur.moreUrl ?: inc.moreUrl,
                    itemCount = inc.itemCount ?: cur.itemCount
                )
            }
        }
        return result
    }

    private fun opdsPubDedupKey(entry: OpdsEntry): String =
        (entry.acquisitionUrl ?: entry.publicationManifestUrl ?: entry.id).trim()

    private fun opdsNavDedupKey(entry: OpdsEntry): String =
        (entry.subsectionUrl ?: entry.acquisitionUrl ?: entry.id).trim()

    private fun loadSourceLocation(
        source: LibrarySourceEntity,
        pathOrUrl: String,
        forceRefresh: Boolean = false
    ) {
        lazyCoverJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMoreOpds = false,
                    loadingMoreOpdsGroupId = null,
                    error = null
                )
            }
            val prefs = repository.appPreferences.first()
            when (source.protocol) {
                SourceProtocol.OPDS -> {
                    val rootPath = defaultRootPath(source).trimEnd('/')
                    val normalizedTarget = pathOrUrl.trimEnd('/')
                    val isRootEntry = normalizedTarget == rootPath ||
                        normalizedTarget.endsWith("/opds/v2/catalog", ignoreCase = true)
                    val res = repository.browseOpdsFeedForBrowser(source, pathOrUrl, isRootEntry = isRootEntry)
                    _uiState.update { s ->
                        res.fold(
                            onSuccess = { feed -> s.copy(isLoading = false, opdsFeed = feed, itemCovers = emptyMap()) },
                            onFailure = { e -> s.copy(isLoading = false, error = e.localizedMessage ?: "加载 OPDS 目录失败") }
                        )
                    }
                    res.getOrNull()?.let { feed ->
                        startLazyOpdsCoverAcquisition(source, feed)
                    }
                }
                SourceProtocol.LANRARAGI -> {
                    val res = repository.listLanraragiForBrowser(source)
                    val sortedRes = res.map { arcs -> sortLanraragiArchives(arcs, prefs.lanraragiSortOrder) }
                    _uiState.update { s ->
                        sortedRes.fold(
                            onSuccess = { arcs -> s.copy(isLoading = false, lanraragiArchives = arcs, itemCovers = emptyMap()) },
                            onFailure = { e -> s.copy(isLoading = false, error = e.localizedMessage ?: "加载 LANraragi 失败") }
                        )
                    }
                    sortedRes.getOrNull()?.let { arcs ->
                        startLazyLanraragiCoverAcquisition(source, arcs)
                    }
                }
                SourceProtocol.BUNDLED_DEMO -> {
                    exitToRoot()
                }
                else -> {
                    val res = repository.listRemoteDirectory(source, pathOrUrl, forceRefresh = forceRefresh)
                    if (res.isFailure) {
                        _uiState.update { s ->
                            s.copy(
                                isLoading = false,
                                error = res.exceptionOrNull()?.localizedMessage ?: "读取目录失败"
                            )
                        }
                        return@launch
                    }

                    val rawItems = res.getOrThrow()
                    val filtered = rawItems.filter { prefs.showHiddenFiles || !it.name.startsWith(".") }
                    val sorted = sortItems(filtered, prefs.directorySortOrder)

                    // 1. Immediately read cached local covers from disk without hitting the source drive
                    val diskCovers = repository.getCachedCoversForItems(source.id, sorted)
                    _uiState.update { s ->
                        s.copy(isLoading = false, directoryItems = sorted, itemCovers = diskCovers)
                    }

                    // 2. Prune deleted files detected inside this live directory listing
                    repository.pruneMissingItemsInDirectory(source, pathOrUrl, rawItems)

                    // 3. Naturally & lazily acquire missing covers while the user browses this folder
                    if (source.autoGenerateCovers) {
                        startLazyDirectoryCoverAcquisition(source, sorted, diskCovers)
                    }
                }
            }
        }
    }

    private fun startLazyDirectoryCoverAcquisition(
        source: LibrarySourceEntity,
        items: List<RemoteDirectoryItem>,
        alreadyCached: Map<String, String>
    ) {
        lazyCoverJob?.cancel()
        val missing = items.filter { item ->
            item.fullPathOrUrl !in alreadyCached &&
                (item.isDirectory || NaturalSort.isArchiveFile(item.name))
        }
        if (missing.isEmpty()) return

        val gate = Semaphore(2)
        lazyCoverJob = viewModelScope.launch {
            missing.take(24).forEach { item ->
                launch {
                    gate.withPermit {
                        val path = repository.acquireCoverLazilyForBrowserItem(source, item)
                        if (path != null) {
                            _uiState.update { cur ->
                                cur.copy(itemCovers = cur.itemCovers + (item.fullPathOrUrl to path))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startLazyOpdsCoverAcquisition(
        source: LibrarySourceEntity,
        feed: OpdsFeed
    ) {
        val targets = buildList {
            addAll(feed.allBooks)
            addAll(feed.navigationItems)
            addAll(feed.subsections)
            feed.groups.forEach { addAll(it.navigationItems) }
        }.distinctBy { it.acquisitionUrl ?: it.publicationManifestUrl ?: it.subsectionUrl ?: it.id }
        startLazyOpdsCoverAcquisitionForEntries(source, targets, replaceExistingJob = true)
    }

    private fun startLazyOpdsCoverAcquisitionForEntries(
        source: LibrarySourceEntity,
        entries: List<OpdsEntry>,
        replaceExistingJob: Boolean
    ) {
        if (!source.autoGenerateCovers || entries.isEmpty()) return
        if (replaceExistingJob) {
            lazyCoverJob?.cancel()
        }
        val existingCovers = _uiState.value.itemCovers
        val candidates = entries
            .filter { entry ->
                val key = entry.acquisitionUrl ?: entry.publicationManifestUrl ?: entry.subsectionUrl
                key != null && !existingCovers.containsKey(key) &&
                    (!entry.thumbnailUrl.isNullOrBlank() || !entry.coverUrl.isNullOrBlank())
            }
            .take(30)
        if (candidates.isEmpty()) return

        val gate = Semaphore(2)
        val job = viewModelScope.launch {
            candidates.forEach { entry ->
                val key = entry.acquisitionUrl ?: entry.publicationManifestUrl ?: entry.subsectionUrl ?: return@forEach
                launch {
                    gate.withPermit {
                        val path = repository.acquireOpdsCoverLazily(source, entry)
                        if (path != null) {
                            _uiState.update { cur ->
                                cur.copy(itemCovers = cur.itemCovers + (key to path))
                            }
                        }
                    }
                }
            }
        }
        if (replaceExistingJob) {
            lazyCoverJob = job
        }
    }

    private fun startLazyLanraragiCoverAcquisition(
        source: LibrarySourceEntity,
        archives: List<LanraragiArchive>
    ) {
        if (!source.autoGenerateCovers) return
        lazyCoverJob?.cancel()
        val gate = Semaphore(2)
        lazyCoverJob = viewModelScope.launch {
            archives.take(24).forEach { arc ->
                launch {
                    gate.withPermit {
                        val path = repository.acquireLanraragiCoverLazily(source, arc)
                        if (path != null) {
                            _uiState.update { cur ->
                                cur.copy(itemCovers = cur.itemCovers + (arc.arcId to path))
                            }
                        }
                    }
                }
            }
        }
    }

    fun openDirectoryItem(item: RemoteDirectoryItem, onOpenMangaId: (String) -> Unit) {
        val src = _uiState.value.activeSource ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(importingMessage = "正在准备 ${item.name}...") }
            val manga: MangaItemEntity = repository.importRemoteItemAsManga(src, item)
            _uiState.update { it.copy(importingMessage = null) }
            onOpenMangaId(manga.id)
        }
    }

    fun openOpdsEntry(entry: OpdsEntry, onOpenMangaId: (String) -> Unit) {
        openOpdsEntryWithMode(entry = entry, loadMode = null, fromBeginning = false, onOpenMangaId = onOpenMangaId)
    }

    fun openOpdsEntryWithMode(
        entry: OpdsEntry,
        loadMode: NetworkLoadMode? = null,
        fromBeginning: Boolean = false,
        onOpenMangaId: (String) -> Unit
    ) {
        val src = _uiState.value.activeSource ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(importingMessage = "正在导入 ${entry.title}...") }
            val manga = repository.importOpdsEntry(src, entry)
            if (loadMode != null) {
                val pref = repository.getOrCreateMangaPreference(manga.id)
                if (pref.networkLoadMode != loadMode) {
                    repository.saveMangaPreference(pref.copy(networkLoadMode = loadMode))
                }
            }
            if (fromBeginning) {
                repository.clearMangaProgress(manga.id)
            }
            _uiState.update { it.copy(importingMessage = null) }
            onOpenMangaId(manga.id)
        }
    }

    fun openLanraragiArchive(arc: LanraragiArchive, onOpenMangaId: (String) -> Unit) {
        val src = _uiState.value.activeSource ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(importingMessage = "正在打开 ${arc.title}...") }
            val manga = repository.importLanraragiArchive(src, arc)
            _uiState.update { it.copy(importingMessage = null) }
            onOpenMangaId(manga.id)
        }
    }

    private fun persistDirectoryPosition(sourceId: String?, stack: List<String>) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    lastDirectorySourceId = sourceId,
                    lastDirectoryStack = stack
                )
            }
        }
    }

    private fun defaultRootPath(source: LibrarySourceEntity): String = when (source.protocol) {
        SourceProtocol.SMB -> source.remotePath.trim('/')
        SourceProtocol.FTP -> source.remotePath.ifBlank { "/" }
        else -> source.baseUrl
    }

    fun setLanraragiSortOrder(order: LanraragiSortOrder) {
        viewModelScope.launch {
            repository.updateAppPreferences { it.copy(lanraragiSortOrder = order) }
            val current = _uiState.value
            if (current.activeSource?.protocol == SourceProtocol.LANRARAGI) {
                val sorted = sortLanraragiArchives(current.lanraragiArchives, order)
                _uiState.update { it.copy(lanraragiArchives = sorted) }
                refreshCurrent()
            }
        }
    }

    fun searchOpds(query: String) {
        val feed = _uiState.value.opdsFeed ?: return
        val template = feed.searchUrlTemplate ?: return
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return
        val searchUrl = OpdsClient.buildSearchUrl(template, cleanQuery)
        openSubDirectory(searchUrl)
    }

    private fun sortLanraragiArchives(
        items: List<LanraragiArchive>,
        order: LanraragiSortOrder
    ): List<LanraragiArchive> {
        return when (order) {
            LanraragiSortOrder.NAME_ASC -> items.sortedWith { a, b -> NaturalSort.compare(a.title, b.title) }
            LanraragiSortOrder.NAME_DESC -> items.sortedWith { a, b -> NaturalSort.compare(b.title, a.title) }
            LanraragiSortOrder.SIZE_DESC -> items.sortedWith(
                compareByDescending<LanraragiArchive> { it.sizeBytes }
                    .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) }
            )
            LanraragiSortOrder.UPDATED_DESC -> items.sortedWith(
                compareByDescending<LanraragiArchive> {
                    if (it.dateAddedEpochMs > 0L) it.dateAddedEpochMs else it.lastReadEpochMs
                }.thenComparator { a, b -> NaturalSort.compare(a.title, b.title) }
            )
        }
    }

    private fun sortItems(items: List<RemoteDirectoryItem>, order: DirectorySortOrder): List<RemoteDirectoryItem> {
        return when (order) {
            DirectorySortOrder.NAME_ASC -> items.sortedWith(
                compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                    .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
            )
            DirectorySortOrder.NAME_DESC -> items.sortedWith(
                compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                    .thenComparator { a, b -> NaturalSort.compare(b.name, a.name) }
            )
            DirectorySortOrder.SIZE_DESC -> items.sortedWith(
                compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                    .thenByDescending { it.sizeBytes }
                    .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        lazyCoverJob?.cancel()
    }

    class Factory(private val repository: MangaRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DirectoryBrowserViewModel(repository) as T
        }
    }
}
