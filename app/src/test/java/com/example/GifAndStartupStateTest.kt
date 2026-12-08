package com.example

import com.example.data.model.AppPreferences
import com.example.data.model.BookshelfMode
import com.example.ui.viewmodel.LibraryUiState
import com.example.util.GifFrameInspector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class GifAndStartupStateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `isGifHeader recognizes GIF87a and GIF89a only`() {
        assertTrue(GifFrameInspector.isGifHeader("GIF89a\u0001\u0000".toByteArray(Charsets.US_ASCII)))
        assertTrue(GifFrameInspector.isGifHeader("GIF87a\u0001\u0000".toByteArray(Charsets.US_ASCII)))
        assertFalse(GifFrameInspector.isGifHeader("PNG\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)))
        assertFalse(GifFrameInspector.isGifHeader("GIF8".toByteArray(Charsets.US_ASCII)))
    }

    @Test
    fun `isSupportedSingleImageMagic recognizes common image formats and rejects archives`() {
        assertTrue(GifFrameInspector.isSupportedSingleImageMagic("GIF89a......".toByteArray(Charsets.US_ASCII)))
        assertTrue(GifFrameInspector.isSupportedSingleImageMagic(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertTrue(GifFrameInspector.isSupportedSingleImageMagic(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertTrue(GifFrameInspector.isSupportedSingleImageMagic("RIFF1234WEBP".toByteArray(Charsets.US_ASCII)))
        assertTrue(GifFrameInspector.isSupportedSingleImageMagic(byteArrayOf(0x42, 0x4D, 0x00, 0x00)))

        // ZIP / RAR headers must NOT be treated as single images
        assertFalse(GifFrameInspector.isSupportedSingleImageMagic(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(GifFrameInspector.isSupportedSingleImageMagic(byteArrayOf(0x52, 0x61, 0x72, 0x21)))
    }

    @Test
    fun `isAnimatedGif detects multi-frame GIF89a with GCT and extensions`() {
        val bytes = buildSyntheticGif(
            header = "GIF89a",
            includeGct = true,
            includeNetscapeExt = true,
            frameCount = 2,
            includeLctOnFirstFrame = false
        )
        assertTrue(GifFrameInspector.isAnimatedGif(bytes))

        val file = tempFolder.newFile("anim_test.gif")
        file.writeBytes(bytes)
        assertTrue(GifFrameInspector.isAnimatedGif(file))
    }

    @Test
    fun `isAnimatedGif detects multi-frame GIF87a with Local Color Table`() {
        val bytes = buildSyntheticGif(
            header = "GIF87a",
            includeGct = false,
            includeNetscapeExt = false,
            frameCount = 3,
            includeLctOnFirstFrame = true
        )
        assertTrue(GifFrameInspector.isAnimatedGif(bytes))
    }

    @Test
    fun `isAnimatedGif returns false for single-frame GIF even if LZW payload contains 0x2C bytes`() {
        val bytes = buildSyntheticGif(
            header = "GIF89a",
            includeGct = true,
            includeNetscapeExt = false,
            frameCount = 1,
            includeLctOnFirstFrame = true,
            lzwPayloadOverride = byteArrayOf(0x2C, 0x21, 0xF9.toByte(), 0x2C, 0x3B)
        )
        assertFalse(GifFrameInspector.isAnimatedGif(bytes))

        val file = tempFolder.newFile("static_test.gif")
        file.writeBytes(bytes)
        assertFalse(GifFrameInspector.isAnimatedGif(file))
    }

    @Test
    fun `LibraryUiState prevents Category mode layout mismatch before preferences load`() {
        val unloadedState = LibraryUiState()
        assertFalse(unloadedState.isPreferencesLoaded)
        assertFalse(unloadedState.isCategoryPickerRoot)

        val categoryLoaded = LibraryUiState(
            appPreferences = AppPreferences(bookshelfMode = BookshelfMode.CATEGORY),
            isPreferencesLoaded = true
        )
        assertTrue(categoryLoaded.isPreferencesLoaded)
        assertTrue(categoryLoaded.isCategoryPickerRoot)

        val classicLoaded = LibraryUiState(
            appPreferences = AppPreferences(bookshelfMode = BookshelfMode.CLASSIC),
            isPreferencesLoaded = true
        )
        assertTrue(classicLoaded.isPreferencesLoaded)
        assertFalse(classicLoaded.isCategoryPickerRoot)
    }

    private fun buildSyntheticGif(
        header: String,
        includeGct: Boolean,
        includeNetscapeExt: Boolean,
        frameCount: Int,
        includeLctOnFirstFrame: Boolean,
        lzwPayloadOverride: ByteArray? = null
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(header.toByteArray(Charsets.US_ASCII))

        // Logical Screen Descriptor: 10x10, packed field
        out.write(byteArrayOf(10, 0, 10, 0))
        val gctPacked = if (includeGct) 0x80 else 0x00 // 2-color GCT (3 * 2 = 6 bytes)
        out.write(byteArrayOf(gctPacked.toByte(), 0, 0))
        if (includeGct) {
            out.write(ByteArray(6) { 0x11 })
        }

        if (includeNetscapeExt) {
            out.write(0x21)
            out.write(0xFF)
            out.write(11)
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(3)
            out.write(byteArrayOf(1, 0, 0))
            out.write(0)
        }

        for (i in 0 until frameCount) {
            if (header == "GIF89a") {
                // Graphic Control Extension
                out.write(0x21)
                out.write(0xF9)
                out.write(4)
                out.write(byteArrayOf(0, 10, 0, 0))
                out.write(0)
            }
            // Image Descriptor
            out.write(0x2C)
            out.write(byteArrayOf(0, 0, 0, 0, 10, 0, 10, 0))
            val lctFlag = if (i == 0 && includeLctOnFirstFrame) 0x80 else 0x00
            out.write(lctFlag)
            if (lctFlag != 0) {
                out.write(ByteArray(6) { 0x22 })
            }
            // LZW Minimum Code Size
            out.write(2)
            // Single data sub-block
            val payload = lzwPayloadOverride ?: byteArrayOf(0x4C, 0x01, 0x00)
            out.write(payload.size)
            out.write(payload)
            out.write(0) // Sub-block terminator
        }
        out.write(0x3B) // Trailer
        return out.toByteArray()
    }
}
