package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.model.Anime4kMode
import com.example.data.model.AppLanguage
import com.example.data.model.BookshelfMode
import com.example.data.model.DirectorySortOrder
import com.example.data.model.EdgeSlideAction
import com.example.data.model.EnhancementType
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
import com.example.data.model.ReaderAction
import com.example.data.model.ReaderBackground
import com.example.data.model.ReadingMode
import com.example.data.model.ScaleFitMode
import com.example.data.model.ThemeMode
import com.example.data.model.ThemePreset
import com.example.data.model.Waifu2xPreset

data class AppStrings(
    val language: AppLanguage,
    // Navigation tabs
    val navLibrary: String,
    val navRecent: String,
    val navDirectoryBrowser: String,
    val navSettings: String,
    // Common
    val back: String,
    val refresh: String,
    val home: String,
    val addMount: String,
    val clear: String,
    val cancel: String,
    val confirm: String,
    val close: String,
    val all: String,
    val unlimited: String,
    val adaptive: String,
    val search: String,
    val on: String,
    val off: String,
    val unknown: String,
    // Settings root & subpage titles
    val settingsTitle: String,
    val settingsCatAppearance: String,
    val settingsCatReader: String,
    val settingsCatEnhancement: String,
    val settingsCatGestures: String,
    val settingsCatNetworkCache: String,
    val settingsCatAdvanced: String,
    val settingsCatAbout: String,
    val settingsCatLicenses: String,
    // Appearance & Directory
    val sectionAppearance: String,
    val themeMode: String,
    val oledPureBlack: String,
    val oledPureBlackDesc: String,
    val themePreset: String,
    val bookshelfMode: String,
    val gridColumns: String,
    val showHeroBanner: String,
    val showHeroBannerDesc: String,
    val showHeroImage: String,
    val showHeroImageDesc: String,
    val sectionDirectoryFiles: String,
    val rememberLastDir: String,
    val rememberLastDirDesc: String,
    val dirSortOrder: String,
    val lrrSortOrder: String,
    val lrrSortNote: String,
    val showHiddenFiles: String,
    val showHiddenFilesDesc: String,
    val autoGenCovers: String,
    val autoGenCoversDesc: String,
    // Reader general
    val sectionPagingLayout: String,
    val defaultReadingMode: String,
    val defaultPageLayout: String,
    val separateCover: String,
    val separateCoverDesc: String,
    val defaultScaleFit: String,
    val sectionCanvasAssist: String,
    val readerBackground: String,
    val orientationPolicy: String,
    val autoCropMargins: String,
    val autoCropMarginsDesc: String,
    val pageTurnAnim: String,
    val pageTurnAnimDesc: String,
    val pageTurnStyle: String,
    val keepScreenOn: String,
    val statusOverlay: String,
    val statusOverlayDesc: String,
    val sectionPdfEngine: String,
    val pdfEngineDesc: String,
    // Enhancement & Color
    val sectionEnhancementEngine: String,
    val defaultEnhancementRoute: String,
    val plainScaleDefault: String,
    val sectionAnime4k: String,
    val anime4kIntro: String,
    val anime4kThinLines: String,
    val anime4kThinLinesDesc: String,
    val anime4kDarkenLines: String,
    val anime4kDarkenLinesDesc: String,
    val sectionWaifu2x: String,
    val waifu2xIntro: String,
    val currentDescPrefix: String,
    val sectionPerfPolicy: String,
    val enhanceTransition: String,
    val enhanceTransitionDesc: String,
    val enhanceDebounceDesc: String,
    val degradePolicy: String,
    val sectionModelWeights: String,
    val builtinModelLabel: String,
    val customModelPrefix: String,
    val modelImportDesc: String,
    val importModelBtn: String,
    val resetModelBtn: String,
    val sectionColorFilter: String,
    val warmEyeCare: String,
    val invertColors: String,
    val invertColorsDesc: String,
    // Gestures
    val sectionTapZones: String,
    val tapZoneHint: String,
    val sectionExtraGestures: String,
    val doubleTap: String,
    val longPress: String,
    val twoFingerTap: String,
    val swipeUp: String,
    val swipeDown: String,
    val leftEdgeSlide: String,
    val rightEdgeSlide: String,
    val volumeKeys: String,
    val volumeKeysInvert: String,
    val gesturePresetClassic: String,
    val gesturePresetThumb: String,
    val gesturePresetWebtoon: String,
    val pickActionTitle: String,
    // Network & Cache
    val sectionNetworkLoad: String,
    val sectionCacheManage: String,
    val cacheLimitLabel: String,
    val clearReadingCache: String,
    val clearCoverCache: String,
    val pruneInvalidCovers: String,
    val clearEnhancedCache: String,
    val compactStorage: String,
    val clearAllCache: String,
    val cacheAutoNote: String,
    val cacheStatPages: String,
    val cacheStatArchives: String,
    val cacheStatCovers: String,
    val cacheStatRuntime: String,
    val cacheStatEnhanced: String,
    val clearAllCacheTitle: String,
    val clearAllCacheBody: String,
    val confirmClear: String,
    val sectionReadingHistory: String,
    val clearHistoryTitle: String,
    val clearHistoryConfirmTitle: String,
    val clearHistoryEmptyBtn: String,
    // Advanced
    val sectionDisplayLanguage: String,
    val conciseModeTitle: String,
    val conciseModeDesc: String,
    val languageTitle: String,
    val languageDesc: String,
    val sectionBackupFolder: String,
    val backupFolderDesc: String,
    val backupFolderUnset: String,
    val chooseBackupFolder: String,
    val changeBackupFolder: String,
    val sectionBackupExport: String,
    val backupExportDesc: String,
    val backupSources: String,
    val backupProgress: String,
    val backupPrefs: String,
    val exportZipBtn: String,
    val sectionBackupImport: String,
    val backupImportDesc: String,
    val importZipBtn: String,
    val importDialogTitle: String,
    val confirmImport: String,
    // About & Licenses
    val appBrandTitle: String,
    val aboutTagline: String,
    val aboutFormatsTitle: String,
    val aboutFormatsBody: String,
    val aboutLicenseTitle: String,
    val aboutApacheLabel: String,
    val aboutLicenseBody: String,
    val aboutRepoTitle: String,
    val viewLicensesBtn: String,
    val licensesHeaderTitle: String,
    val licensesSearchPlaceholder: String,
    // Recent History
    val recentClearBtn: String,
    val recentEmptyTitle: String,
    val recentEmptyDesc: String,
    val recentGoLibrary: String,
    val recentUnmountedSource: String,
    // Directory Browser
    val dirEmptyTitle: String,
    val dirGroupLocal: String,
    val dirGroupLan: String,
    val dirGroupOnline: String,
    // Library
    val libBookmarks: String,
    val libGoSources: String,
    val libEmptyTitle: String
)

