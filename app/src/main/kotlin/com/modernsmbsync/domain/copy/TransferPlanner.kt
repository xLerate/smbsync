package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.PlannedFile
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.model.TransferPlan
import com.modernsmbsync.domain.naming.CollisionResolver

/** Maps source paths to sanitized, collision-free remote paths per directory level (FR-036, FR-025). */
class TransferPlanner(private val logger: OperationLogger) {
    /** Keeps the order of [files], which LocalFileRepository delivers depth-first and sorted. */
    fun plan(operationId: String, files: List<SourceFile>, index: RemoteIndex): TransferPlan {
        val children = HashMap<String, MutableSet<String>>()
        for (file in files) {
            var dir = ""
            for (segment in file.relativePath.split('/')) {
                children.getOrPut(dir) { LinkedHashSet() } += segment
                dir = join(dir, segment)
            }
        }
        val resolved = HashMap<String, Map<String, String>>()
        fun finalName(dir: String, name: String): String {
            val finalName = resolved.getOrPut(dir) { CollisionResolver.resolve(children.getValue(dir)) }.getValue(name)
            if (finalName != name) {
                logger.log(operationId, LogSeverity.WARNING, LogAction.RENAMED, join(dir, name), "$name → $finalName")
            }
            return finalName
        }

        val finalDirs = HashMap<String, String>().apply { put("", "") }
        fun finalDir(dir: String): String = finalDirs.getOrPut(dir) {
            val parent = dir.substringBeforeLast('/', "")
            join(finalDir(parent), finalName(parent, dir.substringAfterLast('/')))
        }

        val planned = files.map { file ->
            val dir = file.relativePath.substringBeforeLast('/', "")
            val finalPath = join(finalDir(dir), finalName(dir, file.relativePath.substringAfterLast('/')))
            val renamed = finalPath != file.relativePath
            PlannedFile(
                source = file,
                remoteRelativePath = if (renamed) finalPath else file.relativePath,
                renamed = renamed,
                alreadyExists = index.contains(finalPath),
            )
        }
        return TransferPlan(planned, index.partFilesRemoved)
    }

    private fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"
}
