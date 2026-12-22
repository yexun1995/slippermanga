package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import com.example.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.util.AbiInfoHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.backup.BackupDataSelection
import com.example.data.cache.CacheManager
import com.example.data.cache.CacheStats
import com.example.data.model.Anime4kMode
import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.data.model.DirectorySortOrder
import com.example.data.model.EdgeSlideAction
import com.example.data.model.EnhancementType
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpenSourceLicenseRegistry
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
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.tokensForPreset
import com.example.ui.viewmodel.PendingBackupImport
import com.example.ui.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsPage(val title: String) {
    ROOT("设置"),
    APPEARANCE_DIRECTORY("外观与目录浏览"),
    READER_GENERAL("阅读器常规设置"),
    ENHANCEMENT_COLOR("画质增强与色彩渲染"),
    GESTURES_CONTROLS("触控热区与快捷手势"),
    NETWORK_CACHE("网络加载与缓存管理"),
    ADVANCED("高级"),
    ABOUT("关于拖鞋漫画"),
    OPEN_SOURCE_LICENSES("第三方开源许可")
}

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    cacheStats: CacheStats,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    var currentPage by remember { mutableStateOf(SettingsPage.ROOT) }

    val readingProgressCount by viewModel.readingProgressCount.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImportBackup.collectAsStateWithLifecycle()

    fun navigateUp() {
        currentPage = when (currentPage) {
            SettingsPage.OPEN_SOURCE_LICENSES -> SettingsPage.ABOUT
            else -> SettingsPage.ROOT
        }
    }

    BackHandler(enabled = currentPage != SettingsPage.ROOT) {
        navigateUp()
    }

    Column(modifier = modifier.fillMaxSize()) {
        UnifiedTopBar(
            title = currentPage.title,
            onBack = if (currentPage != SettingsPage.ROOT) ::navigateUp else null,
            backContentDescription = "返回上一页",
            backTestTag = "settings_back_button"
        )

        AnimatedContent(
            targetState = currentPage,
            label = "settings_nav"
        ) { page ->
            when (page) {
                SettingsPage.ROOT -> SettingsRootMenu(
                    preferences = preferences,
                    cacheStats = cacheStats,
                    onSelectPage = { currentPage = it }
                )
                SettingsPage.APPEARANCE_DIRECTORY -> AppearanceAndDirectorySettingsPage(
                    preferences = preferences,
                    viewModel = viewModel
                )
                SettingsPage.READER_GENERAL -> ReaderGeneralSettingsPage(
                    preferences = preferences,
                    readingProgressCount = readingProgressCount,
                    viewModel = viewModel
                )
                SettingsPage.ENHANCEMENT_COLOR -> EnhancementAndColorSettingsPage(
                    preferences = preferences,
                    viewModel = viewModel
                )
                SettingsPage.GESTURES_CONTROLS -> GesturesAndControlsSettingsPage(
                    preferences = preferences,
                    viewModel = viewModel
                )
                SettingsPage.NETWORK_CACHE -> NetworkAndCacheSettingsPage(
                    preferences = preferences,
                    cacheStats = cacheStats,
                    readingProgressCount = readingProgressCount,
                    viewModel = viewModel
                )
                SettingsPage.ADVANCED -> AdvancedSettingsPage(
                    preferences = preferences,
                    isBackupBusy = isBackupBusy,
                    pendingImport = pendingImport,
                    viewModel = viewModel
                )
                SettingsPage.ABOUT -> AboutSettingsPage(
                    onOpenLicenses = { currentPage = SettingsPage.OPEN_SOURCE_LICENSES }
                )
                SettingsPage.OPEN_SOURCE_LICENSES -> ThirdPartyLicensesPage()
            }
        }
    }
}