val ZhAppStrings = AppStrings(
    language = AppLanguage.ZH,
    navLibrary = "书架",
    navRecent = "最近阅读",
    navDirectoryBrowser = "目录浏览",
    navSettings = "设置",
    back = "返回上一页",
    refresh = "刷新",
    home = "回到目录首页",
    addMount = "添加挂载目录",
    clear = "清空",
    cancel = "取消",
    confirm = "确认",
    close = "关闭",
    all = "全部",
    unlimited = "不限",
    adaptive = "自适应",
    search = "搜索",
    on = "开",
    off = "关",
    unknown = "未知",
    settingsTitle = "设置",
    settingsCatAppearance = "外观与目录浏览",
    settingsCatReader = "阅读器常规设置",
    settingsCatEnhancement = "画质增强与色彩渲染",
    settingsCatGestures = "触控热区与快捷手势",
    settingsCatNetworkCache = "网络加载与缓存管理",
    settingsCatAdvanced = "高级",
    settingsCatAbout = "关于拖鞋漫画",
    settingsCatLicenses = "第三方开源许可",
    sectionAppearance = "界面外观",
    themeMode = "主题模式",
    oledPureBlack = "深色时启用 OLED 纯黑背景",
    oledPureBlackDesc = "将深色背景与底栏纯黑化 (#000000)",
    themePreset = "配色主题",
    bookshelfMode = "书架模式",
    gridColumns = "书架封面网格列数",
    showHeroBanner = "显示书架顶部推荐区域",
    showHeroBannerDesc = "关闭后展示更多封面网格",
    showHeroImage = "顶部背景跟随最近阅读封面",
    showHeroImageDesc = "关闭后仅保留纯色渐变卡片",
    sectionDirectoryFiles = "目录浏览与文件管理",
    rememberLastDir = "启动时保持上次访问的目录",
    rememberLastDirDesc = "重新打开时自动恢复上次停留的文件夹",
    dirSortOrder = "目录文件排序方式",
    lrrSortOrder = "LANraragi 独立排序方式",
    lrrSortNote = "仅作用于 LANraragi 书库，与常规目录独立。",
    showHiddenFiles = "显示隐藏文件 (以 . 开头)",
    showHiddenFilesDesc = "默认过滤系统隐藏文件与缓存目录",
    autoGenCovers = "浏览或打开时自动生成本地封面",
    autoGenCoversDesc = "不预先全盘遍历网络目录，按需提取首页",
    sectionPagingLayout = "翻页与排版默认值",
    defaultReadingMode = "默认阅读方向",
    defaultPageLayout = "默认单双页排版",
    separateCover = "双页模式下封面单独显示",
    separateCoverDesc = "避免封面与正文第 2 页错位",
    defaultScaleFit = "默认画面缩放适应",
    sectionCanvasAssist = "画布、方向与辅助",
    readerBackground = "阅读画布背景色",
    orientationPolicy = "默认屏幕方向策略",
    autoCropMargins = "默认自动裁切白边",
    autoCropMarginsDesc = "去除页面四周多余空白边框",
    pageTurnAnim = "翻页平滑过渡动画",
    pageTurnAnimDesc = "关闭可实现瞬时切页",
    pageTurnStyle = "翻页动画风格",
    keepScreenOn = "阅读时保持屏幕常亮",
    statusOverlay = "底部极简状态角标",
    statusOverlayDesc = "显示页码、时间与增强状态",
    sectionPdfEngine = "PDF 渲染质量",
    pdfEngineDesc = "针对扫描与图文 PDF 提供更清晰的渲染精度",
    sectionEnhancementEngine = "默认画质增强引擎",
    defaultEnhancementRoute = "新漫画默认增强方式",
    plainScaleDefault = "普通缩放算法",
    sectionAnime4k = "路线 A：Anime4K 实时增强",
    anime4kIntro = "低延迟实时线条优化与抗锯齿",
    anime4kThinLines = "默认细化线条",
    anime4kThinLinesDesc = "收窄模糊粗线，让线稿更利落",
    anime4kDarkenLines = "默认线条加黑",
    anime4kDarkenLinesDesc = "压暗墨线笔画，保持白底干净",
    sectionWaifu2x = "路线 B：Waifu2x 离线超分",
    waifu2xIntro = "离线 CNN 降噪与 2× 超分辨率预设",
    currentDescPrefix = "当前说明：",
    sectionPerfPolicy = "性能与降级策略",
    enhanceTransition = "画质增强过渡动画",
    enhanceTransitionDesc = "先显示原图，增强完成后平滑淡入",
    enhanceDebounceDesc = "连续快速翻页时跳过中间页推理",
    degradePolicy = "低端设备降级策略",
    sectionModelWeights = "模型权重管理",
    builtinModelLabel = "当前权重：内置 Waifu2x UpConv7 权重（离线）",
    customModelPrefix = "当前自定义模型：",
    modelImportDesc = "支持导入本地 .tflite 或 .json 模型，完全离线。",
    importModelBtn = "导入/替换模型权重",
    resetModelBtn = "恢复内置权重",
    sectionColorFilter = "默认色彩与护眼",
    warmEyeCare = "默认暖色护眼滤镜",
    invertColors = "默认开启反色夜间模式",
    invertColorsDesc = "将白底黑字反转呈现",
    sectionTapZones = "快捷方案与九宫格热区",
    tapZoneHint = "点击九宫格任意区域自定义操作：",
    sectionExtraGestures = "进阶手势与物理按键",
    doubleTap = "双击画面",
    longPress = "长按画面",
    twoFingerTap = "双指轻触",
    swipeUp = "上滑手势",
    swipeDown = "下滑手势",
    leftEdgeSlide = "左边缘上下滑动",
    rightEdgeSlide = "右边缘上下滑动",
    volumeKeys = "音量键翻页",
    volumeKeysInvert = "反转音量键方向",
    gesturePresetClassic = "经典九宫格",
    gesturePresetThumb = "单手拇指阅读",
    gesturePresetWebtoon = "条漫沉浸",
    pickActionTitle = "选择手势绑定操作",
    sectionNetworkLoad = "网络漫画加载方式",
    sectionCacheManage = "缓存大小限制与清理",
    cacheLimitLabel = "磁盘缓存上限",
    clearReadingCache = "清阅读缓存",
    clearCoverCache = "清封面缓存",
    pruneInvalidCovers = "清理已删除源文件的失效封面",
    clearEnhancedCache = "清除增强内存与磁盘缓存",
    compactStorage = "整理压缩数据库与运行时缓存",
    clearAllCache = "一键清空全部缓存",
    cacheAutoNote = "软件会定期自动清理已删除漫画的过期封面。",
    cacheStatPages = "流式预读页面缓存",
    cacheStatArchives = "完整归档离线缓存",
    cacheStatCovers = "WebP 压缩封面缓存",
    cacheStatRuntime = "目录索引压缩缓存",
    cacheStatEnhanced = "画质增强缓存",
    clearAllCacheTitle = "清空全部缓存？",
    clearAllCacheBody = "将删除已下载归档、页面缓存、封面与增强缓存，不影响阅读进度与偏好。",
    confirmClear = "确认清空",
    sectionReadingHistory = "阅读进度与历史记录",
    clearHistoryTitle = "清空阅读进度与最近阅读历史？",
    clearHistoryConfirmTitle = "确认清空",
    clearHistoryEmptyBtn = "暂无阅读进度与最近阅读历史",
    sectionDisplayLanguage = "界面与语言",
    conciseModeTitle = "简洁模式",
    conciseModeDesc = "底栏仅显示图标，隐藏菜单中的详细说明文本并优化排版",
    languageTitle = "语言 / Language",
    languageDesc = "切换应用显示语言（立即生效）",
    sectionBackupFolder = "备份存储文件夹",
    backupFolderDesc = "导出的 .zip 备份包将保存至指定文件夹。",
    backupFolderUnset = "尚未设置（首次导出时选择）",
    chooseBackupFolder = "选择本地备份文件夹",
    changeBackupFolder = "更改本地备份文件夹",
    sectionBackupExport = "数据导出 (.zip)",
    backupExportDesc = "勾选需要打包导出的数据：",
    backupSources = "已挂载的漫画目录来源",
    backupProgress = "阅读进度、收藏与书签",
    backupPrefs = "常规、画质与手势偏好",
    exportZipBtn = "导出选中数据为 ZIP 备份",
    sectionBackupImport = "数据导入与恢复",
    backupImportDesc = "从 .zip 备份文件恢复选中的数据。",
    importZipBtn = "选择备份文件 (.zip) 导入",
    importDialogTitle = "选择要导入的数据类别",
    confirmImport = "确认导入",
    appBrandTitle = "拖鞋漫画 · Slipper Manga",
    aboutTagline = "面向本地与私有局域网漫库设计的轻量高画质漫画阅读器。",
    aboutFormatsTitle = "支持协议与载体格式",
    aboutFormatsBody = "• 漫画归档：ZIP / CBZ、RAR (RAR4 / RAR5) / CBR、7Z / CB7、PDF\n• 目录直读：JPG / PNG / WebP / GIF（支持动图）\n• 网络协议：SMBv3、WebDAV、OPDS 1.2 / 2.0、LANraragi、FTP、HTTP\n• 离线画质增强：Anime4K 与 Waifu2x",
    aboutLicenseTitle = "开源协议与第三方许可",
    aboutApacheLabel = "主项目基于 Apache License 2.0 开源",
    aboutLicenseBody = "自研源码基于 Apache-2.0 开源；RAR4 / RAR5 解析采用 libarchive（BSD-2-Clause / Apache-2.0）；Waifu2x 模型与 Anime4K 算法遵循 MIT；内置字体遵循 SIL OFL-1.1。",
    aboutRepoTitle = "项目地址",
    viewLicensesBtn = "查看第三方开源许可",
    licensesHeaderTitle = "本软件基于 Apache License 2.0 开源",
    licensesSearchPlaceholder = "搜索库名、坐标、版权方或协议...",
    recentClearBtn = "清空历史",
    recentEmptyTitle = "暂无最近阅读记录",
    recentEmptyDesc = "打开任意漫画开始阅读后，阅读进度与历史将自动显示在这里。",
    recentGoLibrary = "前往书架",
    recentUnmountedSource = "未挂载目录",
    dirEmptyTitle = "尚未添加漫画目录",
    dirGroupLocal = "本地目录",
    dirGroupLan = "局域网与远程存储",
    dirGroupOnline = "在线书库与目录",
    libBookmarks = "书签",
    libGoSources = "去挂载目录",
    libEmptyTitle = "书架暂无内容"
)

