# 拖鞋漫画 (Slipper Manga)

**当前版本**：`1.0.1`（`versionCode = 3`）  
**应用包名**：`com.filo.slippermanga`  
**开源协议**：[Apache License 2.0](./LICENSE)  
**技术栈**：Kotlin · Jetpack Compose (Material 3) · Room · Coroutines/Flow · OpenGL ES 2.0 · Google AI Edge LiteRT

拖鞋漫画是一款面向**本地书库**与**私有局域网漫库**设计的轻量、高画质 Android 漫画阅读器，主打多格式压缩包/PDF 直读、SMBv3/WebDAV/OPDS/LANraragi 挂载浏览、基于 OpenGL ES 与 LiteRT 的完全离线实时画质增强，以及高度可定制的交互手势与阅读体验。

---

## 核心特性

### 1. 多载体格式与高清渲染
- **压缩包格式**：`ZIP / CBZ`、`RAR (RAR4 & RAR5) / CBR`、`7Z / CB7`（自动识别目录树、自然排序并兼容 UTF-8 / GBK / Shift_JIS 编码文件名）。
- **文档与直读图片**：`PDF`（支持标准 1600px、高清 2400px 打印级抗锯齿、超清 3200px 三档渲染）以及文件夹内的 `JPG / PNG / WebP / GIF` 散图合集。
- **复杂多层目录规则**：本地与网络书架均支持嵌套文件夹管理——纯图片末级目录自动聚合为单部漫画，含子目录或归档的目录保持文件夹层级导航，当前层零散图片合并为独立条目。

### 2. 局域网与远程书库挂载
- **协议支持**：
  - **SMB / CIFS**：基于 `smbj`，支持自动协商最高 **SMB 3.1.1** 加密传输与多版本兼容回退。
  - **WebDAV**：支持 HTTP/HTTPS、Basic / Digest 认证与自签名证书信任开关。
  - **OPDS**（完整支持 OPDS 1.2 Atom XML 与 OPDS 2.0 JSON 目录：`groups`、`facets`、多语言标题、分页与间接出版物清单解析）、**LANraragi**（API Key 认证、独立排序〔更新顺序 / 大小 / 名称〕、分类书架按作者筛选与候选作者拉取）、**FTP**、**HTTP 目录索引**、**本地 SAF 目录**。
- **双加载策略**：
  - **边看边缓存 (`STREAM_PREFETCH`)**：针对 SMB 与支持 HTTP Range 的 WebDAV/OPDS/HTTP 源内的 `ZIP / CBZ` 以及无压缩 `RAR5 / CBR` 归档，仅索引块头与首页字节即可按页随机读取并后台滑动窗口预取；针对压缩/固实 `RAR5 / CBR`，启用“边下载边由原生 `libarchive` 顺序解包”流式管线，首图到达后立即解锁渲染。
  - **完整缓存后阅读 (`DOWNLOAD_COMPLETE`)**：优先完整下载至本地缓存后再打开。
- **封面按需提取与压缩存储空间控制**：支持开启/关闭“加入书架”，进入目录时按需在本地生成紧凑 **WebP (320×460)** 缩略图封面；封面元数据索引（`covers_meta.idx.gz`）与目录运行时缓存（`dir_runtime/*.dir.gz`）均采用 **GZIP 压缩存储**与字节配额自动裁剪，支持数据库 `VACUUM` 整理释放冗余空间与手动清理缓存。

### 3. 完全离线本地画质增强管线
- **普通缩放对比**：双线性插值 (`Bilinear`) 与高阶 `Lanczos3` Sinc 重采样。
- **路线 A · Anime4K 离线 GLSL 管线**：
  - 包含双边去块降噪 (`C`)、方向推拉梯度线条重构 (`A/B`)、可选**细化线条**与**线条加黑**、边缘导向超分与防振铃锐化，提供 `A+A`、`B+B`、`C+A` 快速/高质量共 6 档预设，并附带同构 CPU 回退管线。
