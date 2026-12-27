package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class SourceProtocol(
    val displayName: String,
    val shortBadge: String,
    val defaultPort: Int
) {
    LOCAL_SAF("本地目录 (SAF)", "本地", 0),
    SMB("SMB / CIFS (v2~v3.1.1)", "SMBv3", 445),
    WEBDAV("WebDAV", "WebDAV", 5244),
    OPDS("OPDS 漫画库", "OPDS", 25600),
    LANRARAGI("LANraragi 服务器", "LRR", 3000),
    FTP("FTP 文件服务器", "FTP", 21),
    HTTP_INDEX("HTTP 目录索引", "HTTP", 8080),
    BUNDLED_DEMO("内置示例漫画", "内置", 0)
}

@Serializable
enum class MangaFormat(val label: String) {
    CBZ_ZIP("CBZ/ZIP"),
    RAR_CBR("CBR/RAR"),
    SEVENZ_CB7("CB7/7Z"),
    FOLDER_IMAGES("图片文件夹"),
    PDF("PDF"),
    LANRARAGI_ARCHIVE("LANraragi"),
    OPDS_ENTRY("OPDS"),
    BUNDLED_DEMO("内置演示")
}

fun detectArchiveFormat(fileName: String): MangaFormat {
    return when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> MangaFormat.PDF
        "rar", "cbr" -> MangaFormat.RAR_CBR
        "7z", "cb7" -> MangaFormat.SEVENZ_CB7
        else -> MangaFormat.CBZ_ZIP
    }
}

@Serializable
enum class PdfRenderQuality(
    val label: String,
    val shortLabel: String,
    val description: String,
    val targetWidthPx: Int,
    val maxDimensionPx: Int,
    val usePrintRenderMode: Boolean
) {
    STANDARD(
        label = "流畅标准 (1600px)",
        shortLabel = "标准",
        description = "普通显示渲染，内存占用较低",
        targetWidthPx = 1600,
        maxDimensionPx = 2800,
        usePrintRenderMode = false
    ),
    HD_CRISP(
        label = "高清阅读模式 (2400px)",
        shortLabel = "高清",
        description = "开启打印级高精渲染，文字网点清晰锐利",
        targetWidthPx = 2400,
        maxDimensionPx = 3840,
        usePrintRenderMode = true
    ),
    ULTRA_HD(
        label = "超清原画模式 (3200px)",
        shortLabel = "超清",
        description = "超高像素采样 + 打印级矢量抗锯齿，放大细节更清晰",
        targetWidthPx = 3200,
        maxDimensionPx = 4096,
        usePrintRenderMode = true
    )
}

@Serializable
enum class ReadingMode(val label: String, val shortLabel: String) {
    PAGED_LTR("左→右 翻页", "左翻页"),
    PAGED_RTL("右→左 日漫翻页", "日漫右翻"),
    WEBTOON_VERTICAL("垂直卷轴滚动", "卷轴条漫")
}

@Serializable
enum class PageLayout(val label: String) {
    SINGLE("单页模式"),
    DOUBLE_SPREAD("双页跨页拼合"),
    AUTO_SPLIT_WIDE("自动裁切跨页")
}

@Serializable
enum class ScaleFitMode(val label: String) {
    FIT_SCREEN("适应屏幕"),
    FIT_WIDTH("适应宽度"),
    FIT_HEIGHT("适应高度"),
    ORIGINAL("原始像素")
}

@Serializable
enum class EnhancementType(val label: String, val badge: String) {
    NONE("普通缩放", "普通"),
    ANIME4K("Anime4K", "A4K"),
    WAIFU2X("Waifu2x", "W2X")
}

@Serializable
enum class PlainScaleAlgorithm(val label: String, val shortLabel: String, val description: String) {
    BILINEAR("双线性插值 (Bilinear)", "双线性", "2×2 线性采样，速度快，细节较柔和"),
    LANCZOS3("Lanczos3 高阶插值", "Lanczos3", "6×6 Sinc 窗函数重采样，较清晰但无 AI 线条重构")
}

