package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.db.MangaItemEntity
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.model.Anime4kMode
import com.example.data.model.AppPreferences
import com.example.data.model.EnhancementType
import com.example.data.model.NetworkLoadMode
import com.example.data.model.PageLayout
import com.example.data.model.PageTurnStyle
import com.example.data.model.PerformanceDegradePolicy
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.Waifu2xPreset
import com.example.data.repository.LoadedPageContent
import com.example.data.repository.MangaPageSession
import com.example.data.repository.MangaRepository
import com.example.data.repository.SessionInitProgress
import com.example.enhancer.EnhancedPageResult
import com.example.enhancer.EnhancementRuntimeProfile
import com.example.enhancer.ImageEnhancerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class RenderedPageState(
    val originalBitmap: Bitmap? = null,
    val displayBitmap: Bitmap? = null,
    val animatedDrawable: Drawable? = null,
    val animatedWidth: Int = 0,
    val animatedHeight: Int = 0,
    val isAnimatedGif: Boolean = false,
    val isEnhancing: Boolean = false,
    val enhancementTelemetry: String? = null
)

private data class CachedAnimatedGif(
    val drawable: Drawable,
    val width: Int,
    val height: Int
)

data class ReaderUiState(
    val manga: MangaItemEntity? = null,
    val preference: MangaPreferenceEntity? = null,
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val isInitializing: Boolean = true,
    val initMessage: String = "正在准备漫画...",
    val downloadProgressFraction: Float? = null,
    val errorMessage: String? = null,
    val showHud: Boolean = false,
    val splitCompareEnabled: Boolean = false,
    val orientationLocked: Boolean = false,
    val quickFeedbackToast: String? = null
)

