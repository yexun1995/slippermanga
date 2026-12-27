package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import com.example.ui.components.WrappingFlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.model.Anime4kMode
import com.example.data.model.EdgeSlideAction
import com.example.data.model.EnhancementType
import com.example.data.model.MangaFormat
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OrientationPolicy
import com.example.data.model.PageLayout
import com.example.data.model.PageTurnStyle
import com.example.data.model.PdfRenderQuality
import com.example.data.model.PerformanceDegradePolicy
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.ReaderAction
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.Waifu2xPreset
import com.example.ui.components.AnimatedDrawablePainter
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalConciseMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.localizedDesc
import com.example.ui.theme.localizedLabel
import com.example.ui.viewmodel.ReaderViewModel
import com.example.ui.viewmodel.RenderedPageState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onExit: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pageStates by viewModel.pageStates.collectAsStateWithLifecycle()
    val appPrefs by viewModel.appPreferences.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var showEnhancementSheet by remember { mutableStateOf(false) }
    var showReaderSettingsSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var activeZoom by remember { mutableFloatStateOf(1f) }
    var activePan by remember { mutableStateOf(Offset.Zero) }
    var splitRatio by remember { mutableFloatStateOf(0.5f) }
    var edgeSlideLabel by remember { mutableStateOf<String?>(null) }

    val pref = state.preference ?: MangaPreferenceEntity(mangaId = state.manga?.id.orEmpty())

    // Immersive fullscreen bar control
    DisposableEffect(state.showHud, appPrefs.keepScreenOn, state.orientationLocked, appPrefs.orientationPolicy) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (state.showHud) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            if (appPrefs.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val act = context as? Activity
            if (state.orientationLocked) {
                act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
            } else {
                act?.requestedOrientation = when (appPrefs.orientationPolicy) {
                    OrientationPolicy.SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    OrientationPolicy.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    OrientationPolicy.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }
        }
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Auto dismiss quick toast
    LaunchedEffect(state.quickFeedbackToast) {
        if (state.quickFeedbackToast != null) {
            delay(1800)
            viewModel.clearToast()
        }
    }

    BackHandler {
        if (showBookmarksSheet) {
            showBookmarksSheet = false
        } else if (showEnhancementSheet) {
            showEnhancementSheet = false
        } else if (showReaderSettingsSheet) {
            showReaderSettingsSheet = false
        } else if (state.showHud) {
            viewModel.toggleHud(false)
        } else {
            onExit()
        }
    }

    val isDoubleSpread = pref.pageLayout == PageLayout.DOUBLE_SPREAD && pref.readingMode != ReadingMode.WEBTOON_VERTICAL
    val separateCover = isDoubleSpread && appPrefs.dualPageSeparateCover && state.totalPages > 1
    val pagerCount = remember(state.totalPages, isDoubleSpread, separateCover) {
        when {
            state.totalPages <= 0 -> 0
            !isDoubleSpread -> state.totalPages
            separateCover -> 1 + ((state.totalPages - 1) + 1) / 2
            else -> (state.totalPages + 1) / 2
        }
    }
    fun pageToSlot(page: Int): Int {
        if (!isDoubleSpread) return page
        return if (separateCover) {
            if (page <= 0) 0 else 1 + (page - 1) / 2
        } else {
            page / 2
        }
    }
    fun slotToFirstPage(slot: Int): Int {
        if (!isDoubleSpread) return slot
        return if (separateCover) {
            if (slot <= 0) 0 else 1 + (slot - 1) * 2
        } else {
            slot * 2
        }
    }

    val pagerState = rememberPagerState(
        initialPage = pageToSlot(state.currentPage),
        pageCount = { pagerCount.coerceAtLeast(1) }
    )
    val webtoonListState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)

    // Guard so initial index 0 from the initializing frame NEVER overwrites resumed lastReadPage / startPage
    var initialPositionAligned by remember { mutableStateOf(false) }
    LaunchedEffect(state.isInitializing, state.totalPages, pref.readingMode, isDoubleSpread, separateCover) {
        if (state.isInitializing || state.totalPages <= 0 || state.errorMessage != null) {
            initialPositionAligned = false
            return@LaunchedEffect
        }
        val target = state.currentPage.coerceIn(0, state.totalPages - 1)
        if (pref.readingMode == ReadingMode.WEBTOON_VERTICAL) {
            if (webtoonListState.firstVisibleItemIndex != target) {
                webtoonListState.scrollToItem(target)
            }
        } else {
            val targetSlot = pageToSlot(target).coerceIn(0, (pagerCount - 1).coerceAtLeast(0))
            if (pagerState.currentPage != targetSlot) {
                pagerState.scrollToPage(targetSlot)
            }
        }
        initialPositionAligned = true
    }

    // Sync pager -> ViewModel (only after initial resume seek completes)
    LaunchedEffect(pagerState, initialPositionAligned, isDoubleSpread, separateCover, pref.readingMode) {
        if (initialPositionAligned && pref.readingMode != ReadingMode.WEBTOON_VERTICAL) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { slot ->
                    val actualPage = slotToFirstPage(slot)
                    viewModel.onPageChanged(actualPage)
                    if (isDoubleSpread && !(separateCover && slot == 0)) {
                        viewModel.requestPage(actualPage + 1)
                    }
                }
        }
    }

    // Sync webtoon -> ViewModel (only after initial resume seek completes)
    LaunchedEffect(webtoonListState, initialPositionAligned, pref.readingMode) {
        if (initialPositionAligned && pref.readingMode == ReadingMode.WEBTOON_VERTICAL) {
            snapshotFlow { webtoonListState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { idx ->
                    viewModel.onPageChanged(idx)
                }
        }
    }

    fun jumpToPage(target: Int) {
        val clamped = target.coerceIn(0, (state.totalPages - 1).coerceAtLeast(0))
        viewModel.onPageChanged(clamped)
        scope.launch {
            if (pref.readingMode == ReadingMode.WEBTOON_VERTICAL) {
                webtoonListState.scrollToItem(clamped)
            } else {
                val slot = pageToSlot(clamped)
                if (appPrefs.pageTurnAnimation) {
                    pagerState.animateScrollToPage(
                        page = slot,
                        animationSpec = tween(durationMillis = appPrefs.pageTurnDurationMs.coerceIn(100, 700))
                    )
                } else {
                    pagerState.scrollToPage(slot)
                }
            }
        }
    }

    fun executeAction(action: ReaderAction) {
        val step = if (isDoubleSpread) 2 else 1
        when (action) {
            ReaderAction.NONE -> Unit
            ReaderAction.NEXT_PAGE -> jumpToPage(state.currentPage + step)
            ReaderAction.PREV_PAGE -> jumpToPage(state.currentPage - step)
            ReaderAction.JUMP_FORWARD_5 -> jumpToPage(state.currentPage + 5)
            ReaderAction.JUMP_BACKWARD_5 -> jumpToPage(state.currentPage - 5)
            ReaderAction.TOGGLE_MENU -> viewModel.toggleHud()
            ReaderAction.TOGGLE_ENHANCEMENT -> viewModel.cycleEnhancement()
            ReaderAction.CYCLE_READING_MODE -> viewModel.cycleReadingMode()
            ReaderAction.TOGGLE_FIT_MODE -> viewModel.cycleFitMode()
            ReaderAction.ZOOM_TOGGLE -> {
                if (activeZoom > 1.1f) {
                    activeZoom = 1f
                    activePan = Offset.Zero
                } else {
                    activeZoom = 2.2f
                }
            }
            ReaderAction.TOGGLE_BOOKMARK -> viewModel.toggleBookmarkCurrentPage()
            ReaderAction.TOGGLE_NIGHT_INVERT -> viewModel.toggleNightInvert()
            ReaderAction.LOCK_ORIENTATION -> viewModel.toggleOrientationLock()
            ReaderAction.EXIT_READER -> onExit()
        }
    }

    val colorFilter = remember(pref.invertColors, pref.warmEyeCareAmount, pref.brightnessOverride) {
        buildReaderColorFilter(
            invert = pref.invertColors,
            warmAmount = pref.warmEyeCareAmount,
            brightness = if (pref.brightnessOverride > 0f) pref.brightnessOverride else 1f
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(appPrefs.readerBackground.colorHex))
            .onPreviewKeyEvent { ev ->
                if (appPrefs.gestureSettings.volumeKeysEnabled && ev.type == KeyEventType.KeyDown) {
                    val inv = appPrefs.gestureSettings.volumeKeysInverted
                    when (ev.key) {
                        Key.VolumeDown -> {
                            executeAction(if (inv) ReaderAction.PREV_PAGE else ReaderAction.NEXT_PAGE)
                            true
                        }
                        Key.VolumeUp -> {
                            executeAction(if (inv) ReaderAction.NEXT_PAGE else ReaderAction.PREV_PAGE)
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val gestureModifier = Modifier
            .fillMaxSize()
            .pointerInput(pref.readingMode, appPrefs.gestureSettings, state.currentPage, activeZoom) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        if (appPrefs.gestureSettings.doubleTapAction == ReaderAction.ZOOM_TOGGLE) {
                            if (activeZoom > 1.1f) {
                                activeZoom = 1f
                                activePan = Offset.Zero
                            } else {
                                activeZoom = 2.2f
                                activePan = Offset(
                                    (boxW / 2f - offset.x) * 0.8f,
                                    (boxH / 2f - offset.y) * 0.8f
                                )
                            }
                        } else {
                            executeAction(appPrefs.gestureSettings.doubleTapAction)
                        }
                    },
                    onLongPress = {
                        executeAction(appPrefs.gestureSettings.longPressAction)
                    },
                    onTap = { offset ->
                        val col = ((offset.x / boxW) * 3f).toInt().coerceIn(0, 2)
                        val row = ((offset.y / boxH) * 3f).toInt().coerceIn(0, 2)
                        val zoneIndex = row * 3 + col
                        val boundAction = appPrefs.gestureSettings.tapZones.getOrElse(zoneIndex) {
                            ReaderAction.TOGGLE_MENU
                        }
                        executeAction(boundAction)
                    }
                )
            }
            .pointerInput(appPrefs.gestureSettings) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var pointerCountMax = 1
                    var totalDrag = Offset.Zero
                    val startX = down.position.x
                    val isLeftEdge = startX < boxW * 0.12f
                    val isRightEdge = startX > boxW * 0.88f
                    var twoFingerHandled = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > pointerCountMax) pointerCountMax = pressed.size

                        if (pressed.size >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (abs(zoomChange - 1f) > 0.01f) {
                                activeZoom = (activeZoom * zoomChange).coerceIn(1f, 4f)
                                if (activeZoom <= 1.02f) {
                                    activeZoom = 1f
                                    activePan = Offset.Zero
                                } else {
                                    activePan += panChange
                                }
                                twoFingerHandled = true
                                pressed.forEach { it.consume() }
                            }
                        } else if (pressed.size == 1 && (isLeftEdge || isRightEdge)) {
                            val change = pressed.first()
                            val deltaY = change.position.y - change.previousPosition.y
                            totalDrag += Offset(0f, deltaY)
                            if (abs(totalDrag.y) > 24f) {
                                val edgeAction = if (isLeftEdge) {
                                    appPrefs.gestureSettings.leftEdgeSlideAction
                                } else {
                                    appPrefs.gestureSettings.rightEdgeSlideAction
                                }
                                when (edgeAction) {
                                    EdgeSlideAction.BRIGHTNESS -> {
                                        val cur = if (pref.brightnessOverride < 0f) 0.85f else pref.brightnessOverride
                                        val next = (cur - deltaY / boxH * 1.3f).coerceIn(0.15f, 1.0f)
                                        viewModel.updatePreference { it.copy(brightnessOverride = next) }
                                        edgeSlideLabel = "亮度 ${(next * 100).roundToInt()}%"
                                        change.consume()
                                    }
                                    EdgeSlideAction.ZOOM -> {
                                        activeZoom = (activeZoom - deltaY / boxH * 2.2f).coerceIn(1f, 4f)
                                        edgeSlideLabel = "缩放 ${String.format("%.1fx", activeZoom)}"
                                        change.consume()
                                    }
                                    EdgeSlideAction.PAGE_SCRUB -> {
                                        if (abs(totalDrag.y) > 65f) {
                                            val dir = if (totalDrag.y > 0) 1 else -1
                                            jumpToPage(state.currentPage + dir)
                                            totalDrag = Offset.Zero
                                        }
                                        change.consume()
                                    }
                                    EdgeSlideAction.NONE -> Unit
                                }
                            }
                        } else if (pressed.size == 1 && activeZoom > 1.05f) {
                            val change = pressed.first()
                            val delta = change.position - change.previousPosition
                            activePan += delta
                            change.consume()
                        }

                        if (pressed.isEmpty()) {
                            if (pointerCountMax >= 2 && !twoFingerHandled) {
                                executeAction(appPrefs.gestureSettings.twoFingerTapAction)
                            }
                            edgeSlideLabel = null
                            break
                        }
                    }
                }
            }

        // Main Reader Content Canvas
        when {
            state.isInitializing -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xEE13151C)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(state.initMessage, color = Color.White, style = MaterialTheme.typography.titleSmall)
                            state.downloadProgressFraction?.let { frac ->
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.width(220.dp)
                                )
                                Text("${(frac * 100).roundToInt()}%", fontFamily = MonoFontFamily, color = Color.White.copy(alpha = 0.8f))
                            }
                            if (pref.networkLoadMode == NetworkLoadMode.DOWNLOAD_FULL) {
                                OutlinedButton(onClick = {
                                    viewModel.updatePreference { it.copy(networkLoadMode = NetworkLoadMode.STREAM_PREFETCH) }
                                }) {
                                    Text("切换为边看边缓存模式", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
            state.errorMessage != null -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("无法打开漫画", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Text(state.errorMessage.orEmpty(), color = Color(0xFFFF8A8A), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onExit) { Text("返回书架", color = Color.White) }
                            Button(onClick = { viewModel.openMangaSession() }) { Text("重新加载") }
                        }
                    }
                }
            }
            pref.readingMode == ReadingMode.WEBTOON_VERTICAL -> {
                Box(
                    modifier = gestureModifier.graphicsLayer {
                        scaleX = activeZoom
                        scaleY = activeZoom
                        translationX = activePan.x
                        translationY = activePan.y
                    }
                ) {
                    LazyColumn(
                        state = webtoonListState,
                        userScrollEnabled = activeZoom <= 1.05f,
                        verticalArrangement = Arrangement.spacedBy(pref.pageGapDp.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.totalPages, key = { it }) { pageIndex ->
                            LaunchedEffect(pageIndex) { viewModel.requestPage(pageIndex) }
                            val pState = pageStates[pageIndex]
                            WebtoonMangaPage(
                                pageState = pState,
                                colorFilter = colorFilter,
                                splitCompare = state.splitCompareEnabled,
                                splitRatio = splitRatio,
                                transitionEnabled = appPrefs.enhancementTransitionEnabled
                            )
                        }
                    }
                }
            }
            else -> {
                // Paged Horizontal Reader (LTR or RTL)
                val isRtl = pref.readingMode == ReadingMode.PAGED_RTL
                val flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = if (appPrefs.pageTurnAnimation) {
                        tween(durationMillis = appPrefs.pageTurnDurationMs.coerceIn(100, 700))
                    } else {
                        snap()
                    }
                )
                Box(modifier = gestureModifier) {
                    HorizontalPager(
                        state = pagerState,
                        reverseLayout = isRtl,
                        userScrollEnabled = activeZoom <= 1.05f,
                        flingBehavior = flingBehavior,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = activeZoom
                                scaleY = activeZoom
                                translationX = activePan.x
                                translationY = activePan.y
                            }
                    ) { slotIndex ->
                        val pageTransitionModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (!appPrefs.pageTurnAnimation) return@graphicsLayer
                                val offset = ((pagerState.currentPage - slotIndex) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(-1f, 1f)
                                val absOffset = abs(offset)
                                val rtlSign = if (isRtl) -1f else 1f
                                when (appPrefs.pageTurnStyle) {
                                    PageTurnStyle.SLIDE -> Unit
                                    PageTurnStyle.CURL_TURN -> {
                                        cameraDistance = 14f * density
                                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                                        translationX = -rtlSign * offset * size.width * 0.25f
                                        rotationY = (if (isRtl) -1f else 1f) * offset * 28f
                                        val s = 1f - absOffset * 0.08f
                                        scaleX = s
                                        scaleY = s
                                        alpha = (1f - absOffset * 0.35f).coerceIn(0f, 1f)
                                    }
                                    PageTurnStyle.FADE -> {
                                        translationX = rtlSign * offset * size.width
                                        alpha = (1f - absOffset).coerceIn(0f, 1f)
                                    }
                                    PageTurnStyle.STACK_ZOOM -> {
                                        if (offset > 0f) {
                                            translationX = rtlSign * offset * size.width * 0.65f
                                            val s = 1f - offset * 0.12f
                                            scaleX = s
                                            scaleY = s
                                            alpha = (1f - offset * 0.45f).coerceIn(0f, 1f)
                                        }
                                    }
                                }
                            }
                        Box(modifier = pageTransitionModifier) {
                            if (isDoubleSpread && separateCover && slotIndex == 0) {
                            LaunchedEffect(0) { viewModel.requestPage(0) }
                            PagedMangaPage(
                                pageState = pageStates[0],
                                fitMode = pref.scaleFitMode,
                                colorFilter = colorFilter,
                                splitCompare = state.splitCompareEnabled,
                                splitRatio = splitRatio,
                                transitionEnabled = appPrefs.enhancementTransitionEnabled
                            )
                        } else if (isDoubleSpread) {
                            val firstIdx = slotToFirstPage(slotIndex)
                            val secondIdx = firstIdx + 1
                            LaunchedEffect(firstIdx) {
                                viewModel.requestPage(firstIdx)
                                viewModel.requestPage(secondIdx)
                            }
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val leftIdx = if (isRtl) secondIdx else firstIdx
                                val rightIdx = if (isRtl) firstIdx else secondIdx
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    if (leftIdx < state.totalPages) {
                                        PagedMangaPage(
                                            pageState = pageStates[leftIdx],
                                            fitMode = pref.scaleFitMode,
                                            colorFilter = colorFilter,
                                            splitCompare = state.splitCompareEnabled,
                                            splitRatio = splitRatio,
                                            transitionEnabled = appPrefs.enhancementTransitionEnabled
                                        )
                                    }
                                }
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    if (rightIdx < state.totalPages) {
                                        PagedMangaPage(
                                            pageState = pageStates[rightIdx],
                                            fitMode = pref.scaleFitMode,
                                            colorFilter = colorFilter,
                                            splitCompare = state.splitCompareEnabled,
                                            splitRatio = splitRatio,
                                            transitionEnabled = appPrefs.enhancementTransitionEnabled
                                        )
                                    }
                                }
                            }
                        } else {
                            LaunchedEffect(slotIndex) { viewModel.requestPage(slotIndex) }
                            PagedMangaPage(
                                pageState = pageStates[slotIndex],
                                fitMode = pref.scaleFitMode,
                                colorFilter = colorFilter,
                                splitCompare = state.splitCompareEnabled,
                                splitRatio = splitRatio,
                                transitionEnabled = appPrefs.enhancementTransitionEnabled
                            )
                        }
                        }
                    }
                }
            }
        }

        // Interactive Split-Compare Slider Handle when splitCompareEnabled
        if (state.splitCompareEnabled && !state.isInitializing && state.errorMessage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.pressed } ?: break
                                splitRatio = (ch.position.x / boxW).coerceIn(0.08f, 0.92f)
                                ch.consume()
                            }
                        }
                    }
            ) {
                val lineX = (boxW * splitRatio).roundToInt()
                Box(
                    modifier = Modifier
                        .padding(start = with(androidx.compose.ui.platform.LocalDensity.current) { lineX.toDp() })
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.secondary)
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 64.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = Color(0xCC0B0C10), shape = RoundedCornerShape(8.dp)) {
                        Text("← 原图", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    Surface(color = MaterialTheme.colorScheme.secondary, shape = RoundedCornerShape(8.dp)) {
                        Text("${pref.enhancementType.badge} 增强 →", color = Color.Black, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
        }

        // Subtle Immersive Status Overlay
        if (appPrefs.showReaderStatusOverlay && !state.showHud && !state.isInitializing && state.totalPages > 0) {
            val curPageState = pageStates[state.currentPage]
            val timeText = remember(state.currentPage) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            }
            Surface(
                color = Color(0x880B0C10),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (curPageState?.isAnimatedGif == true) {
                        Text(
                            text = "GIF",
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (pref.enhancementType != EnhancementType.NONE) {
                        Text(
                            text = if (curPageState?.isEnhancing == true) "${pref.enhancementType.badge}..." else pref.enhancementType.badge,
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${state.currentPage + 1}/${state.totalPages} · $timeText",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily
                    )
                }
            }
        }

        // Floating Quick Toast / Edge Slide Pill
        val toastToShow = edgeSlideLabel ?: state.quickFeedbackToast
        AnimatedVisibility(
            visible = toastToShow != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(20.dp)
        ) {
            Surface(
                color = Color(0xDD13151C),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
            ) {
                Text(
                    text = toastToShow.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Top Translucent HUD
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        AnimatedVisibility(
            visible = state.showHud,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color(0xE813151C),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(top = topInset + 4.dp, bottom = 10.dp, start = 8.dp, end = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onExit) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "退出阅读", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.manga?.title ?: "漫画阅读",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val telemetry = pageStates[state.currentPage]?.enhancementTelemetry
                            val isPdfBook = state.manga?.format == MangaFormat.PDF ||
                                state.manga?.remoteUriOrPath?.endsWith(".pdf", ignoreCase = true) == true
                            val defaultSub = if (isPdfBook) {
                                "PDF ${pref.pdfRenderQuality.shortLabel} · ${pref.readingMode.label}"
                            } else {
                                "${pref.readingMode.label} · ${pref.networkLoadMode.label}"
                            }
                            Text(
                                text = telemetry ?: defaultSub,
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val isBookmarked = state.currentPage in pref.bookmarkSet()
                        IconButton(
                            onClick = { viewModel.toggleBookmarkCurrentPage() },
                            modifier = Modifier.testTag("hud_toggle_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "添加或移除当前页书签",
                                tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else Color.White
                            )
                        }
                        IconButton(
                            onClick = { showBookmarksSheet = true },
                            modifier = Modifier.testTag("hud_bookmarks_list_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmarks,
                                contentDescription = "查看本书全部书签",
                                tint = if (pref.bookmarkSet().isNotEmpty()) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                        IconButton(onClick = { viewModel.toggleOrientationLock() }) {
                            Icon(
                                imageVector = if (state.orientationLocked) Icons.Default.ScreenLockRotation else Icons.Default.ScreenRotation,
                                contentDescription = "锁定方向",
                                tint = if (state.orientationLocked) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                }
            }
        }

        // Bottom Translucent HUD
        AnimatedVisibility(
            visible = state.showHud && state.totalPages > 0,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color(0xEB13151C),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = bottomInset + 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${state.currentPage + 1} / ${state.totalPages}",
                            color = Color.White,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = state.currentPage.toFloat(),
                            onValueChange = { jumpToPage(it.roundToInt()) },
                            valueRange = 0f..(state.totalPages - 1).coerceAtLeast(1).toFloat(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val bmCount = pref.bookmarkSet().size
                        HudQuickPill(
                            icon = Icons.AutoMirrored.Filled.ChromeReaderMode,
                            label = pref.readingMode.shortLabel,
                            highlighted = false,
                            onClick = { viewModel.cycleReadingMode() },
                            modifier = Modifier.testTag("hud_reading_mode_button")
                        )
                        HudQuickPill(
                            icon = Icons.Default.Bookmarks,
                            label = if (bmCount > 0) "书签($bmCount)" else "书签",
                            highlighted = bmCount > 0,
                            onClick = { showBookmarksSheet = true },
                            modifier = Modifier.testTag("bottom_hud_bookmarks_button")
                        )
                        HudQuickPill(
                            icon = Icons.Default.AutoAwesome,
                            label = if (pref.enhancementType == EnhancementType.NONE) "增强" else pref.enhancementType.badge,
                            highlighted = pref.enhancementType != EnhancementType.NONE,
                            onClick = { showEnhancementSheet = true },
                            modifier = Modifier.testTag("hud_enhancement_button")
                        )
                        HudQuickPill(
                            icon = Icons.Default.Compare,
                            label = "对比",
                            highlighted = state.splitCompareEnabled,
                            onClick = { viewModel.toggleSplitCompare() },
                            modifier = Modifier.testTag("hud_compare_button")
                        )
                        HudQuickPill(
                            icon = Icons.Default.Tune,
                            label = "设置",
                            highlighted = false,
                            onClick = { showReaderSettingsSheet = true },
                            modifier = Modifier.testTag("hud_settings_button")
                        )
                    }
                }
            }
        }
    }

    // In-Reader Current Manga Bookmarks Sheet
    if (showBookmarksSheet) {
        val bookmarks = pref.bookmarkSet().sorted()
        val isCurrentBookmarked = state.currentPage in bookmarks
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("当前漫画书签 (${bookmarks.size})", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${state.manga?.title ?: "当前漫画"} · 第 ${state.currentPage + 1} / ${state.totalPages} 页",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Button(
                    onClick = { viewModel.toggleBookmarkCurrentPage() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_sheet_toggle_current_bookmark")
                ) {
                    Icon(
                        imageVector = if (isCurrentBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isCurrentBookmarked) "移除当前第 ${state.currentPage + 1} 页书签"
                        else "添加当前第 ${state.currentPage + 1} 页为书签"
                    )
                }

                if (bookmarks.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "本漫画暂无书签，点击上方按钮即可保存当前页码，方便随时跳转回看。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        bookmarks.forEach { pg ->
                            val isCurrent = (pg == state.currentPage)
                            val pct = if (state.totalPages > 0) ((pg + 1) * 100 / state.totalPages) else 0
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBookmarksSheet = false
                                        viewModel.toggleHud(false)
                                        jumpToPage(pg)
                                    }
                                    .testTag("reader_bookmark_item_$pg"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isCurrent) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bookmark,
                                            contentDescription = null,
                                            tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                        )
                                        Column {
                                            Text(
                                                text = "第 ${pg + 1} 页" + if (isCurrent) "（当前位置）" else "",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "进度 $pct% · 点击立即跳转",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeBookmark(pg) },
                                        modifier = Modifier.testTag("reader_bookmark_delete_$pg")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "删除此书签"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Enhancement Sheet: Plain Scaling vs Anime4K (GLSL) vs Waifu2x (CNN), saved per-manga in Room
    if (showEnhancementSheet) {
        val runtimeProfile = remember(appPrefs.performanceDegradePolicy) {
            viewModel.evaluateRuntimeProfile()
        }
        ModalBottomSheet(onDismissRequest = { showEnhancementSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("本地离线画质增强", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "100% 离线推理不上传 · 三路线互斥切换",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilterChip(
                        selected = state.splitCompareEnabled,
                        onClick = { viewModel.toggleSplitCompare() },
                        leadingIcon = { Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("分屏对比") }
                    )
                }

                // Mutually exclusive 3-way engine selector
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EnhancementType.entries) { type ->
                        FilterChip(
                            selected = pref.enhancementType == type,
                            onClick = { viewModel.updatePreference { it.copy(enhancementType = type) } },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("enhance_type_${type.name}")
                        )
                    }
                }

                when (pref.enhancementType) {
                    EnhancementType.NONE -> {
                        val strings = LocalAppStrings.current
                        val conciseMode = LocalConciseMode.current
                        Text(strings.plainScaleDefault, style = MaterialTheme.typography.titleSmall)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PlainScaleAlgorithm.entries.forEach { algo ->
                                val chipLabel = if (conciseMode) {
                                    algo.localizedLabel(strings)
                                } else {
                                    "${algo.localizedLabel(strings)} · ${algo.localizedDesc(strings)}"
                                }
                                FilterChip(
                                    selected = pref.plainScaleAlgorithm == algo,
                                    onClick = { viewModel.updatePreference { it.copy(plainScaleAlgorithm = algo) } },
                                    label = { Text(chipLabel) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("plain_algo_${algo.name}")
                                )
                            }
                        }
                    }

                    EnhancementType.ANIME4K -> {
                        val strings = LocalAppStrings.current
                        val conciseMode = LocalConciseMode.current
                        Text(strings.sectionAnime4k, style = MaterialTheme.typography.titleSmall)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Anime4kMode.entries.forEach { mode ->
                                val chipLabel = if (conciseMode) {
                                    mode.localizedLabel(strings)
                                } else {
                                    "${mode.localizedLabel(strings)} · ${mode.localizedDesc(strings)}"
                                }
                                FilterChip(
                                    selected = pref.anime4kMode == mode,
                                    onClick = { viewModel.updatePreference { it.copy(anime4kMode = mode) } },
                                    label = { Text(chipLabel) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("a4k_mode_${mode.name}")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.anime4kThinLines, style = MaterialTheme.typography.bodyLarge)
                                if (!conciseMode) {
                                    Text(strings.anime4kThinLinesDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = pref.anime4kThinLines,
                                onCheckedChange = { v -> viewModel.updatePreference { it.copy(anime4kThinLines = v) } },
                                modifier = Modifier.testTag("a4k_thin_lines_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.anime4kDarkenLines, style = MaterialTheme.typography.bodyLarge)
                                if (!conciseMode) {
                                    Text(strings.anime4kDarkenLinesDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = pref.anime4kDarkenLines,
                                onCheckedChange = { v -> viewModel.updatePreference { it.copy(anime4kDarkenLines = v) } },
                                modifier = Modifier.testTag("a4k_darken_lines_switch")
                            )
                        }
                    }

                    EnhancementType.WAIFU2X -> {
                        val isPhoto = pref.waifu2xPreset.isPhoto
                        val curNoise = pref.waifu2xPreset.noiseLevel
                        Text("Waifu2x CNN 超分辨率模型（降噪 + 2× 亚像素超分）", style = MaterialTheme.typography.titleSmall)

                        // Quick Domain + Denoise Switch / Intensity Bar synced with the 10 presets
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !isPhoto,
                                onClick = {
                                    val target = Waifu2xPreset.entries.first { !it.isPhoto && it.noiseLevel == curNoise }
                                    viewModel.updatePreference {
                                        it.copy(waifu2xPreset = target, waifu2xNoiseLevel = target.noiseLevel ?: 0, waifu2xScale = target.scale)
                                    }
                                },
                                label = { Text("漫画线稿模型") }
                            )
                            FilterChip(
                                selected = isPhoto,
                                onClick = {
                                    val target = Waifu2xPreset.entries.first { it.isPhoto && it.noiseLevel == curNoise }
                                    viewModel.updatePreference {
                                        it.copy(waifu2xPreset = target, waifu2xNoiseLevel = target.noiseLevel ?: 0, waifu2xScale = target.scale)
                                    }
                                },
                                label = { Text("照片/全彩模型") }
                            )
                        }

                        Text("降噪开关与强度", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val levels: List<Pair<Int?, String>> = listOf(
                                null to "关闭降噪",
                                0 to "降噪0",
                                1 to "降噪1",
                                2 to "降噪2",
                                3 to "降噪3"
                            )
                            items(levels) { (lvl, lbl) ->
                                FilterChip(
                                    selected = curNoise == lvl,
                                    onClick = {
                                        val target = Waifu2xPreset.entries.first { it.isPhoto == isPhoto && it.noiseLevel == lvl }
                                        viewModel.updatePreference {
                                            it.copy(waifu2xPreset = target, waifu2xNoiseLevel = lvl ?: 0, waifu2xScale = target.scale)
                                        }
                                    },
                                    label = { Text(lbl) }
                                )
                            }
                        }

                        Text("全部 10 组预设权重快速选择", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        WrappingFlowRow(
                            horizontalSpacing = 6.dp,
                            verticalSpacing = 4.dp
                        ) {
                            Waifu2xPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = pref.waifu2xPreset == preset,
                                    onClick = {
                                        viewModel.updatePreference {
                                            it.copy(
                                                waifu2xPreset = preset,
                                                waifu2xNoiseLevel = preset.noiseLevel ?: 0,
                                                waifu2xScale = preset.scale
                                            )
                                        }
                                    },
                                    label = { Text(preset.label) },
                                    modifier = Modifier.testTag("w2x_preset_${preset.name}")
                                )
                            }
                        }
                        if (!appPrefs.customWaifu2xModelName.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "当前已挂载自定义模型权重：${appPrefs.customWaifu2xModelName}（可在设置中切换回内置权重）",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // Shared Enhancement UX & Performance Controls
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("画质增强过渡动画", style = MaterialTheme.typography.bodyLarge)
                                Text("原图就绪后平滑淡入切换为增强画质", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = appPrefs.enhancementTransitionEnabled,
                                onCheckedChange = { viewModel.updateEnhancementBehavior(transitionEnabled = it) },
                                modifier = Modifier.testTag("enhance_transition_switch")
                            )
                        }
                        Text(
                            text = "增强时间间隔防抖：${appPrefs.enhancementIntervalMs} ms",
                            style = MaterialTheme.typography.labelLarge
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(0, 150, 250, 400, 700)) { ms ->
                                FilterChip(
                                    selected = appPrefs.enhancementIntervalMs == ms,
                                    onClick = { viewModel.updateEnhancementBehavior(intervalMs = ms) },
                                    label = { Text(if (ms == 0) "0ms 立即" else "${ms}ms") }
                                )
                            }
                        }
                        Text("老旧/低端设备性能策略", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(PerformanceDegradePolicy.entries) { pol ->
                                FilterChip(
                                    selected = appPrefs.performanceDegradePolicy == pol,
                                    onClick = { viewModel.updateEnhancementBehavior(degradePolicy = pol) },
                                    label = { Text(pol.label) }
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val telemetry = pageStates[state.currentPage]?.enhancementTelemetry ?: "等待页面渲染..."
                        Text(
                            text = "渲染管线：$telemetry",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily
                        )
                        Text(
                            text = "硬件档位：RAM ${runtimeProfile.totalRamMb}MB · ${runtimeProfile.cpuCores}核 · 上限 ${runtimeProfile.maxOutputDim}px" +
                                (runtimeProfile.degradeReason?.let { " · $it" } ?: " · 全速模式"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Per-Manga Reading Preferences Sheet
    if (showReaderSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showReaderSettingsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("单本漫画偏好设置 (自动保存至数据库)", style = MaterialTheme.typography.titleLarge)

                Text("阅读方向与滚动模式", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReadingMode.entries) { mode ->
                        FilterChip(
                            selected = pref.readingMode == mode,
                            onClick = { viewModel.updatePreference { it.copy(readingMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Text("单/双页排版", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PageLayout.entries) { layout ->
                        FilterChip(
                            selected = pref.pageLayout == layout,
                            onClick = { viewModel.updatePreference { it.copy(pageLayout = layout) } },
                            label = { Text(layout.label) }
                        )
                    }
                }

                Text("画面缩放适应", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ScaleFitMode.entries) { fit ->
                        FilterChip(
                            selected = pref.scaleFitMode == fit,
                            onClick = { viewModel.updatePreference { it.copy(scaleFitMode = fit) } },
                            label = { Text(fit.label) }
                        )
                    }
                }

                val isPdfBook = state.manga?.format == MangaFormat.PDF ||
                    state.manga?.remoteUriOrPath?.endsWith(".pdf", ignoreCase = true) == true
                if (isPdfBook) {
                    Text("PDF 渲染清晰度模式 (实时重新渲染)", style = MaterialTheme.typography.titleSmall)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PdfRenderQuality.entries.forEach { q ->
                            FilterChip(
                                selected = pref.pdfRenderQuality == q,
                                onClick = {
                                    viewModel.updatePreference { it.copy(pdfRenderQuality = q) }
                                    viewModel.showToast("已切换 PDF ${q.label}")
                                },
                                label = { Text("${q.label} · ${q.description}") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reader_pdf_quality_${q.name}")
                            )
                        }
                    }
                }

                Text("网络加载方式", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NetworkLoadMode.entries.forEach { mode ->
                        FilterChip(
                            selected = pref.networkLoadMode == mode,
                            onClick = { viewModel.updatePreference { it.copy(networkLoadMode = mode) } },
                            label = { Text(mode.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("自动裁切白色扫描白边")
                    Switch(
                        checked = pref.cropWhiteMargins,
                        onCheckedChange = { c -> viewModel.updatePreference { it.copy(cropWhiteMargins = c) } }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("反色夜间阅读模式")
                    Switch(
                        checked = pref.invertColors,
                        onCheckedChange = { inv -> viewModel.updatePreference { it.copy(invertColors = inv) } }
                    )
                }

                Text("护眼暖色滤镜 (${(pref.warmEyeCareAmount * 100).roundToInt()}%)", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = pref.warmEyeCareAmount,
                    onValueChange = { w -> viewModel.updatePreference { it.copy(warmEyeCareAmount = w) } },
                    valueRange = 0f..0.45f
                )

                if (pref.readingMode == ReadingMode.WEBTOON_VERTICAL) {
                    Text("条漫卷轴页间距 (${pref.pageGapDp} dp)", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = pref.pageGapDp.toFloat(),
                        onValueChange = { g -> viewModel.updatePreference { it.copy(pageGapDp = g.roundToInt()) } },
                        valueRange = 0f..24f
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("翻页过渡动画")
                        Switch(
                            checked = appPrefs.pageTurnAnimation,
                            onCheckedChange = { enabled -> viewModel.updatePageTurnSettings(enabled = enabled) }
                        )
                    }
                    if (appPrefs.pageTurnAnimation) {
                        Text("翻页风格", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PageTurnStyle.entries) { style ->
                                FilterChip(
                                    selected = appPrefs.pageTurnStyle == style,
                                    onClick = { viewModel.updatePageTurnSettings(style = style) },
                                    label = { Text(style.label) }
                                )
                            }
                        }
                        Text("翻页动画速度 (${appPrefs.pageTurnDurationMs} ms)", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = appPrefs.pageTurnDurationMs.toFloat(),
                            onValueChange = { ms -> viewModel.updatePageTurnSettings(durationMs = ms.roundToInt()) },
                            valueRange = 120f..600f
                        )
                    }
                }

                val bookmarks = pref.bookmarkSet()
                if (bookmarks.isNotEmpty()) {
                    Text("本书书签 (点击跳转)", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bookmarks.toList()) { pg ->
                            FilterChip(
                                selected = pg == state.currentPage,
                                onClick = {
                                    showReaderSettingsSheet = false
                                    jumpToPage(pg)
                                },
                                label = { Text("第 ${pg + 1} 页") }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PagedMangaPage(
    pageState: RenderedPageState?,
    fitMode: ScaleFitMode,
    colorFilter: ColorFilter?,
    splitCompare: Boolean,
    splitRatio: Float,
    transitionEnabled: Boolean
) {
    val contentScale = when (fitMode) {
        ScaleFitMode.FIT_SCREEN -> ContentScale.Fit
        ScaleFitMode.FIT_WIDTH -> ContentScale.FillWidth
        ScaleFitMode.FIT_HEIGHT -> ContentScale.FillHeight
        ScaleFitMode.ORIGINAL -> ContentScale.None
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val animatedDrawable = pageState?.animatedDrawable
        val bmp = pageState?.displayBitmap
        val orig = pageState?.originalBitmap
        if (animatedDrawable != null) {
            val painter = remember(animatedDrawable, pageState.animatedWidth, pageState.animatedHeight) {
                AnimatedDrawablePainter(
                    drawable = animatedDrawable,
                    fallbackWidth = pageState.animatedWidth,
                    fallbackHeight = pageState.animatedHeight
                )
            }
            Image(
                painter = painter,
                contentDescription = "GIF 动图页面",
                contentScale = contentScale,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else if (bmp != null) {
            if (splitCompare && orig != null && orig !== bmp) {
                SplitCompareBitmapView(
                    original = orig,
                    enhanced = bmp,
                    splitRatio = splitRatio,
                    contentScale = contentScale,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (transitionEnabled) {
                Crossfade(
                    targetState = bmp,
                    animationSpec = tween(durationMillis = 260),
                    label = "paged_enhance_crossfade"
                ) { targetBmp ->
                    Image(
                        bitmap = targetBmp.asImageBitmap(),
                        contentDescription = "漫画页面",
                        contentScale = contentScale,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "漫画页面",
                    contentScale = contentScale,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun WebtoonMangaPage(
    pageState: RenderedPageState?,
    colorFilter: ColorFilter?,
    splitCompare: Boolean,
    splitRatio: Float,
    transitionEnabled: Boolean
) {
    val animatedDrawable = pageState?.animatedDrawable
    val bmp = pageState?.displayBitmap
    val orig = pageState?.originalBitmap
    if (animatedDrawable != null) {
        val w = pageState.animatedWidth.takeIf { it > 0 } ?: animatedDrawable.intrinsicWidth.coerceAtLeast(1)
        val h = pageState.animatedHeight.takeIf { it > 0 } ?: animatedDrawable.intrinsicHeight.coerceAtLeast(1)
        val aspect = (w.toFloat() / h.coerceAtLeast(1)).coerceIn(0.25f, 3.0f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
        ) {
            val painter = remember(animatedDrawable, w, h) {
                AnimatedDrawablePainter(
                    drawable = animatedDrawable,
                    fallbackWidth = w,
                    fallbackHeight = h
                )
            }
            Image(
                painter = painter,
                contentDescription = "条漫 GIF 动图页面",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else if (bmp != null) {
        val aspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.25f, 3.0f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
        ) {
            if (splitCompare && orig != null && orig !== bmp) {
                SplitCompareBitmapView(
                    original = orig,
                    enhanced = bmp,
                    splitRatio = splitRatio,
                    contentScale = ContentScale.FillWidth,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (transitionEnabled) {
                Crossfade(
                    targetState = bmp,
                    animationSpec = tween(durationMillis = 260),
                    label = "webtoon_enhance_crossfade"
                ) { targetBmp ->
                    Image(
                        bitmap = targetBmp.asImageBitmap(),
                        contentDescription = "条漫页面",
                        contentScale = ContentScale.FillWidth,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "条漫页面",
                    contentScale = ContentScale.FillWidth,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun SplitCompareBitmapView(
    original: Bitmap,
    enhanced: Bitmap,
    splitRatio: Float,
    contentScale: ContentScale,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.clipToBounds()) {
        Image(
            bitmap = enhanced.asImageBitmap(),
            contentDescription = "增强画质",
            contentScale = contentScale,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(splitRatio)
                .clipToBounds()
        ) {
            Image(
                bitmap = original.asImageBitmap(),
                contentDescription = "原图",
                contentScale = contentScale,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun HudQuickPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (highlighted) MaterialTheme.colorScheme.primary else Color(0xFF252A38),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun buildReaderColorFilter(
    invert: Boolean,
    warmAmount: Float,
    brightness: Float
): ColorFilter? {
    if (!invert && warmAmount <= 0.01f && abs(brightness - 1f) <= 0.01f) return null
    val m = if (invert) {
        ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    } else {
        ColorMatrix()
    }
    val bScale = brightness.coerceIn(0.15f, 1f)
    val blueScale = (1f - warmAmount).coerceIn(0.45f, 1f) * bScale
    val greenScale = (1f - warmAmount * 0.3f).coerceIn(0.7f, 1f) * bScale
    val tone = ColorMatrix().apply {
        setToScale(bScale, greenScale, blueScale, 1f)
    }
    m.timesAssign(tone)
    return ColorFilter.colorMatrix(m)
}