@Serializable
enum class Waifu2xPreset(
    val label: String,
    val isPhoto: Boolean,
    val noiseLevel: Int?,
    val scale: Float,
    val assetFileName: String,
    val description: String
) {
    UPCONV7_ANIME_2X("二次元 UpConv7 2× (LiteRT真模型)", false, 1, 2.0f, "waifu2x_upconv7_anime_noise1_2x.tflite", "真实训练 UpConv7 Anime Noise1 2× 权重，优先走 LiteRT GPU/CPU 推理"),
    MANGA_2X("漫画-放大2倍", false, null, 2.0f, "waifu2x_manga_scale2x.json", "原版漫画线稿 CNN 2× 超分，保留网点与原始质感"),
    MANGA_2X_NOISE0("漫画-放大2倍-降噪0", false, 0, 2.0f, "waifu2x_manga_noise0_scale2x.json", "轻度去压缩伪影（Level 0）+ 漫画 2× 超分"),
    MANGA_2X_NOISE1("漫画-放大2倍-降噪1", false, 1, 2.0f, "waifu2x_manga_noise1_scale2x.json", "标准漫画降噪（Level 1）+ 2× 锐利线条重构"),
    MANGA_2X_NOISE2("漫画-放大2倍-降噪2", false, 2, 2.0f, "waifu2x_manga_noise2_scale2x.json", "中强漫画降噪（Level 2），抑制 JPEG 蚊式噪点"),
    MANGA_2X_NOISE3("漫画-放大2倍-降噪3", false, 3, 2.0f, "waifu2x_manga_noise3_scale2x.json", "深度漫画降噪（Level 3）+ 2× 超分，适合低清扫图"),
    PHOTO_2X("照片-放大2倍", true, null, 2.0f, "waifu2x_photo_scale2x.json", "全彩插画与摄影纹理 2× 超分，过渡自然无强描边"),
    PHOTO_2X_NOISE0("照片-放大2倍-降噪0", true, 0, 2.0f, "waifu2x_photo_noise0_scale2x.json", "轻度全彩去噪（Level 0）+ 照片纹理 2× 超分"),
    PHOTO_2X_NOISE1("照片-放大2倍-降噪1", true, 1, 2.0f, "waifu2x_photo_noise1_scale2x.json", "标准全彩与彩漫降噪（Level 1）+ 2× 自然超分"),
    PHOTO_2X_NOISE2("照片-放大2倍-降噪2", true, 2, 2.0f, "waifu2x_photo_noise2_scale2x.json", "中强全彩降噪（Level 2）+ 色彩纹理保真 2× 超分"),
    PHOTO_2X_NOISE3("照片-放大2倍-降噪3", true, 3, 2.0f, "waifu2x_photo_noise3_scale2x.json", "强力全彩降噪（Level 3），适合高压缩低清彩图");

    companion object {
        fun fromLegacy(noiseLevel: Int, isPhoto: Boolean = false): Waifu2xPreset {
            return when {
                !isPhoto && noiseLevel <= 0 -> MANGA_2X_NOISE0
                !isPhoto && noiseLevel == 1 -> MANGA_2X_NOISE1
                !isPhoto && noiseLevel == 2 -> MANGA_2X_NOISE2
                !isPhoto -> MANGA_2X_NOISE3
                noiseLevel <= 0 -> PHOTO_2X_NOISE0
                noiseLevel == 1 -> PHOTO_2X_NOISE1
                noiseLevel == 2 -> PHOTO_2X_NOISE2
                else -> PHOTO_2X_NOISE3
            }
        }
    }
}

@Serializable
enum class Anime4kMode(
    val label: String,
    val description: String,
    val shortBadge: String,
    val isHighQuality: Boolean,
    val stage1: Char,
    val stage2: Char
) {
    AA_FAST("线条锐化", "快速增强边缘与线条清晰度", "锐化", false, 'A', 'A'),
    BB_FAST("柔和抗锯齿", "平滑锯齿边缘，观感更柔和", "柔化", false, 'B', 'B'),
    CA_FAST("降噪锐化", "先去噪再增强线条", "降噪", false, 'C', 'A'),
    AA_HQ("线条锐化（高质量）", "更强边缘重建，耗时略增", "锐化 HQ", true, 'A', 'A'),
    BB_HQ("柔和抗锯齿（高质量）", "精细平滑边缘并减少伪影", "柔化 HQ", true, 'B', 'B'),
    CA_HQ("降噪锐化（高质量）", "强效降噪并重建清晰边缘", "降噪 HQ", true, 'C', 'A');

    companion object {
        fun parseLegacy(raw: String?): Anime4kMode {
            if (raw.isNullOrBlank()) return AA_FAST
            return when (raw) {
                "MODE_A_FAST" -> AA_FAST
                "MODE_B_BALANCED" -> BB_FAST
                "MODE_C_ULTRA" -> CA_HQ
                else -> runCatching { valueOf(raw) }.getOrDefault(AA_FAST)
            }
        }
    }
}

@Serializable
enum class AppLanguage(val label: String, val nativeLabel: String) {
    ZH("中文", "中文"),
    EN("English", "English")
}

