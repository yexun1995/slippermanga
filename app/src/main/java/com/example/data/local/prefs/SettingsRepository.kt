package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.Anime4kMode
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.data.model.DirectorySortOrder
import com.example.data.model.EnhancementType
import com.example.data.model.GestureSettings
import com.example.data.model.LanraragiSortOrder
import com.example.data.model.NetworkLoadMode
import com.example.data.model.OpdsBrowserViewMode
import com.example.data.model.OpdsSortOrder
import com.example.data.model.OrientationPolicy
import com.example.data.model.PageLayout
import com.example.data.model.PageTurnStyle
import com.example.data.model.PdfRenderQuality
import com.example.data.model.PerformanceDegradePolicy
import com.example.data.model.PlainScaleAlgorithm
import com.example.data.model.ReaderBackground
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.ThemeMode
import com.example.data.model.ThemePreset
import com.example.data.model.Waifu2xPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "slipper_manga_prefs")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val OLED_PURE_BLACK = booleanPreferencesKey("oled_pure_black")
        val CONCISE_MODE = booleanPreferencesKey("concise_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val BACKUP_EXPORT_DIR_URI = stringPreferencesKey("backup_export_dir_uri")
        val BOOKSHELF_MODE = stringPreferencesKey("bookshelf_mode")
        val LIBRARY_GRID_COLS = intPreferencesKey("library_grid_cols")
        val SHOW_LIBRARY_HERO_BANNER = booleanPreferencesKey("show_library_hero_banner")
        val SHOW_LIBRARY_HERO_IMAGE = booleanPreferencesKey("show_library_hero_image")
        val LAST_COVER_CLEANUP_AT = longPreferencesKey("last_cover_cleanup_at")
        val REMEMBER_LAST_DIR = booleanPreferencesKey("remember_last_dir")
        val LAST_DIR_SOURCE_ID = stringPreferencesKey("last_dir_source_id")
        val LAST_DIR_STACK_JSON = stringPreferencesKey("last_dir_stack_json")
        val DIR_SORT_ORDER = stringPreferencesKey("dir_sort_order")
        val LANRARAGI_SORT_ORDER = stringPreferencesKey("lanraragi_sort_order")
        val OPDS_SORT_ORDER = stringPreferencesKey("opds_sort_order")
        val OPDS_BROWSER_VIEW_MODE = stringPreferencesKey("opds_browser_view_mode")
        val SHOW_HIDDEN_FILES = booleanPreferencesKey("show_hidden_files")
        val AUTO_GEN_COVERS = booleanPreferencesKey("auto_gen_covers")

        val DEFAULT_READING_MODE = stringPreferencesKey("default_reading_mode")
        val DEFAULT_PAGE_LAYOUT = stringPreferencesKey("default_page_layout")
        val DUAL_PAGE_SEPARATE_COVER = booleanPreferencesKey("dual_page_separate_cover")
        val DEFAULT_SCALE_FIT = stringPreferencesKey("default_scale_fit")
        val READER_BACKGROUND = stringPreferencesKey("reader_background")
        val ORIENTATION_POLICY = stringPreferencesKey("orientation_policy")
        val DEFAULT_CROP_MARGINS = booleanPreferencesKey("default_crop_margins")
        val DEFAULT_PDF_QUALITY = stringPreferencesKey("default_pdf_quality")
        val DEFAULT_WARM_EYE_CARE = floatPreferencesKey("default_warm_eye_care")
        val DEFAULT_INVERT_COLORS = booleanPreferencesKey("default_invert_colors")

        val DEFAULT_ENHANCEMENT = stringPreferencesKey("default_enhancement")
        val DEFAULT_PLAIN_SCALE = stringPreferencesKey("default_plain_scale")
        val DEFAULT_W2X_PRESET = stringPreferencesKey("default_w2x_preset")
        val DEFAULT_W2X_NOISE = intPreferencesKey("default_w2x_noise")
        val DEFAULT_W2X_SCALE = floatPreferencesKey("default_w2x_scale")
        val DEFAULT_A4K_MODE = stringPreferencesKey("default_a4k_mode")
        val DEFAULT_A4K_THIN_LINES = booleanPreferencesKey("default_a4k_thin_lines")
        val DEFAULT_A4K_DARKEN_LINES = booleanPreferencesKey("default_a4k_darken_lines")
        val ENHANCEMENT_TRANSITION_ENABLED = booleanPreferencesKey("enhancement_transition_enabled")
        val ENHANCEMENT_INTERVAL_MS = intPreferencesKey("enhancement_interval_ms")
        val PERFORMANCE_DEGRADE_POLICY = stringPreferencesKey("performance_degrade_policy")
        val CUSTOM_W2X_MODEL_PATH = stringPreferencesKey("custom_w2x_model_path")
        val CUSTOM_W2X_MODEL_NAME = stringPreferencesKey("custom_w2x_model_name")
        val DEFAULT_NETWORK_MODE = stringPreferencesKey("default_network_mode")
        val PREFETCH_COUNT = intPreferencesKey("prefetch_count")
        val MAX_CACHE_MB = longPreferencesKey("max_cache_mb")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_STATUS_OVERLAY = booleanPreferencesKey("show_status_overlay")
        val PAGE_TURN_ANIMATION = booleanPreferencesKey("page_turn_animation")
        val PAGE_TURN_STYLE = stringPreferencesKey("page_turn_style")
        val PAGE_TURN_DURATION_MS = intPreferencesKey("page_turn_duration_ms")
        val GESTURE_SETTINGS_JSON = stringPreferencesKey("gesture_settings_json")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { decodePrefs(it) }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        context.dataStore.edit { mutable ->
            val current = decodePrefs(mutable)
            val updated = transform(current)
            mutable[Keys.THEME_MODE] = updated.themeMode.name
            mutable[Keys.THEME_PRESET] = updated.themePreset.name
            mutable[Keys.OLED_PURE_BLACK] = updated.oledPureBlack
            mutable[Keys.CONCISE_MODE] = updated.conciseMode
            mutable[Keys.APP_LANGUAGE] = updated.appLanguage.name
            if (!updated.backupExportDirUri.isNullOrBlank()) {
                mutable[Keys.BACKUP_EXPORT_DIR_URI] = updated.backupExportDirUri
            } else {
                mutable.remove(Keys.BACKUP_EXPORT_DIR_URI)
            }
            mutable[Keys.BOOKSHELF_MODE] = updated.bookshelfMode.name
            mutable[Keys.LIBRARY_GRID_COLS] = updated.libraryGridColumns
            mutable[Keys.SHOW_LIBRARY_HERO_BANNER] = updated.showLibraryHeroBanner
            mutable[Keys.SHOW_LIBRARY_HERO_IMAGE] = updated.showLibraryHeroImage
            mutable[Keys.LAST_COVER_CLEANUP_AT] = updated.lastCoverCleanupAt
            mutable[Keys.REMEMBER_LAST_DIR] = updated.rememberLastDirectory
            if (updated.lastDirectorySourceId != null) {
                mutable[Keys.LAST_DIR_SOURCE_ID] = updated.lastDirectorySourceId
            } else {
                mutable.remove(Keys.LAST_DIR_SOURCE_ID)
            }
            mutable[Keys.LAST_DIR_STACK_JSON] = json.encodeToString(updated.lastDirectoryStack)
            mutable[Keys.DIR_SORT_ORDER] = updated.directorySortOrder.name
            mutable[Keys.LANRARAGI_SORT_ORDER] = updated.lanraragiSortOrder.name
            mutable[Keys.OPDS_SORT_ORDER] = updated.opdsSortOrder.name
            mutable[Keys.OPDS_BROWSER_VIEW_MODE] = updated.opdsBrowserViewMode.name
            mutable[Keys.SHOW_HIDDEN_FILES] = updated.showHiddenFiles
            mutable[Keys.AUTO_GEN_COVERS] = updated.autoGenerateCoversDefault

            mutable[Keys.DEFAULT_READING_MODE] = updated.defaultReadingMode.name
            mutable[Keys.DEFAULT_PAGE_LAYOUT] = updated.defaultPageLayout.name
            mutable[Keys.DUAL_PAGE_SEPARATE_COVER] = updated.dualPageSeparateCover
            mutable[Keys.DEFAULT_SCALE_FIT] = updated.defaultScaleFitMode.name
            mutable[Keys.READER_BACKGROUND] = updated.readerBackground.name
            mutable[Keys.ORIENTATION_POLICY] = updated.orientationPolicy.name
            mutable[Keys.DEFAULT_CROP_MARGINS] = updated.defaultCropMargins
            mutable[Keys.DEFAULT_PDF_QUALITY] = updated.defaultPdfQuality.name
            mutable[Keys.DEFAULT_WARM_EYE_CARE] = updated.defaultWarmEyeCare
            mutable[Keys.DEFAULT_INVERT_COLORS] = updated.defaultInvertColors

            mutable[Keys.DEFAULT_ENHANCEMENT] = updated.defaultEnhancementType.name
            mutable[Keys.DEFAULT_PLAIN_SCALE] = updated.defaultPlainScaleAlgorithm.name
            mutable[Keys.DEFAULT_W2X_PRESET] = updated.defaultWaifu2xPreset.name
            mutable[Keys.DEFAULT_W2X_NOISE] = updated.defaultWaifu2xNoise
            mutable[Keys.DEFAULT_W2X_SCALE] = updated.defaultWaifu2xScale
            mutable[Keys.DEFAULT_A4K_MODE] = updated.defaultAnime4kMode.name
            mutable[Keys.DEFAULT_A4K_THIN_LINES] = updated.defaultAnime4kThinLines
            mutable[Keys.DEFAULT_A4K_DARKEN_LINES] = updated.defaultAnime4kDarkenLines
            mutable[Keys.ENHANCEMENT_TRANSITION_ENABLED] = updated.enhancementTransitionEnabled
            mutable[Keys.ENHANCEMENT_INTERVAL_MS] = updated.enhancementIntervalMs
            mutable[Keys.PERFORMANCE_DEGRADE_POLICY] = updated.performanceDegradePolicy.name
            if (!updated.customWaifu2xModelPath.isNullOrBlank()) {
                mutable[Keys.CUSTOM_W2X_MODEL_PATH] = updated.customWaifu2xModelPath
            } else {
                mutable.remove(Keys.CUSTOM_W2X_MODEL_PATH)
            }
            if (!updated.customWaifu2xModelName.isNullOrBlank()) {
                mutable[Keys.CUSTOM_W2X_MODEL_NAME] = updated.customWaifu2xModelName
            } else {
                mutable.remove(Keys.CUSTOM_W2X_MODEL_NAME)
            }
            mutable[Keys.DEFAULT_NETWORK_MODE] = updated.defaultNetworkLoadMode.name
            mutable[Keys.PREFETCH_COUNT] = updated.prefetchPageCount
            mutable[Keys.MAX_CACHE_MB] = updated.maxCacheSizeMb
            mutable[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            mutable[Keys.SHOW_STATUS_OVERLAY] = updated.showReaderStatusOverlay
            mutable[Keys.PAGE_TURN_ANIMATION] = updated.pageTurnAnimation
            mutable[Keys.PAGE_TURN_STYLE] = updated.pageTurnStyle.name
            mutable[Keys.PAGE_TURN_DURATION_MS] = updated.pageTurnDurationMs
            mutable[Keys.GESTURE_SETTINGS_JSON] = json.encodeToString(updated.gestureSettings)
        }
    }

    private fun decodePrefs(prefs: Preferences): AppPreferences {
        val gestureJson = prefs[Keys.GESTURE_SETTINGS_JSON]
        val gestures = if (!gestureJson.isNullOrBlank()) {
            runCatching { json.decodeFromString<GestureSettings>(gestureJson) }
                .getOrDefault(GestureSettings())
        } else {
            GestureSettings()
        }

        val stackJson = prefs[Keys.LAST_DIR_STACK_JSON]
        val dirStack = if (!stackJson.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<String>>(stackJson) }.getOrDefault(emptyList())
        } else emptyList()

        return AppPreferences(
            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.DARK),
            themePreset = ThemePreset.parseLegacy(prefs[Keys.THEME_PRESET]),
            oledPureBlack = prefs[Keys.OLED_PURE_BLACK] ?: false,
            conciseMode = prefs[Keys.CONCISE_MODE] ?: false,
            appLanguage = enumOrDefault(prefs[Keys.APP_LANGUAGE], AppLanguage.ZH),
            backupExportDirUri = prefs[Keys.BACKUP_EXPORT_DIR_URI],
            bookshelfMode = enumOrDefault(prefs[Keys.BOOKSHELF_MODE], BookshelfMode.CLASSIC),
            libraryGridColumns = prefs[Keys.LIBRARY_GRID_COLS] ?: 0,
            showLibraryHeroBanner = prefs[Keys.SHOW_LIBRARY_HERO_BANNER] ?: true,
            showLibraryHeroImage = prefs[Keys.SHOW_LIBRARY_HERO_IMAGE] ?: true,
            lastCoverCleanupAt = prefs[Keys.LAST_COVER_CLEANUP_AT] ?: 0L,
            rememberLastDirectory = prefs[Keys.REMEMBER_LAST_DIR] ?: true,
            lastDirectorySourceId = prefs[Keys.LAST_DIR_SOURCE_ID],
            lastDirectoryStack = dirStack,
            directorySortOrder = enumOrDefault(prefs[Keys.DIR_SORT_ORDER], DirectorySortOrder.NAME_ASC),
            lanraragiSortOrder = enumOrDefault(prefs[Keys.LANRARAGI_SORT_ORDER], LanraragiSortOrder.NAME_ASC),
            opdsSortOrder = enumOrDefault(prefs[Keys.OPDS_SORT_ORDER], OpdsSortOrder.NAME_ASC),
            opdsBrowserViewMode = enumOrDefault(prefs[Keys.OPDS_BROWSER_VIEW_MODE], OpdsBrowserViewMode.DETAILED_LIST),
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN_FILES] ?: false,
            autoGenerateCoversDefault = prefs[Keys.AUTO_GEN_COVERS] ?: true,
            defaultReadingMode = enumOrDefault(prefs[Keys.DEFAULT_READING_MODE], ReadingMode.PAGED_RTL),
            defaultPageLayout = enumOrDefault(prefs[Keys.DEFAULT_PAGE_LAYOUT], PageLayout.SINGLE),
            dualPageSeparateCover = prefs[Keys.DUAL_PAGE_SEPARATE_COVER] ?: true,
            defaultScaleFitMode = enumOrDefault(prefs[Keys.DEFAULT_SCALE_FIT], ScaleFitMode.FIT_SCREEN),
            readerBackground = enumOrDefault(prefs[Keys.READER_BACKGROUND], ReaderBackground.AMOLED_BLACK),
            orientationPolicy = enumOrDefault(prefs[Keys.ORIENTATION_POLICY], OrientationPolicy.SYSTEM),
            defaultCropMargins = prefs[Keys.DEFAULT_CROP_MARGINS] ?: false,
            defaultPdfQuality = enumOrDefault(prefs[Keys.DEFAULT_PDF_QUALITY], PdfRenderQuality.HD_CRISP),
            defaultWarmEyeCare = prefs[Keys.DEFAULT_WARM_EYE_CARE] ?: 0f,
            defaultInvertColors = prefs[Keys.DEFAULT_INVERT_COLORS] ?: false,
            defaultEnhancementType = enumOrDefault(prefs[Keys.DEFAULT_ENHANCEMENT], EnhancementType.NONE),
            defaultPlainScaleAlgorithm = enumOrDefault(prefs[Keys.DEFAULT_PLAIN_SCALE], PlainScaleAlgorithm.LANCZOS3),
            defaultWaifu2xPreset = enumOrDefault(prefs[Keys.DEFAULT_W2X_PRESET], Waifu2xPreset.UPCONV7_ANIME_2X),
            defaultWaifu2xNoise = prefs[Keys.DEFAULT_W2X_NOISE] ?: 1,
            defaultWaifu2xScale = prefs[Keys.DEFAULT_W2X_SCALE] ?: 2.0f,
            defaultAnime4kMode = Anime4kMode.parseLegacy(prefs[Keys.DEFAULT_A4K_MODE]),
            defaultAnime4kThinLines = prefs[Keys.DEFAULT_A4K_THIN_LINES] ?: false,
            defaultAnime4kDarkenLines = prefs[Keys.DEFAULT_A4K_DARKEN_LINES] ?: false,
            enhancementTransitionEnabled = prefs[Keys.ENHANCEMENT_TRANSITION_ENABLED] ?: true,
            enhancementIntervalMs = prefs[Keys.ENHANCEMENT_INTERVAL_MS] ?: 250,
            performanceDegradePolicy = enumOrDefault(prefs[Keys.PERFORMANCE_DEGRADE_POLICY], PerformanceDegradePolicy.AUTO),
            customWaifu2xModelPath = prefs[Keys.CUSTOM_W2X_MODEL_PATH],
            customWaifu2xModelName = prefs[Keys.CUSTOM_W2X_MODEL_NAME],
            defaultNetworkLoadMode = enumOrDefault(prefs[Keys.DEFAULT_NETWORK_MODE], NetworkLoadMode.STREAM_PREFETCH),
            prefetchPageCount = prefs[Keys.PREFETCH_COUNT] ?: 3,
            maxCacheSizeMb = prefs[Keys.MAX_CACHE_MB] ?: 1024L,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            showReaderStatusOverlay = prefs[Keys.SHOW_STATUS_OVERLAY] ?: true,
            pageTurnAnimation = prefs[Keys.PAGE_TURN_ANIMATION] ?: true,
            pageTurnStyle = enumOrDefault(prefs[Keys.PAGE_TURN_STYLE], PageTurnStyle.SLIDE),
            pageTurnDurationMs = (prefs[Keys.PAGE_TURN_DURATION_MS] ?: 280).coerceIn(100, 700),
            gestureSettings = gestures
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, defaultVal: T): T {
        if (raw.isNullOrBlank()) return defaultVal
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(defaultVal)
    }
}