val EnAppStrings = AppStrings(
    language = AppLanguage.EN,
    navLibrary = "Library",
    navRecent = "Recent",
    navDirectoryBrowser = "Folders",
    navSettings = "Settings",
    back = "Back",
    refresh = "Refresh",
    home = "Home",
    addMount = "Add source",
    clear = "Clear",
    cancel = "Cancel",
    confirm = "Confirm",
    close = "Close",
    all = "All",
    unlimited = "Unlimited",
    adaptive = "Auto",
    search = "Search",
    on = "On",
    off = "Off",
    unknown = "Unknown",
    settingsTitle = "Settings",
    settingsCatAppearance = "Appearance & Folders",
    settingsCatReader = "Reader Settings",
    settingsCatEnhancement = "Enhancement & Color",
    settingsCatGestures = "Touch Zones & Gestures",
    settingsCatNetworkCache = "Network & Cache",
    settingsCatAdvanced = "Advanced",
    settingsCatAbout = "About Slipper Manga",
    settingsCatLicenses = "Open-Source Licenses",
    sectionAppearance = "Appearance",
    themeMode = "Theme Mode",
    oledPureBlack = "OLED Pure Black in Dark Mode",
    oledPureBlackDesc = "Use true black (#000000) backgrounds and bars",
    themePreset = "Color Theme",
    bookshelfMode = "Bookshelf Mode",
    gridColumns = "Grid Columns",
    showHeroBanner = "Show Top Continue Banner",
    showHeroBannerDesc = "Hide to show more cover tiles",
    showHeroImage = "Use Latest Cover as Banner Background",
    showHeroImageDesc = "Hide image and keep gradient only",
    sectionDirectoryFiles = "Folders & Files",
    rememberLastDir = "Remember Last Visited Folder",
    rememberLastDirDesc = "Restore the last folder on launch",
    dirSortOrder = "Directory Sort Order",
    lrrSortOrder = "LANraragi Sort Order",
    lrrSortNote = "Applies only to LANraragi sources.",
    showHiddenFiles = "Show Hidden Files (starting with .)",
    showHiddenFilesDesc = "Hide system files and thumbnail folders by default",
    autoGenCovers = "Auto-Generate Local Covers on Browse",
    autoGenCoversDesc = "Extract covers on demand without crawling everything",
    sectionPagingLayout = "Paging & Layout Defaults",
    defaultReadingMode = "Default Reading Direction",
    defaultPageLayout = "Default Page Layout",
    separateCover = "Show Cover Alone in Double-Page Mode",
    separateCoverDesc = "Prevent cover misalignment with page 2",
    defaultScaleFit = "Default Scale Fit",
    sectionCanvasAssist = "Canvas, Orientation & Assist",
    readerBackground = "Canvas Background",
    orientationPolicy = "Orientation Policy",
    autoCropMargins = "Auto-Crop White Margins",
    autoCropMarginsDesc = "Trim blank borders around scanned pages",
    pageTurnAnim = "Smooth Page-Turn Animation",
    pageTurnAnimDesc = "Turn off for instant page switching",
    pageTurnStyle = "Animation Style",
    keepScreenOn = "Keep Screen On While Reading",
    statusOverlay = "Minimal Bottom Status Overlay",
    statusOverlayDesc = "Show page number, time, and enhancement tag",
    sectionPdfEngine = "PDF Render Quality",
    pdfEngineDesc = "Crisper rendering for text and scanned PDFs",
    sectionEnhancementEngine = "Default Enhancement Engine",
    defaultEnhancementRoute = "Default Mode for New Manga",
    plainScaleDefault = "Standard Scaling",
    sectionAnime4k = "Route A: Anime4K Real-Time",
    anime4kIntro = "Low-latency real-time line enhancement & anti-aliasing",
    anime4kThinLines = "Thin Lines by Default",
    anime4kThinLinesDesc = "Tighten blurry strokes for sharper ink",
    anime4kDarkenLines = "Darken Lines by Default",
    anime4kDarkenLinesDesc = "Deepen dark strokes while keeping paper clean",
    sectionWaifu2x = "Route B: Waifu2x Offline 2×",
    waifu2xIntro = "Offline CNN denoising & 2× upscaling presets",
    currentDescPrefix = "Details: ",
    sectionPerfPolicy = "Performance & Fallback",
    enhanceTransition = "Enhancement Fade-In",
    enhanceTransitionDesc = "Show original first, then fade in enhanced image",
    enhanceDebounceDesc = "Skip heavy processing during rapid page flipping",
    degradePolicy = "Low-End Device Policy",
    sectionModelWeights = "Model Weights",
    builtinModelLabel = "Active: Built-in Waifu2x UpConv7 weights (offline)",
    customModelPrefix = "Custom model: ",
    modelImportDesc = "Import local .tflite or .json weights offline.",
    importModelBtn = "Import / Replace Model",
    resetModelBtn = "Reset to Built-in",
    sectionColorFilter = "Default Color & Eye Care",
    warmEyeCare = "Warm Eye-Care Filter",
    invertColors = "Invert Colors (Night Mode)",
    invertColorsDesc = "Invert black-on-white pages for dark rooms",
    sectionTapZones = "Presets & 3×3 Tap Zones",
    tapZoneHint = "Tap any zone below to customize its action:",
    sectionExtraGestures = "Extra Gestures & Keys",
    doubleTap = "Double Tap",
    longPress = "Long Press",
    twoFingerTap = "Two-Finger Tap",
    swipeUp = "Swipe Up",
    swipeDown = "Swipe Down",
    leftEdgeSlide = "Left Edge Slide",
    rightEdgeSlide = "Right Edge Slide",
    volumeKeys = "Volume Key Paging",
    volumeKeysInvert = "Invert Volume Keys",
    gesturePresetClassic = "Classic 3×3",
    gesturePresetThumb = "One-Hand Thumb",
    gesturePresetWebtoon = "Webtoon",
    pickActionTitle = "Choose Action",
    sectionNetworkLoad = "Remote Loading Mode",
    sectionCacheManage = "Cache Limit & Cleanup",
    cacheLimitLabel = "Disk Cache Limit",
    clearReadingCache = "Clear Pages",
    clearCoverCache = "Clear Covers",
    pruneInvalidCovers = "Remove Stale Covers of Deleted Files",
    clearEnhancedCache = "Clear Enhanced Image Cache",
    compactStorage = "Compact Database & Runtime Cache",
    clearAllCache = "Clear All Cache",
    cacheAutoNote = "Expired covers of deleted manga are pruned periodically.",
    cacheStatPages = "Streaming page cache",
    cacheStatArchives = "Downloaded archives",
    cacheStatCovers = "WebP cover cache",
    cacheStatRuntime = "Compressed directory index",
    cacheStatEnhanced = "Enhanced image cache",
    clearAllCacheTitle = "Clear All Cache?",
    clearAllCacheBody = "Deletes downloaded archives, page cache, covers, and enhanced cache. Progress and settings remain intact.",
    confirmClear = "Clear",
    sectionReadingHistory = "Reading Progress & History",
    clearHistoryTitle = "Clear Reading Progress & History?",
    clearHistoryConfirmTitle = "Clear",
    clearHistoryEmptyBtn = "No reading history yet",
    sectionDisplayLanguage = "Display & Language",
    conciseModeTitle = "Concise Mode",
    conciseModeDesc = "Show icons only in navigation bars, hide extra descriptions, and tighten layout",
    languageTitle = "Language / 语言",
    languageDesc = "Switch display language immediately",
    sectionBackupFolder = "Backup Folder",
    backupFolderDesc = "Exported .zip backups are saved to this folder.",
    backupFolderUnset = "Not set (prompt on first export)",
    chooseBackupFolder = "Choose Backup Folder",
    changeBackupFolder = "Change Backup Folder",
    sectionBackupExport = "Export Data (.zip)",
    backupExportDesc = "Select categories to export:",
    backupSources = "Mounted manga sources",
    backupProgress = "Reading progress, favorites & bookmarks",
    backupPrefs = "App, enhancement & gesture preferences",
    exportZipBtn = "Export Selected as ZIP",
    sectionBackupImport = "Import & Restore",
    backupImportDesc = "Restore selected data from a .zip backup.",
    importZipBtn = "Choose Backup (.zip)",
    importDialogTitle = "Select Data to Import",
    confirmImport = "Import",
    appBrandTitle = "Slipper Manga",
    aboutTagline = "A lightweight, high-quality comic reader for local and LAN libraries.",
    aboutFormatsTitle = "Supported Formats & Protocols",
    aboutFormatsBody = "• Archives: ZIP / CBZ, RAR (RAR4 / RAR5) / CBR, 7Z / CB7, PDF\n• Folders: JPG / PNG / WebP / GIF (animated supported)\n• Protocols: SMBv3, WebDAV, OPDS 1.2 / 2.0, LANraragi, FTP, HTTP\n• Offline enhancement: Anime4K & Waifu2x",
    aboutLicenseTitle = "Open Source & Licenses",
    aboutApacheLabel = "Licensed under Apache License 2.0",
    aboutLicenseBody = "Original source under Apache-2.0; RAR4/RAR5 via libarchive (BSD-2-Clause / Apache-2.0); Waifu2x & Anime4K under MIT; bundled fonts under SIL OFL-1.1.",
    aboutRepoTitle = "Project URL",
    viewLicensesBtn = "Third-Party Open-Source Licenses",
    licensesHeaderTitle = "Licensed under Apache License 2.0",
    licensesSearchPlaceholder = "Search library, coordinate, author, or license...",
    recentClearBtn = "Clear",
    recentEmptyTitle = "No recent reads",
    recentEmptyDesc = "Open any local or remote comic to track progress and history here.",
    recentGoLibrary = "Open Library",
    recentUnmountedSource = "Unmounted source",
    dirEmptyTitle = "No sources mounted yet",
    dirGroupLocal = "Local Folders",
    dirGroupLan = "LAN & Remote Storage",
    dirGroupOnline = "Online Catalogs",
    libBookmarks = "Bookmarks",
    libGoSources = "Add Sources",
    libEmptyTitle = "Library is empty"
)

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { ZhAppStrings }
val LocalConciseMode = staticCompositionLocalOf { false }

