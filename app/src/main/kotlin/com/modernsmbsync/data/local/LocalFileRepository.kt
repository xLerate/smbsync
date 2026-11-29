package com.modernsmbsync.data.local

import com.modernsmbsync.domain.model.LocalFolderStats
import com.modernsmbsync.domain.model.SourceFile
import java.io.InputStream

/** Read-only access to a SAF tree selected by the user (contracts/repository-interfaces.md). */
interface LocalFileRepository {
    suspend fun takePersistablePermission(treeUri: String): Boolean

    suspend fun hasPermission(treeUri: String): Boolean

    /** Recursive; always consistent with [listFilesRecursive] (FR-003 == FR-014). */
    suspend fun stats(treeUri: String): LocalFolderStats

    /** Depth-first; each directory's children sorted by name with [String.compareTo]. */
    suspend fun listFilesRecursive(treeUri: String): List<SourceFile>

    /** The caller closes the stream via `use {}`. */
    suspend fun openInput(documentUri: String): InputStream
}
