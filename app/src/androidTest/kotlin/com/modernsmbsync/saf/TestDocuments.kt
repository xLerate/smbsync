package com.modernsmbsync.saf

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle

/** Client for the `:testdocprovider` APK (installed via androidTestUtil). */
object TestDocuments {
    const val AUTHORITY = "com.modernsmbsync.testdocs.documents"
    const val ROOT_ID = "root"
    const val ROOT_TITLE = "SmbSync Test"
    private const val CONTROL_URI = "content://com.modernsmbsync.testdocs.control"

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
            putString("name", name)
            putStringArrayList("paths", ArrayList(files.keys))
            putStringArrayList("contents", ArrayList(files.values))
            putStringArrayList("dirs", ArrayList(emptyDirs))
            putString("grantTo", grantTo)
        }
        val result = requireNotNull(resolver.call(Uri.parse(CONTROL_URI), "createTree", null, extras)) {
            "Is the :testdocprovider APK installed?"
        }
        return Uri.parse(result.getString("uri"))
    }
}