fun appStringsFor(language: AppLanguage): AppStrings =
    if (language == AppLanguage.EN) EnAppStrings else ZhAppStrings

// Concise bilingual enum display helpers
fun ThemeMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        ThemeMode.DARK -> "Dark"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.AMOLED -> "AMOLED"
        ThemeMode.SYSTEM -> "System"
    }
} else label

fun ThemePreset.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        ThemePreset.INDIGO_NIGHT -> "Indigo Night"
        ThemePreset.TIDAL_WAVE -> "Tidal Blue"
        ThemePreset.TAKO -> "Warm Amber"
        ThemePreset.MIDNIGHT_DUSK -> "Midnight Dusk"
        ThemePreset.GREEN_APPLE -> "Green Apple"
        ThemePreset.LAVENDER -> "Lavender"
        ThemePreset.MONOCHROME -> "Monochrome"
    }
} else label

fun BookshelfMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        BookshelfMode.CLASSIC -> "Classic"
        BookshelfMode.CATEGORY -> "Categories"
    }
} else label

fun DirectorySortOrder.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        DirectorySortOrder.NAME_ASC -> "Name (A→Z)"
        DirectorySortOrder.NAME_DESC -> "Name (Z→A)"
        DirectorySortOrder.SIZE_DESC -> "Size (Largest)"
    }
} else label

