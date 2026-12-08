package com.example.data.model

enum class LicenseKind(
    val shortLabel: String,
    val fullName: String
) {
    APACHE_2("Apache-2.0", "Apache License, Version 2.0"),
    MIT("MIT", "MIT License"),
    BSD_2_CLAUSE("BSD-2-Clause", "BSD 2-Clause \"Simplified\" License"),
    OFL_1_1("SIL OFL-1.1", "SIL Open Font License 1.1"),
    BSD_ZERO("0BSD", "BSD Zero Clause License"),
    EPL_1_0("EPL-1.0", "Eclipse Public License 1.0")
}

data class OpenSourceLibraryEntry(
    val id: String,
    val name: String,
    val coordinateOrSource: String,
    val category: String,
    val licenseKind: LicenseKind,
    val copyrightHolder: String,
    val usageSummary: String,
    val specialRestrictionNotice: String? = null
)

object OpenSourceLicenseRegistry {

    val entries: List<OpenSourceLibraryEntry> = listOf(
        OpenSourceLibraryEntry(
            id = "androidx_core",
            name = "AndroidX Core / Activity / Lifecycle / Navigation / DocumentFile",
            coordinateOrSource = "androidx.core:core-ktx · androidx.navigation:navigation-compose · androidx.documentfile",
            category = "Android 基础框架",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "The Android Open Source Project",
            usageSummary = "应用生命周期、边缘到边缘适配、SAF 本地目录访问与类型安全页面路由。"
        ),
        OpenSourceLibraryEntry(
            id = "compose_m3",
            name = "Jetpack Compose & Material 3",
            coordinateOrSource = "androidx.compose.material3 · androidx.compose.ui · androidx.compose.foundation",
            category = "UI 与渲染",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "The Android Open Source Project",
            usageSummary = "声明式界面、翻页/卷轴浏览视图、双指缩放与 Material 3 设计系统。"
        ),
        OpenSourceLibraryEntry(
            id = "androidx_room",
            name = "AndroidX Room",
            coordinateOrSource = "androidx.room:room-runtime · room-ktx · room-compiler",
            category = "数据持久化",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "The Android Open Source Project",
            usageSummary = "本地书架节点树、漫画条目、阅读进度与书签数据持久化。"
        ),
        OpenSourceLibraryEntry(
            id = "androidx_datastore",
            name = "AndroidX DataStore",
            coordinateOrSource = "androidx.datastore:datastore-preferences",
            category = "数据持久化",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "The Android Open Source Project",
            usageSummary = "全局阅读器、目录浏览、画质预设与手势偏好存储。"
        ),
        OpenSourceLibraryEntry(
            id = "kotlinx",
            name = "Kotlin Coroutines & Kotlinx Serialization",
            coordinateOrSource = "org.jetbrains.kotlinx:kotlinx-coroutines-* · kotlinx-serialization-json",
            category = "语言与并发",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "JetBrains s.r.o. and Kotlin Contributors",
            usageSummary = "协程异步调度、流式预取管线与结构化 JSON/导航参数序列化。"
        ),
        OpenSourceLibraryEntry(
            id = "litert",
            name = "Google AI Edge LiteRT & GPU Delegate",
            coordinateOrSource = "com.google.ai.edge.litert:litert · litert-gpu",
            category = "AI 画质增强",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "Google LLC",
            usageSummary = "Waifu2x UpConv7 .tflite 模型本地离线 GPU / XNNPACK 推理加速。"
        ),
        OpenSourceLibraryEntry(
            id = "okhttp",
            name = "OkHttp & Logging Interceptor",
            coordinateOrSource = "com.squareup.okhttp3:okhttp · logging-interceptor",
            category = "网络传输",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "Square, Inc.",
            usageSummary = "WebDAV / OPDS / LANraragi / HTTP 索引通信及 HTTP Range 字节分段读取。"
        ),
        OpenSourceLibraryEntry(
            id = "coil",
            name = "Coil Compose",
            coordinateOrSource = "io.coil-kt:coil-compose",
            category = "图片加载",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "Coil Contributors",
            usageSummary = "书架封面与目录预览缩略图异步解码与内存缓存。"
        ),
        OpenSourceLibraryEntry(
            id = "smbj",
            name = "smbj (SMB2 / SMB3 Java Client)",
            coordinateOrSource = "com.hierynomus:smbj",
            category = "网络传输",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "Jeroen van Erp (hierynomus) and Contributors",
            usageSummary = "局域网 SMBv2 ~ SMBv3.1.1 文件枚举与随机偏移流式读取。"
        ),
        OpenSourceLibraryEntry(
            id = "commons_net",
            name = "Apache Commons Net",
            coordinateOrSource = "commons-net:commons-net",
            category = "网络传输",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "The Apache Software Foundation",
            usageSummary = "FTP 目录访问与漫画文件下载。"
        ),
        OpenSourceLibraryEntry(
            id = "commons_compress",
            name = "Apache Commons Compress",
            coordinateOrSource = "org.apache.commons:commons-compress",
            category = "归档解压",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "The Apache Software Foundation",
            usageSummary = "7Z / CB7 漫画压缩包解析与单页图像提取。"
        ),
        OpenSourceLibraryEntry(
            id = "xz_java",
            name = "XZ for Java",
            coordinateOrSource = "org.tukaani:xz",
            category = "归档解压",
            licenseKind = LicenseKind.BSD_ZERO,
            copyrightHolder = "Lasse Collin and Contributors",
            usageSummary = "为 7Z / CB7 归档提供 LZMA / LZMA2 解压解码支持。"
        ),
        OpenSourceLibraryEntry(
            id = "bouncycastle",
            name = "Bouncy Castle Crypto Provider",
            coordinateOrSource = "org.bouncycastle:bcprov-jdk18on",
            category = "加密与安全",
            licenseKind = LicenseKind.MIT,
            copyrightHolder = "The Legion of the Bouncy Castle Inc.",
            usageSummary = "为 SMBv3 认证及加密会话提供 JCE 密码学算法支持。"
        ),
        OpenSourceLibraryEntry(
            id = "libarchive_android",
            name = "libarchive-android",
            coordinateOrSource = "me.zhanghai.android.libarchive:library:1.1.6",
            category = "归档解压",
            licenseKind = LicenseKind.APACHE_2,
            copyrightHolder = "Hai Zhang (zhanghai)",
            usageSummary = "为 Android 提供原生 libarchive JNI 绑定，实现 RAR4 / RAR5 本地与流式逐页解包。"
        ),
        OpenSourceLibraryEntry(
            id = "libarchive_native",
            name = "libarchive (原生核心与清洁室 RAR4/RAR5 解码器)",
            coordinateOrSource = "libarchive · zlib · bzip2 · liblzma · lz4 · zstd · mbedtls (via libarchive-android)",
            category = "归档解压",
            licenseKind = LicenseKind.BSD_2_CLAUSE,
            copyrightHolder = "Tim Kientzle and The libarchive Contributors",
            usageSummary = "基于独立清洁室实现的 RAR4 / RAR5 解码引擎及内置压缩滤波器，不含任何专有 UnRAR 闭源或限制性代码。"
        ),
        OpenSourceLibraryEntry(
            id = "waifu2x",
            name = "Waifu2x 模型架构与衍生权重",
            coordinateOrSource = "nagadomi/waifu2x · lookx2/waifu2x_upconv7_anime_noise1_2x (assets/models/waifu2x_*.tflite & *.json)",
            category = "AI 画质增强",
            licenseKind = LicenseKind.MIT,
            copyrightHolder = "nagadomi · lookx2",
            usageSummary = "离线 UpConv7 二次元动漫/漫画降噪与 2× 超分辨率权重（含 lookx2 转换的 TFLite 模型与衍生 JSON 权重）及 CNN 着色管线。"
        ),
        OpenSourceLibraryEntry(
            id = "anime4k",
            name = "Anime4K 算法管线参考",
            coordinateOrSource = "bloc97/Anime4K (GlShaders.kt & Anime4kCpuFallback)",
            category = "AI 画质增强",
            licenseKind = LicenseKind.MIT,
            copyrightHolder = "bloc97 (Algorithm Design) · Slipper Manga Contributors",
            usageSummary = "离线 OpenGL ES 实时方向推拉线条重构、去块降噪与防振铃超分实现。"
        ),
        OpenSourceLibraryEntry(
            id = "jetbrains_mono",
            name = "JetBrains Mono 字体",
            coordinateOrSource = "res/font/jetbrains_mono.ttf",
            category = "内置字体",
            licenseKind = LicenseKind.OFL_1_1,
            copyrightHolder = "The JetBrains Mono Project Authors (JetBrains s.r.o.)",
            usageSummary = "版本号、页码指示器与代码/许可文本等宽显示。",
            specialRestrictionNotice = "SIL OFL-1.1：允许随应用免费嵌入分发，但不得单独售卖字体文件，修改后的衍生字体不得使用原保留字体名称。"
        ),
        OpenSourceLibraryEntry(
            id = "plus_jakarta_sans",
            name = "Plus Jakarta Sans 字体",
            coordinateOrSource = "res/font/plus_jakarta_sans.ttf",
            category = "内置字体",
            licenseKind = LicenseKind.OFL_1_1,
            copyrightHolder = "The Plus Jakarta Sans Project Authors",
            usageSummary = "应用正文字体排版。",
            specialRestrictionNotice = "SIL OFL-1.1：允许随应用免费嵌入分发，但不得单独售卖字体文件。"
        ),
        OpenSourceLibraryEntry(
            id = "space_grotesk",
            name = "Space Grotesk 字体",
            coordinateOrSource = "res/font/space_grotesk.ttf",
            category = "内置字体",
            licenseKind = LicenseKind.OFL_1_1,
            copyrightHolder = "The Space Grotesk Project Authors",
            usageSummary = "界面标题与视觉强调排版。",
            specialRestrictionNotice = "SIL OFL-1.1：允许随应用免费嵌入分发，但不得单独售卖字体文件。"
        ),
        OpenSourceLibraryEntry(
            id = "test_tools",
            name = "JUnit 4 & Robolectric (仅测试环境)",
            coordinateOrSource = "junit:junit · org.robolectric:robolectric · androidx.test.*",
            category = "测试工具",
            licenseKind = LicenseKind.EPL_1_0,
            copyrightHolder = "JUnit Contributors / Robolectric Contributors",
            usageSummary = "仅在开发测试阶段运行本地 JVM 与 Robolectric 验收测试，不打包进安装包。"
        )
    )

