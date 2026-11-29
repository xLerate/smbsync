package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.SmbResult

/** Case-insensitive set of existing file paths relative to the copy target (research.md R7). */
class RemoteIndex(paths: Iterable<String> = emptyList(), val partFilesRemoved: Int = 0) {
    fun contains(relativePath: String): Boolean = TODO()

    fun add(relativePath: String): Unit = TODO()
}

/** Removes leftover `.smbsync.part` files below the target and indexes the remaining files (FR-035). */
class RemoteScanner(private val logger: OperationLogger) {
    suspend fun scan(session: SmbSession, operationId: String, targetPath: String): SmbResult<RemoteIndex> = TODO()

    companion object {
        const val PART_SUFFIX = ".smbsync.part"
    }
}