@Serializable
enum class PerformanceDegradePolicy(val label: String, val description: String) {
    AUTO("自动适配机型", "低内存或老旧 GPU 自动切换紧凑通道与分块降级，避免卡顿崩溃"),
    QUALITY_FIRST("全画质优先", "始终以完整 CNN 深度与高分辨率上限输出"),
    LOW_END_SAFE("省电降级模式", "限制输出上限与分块尺寸，精简卷积通道并降低功耗")
}

@Serializable
enum class NetworkLoadMode(val label: String, val description: String) {
    STREAM_PREFETCH("边看边缓存下一页", "立即打开首图，后台异步预读后续页面"),
    DOWNLOAD_FULL("完整缓存后再打开", "先将整本归档缓存到本地磁盘，阅读零卡顿")
}

@Serializable
enum class SmbDialectOption(val label: String) {
    AUTO_SMB3_1_1("自动协商 (最高 SMB 3.1.1)"),
    SMB_3_0_2("SMB 3.0.2"),
    SMB_3_0("SMB 3.0"),
    SMB_2_1("SMB 2.1")
}

@Serializable
enum class ThemeMode(val label: String) {
    DARK("深色"),
    LIGHT("浅色"),
    AMOLED("OLED 纯黑"),
    SYSTEM("跟随系统")
}

@Serializable
enum class ThemePreset(
    val label: String,
    val description: String
) {
    INDIGO_NIGHT("靛蓝夜幕", "靛蓝主色搭配冷灰夜幕 / 清爽纸白"),
    TIDAL_WAVE("潮汐蔚蓝", "深海青蓝搭配晴空高光"),
    TAKO("章鱼暖橙", "暮紫底色搭配暖杏amber点缀"),
    MIDNIGHT_DUSK("午夜暮紫", "深邃堇紫搭配柔粉洋红点缀"),
    GREEN_APPLE("青苹果绿", "翡翠青翠搭配薄荷青绿"),
    LAVENDER("薰衣草紫", "轻盈鸢尾紫与淡紫容器"),
    MONOCHROME("水墨黑白", "克制纯墨灰阶与高对比纸感");

    companion object {
        fun parseLegacy(raw: String?): ThemePreset {
            if (raw.isNullOrBlank()) return INDIGO_NIGHT
            if (raw == "YOKAI_INDIGO") return INDIGO_NIGHT
            return runCatching { valueOf(raw) }.getOrDefault(INDIGO_NIGHT)
        }
    }
}

@Serializable
enum class BookshelfMode(val label: String, val description: String) {
    CLASSIC("经典模式", "直接在书架展示已加入书库的目录结构与文件"),
    CATEGORY("分类模式", "先选择书库目录，再以书架方式查看其中的全部文件")
}

@Serializable
enum class DirectorySortOrder(val label: String) {
    NAME_ASC("名称自然升序 (A→Z)"),
    NAME_DESC("名称自然降序 (Z→A)"),
    SIZE_DESC("文件大小降序")
}

@Serializable
enum class LanraragiSortOrder(
    val label: String,
    val description: String,
    val apiSortBy: String?,
    val apiOrder: String
) {
    NAME_ASC("名称自然升序 (A→Z)", "按标题 A→Z 排列 (sortby=title&order=asc)", "title", "asc"),
    NAME_DESC("名称自然降序 (Z→A)", "按标题 Z→A 排列 (sortby=title&order=desc)", "title", "desc"),
    SIZE_DESC("文件大小降序", "按归档字节大小降序排列", null, "desc"),
    UPDATED_DESC("更新顺序 (最近添加优先)", "按最近添加时间降序 (sortby=date_added&order=desc)", "date_added", "desc")
}

@Serializable
enum class LanraragiFilterMode(val label: String, val placeholder: String) {
    ALL("全部字段", "搜索当前目录或作品标题、作者、标签..."),
    AUTHOR("按作者", "输入作者名筛选（可点击下方候选作者）...")
}

@Serializable
enum class OpdsSortOrder(
    val label: String,
    val description: String
) {
    NAME_ASC("名称自然升序 (A→Z)", "按作品标题 A→Z 自然排列"),
    NAME_DESC("名称自然降序 (Z→A)", "按作品标题 Z→A 自然排列"),
    UPDATED_DESC("更新顺序 (最近发布优先)", "按 OPDS 元数据发布或更新时间戳降序"),
    AUTHOR_ASC("作者名称 (A→Z)", "按作者姓名顺序分组排列"),
    SIZE_DESC("文件大小降序", "按归档大小从大到小排列")
}

