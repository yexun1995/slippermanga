package com.example

import com.example.data.remote.Rar5EncryptedArchiveException
import com.example.data.remote.Rar5UnsupportedFormatException
import com.example.data.remote.RemoteSeekableRar5Reader
import com.example.data.remote.SeekableByteSource
import com.example.util.NaturalSort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.CRC32

class Rar5StreamingTest {

    private class CountingSeekableSource(private val data: ByteArray) : SeekableByteSource {
        override val size: Long get() = data.size.toLong()
        var totalBytesRead: Long = 0L
            private set

        override suspend fun readRange(offset: Long, length: Int): ByteArray {
            val safeStart = offset.toInt().coerceIn(0, data.size)
            val safeEnd = (safeStart + length).coerceIn(safeStart, data.size)
            val slice = data.copyOfRange(safeStart, safeEnd)
            totalBytesRead += slice.size.toLong()
            return slice
        }

        override fun close() = Unit
    }

    private fun writeVint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            var b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v != 0L) b = b or 0x80
            out.write(b)
            if (v == 0L) break
        }
    }

    private fun writeU32LE(out: ByteArrayOutputStream, value: Long) {
        out.write((value and 0xFF).toInt())
        out.write(((value ushr 8) and 0xFF).toInt())
        out.write(((value ushr 16) and 0xFF).toInt())
        out.write(((value ushr 24) and 0xFF).toInt())
    }

    private fun wrapRar5Block(headerBody: ByteArray, dataPayload: ByteArray = ByteArray(0)): ByteArray {
        val headerSizeBytes = ByteArrayOutputStream().apply { writeVint(this, headerBody.size.toLong()) }.toByteArray()
        val crc = CRC32().apply {
            update(headerSizeBytes)
            update(headerBody)
        }.value
        return ByteArrayOutputStream().apply {
            writeU32LE(this, crc)
            write(headerSizeBytes)
            write(headerBody)
            if (dataPayload.isNotEmpty()) write(dataPayload)
        }.toByteArray()
    }

    private fun buildMainHeader(solid: Boolean = false): ByteArray {
        val body = ByteArrayOutputStream().apply {
            writeVint(this, 1L) // HEAD_MAIN
            writeVint(this, 0L) // headerFlags
            writeVint(this, if (solid) 0x0004L else 0L) // archiveFlags
        }.toByteArray()
        return wrapRar5Block(body)
    }

    private fun buildFileBlock(
        name: String,
        payload: ByteArray,
        isDirectory: Boolean = false,
        compressionMethod: Int = 0,
        solidBit: Boolean = false,
        encryptedExtra: Boolean = false
    ): ByteArray {
        val extraArea = if (encryptedExtra) {
            ByteArrayOutputStream().apply {
                val recBody = ByteArrayOutputStream().apply {
                    writeVint(this, 0x01L) // FHEXTRA_CRYPT
                    writeVint(this, 0L) // version
                    writeVint(this, 0L) // enc flags
                }.toByteArray()
                writeVint(this, recBody.size.toLong())
                write(recBody)
            }.toByteArray()
        } else {
            ByteArray(0)
        }

        val nameBytes = name.toByteArray(Charsets.UTF_8)
        var headerFlags = 0L
        if (extraArea.isNotEmpty()) headerFlags = headerFlags or 0x0001L
        if (payload.isNotEmpty()) headerFlags = headerFlags or 0x0002L

        val fileFlags = if (isDirectory) 0x0001L else 0x0004L // CRC32 present on files
        var compInfo = (compressionMethod.toLong() shl 7)
        if (solidBit) compInfo = compInfo or 0x0040L

        val body = ByteArrayOutputStream().apply {
            writeVint(this, 2L) // HEAD_FILE
            writeVint(this, headerFlags)
            if (extraArea.isNotEmpty()) writeVint(this, extraArea.size.toLong())
            if (payload.isNotEmpty()) writeVint(this, payload.size.toLong())
            writeVint(this, fileFlags)
            writeVint(this, payload.size.toLong()) // unpacked size
            writeVint(this, if (isDirectory) 0x10L else 0x20L) // attributes
            if (!isDirectory) {
                val dataCrc = CRC32().apply { update(payload) }.value
                writeU32LE(this, dataCrc)
            }
            writeVint(this, compInfo)
            writeVint(this, 0L) // hostOS = Windows
            writeVint(this, nameBytes.size.toLong())
            write(nameBytes)
            if (extraArea.isNotEmpty()) write(extraArea)
        }.toByteArray()
        return wrapRar5Block(body, payload)
    }

    private fun buildEndHeader(): ByteArray {
        val body = ByteArrayOutputStream().apply {
            writeVint(this, 5L) // HEAD_ENDARC
            writeVint(this, 0L)
            writeVint(this, 0L)
        }.toByteArray()
        return wrapRar5Block(body)
    }

    private fun buildSyntheticRar5(
        entries: List<ByteArray>,
        solidMain: Boolean = false
    ): ByteArray {
        val rar5Magic = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        return ByteArrayOutputStream().apply {
            write(rar5Magic)
            write(buildMainHeader(solid = solidMain))
            entries.forEach { write(it) }
            write(buildEndHeader())
        }.toByteArray()
    }

    @Test
    fun `rar5 seekable reader indexes headers and reads stored page 1 without downloading full archive`() = runBlocking {
        val rng = Random(77L)
        val p1 = ByteArray(28_000).also { rng.nextBytes(it) }
        val p2 = ByteArray(160_000).also { rng.nextBytes(it) }
        val p3 = ByteArray(200_000).also { rng.nextBytes(it) }

        val archiveBytes = buildSyntheticRar5(
            listOf(
                buildFileBlock("第01话", ByteArray(0), isDirectory = true),
                buildFileBlock("第01话/010.webp", p3),
                buildFileBlock("第01话/001.jpg", p1),
                buildFileBlock("第01话/002.png", p2)
            )
        )
        val source = CountingSeekableSource(archiveBytes)

        RemoteSeekableRar5Reader.open(source).use { reader ->
            val images = reader.entries
                .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

            assertEquals(3, images.size)
            assertEquals("第01话/001.jpg", images[0].name)
            assertEquals("第01话/002.png", images[1].name)
            assertEquals("第01话/010.webp", images[2].name)
            assertTrue(images.all { reader.canRandomAccess(it) })

            val firstBytes = reader.readStoredEntryBytes(images[0])
            assertArrayEquals(p1, firstBytes)
            assertTrue(
                "Expected partial reads (${source.totalBytesRead} B) to be much less than archive (${archiveBytes.size} B)",
                source.totalBytesRead < archiveBytes.size / 3L
            )
        }
    }

    @Test
    fun `rar5 seekable reader detects compressed solid and encrypted entries accurately`() = runBlocking {
        val payload = ByteArray(4096) { 0x5A }
        val archiveBytes = buildSyntheticRar5(
            entries = listOf(
                buildFileBlock("001.jpg", payload, compressionMethod = 3, solidBit = false),
                buildFileBlock("002.jpg", payload, compressionMethod = 0, solidBit = true),
                buildFileBlock("003.jpg", payload, compressionMethod = 0, encryptedExtra = true)
            ),
            solidMain = false
        )
        val source = CountingSeekableSource(archiveBytes)
        RemoteSeekableRar5Reader.open(source).use { reader ->
            assertEquals(3, reader.entries.size)
            assertEquals(3, reader.entries[0].compressionMethod)
            assertFalse(reader.canRandomAccess(reader.entries[0]))
            assertTrue(reader.entries[1].isSolid)
            assertFalse(reader.canRandomAccess(reader.entries[1]))
            assertTrue(reader.entries[2].isEncrypted)
            assertFalse(reader.canRandomAccess(reader.entries[2]))
        }
    }

    @Test(expected = Rar5EncryptedArchiveException::class)
    fun `rar5 seekable reader rejects encrypted header block immediately`() {
        runBlocking {
            val encHeader = wrapRar5Block(byteArrayOf(4, 0, 0)) // HEAD_CRYPT = 4
            val bytes = buildSyntheticRar5(listOf(encHeader))
            RemoteSeekableRar5Reader.open(CountingSeekableSource(bytes)).close()
        }
    }

    @Test(expected = Rar5UnsupportedFormatException::class)
    fun `rar5 seekable reader throws unsupported format on rar4 magic`() {
        runBlocking {
            val rar4 = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08)
            RemoteSeekableRar5Reader.open(CountingSeekableSource(rar4)).close()
        }
    }
}
