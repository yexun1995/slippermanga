package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Stream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cache.CacheManager
import com.example.data.local.db.BookshelfNodeEntity
import com.example.data.local.db.BookshelfNodeKind
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.model.AppLanguage
import com.example.data.model.BookshelfMode
import com.example.data.model.EnhancementType
import com.example.data.model.LanraragiFilterMode
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpdsFilterMode
import com.example.data.model.OpdsSortOrder
import com.example.data.model.SourceProtocol
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalConciseMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.viewmodel.BookmarkItemUi
import com.example.ui.viewmodel.LibraryUiState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    getScrollPosition: (String) -> Pair<Int, Int>,
    onSaveScrollPosition: (String, Int, Int) -> Unit,
    onSearchChange: (String) -> Unit,
    onSourceFilterChange: (String?) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onLanraragiFilterModeChange: (LanraragiFilterMode) -> Unit,
    onLanraragiSortOrderChange: (LanraragiSortOrder) -> Unit,
    onRefreshLanraragiAuthors: () -> Unit,
    onOpdsFilterModeChange: (OpdsFilterMode) -> Unit,
    onOpdsSortOrderChange: (OpdsSortOrder) -> Unit,
    onOpdsGroupFilterChange: (String?) -> Unit,
    onRefreshOpdsAuthors: () -> Unit,
    onSelectCategorySource: (LibrarySourceEntity) -> Unit,
    onOpenFolder: (BookshelfNodeEntity) -> Unit,
    onOpenNode: (BookshelfNodeEntity, NetworkLoadMode?) -> Unit,
    onOpenNodeFromBeginning: (BookshelfNodeEntity, NetworkLoadMode?) -> Unit,
    onContinueLatestManga: (MangaItemEntity) -> Unit,
    onOpenAllBookmarks: () -> Unit,
    onOpenBookmark: (mangaId: String, pageIndex: Int) -> Unit,
    onRemoveBookmark: (mangaId: String, pageIndex: Int) -> Unit,
    onToggleNodeFavorite: (BookshelfNodeEntity) -> Unit,
    onNavigateBack: () -> Unit,
    onRefreshCurrent: () -> Unit,
    onGoToSources: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sourceById = remember(state.visibleBookshelfSources) {
        state.visibleBookshelfSources.associateBy { it.id }
    }
    var inspectNode by remember { mutableStateOf<BookshelfNodeEntity?>(null) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var opdsGroupMenuExpanded by remember { mutableStateOf(false) }
    val isAuthorFilterContext = state.isCurrentCategoryLanraragi || state.isCurrentOpdsContext
    val isAuthorModeActive = (state.isCurrentCategoryLanraragi && state.lanraragiFilterMode == LanraragiFilterMode.AUTHOR) ||
        (state.isCurrentOpdsContext && state.opdsFilterMode == OpdsFilterMode.AUTHOR)
    var authorSuggestionsExpanded by remember(
        state.selectedCategorySourceId,
        state.activeOpdsSourceId,
        state.lanraragiFilterMode,
        state.opdsFilterMode
    ) {
        mutableStateOf(isAuthorModeActive)
    }

    BackHandler(enabled = state.canNavigateUp) {
        onNavigateBack()
    }

    if (!state.isPreferencesLoaded) {
        Box(modifier = modifier.fillMaxSize())
        return
    }

    if (state.showAllBookmarksPage) {
        AllBookmarksPage(
            bookmarks = state.allBookmarks,
            getScrollPosition = getScrollPosition,
            onSaveScrollPosition = onSaveScrollPosition,
            onBack = onNavigateBack,
            onOpenBookmark = onOpenBookmark,
            onRemoveBookmark = onRemoveBookmark,
            modifier = modifier
        )
        return
    }

    if (state.isCategoryPickerRoot) {
        // Category Mode Root: Show directory picker ONLY (no files or cover previews)
        CategoryDirectoryPickerScreen(
            visibleSources = state.visibleBookshelfSources,
            allBookmarksCount = state.allBookmarks.size,
            isSyncingSourceId = state.isSyncingSourceId,
            getScrollPosition = getScrollPosition,
            onSaveScrollPosition = onSaveScrollPosition,
            onSelectSource = onSelectCategorySource,
            onOpenAllBookmarks = onOpenAllBookmarks,
            onGoToSources = onGoToSources,
            modifier = modifier
        )
        return
    }

    val gridColumns = if (state.appPreferences.libraryGridColumns in 2..4) {
        GridCells.Fixed(state.appPreferences.libraryGridColumns)
    } else {
        GridCells.Adaptive(minSize = 148.dp)
    }

    val isInsideDirectoryOrCategory = state.folderStack.isNotEmpty() ||
        (state.appPreferences.bookshelfMode == BookshelfMode.CATEGORY && state.selectedCategorySourceId != null)

    val strings = LocalAppStrings.current
    Column(modifier = modifier.fillMaxSize()) {
        if (isInsideDirectoryOrCategory) {
            val selectedCategorySrc = state.selectedCategorySourceId?.let { sourceById[it] }
            val currentCrumb = state.folderStack.lastOrNull()
            val titleText = currentCrumb?.name ?: selectedCategorySrc?.name ?: strings.navDirectoryBrowser

            UnifiedTopBar(
                title = titleText,
                onBack = onNavigateBack,
                backContentDescription = strings.back,
                backTestTag = "bookshelf_back_button"
            ) {
                if (state.isRefreshingFolder) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    IconButton(
                        onClick = onRefreshCurrent,
                        modifier = Modifier.testTag("bookshelf_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                    }
                }
            }
        } else {
            UnifiedTopBar(title = strings.navLibrary) {
                if (state.visibleBookshelfSources.isNotEmpty()) {
                    if (state.isRefreshingFolder) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(
                            onClick = onRefreshCurrent,
                            modifier = Modifier.testTag("bookshelf_refresh_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                        }
                    }
                }
                OutlinedButton(
                    onClick = onOpenAllBookmarks,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .testTag("top_all_bookmarks_button")
                ) {
                    Icon(Icons.Default.Bookmarks, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${strings.libBookmarks} (${state.allBookmarks.size})", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        val scrollKey = "grid|${state.appPreferences.bookshelfMode}|${state.selectedCategorySourceId}|" +
            "${state.selectedSourceFilter}|${state.onlyFavorites}|${state.lanraragiFilterMode}|" +
            "${state.appPreferences.lanraragiSortOrder}|${state.opdsFilterMode}|" +
            "${state.appPreferences.opdsSortOrder}|${state.selectedOpdsGroup}|${state.searchQuery}|" +
            "${state.folderStack.lastOrNull()?.sourceId}:${state.folderStack.lastOrNull()?.pathOrUrl}"
        val gridState = key(scrollKey) {
            rememberPersistedLazyGridState(
                scrollKey = scrollKey,
                hasContent = state.currentNodes.isNotEmpty() && !state.isRefreshingFolder,
                getSaved = getScrollPosition,
                savePosition = onSaveScrollPosition
            )
        }

        LazyVerticalGrid(
            state = gridState,
            columns = gridColumns,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner in Classic Mode root
            if (state.appPreferences.showLibraryHeroBanner && !isInsideDirectoryOrCategory) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LibraryHeroHeader(
                        totalBooks = state.totalIndexedWorksCount,
                        sourceCount = state.visibleBookshelfSources.size,
                        latestManga = state.latestManga,
                        showBackgroundImage = state.appPreferences.showLibraryHeroImage,
                        onContinueReading = { state.latestManga?.let(onContinueLatestManga) },
                        onMountSource = onGoToSources
                    )
                }
            }

            // Search & Filter Bar
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { newValue ->
                            onSearchChange(newValue)
                            if (isAuthorModeActive) {
                                authorSuggestionsExpanded = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input"),
                        placeholder = {
                            val placeholderText = when {
                                state.isCurrentCategoryLanraragi && state.lanraragiFilterMode == LanraragiFilterMode.AUTHOR ->
                                    if (strings.language == AppLanguage.EN) "Filter by author..." else LanraragiFilterMode.AUTHOR.placeholder
                                state.isCurrentOpdsContext && state.opdsFilterMode == OpdsFilterMode.AUTHOR ->
                                    if (strings.language == AppLanguage.EN) "Filter by author..." else OpdsFilterMode.AUTHOR.placeholder
                                isInsideDirectoryOrCategory ->
                                    if (strings.language == AppLanguage.EN) "Search titles in this folder..." else "搜索当前目录或子目录中的作品..."
                                else ->
                                    if (strings.language == AppLanguage.EN) "Search title, author, or tag..." else "搜索已入库漫画标题、作者或标签..."
                            }
                            Text(placeholderText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "搜索") },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty() || isAuthorFilterContext) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (state.searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                onSearchChange("")
                                                if (isAuthorModeActive) {
                                                    authorSuggestionsExpanded = true
                                                }
                                            },
                                            modifier = Modifier.testTag("library_search_clear_button")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "清除搜索")
                                        }
                                    }
                                    if (isAuthorFilterContext) {
                                        Box {
                                            val buttonTag = if (state.isCurrentCategoryLanraragi) {
                                                "lanraragi_filter_button"
                                            } else {
                                                "opds_filter_button"
                                            }
                                            val menuTag = if (state.isCurrentCategoryLanraragi) {
                                                "lanraragi_filter_menu"
                                            } else {
                                                "opds_filter_menu"
                                            }
                                            val optionTag = if (state.isCurrentCategoryLanraragi) {
                                                "lanraragi_filter_option_author"
                                            } else {
                                                "opds_filter_option_author"
                                            }
                                            IconButton(
                                                onClick = { filterMenuExpanded = true },
                                                modifier = Modifier.testTag(buttonTag)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.FilterList,
                                                    contentDescription = "按作者筛选",
                                                    tint = if (isAuthorModeActive) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = filterMenuExpanded,
                                                onDismissRequest = { filterMenuExpanded = false },
                                                modifier = Modifier.testTag(menuTag)
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("按作者") },
                                                    leadingIcon = {
                                                        Icon(Icons.Default.Person, contentDescription = null)
                                                    },
                                                    trailingIcon = if (isAuthorModeActive) {
                                                        {
                                                            Icon(
                                                                Icons.Default.Check,
                                                                contentDescription = "已选中",
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    } else null,
                                                    onClick = {
                                                        filterMenuExpanded = false
                                                        if (state.isCurrentCategoryLanraragi) {
                                                            val nextMode = if (state.lanraragiFilterMode == LanraragiFilterMode.AUTHOR) {
                                                                LanraragiFilterMode.ALL
                                                            } else {
                                                                LanraragiFilterMode.AUTHOR
                                                            }
                                                            onLanraragiFilterModeChange(nextMode)
                                                            authorSuggestionsExpanded = (nextMode == LanraragiFilterMode.AUTHOR)
                                                        } else {
                                                            val nextMode = if (state.opdsFilterMode == OpdsFilterMode.AUTHOR) {
                                                                OpdsFilterMode.ALL
                                                            } else {
                                                                OpdsFilterMode.AUTHOR
                                                            }
                                                            onOpdsFilterModeChange(nextMode)
                                                            authorSuggestionsExpanded = (nextMode == OpdsFilterMode.AUTHOR)
                                                        }
                                                    },
                                                    modifier = Modifier.testTag(optionTag)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )

                    if (isAuthorModeActive && authorSuggestionsExpanded) {
                        val candidateSource = if (state.isCurrentCategoryLanraragi) {
                            state.lanraragiAuthorCandidates
                        } else {
                            state.opdsAuthorCandidates
                        }
                        val isLoadingAuthors = if (state.isCurrentCategoryLanraragi) {
                            state.isLoadingLanraragiAuthors
                        } else {
                            state.isLoadingOpdsAuthors
                        }
                        val queryTrimmed = state.searchQuery.trim()
                        val filteredAuthors = remember(candidateSource, queryTrimmed) {
                            val list = if (queryTrimmed.isEmpty()) {
                                candidateSource
                            } else {
                                candidateSource.filter {
                                    it.name.contains(queryTrimmed, ignoreCase = true)
                                }
                            }
                            list.take(30)
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(
                                    if (state.isCurrentCategoryLanraragi) {
                                        "lanraragi_author_suggestions"
                                    } else {
                                        "opds_author_suggestions"
                                    }
                                ),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 4.dp,
                            shadowElevation = 2.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "候选作者 (${filteredAuthors.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (isLoadingAuthors) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (state.isCurrentCategoryLanraragi) {
                                                    onRefreshLanraragiAuthors()
                                                } else {
                                                    onRefreshOpdsAuthors()
                                                }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Refresh,
                                                contentDescription = "刷新候选作者",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { authorSuggestionsExpanded = false },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.KeyboardArrowUp,
                                                contentDescription = "收起候选列表",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                if (filteredAuthors.isEmpty()) {
                                    Text(
                                        text = if (isLoadingAuthors) {
                                            "正在提取作者列表..."
                                        } else {
                                            "未匹配到候选作者，可直接输入关键词过滤"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 216.dp)
                                    ) {
                                        itemsIndexed(
                                            filteredAuthors,
                                            key = { idx, item -> "${item.namespace}_${item.name}_$idx" }
                                        ) { idx, candidate ->
                                            val rowTagPrefix = if (state.isCurrentCategoryLanraragi) {
                                                "lanraragi_author_item_"
                                            } else {
                                                "opds_author_item_"
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clickable {
                                                        onSearchChange(candidate.name)
                                                        authorSuggestionsExpanded = false
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                                    .testTag("$rowTagPrefix$idx"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = candidate.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "${candidate.weight} 部",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = MonoFontFamily,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (idx < filteredAuthors.lastIndex) {
                                                HorizontalDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = state.selectedSourceFilter == null && !state.onlyFavorites && state.selectedOpdsGroup == null,
                                onClick = {
                                    onSourceFilterChange(null)
                                    onOpdsGroupFilterChange(null)
                                    if (state.onlyFavorites) onToggleFavoritesFilter()
                                },
                                label = { Text("当前 (${state.currentNodes.size})") },
                                modifier = Modifier.testTag("filter_all_chip")
                            )
                        }
                        if (isAuthorModeActive) {
                            item {
                                FilterChip(
                                    selected = true,
                                    onClick = { authorSuggestionsExpanded = !authorSuggestionsExpanded },
                                    leadingIcon = {
                                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "退出按作者筛选",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    if (state.isCurrentCategoryLanraragi) {
                                                        onLanraragiFilterModeChange(LanraragiFilterMode.ALL)
                                                    } else {
                                                        onOpdsFilterModeChange(OpdsFilterMode.ALL)
                                                    }
                                                }
                                        )
                                    },
                                    label = { Text("筛选：按作者") },
                                    modifier = Modifier.testTag(
                                        if (state.isCurrentCategoryLanraragi) {
                                            "lanraragi_author_active_chip"
                                        } else {
                                            "opds_author_active_chip"
                                        }
                                    )
                                )
                            }
                        }
                        if (state.isCurrentCategoryLanraragi) {
                            item {
                                Box {
                                    FilterChip(
                                        selected = state.appPreferences.lanraragiSortOrder != LanraragiSortOrder.NAME_ASC,
                                        onClick = { sortMenuExpanded = true },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("排序：${state.appPreferences.lanraragiSortOrder.label}") },
                                        modifier = Modifier.testTag("lanraragi_category_sort_chip")
                                    )
                                    DropdownMenu(
                                        expanded = sortMenuExpanded,
                                        onDismissRequest = { sortMenuExpanded = false }
                                    ) {
                                        LanraragiSortOrder.entries.forEach { order ->
                                            val selected = state.appPreferences.lanraragiSortOrder == order
                                            DropdownMenuItem(
                                                text = { Text(order.label) },
                                                trailingIcon = if (selected) {
                                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                                } else null,
                                                onClick = {
                                                    sortMenuExpanded = false
                                                    onLanraragiSortOrderChange(order)
                                                },
                                                modifier = Modifier.testTag("lanraragi_quick_sort_${order.name.lowercase()}")
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "注：LANraragi 官方 API 未提供热门/点击度字段",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            },
                                            onClick = { sortMenuExpanded = false },
                                            enabled = false
                                        )
                                    }
                                }
                            }
                        }
                        if (state.isCurrentOpdsContext) {
                            item {
                                Box {
                                    FilterChip(
                                        selected = state.appPreferences.opdsSortOrder != OpdsSortOrder.NAME_ASC,
                                        onClick = { sortMenuExpanded = true },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("排序：${state.appPreferences.opdsSortOrder.label}") },
                                        modifier = Modifier.testTag("opds_category_sort_chip")
                                    )
                                    DropdownMenu(
                                        expanded = sortMenuExpanded,
                                        onDismissRequest = { sortMenuExpanded = false }
                                    ) {
                                        OpdsSortOrder.entries.forEach { order ->
                                            val selected = state.appPreferences.opdsSortOrder == order
                                            DropdownMenuItem(
                                                text = { Text(order.label) },
                                                trailingIcon = if (selected) {
                                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                                } else null,
                                                onClick = {
                                                    sortMenuExpanded = false
                                                    onOpdsSortOrderChange(order)
                                                },
                                                modifier = Modifier.testTag("opds_quick_sort_${order.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                            if (state.opdsGroupCandidates.isNotEmpty()) {
                                item {
                                    Box {
                                        FilterChip(
                                            selected = state.selectedOpdsGroup != null,
                                            onClick = { opdsGroupMenuExpanded = true },
                                            label = {
                                                Text(
                                                    state.selectedOpdsGroup?.let { "分组：$it" } ?: "全部分组"
                                                )
                                            },
                                            modifier = Modifier.testTag("opds_group_filter_chip")
                                        )
                                        DropdownMenu(
                                            expanded = opdsGroupMenuExpanded,
                                            onDismissRequest = { opdsGroupMenuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("全部分组") },
                                                trailingIcon = if (state.selectedOpdsGroup == null) {
                                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                                } else null,
                                                onClick = {
                                                    opdsGroupMenuExpanded = false
                                                    onOpdsGroupFilterChange(null)
                                                }
                                            )
                                            HorizontalDivider()
                                            state.opdsGroupCandidates.forEachIndexed { idx, (grpName, count) ->
                                                val selected = state.selectedOpdsGroup == grpName
                                                DropdownMenuItem(
                                                    text = { Text("$grpName ($count)") },
                                                    trailingIcon = if (selected) {
                                                        { Icon(Icons.Default.Check, contentDescription = null) }
                                                    } else null,
                                                    onClick = {
                                                        opdsGroupMenuExpanded = false
                                                        onOpdsGroupFilterChange(grpName)
                                                    },
                                                    modifier = Modifier.testTag("opds_group_option_$idx")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            FilterChip(
                                selected = state.onlyFavorites,
                                onClick = onToggleFavoritesFilter,
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (state.onlyFavorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (strings.language == AppLanguage.EN) "Favorites" else "收藏") },
                                modifier = Modifier.testTag("filter_favorites_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = onOpenAllBookmarks,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Bookmarks,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (strings.language == AppLanguage.EN) "${strings.libBookmarks} (${state.allBookmarks.size})" else "全部书签 (${state.allBookmarks.size})") },
                                modifier = Modifier.testTag("bookshelf_all_bookmarks_button")
                            )
                        }
                        if (!isInsideDirectoryOrCategory) {
                            items(state.visibleBookshelfSources, key = { it.id }) { src ->
                                FilterChip(
                                    selected = state.selectedSourceFilter == src.id,
                                    onClick = {
                                        onSourceFilterChange(if (state.selectedSourceFilter == src.id) null else src.id)
                                    },
                                    label = { Text("${src.protocol.shortBadge} · ${src.name}") }
                                )
                            }
                        }
                    }
                }
            }

            if (state.currentNodes.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (state.isRefreshingFolder || state.isSyncingSourceId != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    "正在读取目录结构...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        EmptyLibraryCard(
                            hasVisibleSources = state.visibleBookshelfSources.isNotEmpty(),
                            isInsideFolder = isInsideDirectoryOrCategory,
                            onGoToSources = onGoToSources,
                            onRefresh = onRefreshCurrent
                        )
                    }
                }
            } else {
                items(state.currentNodes, key = { it.id }) { node ->
                    val src = sourceById[node.sourceId]
                    val isFolder = node.nodeKind == BookshelfNodeKind.FOLDER ||
                        node.nodeKind == BookshelfNodeKind.OPDS_SUBSECTION

                    if (isFolder) {
                        FolderGridCard(
                            node = node,
                            source = src,
                            onClick = { onOpenFolder(node) }
                        )
                    } else {
                        val linkedManga = node.linkedMangaId?.let { state.visibleMangaMap[it] }
                        val pref = node.linkedMangaId?.let { state.preferencesMap[it] }
                        BookshelfWorkGridCard(
                            node = node,
                            manga = linkedManga,
                            source = src,
                            pref = pref,
                            onClick = { onOpenNode(node, null) },
                            onLongClick = { inspectNode = node },
                            onToggleFavorite = { onToggleNodeFavorite(node) }
                        )
                    }
                }
            }
        }
    }

    inspectNode?.let { node ->
        val manga = node.linkedMangaId?.let { state.visibleMangaMap[it] }
        val pref = node.linkedMangaId?.let { state.preferencesMap[it] }
        val src = sourceById[node.sourceId]
        val defaultMode = pref?.networkLoadMode ?: src?.networkLoadMode ?: state.appPreferences.defaultNetworkLoadMode
        BookshelfNodeInspectDialog(
            node = node,
            manga = manga,
            source = src,
            pref = pref,
            defaultLoadMode = defaultMode,
            onDismiss = { inspectNode = null },
            onOpenWithMode = { mode ->
                inspectNode = null
                onOpenNode(node, mode)
            },
            onStartFromBeginning = {
                inspectNode = null
                onOpenNodeFromBeginning(node, defaultMode)
            }
        )
    }
}

@Composable
private fun CategoryDirectoryPickerScreen(
    visibleSources: List<LibrarySourceEntity>,
    allBookmarksCount: Int,
    isSyncingSourceId: String?,
    getScrollPosition: (String) -> Pair<Int, Int>,
    onSaveScrollPosition: (String, Int, Int) -> Unit,
    onSelectSource: (LibrarySourceEntity) -> Unit,
    onOpenAllBookmarks: () -> Unit,
    onGoToSources: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pickerListState = rememberPersistedLazyListState(
        scrollKey = "category_picker_root",
        hasContent = visibleSources.isNotEmpty(),
        getSaved = getScrollPosition,
        savePosition = onSaveScrollPosition
    )
    Column(modifier = modifier.fillMaxSize()) {
        UnifiedTopBar(title = "分类书架") {
            OutlinedButton(
                onClick = onOpenAllBookmarks,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("category_all_bookmarks_button")
            ) {
                Icon(Icons.Default.Bookmarks, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("书签 ($allBookmarksCount)", style = MaterialTheme.typography.labelMedium)
            }
        }

        LazyColumn(
            state = pickerListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (visibleSources.isEmpty()) {
                item {
                    EmptyLibraryCard(
                        hasVisibleSources = false,
                        isInsideFolder = false,
                        onGoToSources = onGoToSources,
                        onRefresh = {}
                    )
                }
            } else {
                items(visibleSources, key = { it.id }) { src ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSource(src) }
                            .testTag("category_source_${src.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            UnifiedRoundedSquareIcon(
                                icon = when (src.protocol) {
                                    SourceProtocol.LOCAL_SAF -> Icons.Default.Folder
                                    SourceProtocol.SMB -> Icons.Default.Lan
                                    SourceProtocol.OPDS -> Icons.Default.RssFeed
                                    SourceProtocol.LANRARAGI -> Icons.Default.Dns
                                    SourceProtocol.WEBDAV -> Icons.Default.Cloud
                                    else -> Icons.Default.Storage
                                }
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = src.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = src.protocol.shortBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (src.itemCount > 0) "已索引 ${src.itemCount} 项 · 点击进入书架" else "点击浏览目录结构与作品",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSyncingSourceId == src.id) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "打开目录",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllBookmarksPage(
    bookmarks: List<BookmarkItemUi>,
    getScrollPosition: (String) -> Pair<Int, Int>,
    onSaveScrollPosition: (String, Int, Int) -> Unit,
    onBack: () -> Unit,
    onOpenBookmark: (mangaId: String, pageIndex: Int) -> Unit,
    onRemoveBookmark: (mangaId: String, pageIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberPersistedLazyListState(
        scrollKey = "all_bookmarks",
        hasContent = bookmarks.isNotEmpty(),
        getSaved = getScrollPosition,
        savePosition = onSaveScrollPosition
    )

    Column(modifier = modifier.fillMaxSize()) {
        UnifiedTopBar(
            title = "全部书签 (${bookmarks.size})",
            onBack = onBack,
            backContentDescription = "返回书架",
            backTestTag = "all_bookmarks_back_button"
        )

        if (bookmarks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmarks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text("暂无已保存的漫画书签", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "在漫画阅读页面点击顶部书签按钮或使用书签手势收藏页面后，即可在此统一浏览并续读。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(onClick = onBack) {
                            Text("返回书架")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(bookmarks, key = { "${it.manga.id}_${it.pageIndex}" }) { item ->
                    val coverPath = item.manga.coverPath?.takeIf { it.isNotBlank() && File(it).exists() }
                    val timeLabel = remember(item.updatedAt) {
                        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(item.updatedAt))
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBookmark(item.manga.id, item.pageIndex) }
                            .testTag("all_bookmarks_item_${item.manga.id}_${item.pageIndex}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MangaCoverImage(
                                coverPath = coverPath,
                                title = item.manga.title,
                                modifier = Modifier
                                    .size(48.dp, 68.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.manga.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Bookmark,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            val pageText = if (item.manga.totalPages > 0) {
                                                "第 ${item.pageIndex + 1} / ${item.manga.totalPages} 页"
                                            } else {
                                                "第 ${item.pageIndex + 1} 页"
                                            }
                                            Text(
                                                text = pageText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = MonoFontFamily,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.sourceName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "记录时间 $timeLabel · 点击立即续读",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onRemoveBookmark(item.manga.id, item.pageIndex) },
                                modifier = Modifier.testTag("remove_bookmark_${item.manga.id}_${item.pageIndex}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "删除书签",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberPersistedLazyGridState(
    scrollKey: String,
    hasContent: Boolean,
    getSaved: (String) -> Pair<Int, Int>,
    savePosition: (String, Int, Int) -> Unit
): LazyGridState {
    val saved = remember(scrollKey) { getSaved(scrollKey) }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = saved.first,
        initialFirstVisibleItemScrollOffset = saved.second
    )
    LaunchedEffect(gridState, scrollKey, hasContent) {
        if (hasContent) {
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect { (idx, off) -> savePosition(scrollKey, idx, off) }
        }
    }
    return gridState
}

@Composable
private fun rememberPersistedLazyListState(
    scrollKey: String,
    hasContent: Boolean,
    getSaved: (String) -> Pair<Int, Int>,
    savePosition: (String, Int, Int) -> Unit
): LazyListState {
    val saved = remember(scrollKey) { getSaved(scrollKey) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = saved.first,
        initialFirstVisibleItemScrollOffset = saved.second
    )
    LaunchedEffect(listState, scrollKey, hasContent) {
        if (hasContent) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect { (idx, off) -> savePosition(scrollKey, idx, off) }
        }
    }
    return listState
}

@Composable
private fun LibraryHeroHeader(
    totalBooks: Int,
    sourceCount: Int,
    latestManga: MangaItemEntity?,
    showBackgroundImage: Boolean,
    onContinueReading: () -> Unit,
    onMountSource: () -> Unit
) {
    val latestCoverFile = remember(latestManga?.coverPath) {
        latestManga?.coverPath
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        if (showBackgroundImage) {
            if (latestCoverFile != null) {
                AsyncImage(
                    model = latestCoverFile,
                    contentDescription = latestManga?.title ?: "最近阅读封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_library_hero),
                    contentDescription = "拖鞋漫画书架",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEB0B0C10),
                                Color(0xBD13151C),
                                Color(0x5513151C)
                            )
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$sourceCount 个书库 · $totalBooks 部作品",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (showBackgroundImage) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (latestManga != null) latestManga.title else "拖鞋漫画 · 高清漫库",
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (showBackgroundImage) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (latestManga != null) {
                        Button(
                            onClick = onContinueReading,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("hero_continue_reading_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            val pageText = if (latestManga.lastReadAt > 0) "继续第 ${latestManga.lastReadPage + 1} 页" else "开始阅读"
                            Text(pageText)
                        }
                    }
                    OutlinedButton(
                        onClick = onMountSource,
                        shape = RoundedCornerShape(12.dp),
                        colors = if (showBackgroundImage) {
                            ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("hero_mount_source_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("目录浏览")
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderGridCard(
    node: BookshelfNodeEntity,
    source: LibrarySourceEntity?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("bookshelf_folder_${node.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        color = Color(0xCC0B0C10),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = source?.protocol?.shortBadge ?: "目录",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (node.childCountHint > 0) "${node.childCountHint} 项" else "文件夹",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = node.name,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = if (node.nodeKind == BookshelfNodeKind.OPDS_SUBSECTION) "OPDS 分类目录" else "包含子目录 / 作品",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source?.name ?: "文件夹",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookshelfWorkGridCard(
    node: BookshelfNodeEntity,
    manga: MangaItemEntity?,
    source: LibrarySourceEntity?,
    pref: MangaPreferenceEntity?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val coverPath = manga?.coverPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ?: node.coverPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val isFavorite = manga?.isFavorite == true
    val totalPages = (manga?.totalPages ?: 0).takeIf { it > 0 } ?: node.totalPages
    val lastReadPage = manga?.lastReadPage ?: 0
    val lastReadAt = manga?.lastReadAt ?: 0L

    val kindSubLabel = when (node.nodeKind) {
        BookshelfNodeKind.MANGA_MERGED_IMAGES -> "散图合集 (${totalPages.coerceAtLeast(1)}P)"
        BookshelfNodeKind.MANGA_FOLDER_IMAGES -> "图片文件夹 (${totalPages.coerceAtLeast(1)}P)"
        else -> manga?.author?.takeIf { it.isNotBlank() } ?: node.format.label
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bookshelf_work_${node.id}")
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                MangaCoverImage(
                    coverPath = coverPath,
                    title = node.name,
                    modifier = Modifier.fillMaxSize()
                )

                // Top badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        color = Color(0xCC0B0C10),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = source?.protocol?.shortBadge ?: node.format.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (pref != null && pref.enhancementType != EnhancementType.NONE) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = pref.enhancementType.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = onToggleFavorite,
                            color = Color(0xAA0B0C10),
                            shape = CircleShape,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "收藏",
                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom progress overlay
                if (totalPages > 0) {
                    val progress = ((lastReadPage + 1).toFloat() / totalPages.coerceAtLeast(1)).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0xDD0B0C10))
                                )
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${lastReadPage + 1}/$totalPages",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = Color.White
                            )
                            if (pref != null) {
                                Text(
                                    text = pref.readingMode.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { if (lastReadAt > 0) progress else 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = kindSubLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MangaCoverImage(
    coverPath: String?,
    title: String,
    modifier: Modifier = Modifier
) {
    when {
        !coverPath.isNullOrBlank() && File(coverPath).exists() -> {
            AsyncImage(
                model = File(coverPath),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        else -> {
            Box(
                modifier = modifier
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    )
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    hasVisibleSources: Boolean,
    isInsideFolder: Boolean,
    onGoToSources: () -> Unit,
    onRefresh: () -> Unit
) {
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    val isEn = strings.language == com.example.data.model.AppLanguage.EN
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = when {
                    isInsideFolder -> if (isEn) "No items in this folder" else "此目录暂无可显示的作品或子文件夹"
                    hasVisibleSources -> if (isEn) "No matching items" else "当前筛选下没有匹配的漫画或目录"
                    else -> strings.libEmptyTitle
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            if (!conciseMode) {
                Text(
                    text = when {
                        isInsideFolder -> if (isEn) "Tap Refresh to reload the folder structure." else "您可以尝试点击刷新重新获取远程或本地文件夹结构"
                        hasVisibleSources -> if (isEn) "Try clearing your search or switching folders." else "可清除搜索条件或切换到其它目录查看"
                        else -> if (isEn) "Local folders appear automatically. Enable \"Add to Library\" for network sources in Browse." else "本地目录会自动加入书架；网络目录请在「目录浏览」添加或编辑并开启「添加到书库」"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isInsideFolder || hasVisibleSources) {
                    OutlinedButton(onClick = onRefresh) {
                        Text(strings.refresh)
                    }
                }
                Button(onClick = onGoToSources) {
                    Text(strings.libGoSources)
                }
            }
        }
    }
}

@Composable
private fun BookshelfNodeInspectDialog(
    node: BookshelfNodeEntity,
    manga: MangaItemEntity?,
    source: LibrarySourceEntity?,
    pref: MangaPreferenceEntity?,
    defaultLoadMode: NetworkLoadMode,
    onDismiss: () -> Unit,
    onOpenWithMode: (NetworkLoadMode) -> Unit,
    onStartFromBeginning: () -> Unit
) {
    val isRemote = source != null &&
        source.protocol != SourceProtocol.LOCAL_SAF &&
        source.protocol != SourceProtocol.BUNDLED_DEMO
    val sizeBytes = (manga?.fileSizeBytes ?: 0L).takeIf { it > 0L } ?: node.sizeBytes
    val totalPages = (manga?.totalPages ?: 0).takeIf { it > 0 } ?: node.totalPages
    val hasProgress = (manga?.lastReadAt ?: 0L) > 0L || (manga?.lastReadPage ?: 0) > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(node.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "来源：${source?.name ?: "未知"} (${source?.protocol?.displayName ?: node.format.label})",
                    style = MaterialTheme.typography.bodyMedium
                )
                val kindLabel = when (node.nodeKind) {
                    BookshelfNodeKind.MANGA_MERGED_IMAGES -> "类型：目录散图合并作品"
                    BookshelfNodeKind.MANGA_FOLDER_IMAGES -> "类型：纯图片漫画文件夹"
                    else -> "格式：${node.format.label}"
                }
                Text(kindLabel, style = MaterialTheme.typography.bodySmall)
                if (sizeBytes > 0L) {
                    Text("体积：${CacheManager.formatBytes(sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                }
                if (hasProgress) {
                    val pageLabel = if (totalPages > 0) {
                        "当前进度：第 ${(manga?.lastReadPage ?: 0) + 1} / $totalPages 页"
                    } else {
                        "当前进度：第 ${(manga?.lastReadPage ?: 0) + 1} 页"
                    }
                    Text(
                        text = pageLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (pref != null) {
                    Text(
                        "已记录偏好：${pref.readingMode.label} · ${pref.enhancementType.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                FilledTonalButton(
                    onClick = onStartFromBeginning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bookshelf_inspect_start_from_beginning")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("从头开始（清除进度并跳至第 1 页）")
                }
                if (isRemote) {
                    Text("选择本次网络加载方式：", style = MaterialTheme.typography.titleSmall)
                }
            }
        },
        confirmButton = {
            if (isRemote) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onOpenWithMode(NetworkLoadMode.STREAM_PREFETCH) }) {
                        Icon(Icons.Default.Stream, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("边看边缓存")
                    }
                    Button(onClick = { onOpenWithMode(NetworkLoadMode.DOWNLOAD_FULL) }) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("完整下载打开")
                    }
                }
            } else {
                Button(onClick = { onOpenWithMode(defaultLoadMode) }) {
                    Text("立即阅读")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
