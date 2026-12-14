package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult

/**
 * Case-insensitive index of existing file paths (with sizes; -1 when unknown) and folders relative to the copy
 * target (research.md R7, R9).
 */
class RemoteIndex(
    sizes: Map<String, Long> = emptyMap(),
    val partFilesRemoved: Int = 0,
    folders: Iterable<String> = emptyList(),
) {
    constructor(paths: Iterable<String>, partFilesRemoved: Int = 0) :
        this(paths.associateWith { UNKNOWN_SIZE }, partFilesRemoved)

    private val files = HashMap<String, Long>(sizes.size * 2).apply {
        sizes.forEach { (path, size) -> put(path.lowercase(), size) }
    }
    private val folderKeys = HashSet<String>()

    init {
        folders.forEach(::addFolder)
    }

    fun contains(relativePath: String): Boolean = relativePath.lowercase() in files

    /** The size of the file at [relativePath], -1 if unknown, or null when there is no such file. */
    fun sizeOf(relativePath: String): Long? = files[relativePath.lowercase()]

    fun add(relativePath: String, sizeBytes: Long = UNKNOWN_SIZE) {
        files[relativePath.lowercase()] = sizeBytes
    }

    fun containsFolder(relativePath: String): Boolean = relativePath.lowercase() in folderKeys

    /** Adds [relativePath] and all its ancestors. */
    fun addFolder(relativePath: String) {
        var path = relativePath.trim('/').lowercase()
        while (path.isNotEmpty() && folderKeys.add(path)) path = path.substringBeforeLast('/', "")
    }

    companion object {
        const val UNKNOWN_SIZE = -1L
    }
}

/** Removes leftover `.smbsync.part` files below the target and indexes the remaining files (FR-035). */
class RemoteScanner(private val logger: OperationLogger) {
    suspend fun scan(session: SmbSession, operationId: String, targetPath: String): SmbResult<RemoteIndex> {
        val tree = when (val listed = session.listTree(targetPath)) {
            is SmbResult.Ok -> listed.value

            is SmbResult.Err -> return if (listed.type ==
                SmbErrorType.PATH_NOT_FOUND
            ) {
                SmbResult.Ok(RemoteIndex())
            } else {
                listed
            }
        }
        val prefix = targetPath.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val files = HashMap<String, Long>(tree.size * 2)
        val folders = ArrayList<String>()
        var removed = 0
        for (entry in tree) {
            val relative = if (entry.path.startsWith(
                    prefix,
                    ignoreCase = true,
                )
            ) {
                entry.path.substring(prefix.length)
            } else {
                entry.path
            }
            if (entry.isDirectory) {
                folders += relative
            } else if (!relative.endsWith(PART_SUFFIX, ignoreCase = true)) {
                files[relative] = entry.sizeBytes
            } else if (session.delete(entry.path) is SmbResult.Ok) {
                removed++
                logger.log(
                    operationId,
                    LogSeverity.INFO,
                    LogAction.PART_FILE_REMOVED,
                    relative,
                    "Removed leftover partial file",
                )
            }
        }
        return SmbResult.Ok(RemoteIndex(files, removed, folders))
    }

    companion object {
        const val PART_SUFFIX = ".smbsync.part"
    }
}
