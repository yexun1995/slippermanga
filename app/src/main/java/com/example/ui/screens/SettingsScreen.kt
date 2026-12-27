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
import com.example.ui.components.WrappingFlowRow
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
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import com.example.data.model.AppLanguage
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
import com.example.ui.theme.AppStrings
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalConciseMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.localizedDesc
import com.example.ui.theme.localizedLabel
import com.example.ui.theme.tokensForPreset
import com.example.ui.viewmodel.PendingBackupImport
import com.example.ui.viewmodel.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsPage {
    ROOT,
    APPEARANCE_DIRECTORY,
    READER_GENERAL,
    ENHANCEMENT_COLOR,
    GESTURES_CONTROLS,
    NETWORK_CACHE,
    ADVANCED,
    ABOUT,
    OPEN_SOURCE_LICENSES;

    fun localizedTitle(s: AppStrings): String = when (this) {
        ROOT -> s.settingsTitle
        APPEARANCE_DIRECTORY -> s.settingsCatAppearance
        READER_GENERAL -> s.settingsCatReader
        ENHANCEMENT_COLOR -> s.settingsCatEnhancement
        GESTURES_CONTROLS -> s.settingsCatGestures
        NETWORK_CACHE -> s.settingsCatNetworkCache
        ADVANCED -> s.settingsCatAdvanced
        ABOUT -> s.settingsCatAbout
        OPEN_SOURCE_LICENSES -> s.settingsCatLicenses
    }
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

    val strings = LocalAppStrings.current

    Column(modifier = modifier.fillMaxSize()) {
        UnifiedTopBar(
            title = currentPage.localizedTitle(strings),
            onBack = if (currentPage != SettingsPage.ROOT) ::navigateUp else null,
            backContentDescription = strings.back,
            backTestTag = "settings_back_button"
        )

        AnimatedContent(
            targetState = currentPage,
            label = "settings_nav"
        ) { page ->
            when (page) {
                SettingsPage.ROOT -> SettingsRootMenu(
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
    onSelectPage: (SettingsPage) -> Unit
) {
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 8.dp else 10.dp)
    ) {
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatAppearance,
                icon = Icons.Default.Palette,
                onClick = { onSelectPage(SettingsPage.APPEARANCE_DIRECTORY) },
                modifier = Modifier.testTag("settings_cat_appearance")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatReader,
                icon = Icons.AutoMirrored.Filled.MenuBook,
                onClick = { onSelectPage(SettingsPage.READER_GENERAL) },
                modifier = Modifier.testTag("settings_cat_reader")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatEnhancement,
                icon = Icons.Default.AutoAwesome,
                onClick = { onSelectPage(SettingsPage.ENHANCEMENT_COLOR) },
                modifier = Modifier.testTag("settings_cat_enhancement")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatGestures,
                icon = Icons.Default.TouchApp,
                onClick = { onSelectPage(SettingsPage.GESTURES_CONTROLS) },
                modifier = Modifier.testTag("settings_cat_gestures")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatNetworkCache,
                icon = Icons.Default.CloudQueue,
                onClick = { onSelectPage(SettingsPage.NETWORK_CACHE) },
                modifier = Modifier.testTag("settings_cat_network_cache")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatAdvanced,
                icon = Icons.Default.Tune,
                onClick = { onSelectPage(SettingsPage.ADVANCED) },
                modifier = Modifier.testTag("settings_cat_advanced")
            )
        }
        item {
            SettingsMenuCategoryItem(
                title = strings.settingsCatAbout,
                icon = Icons.Default.Info,
                onClick = { onSelectPage(SettingsPage.ABOUT) },
                modifier = Modifier.testTag("settings_cat_about")
            )
        }
    }
}