- **路线 B · Waifu2x 离线超分管线**：
  - 默认优先调用 **LiteRT (`.tflite`)** GPU 委托与 CPU XNNPACK 运行真实训练的 `UpConv7 Anime Noise1 2×` 权重；
  - 兼容回退至多通道 RGBA 打包 **OpenGL ES CNN 着色器** 与分块 CPU CNN 推理，内置漫画/照片 0~3 级降噪与 2× 超分预设，并支持用户导入自定义 `.tflite` / `.json` 模型。
- **低端机性能自适应**：根据设备内存与 GPU 能力自动调控输出分辨率上限、分块大小与隐藏层深度，保障翻页流畅不卡顿。

### 4. 阅读交互、动画、最近阅读与书签系统
- **阅读模式与翻页动画**：左→右翻页、右→左日漫翻页、垂直卷轴条漫；单页、双页跨页拼合、自动裁切跨页；支持在设置与阅读器内配置**翻页动画开关、动画速度（120~600ms）及翻页风格（水平滑入 / 仿真翻页 / 柔和淡入淡出 / 层叠缩放）**，并附带自动切白边、色温护眼与反色调节。
- **高度自定义手势**：支持 9 宫格点按区域映射（点击/长按/双击）以及四向边缘滑动操作，沉浸式 HUD 工具栏。
- **最近阅读、进度记录与书签**：
  - 底部提供独立的 **「最近阅读」** 页面汇总展示阅读历史，支持一键续读与长按操作，且可在最近阅读页或设置页手动清空全部阅读进度与历史记录；
  - 书架与最近阅读的长按菜单均提供 **【从头开始】** 选项，直接清除当前进度并从第 1 页重新阅读；
  - 离开阅读器返回书架、最近阅读或目录浏览页面时精确保持滚动位置；
  - 支持“书架全部书签汇总页”与“阅读器内当前漫画书签抽屉”两种快捷跳转续读方式。
- **目录管理与数据备份**：
  - 目录浏览支持**左滑抽屉交互**，快速唤醒「编辑」「刷新」「删除」操作；
  - 设置「高级」支持按数据类型勾选导出/导入（已挂载目录、阅读进度与书签、主题方案配置、应用偏好），生成以时间戳命名的 `.zip` 备份归档（`SlipperManga_Backup_yyyyMMdd_HHmmss.zip`），首次导出支持通过 SAF 指定本地存储目录。
- **多风格主题配色方案**：
  - 提供「深色」「浅色」「OLED 纯黑」「跟随系统」四种主题模式，内置 靛蓝夜幕、潮汐蔚蓝、章鱼暖橙、午夜暮紫、青苹果绿、薰衣草紫、水墨黑白 7 套深浅预设及 OLED 纯黑（`#000000`）开关。
- **内置开源许可展示**：在应用「设置 → 关于拖鞋漫画 → 第三方开源许可」中提供搜索、协议筛选与完整许可原文查阅。

---

## 项目结构

```text
.
├── LICENSE                                    # 主项目许可证 (Apache-2.0)
├── THIRD-PARTY-NOTICES.md                     # 第三方开源库、模型与字体完整许可声明
├── build.gradle.kts / settings.gradle.kts
├── gradle/libs.versions.toml                  # 统一版本目录
└── app/
    ├── build.gradle.kts                       # Android 构建配置 (com.filo.slippermanga, minSdk 24 / targetSdk 36)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/models/                 # 离线 Waifu2x TFLite 与 JSON 权重
        │   ├── res/                           # 响应式自适应图标、SIL OFL 字体、主题资源
        │   └── java/com/example/
        │       ├── MainActivity.kt            # 导航宿主与自适应顶层框架
        │       ├── di/AppContainer.kt         # 轻量依赖注入容器
        │       ├── data/
        │       │   ├── backup/                # 选择性 ZIP 数据导出与导入编解码器
        │       │   ├── cache/                 # 缓存配额管理、WebP 封面生成与 GZIP 运行数据压缩
        │       │   ├── local/db/              # Room 数据库、DAO、历史查询与空间整理
        │       │   ├── local/prefs/           # DataStore 全局偏好设置
        │       │   ├── model/                 # 核心领域枚举、手势、画质、动画与开源许可模型
        │       │   ├── remote/                # SMB/WebDAV/OPDS/LRR/FTP/HTTP/Range-ZIP 客户端
        │       │   └── repository/            # 漫库同步、页面会话与并发流式预取调度
        │       ├── enhancer/                  # LiteRT Runner、GLSL 着色器与 CNN 降级调度
        │       ├── ui/
        │       │   ├── screens/               # 书架、最近阅读、目录浏览、阅读器、分层设置与许可页
        │       │   ├── theme/                 # Material 3 主题、多套深浅预设色板与字体
        │       │   └── viewmodel/             # MVVM 状态管理
        │       └── util/                      # 自然排序等通用工具
        └── test/java/com/example/             # JVM 单元测试与画质/流式/主题/备份验收测试
```