@Serializable
enum class OpdsFilterMode(val label: String, val placeholder: String) {
    ALL("全部字段", "搜索当前目录或作品标题、作者、标签..."),
    AUTHOR("按作者", "输入作者名筛选（可点击下方候选作者）...")
}

@Serializable
enum class OpdsBrowserViewMode(val label: String) {
    DETAILED_LIST("详细列表"),
    COMPACT_LIST("紧凑列表"),
    COVER_GRID("封面网格")
}

@Serializable
enum class OpdsBrowserLocalSort(val label: String) {
    DEFAULT("服务端默认"),
    TITLE_ASC("标题 A→Z"),
    TITLE_DESC("标题 Z→A"),
    AUTHOR_ASC("作者 A→Z")
}

@Serializable
enum class ReaderBackground(val label: String, val colorHex: Long) {
    AMOLED_BLACK("纯黑背景", 0xFF000000),
    DARK_SLATE("深灰暗色", 0xFF14161D),
    WARM_PAPER("护眼米纸", 0xFFF3EFE3)
}

@Serializable
enum class OrientationPolicy(val label: String) {
    SYSTEM("跟随系统旋转"),
    PORTRAIT("默认锁定竖屏"),
    LANDSCAPE("默认锁定横屏")
}

@Serializable
enum class PageTurnStyle(val label: String, val description: String) {
    SLIDE("水平滑入", "经典平滑推入切换效果"),
    CURL_TURN("仿真翻页", "带书页折角纵深与阴影的翻页效果"),
    FADE("柔和淡入淡出", "画面原地交叉溶解过渡"),
    STACK_ZOOM("层叠缩放", "新页平推覆盖，旧页轻微缩退并变暗")
}

@Serializable
enum class ReaderAction(val label: String) {
    NONE("无操作"),
    NEXT_PAGE("下一页"),
    PREV_PAGE("上一页"),
    JUMP_FORWARD_5("快进 5 页"),
    JUMP_BACKWARD_5("后退 5 页"),
    TOGGLE_MENU("呼出 / 隐藏菜单"),
    TOGGLE_ENHANCEMENT("切换画质增强 (W2X/A4K)"),
    CYCLE_READING_MODE("切换阅读模式 (翻页/卷轴)"),
    TOGGLE_FIT_MODE("切换缩放适应模式"),
    ZOOM_TOGGLE("双击缩放 / 复位"),
    TOGGLE_BOOKMARK("添加 / 移除书签"),
    TOGGLE_NIGHT_INVERT("切换反色 / 夜间模式"),
    LOCK_ORIENTATION("锁定 / 解锁屏幕方向"),
    EXIT_READER("退出阅读器")
}

@Serializable
enum class EdgeSlideAction(val label: String) {
    NONE("关闭边缘滑动"),
    BRIGHTNESS("调节阅读亮度"),
    PAGE_SCRUB("快速滑动切页"),
    ZOOM("线性缩放画面")
}

