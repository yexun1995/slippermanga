package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import com.example.data.cache.CacheManager
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpdsBrowserLocalSort
import com.example.data.model.OpdsBrowserViewMode
import com.example.data.model.SmbDialectOption
import com.example.data.model.SourceProtocol
import com.example.data.model.detectArchiveFormat
import com.example.data.remote.OpdsEntry
import com.example.data.remote.OpdsFeed
import com.example.data.remote.OpdsSectionGroup
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalConciseMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.viewmodel.DirectoryBrowserUiState
import com.example.ui.viewmodel.DirectoryBrowserViewModel
import com.example.ui.viewmodel.LibraryUiState
import com.example.util.NaturalSort
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DirectoryBrowserScreen(
    browserState: DirectoryBrowserUiState,
    browserViewModel: DirectoryBrowserViewModel,
    libraryState: LibraryUiState,
    onAddLocalSaf: (name: String, uri: Uri, generateCovers: Boolean) -> Unit,
    onSaveNetworkSource: (
        existingSourceId: String?,
        name: String,
        protocol: SourceProtocol,
        baseUrl: String,
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        username: String,
        secret: String,
        smbDialect: SmbDialectOption,
        loadMode: NetworkLoadMode,
        generateCovers: Boolean,
        trustSelfSignedCert: Boolean,
        showInBookshelf: Boolean
    ) -> Unit,
    onRenameSource: (sourceId: String, newName: String) -> Unit,
    onTestConnection: (
        protocol: SourceProtocol,
        baseUrl: String,
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        username: String,
        secret: String,
        smbDialect: SmbDialectOption,
        trustSelfSignedCert: Boolean
    ) -> Unit,
    onClearTestResult: () -> Unit,
    onSyncSource: (String) -> Unit,
    onDeleteSource: (String) -> Unit,
    onOpenMangaId: (String) -> Unit,
    onOpenMangaWithPage: (String, Int?) -> Unit = { id, _ -> onOpenMangaId(id) },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showMountMenuSheet by remember { mutableStateOf(false) }
    var showNetworkFormProtocol by remember { mutableStateOf<SourceProtocol?>(null) }
    var editingNetworkSource by remember { mutableStateOf<LibrarySourceEntity?>(null) }
    var renamingLocalSource by remember { mutableStateOf<LibrarySourceEntity?>(null) }

    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val folderName = uri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "本地漫画目录" } ?: "本地漫画目录"
            onAddLocalSaf(folderName, uri, libraryState.appPreferences.autoGenerateCoversDefault)
        }
    }

    var revealedSourceId by remember { mutableStateOf<String?>(null) }
    val activeSource = browserState.activeSource

    BackHandler(enabled = activeSource != null) {
        browserViewModel.navigateUp()
    }

    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    Column(modifier = modifier.fillMaxSize()) {
        val topBarTitle = activeSource?.name ?: strings.navDirectoryBrowser

        UnifiedTopBar(
            title = topBarTitle,
            onBack = if (activeSource != null) {
                { browserViewModel.navigateUp() }
            } else null,
            backContentDescription = strings.back,
            backTestTag = "dir_back_button"
        ) {
            if (activeSource != null) {
                IconButton(onClick = { browserViewModel.exitToRoot() }) {
                    Icon(Icons.Default.Home, contentDescription = strings.home)
                }
                IconButton(onClick = { browserViewModel.refreshCurrent() }) {
                    Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                }
            }
            FilledTonalIconButton(
                onClick = { showMountMenuSheet = true },
                modifier = Modifier.testTag("open_mount_menu_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addMount)
            }
        }

        if (browserState.importingMessage != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = browserState.importingMessage,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (activeSource == null) {
            // Root Directory Overview grouped cleanly by directory type
            val visibleSources = libraryState.sources.filter { it.protocol != SourceProtocol.BUNDLED_DEMO }
            val localSources = visibleSources.filter { it.protocol == SourceProtocol.LOCAL_SAF }
            val lanSources = visibleSources.filter {
                it.protocol in setOf(SourceProtocol.SMB, SourceProtocol.WEBDAV, SourceProtocol.FTP, SourceProtocol.HTTP_INDEX)
            }
            val onlineCatalogSources = visibleSources.filter {
                it.protocol in setOf(SourceProtocol.OPDS, SourceProtocol.LANRARAGI)
            }

            val rootListState = rememberPersistedLazyListState(
                scrollKey = "browser_root",
                hasContent = visibleSources.isNotEmpty(),
                getSaved = browserViewModel::getScrollPosition,
                savePosition = browserViewModel::saveScrollPosition
            )
            LazyColumn(
                state = rootListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (localSources.isNotEmpty()) {
                    item { DirectoryGroupHeader(strings.dirGroupLocal, localSources.size) }
                    items(localSources, key = { it.id }) { src ->
                        MountedDirectoryRow(
                            source = src,
                            isSyncing = libraryState.isSyncingSourceId == src.id,
                            isDrawerRevealed = revealedSourceId == src.id,
                            onRevealChanged = { open ->
                                revealedSourceId = if (open) src.id else if (revealedSourceId == src.id) null else revealedSourceId
                            },
                            onOpen = {
                                revealedSourceId = null
                                browserViewModel.openSourceRoot(src)
                            },
                            onEdit = {
                                revealedSourceId = null
                                renamingLocalSource = src
                            },
                            onSync = {
                                revealedSourceId = null
                                onSyncSource(src.id)
                            },
                            onDelete = {
                                revealedSourceId = null
                                onDeleteSource(src.id)
                            }
                        )
                    }
                }

                if (lanSources.isNotEmpty()) {
                    item { DirectoryGroupHeader(strings.dirGroupLan, lanSources.size) }
                    items(lanSources, key = { it.id }) { src ->
                        MountedDirectoryRow(
                            source = src,
                            isSyncing = libraryState.isSyncingSourceId == src.id,
                            isDrawerRevealed = revealedSourceId == src.id,
                            onRevealChanged = { open ->
                                revealedSourceId = if (open) src.id else if (revealedSourceId == src.id) null else revealedSourceId
                            },
                            onOpen = {
                                revealedSourceId = null
                                browserViewModel.openSourceRoot(src)
                            },
                            onEdit = {
                                revealedSourceId = null
                                onClearTestResult()
                                editingNetworkSource = src
                            },
                            onSync = {
                                revealedSourceId = null
                                onSyncSource(src.id)
                            },
                            onDelete = {
                                revealedSourceId = null
                                onDeleteSource(src.id)
                            }
                        )
                    }
                }

                if (onlineCatalogSources.isNotEmpty()) {
                    item { DirectoryGroupHeader(strings.dirGroupOnline, onlineCatalogSources.size) }
                    items(onlineCatalogSources, key = { it.id }) { src ->
                        MountedDirectoryRow(
                            source = src,
                            isSyncing = libraryState.isSyncingSourceId == src.id,
                            isDrawerRevealed = revealedSourceId == src.id,
                            onRevealChanged = { open ->
                                revealedSourceId = if (open) src.id else if (revealedSourceId == src.id) null else revealedSourceId
                            },
                            onOpen = {
                                revealedSourceId = null
                                browserViewModel.openSourceRoot(src)
                            },
                            onEdit = {
                                revealedSourceId = null
                                onClearTestResult()
                                editingNetworkSource = src
                            },
                            onSync = {
                                revealedSourceId = null
                                onSyncSource(src.id)
                            },
                            onDelete = {
                                revealedSourceId = null
                                onDeleteSource(src.id)
                            }
                        )
                    }
                }

                if (visibleSources.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(strings.dirEmptyTitle, style = MaterialTheme.typography.titleMedium)
                                if (!conciseMode) {
                                    Text(
                                        if (strings.language == com.example.data.model.AppLanguage.EN) {
                                            "Tap \"+\" in the top-right corner to add a local folder or mount SMBv3, WebDAV, OPDS, or LANraragi."
                                        } else {
                                            "点击右上角「+」添加本地文件夹，或挂载 SMBv3 NAS、WebDAV、OPDS 与 LANraragi 漫库。浏览目录时将自动按需缓存封面，并支持编辑已挂载目录的配置。"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(onClick = { showMountMenuSheet = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.addMount)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Inside Selected Directory Browser
            when {
                browserState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                browserState.error != null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("目录读取失败", style = MaterialTheme.typography.titleMedium)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    browserState.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { browserViewModel.exitToRoot() }) { Text("返回根目录") }
                                if (activeSource.protocol != SourceProtocol.LOCAL_SAF) {
                                    OutlinedButton(onClick = {
                                        onClearTestResult()
                                        editingNetworkSource = activeSource
                                    }) {
                                        Text("编辑配置")
                                    }
                                }
                                Button(onClick = { browserViewModel.refreshCurrent() }) { Text("重试") }
                            }
                        }
                    }
                }
                activeSource.protocol == SourceProtocol.OPDS -> {
                    val feed = browserState.opdsFeed
                    val prefs by browserViewModel.appPreferences.collectAsStateWithLifecycle()
                    val viewMode = prefs.opdsBrowserViewMode
                    val opdsKey = "opds|${activeSource.id}|${browserState.pathStack.lastOrNull().orEmpty()}"
                    var opdsSearchText by remember(opdsKey) { mutableStateOf("") }
                    var selectedDetailBook by remember { mutableStateOf<OpdsEntry?>(null) }
                    var showViewModeMenu by remember { mutableStateOf(false) }
                    var showLocalSortMenu by remember { mutableStateOf(false) }

                    val isKomgaRoot = feed?.isOpds2 == true && feed.isKomgaRootCatalog
                    val navSectionEntries = remember(feed, browserState.opdsBooksOnly) {
                        if (feed == null || browserState.opdsBooksOnly) emptyList()
                        else if (feed.isOpds2) feed.navigationItems
                        else feed.subsections
                    }
                    val navHasCovers = remember(navSectionEntries, feed, isKomgaRoot) {
                        feed?.isOpds2 == true && !isKomgaRoot &&
                            navSectionEntries.any { !it.thumbnailUrl.isNullOrBlank() || !it.coverUrl.isNullOrBlank() }
                    }
                    val displayNavEntries = remember(navSectionEntries, navHasCovers, browserState.opdsLocalSort) {
                        if (navHasCovers) {
                            sortOpdsPublicationsLocally(navSectionEntries, browserState.opdsLocalSort)
                        } else {
                            navSectionEntries
                        }
                    }
                    val sortedDirectBooks = remember(feed, browserState.opdsLocalSort) {
                        sortOpdsPublicationsLocally(feed?.publications.orEmpty(), browserState.opdsLocalSort)
                    }
                    val activateOpdsEntry: (OpdsEntry) -> Unit = { item ->
                        if (!item.isAcquisitionBook && !item.subsectionUrl.isNullOrBlank()) {
                            browserViewModel.openSubDirectory(item.subsectionUrl)
                        } else {
                            browserViewModel.openOpdsEntry(item, onOpenMangaId)
                        }
                    }
                    val hasAnyFeedContent = feed != null && (
                        displayNavEntries.isNotEmpty() ||
                            feed.groups.isNotEmpty() ||
                            sortedDirectBooks.isNotEmpty()
                        )
                    val opdsListState = key(opdsKey) {
                        rememberPersistedLazyListState(
                            scrollKey = opdsKey,
                            hasContent = !browserState.isLoading && hasAnyFeedContent,
                            getSaved = browserViewModel::getScrollPosition,
                            savePosition = browserViewModel::saveScrollPosition
                        )
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Librera-style compact OPDS toolbar (Quick Nav / Books-Only / View Mode / Local Sort)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isKomgaRoot && (browserState.pathStack.size > 1 || feed?.startUrl != null)) {
                                item(key = "opds_bar_home") {
                                    FilterChip(
                                        selected = false,
                                        onClick = { browserViewModel.navigateOpdsHome() },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Home,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("首页") },
                                        modifier = Modifier.testTag("opds_home_chip")
                                    )
                                }
                            }
                            if (!isKomgaRoot && (browserState.pathStack.size > 1 || feed?.upUrl != null)) {
                                item(key = "opds_bar_up") {
                                    FilterChip(
                                        selected = false,
                                        onClick = { browserViewModel.navigateOpdsUp() },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("上一级") },
                                        modifier = Modifier.testTag("opds_up_chip")
                                    )
                                }
                            }
                            item(key = "opds_bar_books_only") {
                                FilterChip(
                                    selected = browserState.opdsBooksOnly,
                                    onClick = { browserViewModel.toggleOpdsBooksOnly() },
                                    label = { Text("仅看书籍") },
                                    modifier = Modifier.testTag("opds_books_only_chip")
                                )
                            }
                            item(key = "opds_bar_view_mode") {
                                Box {
                                    FilterChip(
                                        selected = false,
                                        onClick = { showViewModeMenu = true },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = when (viewMode) {
                                                    OpdsBrowserViewMode.DETAILED_LIST -> Icons.Default.ViewAgenda
                                                    OpdsBrowserViewMode.COMPACT_LIST -> Icons.Default.ViewList
                                                    OpdsBrowserViewMode.COVER_GRID -> Icons.Default.GridView
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(viewMode.label) },
                                        modifier = Modifier.testTag("opds_view_mode_chip")
                                    )
                                    DropdownMenu(
                                        expanded = showViewModeMenu,
                                        onDismissRequest = { showViewModeMenu = false }
                                    ) {
                                        OpdsBrowserViewMode.entries.forEach { mode ->
                                            DropdownMenuItem(
                                                text = { Text(mode.label) },
                                                onClick = {
                                                    showViewModeMenu = false
                                                    browserViewModel.setOpdsBrowserViewMode(mode)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            item(key = "opds_bar_sort") {
                                Box {
                                    FilterChip(
                                        selected = browserState.opdsLocalSort != OpdsBrowserLocalSort.DEFAULT,
                                        onClick = { showLocalSortMenu = true },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.SwapVert,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(browserState.opdsLocalSort.label) },
                                        modifier = Modifier.testTag("opds_local_sort_chip")
                                    )
                                    DropdownMenu(
                                        expanded = showLocalSortMenu,
                                        onDismissRequest = { showLocalSortMenu = false }
                                    ) {
                                        OpdsBrowserLocalSort.entries.forEach { sortOpt ->
                                            DropdownMenuItem(
                                                text = { Text(sortOpt.label) },
                                                onClick = {
                                                    showLocalSortMenu = false
                                                    browserViewModel.setOpdsLocalSort(sortOpt)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            val gridCols = when {
                                maxWidth >= 720.dp -> 4
                                maxWidth >= 480.dp -> 3
                                else -> 2
                            }
                            LazyColumn(
                                state = opdsListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 1) Search box (when searchUrlTemplate is present)
                                if (feed != null && !feed.searchUrlTemplate.isNullOrBlank()) {
                                    item(key = "opds_search_bar") {
                                        OutlinedTextField(
                                            value = opdsSearchText,
                                            onValueChange = { opdsSearchText = it },
                                            placeholder = { Text("搜索 OPDS 目录...") },
                                            singleLine = true,
                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    if (opdsSearchText.isNotBlank()) {
                                                        browserViewModel.searchOpds(opdsSearchText)
                                                    }
                                                }
                                            ),
                                            trailingIcon = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (opdsSearchText.isNotEmpty()) {
                                                        IconButton(onClick = { opdsSearchText = "" }) {
                                                            Icon(Icons.Default.Close, contentDescription = "清空搜索")
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { browserViewModel.searchOpds(opdsSearchText) },
                                                        enabled = opdsSearchText.isNotBlank(),
                                                        modifier = Modifier.testTag("opds_search_submit")
                                                    ) {
                                                        Icon(Icons.Default.ChevronRight, contentDescription = "执行搜索")
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("opds_search_input")
                                        )
                                    }
                                }

                                // 2) Facets filter strips
                                if (feed != null && feed.facets.isNotEmpty()) {
                                    itemsIndexed(
                                        items = feed.facets,
                                        key = { gIdx, g -> "facet_group_${gIdx}_${g.title}" }
                                    ) { gIdx, facetGroup ->
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (facetGroup.title.isNotBlank()) {
                                                Text(
                                                    text = facetGroup.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                itemsIndexed(
                                                    items = facetGroup.links,
                                                    key = { lIdx, link -> "facet_${gIdx}_${lIdx}_${link.href}" }
                                                ) { lIdx, link ->
                                                    val label = if (link.count != null) "${link.title} (${link.count})" else link.title
                                                    FilterChip(
                                                        selected = link.isActive,
                                                        onClick = { browserViewModel.openSubDirectory(link.href) },
                                                        label = { Text(label) },
                                                        modifier = Modifier.testTag("opds_facet_${gIdx}_${lIdx}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 3) 「分类 / 书库菜单」区: navigation items + children (strictly separated from publications)
                                if (displayNavEntries.isNotEmpty()) {
                                    item(key = "opds_section_navigation") {
                                        Text(
                                            text = when {
                                                isKomgaRoot -> "书库导航"
                                                navHasCovers -> "目录与系列 (${displayNavEntries.size})"
                                                else -> "分类导航 (${displayNavEntries.size})"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .testTag("opds_section_navigation")
                                        )
                                    }
                                    if (isKomgaRoot) {
                                        itemsIndexed(
                                            items = displayNavEntries,
                                            key = { idx, entry ->
                                                "opds_komga_menu_${idx}_${entry.id}_${entry.subsectionUrl.orEmpty()}"
                                            }
                                        ) { idx, entry ->
                                            OpdsKomgaMenuRow(
                                                entry = entry,
                                                tag = "opds_komga_menu_${entry.navRole.ifBlank { idx.toString() }}",
                                                onClick = { activateOpdsEntry(entry) }
                                            )
                                        }
                                    } else if (navHasCovers) {
                                        if (viewMode == OpdsBrowserViewMode.COVER_GRID) {
                                            val rows = displayNavEntries.chunked(gridCols)
                                            itemsIndexed(
                                                items = rows,
                                                key = { rIdx, _ -> "opds_nav_gridrow_$rIdx" }
                                            ) { rIdx, rowItems ->
                                                OpdsBookGridRow(
                                                    books = rowItems,
                                                    columns = gridCols,
                                                    cachedCovers = browserState.itemCovers,
                                                    baseIndex = rIdx * gridCols,
                                                    tagPrefix = "opds_nav",
                                                    onOpenBook = activateOpdsEntry,
                                                    onInspectBook = { item ->
                                                        if (item.isAcquisitionBook) {
                                                            selectedDetailBook = item
                                                        } else {
                                                            activateOpdsEntry(item)
                                                        }
                                                    }
                                                )
                                            }
                                        } else {
                                            itemsIndexed(
                                                items = displayNavEntries,
                                                key = { idx, entry ->
                                                    "opds_nav_card_${idx}_${entry.id}_${entry.subsectionUrl.orEmpty()}"
                                                }
                                            ) { idx, entry ->
                                                OpdsBookListCard(
                                                    entry = entry,
                                                    compact = viewMode == OpdsBrowserViewMode.COMPACT_LIST,
                                                    cachedCovers = browserState.itemCovers,
                                                    cardTag = "opds_nav_$idx",
                                                    onOpenBook = { activateOpdsEntry(entry) },
                                                    onInspectBook = {
                                                        if (entry.isAcquisitionBook) {
                                                            selectedDetailBook = entry
                                                        } else {
                                                            activateOpdsEntry(entry)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = displayNavEntries,
                                            key = { idx, entry ->
                                                "opds_nav_${idx}_${entry.id}_${entry.subsectionUrl.orEmpty()}"
                                            }
                                        ) { idx, entry ->
                                            OpdsNavigationCard(
                                                entry = entry,
                                                cachedCovers = browserState.itemCovers,
                                                tagPrefix = "opds_nav_$idx",
                                                onNavigateSubSection = { url -> browserViewModel.openSubDirectory(url) },
                                                onOpenBook = activateOpdsEntry
                                            )
                                        }
                                    }
                                }

                                // 4) 「分组」区: strictly partitioned per OpdsSectionGroup
                                if (feed != null && feed.groups.isNotEmpty()) {
                                    feed.groups.forEachIndexed { gIdx, group ->
                                        val groupNavs = if (browserState.opdsBooksOnly) emptyList() else group.navigationItems
                                        val groupPubs = sortOpdsPublicationsLocally(group.publications, browserState.opdsLocalSort)
                                        val isLoadingGroupNext = browserState.loadingMoreOpdsGroupId == group.id

                                        item(key = "opds_group_header_${gIdx}_${group.id}") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = if (gIdx > 0 || navSectionEntries.isNotEmpty()) 8.dp else 2.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (gIdx > 0 || navSectionEntries.isNotEmpty()) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("opds_group_$gIdx"),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        modifier = Modifier.weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            text = group.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        val badgeCount = group.itemCount ?: (group.publications.size + group.navigationItems.size)
                                                        if (badgeCount > 0) {
                                                            Surface(
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = MaterialTheme.colorScheme.secondaryContainer
                                                            ) {
                                                                Text(
                                                                    text = "$badgeCount 项",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        if (!group.nextPageUrl.isNullOrBlank()) {
                                                            TextButton(
                                                                onClick = { browserViewModel.loadMoreOpdsGroup(group.id) },
                                                                enabled = !isLoadingGroupNext,
                                                                modifier = Modifier.testTag("opds_group_next_$gIdx")
                                                            ) {
                                                                if (isLoadingGroupNext) {
                                                                    CircularProgressIndicator(
                                                                        modifier = Modifier.size(14.dp),
                                                                        strokeWidth = 2.dp
                                                                    )
                                                                } else {
                                                                    Text("加载更多")
                                                                }
                                                            }
                                                        }
                                                        if (!group.moreUrl.isNullOrBlank()) {
                                                            TextButton(
                                                                onClick = { browserViewModel.openSubDirectory(group.moreUrl) },
                                                                modifier = Modifier.testTag("opds_group_more_$gIdx")
                                                            ) {
                                                                Text("查看全部")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (groupNavs.isNotEmpty()) {
                                            itemsIndexed(
                                                items = groupNavs,
                                                key = { nIdx, nav ->
                                                    "opds_g_${gIdx}_nav_${nIdx}_${nav.id}_${nav.subsectionUrl.orEmpty()}"
                                                }
                                            ) { nIdx, nav ->
                                                OpdsNavigationCard(
                                                    entry = nav,
                                                    cachedCovers = browserState.itemCovers,
                                                    tagPrefix = "opds_group_${gIdx}_nav_$nIdx",
                                                    onNavigateSubSection = { url -> browserViewModel.openSubDirectory(url) },
                                                    onOpenBook = activateOpdsEntry
                                                )
                                            }
                                        }

                                        if (groupPubs.isNotEmpty()) {
                                            if (viewMode == OpdsBrowserViewMode.COVER_GRID) {
                                                val rows = groupPubs.chunked(gridCols)
                                                itemsIndexed(
                                                    items = rows,
                                                    key = { rIdx, _ -> "opds_g_${gIdx}_gridrow_$rIdx" }
                                                ) { rIdx, rowBooks ->
                                                    OpdsBookGridRow(
                                                        books = rowBooks,
                                                        columns = gridCols,
                                                        cachedCovers = browserState.itemCovers,
                                                        baseIndex = rIdx * gridCols,
                                                        tagPrefix = "opds_group_${gIdx}_pub",
                                                        onOpenBook = activateOpdsEntry,
                                                        onInspectBook = { b ->
                                                            if (b.isAcquisitionBook) {
                                                                selectedDetailBook = b
                                                            } else {
                                                                activateOpdsEntry(b)
                                                            }
                                                        }
                                                    )
                                                }
                                            } else {
                                                itemsIndexed(
                                                    items = groupPubs,
                                                    key = { pIdx, pub ->
                                                        "opds_g_${gIdx}_pub_${pIdx}_${pub.id}_${pub.acquisitionUrl ?: pub.publicationManifestUrl ?: pub.subsectionUrl.orEmpty()}"
                                                    }
                                                ) { pIdx, pub ->
                                                    OpdsBookListCard(
                                                        entry = pub,
                                                        compact = viewMode == OpdsBrowserViewMode.COMPACT_LIST,
                                                        cachedCovers = browserState.itemCovers,
                                                        cardTag = "opds_group_${gIdx}_pub_$pIdx",
                                                        onOpenBook = { activateOpdsEntry(pub) },
                                                        onInspectBook = {
                                                            if (pub.isAcquisitionBook) {
                                                                selectedDetailBook = pub
                                                            } else {
                                                                activateOpdsEntry(pub)
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        } else if (isKomgaRoot && groupNavs.isEmpty()) {
                                            item(key = "opds_g_${gIdx}_empty_hint") {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    onClick = {
                                                        group.moreUrl?.let { browserViewModel.openSubDirectory(it) }
                                                    },
                                                    enabled = !group.moreUrl.isNullOrBlank(),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = when (group.title) {
                                                            "继续阅读" -> "暂无正在阅读的漫画"
                                                            "待读队列" -> "暂无待读队列条目"
                                                            else -> "当前分组暂无条目"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 5) 「书籍」区: current layer direct publications
                                if (sortedDirectBooks.isNotEmpty()) {
                                    item(key = "opds_section_publications") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    top = if (displayNavEntries.isNotEmpty() || (feed?.groups?.isNotEmpty() == true)) 8.dp else 2.dp
                                                ),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (displayNavEntries.isNotEmpty() || (feed?.groups?.isNotEmpty() == true)) {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                            }
                                            Text(
                                                text = "书籍 (${sortedDirectBooks.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.testTag("opds_section_publications")
                                            )
                                        }
                                    }
                                    if (viewMode == OpdsBrowserViewMode.COVER_GRID) {
                                        val rows = sortedDirectBooks.chunked(gridCols)
                                        itemsIndexed(
                                            items = rows,
                                            key = { rIdx, _ -> "opds_direct_gridrow_$rIdx" }
                                        ) { rIdx, rowBooks ->
                                            OpdsBookGridRow(
                                                books = rowBooks,
                                                columns = gridCols,
                                                cachedCovers = browserState.itemCovers,
                                                baseIndex = rIdx * gridCols,
                                                tagPrefix = "opds_pub",
                                                onOpenBook = activateOpdsEntry,
                                                onInspectBook = { b ->
                                                    if (b.isAcquisitionBook) {
                                                        selectedDetailBook = b
                                                    } else {
                                                        activateOpdsEntry(b)
                                                    }
                                                }
                                            )
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = sortedDirectBooks,
                                            key = { idx, pub ->
                                                "opds_pub_${idx}_${pub.id}_${pub.acquisitionUrl ?: pub.publicationManifestUrl ?: pub.subsectionUrl.orEmpty()}"
                                            }
                                        ) { idx, pub ->
                                            OpdsBookListCard(
                                                entry = pub,
                                                compact = viewMode == OpdsBrowserViewMode.COMPACT_LIST,
                                                cachedCovers = browserState.itemCovers,
                                                cardTag = "opds_pub_$idx",
                                                onOpenBook = { activateOpdsEntry(pub) },
                                                onInspectBook = {
                                                    if (pub.isAcquisitionBook) {
                                                        selectedDetailBook = pub
                                                    } else {
                                                        activateOpdsEntry(pub)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                // 6) Bottom pagination: 「上一页」 + 「加载更多」 + OPDS v2 「下一页」
                                if (feed != null && !isKomgaRoot && (!feed.nextPageUrl.isNullOrBlank() || !feed.prevPageUrl.isNullOrBlank())) {
                                    item(key = "opds_pagination_footer") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (!feed.prevPageUrl.isNullOrBlank()) {
                                                OutlinedButton(
                                                    onClick = { browserViewModel.openSubDirectory(feed.prevPageUrl) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("opds_prev_page_button")
                                                ) {
                                                    Text("上一页")
                                                }
                                            }
                                            if (!feed.nextPageUrl.isNullOrBlank()) {
                                                Button(
                                                    onClick = { browserViewModel.loadMoreOpdsFeed() },
                                                    enabled = !browserState.isLoadingMoreOpds,
                                                    modifier = Modifier
                                                        .weight(1.3f)
                                                        .testTag("opds_load_more_button")
                                                ) {
                                                    if (browserState.isLoadingMoreOpds) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp,
                                                            color = MaterialTheme.colorScheme.onPrimary
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text("正在加载...")
                                                    } else {
                                                        Text("加载更多")
                                                    }
                                                }
                                                if (feed.isOpds2) {
                                                    OutlinedButton(
                                                        onClick = { browserViewModel.openSubDirectory(feed.nextPageUrl) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("opds_next_page_button")
                                                    ) {
                                                        Text("下一页")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Empty state
                                if (!hasAnyFeedContent) {
                                    item(key = "opds_empty_state") {
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text("当前 OPDS 目录暂无内容", style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    if (browserState.opdsBooksOnly) {
                                                        "当前开启了「仅看书籍」，未发现直接书籍条目；可关闭筛选以查看分类导航。"
                                                    } else {
                                                        "如果这是分页或筛选结果，可以返回上一级或重新刷新当前 OPDS 节点。"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (browserState.opdsBooksOnly) {
                                                        Button(onClick = { browserViewModel.toggleOpdsBooksOnly() }) {
                                                            Text("显示全部分类")
                                                        }
                                                    }
                                                    OutlinedButton(onClick = { browserViewModel.refreshCurrent() }) {
                                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("刷新当前目录")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    selectedDetailBook?.let { detailBook ->
                        OpdsBookDetailDialog(
                            entry = detailBook,
                            cachedCovers = browserState.itemCovers,
                            onDismiss = { selectedDetailBook = null },
                            onReadWithMode = { mode, fromBeginning ->
                                selectedDetailBook = null
                                browserViewModel.openOpdsEntryWithMode(
                                    entry = detailBook,
                                    loadMode = mode,
                                    fromBeginning = fromBeginning,
                                    onOpenMangaId = onOpenMangaId
                                )
                            }
                        )
                    }
                }
                activeSource.protocol == SourceProtocol.LANRARAGI -> {
                    val prefs by browserViewModel.appPreferences.collectAsStateWithLifecycle()
                    val lrrKey = "lrr|${activeSource.id}"
                    val lrrListState = key(lrrKey) {
                        rememberPersistedLazyListState(
                            scrollKey = lrrKey,
                            hasContent = !browserState.isLoading && browserState.lanraragiArchives.isNotEmpty(),
                            getSaved = browserViewModel::getScrollPosition,
                            savePosition = browserViewModel::saveScrollPosition
                        )
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(LanraragiSortOrder.entries) { order ->
                                FilterChip(
                                    selected = prefs.lanraragiSortOrder == order,
                                    onClick = { browserViewModel.setLanraragiSortOrder(order) },
                                    label = { Text(order.label) },
                                    modifier = Modifier.testTag("browser_lanraragi_sort_${order.name.lowercase()}")
                                )
                            }
                        }
                        LazyColumn(
                            state = lrrListState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(browserState.lanraragiArchives, key = { it.arcId }) { arc ->
                                val cachedCover = browserState.itemCovers[arc.arcId]
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { browserViewModel.openLanraragiArchive(arc, onOpenMangaId) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (cachedCover != null && File(cachedCover).exists()) {
                                            AsyncImage(
                                                model = File(cachedCover),
                                                contentDescription = arc.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(42.dp, 56.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(arc.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            val sub = buildString {
                                                if (arc.artist.isNotBlank()) append(arc.artist)
                                                if (arc.pageCount > 0) {
                                                    if (isNotEmpty()) append(" · ")
                                                    append("${arc.pageCount} 页")
                                                }
                                                if (arc.sizeBytes > 0L) {
                                                    if (isNotEmpty()) append(" · ")
                                                    append(CacheManager.formatBytes(arc.sizeBytes))
                                                }
                                                if (arc.tags.isNotBlank()) {
                                                    if (isNotEmpty()) append(" · ")
                                                    append(arc.tags)
                                                }
                                            }.ifBlank { "点击打开阅读" }
                                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    // File & Folder Explorer (SAF, SMB, WebDAV, FTP, HTTP)
                    val hasImagesHere = remember(browserState.directoryItems) {
                        browserState.directoryItems.any { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                    }
                    val dirKey = "dir|${activeSource.id}|${browserState.pathStack.lastOrNull().orEmpty()}"
                    val dirListState = key(dirKey) {
                        rememberPersistedLazyListState(
                            scrollKey = dirKey,
                            hasContent = !browserState.isLoading && browserState.directoryItems.isNotEmpty(),
                            getSaved = browserViewModel::getScrollPosition,
                            savePosition = browserViewModel::saveScrollPosition
                        )
                    }
                    LazyColumn(
                        state = dirListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasImagesHere) {
                            item {
                                val curPath = browserState.pathStack.lastOrNull().orEmpty()
                                Button(
                                    onClick = {
                                        browserViewModel.openDirectoryItem(
                                            com.example.data.remote.RemoteDirectoryItem(
                                                name = activeSource.name,
                                                fullPathOrUrl = curPath,
                                                isDirectory = true
                                            ),
                                            onOpenMangaId
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("将当前文件夹作为漫画直接阅读")
                                }
                            }
                        }

                        if (browserState.directoryItems.isEmpty()) {
                            item {
                                Text(
                                    "当前目录为空",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        } else {
                            items(browserState.directoryItems, key = { it.fullPathOrUrl }) { item ->
                                val isArchive = !item.isDirectory && NaturalSort.isArchiveFile(item.name)
                                val isImage = !item.isDirectory && NaturalSort.isImageFile(item.name)
                                val cachedCover = browserState.itemCovers[item.fullPathOrUrl]

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (item.isDirectory) {
                                                browserViewModel.openSubDirectory(item.fullPathOrUrl)
                                            } else if (isArchive) {
                                                browserViewModel.openDirectoryItem(item, onOpenMangaId)
                                            } else if (isImage) {
                                                val curPath = browserState.pathStack.lastOrNull() ?: activeSource.baseUrl
                                                val sortedImages = browserState.directoryItems
                                                    .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                                                    .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
                                                val tappedIndex = sortedImages
                                                    .indexOfFirst { it.fullPathOrUrl == item.fullPathOrUrl }
                                                    .takeIf { it >= 0 }
                                                browserViewModel.openDirectoryItem(
                                                    com.example.data.remote.RemoteDirectoryItem(
                                                        name = item.name.substringBeforeLast('.'),
                                                        fullPathOrUrl = curPath,
                                                        isDirectory = true
                                                    )
                                                ) { mangaId ->
                                                    onOpenMangaWithPage(mangaId, tappedIndex)
                                                }
                                            }
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (cachedCover != null && File(cachedCover).exists()) {
                                            AsyncImage(
                                                model = File(cachedCover),
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(42.dp, 56.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        } else {
                                            Icon(
                                                imageVector = when {
                                                    item.isDirectory -> Icons.Default.Folder
                                                    isArchive -> Icons.AutoMirrored.Filled.MenuBook
                                                    isImage -> Icons.Default.Image
                                                    else -> Icons.Default.InsertDriveFile
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    item.isDirectory -> MaterialTheme.colorScheme.secondary
                                                    isArchive -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            val meta = when {
                                                item.isDirectory -> "文件夹"
                                                isArchive -> {
                                                    val fmtLabel = detectArchiveFormat(item.name).label
                                                    if (item.sizeBytes > 0) "$fmtLabel · ${CacheManager.formatBytes(item.sizeBytes)}" else fmtLabel
                                                }
                                                isImage -> if (item.sizeBytes > 0) "图片 (${NaturalSort.fileExtension(item.name).uppercase()}) · ${CacheManager.formatBytes(item.sizeBytes)}" else "图像页面"
                                                item.sizeBytes > 0 -> CacheManager.formatBytes(item.sizeBytes)
                                                else -> "文件"
                                            }
                                            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (item.isDirectory) {
                                            OutlinedButton(
                                                onClick = { browserViewModel.openDirectoryItem(item, onOpenMangaId) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Text("整夹阅读", style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else if (isArchive) {
                                            Icon(Icons.Default.ChevronRight, contentDescription = null)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Secondary Mount Menu Sheet triggered by small '+' button
    if (showMountMenuSheet) {
        ModalBottomSheet(onDismissRequest = { showMountMenuSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("添加漫画目录 / 挂载网络书库", style = MaterialTheme.typography.titleLarge)
                Text(
                    "选择要添加的存储类型：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))

                MountMenuRow(
                    title = "本地存储目录 (SAF)",
                    subtitle = "支持 ZIP/CBZ、RAR/CBR、7Z/CB7、PDF 与 JPG/PNG/WebP/GIF 图片文件夹",
                    icon = Icons.Default.CreateNewFolder,
                    onClick = {
                        showMountMenuSheet = false
                        safPickerLauncher.launch(null)
                    }
                )
                MountMenuRow(
                    title = "SMB / CIFS 局域网共享",
                    subtitle = "支持最高 SMB 3.1.1 高速加密传输，适配群晖/威联通/Windows",
                    icon = Icons.Default.Lan,
                    onClick = {
                        showMountMenuSheet = false
                        onClearTestResult()
                        showNetworkFormProtocol = SourceProtocol.SMB
                    }
                )
                MountMenuRow(
                    title = "WebDAV 网盘挂载",
                    subtitle = "支持 AList、Nextcloud、坚果云与自建 WebDAV",
                    icon = Icons.Default.Cloud,
                    onClick = {
                        showMountMenuSheet = false
                        onClearTestResult()
                        showNetworkFormProtocol = SourceProtocol.WEBDAV
                    }
                )
                MountMenuRow(
                    title = "LANraragi 漫库服务器",
                    subtitle = "支持标签检索、缩略图、流式翻页与阅读进度同步",
                    icon = Icons.Default.Dns,
                    onClick = {
                        showMountMenuSheet = false
                        onClearTestResult()
                        showNetworkFormProtocol = SourceProtocol.LANRARAGI
                    }
                )
                MountMenuRow(
                    title = "OPDS 漫画目录订阅",
                    subtitle = "支持 Komga、Calibre、Kavita 等 OPDS 1.2 / 2.0 源",
                    icon = Icons.Default.RssFeed,
                    onClick = {
                        showMountMenuSheet = false
                        onClearTestResult()
                        showNetworkFormProtocol = SourceProtocol.OPDS
                    }
                )
                MountMenuRow(
                    title = "FTP / HTTP 目录索引",
                    subtitle = "支持被动模式 FTP 与 Nginx / Apache / Caddy 目录索引",
                    icon = Icons.Default.Http,
                    onClick = {
                        showMountMenuSheet = false
                        onClearTestResult()
                        showNetworkFormProtocol = SourceProtocol.FTP
                    }
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    val activeDialogProtocol = editingNetworkSource?.protocol ?: showNetworkFormProtocol
    if (activeDialogProtocol != null) {
        AddOrEditNetworkMountDialog(
            editingSource = editingNetworkSource,
            initialProtocol = activeDialogProtocol,
            defaultLoadMode = libraryState.appPreferences.defaultNetworkLoadMode,
            defaultAutoCovers = libraryState.appPreferences.autoGenerateCoversDefault,
            isTesting = libraryState.isTestingConnection,
            testResult = libraryState.testResultMessage,
            onTest = onTestConnection,
            onDismiss = {
                showNetworkFormProtocol = null
                editingNetworkSource = null
            },
            onConfirm = { name, proto, baseUrl, host, port, share, path, user, secret, dialect, loadMode, genCovers, trustCert, inBookshelf ->
                onSaveNetworkSource(
                    editingNetworkSource?.id,
                    name, proto, baseUrl, host, port, share, path, user, secret, dialect, loadMode, genCovers, trustCert, inBookshelf
                )
                showNetworkFormProtocol = null
                editingNetworkSource = null
            }
        )
    }

    renamingLocalSource?.let { localSrc ->
        var editedName by remember(localSrc.id) { mutableStateOf(localSrc.name) }
        AlertDialog(
            onDismissRequest = { renamingLocalSource = null },
            title = { Text("编辑本地目录名称") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("显示名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameSource(localSrc.id, editedName)
                    renamingLocalSource = null
                }) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingLocalSource = null }) { Text("取消") }
            }
        )
    }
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
private fun DirectoryGroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun MountedDirectoryRow(
    source: LibrarySourceEntity,
    isSyncing: Boolean,
    isDrawerRevealed: Boolean,
    onRevealChanged: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onSync: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val buttonCount = if (onDelete != null) 3 else 2
    val actionButtonWidth = 58.dp
    val drawerWidth = actionButtonWidth * buttonCount
    val maxRevealPx = with(density) { drawerWidth.toPx() }
    val offsetX = remember { Animatable(0f) }

    LaunchedEffect(isDrawerRevealed, maxRevealPx) {
        val target = if (isDrawerRevealed) -maxRevealPx else 0f
        if (offsetX.value != target) {
            offsetX.animateTo(target, spring())
        }
    }

    val dragState = rememberDraggableState { delta ->
        scope.launch {
            val next = (offsetX.value + delta).coerceIn(-maxRevealPx, 0f)
            offsetX.snapTo(next)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        // Hidden Left-Swipe Action Drawer
        Row(
            modifier = Modifier
                .matchParentSize(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(actionButtonWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onEdit)
                    .testTag("edit_source_${source.id}"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "编辑目录配置",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "编辑",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(actionButtonWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(enabled = !isSyncing, onClick = onSync)
                    .testTag("sync_source_${source.id}"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "刷新同步",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "刷新",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (onDelete != null) {
                Box(
                    modifier = Modifier
                        .width(actionButtonWidth)
                        .fillMaxHeight()
                        .background(Color(0xFFD32F2F))
                        .clickable(onClick = onDelete)
                        .testTag("delete_source_${source.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "移除目录",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "删除",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Foreground Directory Row Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val shouldReveal = offsetX.value < -maxRevealPx * 0.42f || velocity < -600f
                        onRevealChanged(shouldReveal)
                        val target = if (shouldReveal) -maxRevealPx else 0f
                        scope.launch {
                            offsetX.animateTo(target, spring())
                        }
                    }
                )
                .clickable {
                    if (isDrawerRevealed || offsetX.value < -10f) {
                        onRevealChanged(false)
                        scope.launch { offsetX.animateTo(0f, spring()) }
                    } else {
                        onOpen()
                    }
                }
                .testTag("dir_source_${source.id}"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UnifiedRoundedSquareIcon(
                    icon = when (source.protocol) {
                        SourceProtocol.LOCAL_SAF -> Icons.Default.Folder
                        SourceProtocol.SMB -> Icons.Default.Lan
                        SourceProtocol.OPDS -> Icons.Default.RssFeed
                        SourceProtocol.LANRARAGI -> Icons.Default.Dns
                        SourceProtocol.WEBDAV -> Icons.Default.Cloud
                        else -> Icons.Default.Storage
                    }
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = source.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = source.protocol.shortBadge,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (source.protocol == SourceProtocol.LOCAL_SAF || source.showInBookshelf) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "书架",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    val endpoint = when (source.protocol) {
                        SourceProtocol.SMB -> "smb://${source.host}:${source.port}/${source.shareName}${source.remotePath}"
                        SourceProtocol.FTP -> "ftp://${source.host}:${source.port}${source.remotePath}"
                        SourceProtocol.LOCAL_SAF -> "本地存储目录"
                        SourceProtocol.BUNDLED_DEMO -> "已移除"
                        else -> source.baseUrl
                    }
                    val timeStr = if (source.lastSyncedAt > 0L) {
                        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(source.lastSyncedAt))
                    } else "未验证"
                    Text(
                        text = "$endpoint · ${source.itemCount} 项 · $timeStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MountMenuRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UnifiedRoundedSquareIcon(icon = icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun AddOrEditNetworkMountDialog(
    editingSource: LibrarySourceEntity?,
    initialProtocol: SourceProtocol,
    defaultLoadMode: NetworkLoadMode,
    defaultAutoCovers: Boolean,
    isTesting: Boolean,
    testResult: String?,
    onTest: (
        SourceProtocol, String, String, Int, String, String, String, String, SmbDialectOption, Boolean
    ) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        String, SourceProtocol, String, String, Int, String, String, String, String,
        SmbDialectOption, NetworkLoadMode, Boolean, Boolean, Boolean
    ) -> Unit
) {
    val isEditing = editingSource != null
    var protocol by remember(editingSource?.id, initialProtocol) {
        mutableStateOf(editingSource?.protocol ?: initialProtocol)
    }
    var name by remember(editingSource?.id) { mutableStateOf(editingSource?.name ?: "") }
    var baseUrl by remember(editingSource?.id, initialProtocol) {
        mutableStateOf(
            editingSource?.baseUrl ?: when (initialProtocol) {
                SourceProtocol.LANRARAGI -> "http://192.168.1.10:3000"
                SourceProtocol.OPDS -> "http://192.168.1.10:25600/opds/v1.2/catalog"
                SourceProtocol.WEBDAV -> "http://192.168.1.10:5244/dav/manga"
                SourceProtocol.HTTP_INDEX -> "http://192.168.1.10:8080/manga/"
                else -> ""
            }
        )
    }
    var host by remember(editingSource?.id) {
        mutableStateOf(editingSource?.host?.ifBlank { "192.168.1.10" } ?: "192.168.1.10")
    }
    var portText by remember(editingSource?.id, initialProtocol) {
        mutableStateOf((editingSource?.port ?: initialProtocol.defaultPort).toString())
    }
    var shareName by remember(editingSource?.id) {
        mutableStateOf(editingSource?.shareName ?: "manga")
    }
    var remotePath by remember(editingSource?.id) {
        mutableStateOf(editingSource?.remotePath ?: "/")
    }
    var username by remember(editingSource?.id) {
        mutableStateOf(editingSource?.username ?: "")
    }
    var secret by remember(editingSource?.id) {
        mutableStateOf(editingSource?.secretCredential ?: "")
    }
    var smbDialect by remember(editingSource?.id) {
        mutableStateOf(editingSource?.smbDialect ?: SmbDialectOption.AUTO_SMB3_1_1)
    }
    var loadMode by remember(editingSource?.id) {
        mutableStateOf(editingSource?.networkLoadMode ?: defaultLoadMode)
    }
    var autoCovers by remember(editingSource?.id) {
        mutableStateOf(editingSource?.autoGenerateCovers ?: defaultAutoCovers)
    }
    var trustSelfSigned by remember(editingSource?.id) {
        mutableStateOf(editingSource?.trustSelfSignedCert ?: true)
    }
    var showInBookshelf by remember(editingSource?.id) {
        mutableStateOf(editingSource?.showInBookshelf ?: true)
    }

    val networkProtocols = listOf(
        SourceProtocol.SMB,
        SourceProtocol.WEBDAV,
        SourceProtocol.OPDS,
        SourceProtocol.LANRARAGI,
        SourceProtocol.FTP,
        SourceProtocol.HTTP_INDEX
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "编辑网络漫画目录" else "挂载网络漫画目录") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(networkProtocols) { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = {
                                protocol = proto
                                portText = proto.defaultPort.toString()
                                if (proto == SourceProtocol.LANRARAGI && baseUrl.isBlank()) {
                                    baseUrl = "http://192.168.1.10:3000"
                                } else if (proto == SourceProtocol.OPDS && baseUrl.isBlank()) {
                                    baseUrl = "http://192.168.1.10:25600/opds/v1.2/catalog"
                                } else if (proto == SourceProtocol.WEBDAV && baseUrl.isBlank()) {
                                    baseUrl = "http://192.168.1.10:5244/dav"
                                } else if (proto == SourceProtocol.HTTP_INDEX && baseUrl.isBlank()) {
                                    baseUrl = "http://192.168.1.10:8080/"
                                }
                            },
                            label = { Text(proto.shortBadge) }
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("目录显示名称 (如：家庭 NAS 漫库)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (protocol == SourceProtocol.SMB || protocol == SourceProtocol.FTP) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("主机 IP / smb://地址") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter { c -> c.isDigit() } },
                            label = { Text("端口") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (protocol == SourceProtocol.SMB) {
                        OutlinedTextField(
                            value = shareName,
                            onValueChange = { shareName = it },
                            label = { Text("SMB 共享名 (Share，如 manga)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = remotePath,
                        onValueChange = { remotePath = it },
                        label = { Text("子目录路径 (根目录填 /)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("${protocol.shortBadge} 完整地址 URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (protocol != SourceProtocol.LANRARAGI) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名 (匿名可留空)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = {
                        Text(if (protocol == SourceProtocol.LANRARAGI) "API Key (可选)" else "密码 (可选)")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (protocol == SourceProtocol.SMB) {
                    Text("SMB 协议版本策略", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SmbDialectOption.entries) { opt ->
                            FilterChip(
                                selected = smbDialect == opt,
                                onClick = { smbDialect = opt },
                                label = { Text(opt.label) }
                            )
                        }
                    }
                } else if (protocol != SourceProtocol.FTP) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("允许自签名 HTTPS 证书", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "建议对 NAS / 私有域名的 HTTPS WebDAV 或 OPDS 开启",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = trustSelfSigned, onCheckedChange = { trustSelfSigned = it })
                    }
                }

                Text("网络漫画加载模式", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NetworkLoadMode.entries.forEach { mode ->
                        FilterChip(
                            selected = loadMode == mode,
                            onClick = { loadMode = mode },
                            label = { Text("${mode.label} · ${mode.description}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("添加到书库", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "开启后获取目录文件结构并像本地目录一样显示到书架；关闭则仅在目录浏览中查看",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showInBookshelf,
                        onCheckedChange = { showInBookshelf = it },
                        modifier = Modifier.testTag("switch_network_show_in_bookshelf")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("浏览时自然缓存漫画封面", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "仅在访问目录或打开漫画时按需提取首页缓存到本地，不预先全盘遍历",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoCovers, onCheckedChange = { autoCovers = it })
                }

                if (testResult != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = testResult,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isTesting,
                    onClick = {
                        onTest(
                            protocol, baseUrl, host, portText.toIntOrNull() ?: protocol.defaultPort,
                            shareName, remotePath, username, secret, smbDialect, trustSelfSigned
                        )
                    }
                ) {
                    Text(if (isTesting) "探测中..." else "测试连接")
                }
                Button(
                    onClick = {
                        onConfirm(
                            name, protocol, baseUrl, host, portText.toIntOrNull() ?: protocol.defaultPort,
                            shareName, remotePath, username, secret, smbDialect, loadMode, autoCovers, trustSelfSigned, showInBookshelf
                        )
                    }
                ) {
                    Text(if (isEditing) "保存修改" else "挂载目录")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun sortOpdsPublicationsLocally(
    books: List<OpdsEntry>,
    sort: OpdsBrowserLocalSort
): List<OpdsEntry> {
    return when (sort) {
        OpdsBrowserLocalSort.DEFAULT -> books
        OpdsBrowserLocalSort.TITLE_ASC -> books.sortedWith { a, b -> NaturalSort.compare(a.title, b.title) }
        OpdsBrowserLocalSort.TITLE_DESC -> books.sortedWith { a, b -> NaturalSort.compare(b.title, a.title) }
        OpdsBrowserLocalSort.AUTHOR_ASC -> books.sortedWith(
            compareBy<OpdsEntry> { it.author.ifBlank { "\uFFFF" }.lowercase() }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) }
        )
    }
}

private fun resolveOpdsCoverModel(entry: OpdsEntry, cachedCovers: Map<String, String>): Any? {
    val key = entry.acquisitionUrl ?: entry.publicationManifestUrl ?: entry.subsectionUrl.orEmpty()
    val localPath = cachedCovers[key]?.takeIf { File(it).exists() }
    return localPath?.let { File(it) } ?: entry.thumbnailUrl ?: entry.coverUrl
}

@Composable
private fun OpdsKomgaMenuRow(
    entry: OpdsEntry,
    tag: String,
    onClick: () -> Unit
) {
    val icon = when (entry.navRole) {
        "all_series" -> Icons.Default.CollectionsBookmark
        "latest_series" -> Icons.Default.Update
        "latest_books" -> Icons.Default.AutoStories
        "all_libraries" -> Icons.Default.LibraryBooks
        "collections" -> Icons.Default.Folder
        "readlists" -> Icons.AutoMirrored.Filled.MenuBook
        else -> Icons.Default.Folder
    }
    Card(
        onClick = onClick,
        enabled = !entry.subsectionUrl.isNullOrBlank(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.itemCount != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "${entry.itemCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (entry.summary.isNotBlank()) {
                    Text(
                        text = entry.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OpdsNavigationCard(
    entry: OpdsEntry,
    cachedCovers: Map<String, String>,
    tagPrefix: String,
    onNavigateSubSection: (String) -> Unit,
    onOpenBook: (OpdsEntry) -> Unit
) {
    var expanded by remember(entry.id, entry.subsectionUrl) { mutableStateOf(true) }
    val coverModel = resolveOpdsCoverModel(entry, cachedCovers)

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tagPrefix)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!entry.subsectionUrl.isNullOrBlank()) {
                            onNavigateSubSection(entry.subsectionUrl)
                        } else if (entry.isAcquisitionBook) {
                            onOpenBook(entry)
                        } else if (entry.children.isNotEmpty()) {
                            expanded = !expanded
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (coverModel != null) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp, 52.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (entry.itemCount != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "${entry.itemCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (entry.summary.isNotBlank()) {
                        Text(
                            text = entry.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (entry.children.isNotEmpty()) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${tagPrefix}_toggle")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "收起子分类" else "展开子分类"
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (expanded && entry.children.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    entry.children.forEachIndexed { cIdx, child ->
                        OpdsNavigationChildRow(
                            child = child,
                            depth = 0,
                            tag = "${tagPrefix}_child_$cIdx",
                            onNavigateSubSection = onNavigateSubSection,
                            onOpenBook = onOpenBook
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpdsNavigationChildRow(
    child: OpdsEntry,
    depth: Int,
    tag: String,
    onNavigateSubSection: (String) -> Unit,
    onOpenBook: (OpdsEntry) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = {
                if (!child.subsectionUrl.isNullOrBlank()) {
                    onNavigateSubSection(child.subsectionUrl)
                } else if (child.isAcquisitionBook) {
                    onOpenBook(child)
                }
            },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (depth * 14).dp)
                .testTag(tag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = child.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (child.itemCount != null) {
                    Text(
                        text = "${child.itemCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (child.children.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            child.children.forEachIndexed { gIdx, grandChild ->
                OpdsNavigationChildRow(
                    child = grandChild,
                    depth = depth + 1,
                    tag = "${tag}_$gIdx",
                    onNavigateSubSection = onNavigateSubSection,
                    onOpenBook = onOpenBook
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OpdsBookListCard(
    entry: OpdsEntry,
    compact: Boolean,
    cachedCovers: Map<String, String>,
    cardTag: String,
    onOpenBook: () -> Unit,
    onInspectBook: () -> Unit
) {
    val coverModel = resolveOpdsCoverModel(entry, cachedCovers)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTag)
            .combinedClickable(
                onClick = onOpenBook,
                onLongClick = onInspectBook
            ),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val coverWidth = if (compact) 34.dp else 48.dp
            val coverHeight = if (compact) 48.dp else 68.dp
            if (coverModel != null) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(coverWidth, coverHeight)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(coverWidth, coverHeight)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    if (entry.author.isNotBlank()) add(entry.author)
                    if (entry.pageCount > 0) add("${entry.pageCount} 页")
                    if (entry.sizeBytes > 0L) add(CacheManager.formatBytes(entry.sizeBytes))
                    if (!compact && entry.groupTitles.size > 1) {
                        add("分组: ${entry.groupTitles.joinToString(" / ")}")
                    }
                }
                val metaText = metaParts.joinToString(" · ").ifBlank {
                    entry.summary.ifBlank {
                        if (entry.isAcquisitionBook) "点击打开阅读" else "点击浏览系列内容"
                    }
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (entry.isAcquisitionBook) {
                IconButton(
                    onClick = onInspectBook,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "查看书籍详情",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OpdsBookGridRow(
    books: List<OpdsEntry>,
    columns: Int,
    cachedCovers: Map<String, String>,
    baseIndex: Int,
    tagPrefix: String,
    onOpenBook: (OpdsEntry) -> Unit,
    onInspectBook: (OpdsEntry) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        books.forEachIndexed { offset, book ->
            val coverModel = resolveOpdsCoverModel(book, cachedCovers)
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("${tagPrefix}_${baseIndex + offset}")
                    .combinedClickable(
                        onClick = { onOpenBook(book) },
                        onLongClick = { onInspectBook(book) }
                    ),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.68f)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (coverModel != null) {
                            AsyncImage(
                                model = coverModel,
                                contentDescription = book.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                text = book.author,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        repeat((columns - books.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun OpdsBookDetailDialog(
    entry: OpdsEntry,
    cachedCovers: Map<String, String>,
    onDismiss: () -> Unit,
    onReadWithMode: (NetworkLoadMode?, Boolean) -> Unit
) {
    val coverModel = resolveOpdsCoverModel(entry, cachedCovers)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = entry.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp, 108.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (entry.author.isNotBlank()) {
                            Text("作者：${entry.author}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (entry.pageCount > 0) {
                            Text("页数：${entry.pageCount} 页", style = MaterialTheme.typography.bodySmall)
                        }
                        if (entry.sizeBytes > 0L) {
                            Text(
                                "大小：${CacheManager.formatBytes(entry.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (entry.groupTitles.isNotEmpty()) {
                            Text(
                                "所属分组：${entry.groupTitles.joinToString(" · ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (entry.tags.isNotEmpty()) {
                            Text(
                                "标签：${entry.tags.joinToString(" / ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (entry.summary.isNotBlank()) {
                    Text(
                        text = entry.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onReadWithMode(NetworkLoadMode.STREAM_PREFETCH, false) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("边看边缓存阅读")
                    }
                    OutlinedButton(
                        onClick = { onReadWithMode(NetworkLoadMode.DOWNLOAD_FULL, false) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("完整下载后阅读")
                    }
                    OutlinedButton(
                        onClick = { onReadWithMode(null, true) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("从头开始（重置阅读进度）")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onReadWithMode(null, false) }) {
                Text("直接阅读")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}
