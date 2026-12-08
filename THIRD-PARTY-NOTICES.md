# Third-Party Notices & Open-Source Licenses

**拖鞋漫画 (Slipper Manga · `com.filo.slippermanga`)** incorporates or references the following third-party open-source libraries, AI model architectures/weights, typefaces, and testing tools. All copyright, patent, trademark, and attribution notices below are retained in accordance with their respective licenses.

> License Scope: Slipper Manga's original source code is licensed under [Apache License 2.0](./LICENSE). App branding and custom launcher artwork assets (`ic_launcher*`) remain subject to the project owner's rights, while bundled third-party libraries, AI model weights, and typefaces remain governed by their respective licenses listed below.

---

## 1. Summary of Third-Party Components

### A. AndroidX, Jetpack, Kotlin & Google AI Edge (Apache License 2.0)

| Component | Maven Coordinate / Source | Copyright / Holder | License |
| :--- | :--- | :--- | :--- |
| AndroidX Core / Activity / Lifecycle / Navigation / DocumentFile | `androidx.core:core-ktx`, `androidx.activity:activity-compose`, `androidx.lifecycle:*`, `androidx.navigation:navigation-compose`, `androidx.documentfile:documentfile` | The Android Open Source Project | Apache-2.0 |
| Jetpack Compose & Material 3 | `androidx.compose.*` | The Android Open Source Project | Apache-2.0 |
| AndroidX Room | `androidx.room:room-runtime`, `room-ktx`, `room-compiler` | The Android Open Source Project | Apache-2.0 |
| AndroidX DataStore | `androidx.datastore:datastore-preferences` | The Android Open Source Project | Apache-2.0 |
| Kotlin Coroutines & Serialization | `org.jetbrains.kotlinx:kotlinx-coroutines-*`, `kotlinx-serialization-json` | JetBrains s.r.o. and Kotlin Contributors | Apache-2.0 |
| Google AI Edge LiteRT | `com.google.ai.edge.litert:litert`, `litert-gpu` | Google LLC | Apache-2.0 |

### B. Networking, Image Loading & Storage (Apache License 2.0 / MIT)

| Component | Maven Coordinate / Source | Copyright / Holder | License |
| :--- | :--- | :--- | :--- |
| OkHttp & Logging Interceptor | `com.squareup.okhttp3:okhttp`, `logging-interceptor` | Square, Inc. | Apache-2.0 |
| Coil | `io.coil-kt:coil-compose` | Coil Contributors | Apache-2.0 |
| smbj | `com.hierynomus:smbj` | Jeroen van Erp (hierynomus) and Contributors | Apache-2.0 |
| Apache Commons Net | `commons-net:commons-net` | The Apache Software Foundation | Apache-2.0 |
| Apache Commons Compress | `org.apache.commons:commons-compress` | The Apache Software Foundation | Apache-2.0 |
| Bouncy Castle Provider | `org.bouncycastle:bcprov-jdk18on` | The Legion of the Bouncy Castle Inc. | MIT |
| XZ for Java | `org.tukaani:xz` | Lasse Collin and Contributors | 0BSD |
| **libarchive-android** | `me.zhanghai.android.libarchive:library:1.1.6` | Hai Zhang (`zhanghai`) | Apache-2.0 |
| **libarchive** *(cleanroom RAR4/RAR5 & bundled codecs)* | Bundled in `libarchive-android` (`libarchive-jni.so`, incl. `zlib`, `bzip2`, `liblzma`, `lz4`, `zstd`, `mbedtls`) | Tim Kientzle and The libarchive Contributors | BSD-2-Clause |

### C. Super-Resolution Models, Shaders & Algorithms (MIT License)

| Component | Upstream Project / Files | Copyright / Holder | License |
| :--- | :--- | :--- | :--- |
| **Waifu2x** (`UpConv7` TFLite & CNN presets) | Derived from `nagadomi/waifu2x` & `lookx2/waifu2x_upconv7_anime_noise1_2x` (`assets/models/*.tflite`, `*.json`, CNN shaders) | nagadomi; lookx2 | MIT |
| **Anime4K** pipeline design | Inspired by `bloc97/Anime4K` (`GlShaders.kt`, `Anime4kCpuFallback`) | bloc97 (algorithmic design); Slipper Manga Contributors (Kotlin/GLSL implementation) | MIT |

### D. Bundled Typefaces (SIL Open Font License 1.1)

| Typeface | Asset Path | Copyright / Holder | License |
| :--- | :--- | :--- | :--- |
| JetBrains Mono | `app/src/main/res/font/jetbrains_mono.ttf` | The JetBrains Mono Project Authors (JetBrains s.r.o.) | SIL OFL-1.1 |
| Plus Jakarta Sans | `app/src/main/res/font/plus_jakarta_sans.ttf` | The Plus Jakarta Sans Project Authors | SIL OFL-1.1 |
| Space Grotesk | `app/src/main/res/font/space_grotesk.ttf` | The Space Grotesk Project Authors | SIL OFL-1.1 |

### E. UI / UX Design References (No Upstream Source Code Copied)

| Reference | Upstream Project | Relationship | Upstream License |
| :--- | :--- | :--- | :--- |
| Theme color presets | `null2264/Yokai` | Cleanroom Jetpack Compose palette inspiration in `Color.kt` | Apache-2.0 |
| OPDS browser toolbar layout | `foobnix/LibreraReader` | Cleanroom Compose UX/layout inspiration only (no GPL source code copied) | GPL-3.0 |

### F. Test-Only Dependencies (Not Packaged in Release APK)

