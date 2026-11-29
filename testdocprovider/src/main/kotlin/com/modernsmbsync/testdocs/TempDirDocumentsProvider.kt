package com.modernsmbsync.testdocs

import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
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
 * File-backed DocumentsProvider for device tests. Document IDs are paths relative to filesDir,
 * rooted at [ROOT_ID]. Trees are created through [TempDirControlProvider].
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

    companion object {
        const val AUTHORITY = "com.modernsmbsync.testdocs.documents"
        const val ROOT_ID = "root"
        const val ROOT_TITLE = "SmbSync Test"
        internal const val METHOD_CREATE_TREE = "createTree"
        internal const val EXTRA_NAME = "name"
        internal const val EXTRA_PATHS = "paths"
        internal const val EXTRA_CONTENTS = "contents"
        internal const val EXTRA_DIRS = "dirs"
        internal const val EXTRA_GRANT_TO = "grantTo"
        internal const val EXTRA_URI = "uri"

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
    }
}
