package com.example

import com.example.data.local.db.MangaPreferenceEntity
import com.example.data.remote.RemoteSeekableZipReader
import com.example.data.remote.SeekableByteSource
import com.example.util.NaturalSort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReaderStreamingAndBookmarksTest {

    private class CountingMemorySeekableSource(
        private val data: ByteArray
    ) : SeekableByteSource {
        override val size: Long get() = data.size.toLong()
        var totalBytesRead: Long = 0L
            private set
        var rangeCallCount: Int = 0
            private set

        override suspend fun readRange(offset: Long, length: Int): ByteArray {
            rangeCallCount++
            val safeStart = offset.toInt().coerceIn(0, data.size)
            val safeEnd = (safeStart + length).coerceIn(safeStart, data.size)
            val slice = data.copyOfRange(safeStart, safeEnd)
            totalBytesRead += slice.size.toLong()
            return slice
        }

        override fun close() = Unit
    }

    private fun buildSyntheticCbz(): Pair<ByteArray, Map<String, ByteArray>> {
        val rng = java.util.Random(42L)
        val p1 = ByteArray(48_000).also { rng.nextBytes(it) }
        val p2 = ByteArray(180_000).also { rng.nextBytes(it) }
        val p3 = ByteArray(220_000).also { rng.nextBytes(it) }
        val pages = linkedMapOf(
            "第01话/page_001.jpg" to p1,
            "第01话/page_002.png" to p2,
            "第01话/page_010.webp" to p3
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            var idx = 0
            pages.forEach { (name, bytes) ->
                val entry = ZipEntry(name)
                if (idx == 0) {
                    // STORED entry for page 1
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.compressedSize = bytes.size.toLong()
                    val crc = CRC32().apply { update(bytes) }.value
                    entry.crc = crc
                } else {
                    // DEFLATED entries for remaining pages
                    entry.method = ZipEntry.DEFLATED
                }
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
                idx++
            }
        }
        return baos.toByteArray() to pages
    }

    @Test
    fun `streaming zip reader parses directory and extracts first page without downloading whole archive`() = runBlocking {
        val (zipBytes, expectedPages) = buildSyntheticCbz()
        val source = CountingMemorySeekableSource(zipBytes)

        RemoteSeekableZipReader.open(source).use { reader ->
            val imageEntries = reader.entries
                .filter { !it.isDirectory }
                .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

            assertEquals(3, imageEntries.size)
            assertEquals("第01话/page_001.jpg", imageEntries[0].name)
            assertEquals("第01话/page_002.png", imageEntries[1].name)
            assertEquals("第01话/page_010.webp", imageEntries[2].name)

            val firstPageBytes = reader.readEntryBytes(imageEntries[0])
            assertArrayEquals(expectedPages["第01话/page_001.jpg"], firstPageBytes)

            // Proves streaming only fetches EOCD/CD + page 1 instead of the whole archive (~224 KB)
            assertTrue(
                "Expected partial reads (${source.totalBytesRead} B) to stay well below full archive (${zipBytes.size} B)",
                source.totalBytesRead < zipBytes.size / 2L
            )

            // Verify DEFLATED entry also inflates cleanly
            val thirdPageBytes = reader.readEntryBytes(imageEntries[2])
            assertArrayEquals(expectedPages["第01话/page_010.webp"], thirdPageBytes)
        }
    }

    @Test
    fun `bookmarkSet parses sorts and safely removes bookmark pages`() {
        val initial = MangaPreferenceEntity(
            mangaId = "manga_test",
            bookmarksCsv = "12, 2, 12, invalid, 5, 0"
        )
        assertEquals(listOf(0, 2, 5, 12), initial.bookmarkSet().sorted())

        val afterAdd = (initial.bookmarkSet() + 7).sorted().joinToString(",")
        assertEquals("0,2,5,7,12", afterAdd)

        val afterRemove = (initial.copy(bookmarksCsv = afterAdd).bookmarkSet() - 5)
            .sorted()
            .joinToString(",")
        assertEquals("0,2,7,12", afterRemove)
    }
}