    fun fullTextFor(kind: LicenseKind): String = when (kind) {
        LicenseKind.APACHE_2 -> APACHE_2_TEXT
        LicenseKind.MIT -> MIT_TEXT
        LicenseKind.BSD_2_CLAUSE -> BSD_2_CLAUSE_TEXT
        LicenseKind.OFL_1_1 -> OFL_1_1_TEXT
        LicenseKind.BSD_ZERO -> BSD_ZERO_TEXT
        LicenseKind.EPL_1_0 -> EPL_1_0_TEXT
    }

    private const val APACHE_2_TEXT = """Apache License
Version 2.0, January 2004
http://www.apache.org/licenses/

TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

1. Definitions.
"License" shall mean the terms and conditions for use, reproduction, and distribution as defined by Sections 1 through 9 of this document.
"Licensor" shall mean the copyright owner or entity authorized by the copyright owner that is granting the License.
"You" (or "Your") shall mean an individual or Legal Entity exercising permissions granted by this License.
"Source" form shall mean the preferred form for making modifications.
"Object" form shall mean any form resulting from mechanical transformation or translation of a Source form.
"Work" shall mean the work of authorship made available under the License.
"Derivative Works" shall mean any work based on (or derived from) the Work.

2. Grant of Copyright License.
Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable copyright license to reproduce, prepare Derivative Works of, publicly display, publicly perform, sublicense, and distribute the Work and such Derivative Works in Source or Object form.

3. Grant of Patent License.
Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable patent license to make, have made, use, offer to sell, sell, import, and otherwise transfer the Work.

4. Redistribution.
You may reproduce and distribute copies of the Work or Derivative Works thereof in any medium, with or without modifications, provided that You give recipients a copy of this License, retain all copyright, patent, trademark, and attribution notices, and include a readable copy of any NOTICE attribution notices.

7. Disclaimer of Warranty.
Licensor provides the Work on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.

8. Limitation of Liability.
In no event shall any Contributor be liable to You for damages arising as a result of this License or out of the use or inability to use the Work."""

