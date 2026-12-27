package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupDataSelection
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupManifest
import com.example.data.cache.CacheStats
import android.net.Uri
import com.example.data.model.Anime4kMode
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.data.model.DirectorySortOrder
import com.example.data.model.EdgeSlideAction
import com.example.data.model.EnhancementType
import com.example.data.model.GestureSettings
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OrientationPolicy
import com.example.data.model.PageLayout
import com.example.data.model.PageTurnStyle
import com.example.data.model.PdfRenderQuality
import com.example.data.model.PerformanceDegradePolicy
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.ReaderAction
import com.example.data.model.ReaderBackground
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.ThemeMode
import com.example.data.model.ThemePreset
import com.example.data.model.Waifu2xPreset
import com.example.data.repository.MangaRepository
import com.example.enhancer.EnhancementRuntimeProfile
import com.example.enhancer.ImageEnhancerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingBackupImport(
    val uri: Uri,
    val manifest: BackupManifest
)

class SettingsViewModel(
    private val repository: MangaRepository,
    private val enhancerManager: ImageEnhancerManager,
    private val backupManager: BackupManager
) : ViewModel() {

    val loadedPreferences: StateFlow<AppPreferences?> = repository.appPreferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val preferences: StateFlow<AppPreferences> = loadedPreferences
        .map { it ?: AppPreferences() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    private val _cacheStats = MutableStateFlow(CacheStats())
    val cacheStats: StateFlow<CacheStats> = _cacheStats.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _pendingImportBackup = MutableStateFlow<PendingBackupImport?>(null)
    val pendingImportBackup: StateFlow<PendingBackupImport?> = _pendingImportBackup.asStateFlow()

    val readingProgressCount: StateFlow<Int> = repository.observeReadingProgressCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        refreshCacheStats()
    }

    fun clearAllReadingProgress() {
        viewModelScope.launch {
            repository.clearAllReadingProgress()
            _toastMessage.value = "已清空阅读进度与最近阅读历史"
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch {
            _cacheStats.value = repository.getCacheStats()
        }
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    fun updateAppearanceAndDirectory(
        themeMode: ThemeMode? = null,
        themePreset: ThemePreset? = null,
        oledPureBlack: Boolean? = null,
        bookshelfMode: BookshelfMode? = null,
        gridColumns: Int? = null,
        showLibraryHeroBanner: Boolean? = null,
        showLibraryHeroImage: Boolean? = null,
        rememberLastDirectory: Boolean? = null,
        sortOrder: DirectorySortOrder? = null,
        lanraragiSortOrder: LanraragiSortOrder? = null,
        showHiddenFiles: Boolean? = null,
        autoGenCovers: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    themeMode = themeMode ?: cur.themeMode,
                    themePreset = themePreset ?: cur.themePreset,
                    oledPureBlack = oledPureBlack ?: cur.oledPureBlack,
                    bookshelfMode = bookshelfMode ?: cur.bookshelfMode,
                    libraryGridColumns = gridColumns ?: cur.libraryGridColumns,
                    showLibraryHeroBanner = showLibraryHeroBanner ?: cur.showLibraryHeroBanner,
                    showLibraryHeroImage = showLibraryHeroImage ?: cur.showLibraryHeroImage,
                    rememberLastDirectory = rememberLastDirectory ?: cur.rememberLastDirectory,
                    directorySortOrder = sortOrder ?: cur.directorySortOrder,
                    lanraragiSortOrder = lanraragiSortOrder ?: cur.lanraragiSortOrder,
                    showHiddenFiles = showHiddenFiles ?: cur.showHiddenFiles,
                    autoGenerateCoversDefault = autoGenCovers ?: cur.autoGenerateCoversDefault
                )
            }
        }
    }

    fun updateAdvancedUiSettings(
        conciseMode: Boolean? = null,
        appLanguage: AppLanguage? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    conciseMode = conciseMode ?: cur.conciseMode,
                    appLanguage = appLanguage ?: cur.appLanguage
                )
            }
        }
    }

    fun setBackupExportDirectory(treeUri: Uri) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(backupExportDirUri = treeUri.toString())
            }
            _toastMessage.value = "已设置备份导出目录"
        }
    }

    fun exportBackup(selection: BackupDataSelection) {
        val dirUri = preferences.value.backupExportDirUri
        if (dirUri.isNullOrBlank()) {
            _toastMessage.value = "请先选择本地导出文件夹"
            return
        }
        runExport(dirUri, selection)
    }

    fun exportBackupToDirectory(treeUri: Uri, selection: BackupDataSelection) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(backupExportDirUri = treeUri.toString())
            }
            runExport(treeUri.toString(), selection)
        }
    }

    private fun runExport(treeUriString: String, selection: BackupDataSelection) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val result = backupManager.exportToTreeUri(treeUriString, selection)
            _isBackupBusy.value = false
            result.fold(
                onSuccess = { outcome ->
                    _toastMessage.value = "已导出备份：${outcome.fileName}"
                },
                onFailure = { err ->
                    _toastMessage.value = err.localizedMessage ?: "数据导出失败"
                }
            )
        }
    }

    fun inspectBackupFile(fileUri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val result = backupManager.inspectBackupUri(fileUri)
            _isBackupBusy.value = false
            result.fold(
                onSuccess = { manifest ->
                    _pendingImportBackup.value = PendingBackupImport(fileUri, manifest)
                },
                onFailure = { err ->
                    _toastMessage.value = err.localizedMessage ?: "无法解析备份文件"
                }
            )
        }
    }

    fun dismissPendingImport() {
        _pendingImportBackup.value = null
    }

    fun confirmImportBackup(selection: BackupDataSelection) {
        val pending = _pendingImportBackup.value ?: return
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            val result = backupManager.importFromUri(pending.uri, selection)
            _pendingImportBackup.value = null
            if (result.isSuccess && selection.includeSources) {
                runCatching { repository.ensureMissingBookshelfStructuresBuilt() }
            }
            _isBackupBusy.value = false
            result.fold(
                onSuccess = { out ->
                    val parts = buildList {
                        if (out.restoredSourcesCount > 0) add("目录 ${out.restoredSourcesCount} 个")
                        if (out.restoredProgressCount > 0) add("进度 ${out.restoredProgressCount} 条")
                        if (out.restoredPreferenceCount > 0) add("书签/偏好 ${out.restoredPreferenceCount} 条")
                        if (out.restoredPreferences) add("应用设置")
                    }.joinToString("、")
                    val safHint = if (out.restoredLocalSafCount > 0) {
                        "（若更换设备，本地 SAF 目录需重新授权读取）"
                    } else ""
                    _toastMessage.value = if (parts.isNotBlank()) {
                        "已导入：$parts$safHint"
                    } else {
                        "已完成备份导入"
                    }
                },
                onFailure = { err ->
                    _toastMessage.value = err.localizedMessage ?: "备份导入失败"
                }
            )
        }
    }

    fun updateReaderDefaults(
        readingMode: ReadingMode? = null,
        pageLayout: PageLayout? = null,
        dualPageSeparateCover: Boolean? = null,
        scaleFitMode: ScaleFitMode? = null,
        readerBackground: ReaderBackground? = null,
        orientationPolicy: OrientationPolicy? = null,
        defaultCropMargins: Boolean? = null,
        pdfQuality: PdfRenderQuality? = null,
        keepScreenOn: Boolean? = null,
        showOverlay: Boolean? = null,
        pageAnim: Boolean? = null,
        pageTurnStyle: PageTurnStyle? = null,
        pageTurnDurationMs: Int? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    defaultReadingMode = readingMode ?: cur.defaultReadingMode,
                    defaultPageLayout = pageLayout ?: cur.defaultPageLayout,
                    dualPageSeparateCover = dualPageSeparateCover ?: cur.dualPageSeparateCover,
                    defaultScaleFitMode = scaleFitMode ?: cur.defaultScaleFitMode,
                    readerBackground = readerBackground ?: cur.readerBackground,
                    orientationPolicy = orientationPolicy ?: cur.orientationPolicy,
                    defaultCropMargins = defaultCropMargins ?: cur.defaultCropMargins,
                    defaultPdfQuality = pdfQuality ?: cur.defaultPdfQuality,
                    keepScreenOn = keepScreenOn ?: cur.keepScreenOn,
                    showReaderStatusOverlay = showOverlay ?: cur.showReaderStatusOverlay,
                    pageTurnAnimation = pageAnim ?: cur.pageTurnAnimation,
                    pageTurnStyle = pageTurnStyle ?: cur.pageTurnStyle,
                    pageTurnDurationMs = (pageTurnDurationMs ?: cur.pageTurnDurationMs).coerceIn(100, 700)
                )
            }
        }
    }

    fun updateDefaultEnhancement(type: EnhancementType) {
        viewModelScope.launch { repository.updateAppPreferences { it.copy(defaultEnhancementType = type) } }
    }

    fun updateDefaultPlainScale(algorithm: PlainScaleAlgorithm) {
        viewModelScope.launch {
            repository.updateAppPreferences { it.copy(defaultPlainScaleAlgorithm = algorithm) }
        }
    }

    fun updateDefaultWaifu2xPreset(preset: Waifu2xPreset) {
        viewModelScope.launch {
            repository.updateAppPreferences {
                it.copy(
                    defaultWaifu2xPreset = preset,
                    defaultWaifu2xNoise = preset.noiseLevel ?: 0,
                    defaultWaifu2xScale = preset.scale
                )
            }
        }
    }

    fun updateDefaultAnime4k(
        mode: Anime4kMode? = null,
        thinLines: Boolean? = null,
        darkenLines: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    defaultAnime4kMode = mode ?: cur.defaultAnime4kMode,
                    defaultAnime4kThinLines = thinLines ?: cur.defaultAnime4kThinLines,
                    defaultAnime4kDarkenLines = darkenLines ?: cur.defaultAnime4kDarkenLines
                )
            }
        }
    }

    fun updateEnhancementPipelineSettings(
        transitionEnabled: Boolean? = null,
        intervalMs: Int? = null,
        degradePolicy: PerformanceDegradePolicy? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    enhancementTransitionEnabled = transitionEnabled ?: cur.enhancementTransitionEnabled,
                    enhancementIntervalMs = (intervalMs ?: cur.enhancementIntervalMs).coerceIn(0, 1500),
                    performanceDegradePolicy = degradePolicy ?: cur.performanceDegradePolicy
                )
            }
        }
    }

    fun importCustomWaifu2xModel(uri: Uri) {
        viewModelScope.launch {
            val prevPath = preferences.value.customWaifu2xModelPath
            val res = enhancerManager.importCustomModel(uri, prevPath)
            res.fold(
                onSuccess = { (path, name) ->
                    repository.updateAppPreferences {
                        it.copy(customWaifu2xModelPath = path, customWaifu2xModelName = name)
                    }
                    _toastMessage.value = "已导入自定义模型：$name"
                },
                onFailure = { err ->
                    _toastMessage.value = err.localizedMessage ?: "模型导入失败"
                }
            )
        }
    }

    fun clearCustomWaifu2xModel() {
        viewModelScope.launch {
            enhancerManager.clearCustomModel(preferences.value.customWaifu2xModelPath)
            repository.updateAppPreferences {
                it.copy(customWaifu2xModelPath = null, customWaifu2xModelName = null)
            }
            _toastMessage.value = "已恢复内置开源 Waifu2x 权重"
        }
    }

    fun evaluateRuntimeProfile(policy: PerformanceDegradePolicy): EnhancementRuntimeProfile {
        return enhancerManager.evaluateRuntimeProfile(policy)
    }

    fun updateColorDefaults(warmEyeCare: Float? = null, invertColors: Boolean? = null) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    defaultWarmEyeCare = warmEyeCare ?: cur.defaultWarmEyeCare,
                    defaultInvertColors = invertColors ?: cur.defaultInvertColors
                )
            }
        }
    }

    fun updateDefaultNetworkMode(mode: NetworkLoadMode) {
        viewModelScope.launch { repository.updateAppPreferences { it.copy(defaultNetworkLoadMode = mode) } }
    }

    fun updatePrefetchCount(count: Int) {
        viewModelScope.launch { repository.updateAppPreferences { it.copy(prefetchPageCount = count.coerceIn(1, 10)) } }
    }

    fun updateMaxCacheSizeMb(sizeMb: Long) {
        viewModelScope.launch {
            repository.updateAppPreferences { it.copy(maxCacheSizeMb = sizeMb) }
            repository.enforceCacheBudget()
            refreshCacheStats()
        }
    }

    fun updateTapZone(zoneIndex: Int, action: ReaderAction) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                val zones = cur.gestureSettings.tapZones.toMutableList()
                if (zoneIndex in zones.indices) zones[zoneIndex] = action
                cur.copy(
                    gestureSettings = cur.gestureSettings.copy(
                        tapZones = zones,
                        presetName = "自定义"
                    )
                )
            }
        }
    }

    fun applyGesturePreset(presetName: String) {
        viewModelScope.launch {
            val zones = when (presetName) {
                "经典九宫格" -> GestureSettings.defaultClassicZones()
                "单手拇指阅读" -> GestureSettings.oneHandedRightThumbZones()
                else -> GestureSettings.webtoonImmersiveZones()
            }
            repository.updateAppPreferences { cur ->
                cur.copy(
                    gestureSettings = cur.gestureSettings.copy(
                        tapZones = zones,
                        presetName = presetName
                    )
                )
            }
            _toastMessage.value = "已应用手势方案：$presetName"
        }
    }

    fun updateExtraGesture(
        doubleTap: ReaderAction? = null,
        longPress: ReaderAction? = null,
        twoFingerTap: ReaderAction? = null,
        swipeUp: ReaderAction? = null,
        swipeDown: ReaderAction? = null,
        leftEdge: EdgeSlideAction? = null,
        rightEdge: EdgeSlideAction? = null,
        volumeKeysEnabled: Boolean? = null,
        volumeKeysInverted: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                val g = cur.gestureSettings
                cur.copy(
                    gestureSettings = g.copy(
                        doubleTapAction = doubleTap ?: g.doubleTapAction,
                        longPressAction = longPress ?: g.longPressAction,
                        twoFingerTapAction = twoFingerTap ?: g.twoFingerTapAction,
                        swipeUpAction = swipeUp ?: g.swipeUpAction,
                        swipeDownAction = swipeDown ?: g.swipeDownAction,
                        leftEdgeSlideAction = leftEdge ?: g.leftEdgeSlideAction,
                        rightEdgeSlideAction = rightEdge ?: g.rightEdgeSlideAction,
                        volumeKeysEnabled = volumeKeysEnabled ?: g.volumeKeysEnabled,
                        volumeKeysInverted = volumeKeysInverted ?: g.volumeKeysInverted,
                        presetName = "自定义"
                    )
                )
            }
        }
    }

    fun clearPagesAndArchivesCache() {
        viewModelScope.launch {
            repository.clearPagesAndArchivesCache()
            enhancerManager.clearMemoryCache()
            refreshCacheStats()
            _toastMessage.value = "已清除页面与离线归档缓存"
        }
    }

    fun clearCoversCache() {
        viewModelScope.launch {
            repository.clearCoversCache()
            refreshCacheStats()
            _toastMessage.value = "已清除自动生成的封面缓存"
        }
    }

    fun clearEnhancedCache() {
        viewModelScope.launch {
            repository.cacheManager.clearEnhancedCache()
            enhancerManager.clearMemoryCache()
            refreshCacheStats()
            _toastMessage.value = "已清除超分画质增强缓存"
        }
    }

    fun clearAllCache() {
        viewModelScope.launch {
            repository.clearAllCache()
            enhancerManager.clearMemoryCache()
            refreshCacheStats()
            _toastMessage.value = "已清空全部缓存"
        }
    }

    fun cleanInvalidCoversNow() {
        viewModelScope.launch {
            val cleaned = repository.pruneInvalidCoversPeriodic(force = true)
            refreshCacheStats()
            _toastMessage.value = if (cleaned > 0) {
                "已检测并清理 $cleaned 项失效封面缓存"
            } else {
                "扫描完成，当前无失效封面数据"
            }
        }
    }

    fun compactRuntimeStorage() {
        viewModelScope.launch {
            val cleaned = repository.compactRuntimeStorage()
            refreshCacheStats()
            _toastMessage.value = if (cleaned > 0) {
                "已压缩数据库与运行时缓存，并清理 $cleaned 项冗余封面"
            } else {
                "已完成数据库与运行时缓存空间压缩整理"
            }
        }
    }

    class Factory(
        private val repository: MangaRepository,
        private val enhancerManager: ImageEnhancerManager,
        private val backupManager: BackupManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository, enhancerManager, backupManager) as T
        }
    }
}