@Composable
private fun SettingsRootMenu(
    preferences: AppPreferences,
    cacheStats: CacheStats,
    onSelectPage: (SettingsPage) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SettingsMenuCategoryItem(
                title = "外观与目录浏览",
                subtitle = "${preferences.themeMode.label} · 书架：${preferences.bookshelfMode.label} · 保持上次目录：${if (preferences.rememberLastDirectory) "开" else "关"}",
                icon = Icons.Default.Palette,
                onClick = { onSelectPage(SettingsPage.APPEARANCE_DIRECTORY) },
                modifier = Modifier.testTag("settings_cat_appearance")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = "阅读器常规设置",
                subtitle = "${preferences.defaultReadingMode.label} · ${preferences.defaultPageLayout.label} · ${preferences.readerBackground.label}",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                onClick = { onSelectPage(SettingsPage.READER_GENERAL) },
                modifier = Modifier.testTag("settings_cat_reader")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = "画质增强与色彩渲染",
                subtitle = "${preferences.defaultEnhancementType.label} · Waifu2x L${preferences.defaultWaifu2xNoise} · ${preferences.anime4kLabelShort()}",
                icon = Icons.Default.AutoAwesome,
                onClick = { onSelectPage(SettingsPage.ENHANCEMENT_COLOR) },
                modifier = Modifier.testTag("settings_cat_enhancement")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = "触控热区与快捷手势",
                subtitle = "方案：${preferences.gestureSettings.presetName} · 音量键翻页：${if (preferences.gestureSettings.volumeKeysEnabled) "开" else "关"}",
                icon = Icons.Default.TouchApp,
                onClick = { onSelectPage(SettingsPage.GESTURES_CONTROLS) },
                modifier = Modifier.testTag("settings_cat_gestures")
            )
        }
        item {
            val limitLabel = if (preferences.maxCacheSizeMb <= 0) "不限" else "${preferences.maxCacheSizeMb} MB"
            SettingsMenuCategoryItem(
                title = "网络加载与缓存管理",
                subtitle = "${preferences.defaultNetworkLoadMode.label} · 占用 ${CacheManager.formatBytes(cacheStats.totalBytes)} / $limitLabel",
                icon = Icons.Default.CloudQueue,
                onClick = { onSelectPage(SettingsPage.NETWORK_CACHE) },
                modifier = Modifier.testTag("settings_cat_network_cache")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = "高级",
                subtitle = "数据导出与导入 (.zip)、目录进度与主题偏好备份",
                icon = Icons.Default.Tune,
                onClick = { onSelectPage(SettingsPage.ADVANCED) },
                modifier = Modifier.testTag("settings_cat_advanced")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = "关于拖鞋漫画",
                subtitle = "版本 ${BuildConfig.VERSION_NAME} · 本地目录、局域网协议与离线着色说明",
                icon = Icons.Default.Info,
                onClick = { onSelectPage(SettingsPage.ABOUT) },
                modifier = Modifier.testTag("settings_cat_about")
            )
        }
    }
}

private fun AppPreferences.anime4kLabelShort(): String =
    defaultAnime4kMode.label.substringBefore(" ·")

