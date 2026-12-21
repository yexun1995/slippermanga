<div align="center">

# 拖鞋漫画 · Slipper Manga

**轻量、高画质、面向本地书库与私有局域网漫库的 Android 漫画阅读器**

[![GitHub Release](https://img.shields.io/github/v/release/yexun1995/slippermanga?label=Release&color=3b82f6)](https://github.com/yexun1995/slippermanga/releases/latest)
[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3ddc84?logo=android&logoColor=white)](https://github.com/yexun1995/slippermanga/releases)
[![License](https://img.shields.io/github/license/yexun1995/slippermanga?color=f59e0b)](./LICENSE)
[![Repo](https://img.shields.io/badge/GitHub-yexun1995%2Fslippermanga-181717?logo=github)](https://github.com/yexun1995/slippermanga)

[下载最新版](https://github.com/yexun1995/slippermanga/releases/latest) ·
[所有版本](https://github.com/yexun1995/slippermanga/releases) ·
[核心特性](#核心特性) ·
[常见问题](#折叠详情) ·
[反馈问题](https://github.com/yexun1995/slippermanga/issues)

</div>

---

## 下载安装

前往 **[GitHub Releases](https://github.com/yexun1995/slippermanga/releases)** 下载对应设备架构的签名安装包（每个版本均附带 `SHA256SUMS.txt` 校验文件）：

| 安装包文件名 | 适用设备 | 说明 |
| :--- | :--- | :--- |
| `SlipperManga-*-arm64-v8a.apk` | 现代 64 位 Android 手机 / 平板 | **推荐**，体积更小、性能最佳 |
| `SlipperManga-*-armeabi-v7a.apk` | 较旧的 32 位 ARM 设备 | 兼容老机型 |
| `SlipperManga-*-x86_64.apk` / `x86.apk` | 模拟器或 x86 架构设备 | 按需选择 |
| `SlipperManga-*-universal.apk` | 全部架构通用 | 不确定机型时使用 |

> 应用包名：`com.filo.slippermanga` · 最低系统要求：Android 7.0（API 24）

---

## 核心特性

### 📦 多格式直读与动图支持
- **归档格式**：`ZIP / CBZ`、`RAR (RAR4 & RAR5) / CBR`、`7Z / CB7`，支持自动自然排序与 UTF-8 / GBK / Shift_JIS 文件名编码识别。
- **文档与散图**：`PDF`（标准 1600px / 高清 2400px / 超清 3200px 三档渲染）与目录内 `JPG / PNG / WebP / GIF` 图片合集，**支持 GIF 动画正常播放**。

### 🌐 私有局域网与远程书库
- **多协议挂载**：`SMB / CIFS`（最高协商 **SMB 3.1.1** 与会话复用）、`WebDAV`（Basic / Digest 与自签名 HTTPS 开关）、`OPDS 1.2 & 2.0`、`LANraragi`、`FTP`、`HTTP 目录索引` 及本地 `SAF` 目录。
- **VPN 与局域网智能路由**：开启 VPN 时自动识别私有内网地址并优先直连，同时在失败时平滑回退至 VPN 路由并缓存结果；Tailscale / Fake-IP / 公网流量不会绕过 VPN。
- **快速挂载与渐进扫描**：初次添加目录仅读取表层条目，告别漫长等待；进入书库后再后台渐进式扫描并按需生成 WebP 缩略图封面。

### ✨ 完全离线画质增强
- **基础重采样**：双线性插值 (`Bilinear`) 与 `Lanczos3` Sinc 缩放。
- **Anime4K 管线**：基于 OpenGL ES 2.0（含 CPU 回退）提供降噪、线条修复、细化、加黑与防振铃超分共 6 档预设。
- **Waifu2x 管线**：默认通过 **LiteRT (`.tflite`)** GPU / XNNPACK 推理 `UpConv7 Anime Noise1 2×` 权重，兼容回退至 GLSL / CPU CNN，支持 0~3 级降噪与自定义模型导入。

### 📖 阅读交互与数据管理
- **阅读体验**：左→右、右→左日漫、垂直卷轴条漫；单页 / 双页 / 自动裁切跨页；可调翻页动画（水平滑入 / 仿真翻页 / 淡入淡出 / 层叠缩放）、自动切白边、色温护眼与反色。
- **高效交互**：九宫格点按与四向边缘滑动手势、沉浸式工具栏；底部独立「最近阅读」汇总，支持一键续读、从头开始、打开所在位置及全部书签跳转；离开阅读器精确记忆滚动位置。
- **外观与备份**：深色 / 浅色 / OLED 纯黑 / 跟随系统四模式与 7 套预设色板；支持选择性导出/导入 ZIP 备份（已挂载目录、阅读进度与书签、应用偏好）。

---

## 折叠详情

<details>
<summary><b>📂 目录加载与缓存策略</b></summary>

- **目录聚合规则**：纯图片末级目录自动聚合为单部漫画；含子目录或归档的目录保持层级浏览；当前层零散图片合并为独立条目。
- **双加载模式**：
  - **边看边缓存 (`STREAM_PREFETCH`)**：针对 SMB 与支持 HTTP Range 的 `ZIP / CBZ` 及无压缩 `RAR5 / CBR`，按页随机读取并后台滑动窗口预取；针对压缩/固实 `RAR5 / CBR`，采用原生 `libarchive` 边下边解包，首图到达即可浏览。
  - **完整缓存后阅读 (`DOWNLOAD_COMPLETE`)**：优先完整下载至本地缓存后再打开。
- **空间控制**：本地封面生成紧凑 **WebP (320×460)**，封面索引与目录运行时缓存采用 **GZIP 压缩存储**与配额自动裁剪，支持数据库 `VACUUM` 与手动清理缓存。

</details>

<details>
<summary><b>❓ 常见问题 (FAQ)</b></summary>

**1. 应该下载哪个 APK？**  
绝大多数近几年的 Android 手机与平板请选择 `arm64-v8a`；若不确定设备架构，可下载 `universal` 通用包。

**2. 开着 VPN 访问不了局域网 NAS（SMB / WebDAV）怎么办？**  
应用已内置 VPN 环境下的内网路由智能探测与自动回退，通常无需额外关闭 VPN。若使用 Tailscale 等覆盖局域网网段的虚拟组网，相关流量会正常保留走 VPN 通道。

**3. 局域网 HTTPS 自签名证书无法连接？**  
在添加或编辑 WebDAV 等远程源时，开启「信任自签名证书」选项即可。

**4. 备份 ZIP 文件包含哪些内容？**  
支持按需勾选导出/导入：已挂载目录、阅读进度与书签、应用偏好设置（生成的备份文件名为 `SlipperManga_Backup_yyyyMMdd_HHmmss.zip`）。

</details>

<details>
<summary><b>🗂️ 项目结构</b></summary>

```text
.
├── .github/workflows/release.yml   # GitHub Release 发布时自动多架构签名打包并回传
├── LICENSE                         # 主项目许可证 (Apache-2.0)
├── THIRD-PARTY-NOTICES.md          # 第三方开源库、模型与字体完整声明
├── gradle/libs.versions.toml       # 统一依赖版本目录
└── app/
    ├── build.gradle.kts            # 构建配置 (com.filo.slippermanga)
    └── src/
        ├── main/
        │   ├── assets/models/      # 离线 Waifu2x TFLite 与 JSON 权重
        │   ├── res/                # 图标、SIL OFL 字体与资源文件
        │   └── java/com/example/
        │       ├── MainActivity.kt # 导航宿主与自适应顶层框架
        │       ├── di/             # 轻量依赖注入容器
        │       ├── data/           # backup / cache / local / model / remote / repository
        │       ├── enhancer/       # LiteRT Runner、GLSL 着色器与 CPU 回退
        │       ├── ui/             # screens / theme / viewmodel
        │       └── util/           # 通用工具
        └── test/java/com/example/  # 单元测试
```

</details>

<details>
<summary><b>🛠️ 本地编译与测试</b></summary>

**构建环境**：Android SDK 36（`minSdk 24` / `targetSdk 36`）、JDK 11+、AGP `9.1.1`、Kotlin `2.4.21`。

**`-PabiTarget` 架构参数**：`all`（默认通用包）、`arm64`、`arm32`、`arm`（双 ARM）、`x86_64`、`x86`、`split`（拆分输出全部架构 + 通用包）。

```bash
# 编译通用 Debug APK
./gradlew assembleDebug

# 仅编译 arm64-v8a Release APK
./gradlew assembleRelease -PabiTarget=arm64

# 一次性输出各架构独立 APK 与通用包
./gradlew assembleRelease -PabiTarget=split

# 运行本地 JVM 单元测试
./gradlew :app:testDebugUnitTest
```

</details>

<details>
<summary><b>🚀 GitHub Actions 自动打包发布</b></summary>

仓库已预置 [`.github/workflows/release.yml`](./.github/workflows/release.yml)。在 GitHub 网页端创建并**发布（Publish）**一个新的 Release（新建 Tag）后，Action 会自动检出对应 Tag、执行 JVM 单元测试、编译全部架构的签名 APK 与 `SHA256SUMS.txt`，并上传回该 Release 页面。

需要在仓库 **Settings → Secrets and variables → Actions** 中配置以下 3 个 Secret（签名密钥别名须为 `upload`）：

| Secret 名称 | 说明 |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | 签名 Keystore 文件经 Base64 编码后的文本 |
| `STORE_PASSWORD` | Keystore 密码 |
| `KEY_PASSWORD` | `upload` 密钥密码 |

工作流会将 Keystore 解码至工作区之外的临时目录（权限 `600`），并在构建结束后通过 `if: always()` 安全销毁，避免任何私钥残留或泄露。

</details>

<details>
<summary><b>📜 开源协议与第三方声明</b></summary>

- **协议边界**：本项目自研源码采用 **[Apache License 2.0](./LICENSE)**；自定义应用图标美术资源由项目所有者保留权利；内置第三方依赖、模型权重与字体各自适用其原始开源协议。
- 完整版权归属与许可原文见 **[`THIRD-PARTY-NOTICES.md`](./THIRD-PARTY-NOTICES.md)**，亦可在应用内「设置 → 关于拖鞋漫画 → 第三方开源许可」中随时查看。

| 类别 | 主要项目 / 来源 | 许可证 |
| :--- | :--- | :--- |
| 基础框架 | AndroidX · Jetpack Compose (M3) · Room · DataStore · Kotlin Coroutines / Serialization · LiteRT | Apache-2.0 |
| 网络与图片 | OkHttp · Coil · smbj · Apache Commons Net · Bouncy Castle | Apache-2.0 / MIT |
| 归档解压 | **libarchive-android** (`RAR4 & RAR5 / CBR` 清洁室解码) · Apache Commons Compress · XZ for Java | Apache-2.0 / BSD-2-Clause / 0BSD |
| 画质增强 | Waifu2x 衍生权重（`nagadomi/waifu2x`, `lookx2/waifu2x_upconv7_anime_noise1_2x`）· Anime4K 管线参考（`bloc97/Anime4K`） | MIT |
| 内置字体 | JetBrains Mono · Plus Jakarta Sans · Space Grotesk（随应用免费嵌入，不可单独出售） | SIL OFL-1.1 |
| 设计参考 | 配色参考 `null2264/Yokai` · OPDS 工具栏参考 `foobnix/LibreraReader`（均未拷贝上游源码） | Apache-2.0 / GPL-3.0 *(仅设计参考)* |

</details>

---

<div align="center">
<sub>
<a href="https://github.com/yexun1995/slippermanga">GitHub 仓库</a> ·
<a href="https://github.com/yexun1995/slippermanga/releases">Releases 下载</a> ·
<a href="https://github.com/yexun1995/slippermanga/issues">Issues 反馈</a> ·
<a href="./LICENSE">Apache-2.0</a> ·
<a href="./THIRD-PARTY-NOTICES.md">第三方声明</a>
</sub>
</div>