@Serializable
data class GestureSettings(
    val tapZones: List<ReaderAction> = defaultClassicZones(),
    val doubleTapAction: ReaderAction = ReaderAction.ZOOM_TOGGLE,
    val longPressAction: ReaderAction = ReaderAction.TOGGLE_ENHANCEMENT,
    val twoFingerTapAction: ReaderAction = ReaderAction.TOGGLE_MENU,
    val swipeUpAction: ReaderAction = ReaderAction.TOGGLE_MENU,
    val swipeDownAction: ReaderAction = ReaderAction.EXIT_READER,
    val leftEdgeSlideAction: EdgeSlideAction = EdgeSlideAction.BRIGHTNESS,
    val rightEdgeSlideAction: EdgeSlideAction = EdgeSlideAction.PAGE_SCRUB,
    val volumeKeysEnabled: Boolean = true,
    val volumeKeysInverted: Boolean = false,
    val presetName: String = "经典九宫格"
) {
    companion object {
        fun defaultClassicZones(): List<ReaderAction> = listOf(
            ReaderAction.PREV_PAGE,          // Top-Left
            ReaderAction.TOGGLE_ENHANCEMENT, // Top-Center
            ReaderAction.NEXT_PAGE,          // Top-Right
            ReaderAction.PREV_PAGE,          // Mid-Left
            ReaderAction.TOGGLE_MENU,        // Center
            ReaderAction.NEXT_PAGE,          // Mid-Right
            ReaderAction.PREV_PAGE,          // Bottom-Left
            ReaderAction.CYCLE_READING_MODE, // Bottom-Center
            ReaderAction.NEXT_PAGE           // Bottom-Right
        )

        fun oneHandedRightThumbZones(): List<ReaderAction> = listOf(
            ReaderAction.TOGGLE_MENU,
            ReaderAction.TOGGLE_ENHANCEMENT,
            ReaderAction.PREV_PAGE,
            ReaderAction.PREV_PAGE,
            ReaderAction.NEXT_PAGE,
            ReaderAction.NEXT_PAGE,
            ReaderAction.JUMP_BACKWARD_5,
            ReaderAction.NEXT_PAGE,
            ReaderAction.NEXT_PAGE
        )

        fun webtoonImmersiveZones(): List<ReaderAction> = listOf(
            ReaderAction.TOGGLE_BOOKMARK,
            ReaderAction.TOGGLE_ENHANCEMENT,
            ReaderAction.TOGGLE_FIT_MODE,
            ReaderAction.PREV_PAGE,
            ReaderAction.TOGGLE_MENU,
            ReaderAction.NEXT_PAGE,
            ReaderAction.JUMP_BACKWARD_5,
            ReaderAction.TOGGLE_MENU,
            ReaderAction.JUMP_FORWARD_5
        )
    }
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themePreset: ThemePreset = ThemePreset.INDIGO_NIGHT,
    val oledPureBlack: Boolean = false,
    val conciseMode: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.ZH,
    val backupExportDirUri: String? = null,
    val bookshelfMode: BookshelfMode = BookshelfMode.CLASSIC,
    val libraryGridColumns: Int = 0, // 0 = adaptive, 2..4 = fixed
    val showLibraryHeroBanner: Boolean = true,
    val showLibraryHeroImage: Boolean = true,
    val lastCoverCleanupAt: Long = 0L,
    val rememberLastDirectory: Boolean = true,
    val lastDirectorySourceId: String? = null,
    val lastDirectoryStack: List<String> = emptyList(),
    val directorySortOrder: DirectorySortOrder = DirectorySortOrder.NAME_ASC,
    val lanraragiSortOrder: LanraragiSortOrder = LanraragiSortOrder.NAME_ASC,
    val opdsSortOrder: OpdsSortOrder = OpdsSortOrder.NAME_ASC,
    val opdsBrowserViewMode: OpdsBrowserViewMode = OpdsBrowserViewMode.DETAILED_LIST,
    val showHiddenFiles: Boolean = false,
    val autoGenerateCoversDefault: Boolean = true,
    val defaultReadingMode: ReadingMode = ReadingMode.PAGED_RTL,
    val defaultPageLayout: PageLayout = PageLayout.SINGLE,
    val dualPageSeparateCover: Boolean = true,
    val defaultScaleFitMode: ScaleFitMode = ScaleFitMode.FIT_SCREEN,
    val readerBackground: ReaderBackground = ReaderBackground.AMOLED_BLACK,
    val orientationPolicy: OrientationPolicy = OrientationPolicy.SYSTEM,
    val defaultCropMargins: Boolean = false,
    val defaultPdfQuality: PdfRenderQuality = PdfRenderQuality.HD_CRISP,
    val defaultWarmEyeCare: Float = 0f,
    val defaultInvertColors: Boolean = false,
    val defaultEnhancementType: EnhancementType = EnhancementType.NONE,
    val defaultPlainScaleAlgorithm: PlainScaleAlgorithm = PlainScaleAlgorithm.LANCZOS3,
    val defaultWaifu2xPreset: Waifu2xPreset = Waifu2xPreset.UPCONV7_ANIME_2X,
    val defaultWaifu2xNoise: Int = 1,
    val defaultWaifu2xScale: Float = 2.0f,
    val defaultAnime4kMode: Anime4kMode = Anime4kMode.AA_FAST,
    val defaultAnime4kThinLines: Boolean = false,
    val defaultAnime4kDarkenLines: Boolean = false,
    val enhancementTransitionEnabled: Boolean = true,
    val enhancementIntervalMs: Int = 250,
    val performanceDegradePolicy: PerformanceDegradePolicy = PerformanceDegradePolicy.AUTO,
    val customWaifu2xModelPath: String? = null,
    val customWaifu2xModelName: String? = null,
    val defaultNetworkLoadMode: NetworkLoadMode = NetworkLoadMode.STREAM_PREFETCH,
    val prefetchPageCount: Int = 3,
    val maxCacheSizeMb: Long = 1024L,
    val keepScreenOn: Boolean = true,
    val showReaderStatusOverlay: Boolean = true,
    val pageTurnAnimation: Boolean = true,
    val pageTurnStyle: PageTurnStyle = PageTurnStyle.SLIDE,
    val pageTurnDurationMs: Int = 280,
    val gestureSettings: GestureSettings = GestureSettings()
)