fun LanraragiSortOrder.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        LanraragiSortOrder.NAME_ASC -> "Name (A→Z)"
        LanraragiSortOrder.NAME_DESC -> "Name (Z→A)"
        LanraragiSortOrder.SIZE_DESC -> "Size (Largest)"
        LanraragiSortOrder.UPDATED_DESC -> "Recently Added"
    }
} else label

fun ReadingMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        ReadingMode.PAGED_LTR -> "Left → Right"
        ReadingMode.PAGED_RTL -> "Right → Left"
        ReadingMode.WEBTOON_VERTICAL -> "Vertical Scroll"
    }
} else label

fun PageLayout.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PageLayout.SINGLE -> "Single"
        PageLayout.DOUBLE_SPREAD -> "Double Page"
        PageLayout.AUTO_SPLIT_WIDE -> "Split Wide"
    }
} else label

fun ScaleFitMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        ScaleFitMode.FIT_SCREEN -> "Fit Screen"
        ScaleFitMode.FIT_WIDTH -> "Fit Width"
        ScaleFitMode.FIT_HEIGHT -> "Fit Height"
        ScaleFitMode.ORIGINAL -> "Original"
    }
} else label

fun ReaderBackground.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        ReaderBackground.AMOLED_BLACK -> "Pure Black"
        ReaderBackground.DARK_SLATE -> "Dark Slate"
        ReaderBackground.WARM_PAPER -> "Warm Paper"
    }
} else label

