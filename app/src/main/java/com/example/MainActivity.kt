package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.NetworkLoadMode
import com.example.di.AppContainer
import com.example.ui.screens.DirectoryBrowserScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.RecentHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalConciseMode
import com.example.ui.theme.SlipperMangaTheme
import com.example.ui.viewmodel.DirectoryBrowserViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ReaderViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable data object LibraryRoute
@Serializable data object RecentHistoryRoute
@Serializable data object DirectoryBrowserRoute
@Serializable data object SettingsRoute
@Serializable data class ReaderRoute(
    val mangaId: String,
    val loadModeName: String? = null,
    val startPage: Int? = null
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val container = remember { AppContainer.get(context) }

            val libraryViewModel: LibraryViewModel = viewModel(
                factory = LibraryViewModel.Factory(
                    repository = container.mangaRepository,
                    prefDaoFlow = container.database.mangaPreferenceDao().observeAllPreferences()
                )
            )
            val directoryBrowserViewModel: DirectoryBrowserViewModel = viewModel(
                factory = DirectoryBrowserViewModel.Factory(
                    repository = container.mangaRepository
                )
            )
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    repository = container.mangaRepository,
                    enhancerManager = container.imageEnhancerManager,
                    backupManager = container.backupManager
                )
            )

            val loadedPrefs by settingsViewModel.loadedPreferences.collectAsStateWithLifecycle()
            val appPreferences = loadedPrefs

            if (appPreferences != null) {
                SlipperMangaTheme(appPreferences = appPreferences) {
                    SlipperMangaAppRoot(
                        container = container,
                        libraryViewModel = libraryViewModel,
                        directoryBrowserViewModel = directoryBrowserViewModel,
                        settingsViewModel = settingsViewModel
                    )
                }
            }
        }
    }
}

