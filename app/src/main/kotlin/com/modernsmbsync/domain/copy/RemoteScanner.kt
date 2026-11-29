package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult

/** Case-insensitive set of existing file paths relative to the copy target (research.md R7). */
class RemoteIndex(paths: Iterable<String> = emptyList(), val partFilesRemoved: Int = 0) {
    private val keys = paths.mapTo(HashSet()) { it.lowercase() }

    fun contains(relativePath: String): Boolean = relativePath.lowercase() in keys

    fun add(relativePath: String) {
        keys += relativePath.lowercase()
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
        val files = ArrayList<String>(tree.size)
        var removed = 0
        for (entry in tree) {
            if (entry.isDirectory) continue
            val relative = if (entry.path.startsWith(
                    prefix,
                    ignoreCase = true,
                )
            ) {
                entry.path.substring(prefix.length)
            } else {
                entry.path
            }
            if (!relative.endsWith(PART_SUFFIX, ignoreCase = true)) {
                files += relative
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
        return SmbResult.Ok(RemoteIndex(files, removed))
    }

    companion object {
        const val PART_SUFFIX = ".smbsync.part"
    }
}