fun OrientationPolicy.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        OrientationPolicy.SYSTEM -> "System"
        OrientationPolicy.PORTRAIT -> "Portrait"
        OrientationPolicy.LANDSCAPE -> "Landscape"
    }
} else label

fun PageTurnStyle.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PageTurnStyle.SLIDE -> "Slide"
        PageTurnStyle.CURL_TURN -> "Page Curl"
        PageTurnStyle.FADE -> "Fade"
        PageTurnStyle.STACK_ZOOM -> "Stack Zoom"
    }
} else label

fun PageTurnStyle.localizedDesc(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PageTurnStyle.SLIDE -> "Classic horizontal slide transition"
        PageTurnStyle.CURL_TURN -> "Realistic corner curl with shadow"
        PageTurnStyle.FADE -> "Smooth cross-fade between pages"
        PageTurnStyle.STACK_ZOOM -> "Next page slides over with subtle zoom-out"
    }
} else description

fun PdfRenderQuality.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PdfRenderQuality.STANDARD -> "Standard (1600px)"
        PdfRenderQuality.HD_CRISP -> "HD Crisp (2400px)"
        PdfRenderQuality.ULTRA_HD -> "Ultra HD (3200px)"
    }
} else label

fun PdfRenderQuality.localizedDesc(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PdfRenderQuality.STANDARD -> "Lower memory usage"
        PdfRenderQuality.HD_CRISP -> "Print-grade sharp text & halftones"
        PdfRenderQuality.ULTRA_HD -> "Maximum pixel detail for zooming"
    }
} else description

