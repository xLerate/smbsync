package com.modernsmbsync.fakes

import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.domain.model.LocalFolderStats
import com.modernsmbsync.domain.model.SourceFile
import java.io.FileNotFoundException
import java.io.InputStream

/** In-memory SAF stand-in. Trees must be [addTree]d; access needs a taken or [grant]ed permission. */
class FakeLocalFileRepository : LocalFileRepository {
    private class Node(
        val files: MutableMap<String, ByteArray> = sortedMapOf(),
        val dirs: MutableMap<String, Node> = sortedMapOf(),
    )

    private val trees = mutableMapOf<String, Node>()
    private val documents = mutableMapOf<String, ByteArray>()
    private val permitted = mutableSetOf<String>()

    /** Last-modified times by relative path, reported on [SourceFile]; missing paths report 0. */
    var lastModified: Map<String, Long> = emptyMap()

    /** MIME types by relative path, reported on [SourceFile]; missing paths report null. */
    var mimeTypes: Map<String, String> = emptyMap()

    /** When true, [takePersistablePermission] fails as if the user denied access. */
    var denyPermission = false

    @Synchronized
    fun addTree(treeUri: String, files: Map<String, String>, emptyDirs: List<String> = emptyList()) {
        val root = Node()
        emptyDirs.forEach { dirOf(root, it.split('/')) }
        files.forEach { (path, content) ->
            val segments = path.split('/')
            dirOf(root, segments.dropLast(1)).files[segments.last()] = content.encodeToByteArray()
        }
        trees[treeUri] = root
    }

    @Synchronized
    fun grant(treeUri: String) {
        permitted += treeUri
    }

    @Synchronized
    fun revoke(treeUri: String) {
        permitted -= treeUri
    }

    private fun dirOf(root: Node, segments: List<String>): Node =
        segments.fold(root) { node, name -> node.dirs.getOrPut(name) { Node() } }

    override suspend fun takePersistablePermission(treeUri: String): Boolean = synchronized(this) {
        if (denyPermission || treeUri !in trees) return false
        permitted += treeUri
        true
    }

    override suspend fun hasPermission(treeUri: String): Boolean = synchronized(this) { treeUri in permitted }

    override suspend fun stats(treeUri: String): LocalFolderStats {
        val files = listFilesRecursive(treeUri)
        return LocalFolderStats(files.size, files.sumOf { it.sizeBytes })
    }

    override suspend fun listFilesRecursive(treeUri: String): List<SourceFile> = synchronized(this) {
        if (treeUri !in permitted) throw SecurityException("No permission for $treeUri")
        val result = mutableListOf<SourceFile>()
        fun walk(node: Node, prefix: String) {
            (node.files.keys + node.dirs.keys).sorted().forEach { name ->
                val path = prefix + name
                node.files[name]?.let { content ->
                    val uri = "$treeUri/document/$path"
                    documents[uri] = content
                    result += SourceFile(uri, path, content.size.toLong(), lastModified[path] ?: 0, mimeTypes[path])
                }
                node.dirs[name]?.let { walk(it, "$path/") }
            }
        }
        walk(trees.getValue(treeUri), "")
        result
    }

    override suspend fun openInput(documentUri: String): InputStream = synchronized(this) {
        documents[documentUri]?.inputStream() ?: throw FileNotFoundException(documentUri)
    }
}