@Composable
private fun SettingsMenuCategoryItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UnifiedRoundedSquareIcon(icon = icon)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppearanceAndDirectorySettingsPage(
    preferences: AppPreferences,
    viewModel: SettingsViewModel
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("界面外观") {
                Text("主题模式", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemeMode.entries) { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { viewModel.updateAppearanceAndDirectory(themeMode = mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                if (preferences.themeMode == ThemeMode.DARK || preferences.themeMode == ThemeMode.SYSTEM) {
                    SwitchPreferenceRow(
                        title = "深色时启用 OLED 纯黑背景",
                        subtitle = "将深色页面背景与底栏纯黑化 (#000000)，节省 AMOLED 屏幕功耗",
                        checked = preferences.oledPureBlack,
                        onCheckedChange = { viewModel.updateAppearanceAndDirectory(oledPureBlack = it) },
                        modifier = Modifier.testTag("switch_oled_pure_black")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("配色主题", style = MaterialTheme.typography.labelLarge)
                val isDarkPreview = preferences.themeMode == ThemeMode.DARK || preferences.themeMode == ThemeMode.AMOLED
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemePreset.entries) { preset ->
                        val tokens = remember(preset, isDarkPreview) {
                            tokensForPreset(preset, darkTheme = isDarkPreview, oledPureBlack = false)
                        }
                        FilterChip(
                            selected = preferences.themePreset == preset,
                            onClick = { viewModel.updateAppearanceAndDirectory(themePreset = preset) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(tokens.primary)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("theme_preset_${preset.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("书架模式", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    BookshelfMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.bookshelfMode == mode,
                            onClick = { viewModel.updateAppearanceAndDirectory(bookshelfMode = mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bookshelf_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("书架封面网格列数", style = MaterialTheme.typography.labelLarge)
                val gridOpts = listOf(0 to "自适应", 2 to "2 列", 3 to "3 列", 4 to "4 列")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(gridOpts) { (cols, label) ->
                        FilterChip(
                            selected = preferences.libraryGridColumns == cols,
                            onClick = { viewModel.updateAppearanceAndDirectory(gridColumns = cols) },
                            label = { Text(label) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = "显示书架顶部推荐区域",
                    subtitle = "关闭后可隐藏书架顶部的最近阅读卡片区域，展示更多封面网格",
                    checked = preferences.showLibraryHeroBanner,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(showLibraryHeroBanner = it) },
                    modifier = Modifier.testTag("switch_show_library_hero_banner")
                )
                if (preferences.showLibraryHeroBanner) {
                    SwitchPreferenceRow(
                        title = "顶部背景跟随最近阅读漫画封面",
                        subtitle = "关闭后隐藏顶部卡片背景图片，仅保留纯色渐变卡片",
                        checked = preferences.showLibraryHeroImage,
                        onCheckedChange = { viewModel.updateAppearanceAndDirectory(showLibraryHeroImage = it) },
                        modifier = Modifier.testTag("switch_show_library_hero_image")
                    )
                }
            }
        }

        item {
            SettingsGroupCard("目录浏览与文件管理") {
                SwitchPreferenceRow(
                    title = "每次启动保持上次访问的文件目录位置",
                    subtitle = "开启后重新打开软件时，目录浏览将自动恢复到上次停留的文件夹",
                    checked = preferences.rememberLastDirectory,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(rememberLastDirectory = it) },
                    modifier = Modifier.testTag("switch_remember_last_directory")
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("目录文件排序方式", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DirectorySortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = preferences.directorySortOrder == order,
                            onClick = { viewModel.updateAppearanceAndDirectory(sortOrder = order) },
                            label = { Text(order.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("LANraragi 书库独立排序方式", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LanraragiSortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = preferences.lanraragiSortOrder == order,
                            onClick = { viewModel.updateAppearanceAndDirectory(lanraragiSortOrder = order) },
                            label = { Text(order.label) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lanraragi_sort_${order.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = "此排序设置仅作用于 LANraragi 书库，与常规目录排序相互独立。注：LANraragi 官方接口未记录全站访问热度/点击量，暂不支持「热门」排序。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = "显示隐藏文件 (以 . 开头)",
                    subtitle = "默认过滤系统隐藏文件与缩略图缓存目录",
                    checked = preferences.showHiddenFiles,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(showHiddenFiles = it) }
                )
                SwitchPreferenceRow(
                    title = "浏览或打开时自动生成并缓存本地封面",
                    subtitle = "不预先全盘遍历网络目录；在正常浏览或打开时自动提取首页保存至本地",
                    checked = preferences.autoGenerateCoversDefault,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(autoGenCovers = it) }
                )
            }
        }
    }
}

@Composable
private fun ReaderGeneralSettingsPage(
    preferences: AppPreferences,
    readingProgressCount: Int,
    viewModel: SettingsViewModel
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("翻页与排版默认值") {
                Text("默认阅读方向", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReadingMode.entries) { mode ->
                        FilterChip(
                            selected = preferences.defaultReadingMode == mode,
                            onClick = { viewModel.updateReaderDefaults(readingMode = mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Text("默认单双页排版", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PageLayout.entries) { layout ->
                        FilterChip(
                            selected = preferences.defaultPageLayout == layout,
                            onClick = { viewModel.updateReaderDefaults(pageLayout = layout) },
                            label = { Text(layout.label) }
                        )
                    }
                }
                SwitchPreferenceRow(
                    title = "双页模式下首页（封面）单独显示",
                    subtitle = "避免封面与正文第 2 页错位拼合",
                    checked = preferences.dualPageSeparateCover,
                    onCheckedChange = { viewModel.updateReaderDefaults(dualPageSeparateCover = it) }
                )
                Text("默认画面缩放适应", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ScaleFitMode.entries) { fit ->
                        FilterChip(
                            selected = preferences.defaultScaleFitMode == fit,
                            onClick = { viewModel.updateReaderDefaults(scaleFitMode = fit) },
                            label = { Text(fit.label) }
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard("画布、方向与辅助") {
                Text("阅读画布背景色", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReaderBackground.entries) { bg ->
                        FilterChip(
                            selected = preferences.readerBackground == bg,
                            onClick = { viewModel.updateReaderDefaults(readerBackground = bg) },
                            label = { Text(bg.label) }
                        )
                    }
                }
                Text("默认屏幕方向策略", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OrientationPolicy.entries) { pol ->
                        FilterChip(
                            selected = preferences.orientationPolicy == pol,
                            onClick = { viewModel.updateReaderDefaults(orientationPolicy = pol) },
                            label = { Text(pol.label) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = "默认自动裁切扫描白边",
                    subtitle = "去除老旧扫描漫页面四周多余空白边框",
                    checked = preferences.defaultCropMargins,
                    onCheckedChange = { viewModel.updateReaderDefaults(defaultCropMargins = it) }
                )
                SwitchPreferenceRow(
                    title = "翻页平滑过渡动画",
                    subtitle = "关闭可实现零延迟瞬时切页",
                    checked = preferences.pageTurnAnimation,
                    onCheckedChange = { viewModel.updateReaderDefaults(pageAnim = it) },
                    modifier = Modifier.testTag("switch_page_turn_animation")
                )
                if (preferences.pageTurnAnimation) {
                    Text("翻页动画风格", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PageTurnStyle.entries) { style ->
                            FilterChip(
                                selected = preferences.pageTurnStyle == style,
                                onClick = { viewModel.updateReaderDefaults(pageTurnStyle = style) },
                                label = { Text(style.label) },
                                modifier = Modifier.testTag("page_turn_style_${style.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = preferences.pageTurnStyle.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "翻页动画速度（${preferences.pageTurnDurationMs} ms）",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = preferences.pageTurnDurationMs.toFloat(),
                        onValueChange = { viewModel.updateReaderDefaults(pageTurnDurationMs = it.roundToInt()) },
                        valueRange = 120f..600f,
                        modifier = Modifier.testTag("page_turn_duration_slider")
                    )
                    val speedPresets = listOf(150 to "极速 150ms", 280 to "标准 280ms", 450 to "舒缓 450ms")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(speedPresets) { (ms, label) ->
                            FilterChip(
                                selected = kotlin.math.abs(preferences.pageTurnDurationMs - ms) <= 15,
                                onClick = { viewModel.updateReaderDefaults(pageTurnDurationMs = ms) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("page_turn_speed_$ms")
                            )
                        }
                    }
                }
                SwitchPreferenceRow(
                    title = "阅读时保持屏幕常亮",
                    checked = preferences.keepScreenOn,
                    onCheckedChange = { viewModel.updateReaderDefaults(keepScreenOn = it) }
                )
                SwitchPreferenceRow(
                    title = "沉浸阅读底部极简状态角标",
                    subtitle = "在屏幕右下角显示页码、当前时间与超分状态",
                    checked = preferences.showReaderStatusOverlay,
                    onCheckedChange = { viewModel.updateReaderDefaults(showOverlay = it) }
                )
            }
        }

        item {
            SettingsGroupCard("PDF 漫画高清渲染引擎") {
                Text(
                    text = "针对图文/扫描类 PDF 漫画，使用打印级抗锯齿算法与高分辨率光栅化，防止小字与网点发糊：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PdfRenderQuality.entries.forEach { quality ->
                        FilterChip(
                            selected = preferences.defaultPdfQuality == quality,
                            onClick = { viewModel.updateReaderDefaults(pdfQuality = quality) },
                            label = { Text("${quality.label} · ${quality.description}") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_pdf_quality_${quality.name}")
                        )
                    }
                }
            }
        }

        item {
            ReadingProgressClearCard(
                readingProgressCount = readingProgressCount,
                onClearProgress = viewModel::clearAllReadingProgress
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnhancementAndColorSettingsPage(
    preferences: AppPreferences,
    viewModel: SettingsViewModel
) {
    val runtimeProfile = remember(preferences.performanceDegradePolicy) {
        viewModel.evaluateRuntimeProfile(preferences.performanceDegradePolicy)
    }
    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomWaifu2xModel(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("离线画质增强路线与默认引擎（互斥）") {
                Text("新漫画默认增强路线", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EnhancementType.entries) { type ->
                        FilterChip(
                            selected = preferences.defaultEnhancementType == type,
                            onClick = { viewModel.updateDefaultEnhancement(type) },
                            label = { Text(type.label) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("普通缩放默认插值（关闭增强时使用）", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlainScaleAlgorithm.entries.forEach { algo ->
                        FilterChip(
                            selected = preferences.defaultPlainScaleAlgorithm == algo,
                            onClick = { viewModel.updateDefaultPlainScale(algo) },
                            label = { Text("${algo.label} · ${algo.description}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard("路线 A：Anime4K GLSL 着色器预设") {
                Text(
                    "实时线条增强、去模糊与抗锯齿（非深度学习超分，延迟极低）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Anime4kMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.defaultAnime4kMode == mode,
                            onClick = { viewModel.updateDefaultAnime4k(mode = mode) },
                            label = { Text("${mode.label} · ${mode.description}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = "默认开启「细化线条」",
                    subtitle = "定向梯度收缩模糊边缘，让扫描线稿更利落",
                    checked = preferences.defaultAnime4kThinLines,
                    onCheckedChange = { viewModel.updateDefaultAnime4k(thinLines = it) }
                )
                SwitchPreferenceRow(
                    title = "默认开启「线条加黑」",
                    subtitle = "局部高通压暗墨线笔画，保持白底干净",
                    checked = preferences.defaultAnime4kDarkenLines,
                    onCheckedChange = { viewModel.updateDefaultAnime4k(darkenLines = it) }
                )
            }
        }

        item {
            SettingsGroupCard("路线 B：Waifu2x CNN 降噪与 2× 超分预设") {
                Text(
                    "离线多通道 Conv3×3 + LeakyReLU + SubPixel 2× 模型（10 组开源衍生权重）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Waifu2xPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = preferences.defaultWaifu2xPreset == preset,
                            onClick = { viewModel.updateDefaultWaifu2xPreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
                Text(
                    text = "当前说明：${preferences.defaultWaifu2xPreset.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        item {
            SettingsGroupCard("性能调度、防抖间隔与机型降级策略") {
                SwitchPreferenceRow(
                    title = "画质增强过渡动画",
                    subtitle = "原图先瞬间呈现，增强结果就绪后平滑淡入",
                    checked = preferences.enhancementTransitionEnabled,
                    onCheckedChange = { viewModel.updateEnhancementPipelineSettings(transitionEnabled = it) }
                )
                Text("增强时间间隔防抖（${preferences.enhancementIntervalMs} ms）", style = MaterialTheme.typography.labelLarge)
                Text(
                    "快速连续翻页时跳过中间页的重负载推理，防止老旧手机卡顿",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0, 150, 250, 400, 700)) { ms ->
                        FilterChip(
                            selected = preferences.enhancementIntervalMs == ms,
                            onClick = { viewModel.updateEnhancementPipelineSettings(intervalMs = ms) },
                            label = { Text(if (ms == 0) "0ms 立即" else "${ms}ms") }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("老旧/低端设备降级策略", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PerformanceDegradePolicy.entries.forEach { pol ->
                        FilterChip(
                            selected = preferences.performanceDegradePolicy == pol,
                            onClick = { viewModel.updateEnhancementPipelineSettings(degradePolicy = pol) },
                            label = { Text("${pol.label} · ${pol.description}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "当前设备探测：RAM ${runtimeProfile.totalRamMb}MB · ${runtimeProfile.cpuCores}核 · " +
                            "输出上限 ${runtimeProfile.maxOutputDim}px · 分块 ${runtimeProfile.waifu2xTileSize}px · " +
                            "CNN 隐藏层 ${runtimeProfile.waifu2xHiddenLayers} 层" +
                            (runtimeProfile.degradeReason?.let { "\n降级状态：$it" } ?: "\n状态：完整画质管线就绪"),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = MonoFontFamily,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        item {
            SettingsGroupCard("模型与权重管理（可替换扩展入口）") {
                Text(
                    text = if (preferences.customWaifu2xModelName.isNullOrBlank()) {
                        "当前权重：内置开源 Waifu2x UpConv7 衍生轻量权重（10 组全离线）"
                    } else {
                        "当前已导入自定义模型：${preferences.customWaifu2xModelName}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "支持导入本地 `.tflite`（通过 LiteRT GPU/CPU 引擎运行）或标准 Waifu2x `.json` 权重文件，全过程离线不上传。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            modelPickerLauncher.launch(
                                arrayOf("application/json", "application/octet-stream", "*/*")
                            )
                        },
                        modifier = Modifier.testTag("import_waifu2x_model_button")
                    ) {
                        Text("导入/替换模型权重")
                    }
                    if (!preferences.customWaifu2xModelPath.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { viewModel.clearCustomWaifu2xModel() },
                            modifier = Modifier.testTag("reset_waifu2x_model_button")
                        ) {
                            Text("恢复内置权重")
                        }
                    }
                }
            }
        }

        item {
            SettingsGroupCard("默认图像色彩与护眼滤镜") {
                Text("默认暖色护眼滤镜 (${(preferences.defaultWarmEyeCare * 100).roundToInt()}%)", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = preferences.defaultWarmEyeCare,
                    onValueChange = { viewModel.updateColorDefaults(warmEyeCare = it) },
                    valueRange = 0f..0.45f
                )
                SwitchPreferenceRow(
                    title = "默认开启反色夜间模式",
                    subtitle = "将白底黑字反转呈现，适合暗光环境阅读黑白漫",
                    checked = preferences.defaultInvertColors,
                    onCheckedChange = { viewModel.updateColorDefaults(invertColors = it) }
                )
            }
        }
    }
}

@Composable
private fun GesturesAndControlsSettingsPage(
    preferences: AppPreferences,
    viewModel: SettingsViewModel
) {
    var editingZoneIndex by remember { mutableStateOf<Int?>(null) }
    var editingGestureSlot by remember { mutableStateOf<String?>(null) }
    val zoneLabels = listOf(
        "左上", "中上", "右上",
        "左中", "中心", "右中",
        "左下", "中下", "右下"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("快捷方案与九宫格触控热区") {
                Text("方案预设 (${preferences.gestureSettings.presetName})", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("经典九宫格", "单手拇指阅读", "条漫沉浸")) { preset ->
                        FilterChip(
                            selected = preferences.gestureSettings.presetName == preset,
                            onClick = { viewModel.applyGesturePreset(preset) },
                            label = { Text(preset) }
                        )
                    }
                }

                Text(
                    "点击下方九宫格任意区域，自定义该热区对应的操作：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    for (row in 0 until 3) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 3) {
                                val idx = row * 3 + col
                                val action = preferences.gestureSettings.tapZones.getOrElse(idx) { ReaderAction.NONE }
                                Surface(
                                    onClick = { editingZoneIndex = idx },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (idx == 4) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                        .testTag("tap_zone_$idx")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(zoneLabels[idx], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = action.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsGroupCard("进阶手势与物理按键") {
                GestureBindingRow("双击画面", preferences.gestureSettings.doubleTapAction.label) {
                    editingGestureSlot = "doubleTap"
                }
                GestureBindingRow("长按画面", preferences.gestureSettings.longPressAction.label) {
                    editingGestureSlot = "longPress"
                }
                GestureBindingRow("双指轻触", preferences.gestureSettings.twoFingerTapAction.label) {
                    editingGestureSlot = "twoFingerTap"
                }
                GestureBindingRow("上滑快捷手势", preferences.gestureSettings.swipeUpAction.label) {
                    editingGestureSlot = "swipeUp"
                }
                GestureBindingRow("下滑快捷手势", preferences.gestureSettings.swipeDownAction.label) {
                    editingGestureSlot = "swipeDown"
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                GestureBindingRow("左边缘上下滑动", preferences.gestureSettings.leftEdgeSlideAction.label) {
                    val next = EdgeSlideAction.entries[(preferences.gestureSettings.leftEdgeSlideAction.ordinal + 1) % EdgeSlideAction.entries.size]
                    viewModel.updateExtraGesture(leftEdge = next)
                }
                GestureBindingRow("右边缘上下滑动", preferences.gestureSettings.rightEdgeSlideAction.label) {
                    val next = EdgeSlideAction.entries[(preferences.gestureSettings.rightEdgeSlideAction.ordinal + 1) % EdgeSlideAction.entries.size]
                    viewModel.updateExtraGesture(rightEdge = next)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = "音量键翻页",
                    checked = preferences.gestureSettings.volumeKeysEnabled,
                    onCheckedChange = { viewModel.updateExtraGesture(volumeKeysEnabled = it) }
                )
                if (preferences.gestureSettings.volumeKeysEnabled) {
                    SwitchPreferenceRow(
                        title = "反转音量键方向 (音量+为上一页)",
                        checked = preferences.gestureSettings.volumeKeysInverted,
                        onCheckedChange = { viewModel.updateExtraGesture(volumeKeysInverted = it) }
                    )
                }
            }
        }
    }

    editingZoneIndex?.let { zoneIdx ->
        ActionPickerDialog(
            title = "设置「${zoneLabels[zoneIdx]}」热区动作",
            selected = preferences.gestureSettings.tapZones.getOrElse(zoneIdx) { ReaderAction.NONE },
            onDismiss = { editingZoneIndex = null },
            onSelect = { act ->
                viewModel.updateTapZone(zoneIdx, act)
                editingZoneIndex = null
            }
        )
    }

    editingGestureSlot?.let { slot ->
        val current = when (slot) {
            "doubleTap" -> preferences.gestureSettings.doubleTapAction
            "longPress" -> preferences.gestureSettings.longPressAction
            "twoFingerTap" -> preferences.gestureSettings.twoFingerTapAction
            "swipeUp" -> preferences.gestureSettings.swipeUpAction
            else -> preferences.gestureSettings.swipeDownAction
        }
        ActionPickerDialog(
            title = "选择手势绑定操作",
            selected = current,
            onDismiss = { editingGestureSlot = null },
            onSelect = { act ->
                when (slot) {
                    "doubleTap" -> viewModel.updateExtraGesture(doubleTap = act)
                    "longPress" -> viewModel.updateExtraGesture(longPress = act)
                    "twoFingerTap" -> viewModel.updateExtraGesture(twoFingerTap = act)
                    "swipeUp" -> viewModel.updateExtraGesture(swipeUp = act)
                    "swipeDown" -> viewModel.updateExtraGesture(swipeDown = act)
                }
                editingGestureSlot = null
            }
        )
    }
}

@Composable
private fun NetworkAndCacheSettingsPage(
    preferences: AppPreferences,
    cacheStats: CacheStats,
    readingProgressCount: Int,
    viewModel: SettingsViewModel
) {
    var showConfirmClearAll by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("网络漫画加载方式") {
                NetworkLoadMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.defaultNetworkLoadMode == mode,
                        onClick = { viewModel.updateDefaultNetworkMode(mode) },
                        label = { Text("${mode.label} · ${mode.description}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("边看边缓存预读页数：向后预读 ${preferences.prefetchPageCount} 页", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = preferences.prefetchPageCount.toFloat(),
                    onValueChange = { viewModel.updatePrefetchCount(it.roundToInt()) },
                    valueRange = 1f..10f,
                    steps = 8
                )
            }
        }

        item {
            SettingsGroupCard("缓存大小限制与清理") {
                val maxBytes = if (preferences.maxCacheSizeMb > 0) preferences.maxCacheSizeMb * 1024L * 1024L else 1L
                val usageRatio = if (preferences.maxCacheSizeMb > 0) {
                    (cacheStats.totalBytes.toFloat() / maxBytes).coerceIn(0f, 1f)
                } else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "当前占用 ${CacheManager.formatBytes(cacheStats.totalBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = MonoFontFamily
                    )
                    Text(
                        text = if (preferences.maxCacheSizeMb <= 0) "上限：不限制" else "上限：${preferences.maxCacheSizeMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                LinearProgressIndicator(
                    progress = { usageRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CacheStatLine("流式预读页面缓存", cacheStats.pagesBytes)
                    CacheStatLine("完整归档离线缓存", cacheStats.archivesBytes)
                    CacheStatLine("WebP 压缩封面缓存", cacheStats.coversBytes)
                    CacheStatLine("目录索引与运行时压缩缓存", cacheStats.runtimeBytes)
                    CacheStatLine("超分画质增强缓存", cacheStats.enhancedBytes)
                }

                Text("磁盘缓存上限", style = MaterialTheme.typography.labelLarge)
                val cacheOptions = listOf(256L to "256 MB", 512L to "512 MB", 1024L to "1 GB", 2048L to "2 GB", 4096L to "4 GB", 0L to "不限")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cacheOptions) { (mb, label) ->
                        FilterChip(
                            selected = preferences.maxCacheSizeMb == mb,
                            onClick = { viewModel.updateMaxCacheSizeMb(mb) },
                            label = { Text(label) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.clearPagesAndArchivesCache() },
                        modifier = Modifier.weight(1f).testTag("clear_reading_cache_button")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("清阅读缓存", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearCoversCache() },
                        modifier = Modifier.weight(1f).testTag("clear_cover_cache_button")
                    ) {
                        Text("清封面缓存", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.cleanInvalidCoversNow() },
                    modifier = Modifier.fillMaxWidth().testTag("prune_invalid_covers_button")
                ) {
                    Text("立即检测并清理已删除源文件的失效封面")
                }
                OutlinedButton(
                    onClick = { viewModel.clearEnhancedCache() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清除超分增强内存与磁盘缓存")
                }
                OutlinedButton(
                    onClick = { viewModel.compactRuntimeStorage() },
                    modifier = Modifier.fillMaxWidth().testTag("compact_runtime_storage_button")
                ) {
                    Text("整理压缩数据库与运行时缓存空间")
                }
                FilledTonalButton(
                    onClick = { showConfirmClearAll = true },
                    modifier = Modifier.fillMaxWidth().testTag("clear_all_cache_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("一键清空全部缓存")
                }
                Text(
                    text = "注：软件会定期自动检测源文件状态并清理已删除漫画的过期封面，也可随时点击上方按钮手动清理。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            ReadingProgressClearCard(
                readingProgressCount = readingProgressCount,
                onClearProgress = viewModel::clearAllReadingProgress
            )
        }
    }

    if (showConfirmClearAll) {
        AlertDialog(
            onDismissRequest = { showConfirmClearAll = false },
            title = { Text("清空全部缓存？") },
            text = { Text("这将删除所有已下载的离线漫画归档、流式页面缓存、封面缩略图与超分缓存，不影响已记录的每本漫画阅读进度与偏好。") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllCache()
                        showConfirmClearAll = false
                    }
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearAll = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ReadingProgressClearCard(
    readingProgressCount: Int,
    onClearProgress: () -> Unit
) {
    var showConfirmDialog by remember { mutableStateOf(false) }

    SettingsGroupCard("阅读进度与最近阅读历史管理") {
        Text(
            text = "软件会自动在本地保存每部漫画的阅读页码与最近阅读历史，下次打开可直接续读。当前已记录 $readingProgressCount 部漫画的阅读记录。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = { showConfirmDialog = true },
            enabled = readingProgressCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("clear_reading_progress_button")
        ) {
            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (readingProgressCount > 0) "清空阅读进度与最近阅读 ($readingProgressCount 部)"
                else "暂无阅读进度与最近阅读历史"
            )
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("清空阅读进度与最近阅读历史？") },
            text = { Text("将清空「最近阅读」历史并重置本地保存的 $readingProgressCount 部漫画阅读页码（回到第 1 页），不会删除漫画源文件与您的书签及画质偏好。") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearProgress()
                        showConfirmDialog = false
                    }
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun AdvancedSettingsPage(
    preferences: AppPreferences,
    isBackupBusy: Boolean,
    pendingImport: PendingBackupImport?,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current

    var includeSources by remember { mutableStateOf(true) }
    var includeProgress by remember { mutableStateOf(true) }
    var includePrefs by remember { mutableStateOf(true) }
    var exportAfterFolderPick by remember { mutableStateOf(false) }

    val exportSelection = BackupDataSelection(
        includeSources = includeSources,
        includeProgressAndBookmarks = includeProgress,
        includeAppPreferences = includePrefs
    )

    val exportDirPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            if (exportAfterFolderPick) {
                exportAfterFolderPick = false
                viewModel.exportBackupToDirectory(uri, exportSelection)
            } else {
                viewModel.setBackupExportDirectory(uri)
            }
        } else {
            exportAfterFolderPick = false
        }
    }

    val importZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupFile(uri)
        }
    }

    val exportFolderName = remember(preferences.backupExportDirUri) {
        val raw = preferences.backupExportDirUri
        if (raw.isNullOrBlank()) {
            "尚未设置（首次导出时将引导选择本地文件夹）"
        } else {
            runCatching {
                val doc = DocumentFile.fromTreeUri(context, Uri.parse(raw))
                doc?.name ?: Uri.parse(raw).lastPathSegment ?: raw
            }.getOrDefault(raw)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("备份存储文件夹") {
                Text(
                    text = "导出的 `.zip` 备份压缩包将保存在您指定的本地目录中，文件名自动采用导出操作时间戳。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = exportFolderName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        exportAfterFolderPick = false
                        exportDirPicker.launch(null)
                    },
                    enabled = !isBackupBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("choose_backup_folder_button")
                ) {
                    Text(
                        if (preferences.backupExportDirUri.isNullOrBlank()) "选择本地备份文件夹"
                        else "更改本地备份文件夹"
                    )
                }
            }
        }

        item {
            SettingsGroupCard("数据导出 (.zip)") {
                Text(
                    text = "勾选需要打包导出的数据类别：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BackupCheckboxRow("已挂载的漫画目录来源", includeSources) { includeSources = it }
                BackupCheckboxRow("阅读进度、收藏与书签记录", includeProgress) { includeProgress = it }
                BackupCheckboxRow("应用常规、画质与手势偏好设置", includePrefs) { includePrefs = it }

                Button(
                    onClick = {
                        if (preferences.backupExportDirUri.isNullOrBlank()) {
                            exportAfterFolderPick = true
                            exportDirPicker.launch(null)
                        } else {
                            viewModel.exportBackup(exportSelection)
                        }
                    },
                    enabled = exportSelection.hasAnySelected && !isBackupBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_backup_zip_button")
                ) {
                    if (isBackupBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.ImportExport, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("导出选中数据为 ZIP 备份")
                }
            }
        }

        item {
            SettingsGroupCard("数据导入与恢复") {
                Text(
                    text = "从已导出的时间戳 `.zip` 备份文件中恢复数据，打开后可自由勾选需要导入的项目种类。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = {
                        importZipPicker.launch(
                            arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*")
                        )
                    },
                    enabled = !isBackupBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_backup_zip_button")
                ) {
                    Text("选择备份文件 (.zip) 导入")
                }
            }
        }
    }

    pendingImport?.let { pending ->
        val m = pending.manifest
        var impSources by remember(m) { mutableStateOf(m.hasSources) }
        var impProgress by remember(m) { mutableStateOf(m.hasProgressAndBookmarks) }
        var impPrefs by remember(m) { mutableStateOf(m.hasAppPreferences) }

        val timeText = remember(m.exportedAtEpochMs) {
            if (m.exportedAtEpochMs > 0L) {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(m.exportedAtEpochMs))
            } else "未知时间"
        }

        val impSel = BackupDataSelection(
            includeSources = impSources && m.hasSources,
            includeProgressAndBookmarks = impProgress && m.hasProgressAndBookmarks,
            includeAppPreferences = impPrefs && m.hasAppPreferences
        )

        AlertDialog(
            onDismissRequest = viewModel::dismissPendingImport,
            title = { Text("选择要导入的数据类别") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "导出时间：$timeText · 版本 v${m.appVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (m.hasSources) {
                        BackupCheckboxRow("已挂载目录 (${m.sourceCount} 个)", impSources) { impSources = it }
                    }
                    if (m.hasProgressAndBookmarks) {
                        BackupCheckboxRow("阅读进度 (${m.mangaProgressCount} 部) 与书签 (${m.bookmarkMangaCount} 部)", impProgress) {
                            impProgress = it
                        }
                    }
                    if (m.hasAppPreferences) {
                        BackupCheckboxRow("应用常规、画质与手势偏好", impPrefs) { impPrefs = it }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = impSel.hasAnySelected && !isBackupBusy,
                    onClick = { viewModel.confirmImportBackup(impSel) }
                ) {
                    Text("确认导入")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingImport) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun BackupCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AboutSettingsPage(
    onOpenLicenses: () -> Unit
) {
    val context = LocalContext.current
    val abiLabel by produceState(
        initialValue = AbiInfoHelper.formatBuildAbiFallback(BuildConfig.ABI_TARGET),
        key1 = context
    ) {
        value = withContext(Dispatchers.IO) {
            AbiInfoHelper.resolveInstalledAbiLabel(context, BuildConfig.ABI_TARGET)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsGroupCard("拖鞋漫画 · Slipper Manga") {
                val versionLine = if (abiLabel.isNotBlank()) {
                    "版本：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ABI：$abiLabel"
                } else {
                    "版本：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                }
                Text(
                    versionLine,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = MonoFontFamily
                )
                Text(
                    "面向本地与私有局域网漫库设计的轻量高画质漫画阅读器。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("支持协议与载体格式", style = MaterialTheme.typography.labelLarge)
                Text(
                    "• 漫画归档：ZIP / CBZ、RAR (RAR4 / RAR5) / CBR、7Z / CB7、PDF（支持高清与超清渲染）\n" +
                        "• 目录直读：本地或局域网文件夹中的 JPG / PNG / WebP / GIF 等图片\n" +
                        "• SMB / CIFS 局域网共享（自动协商最高 SMB 3.1.1）\n" +
                        "• WebDAV、OPDS 1.2 / 2.0、LANraragi、FTP 与 HTTP 索引\n" +
                        "• 本地 OpenGL ES 实时 Waifu2x 与 Anime4K 着色管线",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SettingsGroupCard("开源协议与第三方许可") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "主项目基于 Apache License 2.0 开源",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "自研源码基于 Apache-2.0 开源；RAR4 / RAR5 解析统一采用独立清洁室实现的 libarchive（BSD-2-Clause / libarchive-android Apache-2.0），不含专有 UnRAR 代码；Waifu2x 模型（nagadomi / lookx2）与 Anime4K 算法遵循 MIT 协议；内置字体遵循 SIL OFL-1.1。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                SettingsMenuCategoryItem(
                    title = "查看第三方开源许可",
                    subtitle = "共收录 ${OpenSourceLicenseRegistry.entries.size} 项依赖库、模型权重与字体许可全文",
                    icon = Icons.Default.Gavel,
                    onClick = onOpenLicenses,
                    modifier = Modifier.testTag("about_open_source_licenses_button")
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun CacheStatLine(label: String, bytes: Long) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(CacheManager.formatBytes(bytes), style = MaterialTheme.typography.bodySmall, fontFamily = MonoFontFamily)
    }
}

@Composable
private fun GestureBindingRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SwitchPreferenceRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionPickerDialog(
    title: String,
    selected: ReaderAction,
    onDismiss: () -> Unit,
    onSelect: (ReaderAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(ReaderAction.entries) { action ->
                    Surface(
                        onClick = { onSelect(action) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (action == selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (action == selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
