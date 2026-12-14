package com.modernsmbsync.data.smb

import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import java.io.Closeable
import java.io.InputStream

/** Paths are relative to the share root and `/`-separated; `""` is the share root. */
interface SmbGateway {
    suspend fun testConnection(connection: SmbConnection, credential: SmbCredential): ConnectionTestResult

    suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession>

    /**
     * Visible disk shares of [host] (no `$` shares, remarks ≤ 120 chars), sorted case-insensitively.
     * Consumes [credential]; bounded to 10 s (TIMEOUT).
     */
    suspend fun listShares(
        host: String,
        domain: String,
        username: String,
        credential: SmbCredential,
    ): SmbResult<List<ShareInfo>>
}

interface SmbSession : Closeable {
    val dialect: String
    val signed: Boolean
    val encrypted: Boolean

    suspend fun listFolders(path: String): SmbResult<List<RemoteFolder>>

    /** Recursive files and directories below [rootPath], excluding [rootPath] itself. */
    suspend fun listTree(rootPath: String): SmbResult<List<RemoteEntry>>

    suspend fun ensureDirectories(path: String): SmbResult<Unit>

    suspend fun upload(input: InputStream, remotePath: String, onBytes: (Long) -> Unit): SmbResult<Long>

    suspend fun size(remotePath: String): SmbResult<Long>

    /** Sets the last-write time of an existing file; other times stay unchanged. */
    suspend fun setLastModified(remotePath: String, epochMs: Long): SmbResult<Unit>

    /** Never overwrites an existing target. */
    suspend fun rename(fromPath: String, toPath: String): SmbResult<RenameOutcome>

    suspend fun delete(remotePath: String): SmbResult<Unit>
}

data class RemoteEntry(val path: String, val isDirectory: Boolean, val sizeBytes: Long)

enum class RenameOutcome { RENAMED, TARGET_EXISTS }
