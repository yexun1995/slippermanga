package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.cache.CoverGenerator
import com.example.data.local.db.MangaItemEntity
import com.example.data.model.MangaFormat
import com.example.data.model.detectArchiveFormat
import com.example.util.NaturalSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

class LocalSafScanner(
    private val context: Context,
    private val coverGenerator: CoverGenerator
) {
    suspend fun scanDirectory(
        sourceId: String,
        treeUri: Uri,
        generateCovers: Boolean,
        maxDepth: Int = 3
    ): Result<List<MangaItemEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val found = mutableListOf<MangaItemEntity>()
            scanRecursive(sourceId, treeUri, generateCovers, depth = 0, maxDepth = maxDepth, out = found)
            found.sortedWith { a, b -> NaturalSort.compare(a.title, b.title) }
        }
    }

    private suspend fun scanRecursive(
        sourceId: String,
        dirUri: Uri,
        generateCovers: Boolean,
        depth: Int,
        maxDepth: Int,
        out: MutableList<MangaItemEntity>
    ) {
        val children = listDirectChildrenFast(context, dirUri)
        val directImages = children
            .filter { !it.isDirectory && NaturalSort.isImageFile(it.name) }
            .sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

        if (directImages.isNotEmpty()) {
            val dirName = DocumentFile.fromSingleUri(context, dirUri)?.name
                ?: dirUri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                ?: "本地漫画"
            val uriStr = dirUri.toString()
            val mangaId = stableId(sourceId, uriStr)
            val coverPath = if (generateCovers) {
                coverGenerator.getExistingCoverPath(mangaId) ?: runCatching {
                    context.contentResolver.openInputStream(Uri.parse(directImages.first().fullPathOrUrl))?.use { stream ->
                        coverGenerator.saveCoverFromBytes(mangaId, stream.readBytes())
                    }
                }.getOrNull()
            } else null

            out.add(
                MangaItemEntity(
                    id = mangaId,
                    sourceId = sourceId,
                    title = dirName,
                    format = MangaFormat.FOLDER_IMAGES,
                    remoteUriOrPath = uriStr,
                    coverPath = coverPath,
                    totalPages = directImages.size,
                    fileSizeBytes = directImages.sumOf { it.sizeBytes }
                )
            )
        }

        for (child in children) {
            val name = child.name
            if (!child.isDirectory && NaturalSort.isArchiveFile(name)) {
                val uriStr = child.fullPathOrUrl
                val mangaId = stableId(sourceId, uriStr)
                val format = detectArchiveFormat(name)
                val coverPath = if (generateCovers) {
                    coverGenerator.getExistingCoverPath(mangaId)
                        ?: coverGenerator.saveCoverFromLocalUri(mangaId, Uri.parse(uriStr), name)
                } else null

                out.add(
                    MangaItemEntity(
                        id = mangaId,
                        sourceId = sourceId,
                        title = name.substringBeforeLast('.'),
                        format = format,
                        remoteUriOrPath = uriStr,
                        coverPath = coverPath,
                        fileSizeBytes = child.sizeBytes
                    )
                )
            } else if (child.isDirectory && depth < maxDepth && !name.startsWith(".")) {
                scanRecursive(sourceId, Uri.parse(child.fullPathOrUrl), generateCovers, depth + 1, maxDepth, out)
            }
        }
    }

    companion object {
        fun stableId(sourceId: String, uriOrPath: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest("$sourceId::$uriOrPath".toByteArray())
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }

        /**
         * Fast DocumentsContract query that accurately lists children for BOTH SAF tree root URIs
         * and nested subfolder document URIs inside a tree.
         */
        fun listDirectChildrenFast(context: Context, uri: Uri): List<RemoteDirectoryItem> {
            val queried = runCatching {
                val docId = if (DocumentsContract.isDocumentUri(context, uri)) {
                    DocumentsContract.getDocumentId(uri)
                } else {
                    DocumentsContract.getTreeDocumentId(uri)
                }
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, docId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                )
                val results = mutableListOf<RemoteDirectoryItem>()
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        val childId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        if (name.isNullOrBlank()) continue
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(uri, childId)
                        results.add(
                            RemoteDirectoryItem(
                                name = name,
                                fullPathOrUrl = childUri.toString(),
                                isDirectory = isDir,
                                sizeBytes = if (isDir) 0L else size
                            )
                        )
                    }
                } ?: return@runCatching null
                results
            }.getOrNull()

            if (queried != null) {
                return queried.sortedWith(
                    compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
            }

            val doc = DocumentFile.fromTreeUri(context, uri) ?: return emptyList()
            return doc.listFiles().mapNotNull { child ->
                val name = child.name ?: return@mapNotNull null
                RemoteDirectoryItem(
                    name = name,
                    fullPathOrUrl = child.uri.toString(),
                    isDirectory = child.isDirectory,
                    sizeBytes = if (child.isFile) child.length() else 0L
                )
            }.sortedWith(
                compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                    .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
            )
        }
    }
}
