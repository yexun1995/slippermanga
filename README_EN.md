<div align="center">

# Slipper Manga · 拖鞋漫画

**A lightweight, high-quality Android comic reader for local libraries and private LAN servers**

[![GitHub Release](https://img.shields.io/github/v/release/yexun1995/slippermanga?label=Release&color=3b82f6)](https://github.com/yexun1995/slippermanga/releases/latest)
[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3ddc84?logo=android&logoColor=white)](https://github.com/yexun1995/slippermanga/releases)
[![License](https://img.shields.io/github/license/yexun1995/slippermanga?color=f59e0b)](./LICENSE)
[![Repo](https://img.shields.io/badge/GitHub-yexun1995%2Fslippermanga-181717?logo=github)](https://github.com/yexun1995/slippermanga)

[Latest Release](https://github.com/yexun1995/slippermanga/releases/latest) ·
[All Releases](https://github.com/yexun1995/slippermanga/releases) ·
[Features](#features) ·
[More Info](#more-info) ·
[Issues](https://github.com/yexun1995/slippermanga/issues)

[中文](./README.md) · **English**

</div>

---

## Features

### 📦 Multi-Format Direct Reading & Animated GIF
- **Archive formats**: `ZIP / CBZ`, `RAR (RAR4 & RAR5) / CBR`, `7Z / CB7`, with natural sorting and automatic `UTF-8 / GBK / Shift_JIS` filename encoding detection.
- **Documents & images**: `PDF` (Standard 1600px / HD 2400px / Ultra 3200px) and folders of `JPG / PNG / WebP / GIF`, **with animated GIF playback support**.

### 🌐 Private LAN & Remote Libraries
- **Multi-protocol mounting**: `SMB / CIFS` (negotiates up to **SMB 3.1.1** with session reuse), `WebDAV` (Basic / Digest and self-signed HTTPS toggle), `OPDS 1.2 & 2.0`, `LANraragi`, `FTP`, `HTTP directory index`, and local `SAF` folders.
- **Smart VPN & LAN routing**: Automatically detects private LAN hosts when a VPN is active and prefers direct connections, smoothly falling back to the VPN route on failure and caching the result. Tailscale, Fake-IP, and public traffic never bypass the VPN.
- **Fast mounting & progressive scanning**: Adding a folder only fetches top-level entries for instant setup; deeper scanning and WebP thumbnail generation happen progressively as you browse the library.

### ✨ Fully Offline Image Enhancement
- **Basic resampling**: `Bilinear` and `Lanczos3` Sinc scaling.
- **Anime4K pipeline**: OpenGL ES 2.0 (with CPU fallback) offering 6 simplified presets covering line restoration, soft anti-aliasing, denoising, and sharpening.
- **Waifu2x pipeline**: Powered by **LiteRT (`.tflite`)** GPU / XNNPACK inference using `UpConv7 Anime Noise1 2×` weights (with GLSL / CPU CNN fallback), supporting denoise levels 0–3 and custom model imports.

### 📖 Reading Experience & Data Management
- **Reading controls**: Left-to-right, right-to-left manga, and vertical webtoon modes; single/double page and auto-split spread; configurable page-turn animations (slide / curl / fade / depth), auto margin crop, warm eye-care tint, and color inversion.
- **Smooth navigation**: 9-zone tap actions, edge-slide gestures, and immersive toolbars; dedicated **Recent** tab with one-tap resume, restart, reveal in source, and bookmark jumps; remembers exact scroll positions on exit.
- **Theming & backup**: Dark / Light / OLED Pure Black / System modes with 7 color presets; optional **Concise Mode** and **Chinese / English** UI switching; selective ZIP export/import (mounted sources, reading progress & bookmarks, app preferences).

---

## More Info

<details>
<summary><b>📂 Directory Loading & Caching Strategy</b></summary>

- **Folder aggregation rules**: Pure-image leaf folders are automatically grouped as single comics; folders containing subdirectories or archives remain browsable hierarchically; loose images in the current layer are grouped into a standalone entry.
- **Dual loading modes**:
  - **Stream while reading (`STREAM_PREFETCH`)**: Random page reads with a sliding prefetch window for SMB and HTTP-Range-capable `ZIP / CBZ` and uncompressed `RAR5 / CBR`; compressed/solid `RAR5 / CBR` uses native `libarchive` streaming so the first page renders as soon as it arrives.
  - **Download complete (`DOWNLOAD_COMPLETE`)**: Downloads the archive to local cache before opening.
- **Storage control**: Local covers are saved as compact **WebP (320×460)**; cover indexes and directory runtime caches use **GZIP compression** with automatic quota eviction, plus database `VACUUM` and manual cache clearing.

</details>

<details>
<summary><b>❓ FAQ</b></summary>

**1. Which APK should I download?**  
Most modern Android phones and tablets should pick `arm64-v8a`. If you are unsure about your device architecture, choose the `universal` build.

**2. Can't connect to a LAN HTTPS server with a self-signed certificate?**  
When adding or editing a remote source such as WebDAV, enable the **Trust self-signed certificates** option.

**3. What does a backup ZIP file contain?**  
You can selectively export and import mounted sources, reading progress and bookmarks, and app preferences (`SlipperManga_Backup_yyyyMMdd_HHmmss.zip`).

</details>

<details>
<summary><b>🗂️ Project Structure</b></summary>

```text
.
├── .github/workflows/release.yml   # Multi-ABI signed build & upload on GitHub Release publish
├── LICENSE                         # Main project license (Apache-2.0)
├── THIRD-PARTY-NOTICES.md          # Complete third-party library, model & font notices
├── gradle/libs.versions.toml       # Centralized dependency version catalog
└── app/
    ├── build.gradle.kts            # App build config (com.filo.slippermanga)
    └── src/
        ├── main/
        │   ├── assets/models/      # Offline Waifu2x TFLite & JSON weights
        │   ├── res/                # Icons, SIL OFL fonts & resources
        │   └── java/com/example/
        │       ├── MainActivity.kt # Navigation host & adaptive top-level shell
        │       ├── di/             # Lightweight DI container
        │       ├── data/           # backup / cache / local / model / remote / repository
        │       ├── enhancer/       # LiteRT runner, GLSL shaders & CPU fallback
        │       ├── ui/             # screens / theme / viewmodel / components
        │       └── util/           # Shared utilities
        └── test/java/com/example/  # Unit tests
```

</details>

<details>
<summary><b>🛠️ Local Build & Testing</b></summary>

**Requirements**: Android SDK 36 (`minSdk 24` / `targetSdk 36`), JDK 11+, AGP `9.1.1`, Kotlin `2.4.21`.

**`-PabiTarget` options**: `all` (default universal), `arm64`, `arm32`, `arm` (both ARM), `x86_64`, `x86`, `split` (all split ABIs + universal).

```bash
# Build universal Debug APK
./gradlew assembleDebug

# Build arm64-v8a Release APK only
./gradlew assembleRelease -PabiTarget=arm64

# Build all split ABI APKs plus universal APK
./gradlew assembleRelease -PabiTarget=split

# Run local JVM unit tests
./gradlew :app:testDebugUnitTest
```

</details>

<details>
<summary><b>📜 Open-Source License & Third-Party Notices</b></summary>

- **License scope**: Original project source code is licensed under **[Apache License 2.0](./LICENSE)**. Custom app icon artwork rights are reserved by the project owner. Bundled third-party dependencies, model weights, and fonts remain under their respective original licenses.
- See **[`THIRD-PARTY-NOTICES.md`](./THIRD-PARTY-NOTICES.md)** for full attributions and license texts, also viewable in-app under **Settings → About → Third-Party Open-Source Licenses**.

| Category | Key Projects / Sources | License |
| :--- | :--- | :--- |
| Core Framework | AndroidX · Jetpack Compose (M3) · Room · DataStore · Kotlin Coroutines / Serialization · LiteRT | Apache-2.0 |
| Network & Images | OkHttp · Coil · smbj · Apache Commons Net · Bouncy Castle | Apache-2.0 / MIT |
| Archives | **libarchive-android** (cleanroom `RAR4 & RAR5 / CBR` decoding) · Apache Commons Compress · XZ for Java | Apache-2.0 / BSD-2-Clause / 0BSD |
| Image Enhancement | Waifu2x derived weights (`nagadomi/waifu2x`, `lookx2/waifu2x_upconv7_anime_noise1_2x`) · Anime4K reference (`bloc97/Anime4K`) | MIT |
| Bundled Fonts | JetBrains Mono · Plus Jakarta Sans · Space Grotesk (embedded free of charge, not sold standalone) | SIL OFL-1.1 |
| Design Reference | Palette inspired by `null2264/Yokai` · OPDS toolbar inspired by `foobnix/LibreraReader` (no upstream code copied) | Apache-2.0 / GPL-3.0 *(design reference only)* |

</details>

---

<div align="center">
<sub>
<a href="https://github.com/yexun1995/slippermanga">GitHub Repo</a> ·
<a href="https://github.com/yexun1995/slippermanga/releases">Releases</a> ·
<a href="https://github.com/yexun1995/slippermanga/issues">Issues</a> ·
<a href="./LICENSE">Apache-2.0</a> ·
<a href="./THIRD-PARTY-NOTICES.md">Third-Party Notices</a>
</sub>
</div>