---

## 编译与测试

- **构建要求**：Android SDK 36 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)、JDK 11+、AGP `9.1.1`、Kotlin `2.4.21`。
- **多 ABI 输出编译选项 (`-PabiTarget`)**：支持通过 Gradle 属性按需编译全架构或单架构安装包，减小体积：
  - `all`（默认）：包含全部受支持 ABI（通用单包）
  - `arm64`：仅包含 `arm64-v8a`（现代 64 位 Android 设备推荐，体积最小）
  - `arm32`：仅包含 `armeabi-v7a`（旧款 32 位 ARM 设备）
  - `arm`：同时包含 `arm64-v8a` 与 `armeabi-v7a`
  - `x86_64` / `x86`：仅包含对应 x86 架构
  - `split`：启用 ABI Splits，一次输出各架构独立 APK 与通用包
- **常用命令**：

```bash
# 编译通用 Debug APK (全部 ABI)
gradle assembleDebug

# 仅编译 arm64-v8a Release APK（节省体积）
gradle assembleRelease -PabiTarget=arm64

# 仅编译 armeabi-v7a (32位 ARM) APK
gradle assembleRelease -PabiTarget=arm32

# 一次性拆分输出全架构独立 APK
gradle assembleRelease -PabiTarget=split

# 运行本地 JVM 单元测试与画质/流式/主题/备份验收测试
gradle :app:testDebugUnitTest
```

---

## 第三方开源项目与资源清单

本项目使用或参考了以下第三方开源库、模型权重、算法与字体资源：

### 1. Android / Jetpack / Kotlin 官方与基础库

| 项目名称 | Artifact / 来源 | 用途 | 许可证 |
| :--- | :--- | :--- | :--- |
| AndroidX Core / Activity / Lifecycle / Navigation / DocumentFile | `androidx.*` | 应用生命周期、SAF 访问、Compose 宿主与类型安全导航 | Apache-2.0 |
| Jetpack Compose & Material 3 | `androidx.compose.*` | 全套声明式 UI、手势与 Material 3 设计组件 | Apache-2.0 |
| AndroidX Room | `androidx.room:room-*` | 本地书架目录树、漫画条目、阅读进度与书签持久化 | Apache-2.0 |
| AndroidX DataStore | `androidx.datastore:datastore-preferences` | 全局阅读器与画质偏好持久化 | Apache-2.0 |
| Kotlin Coroutines & Serialization | `org.jetbrains.kotlinx:*` | 异步并发调度、流式预取与 JSON/路由序列化 | Apache-2.0 |
| Google AI Edge LiteRT | `com.google.ai.edge.litert:litert`, `litert-gpu` | Waifu2x `.tflite` 模型本地 GPU/CPU XNNPACK 推理 | Apache-2.0 |

### 2. 网络传输、图片加载与归档解压库