fun EnhancementType.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        EnhancementType.NONE -> "Standard"
        EnhancementType.ANIME4K -> "Anime4K"
        EnhancementType.WAIFU2X -> "Waifu2x"
    }
} else label

fun PlainScaleAlgorithm.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PlainScaleAlgorithm.BILINEAR -> "Bilinear"
        PlainScaleAlgorithm.LANCZOS3 -> "Lanczos3"
    }
} else label

fun PlainScaleAlgorithm.localizedDesc(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PlainScaleAlgorithm.BILINEAR -> "Fast linear scaling"
        PlainScaleAlgorithm.LANCZOS3 -> "Sharper high-order resampling"
    }
} else description

fun Anime4kMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        Anime4kMode.AA_FAST -> "Sharp Lines"
        Anime4kMode.BB_FAST -> "Soft Anti-Alias"
        Anime4kMode.CA_FAST -> "Denoise + Sharp"
        Anime4kMode.AA_HQ -> "Sharp Lines (HQ)"
        Anime4kMode.BB_HQ -> "Soft Anti-Alias (HQ)"
        Anime4kMode.CA_HQ -> "Denoise + Sharp (HQ)"
    }
} else label

fun Anime4kMode.localizedDesc(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        Anime4kMode.AA_FAST -> "Fast edge & line clarity boost"
        Anime4kMode.BB_FAST -> "Smooth jagged edges gently"
        Anime4kMode.CA_FAST -> "Reduce noise before sharpening lines"
        Anime4kMode.AA_HQ -> "Stronger edge rebuild, slightly slower"
        Anime4kMode.BB_HQ -> "Clean smoothing with less ringing"
        Anime4kMode.CA_HQ -> "Strong denoise with crisp edges"
    }
} else description