class ReaderViewModel(
    private val mangaId: String,
    private val overrideLoadMode: NetworkLoadMode?,
    private val initialStartPage: Int? = null,
    private val repository: MangaRepository,
    private val enhancerManager: ImageEnhancerManager
) : ViewModel() {

    val appPreferences: StateFlow<AppPreferences> = repository.appPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _pageStates = MutableStateFlow<Map<Int, RenderedPageState>>(emptyMap())
    val pageStates: StateFlow<Map<Int, RenderedPageState>> = _pageStates.asStateFlow()

    private val rawBitmapCache = object : LruCache<Int, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 4L).coerceIn(48L * 1024 * 1024, 160L * 1024 * 1024).toInt()
    ) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    private val animatedGifCache = LruCache<Int, CachedAnimatedGif>(8)

    private var session: MangaPageSession? = null
    private val enhanceJobs = mutableMapOf<Int, Job>()
    private var pendingStartPage: Int? = initialStartPage

    init {
        openMangaSession(overrideLoadMode)
    }

    fun openMangaSession(forceLoadMode: NetworkLoadMode? = null, preserveCurrentPage: Boolean = false) {
        viewModelScope.launch {
            val prevPage = _uiState.value.currentPage
            session?.close()
            rawBitmapCache.evictAll()
            animatedGifCache.evictAll()
            _pageStates.value = emptyMap()
            _uiState.update {
                it.copy(
                    isInitializing = true,
                    errorMessage = null,
                    downloadProgressFraction = null,
                    initMessage = "正在读取漫画偏好与索引..."
                )
            }

            val manga = repository.getMangaOnce(mangaId)
            val pref = repository.getOrCreateMangaPreference(mangaId)
            val explicitTarget = if (preserveCurrentPage) {
                prevPage
            } else {
                pendingStartPage ?: manga?.lastReadPage ?: 0
            }
            pendingStartPage = null
            val initialPage = explicitTarget.coerceAtLeast(0)

            _uiState.update {
                it.copy(
                    manga = manga,
                    preference = pref,
                    currentPage = initialPage
                )
            }

            val sessionRes = repository.createPageSession(mangaId, forceLoadMode)
            if (sessionRes.isFailure) {
                _uiState.update {
                    it.copy(
                        isInitializing = false,
                        errorMessage = sessionRes.exceptionOrNull()?.localizedMessage ?: "无法创建阅读会话"
                    )
                }
                return@launch
            }

            val s = sessionRes.getOrThrow()
            session = s
            val initRes = s.initialize { progress ->
                when (progress) {
                    is SessionInitProgress.Preparing -> {
                        _uiState.update {
                            it.copy(initMessage = progress.message, downloadProgressFraction = null)
                        }
                    }
                    is SessionInitProgress.Downloading -> {
                        val frac = if (progress.totalBytes > 0) {
                            (progress.downloadedBytes.toFloat() / progress.totalBytes).coerceIn(0f, 1f)
                        } else null
                        _uiState.update {
                            it.copy(initMessage = progress.label, downloadProgressFraction = frac)
                        }
                    }
                }
            }

            initRes.fold(
                onSuccess = { count ->
                    val clampedPage = initialPage.coerceIn(0, (count - 1).coerceAtLeast(0))
                    _uiState.update {
                        it.copy(
                            isInitializing = false,
                            totalPages = count,
                            currentPage = clampedPage,
                            errorMessage = if (count == 0) "该漫画未包含可显示的图像页面" else null
                        )
                    }
                    if (count > 0) {
                        repository.updateReadProgress(mangaId, clampedPage, count)
                        requestPage(clampedPage, warmNextAfterLoad = true)
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isInitializing = false,
                            errorMessage = e.localizedMessage ?: "加载漫画失败"
                        )
                    }
                }
            )
        }
    }

    fun requestPage(index: Int, warmNextAfterLoad: Boolean = false) {
        val s = session ?: return
        val pref = _uiState.value.preference ?: return
        if (index !in 0 until s.pageCount) return

        val existing = _pageStates.value[index]
        if (existing?.animatedDrawable != null ||
            (existing?.displayBitmap != null && !existing.isEnhancing && existing.displayBitmap !== existing.originalBitmap)
        ) {
            if (warmNextAfterLoad && index + 1 < s.pageCount) {
                requestPage(index + 1, warmNextAfterLoad = false)
            }
            return
        }

        enhanceJobs[index]?.cancel()
        enhanceJobs[index] = viewModelScope.launch {
            val cachedAnimated = animatedGifCache.get(index)
            if (cachedAnimated != null) {
                _pageStates.update { map ->
                    map + (index to RenderedPageState(
                        animatedDrawable = cachedAnimated.drawable,
                        animatedWidth = cachedAnimated.width,
                        animatedHeight = cachedAnimated.height,
                        isAnimatedGif = true,
                        isEnhancing = false,
                        enhancementTelemetry = "GIF 动图 (${cachedAnimated.width}×${cachedAnimated.height})"
                    ))
                }
                if (warmNextAfterLoad && index + 1 < s.pageCount) {
                    requestPage(index + 1, warmNextAfterLoad = false)
                }
                return@launch
            }

            val rawBmp = rawBitmapCache.get(index)?.takeIf { !it.isRecycled } ?: run {
                when (val content = s.loadPageContent(index, viewModelScope)) {
                    is LoadedPageContent.AnimatedGif -> {
                        val drawable = s.decodeGifDrawable(content)
                        if (drawable != null) {
                            animatedGifCache.put(index, CachedAnimatedGif(drawable, content.width, content.height))
                            if (index == 0 && _uiState.value.manga?.coverPath.isNullOrBlank()) {
                                viewModelScope.launch {
                                    val firstFrame = s.decodeAnimatedFirstFrameBitmap(content)
                                    if (firstFrame != null) {
                                        val savedPath = repository.ensureCoverFromPageBitmap(mangaId, firstFrame)
                                        if (savedPath != null) {
                                            _uiState.update { cur ->
                                                cur.copy(manga = cur.manga?.copy(coverPath = savedPath))
                                            }
                                        }
                                    }
                                }
                            }
                            _pageStates.update { map ->
                                map + (index to RenderedPageState(
                                    animatedDrawable = drawable,
                                    animatedWidth = content.width,
                                    animatedHeight = content.height,
                                    isAnimatedGif = true,
                                    isEnhancing = false,
                                    enhancementTelemetry = "GIF 动图 (${content.width}×${content.height})"
                                ))
                            }
                            if (warmNextAfterLoad && index + 1 < s.pageCount) {
                                requestPage(index + 1, warmNextAfterLoad = false)
                            }
                            return@launch
                        }
                        val fallback = s.decodeAnimatedFirstFrameBitmap(content) ?: return@launch
                        val cropped = if (pref.cropWhiteMargins) trimWhiteMargins(fallback) else fallback
                        rawBitmapCache.put(index, cropped)
                        cropped
                    }
                    is LoadedPageContent.StaticBitmap -> {
                        val cropped = if (pref.cropWhiteMargins) trimWhiteMargins(content.bitmap) else content.bitmap
                        rawBitmapCache.put(index, cropped)
                        cropped
                    }
                    null -> return@launch
                }
            }

            if (index == 0 && _uiState.value.manga?.coverPath.isNullOrBlank()) {
                viewModelScope.launch {
                    val savedPath = repository.ensureCoverFromPageBitmap(mangaId, rawBmp)
                    if (savedPath != null) {
                        _uiState.update { cur ->
                            cur.copy(manga = cur.manga?.copy(coverPath = savedPath))
                        }
                    }
                }
            }

            // Immediately publish raw preview so rapid page turns never stall
            _pageStates.update { map ->
                val cur = map[index]
                if (cur?.displayBitmap != null && !cur.isEnhancing && cur.displayBitmap !== rawBmp) {
                    map
                } else {
                    map + (index to RenderedPageState(
                        originalBitmap = rawBmp,
                        displayBitmap = rawBmp,
                        isEnhancing = pref.enhancementType != EnhancementType.NONE,
                        enhancementTelemetry = if (pref.enhancementType == EnhancementType.NONE) {
                            "普通缩放 (${pref.plainScaleAlgorithm.shortLabel})"
                        } else {
                            "等待间隔防抖 (${pref.enhancementType.badge})..."
                        }
                    ))
                }
            }

            // Start warming the next page into bitmap cache ONLY AFTER current page bitmap is already displayed
            if (warmNextAfterLoad && index + 1 < s.pageCount) {
                requestPage(index + 1, warmNextAfterLoad = false)
            }

            val curAppPrefs = appPreferences.value
            val isCurrentPage = (index == _uiState.value.currentPage)
            val intervalMs = curAppPrefs.enhancementIntervalMs.toLong().coerceAtLeast(0L)
            if (pref.enhancementType != EnhancementType.NONE) {
                val waitMs = if (isCurrentPage) intervalMs else maxOf(intervalMs + 160L, 180L)
                if (waitMs > 0L) delay(waitMs)
            }

            _pageStates.update { map ->
                map + (index to RenderedPageState(
                    originalBitmap = rawBmp,
                    displayBitmap = rawBmp,
                    isEnhancing = true,
                    enhancementTelemetry = if (pref.enhancementType == EnhancementType.NONE) {
                        "正在普通插值 (${pref.plainScaleAlgorithm.shortLabel})..."
                    } else {
                        "正在执行 ${pref.enhancementType.badge} 离线推理..."
                    }
                ))
            }

            val result: EnhancedPageResult = enhancerManager.enhance(
                cacheKey = "${mangaId}_p${index}_crop${pref.cropWhiteMargins}_pdf${pref.pdfRenderQuality.name}",
                source = rawBmp,
                type = pref.enhancementType,
                plainScaleAlgorithm = pref.plainScaleAlgorithm,
                waifu2xPreset = pref.waifu2xPreset,
                anime4kMode = pref.anime4kMode,
                anime4kThinLines = pref.anime4kThinLines,
                anime4kDarkenLines = pref.anime4kDarkenLines,
                degradePolicy = curAppPrefs.performanceDegradePolicy,
                customModelPath = curAppPrefs.customWaifu2xModelPath,
                customModelName = curAppPrefs.customWaifu2xModelName
            )

            val shortMode = when (pref.enhancementType) {
                EnhancementType.NONE -> "普通·${pref.plainScaleAlgorithm.shortLabel}"
                EnhancementType.ANIME4K -> "A4K(${pref.anime4kMode.stage1}+${pref.anime4kMode.stage2}${if (pref.anime4kMode.isHighQuality) "+HQ" else ""})"
                EnhancementType.WAIFU2X -> "W2X"
            }

            _pageStates.update { map ->
                map + (index to RenderedPageState(
                    originalBitmap = rawBmp,
                    displayBitmap = result.bitmap,
                    isEnhancing = false,
                    enhancementTelemetry = "$shortMode ${result.outputWidth}×${result.outputHeight} · ${result.elapsedMs}ms · ${result.backendLabel}"
                ))
            }
        }
    }

    fun onPageChanged(newPage: Int) {
        val total = _uiState.value.totalPages
        if (total <= 0) return
        val clamped = newPage.coerceIn(0, total - 1)
        if (_uiState.value.currentPage != clamped) {
            _uiState.update { it.copy(currentPage = clamped) }
            // Cancel stale enhancement jobs for pages far from the active viewport
            val staleKeys = enhanceJobs.keys.filter { abs(it - clamped) > 2 }
            staleKeys.forEach { k ->
                enhanceJobs.remove(k)?.cancel()
            }
            viewModelScope.launch {
                repository.updateReadProgress(mangaId, clamped, total)
            }
        }
        requestPage(clamped, warmNextAfterLoad = true)
    }

    fun flushProgressOnExit() {
        val s = _uiState.value
        if (s.totalPages > 0 && !s.isInitializing) {
            repository.flushReadProgressAsync(mangaId, s.currentPage, s.totalPages)
        }
    }

    fun toggleHud(force: Boolean? = null) {
        _uiState.update { it.copy(showHud = force ?: !it.showHud) }
    }

    fun toggleSplitCompare() {
        _uiState.update {
            val next = !it.splitCompareEnabled
            it.copy(
                splitCompareEnabled = next,
                quickFeedbackToast = if (next) "已开启画质对比分屏" else "已关闭对比分屏"
            )
        }
    }

    fun toggleOrientationLock() {
        _uiState.update {
            val next = !it.orientationLocked
            it.copy(
                orientationLocked = next,
                quickFeedbackToast = if (next) "已锁定当前屏幕方向" else "已解锁屏幕方向"
            )
        }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(quickFeedbackToast = msg) }
    }

    fun clearToast() {
        _uiState.update { it.copy(quickFeedbackToast = null) }
    }

    fun updatePreference(transform: (MangaPreferenceEntity) -> MangaPreferenceEntity) {
        val current = _uiState.value.preference ?: return
        val updated = transform(current)
        val pdfQualityChanged = updated.pdfRenderQuality != current.pdfRenderQuality
        val needReEnhance = updated.enhancementType != current.enhancementType ||
            updated.plainScaleAlgorithm != current.plainScaleAlgorithm ||
            updated.waifu2xPreset != current.waifu2xPreset ||
            updated.waifu2xNoiseLevel != current.waifu2xNoiseLevel ||
            updated.waifu2xScale != current.waifu2xScale ||
            updated.anime4kMode != current.anime4kMode ||
            updated.anime4kThinLines != current.anime4kThinLines ||
            updated.anime4kDarkenLines != current.anime4kDarkenLines ||
            updated.cropWhiteMargins != current.cropWhiteMargins ||
            pdfQualityChanged

        val needReloadSession = updated.networkLoadMode != current.networkLoadMode

        _uiState.update { it.copy(preference = updated) }
        viewModelScope.launch {
            repository.saveMangaPreference(updated)
            if (needReloadSession) {
                openMangaSession(updated.networkLoadMode, preserveCurrentPage = true)
            } else if (needReEnhance) {
                enhanceJobs.values.forEach { it.cancel() }
                enhanceJobs.clear()
                if (pdfQualityChanged) {
                    session?.updatePdfQuality(updated.pdfRenderQuality)
                }
                if (updated.cropWhiteMargins != current.cropWhiteMargins || pdfQualityChanged) {
                    rawBitmapCache.evictAll()
                }
                _pageStates.value = emptyMap()
                requestPage(_uiState.value.currentPage)
                requestPage(_uiState.value.currentPage + 1)
            }
        }
    }

    fun updateEnhancementBehavior(
        transitionEnabled: Boolean? = null,
        intervalMs: Int? = null,
        degradePolicy: PerformanceDegradePolicy? = null
    ) {
        viewModelScope.launch {
            val prevPolicy = appPreferences.value.performanceDegradePolicy
            repository.updateAppPreferences { cur ->
                cur.copy(
                    enhancementTransitionEnabled = transitionEnabled ?: cur.enhancementTransitionEnabled,
                    enhancementIntervalMs = (intervalMs ?: cur.enhancementIntervalMs).coerceIn(0, 1500),
                    performanceDegradePolicy = degradePolicy ?: cur.performanceDegradePolicy
                )
            }
            if (degradePolicy != null && degradePolicy != prevPolicy) {
                enhanceJobs.values.forEach { it.cancel() }
                enhanceJobs.clear()
                _pageStates.value = emptyMap()
                requestPage(_uiState.value.currentPage)
                requestPage(_uiState.value.currentPage + 1)
            }
        }
    }

    fun updatePageTurnSettings(
        enabled: Boolean? = null,
        style: PageTurnStyle? = null,
        durationMs: Int? = null
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences { cur ->
                cur.copy(
                    pageTurnAnimation = enabled ?: cur.pageTurnAnimation,
                    pageTurnStyle = style ?: cur.pageTurnStyle,
                    pageTurnDurationMs = (durationMs ?: cur.pageTurnDurationMs).coerceIn(100, 700)
                )
            }
        }
    }

    fun evaluateRuntimeProfile(): EnhancementRuntimeProfile {
        return enhancerManager.evaluateRuntimeProfile(appPreferences.value.performanceDegradePolicy)
    }

    fun cycleReadingMode() {
        val modes = ReadingMode.entries
        val cur = _uiState.value.preference?.readingMode ?: ReadingMode.PAGED_RTL
        val next = modes[(cur.ordinal + 1) % modes.size]
        updatePreference { it.copy(readingMode = next) }
        showToast("已切换：${next.label}")
    }

    fun cycleEnhancement() {
        val types = EnhancementType.entries
        val cur = _uiState.value.preference?.enhancementType ?: EnhancementType.NONE
        val next = types[(cur.ordinal + 1) % types.size]
        updatePreference { it.copy(enhancementType = next) }
        showToast("画质增强：${next.label}")
    }

    fun cycleFitMode() {
        val fits = ScaleFitMode.entries
        val cur = _uiState.value.preference?.scaleFitMode ?: ScaleFitMode.FIT_SCREEN
        val next = fits[(cur.ordinal + 1) % fits.size]
        updatePreference { it.copy(scaleFitMode = next) }
        showToast("缩放模式：${next.label}")
    }

    fun toggleBookmarkCurrentPage() {
        val page = _uiState.value.currentPage
        updatePreference { pref ->
            val set = pref.bookmarkSet().toMutableSet()
            val added = if (page in set) {
                set.remove(page)
                false
            } else {
                set.add(page)
                true
            }
            showToast(if (added) "已收藏第 ${page + 1} 页书签" else "已移除第 ${page + 1} 页书签")
            pref.copy(bookmarksCsv = set.sorted().joinToString(","))
        }
    }

    fun removeBookmark(pageIndex: Int) {
        updatePreference { pref ->
            val set = pref.bookmarkSet().toMutableSet()
            set.remove(pageIndex)
            showToast("已移除第 ${pageIndex + 1} 页书签")
            pref.copy(bookmarksCsv = set.sorted().joinToString(","))
        }
    }

    fun toggleNightInvert() {
        updatePreference { pref ->
            val next = !pref.invertColors
            showToast(if (next) "已开启反色护眼" else "已关闭反色模式")
            pref.copy(invertColors = next)
        }
    }

    private suspend fun trimWhiteMargins(bmp: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = bmp.width
        val h = bmp.height
        if (w < 64 || h < 64) return@withContext bmp
        val step = 4
        var top = 0
        var bottom = h - 1
        var left = 0
        var right = w - 1

        fun isMarginPixel(px: Int): Boolean {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            return r > 240 && g > 240 && b > 240
        }

        while (top < h / 4) {
            var rowWhite = true
            var x = 0
            while (x < w) {
                if (!isMarginPixel(bmp.getPixel(x, top))) { rowWhite = false; break }
                x += step
            }
            if (!rowWhite) break
            top += 2
        }
        while (bottom > h * 3 / 4) {
            var rowWhite = true
            var x = 0
            while (x < w) {
                if (!isMarginPixel(bmp.getPixel(x, bottom))) { rowWhite = false; break }
                x += step
            }
            if (!rowWhite) break
            bottom -= 2
        }
        while (left < w / 5) {
            var colWhite = true
            var y = top
            while (y <= bottom) {
                if (!isMarginPixel(bmp.getPixel(left, y))) { colWhite = false; break }
                y += step
            }
            if (!colWhite) break
            left += 2
        }
        while (right > w * 4 / 5) {
            var colWhite = true
            var y = top
            while (y <= bottom) {
                if (!isMarginPixel(bmp.getPixel(right, y))) { colWhite = false; break }
                y += step
            }
            if (!colWhite) break
            right -= 2
        }

        val cw = (right - left + 1).coerceAtLeast(32)
        val ch = (bottom - top + 1).coerceAtLeast(32)
        if (cw < w - 12 || ch < h - 12) {
            Bitmap.createBitmap(bmp, left, top, cw, ch)
        } else {
            bmp
        }
    }

    override fun onCleared() {
        flushProgressOnExit()
        super.onCleared()
        animatedGifCache.evictAll()
        session?.close()
    }

    class Factory(
        private val mangaId: String,
        private val overrideLoadMode: NetworkLoadMode?,
        private val initialStartPage: Int? = null,
        private val repository: MangaRepository,
        private val enhancerManager: ImageEnhancerManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(mangaId, overrideLoadMode, initialStartPage, repository, enhancerManager) as T
        }
    }
}
