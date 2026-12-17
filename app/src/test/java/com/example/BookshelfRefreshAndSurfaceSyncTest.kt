package com.example

import com.example.data.cache.DirectoryRuntimeCache
import com.example.data.local.db.BookshelfNodeEntity
import com.example.data.local.db.BookshelfNodeKind
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.model.MangaFormat
import com.example.data.model.SourceProtocol
import com.example.data.remote.LocalSafScanner
import com.example.data.remote.RemoteDirectoryItem
import com.example.data.remote.SmbMangaClient
import com.example.data.repository.MangaRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class BookshelfRefreshAndSurfaceSyncTest {

    private fun smbSource(
        id: String = "smb_test",
        host: String = "192.168.1.10",
        shareName: String = "manga",
        remotePath: String = "/comics"
    ) = LibrarySourceEntity(
        id = id,
        name = "NAS 漫画库",
        protocol = SourceProtocol.SMB,
        baseUrl = "",
        host = host,
        port = 445,
        shareName = shareName,
        remotePath = remotePath
    )

    @Test
    fun `surface mount keeps root items and marks subdirectories unscanned without deep crawl`() {
        val source = smbSource()
        val rootPath = MangaRepository.defaultRootPathStatic(source)
        val entries = listOf(
            RemoteDirectoryItem("001.jpg", "comics/001.jpg", isDirectory = false, sizeBytes = 1024L),
            RemoteDirectoryItem("Vol_01.cbz", "comics/Vol_01.cbz", isDirectory = false, sizeBytes = 4096L),
            RemoteDirectoryItem("SeriesA", "comics/SeriesA", isDirectory = true),
            RemoteDirectoryItem("CollectionB", "comics/CollectionB", isDirectory = true)
        )

        val plan = MangaRepository.buildSurfaceNodesForDirectory(
            source = source,
            dirPathOrUrl = rootPath,
            dirName = source.name,
            parentKey = "",
            rawEntries = entries,
            existingMangaById = emptyMap(),
            existingNodesByNormPath = emptyMap(),
            forceRescanFolders = false,
            existingCoverLookup = { null }
        )

        assertEquals(4, plan.nodes.size)
        assertEquals(2, plan.mangaItems.size)
        assertTrue(plan.nodes.any { it.nodeKind == BookshelfNodeKind.MANGA_MERGED_IMAGES })
        assertTrue(plan.nodes.any { it.nodeKind == BookshelfNodeKind.MANGA_ARCHIVE && it.name == "Vol_01" })

        val folderNodes = plan.nodes.filter { it.nodeKind == BookshelfNodeKind.FOLDER }
        assertEquals(2, folderNodes.size)
        assertTrue(folderNodes.all { it.childCountHint == -1 })
    }

    @Test
    fun `surface refresh discovers new subfolder immediately while preserving existing leaf covers and collecting deleted subtrees`() {
        val source = smbSource()
        val rootPath = MangaRepository.defaultRootPathStatic(source)

        val leafMangaId = LocalSafScanner.stableId(source.id, "comics/FinishedComic")
        val existingLeafNode = BookshelfNodeEntity(
            id = LocalSafScanner.stableId(source.id, "::leafimg::comics/FinishedComic"),
            sourceId = source.id,
            parentPath = "",
            pathOrUrl = "comics/FinishedComic",
            name = "FinishedComic",
            nodeKind = BookshelfNodeKind.MANGA_FOLDER_IMAGES,
            format = MangaFormat.FOLDER_IMAGES,
            totalPages = 18,
            linkedMangaId = leafMangaId
        )
        val existingLeafManga = MangaItemEntity(
            id = leafMangaId,
            sourceId = source.id,
            title = "FinishedComic",
            format = MangaFormat.FOLDER_IMAGES,
            remoteUriOrPath = "comics/FinishedComic",
            totalPages = 18,
            lastReadPage = 7,
            isFavorite = true
        )
        val existingNestedFolder = BookshelfNodeEntity(
            id = LocalSafScanner.stableId(source.id, "::dir::comics/OngoingSeries"),
            sourceId = source.id,
            parentPath = "",
            pathOrUrl = "comics/OngoingSeries",
            name = "OngoingSeries",
            nodeKind = BookshelfNodeKind.FOLDER,
            childCountHint = 5
        )
        val deletedFolder = BookshelfNodeEntity(
            id = LocalSafScanner.stableId(source.id, "::dir::comics/RemovedFolder"),
            sourceId = source.id,
            parentPath = "",
            pathOrUrl = "comics/RemovedFolder",
            name = "RemovedFolder",
            nodeKind = BookshelfNodeKind.FOLDER,
            childCountHint = 1
        )
        val deletedChildMangaId = LocalSafScanner.stableId(source.id, "comics/RemovedFolder/Ch1.cbz")
        val deletedChildArc = BookshelfNodeEntity(
            id = LocalSafScanner.stableId(source.id, "comics/RemovedFolder::arc::comics/RemovedFolder/Ch1.cbz"),
            sourceId = source.id,
            parentPath = "comics/RemovedFolder",
            pathOrUrl = "comics/RemovedFolder/Ch1.cbz",
            name = "Ch1",
            nodeKind = BookshelfNodeKind.MANGA_ARCHIVE,
            linkedMangaId = deletedChildMangaId
        )

        val liveEntries = listOf(
            RemoteDirectoryItem("FinishedComic", "comics/FinishedComic", isDirectory = true),
            RemoteDirectoryItem("OngoingSeries", "comics/OngoingSeries", isDirectory = true),
            RemoteDirectoryItem("BrandNewFolder", "comics/BrandNewFolder", isDirectory = true)
        )

        val existingByNorm = listOf(existingLeafNode, existingNestedFolder, deletedFolder)
            .associateBy { MangaRepository.normalizeNodeKeyStatic(source.protocol, it.pathOrUrl) }

        val plan = MangaRepository.buildSurfaceNodesForDirectory(
            source = source,
            dirPathOrUrl = rootPath,
            dirName = source.name,
            parentKey = "",
            rawEntries = liveEntries,
            existingMangaById = mapOf(leafMangaId to existingLeafManga),
            existingNodesByNormPath = existingByNorm,
            forceRescanFolders = true,
            existingCoverLookup = { null }
        )

        val leafAfter = plan.nodes.first { it.name == "FinishedComic" }
        assertEquals(BookshelfNodeKind.MANGA_FOLDER_IMAGES, leafAfter.nodeKind)
        assertEquals(existingLeafManga.lastReadPage, plan.mangaItems.first { it.id == leafMangaId }.lastReadPage)

        val ongoingAfter = plan.nodes.first { it.name == "OngoingSeries" }
        assertEquals(BookshelfNodeKind.FOLDER, ongoingAfter.nodeKind)
        assertEquals(-1, ongoingAfter.childCountHint)

        val brandNew = plan.nodes.first { it.name == "BrandNewFolder" }
        assertEquals(BookshelfNodeKind.FOLDER, brandNew.nodeKind)
        assertEquals(-1, brandNew.childCountHint)

        val (descParents, descMangaIds) = MangaRepository.collectSubtreeDescendants(
            rootParentKey = MangaRepository.normalizeNodeKeyStatic(source.protocol, deletedFolder.pathOrUrl),
            protocol = source.protocol,
            allSourceNodes = listOf(existingLeafNode, existingNestedFolder, deletedFolder, deletedChildArc)
        )
        assertEquals(listOf("comics/RemovedFolder"), descParents)
        assertEquals(listOf(deletedChildMangaId), descMangaIds)
    }

    @Test
    fun `progressive folder scan promotes pure image directory to comic work and populates mixed folder direct children`() {
        val source = smbSource()
        val pureFolderNode = BookshelfNodeEntity(
            id = LocalSafScanner.stableId(source.id, "::dir::comics/OneShot"),
            sourceId = source.id,
            parentPath = "",
            pathOrUrl = "comics/OneShot",
            name = "OneShot",
            nodeKind = BookshelfNodeKind.FOLDER,
            childCountHint = -1
        )
        val pureImages = listOf(
            RemoteDirectoryItem("001.jpg", "comics/OneShot/001.jpg", isDirectory = false, sizeBytes = 100L),
            RemoteDirectoryItem("002.png", "comics/OneShot/002.png", isDirectory = false, sizeBytes = 200L),
            RemoteDirectoryItem("010.webp", "comics/OneShot/010.webp", isDirectory = false, sizeBytes = 300L)
        )
        val purePlan = MangaRepository.planProgressiveFolderStep(
            source = source,
            folderNode = pureFolderNode,
            rawEntries = pureImages,
            existingMangaById = emptyMap(),
            allSourceNodes = listOf(pureFolderNode),
            forceRescanGrandchildren = false,
            existingCoverLookup = { null }
        )

        assertTrue(purePlan.nodeIdsToDelete.contains(pureFolderNode.id))
        assertEquals(1, purePlan.nodesToUpsert.size)
        val promotedNode = purePlan.nodesToUpsert.first()
        assertEquals(BookshelfNodeKind.MANGA_FOLDER_IMAGES, promotedNode.nodeKind)
        assertEquals(3, promotedNode.totalPages)
        assertEquals(600L, promotedNode.sizeBytes)
        assertNotNull(promotedNode.linkedMangaId)
        assertEquals(1, purePlan.mangaToUpsert.size)

        val mixedFolderNode = BookshelfNodeEntity(
            id = LocalSafScanner.stableId(source.id, "::dir::comics/MixedAuthor"),
            sourceId = source.id,
            parentPath = "",
            pathOrUrl = "comics/MixedAuthor",
            name = "MixedAuthor",
            nodeKind = BookshelfNodeKind.FOLDER,
            childCountHint = -1
        )
        val mixedEntries = listOf(
            RemoteDirectoryItem("cover.jpg", "comics/MixedAuthor/cover.jpg", isDirectory = false, sizeBytes = 500L),
            RemoteDirectoryItem("Vol1.cbz", "comics/MixedAuthor/Vol1.cbz", isDirectory = false, sizeBytes = 2000L),
            RemoteDirectoryItem("Ch02", "comics/MixedAuthor/Ch02", isDirectory = true)
        )
        val mixedPlan = MangaRepository.planProgressiveFolderStep(
            source = source,
            folderNode = mixedFolderNode,
            rawEntries = mixedEntries,
            existingMangaById = emptyMap(),
            allSourceNodes = listOf(mixedFolderNode),
            forceRescanGrandchildren = false,
            existingCoverLookup = { null }
        )

        val updatedParent = mixedPlan.nodesToUpsert.first { it.id == mixedFolderNode.id }
        assertEquals(BookshelfNodeKind.FOLDER, updatedParent.nodeKind)
        assertEquals(3, updatedParent.childCountHint)

        val childParentKey = "comics/MixedAuthor"
        assertTrue(mixedPlan.parentPathsToClear.contains(childParentKey))
        val children = mixedPlan.nodesToUpsert.filter { it.parentPath == childParentKey }
        assertEquals(3, children.size)
        assertTrue(children.any { it.nodeKind == BookshelfNodeKind.MANGA_MERGED_IMAGES })
        assertTrue(children.any { it.nodeKind == BookshelfNodeKind.MANGA_ARCHIVE && it.name == "Vol1" })
        val grandChildDir = children.first { it.nodeKind == BookshelfNodeKind.FOLDER && it.name == "Ch02" }
        assertEquals(-1, grandChildDir.childCountHint)
    }

    @Test
    fun `smb root path resolver handles share subpaths consistently without double prefixing`() {
        val src = smbSource(
            host = "192.168.1.10",
            shareName = "manga/comics",
            remotePath = "/"
        )
        val resolvedRoot = MangaRepository.defaultRootPathStatic(src)
        assertEquals("comics", resolvedRoot)
        assertEquals(
            "comics/NewFolder",
            SmbMangaClient.resolveEffectiveRemotePath(src.host, src.shareName, "comics/NewFolder")
        )
        assertEquals(
            "library/sub",
            SmbMangaClient.resolveEffectiveRemotePath("smb://192.168.1.10/share/library/sub", "", "/")
        )
    }

    @Test
    fun `directory runtime cache invalidates per source cleanly on refresh`() {
        val tempDir = Files.createTempDirectory("dir_cache_test").toFile()
        try {
            val cache = DirectoryRuntimeCache(tempDir)
            cache.put(
                sourceId = "smb_1",
                dirPathOrUrl = "comics",
                items = listOf(RemoteDirectoryItem("OldComic", "comics/OldComic", isDirectory = true))
            )
            assertNotNull(cache.getFresh("smb_1", "comics"))

            cache.invalidateSource("smb_1")
            assertNull(cache.getFresh("smb_1", "comics"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