fun PerformanceDegradePolicy.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PerformanceDegradePolicy.AUTO -> "Auto"
        PerformanceDegradePolicy.QUALITY_FIRST -> "Quality First"
        PerformanceDegradePolicy.LOW_END_SAFE -> "Power Saver"
    }
} else label

fun PerformanceDegradePolicy.localizedDesc(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        PerformanceDegradePolicy.AUTO -> "Adapt resolution and tiling to device hardware"
        PerformanceDegradePolicy.QUALITY_FIRST -> "Always use full CNN depth & high limits"
        PerformanceDegradePolicy.LOW_END_SAFE -> "Lower tile size and power usage"
    }
} else description

fun NetworkLoadMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        NetworkLoadMode.STREAM_PREFETCH -> "Stream & Prefetch"
        NetworkLoadMode.DOWNLOAD_FULL -> "Download Full Archive"
    }
} else label

fun NetworkLoadMode.localizedDesc(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        NetworkLoadMode.STREAM_PREFETCH -> "Open first page fast and prefetch ahead"
        NetworkLoadMode.DOWNLOAD_FULL -> "Cache entire archive locally before opening"
    }
} else description

fun Waifu2xPreset.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        Waifu2xPreset.UPCONV7_ANIME_2X -> "Anime UpConv7 2× (LiteRT)"
        Waifu2xPreset.MANGA_2X -> "Manga 2×"
        Waifu2xPreset.MANGA_2X_NOISE0 -> "Manga 2× · Noise 0"
        Waifu2xPreset.MANGA_2X_NOISE1 -> "Manga 2× · Noise 1"
        Waifu2xPreset.MANGA_2X_NOISE2 -> "Manga 2× · Noise 2"
        Waifu2xPreset.MANGA_2X_NOISE3 -> "Manga 2× · Noise 3"
        Waifu2xPreset.PHOTO_2X -> "Photo 2×"
        Waifu2xPreset.PHOTO_2X_NOISE0 -> "Photo 2× · Noise 0"
        Waifu2xPreset.PHOTO_2X_NOISE1 -> "Photo 2× · Noise 1"
        Waifu2xPreset.PHOTO_2X_NOISE2 -> "Photo 2× · Noise 2"
        Waifu2xPreset.PHOTO_2X_NOISE3 -> "Photo 2× · Noise 3"
    }
} else label

fun ReaderAction.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        ReaderAction.NONE -> "None"
        ReaderAction.NEXT_PAGE -> "Next Page"
        ReaderAction.PREV_PAGE -> "Previous Page"
        ReaderAction.JUMP_FORWARD_5 -> "Forward 5 Pages"
        ReaderAction.JUMP_BACKWARD_5 -> "Back 5 Pages"
        ReaderAction.TOGGLE_MENU -> "Toggle Menu"
        ReaderAction.TOGGLE_ENHANCEMENT -> "Toggle Enhancement"
        ReaderAction.CYCLE_READING_MODE -> "Switch Reading Mode"
        ReaderAction.TOGGLE_FIT_MODE -> "Toggle Scale Fit"
        ReaderAction.ZOOM_TOGGLE -> "Zoom / Reset"
        ReaderAction.TOGGLE_BOOKMARK -> "Toggle Bookmark"
        ReaderAction.TOGGLE_NIGHT_INVERT -> "Toggle Invert Colors"
        ReaderAction.LOCK_ORIENTATION -> "Lock Orientation"
        ReaderAction.EXIT_READER -> "Exit Reader"
    }
} else label

fun EdgeSlideAction.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        EdgeSlideAction.NONE -> "Off"
        EdgeSlideAction.BRIGHTNESS -> "Brightness"
        EdgeSlideAction.PAGE_SCRUB -> "Page Scrub"
        EdgeSlideAction.ZOOM -> "Zoom"
    }
} else label

fun OpdsSortOrder.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        OpdsSortOrder.NAME_ASC -> "Name (A→Z)"
        OpdsSortOrder.NAME_DESC -> "Name (Z→A)"
        OpdsSortOrder.UPDATED_DESC -> "Recently Updated"
        OpdsSortOrder.AUTHOR_ASC -> "Author (A→Z)"
        OpdsSortOrder.SIZE_DESC -> "Size (Largest)"
    }
} else label

fun OpdsBrowserViewMode.localizedLabel(s: AppStrings): String = if (s.language == AppLanguage.EN) {
    when (this) {
        OpdsBrowserViewMode.DETAILED_LIST -> "Detailed List"
        OpdsBrowserViewMode.COMPACT_LIST -> "Compact List"
        OpdsBrowserViewMode.COVER_GRID -> "Cover Grid"
    }
} else label
