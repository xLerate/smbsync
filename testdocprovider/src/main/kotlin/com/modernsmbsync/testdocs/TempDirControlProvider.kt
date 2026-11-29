package com.modernsmbsync.testdocs

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.AUTHORITY
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.EXTRA_CONTENTS
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.EXTRA_DIRS
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.EXTRA_GRANT_TO
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.EXTRA_NAME
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.EXTRA_PATHS
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.EXTRA_URI
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.METHOD_CREATE_TREE
import com.modernsmbsync.testdocs.TempDirDocumentsProvider.Companion.ROOT_ID
import java.io.File
import java.util.UUID

/** Builds trees for [TempDirDocumentsProvider] (same uid) and grants them like a picker result would. */
class TempDirControlProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_CREATE_TREE) return null
        val args = requireNotNull(extras)
        val context = requireNotNull(context)
        val treeId = "$ROOT_ID/${args.getString(EXTRA_NAME) ?: UUID.randomUUID().toString()}"
        val treeDir = File(context.filesDir, treeId).apply {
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
            context.grantUriPermission(
                pkg,
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        return Bundle().apply { putString(EXTRA_URI, treeUri.toString()) }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        args: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
}
