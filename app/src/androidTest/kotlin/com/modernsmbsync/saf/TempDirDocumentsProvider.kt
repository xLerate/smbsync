package com.modernsmbsync.saf

import android.content.ContentResolver
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

/**
 * File-backed DocumentsProvider living in the test APK (its own process). Document IDs are paths
 * relative to filesDir, rooted at [ROOT_ID]. Tests create trees via [createTree], which also grants
 * the app a persistable read permission, so no picker is needed.
 */
class TempDirDocumentsProvider : DocumentsProvider() {
    private val base: File get() = requireNotNull(context).filesDir

    override fun onCreate(): Boolean = true

    private fun fileOf(documentId: String): File {
        val file = File(base, documentId)
        if (!file.exists()) throw FileNotFoundException(documentId)
        return file
    }

    override fun queryRoots(projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: ROOT_PROJECTION).apply {
            File(base, ROOT_ID).mkdirs()
            newRow()
                .add(Root.COLUMN_ROOT_ID, ROOT_ID)
                .add(Root.COLUMN_DOCUMENT_ID, ROOT_ID)
                .add(Root.COLUMN_TITLE, ROOT_TITLE)
                .add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_LOCAL_ONLY)
                .add(Root.COLUMN_ICON, android.R.drawable.ic_menu_save)
        }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: DOCUMENT_PROJECTION).apply { addRow(documentId, fileOf(documentId)) }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor = MatrixCursor(projection ?: DOCUMENT_PROJECTION).apply {
        fileOf(parentDocumentId).listFiles().orEmpty().forEach { addRow("$parentDocumentId/${it.name}", it) }
    }

    private fun MatrixCursor.addRow(documentId: String, file: File) {
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, documentId)
            .add(Document.COLUMN_DISPLAY_NAME, if (documentId == ROOT_ID) ROOT_TITLE else file.name)
            .add(Document.COLUMN_MIME_TYPE, if (file.isDirectory) Document.MIME_TYPE_DIR else "text/plain")
            .add(Document.COLUMN_SIZE, if (file.isDirectory) null else file.length())
            .add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            .add(Document.COLUMN_FLAGS, 0)
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        documentId.startsWith("$parentDocumentId/")

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(fileOf(documentId), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_CREATE_TREE) return super.call(method, arg, extras)
        val args = requireNotNull(extras)
        val treeId = "$ROOT_ID/${args.getString(EXTRA_NAME) ?: UUID.randomUUID().toString()}"
        val treeDir = File(base, treeId).apply {
            deleteRecursively()
            mkdirs()
        }
        args.getStringArrayList(EXTRA_DIRS).orEmpty().forEach { File(treeDir, it).mkdirs() }
        val paths = args.getStringArrayList(EXTRA_PATHS).orEmpty()
        val contents = args.getStringArrayList(EXTRA_CONTENTS).orEmpty()
        paths.zip(contents).forEach { (path, content) ->
            File(treeDir, path).apply { parentFile?.mkdirs() }.writeText(content)
        }
        val treeUri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, treeId)
        args.getString(EXTRA_GRANT_TO)?.let { pkg ->
            requireNotNull(context).grantUriPermission(
                pkg,
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        return Bundle().apply { putString(EXTRA_URI, treeUri.toString()) }
    }

    companion object {
        const val AUTHORITY = "com.modernsmbsync.test.documents"
        const val ROOT_ID = "root"
        const val ROOT_TITLE = "SmbSync Test"
        private const val METHOD_CREATE_TREE = "createTree"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_PATHS = "paths"
        private const val EXTRA_CONTENTS = "contents"
        private const val EXTRA_DIRS = "dirs"
        private const val EXTRA_GRANT_TO = "grantTo"
        private const val EXTRA_URI = "uri"

        private val ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
        )
        private val DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
        )

        /**
         * Creates (or replaces) the tree [name] below the provider root. With [grantTo], that package
         * gets a persistable read grant, like a picker result. Returns the tree URI.
         */
        fun createTree(
            resolver: ContentResolver,
            files: Map<String, String>,
            emptyDirs: List<String> = emptyList(),
            name: String? = null,
            grantTo: String? = null,
        ): Uri {
            val extras = Bundle().apply {
                putString(EXTRA_NAME, name)
                putStringArrayList(EXTRA_PATHS, ArrayList(files.keys))
                putStringArrayList(EXTRA_CONTENTS, ArrayList(files.values))
                putStringArrayList(EXTRA_DIRS, ArrayList(emptyDirs))
                putString(EXTRA_GRANT_TO, grantTo)
            }
            val result = requireNotNull(
                resolver.call(Uri.parse("content://$AUTHORITY"), METHOD_CREATE_TREE, null, extras),
            )
            return Uri.parse(result.getString(EXTRA_URI))
        }
    }
}