private data class TopLevelTab(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun SlipperMangaAppRoot(
    container: AppContainer,
    libraryViewModel: LibraryViewModel,
    directoryBrowserViewModel: DirectoryBrowserViewModel,
    settingsViewModel: SettingsViewModel
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val directoryState by directoryBrowserViewModel.uiState.collectAsStateWithLifecycle()
    val settingsPrefs by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val cacheStats by settingsViewModel.cacheStats.collectAsStateWithLifecycle()
    val settingsToast by settingsViewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(libraryState.statusMessage) {
        libraryState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            libraryViewModel.clearStatusMessage()
        }
    }
    LaunchedEffect(settingsToast) {
        settingsToast?.let {
            snackbarHostState.showSnackbar(it)
            settingsViewModel.clearMessage()
        }
    }

    val isTopLevel = currentDest == null ||
        currentDest.hasRoute<LibraryRoute>() ||
        currentDest.hasRoute<RecentHistoryRoute>() ||
        currentDest.hasRoute<DirectoryBrowserRoute>() ||
        currentDest.hasRoute<SettingsRoute>()

    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current

    val tabs = remember(strings) {
        listOf(
            TopLevelTab(
                label = strings.navLibrary,
                route = LibraryRoute,
                selectedIcon = Icons.AutoMirrored.Filled.LibraryBooks,
                unselectedIcon = Icons.AutoMirrored.Outlined.LibraryBooks,
                testTag = "nav_library"
            ),
            TopLevelTab(
                label = strings.navRecent,
                route = RecentHistoryRoute,
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_recent_history"
            ),
            TopLevelTab(
                label = strings.navDirectoryBrowser,
                route = DirectoryBrowserRoute,
                selectedIcon = Icons.Filled.FolderOpen,
                unselectedIcon = Icons.Outlined.FolderOpen,
                testTag = "nav_directory_browser"
            ),
            TopLevelTab(
                label = strings.navSettings,
                route = SettingsRoute,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    fun switchTab(route: Any) {
        if (route == SettingsRoute) {
            settingsViewModel.refreshCacheStats()
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = if (isTopLevel) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (isTopLevel && !useRail) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                is RecentHistoryRoute -> currentDest?.hasRoute<RecentHistoryRoute>() == true
                                is DirectoryBrowserRoute -> currentDest?.hasRoute<DirectoryBrowserRoute>() == true
                                is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { switchTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = if (conciseMode) null else {
                                    { Text(tab.label, maxLines = 1) }
                                },
                                alwaysShowLabel = !conciseMode,
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevel && useRail) {
                    NavigationRail {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                is RecentHistoryRoute -> currentDest?.hasRoute<RecentHistoryRoute>() == true
                                is DirectoryBrowserRoute -> currentDest?.hasRoute<DirectoryBrowserRoute>() == true
                                is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { switchTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = if (conciseMode) null else {
                                    { Text(tab.label, maxLines = 1) }
                                },
                                alwaysShowLabel = !conciseMode,
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = LibraryRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<LibraryRoute> {
                        LibraryScreen(
                            state = libraryState,
                            getScrollPosition = libraryViewModel::getScrollPosition,
                            onSaveScrollPosition = libraryViewModel::saveScrollPosition,
                            onSearchChange = libraryViewModel::setSearchQuery,
                            onSourceFilterChange = libraryViewModel::setSourceFilter,
                            onToggleFavoritesFilter = libraryViewModel::toggleOnlyFavorites,
                            onLanraragiFilterModeChange = libraryViewModel::setLanraragiFilterMode,
                            onLanraragiSortOrderChange = libraryViewModel::setLanraragiSortOrder,
                            onRefreshLanraragiAuthors = { libraryViewModel.refreshLanraragiAuthors() },
                            onOpdsFilterModeChange = libraryViewModel::setOpdsFilterMode,
                            onOpdsSortOrderChange = libraryViewModel::setOpdsSortOrder,
                            onOpdsGroupFilterChange = libraryViewModel::setSelectedOpdsGroup,
                            onRefreshOpdsAuthors = { libraryViewModel.refreshOpdsAuthors() },
                            onSelectCategorySource = libraryViewModel::selectCategorySource,
                            onOpenFolder = libraryViewModel::openBookshelfFolder,
                            onOpenNode = { node, mode ->
                                libraryViewModel.openBookshelfWork(node, mode) { mangaId ->
                                    navController.navigate(ReaderRoute(mangaId, mode?.name))
                                }
                            },
                            onOpenNodeFromBeginning = { node, mode ->
                                libraryViewModel.openBookshelfWorkFromBeginning(node, mode) { mangaId ->
                                    navController.navigate(ReaderRoute(mangaId, mode?.name, startPage = 0))
                                }
                            },
                            onContinueLatestManga = { manga ->
                                navController.navigate(ReaderRoute(manga.id, null))
                            },
                            onOpenAllBookmarks = libraryViewModel::openAllBookmarksPage,
                            onOpenBookmark = { mangaId, pageIndex ->
                                navController.navigate(ReaderRoute(mangaId, null, pageIndex))
                            },
                            onRemoveBookmark = libraryViewModel::removeBookmark,
                            onToggleNodeFavorite = libraryViewModel::toggleNodeFavorite,
                            onNavigateBack = { libraryViewModel.navigateBackInBookshelf() },
                            onRefreshCurrent = libraryViewModel::refreshCurrentBookshelfLocation,
                            onGoToSources = { switchTab(DirectoryBrowserRoute) }
                        )
                    }

                    composable<RecentHistoryRoute> {
                        RecentHistoryScreen(
                            historyItems = libraryState.recentHistory,
                            sourcesById = libraryState.allSourcesById,
                            getScrollPosition = libraryViewModel::getScrollPosition,
                            onSaveScrollPosition = libraryViewModel::saveScrollPosition,
                            onContinueManga = { manga ->
                                navController.navigate(ReaderRoute(manga.id, null))
                            },
                            onOpenFileLocation = { manga ->
                                libraryViewModel.openFileLocationForManga(
                                    manga = manga,
                                    onOpenLibraryTab = { switchTab(LibraryRoute) },
                                    onFallbackOpenBrowser = { source, item ->
                                        directoryBrowserViewModel.openContainingDirectoryForManga(source, item)
                                        switchTab(DirectoryBrowserRoute)
                                    }
                                )
                            },
                            onStartFromBeginning = { manga ->
                                libraryViewModel.restartMangaFromBeginning(manga.id) { mangaId ->
                                    navController.navigate(ReaderRoute(mangaId, null, startPage = 0))
                                }
                            },
                            onRemoveHistoryItem = libraryViewModel::removeFromRecentHistory,
                            onClearAllHistory = libraryViewModel::clearAllRecentHistory,
                            onGoToLibrary = { switchTab(LibraryRoute) }
                        )
                    }

                    composable<DirectoryBrowserRoute> {
                        DirectoryBrowserScreen(
                            browserState = directoryState,
                            browserViewModel = directoryBrowserViewModel,
                            libraryState = libraryState,
                            onAddLocalSaf = libraryViewModel::addLocalSafSource,
                            onSaveNetworkSource = libraryViewModel::addOrUpdateNetworkSource,
                            onRenameSource = libraryViewModel::renameSource,
                            onTestConnection = libraryViewModel::testConnection,
                            onClearTestResult = libraryViewModel::clearTestMessage,
                            onSyncSource = libraryViewModel::syncSource,
                            onDeleteSource = libraryViewModel::deleteSource,
                            onOpenMangaId = { mangaId ->
                                navController.navigate(ReaderRoute(mangaId, null))
                            },
                            onOpenMangaWithPage = { mangaId, startPage ->
                                navController.navigate(ReaderRoute(mangaId, null, startPage))
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            preferences = settingsPrefs,
                            cacheStats = cacheStats,
                            viewModel = settingsViewModel
                        )
                    }

                    composable<ReaderRoute> { entry ->
                        val route = entry.toRoute<ReaderRoute>()
                        val loadMode = route.loadModeName?.let {
                            runCatching { NetworkLoadMode.valueOf(it) }.getOrNull()
                        }
                        val readerVm: ReaderViewModel = viewModel(
                            key = "reader_${route.mangaId}_${route.loadModeName}_${route.startPage}",
                            factory = ReaderViewModel.Factory(
                                mangaId = route.mangaId,
                                overrideLoadMode = loadMode,
                                initialStartPage = route.startPage,
                                repository = container.mangaRepository,
                                enhancerManager = container.imageEnhancerManager
                            )
                        )
                        ReaderScreen(
                            viewModel = readerVm,
                            onExit = {
                                readerVm.flushProgressOnExit()
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }
}