@Composable
private fun SettingsMenuCategoryItem(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val conciseMode = LocalConciseMode.current
    val effectiveSubtitle = if (conciseMode) null else subtitle?.takeIf { it.isNotBlank() }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = if (effectiveSubtitle == null) 14.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UnifiedRoundedSquareIcon(icon = icon)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = if (conciseMode) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (effectiveSubtitle != null) {
                    Text(
                        text = effectiveSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.sectionAppearance) {
                Text(strings.themeMode, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemeMode.entries) { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { viewModel.updateAppearanceAndDirectory(themeMode = mode) },
                            label = { Text(mode.localizedLabel(strings)) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                if (preferences.themeMode == ThemeMode.DARK || preferences.themeMode == ThemeMode.SYSTEM) {
                    SwitchPreferenceRow(
                        title = strings.oledPureBlack,
                        subtitle = strings.oledPureBlackDesc,
                        checked = preferences.oledPureBlack,
                        onCheckedChange = { viewModel.updateAppearanceAndDirectory(oledPureBlack = it) },
                        modifier = Modifier.testTag("switch_oled_pure_black")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.themePreset, style = MaterialTheme.typography.labelLarge)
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
                            label = { Text(preset.localizedLabel(strings)) },
                            modifier = Modifier.testTag("theme_preset_${preset.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.bookshelfMode, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    BookshelfMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.bookshelfMode == mode,
                            onClick = { viewModel.updateAppearanceAndDirectory(bookshelfMode = mode) },
                            label = { Text(mode.localizedLabel(strings)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bookshelf_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.gridColumns, style = MaterialTheme.typography.labelLarge)
                val gridOpts = if (strings.language == AppLanguage.EN) {
                    listOf(0 to strings.adaptive, 2 to "2", 3 to "3", 4 to "4")
                } else {
                    listOf(0 to strings.adaptive, 2 to "2 列", 3 to "3 列", 4 to "4 列")
                }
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
                    title = strings.showHeroBanner,
                    subtitle = strings.showHeroBannerDesc,
                    checked = preferences.showLibraryHeroBanner,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(showLibraryHeroBanner = it) },
                    modifier = Modifier.testTag("switch_show_library_hero_banner")
                )
                if (preferences.showLibraryHeroBanner) {
                    SwitchPreferenceRow(
                        title = strings.showHeroImage,
                        subtitle = strings.showHeroImageDesc,
                        checked = preferences.showLibraryHeroImage,
                        onCheckedChange = { viewModel.updateAppearanceAndDirectory(showLibraryHeroImage = it) },
                        modifier = Modifier.testTag("switch_show_library_hero_image")
                    )
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionDirectoryFiles) {
                SwitchPreferenceRow(
                    title = strings.rememberLastDir,
                    subtitle = strings.rememberLastDirDesc,
                    checked = preferences.rememberLastDirectory,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(rememberLastDirectory = it) },
                    modifier = Modifier.testTag("switch_remember_last_directory")
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.dirSortOrder, style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DirectorySortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = preferences.directorySortOrder == order,
                            onClick = { viewModel.updateAppearanceAndDirectory(sortOrder = order) },
                            label = { Text(order.localizedLabel(strings)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.lrrSortOrder, style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LanraragiSortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = preferences.lanraragiSortOrder == order,
                            onClick = { viewModel.updateAppearanceAndDirectory(lanraragiSortOrder = order) },
                            label = { Text(order.localizedLabel(strings)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lanraragi_sort_${order.name.lowercase()}")
                        )
                    }
                }
                if (!conciseMode) {
                    Text(
                        text = strings.lrrSortNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = strings.showHiddenFiles,
                    subtitle = strings.showHiddenFilesDesc,
                    checked = preferences.showHiddenFiles,
                    onCheckedChange = { viewModel.updateAppearanceAndDirectory(showHiddenFiles = it) }
                )
                SwitchPreferenceRow(
                    title = strings.autoGenCovers,
                    subtitle = strings.autoGenCoversDesc,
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
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.sectionPagingLayout) {
                Text(strings.defaultReadingMode, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReadingMode.entries) { mode ->
                        FilterChip(
                            selected = preferences.defaultReadingMode == mode,
                            onClick = { viewModel.updateReaderDefaults(readingMode = mode) },
                            label = { Text(mode.localizedLabel(strings)) }
                        )
                    }
                }
                Text(strings.defaultPageLayout, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PageLayout.entries) { layout ->
                        FilterChip(
                            selected = preferences.defaultPageLayout == layout,
                            onClick = { viewModel.updateReaderDefaults(pageLayout = layout) },
                            label = { Text(layout.localizedLabel(strings)) }
                        )
                    }
                }
                SwitchPreferenceRow(
                    title = strings.separateCover,
                    subtitle = strings.separateCoverDesc,
                    checked = preferences.dualPageSeparateCover,
                    onCheckedChange = { viewModel.updateReaderDefaults(dualPageSeparateCover = it) }
                )
                Text(strings.defaultScaleFit, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ScaleFitMode.entries) { fit ->
                        FilterChip(
                            selected = preferences.defaultScaleFitMode == fit,
                            onClick = { viewModel.updateReaderDefaults(scaleFitMode = fit) },
                            label = { Text(fit.localizedLabel(strings)) }
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionCanvasAssist) {
                Text(strings.readerBackground, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReaderBackground.entries) { bg ->
                        FilterChip(
                            selected = preferences.readerBackground == bg,
                            onClick = { viewModel.updateReaderDefaults(readerBackground = bg) },
                            label = { Text(bg.localizedLabel(strings)) }
                        )
                    }
                }
                Text(strings.orientationPolicy, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OrientationPolicy.entries) { pol ->
                        FilterChip(
                            selected = preferences.orientationPolicy == pol,
                            onClick = { viewModel.updateReaderDefaults(orientationPolicy = pol) },
                            label = { Text(pol.localizedLabel(strings)) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = strings.autoCropMargins,
                    subtitle = strings.autoCropMarginsDesc,
                    checked = preferences.defaultCropMargins,
                    onCheckedChange = { viewModel.updateReaderDefaults(defaultCropMargins = it) }
                )
                SwitchPreferenceRow(
                    title = strings.pageTurnAnim,
                    subtitle = strings.pageTurnAnimDesc,
                    checked = preferences.pageTurnAnimation,
                    onCheckedChange = { viewModel.updateReaderDefaults(pageAnim = it) },
                    modifier = Modifier.testTag("switch_page_turn_animation")
                )
                if (preferences.pageTurnAnimation) {
                    Text(strings.pageTurnStyle, style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PageTurnStyle.entries) { style ->
                            FilterChip(
                                selected = preferences.pageTurnStyle == style,
                                onClick = { viewModel.updateReaderDefaults(pageTurnStyle = style) },
                                label = { Text(style.localizedLabel(strings)) },
                                modifier = Modifier.testTag("page_turn_style_${style.name.lowercase()}")
                            )
                        }
                    }
                    if (!conciseMode) {
                        Text(
                            text = preferences.pageTurnStyle.localizedDesc(strings),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (strings.language == AppLanguage.EN) {
                            "Animation Speed (${preferences.pageTurnDurationMs} ms)"
                        } else {
                            "翻页动画速度（${preferences.pageTurnDurationMs} ms）"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = preferences.pageTurnDurationMs.toFloat(),
                        onValueChange = { viewModel.updateReaderDefaults(pageTurnDurationMs = it.roundToInt()) },
                        valueRange = 120f..600f,
                        modifier = Modifier.testTag("page_turn_duration_slider")
                    )
                    val speedPresets = if (strings.language == AppLanguage.EN) {
                        listOf(150 to "Fast 150ms", 280 to "Normal 280ms", 450 to "Smooth 450ms")
                    } else {
                        listOf(150 to "极速 150ms", 280 to "标准 280ms", 450 to "舒缓 450ms")
                    }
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
                    title = strings.keepScreenOn,
                    checked = preferences.keepScreenOn,
                    onCheckedChange = { viewModel.updateReaderDefaults(keepScreenOn = it) }
                )
                SwitchPreferenceRow(
                    title = strings.statusOverlay,
                    subtitle = strings.statusOverlayDesc,
                    checked = preferences.showReaderStatusOverlay,
                    onCheckedChange = { viewModel.updateReaderDefaults(showOverlay = it) }
                )
            }
        }

        item {
            SettingsGroupCard(strings.sectionPdfEngine) {
                if (!conciseMode) {
                    Text(
                        text = strings.pdfEngineDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PdfRenderQuality.entries.forEach { quality ->
                        val chipLabel = if (conciseMode) {
                            quality.localizedLabel(strings)
                        } else {
                            "${quality.localizedLabel(strings)} · ${quality.localizedDesc(strings)}"
                        }
                        FilterChip(
                            selected = preferences.defaultPdfQuality == quality,
                            onClick = { viewModel.updateReaderDefaults(pdfQuality = quality) },
                            label = { Text(chipLabel) },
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

    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.sectionEnhancementEngine) {
                Text(strings.defaultEnhancementRoute, style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EnhancementType.entries) { type ->
                        FilterChip(
                            selected = preferences.defaultEnhancementType == type,
                            onClick = { viewModel.updateDefaultEnhancement(type) },
                            label = { Text(type.localizedLabel(strings)) }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.plainScaleDefault, style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlainScaleAlgorithm.entries.forEach { algo ->
                        val chipLabel = if (conciseMode) {
                            algo.localizedLabel(strings)
                        } else {
                            "${algo.localizedLabel(strings)} · ${algo.localizedDesc(strings)}"
                        }
                        FilterChip(
                            selected = preferences.defaultPlainScaleAlgorithm == algo,
                            onClick = { viewModel.updateDefaultPlainScale(algo) },
                            label = { Text(chipLabel) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionAnime4k) {
                if (!conciseMode) {
                    Text(
                        strings.anime4kIntro,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Anime4kMode.entries.forEach { mode ->
                        val chipLabel = if (conciseMode) {
                            mode.localizedLabel(strings)
                        } else {
                            "${mode.localizedLabel(strings)} · ${mode.localizedDesc(strings)}"
                        }
                        FilterChip(
                            selected = preferences.defaultAnime4kMode == mode,
                            onClick = { viewModel.updateDefaultAnime4k(mode = mode) },
                            label = { Text(chipLabel) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = strings.anime4kThinLines,
                    subtitle = strings.anime4kThinLinesDesc,
                    checked = preferences.defaultAnime4kThinLines,
                    onCheckedChange = { viewModel.updateDefaultAnime4k(thinLines = it) }
                )
                SwitchPreferenceRow(
                    title = strings.anime4kDarkenLines,
                    subtitle = strings.anime4kDarkenLinesDesc,
                    checked = preferences.defaultAnime4kDarkenLines,
                    onCheckedChange = { viewModel.updateDefaultAnime4k(darkenLines = it) }
                )
            }
        }

        item {
            SettingsGroupCard(strings.sectionWaifu2x) {
                if (!conciseMode) {
                    Text(
                        strings.waifu2xIntro,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                WrappingFlowRow(
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 4.dp
                ) {
                    Waifu2xPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = preferences.defaultWaifu2xPreset == preset,
                            onClick = { viewModel.updateDefaultWaifu2xPreset(preset) },
                            label = { Text(preset.localizedLabel(strings)) }
                        )
                    }
                }
                if (!conciseMode && strings.language == AppLanguage.ZH) {
                    Text(
                        text = "${strings.currentDescPrefix}${preferences.defaultWaifu2xPreset.description}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionPerfPolicy) {
                SwitchPreferenceRow(
                    title = strings.enhanceTransition,
                    subtitle = strings.enhanceTransitionDesc,
                    checked = preferences.enhancementTransitionEnabled,
                    onCheckedChange = { viewModel.updateEnhancementPipelineSettings(transitionEnabled = it) }
                )
                Text(
                    if (strings.language == AppLanguage.EN) {
                        "Enhancement Delay (${preferences.enhancementIntervalMs} ms)"
                    } else {
                        "增强防抖间隔（${preferences.enhancementIntervalMs} ms）"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
                if (!conciseMode) {
                    Text(
                        strings.enhanceDebounceDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0, 150, 250, 400, 700)) { ms ->
                        FilterChip(
                            selected = preferences.enhancementIntervalMs == ms,
                            onClick = { viewModel.updateEnhancementPipelineSettings(intervalMs = ms) },
                            label = {
                                Text(
                                    if (ms == 0) {
                                        if (strings.language == AppLanguage.EN) "0ms" else "0ms 立即"
                                    } else "${ms}ms"
                                )
                            }
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.degradePolicy, style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PerformanceDegradePolicy.entries.forEach { pol ->
                        val chipLabel = if (conciseMode) {
                            pol.localizedLabel(strings)
                        } else {
                            "${pol.localizedLabel(strings)} · ${pol.localizedDesc(strings)}"
                        }
                        FilterChip(
                            selected = preferences.performanceDegradePolicy == pol,
                            onClick = { viewModel.updateEnhancementPipelineSettings(degradePolicy = pol) },
                            label = { Text(chipLabel) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (!conciseMode) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val telemetry = if (strings.language == AppLanguage.EN) {
                            "Device: RAM ${runtimeProfile.totalRamMb}MB · ${runtimeProfile.cpuCores} cores · " +
                                "Max ${runtimeProfile.maxOutputDim}px · Tile ${runtimeProfile.waifu2xTileSize}px · " +
                                "Layers ${runtimeProfile.waifu2xHiddenLayers}" +
                                (runtimeProfile.degradeReason?.let { "\nFallback: $it" } ?: "\nStatus: Full quality ready")
                        } else {
                            "当前设备探测：RAM ${runtimeProfile.totalRamMb}MB · ${runtimeProfile.cpuCores}核 · " +
                                "输出上限 ${runtimeProfile.maxOutputDim}px · 分块 ${runtimeProfile.waifu2xTileSize}px · " +
                                "CNN 隐藏层 ${runtimeProfile.waifu2xHiddenLayers} 层" +
                                (runtimeProfile.degradeReason?.let { "\n降级状态：$it" } ?: "\n状态：完整画质管线就绪")
                        }
                        Text(
                            text = telemetry,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionModelWeights) {
                Text(
                    text = if (preferences.customWaifu2xModelName.isNullOrBlank()) {
                        strings.builtinModelLabel
                    } else {
                        "${strings.customModelPrefix}${preferences.customWaifu2xModelName}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                if (!conciseMode) {
                    Text(
                        strings.modelImportDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            modelPickerLauncher.launch(
                                arrayOf("application/json", "application/octet-stream", "*/*")
                            )
                        },
                        modifier = Modifier.testTag("import_waifu2x_model_button")
                    ) {
                        Text(strings.importModelBtn)
                    }
                    if (!preferences.customWaifu2xModelPath.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { viewModel.clearCustomWaifu2xModel() },
                            modifier = Modifier.testTag("reset_waifu2x_model_button")
                        ) {
                            Text(strings.resetModelBtn)
                        }
                    }
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionColorFilter) {
                Text(
                    "${strings.warmEyeCare} (${(preferences.defaultWarmEyeCare * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = preferences.defaultWarmEyeCare,
                    onValueChange = { viewModel.updateColorDefaults(warmEyeCare = it) },
                    valueRange = 0f..0.45f
                )
                SwitchPreferenceRow(
                    title = strings.invertColors,
                    subtitle = strings.invertColorsDesc,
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
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    var editingZoneIndex by remember { mutableStateOf<Int?>(null) }
    var editingGestureSlot by remember { mutableStateOf<String?>(null) }
    val zoneLabels = if (strings.language == AppLanguage.EN) {
        listOf("TL", "TC", "TR", "ML", "Center", "MR", "BL", "BC", "BR")
    } else {
        listOf("左上", "中上", "右上", "左中", "中心", "右中", "左下", "中下", "右下")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.sectionTapZones) {
                val presetOptions = listOf(
                    "经典九宫格" to strings.gesturePresetClassic,
                    "单手拇指阅读" to strings.gesturePresetThumb,
                    "条漫沉浸" to strings.gesturePresetWebtoon
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presetOptions) { (key, label) ->
                        FilterChip(
                            selected = preferences.gestureSettings.presetName == key,
                            onClick = { viewModel.applyGesturePreset(key) },
                            label = { Text(label) }
                        )
                    }
                }

                if (!conciseMode) {
                    Text(
                        strings.tapZoneHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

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
                                            text = action.localizedLabel(strings),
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
            SettingsGroupCard(strings.sectionExtraGestures) {
                GestureBindingRow(strings.doubleTap, preferences.gestureSettings.doubleTapAction.localizedLabel(strings)) {
                    editingGestureSlot = "doubleTap"
                }
                GestureBindingRow(strings.longPress, preferences.gestureSettings.longPressAction.localizedLabel(strings)) {
                    editingGestureSlot = "longPress"
                }
                GestureBindingRow(strings.twoFingerTap, preferences.gestureSettings.twoFingerTapAction.localizedLabel(strings)) {
                    editingGestureSlot = "twoFingerTap"
                }
                GestureBindingRow(strings.swipeUp, preferences.gestureSettings.swipeUpAction.localizedLabel(strings)) {
                    editingGestureSlot = "swipeUp"
                }
                GestureBindingRow(strings.swipeDown, preferences.gestureSettings.swipeDownAction.localizedLabel(strings)) {
                    editingGestureSlot = "swipeDown"
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                GestureBindingRow(strings.leftEdgeSlide, preferences.gestureSettings.leftEdgeSlideAction.localizedLabel(strings)) {
                    val next = EdgeSlideAction.entries[(preferences.gestureSettings.leftEdgeSlideAction.ordinal + 1) % EdgeSlideAction.entries.size]
                    viewModel.updateExtraGesture(leftEdge = next)
                }
                GestureBindingRow(strings.rightEdgeSlide, preferences.gestureSettings.rightEdgeSlideAction.localizedLabel(strings)) {
                    val next = EdgeSlideAction.entries[(preferences.gestureSettings.rightEdgeSlideAction.ordinal + 1) % EdgeSlideAction.entries.size]
                    viewModel.updateExtraGesture(rightEdge = next)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchPreferenceRow(
                    title = strings.volumeKeys,
                    checked = preferences.gestureSettings.volumeKeysEnabled,
                    onCheckedChange = { viewModel.updateExtraGesture(volumeKeysEnabled = it) }
                )
                if (preferences.gestureSettings.volumeKeysEnabled) {
                    SwitchPreferenceRow(
                        title = strings.volumeKeysInvert,
                        checked = preferences.gestureSettings.volumeKeysInverted,
                        onCheckedChange = { viewModel.updateExtraGesture(volumeKeysInverted = it) }
                    )
                }
            }
        }
    }

    editingZoneIndex?.let { zoneIdx ->
        ActionPickerDialog(
            title = if (strings.language == AppLanguage.EN) {
                "Action for ${zoneLabels[zoneIdx]}"
            } else {
                "设置「${zoneLabels[zoneIdx]}」热区动作"
            },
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
            title = strings.pickActionTitle,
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
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    var showConfirmClearAll by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.sectionNetworkLoad) {
                NetworkLoadMode.entries.forEach { mode ->
                    val chipLabel = if (conciseMode) {
                        mode.localizedLabel(strings)
                    } else {
                        "${mode.localizedLabel(strings)} · ${mode.localizedDesc(strings)}"
                    }
                    FilterChip(
                        selected = preferences.defaultNetworkLoadMode == mode,
                        onClick = { viewModel.updateDefaultNetworkMode(mode) },
                        label = { Text(chipLabel) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    if (strings.language == AppLanguage.EN) {
                        "Prefetch ahead: ${preferences.prefetchPageCount} pages"
                    } else {
                        "向后预读页数：${preferences.prefetchPageCount} 页"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = preferences.prefetchPageCount.toFloat(),
                    onValueChange = { viewModel.updatePrefetchCount(it.roundToInt()) },
                    valueRange = 1f..10f,
                    steps = 8
                )
            }
        }

        item {
            SettingsGroupCard(strings.sectionCacheManage) {
                val maxBytes = if (preferences.maxCacheSizeMb > 0) preferences.maxCacheSizeMb * 1024L * 1024L else 1L
                val usageRatio = if (preferences.maxCacheSizeMb > 0) {
                    (cacheStats.totalBytes.toFloat() / maxBytes).coerceIn(0f, 1f)
                } else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (strings.language == AppLanguage.EN) {
                            "Used ${CacheManager.formatBytes(cacheStats.totalBytes)}"
                        } else {
                            "当前占用 ${CacheManager.formatBytes(cacheStats.totalBytes)}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = MonoFontFamily
                    )
                    Text(
                        text = if (preferences.maxCacheSizeMb <= 0) {
                            if (strings.language == AppLanguage.EN) "Limit: ${strings.unlimited}" else "上限：${strings.unlimited}"
                        } else {
                            if (strings.language == AppLanguage.EN) "Limit: ${preferences.maxCacheSizeMb} MB" else "上限：${preferences.maxCacheSizeMb} MB"
                        },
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
                    CacheStatLine(strings.cacheStatPages, cacheStats.pagesBytes)
                    CacheStatLine(strings.cacheStatArchives, cacheStats.archivesBytes)
                    CacheStatLine(strings.cacheStatCovers, cacheStats.coversBytes)
                    CacheStatLine(strings.cacheStatRuntime, cacheStats.runtimeBytes)
                    CacheStatLine(strings.cacheStatEnhanced, cacheStats.enhancedBytes)
                }

                Text(strings.cacheLimitLabel, style = MaterialTheme.typography.labelLarge)
                val cacheOptions = listOf(256L to "256 MB", 512L to "512 MB", 1024L to "1 GB", 2048L to "2 GB", 4096L to "4 GB", 0L to strings.unlimited)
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
                        Text(strings.clearReadingCache, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearCoversCache() },
                        modifier = Modifier.weight(1f).testTag("clear_cover_cache_button")
                    ) {
                        Text(strings.clearCoverCache, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.cleanInvalidCoversNow() },
                    modifier = Modifier.fillMaxWidth().testTag("prune_invalid_covers_button")
                ) {
                    Text(strings.pruneInvalidCovers)
                }
                OutlinedButton(
                    onClick = { viewModel.clearEnhancedCache() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.clearEnhancedCache)
                }
                OutlinedButton(
                    onClick = { viewModel.compactRuntimeStorage() },
                    modifier = Modifier.fillMaxWidth().testTag("compact_runtime_storage_button")
                ) {
                    Text(strings.compactStorage)
                }
                FilledTonalButton(
                    onClick = { showConfirmClearAll = true },
                    modifier = Modifier.fillMaxWidth().testTag("clear_all_cache_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.clearAllCache)
                }
                if (!conciseMode) {
                    Text(
                        text = strings.cacheAutoNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

    if (showConfirmClearAll) {
        AlertDialog(
            onDismissRequest = { showConfirmClearAll = false },
            title = { Text(strings.clearAllCacheTitle) },
            text = { Text(strings.clearAllCacheBody) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllCache()
                        showConfirmClearAll = false
                    }
                ) {
                    Text(strings.confirmClear)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearAll = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun ReadingProgressClearCard(
    readingProgressCount: Int,
    onClearProgress: () -> Unit
) {
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    var showConfirmDialog by remember { mutableStateOf(false) }

    SettingsGroupCard(strings.sectionReadingHistory) {
        if (!conciseMode) {
            Text(
                text = if (strings.language == AppLanguage.EN) {
                    "Currently tracking reading progress for $readingProgressCount titles."
                } else {
                    "当前已记录 $readingProgressCount 部漫画的阅读进度与历史。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
                if (readingProgressCount > 0) {
                    if (strings.language == AppLanguage.EN) {
                        "Clear Progress & History ($readingProgressCount)"
                    } else {
                        "清空阅读进度与最近阅读 ($readingProgressCount 部)"
                    }
                } else strings.clearHistoryEmptyBtn
            )
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(strings.clearHistoryTitle) },
            text = {
                Text(
                    if (strings.language == AppLanguage.EN) {
                        "Clears Recent History and resets progress for $readingProgressCount titles. Bookmarks and files are kept."
                    } else {
                        "将清空「最近阅读」历史并重置 $readingProgressCount 部漫画的阅读页码，不会删除源文件、书签与画质偏好。"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearProgress()
                        showConfirmDialog = false
                    }
                ) {
                    Text(strings.confirmClear)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text(strings.cancel) }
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

    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
    val exportFolderName = remember(preferences.backupExportDirUri, strings.backupFolderUnset) {
        val raw = preferences.backupExportDirUri
        if (raw.isNullOrBlank()) {
            strings.backupFolderUnset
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
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.sectionDisplayLanguage) {
                SwitchPreferenceRow(
                    title = strings.conciseModeTitle,
                    subtitle = strings.conciseModeDesc,
                    checked = preferences.conciseMode,
                    onCheckedChange = { viewModel.updateAdvancedUiSettings(conciseMode = it) },
                    modifier = Modifier.testTag("switch_concise_mode")
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.languageTitle, style = MaterialTheme.typography.labelLarge)
                if (!conciseMode) {
                    Text(
                        text = strings.languageDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = preferences.appLanguage == lang,
                            onClick = { viewModel.updateAdvancedUiSettings(appLanguage = lang) },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("app_language_${lang.name.lowercase()}")
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionBackupFolder) {
                if (!conciseMode) {
                    Text(
                        text = strings.backupFolderDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                        if (preferences.backupExportDirUri.isNullOrBlank()) strings.chooseBackupFolder
                        else strings.changeBackupFolder
                    )
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionBackupExport) {
                if (!conciseMode) {
                    Text(
                        text = strings.backupExportDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BackupCheckboxRow(strings.backupSources, includeSources) { includeSources = it }
                BackupCheckboxRow(strings.backupProgress, includeProgress) { includeProgress = it }
                BackupCheckboxRow(strings.backupPrefs, includePrefs) { includePrefs = it }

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
                    Text(strings.exportZipBtn)
                }
            }
        }

        item {
            SettingsGroupCard(strings.sectionBackupImport) {
                if (!conciseMode) {
                    Text(
                        text = strings.backupImportDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                    Text(strings.importZipBtn)
                }
            }
        }
    }

    pendingImport?.let { pending ->
        val m = pending.manifest
        var impSources by remember(m) { mutableStateOf(m.hasSources) }
        var impProgress by remember(m) { mutableStateOf(m.hasProgressAndBookmarks) }
        var impPrefs by remember(m) { mutableStateOf(m.hasAppPreferences) }

        val timeText = remember(m.exportedAtEpochMs, strings.unknown) {
            if (m.exportedAtEpochMs > 0L) {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(m.exportedAtEpochMs))
            } else strings.unknown
        }

        val impSel = BackupDataSelection(
            includeSources = impSources && m.hasSources,
            includeProgressAndBookmarks = impProgress && m.hasProgressAndBookmarks,
            includeAppPreferences = impPrefs && m.hasAppPreferences
        )

        AlertDialog(
            onDismissRequest = viewModel::dismissPendingImport,
            title = { Text(strings.importDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "$timeText · v${m.appVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (m.hasSources) {
                        BackupCheckboxRow("${strings.backupSources} (${m.sourceCount})", impSources) { impSources = it }
                    }
                    if (m.hasProgressAndBookmarks) {
                        BackupCheckboxRow("${strings.backupProgress} (${m.mangaProgressCount} / ${m.bookmarkMangaCount})", impProgress) {
                            impProgress = it
                        }
                    }
                    if (m.hasAppPreferences) {
                        BackupCheckboxRow(strings.backupPrefs, impPrefs) { impPrefs = it }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = impSel.hasAnySelected && !isBackupBusy,
                    onClick = { viewModel.confirmImportBackup(impSel) }
                ) {
                    Text(strings.confirmImport)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingImport) {
                    Text(strings.cancel)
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
    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current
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
        verticalArrangement = Arrangement.spacedBy(if (conciseMode) 10.dp else 14.dp)
    ) {
        item {
            SettingsGroupCard(strings.appBrandTitle) {
                val versionPrefix = if (strings.language == AppLanguage.EN) "Version" else "版本"
                val versionLine = if (abiLabel.isNotBlank()) {
                    "$versionPrefix：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ABI：$abiLabel"
                } else {
                    "$versionPrefix：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                }
                Text(
                    versionLine,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = MonoFontFamily
                )
                if (!conciseMode) {
                    Text(
                        strings.aboutTagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(strings.aboutFormatsTitle, style = MaterialTheme.typography.labelLarge)
                    Text(
                        strings.aboutFormatsBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SettingsGroupCard(strings.aboutLicenseTitle) {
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
                        text = strings.aboutApacheLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (!conciseMode) {
                    Text(
                        text = strings.aboutLicenseBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                SettingsMenuCategoryItem(
                    title = strings.viewLicensesBtn,
                    subtitle = if (strings.language == AppLanguage.EN) {
                        "${OpenSourceLicenseRegistry.entries.size} entries"
                    } else {
                        "共收录 ${OpenSourceLicenseRegistry.entries.size} 项依赖库、模型权重与字体许可全文"
                    },
                    icon = Icons.Default.Gavel,
                    onClick = onOpenLicenses,
                    modifier = Modifier.testTag("about_open_source_licenses_button")
                )
                SettingsMenuCategoryItem(
                    title = strings.aboutRepoTitle,
                    subtitle = "https://github.com/yexun1995/slippermanga",
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    onClick = {
                        val repoUrl = "https://github.com/yexun1995/slippermanga"
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching {
                            context.startActivity(intent)
                        }.onFailure {
                            val msg = if (strings.language == AppLanguage.EN) {
                                "No browser app found"
                            } else {
                                "未找到可用于打开链接的浏览器"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("about_project_url_button")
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
    val conciseMode = LocalConciseMode.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (conciseMode) 14.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (conciseMode) 8.dp else 10.dp)
        ) {
            Text(
                title,
                style = if (conciseMode) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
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
    val conciseMode = LocalConciseMode.current
    val showSubtitle = !conciseMode && !subtitle.isNullOrBlank()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (showSubtitle) {
                Text(subtitle!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val strings = LocalAppStrings.current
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
                            text = action.localizedLabel(strings),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (action == selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}