| Component | Maven Coordinate | Copyright / Holder | License |
| :--- | :--- | :--- | :--- |
| JUnit 4 | `junit:junit` | JUnit Contributors | EPL-1.0 |
| Robolectric | `org.robolectric:robolectric` | Robolectric Contributors | MIT |
| AndroidX Test / Espresso | `androidx.test.*` | The Android Open Source Project | Apache-2.0 |

---

## 2. Full License Texts & Required Attribution Notices

### Apache License, Version 2.0

All Apache-2.0 components listed above are governed by the Apache License, Version 2.0, a complete copy of which is provided in the root [`LICENSE`](./LICENSE) file (`http://www.apache.org/licenses/LICENSE-2.0`).

---

### BSD 2-Clause License (`libarchive` via `me.zhanghai.android.libarchive:library`)

> **Cleanroom RAR4 & RAR5 Notice:** The RAR4 and RAR5 decoders used by Slipper Manga via `libarchive` are independent cleanroom open-source implementations under the BSD 2-Clause License and do **not** incorporate proprietary WinRAR/UnRAR code. Its bundled compression filters (`zlib`, `bzip2`, `liblzma`, `lz4`, `zstd`, `mbedtls`) are all permissively licensed (zlib, bzip2-1.0.6, 0BSD/Public Domain, BSD-2-Clause/3-Clause, and Apache-2.0).

```text
Copyright (c) 2003-2024 Tim Kientzle and The libarchive Contributors
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice,
   this list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
POSSIBILITY OF SUCH DAMAGE.
```

---

### MIT License (`nagadomi/waifu2x`, `lookx2`, `bloc97/Anime4K`, `Bouncy Castle`, `Robolectric`)

```text
Copyright (c) 2015 nagadomi (waifu2x)
Copyright (c) lookx2 (waifu2x_upconv7_anime_noise1_2x TFLite conversion)
Copyright (c) 2019-2021 bloc97 (Anime4K)
Copyright (c) 2000 - 2024 The Legion of the Bouncy Castle Inc. (https://www.bouncycastle.org)
Copyright (c) 2010 Xtreme Labs and Pivotal Labs (Robolectric)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

### BSD Zero Clause License (`org.tukaani:xz`)

```text
Copyright (C) The XZ for Java authors and contributors

Permission to use, copy, modify, and/or distribute this software for
any purpose with or without fee is hereby granted.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL
WARRANTIES WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE
AUTHOR BE LIABLE FOR ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL
DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR
PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER
TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR
PERFORMANCE OF THIS SOFTWARE.
```

---

### SIL Open Font License, Version 1.1 (`JetBrains Mono`, `Plus Jakarta Sans`, `Space Grotesk`)

```text
Copyright 2020 The JetBrains Mono Project Authors (https://github.com/JetBrains/JetBrainsMono)
Copyright 2020 The Plus Jakarta Sans Project Authors (https://github.com/tokotype/PlusJakartaSans)
Copyright 2020 The Space Grotesk Project Authors (https://github.com/floriankarsten/space-grotesk)

This Font Software is licensed under the SIL Open Font License, Version 1.1.
This license is copied below, and is also available with a FAQ at:
https://openfontlicense.org

-----------------------------------------------------------
SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007
-----------------------------------------------------------

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide
development of collaborative font projects, to support the font creation
efforts of academic and linguistic communities, and to provide a free and
open framework in which fonts may be shared and improved in partnership
with others.

The OFL allows the licensed fonts to be used, studied, modified and
redistributed freely as long as they are not sold by themselves. The
fonts, including any derivative works, can be bundled, embedded,
redistributed and/or sold with any software provided that any reserved
names are not used by derivative works. The fonts and derivatives,
however, cannot be released under any other type of license. The
requirement for fonts to remain under this license does not apply
to any document created using the fonts or their derivatives.

DEFINITIONS
"Font Software" refers to the set of files released by the Copyright
Holder(s) under this license and clearly marked as such. This may
include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the
copyright statement(s).

"Original Version" refers to the collection of Font Software components as
distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting,
or substituting -- in part or in whole -- any of the components of the
Original Version, by changing formats or by porting the Font Software to a
new environment.

"Author" refers to any designer, engineer, programmer, technical
writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining
a copy of the Font Software, to use, study, copy, merge, embed, modify,
redistribute, and sell modified and unmodified copies of the Font Software,
subject to the following conditions:

1) Neither the Font Software nor any of its individual components,
in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled,
redistributed and/or sold with any software, provided that each copy
contains the above copyright notice and this permission notice. These
can be included either as stand-alone text files, human-readable headers
or in the appropriate machine-readable metadata fields within text or
binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font
Name(s) unless explicit written permission is granted by the corresponding
Copyright Holder. This restriction applies only to the primary font name as
presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font
Software shall not be used to endorse or promote products derived from
this Font Software without specific prior written permission.

5) The Font Software, modified or unmodified, in part or in whole,
must be distributed exclusively under this license, and may not be
distributed under any other license. The requirement for fonts to remain
under this license does not apply to any document created using the
Font Software.

TERMINATION
This license becomes null and void if any of the above conditions are
not met.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT
OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE
COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
INCLUDING ANY CLAIM FOR GENERAL, SPECIAL, INDIRECT, OR CONSEQUENTIAL
DAMAGES, ARISING FROM, OUT OF OR IN CONNECTION WITH THE USE OR THE
ABILITY TO USE THE FONT SOFTWARE OR THE INABILITY TO USE THE FONT SOFTWARE.
```