| 项目名称 | Artifact / 来源 | 用途 | 许可证 |
| :--- | :--- | :--- | :--- |
| OkHttp & Logging Interceptor | `com.squareup.okhttp3:okhttp` | WebDAV / OPDS / LANraragi / HTTP Range 通信 | Apache-2.0 |
| Coil | `io.coil-kt:coil-compose` | 书架封面与浏览器缩略图异步加载 | Apache-2.0 |
| smbj | `com.hierynomus:smbj` | SMB2 / SMB3.1.1 局域网共享与随机位置读取 | Apache-2.0 |
| Apache Commons Net | `commons-net:commons-net` | FTP 协议文件浏览与下载 | Apache-2.0 |
| Apache Commons Compress | `org.apache.commons:commons-compress` | `7Z / CB7` 归档解析与单页解压 | Apache-2.0 |
| XZ for Java | `org.tukaani:xz` | `7Z` 所需的 LZMA/LZMA2 解压缩解码 | 0BSD |
| Bouncy Castle | `org.bouncycastle:bcprov-jdk18on` | SMB3 加密与认证所需的 JCE 密码学提供程序 | MIT |
| **libarchive-android** & **libarchive** | `me.zhanghai.android.libarchive:library:1.1.6` | `RAR4 & RAR5 / CBR` 原生清洁室解压及流式逐页解包 | Apache-2.0 / BSD-2-Clause |

### 3. 画质增强算法、模型权重、内置字体与设计参考

| 项目 / 资源 | 仓库 / 来源 | 用途 | 许可证 |
| :--- | :--- | :--- | :--- |
| Waifu2x 算法与衍生权重 | 源于 `nagadomi/waifu2x` 与 `lookx2/waifu2x_upconv7_anime_noise1_2x` (`assets/models/*.tflite`, `*.json`, CNN 着色器) | 二次元漫画/插画离线降噪与 2× CNN 超分辨率 | MIT |
| Anime4K 管线参考 | 参考 `bloc97/Anime4K` 管线设计自研 Kotlin/GLSL 实现 (`GlShaders.kt`, `Anime4kCpuFallback`) | 实时边缘渐变线条修复、细化、加黑与防振铃超分 | MIT |
| JetBrains Mono / Plus Jakarta Sans / Space Grotesk | `app/src/main/res/font/*.ttf` | 应用等宽数值、正文字体与标题字体 | SIL OFL-1.1 |
| 主题配色与 OPDS 界面参考 | 配色参考 `null2264/Yokai`；OPDS 紧凑工具栏布局参考 `LibreraReader` 思路（均未拷贝上游源码） | Material 3 主题预设灵感与 OPDS 浏览交互参考 | Apache-2.0 / GPL-3.0 *(仅设计参考)* |
| JUnit 4 / AndroidX Test / Robolectric | `junit:junit`, `androidx.test.*`, `org.robolectric:robolectric` | 仅用于本地测试阶段 (`testImplementation`)，不打包进正式 APK | EPL-1.0 / Apache-2.0 / MIT |

---

## 开源协议与合规声明

- **协议适用范围边界**：**[Apache License 2.0](./LICENSE)** 仅适用于本项目自研源码；应用自定义图标美术资源由项目所有者保留分发权利，内置第三方开源库（Apache-2.0 / MIT / BSD-2-Clause / 0BSD）、Waifu2x 衍生模型权重（MIT）及内置字体（SIL OFL-1.1）各自适用其原始许可协议。
- 所有第三方开源库、AI 模型权重、字体版权归属与完整协议原文均已完整收录于根目录 **[`THIRD-PARTY-NOTICES.md`](./THIRD-PARTY-NOTICES.md)**，同时已内嵌至应用「设置 → 关于拖鞋漫画 → 第三方开源许可」页面供终端用户随时查阅。
- **RAR4 / RAR5 纯开源清洁室解码声明**：项目统一通过 `libarchive-android`（Apache-2.0）与 `libarchive`（BSD-2-Clause）实现独立的 RAR4 与 RAR5 清洁室解码，不含任何专有 UnRAR 代码，全项目及分发安装包完全符合 OSI 开源许可规范。
- **字体嵌入声明（SIL OFL-1.1）**：内置的 JetBrains Mono、Plus Jakarta Sans 与 Space Grotesk 字体随应用免费嵌入分发，不得单独出售字体文件。
