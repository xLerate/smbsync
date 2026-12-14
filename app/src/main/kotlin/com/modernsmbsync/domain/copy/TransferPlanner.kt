package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.PlannedFile
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.model.TransferPlan
import com.modernsmbsync.domain.naming.CollisionResolver
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.ResolvedTarget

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

    /**
     * Flattens each file into its resolved pattern folder (research.md R9, FR-022, FR-024). Files are processed in
     * sorted path order. A name taken on the server or earlier in this run by a file of the same size counts as
     * already copied; otherwise the first free name of `name`, `name_1`, `name_2`, … is used.
     */
    fun planWithPattern(
        operationId: String,
        files: List<Pair<SourceFile, ResolvedTarget>>,
        index: RemoteIndex,
    ): TransferPlan {
        val claimed = HashMap<String, Long>()
        val loggedFolders = HashSet<Pair<String, String>>()
        val planned = files.sortedBy { it.first.relativePath }.map { (file, target) ->
            for (change in target.sanitizedSegments) {
                if (loggedFolders.add(change)) {
                    logger.log(
                        operationId,
                        LogSeverity.WARNING,
                        LogAction.RENAMED,
                        target.folder,
                        "${change.first} → ${change.second}",
                    )
                }
            }
            logDateFallback(operationId, file, target.date)

            val name = file.relativePath.substringAfterLast('/')
            val safe = CollisionResolver.safeName(name)
            var finalName = safe
            var exists = false
            for (n in 0..Int.MAX_VALUE) {
                val candidate = if (n == 0) safe else CollisionResolver.withSuffix(safe, n)
                val key = join(target.folder, candidate).lowercase()
                val size = claimed[key] ?: index.sizeOf(key)
                if (size == file.sizeBytes) {
                    finalName = candidate
                    exists = true
                    break
                }
                if (size == null) {
                    finalName = candidate
                    claimed[key] = file.sizeBytes
                    break
                }
            }
            if (finalName != name && (!exists || finalName == safe)) {
                val reason = if (finalName != safe) " (a different file with this name already exists)" else ""
                logger.log(
                    operationId,
                    LogSeverity.WARNING,
                    LogAction.RENAMED,
                    file.relativePath,
                    "$name → $finalName$reason",
                )
            }
            PlannedFile(
                source = file,
                remoteRelativePath = join(target.folder, finalName),
                renamed = finalName != name,
                alreadyExists = exists,
                createsFolder = target.folder,
            )
        }
        return TransferPlan(planned, index.partFilesRemoved)
    }

    private fun logDateFallback(operationId: String, file: SourceFile, date: FileDate) {
        val message = when {
            date is FileDate.Unknown -> "No date found; sorted into \"${PathPattern.UNKNOWN_DATE}\""

            date is FileDate.Known && date.source == DateSource.LAST_MODIFIED && MediaKind.of(
                file,
            ) != MediaKind.OTHER ->
                "No recording date; used the last-modified date ${date.date}"

            else -> return
        }
        logger.log(operationId, LogSeverity.WARNING, LogAction.DATE_FALLBACK, file.relativePath, message)
    }

    private fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"
}
