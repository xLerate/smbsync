package com.modernsmbsync.data.local

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.domain.model.LocalFolderStats
import com.modernsmbsync.domain.model.SourceFile
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.InputStream

/** Lists SAF trees with direct child-document queries; `DocumentFile.listFiles()` is too slow (one IPC per field). */
class SafLocalFileRepository(private val resolver: ContentResolver, private val dispatchers: AppDispatchers) :
    LocalFileRepository {

    private sealed interface Entry {
        val documentId: String
        val name: String
        val relativePath: String

        data class Dir(override val documentId: String, override val name: String, override val relativePath: String) :
            Entry

        data class File(
            override val documentId: String,
            override val name: String,
            override val relativePath: String,
            val sizeBytes: Long,
            val lastModifiedMs: Long,
            val mimeType: String?,
        ) : Entry
    }

    override suspend fun takePersistablePermission(treeUri: String): Boolean = withContext(dispatchers.io) {
        try {
            resolver.takePersistableUriPermission(treeUri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun hasPermission(treeUri: String): Boolean = withContext(dispatchers.io) {
        val uri = treeUri.toUri()
        resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }

    override suspend fun stats(treeUri: String): LocalFolderStats {
        val files = listFilesRecursive(treeUri)
        return LocalFolderStats(files.size, files.sumOf { it.sizeBytes })
    }

    override suspend fun listFilesRecursive(treeUri: String): List<SourceFile> = withContext(dispatchers.io) {
        val tree = treeUri.toUri()
        val result = mutableListOf<SourceFile>()
        val stack = ArrayDeque<Entry>()
        stack.addLast(Entry.Dir(DocumentsContract.getTreeDocumentId(tree), name = "", relativePath = ""))
        while (stack.isNotEmpty()) {
            ensureActive()
            when (val entry = stack.removeLast()) {
                is Entry.File -> result += SourceFile(
                    DocumentsContract.buildDocumentUriUsingTree(tree, entry.documentId).toString(),
                    entry.relativePath,
                    entry.sizeBytes,
                    entry.lastModifiedMs,
                    entry.mimeType,
                )

                // Pushed in descending order so they pop in ascending (depth-first, sorted) order.
                is Entry.Dir -> children(tree, entry).sortedByDescending { it.name }.forEach(stack::addLast)
            }
        }
        result
    }

    private fun children(tree: Uri, dir: Entry.Dir): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir.documentId)
        val cursor = resolver.query(uri, PROJECTION, null, null, null) ?: throw FileNotFoundException(uri.toString())
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val name = c.getString(1)
                    val path = if (dir.relativePath.isEmpty()) name else "${dir.relativePath}/$name"
                    if (c.getString(2) == Document.MIME_TYPE_DIR) {
                        add(Entry.Dir(id, name, path))
                    } else {
                        add(Entry.File(id, name, path, c.longOrZero(3), c.longOrZero(4), c.getString(2)))
                    }
                }
            }
        }
    }

    @SuppressLint("Recycle") // Ownership passes to the caller, who closes it via use {}.
    override suspend fun openInput(documentUri: String): InputStream = withContext(dispatchers.io) {
        resolver.openInputStream(documentUri.toUri()) ?: throw FileNotFoundException(documentUri)
    }

    private fun Cursor.longOrZero(column: Int) = if (isNull(column)) 0L else getLong(column)

    private companion object {
        val PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}
