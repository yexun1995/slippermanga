package com.example

import com.example.util.AbiInfoHelper
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AbiInfoHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun normalizeAndFormatCommonAbis() {
        assertEquals("arm64", AbiInfoHelper.formatAbiSet(listOf("arm64-v8a")))
        assertEquals("arm32", AbiInfoHelper.formatAbiSet(listOf("armeabi-v7a")))
        assertEquals("arm32", AbiInfoHelper.formatAbiSet(listOf("armeabi")))
        assertEquals("x86_64", AbiInfoHelper.formatAbiSet(listOf("x86_64")))
        assertEquals("x86", AbiInfoHelper.formatAbiSet(listOf("x86")))
        assertEquals("arm64 / arm32", AbiInfoHelper.formatAbiSet(listOf("armeabi-v7a", "arm64-v8a")))
        assertEquals(
            "universal",
            AbiInfoHelper.formatAbiSet(listOf("x86", "arm64-v8a", "x86_64", "armeabi-v7a"))
        )
    }

    @Test
    fun buildAbiFallbackNeverLeaksSplit() {
        assertEquals("", AbiInfoHelper.formatBuildAbiFallback("split"))
        assertEquals("universal", AbiInfoHelper.formatBuildAbiFallback("all"))
        assertEquals("arm64", AbiInfoHelper.formatBuildAbiFallback("arm64"))
        assertEquals("arm32", AbiInfoHelper.formatBuildAbiFallback("arm32"))
        assertEquals("arm64 / arm32", AbiInfoHelper.formatBuildAbiFallback("arm"))
    }

    @Test
    fun detectApkAbisReadsLibEntriesFromZip() {
        val apk = tempFolder.newFile("sample-arm64.apk")
        ZipOutputStream(FileOutputStream(apk)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libarchive-jni.so"))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libtensorflowlite_jni.so"))
            zos.closeEntry()
        }

        val detected = AbiInfoHelper.detectApkAbis(listOf(apk.absolutePath))
        assertEquals(setOf("arm64-v8a"), detected)
        assertEquals("arm64", AbiInfoHelper.formatAbiSet(detected))
    }

    @Test
    fun detectApkAbisHandlesSplitArm32AndUniversal() {
        val arm32Apk = tempFolder.newFile("sample-arm32.apk")
        ZipOutputStream(FileOutputStream(arm32Apk)).use { zos ->
            zos.putNextEntry(ZipEntry("lib/armeabi-v7a/libarchive-jni.so"))
            zos.closeEntry()
        }
        assertEquals("arm32", AbiInfoHelper.formatAbiSet(AbiInfoHelper.detectApkAbis(listOf(arm32Apk.absolutePath))))

        val universalApk = tempFolder.newFile("sample-universal.apk")
        ZipOutputStream(FileOutputStream(universalApk)).use { zos ->
            listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64").forEach { abi ->
                zos.putNextEntry(ZipEntry("lib/$abi/libarchive-jni.so"))
                zos.closeEntry()
            }
        }
        assertEquals("universal", AbiInfoHelper.formatAbiSet(AbiInfoHelper.detectApkAbis(listOf(universalApk.absolutePath))))
    }
}