    private const val MIT_TEXT = """MIT License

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
SOFTWARE."""

    private const val BSD_2_CLAUSE_TEXT = """BSD 2-Clause "Simplified" License (libarchive)

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE."""

    private const val BSD_ZERO_TEXT = """BSD Zero Clause License (0BSD)

Permission to use, copy, modify, and/or distribute this software for any purpose with or without fee is hereby granted.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE."""

    private const val OFL_1_1_TEXT = """SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007

PREAMBLE
The goals of the Open Font License (OFL) are to stimulate worldwide development of collaborative font projects and to provide a free and open framework in which fonts may be shared and improved in partnership with others.

PERMISSION & CONDITIONS
Permission is hereby granted, free of charge, to any person obtaining a copy of the Font Software, to use, study, copy, merge, embed, modify, redistribute, and sell modified and unmodified copies of the Font Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components, in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled, redistributed and/or sold with any software, provided that each copy contains the above copyright notice and this permission notice.

3) No Modified Version of the Font Software may use the Reserved Font Name(s) unless explicit written permission is granted by the corresponding Copyright Holder.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font Software shall not be used to endorse or promote products derived from this Font Software without specific prior written permission.

5) The Font Software, modified or unmodified, in part or in whole, must be distributed exclusively under this license, and may not be distributed under any other license.

DISCLAIMER
THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED."""

    private const val EPL_1_0_TEXT = """Eclipse Public License - v 1.0 (JUnit 4 Test Dependency)

THE ACCOMPANYING PROGRAM IS PROVIDED UNDER THE TERMS OF THIS ECLIPSE PUBLIC LICENSE ("AGREEMENT"). ANY USE, REPRODUCTION OR DISTRIBUTION OF THE PROGRAM CONSTITUTES RECIPIENT'S ACCEPTANCE OF THIS AGREEMENT.

Each Contributor grants Recipient a non-exclusive, worldwide, royalty-free copyright license to reproduce, prepare derivative works of, publicly display, publicly perform, distribute and sublicense the Contribution of such Contributor, if any, and such derivative works, in source code and object code form.

THE PROGRAM IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND."""
}
