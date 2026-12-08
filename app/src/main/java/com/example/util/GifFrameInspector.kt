package com.example.util

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Lightweight, zero-Android-dependency GIF header and block-structure inspector.
 * Determines whether a byte stream / file is a GIF image and whether it contains
 * 2 or more image frames (animated GIF), without decompressing LZW pixel data.
 */
object GifFrameInspector {

    fun isGifHeader(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length < 6 || bytes.size < 6) return false
        val isG = bytes[0] == 'G'.code.toByte()
        val isI = bytes[1] == 'I'.code.toByte()
        val isF = bytes[2] == 'F'.code.toByte()
        val is8 = bytes[3] == '8'.code.toByte()
        val is7or9 = bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()
        val isA = bytes[5] == 'a'.code.toByte()
        return isG && isI && isF && is8 && is7or9 && isA
    }

    fun isSupportedSingleImageMagic(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length < 4 || bytes.size < 4) return false
        if (isGifHeader(bytes, length)) return true
        // PNG: 89 50 4E 47
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return true
        }
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return true
        }
        // WebP: RIFF....WEBP
        if (length >= 12 && bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return true
        }
        // BMP: 42 4D
        if (bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte()) {
            return true
        }
        return false
    }

    fun isAnimatedGif(bytes: ByteArray): Boolean {
        if (!isGifHeader(bytes)) return false
        return runCatching {
            ByteArrayInputStream(bytes).use { isAnimatedGif(it) }
        }.getOrDefault(false)
    }

    fun isAnimatedGif(file: File): Boolean {
        if (!file.exists() || file.length() < 14L) return false
        return runCatching {
            BufferedInputStream(FileInputStream(file), 16 * 1024).use { isAnimatedGif(it) }
        }.getOrDefault(false)
    }

    fun isAnimatedGif(inputStream: InputStream): Boolean {
        val header = ByteArray(6)
        if (!readFullyOrFalse(inputStream, header)) return false
        if (!isGifHeader(header)) return false

        // Logical Screen Descriptor (7 bytes)
        val lsd = ByteArray(7)
        if (!readFullyOrFalse(inputStream, lsd)) return false
        val lsdPacked = lsd[4].toInt() and 0xFF
        val hasGct = (lsdPacked and 0x80) != 0
        if (hasGct) {
            val gctSize = 3 * (1 shl ((lsdPacked and 0x07) + 1))
            if (!skipFullyOrFalse(inputStream, gctSize.toLong())) return false
        }

        var frameCount = 0
        while (true) {
            val blockMarker = inputStream.read()
            if (blockMarker < 0) break
            when (blockMarker) {
                0x3B -> {
                    // GIF Trailer
                    break
                }
                0x21 -> {
                    // Extension Introducer: 1-byte label + data sub-blocks
                    val label = inputStream.read()
                    if (label < 0) break
                    if (!skipSubBlocks(inputStream)) break
                }
                0x2C -> {
                    // Image Descriptor
                    frameCount++
                    if (frameCount >= 2) return true

                    val imgDesc = ByteArray(9)
                    if (!readFullyOrFalse(inputStream, imgDesc)) break
                    val imgPacked = imgDesc[8].toInt() and 0xFF
                    val hasLct = (imgPacked and 0x80) != 0
                    if (hasLct) {
                        val lctSize = 3 * (1 shl ((imgPacked and 0x07) + 1))
                        if (!skipFullyOrFalse(inputStream, lctSize.toLong())) break
                    }
                    // LZW Minimum Code Size byte
                    if (inputStream.read() < 0) break
                    if (!skipSubBlocks(inputStream)) break
                }
                0x00 -> {
                    // Zero padding byte between blocks
                    continue
                }
                else -> {
                    // Unknown/corrupt block marker
                    break
                }
            }
        }
        return frameCount >= 2
    }

    private fun skipSubBlocks(input: InputStream): Boolean {
        while (true) {
            val subBlockSize = input.read()
            if (subBlockSize < 0) return false
            if (subBlockSize == 0) return true
            if (!skipFullyOrFalse(input, subBlockSize.toLong())) return false
        }
    }

    private fun readFullyOrFalse(input: InputStream, buffer: ByteArray): Boolean {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) return false
            offset += read
        }
        return true
    }

    private fun skipFullyOrFalse(input: InputStream, count: Long): Boolean {
        var remaining = count
        val scratch = ByteArray(minOf(count, 4096L).toInt().coerceAtLeast(1))
        while (remaining > 0L) {
            val toRead = minOf(remaining, scratch.size.toLong()).toInt()
            val read = input.read(scratch, 0, toRead)
            if (read < 0) return false
            remaining -= read
        }
        return true
    }
}
