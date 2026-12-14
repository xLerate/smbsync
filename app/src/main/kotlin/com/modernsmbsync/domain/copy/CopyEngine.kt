package com.modernsmbsync.domain.copy

import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.network.NetworkMonitor
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.RenameOutcome
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.PlannedFile
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.model.displayDialect
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.TargetPathResolver
import com.modernsmbsync.domain.retry.RetryPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Copies a local folder to the SMB target (contracts/service-interfaces.md › CopyEngine, behaviors 1–14). */
class CopyEngine(
    private val localFiles: LocalFileRepository,
    private val smb: SmbGateway,
    private val operations: OperationRepository,
    private val logger: OperationLogger,
    private val network: NetworkMonitor,
    private val retryPolicy: RetryPolicy,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
    /** Source of the folder pattern (FR-016); without it the copy mirrors the local folder as in 001. */
    private val settings: SettingsRepository? = null,
    private val targetResolver: TargetPathResolver? = null,
    /** Pause/stop requests from the user (US5); reset to RUN when a run starts. */
    private val runControl: RunControl = RunControl(),
) {
    /** Always wipes [CopyRequest.credential]; rethrows cancellation after finalizing as INTERRUPTED. */
    suspend fun run(request: CopyRequest, onProgress: (CopyProgress) -> Unit): CopyOperation =
        withContext(dispatchers.io) { Run(request, onProgress).execute() }

    private sealed interface Step {
        data object Done : Step

        data object TargetExists : Step

        data class Fail(val type: SmbErrorType?, val reason: String, val sizeMismatch: Boolean = false) : Step
    }

    private enum class Outcome { COPIED, SKIPPED, FAILED, DISK_FULL }

    /** Unwinds the run when the user stops it; ends as [OperationStatus.STOPPED_BY_USER]. */
    private class StopRequested : Exception()

    private inner class Run(private val request: CopyRequest, private val onProgress: (CopyProgress) -> Unit) {
        private val opId = request.operationId
        private var target = request.connection.remotePath.trim('/')
        private var index = RemoteIndex()
        private val ensuredFolders = HashSet<String>()
        private val scanner = RemoteScanner(logger)
        private val planner = TransferPlanner(logger)
        private val rate = RateWindow()

        private var operation = CopyOperation(
            id = opId,
            startedAtEpochMs = clock.nowEpochMs(),
            finishedAtEpochMs = null,
            status = OperationStatus.RUNNING,
            sourceDisplayPath = request.localFolder.displayPath,
            targetDisplayPath = request.connection.displayPath(),
            totalFiles = 0,
            totalBytes = 0,
            copiedFiles = 0,
            skippedFiles = 0,
            failedFiles = 0,
            bytesTransferred = 0,
        )
        private var session: SmbSession? = null
        private var currentPart: String? = null
        private var phase: CopyPhase? = null
        private var currentFile: String? = null
        private var processed = 0
        private var uploadTotalBytes = 0L
        private var inFlightBytes = 0L
        private var retryAttempt = 0
        private var lastEmitAt = 0L
        private var copyingStartedAt: Long? = null

        suspend fun execute(): CopyOperation = try {
            runControl.reset()
            operations.start(operation)
            log(
                LogSeverity.INFO,
                LogAction.OPERATION_STARTED,
                null,
                "Copy started: ${operation.sourceDisplayPath} → ${operation.targetDisplayPath}",
            )
            emit(CopyPhase.PREPARING)
            copy()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                deletePart()
                if (generateSequence<Throwable>(e) { it.cause }.any { it is CopyTimeLimitException }) {
                    log(
                        LogSeverity.CRITICAL,
                        LogAction.OPERATION_INTERRUPTED,
                        currentFile,
                        "Android time limit reached; copy stopped",
                    )
                } else {
                    log(LogSeverity.WARNING, LogAction.OPERATION_INTERRUPTED, currentFile, "Copy was interrupted")
                }
                finish(OperationStatus.INTERRUPTED)
            }
            throw e
        } catch (_: StopRequested) {
            withContext(NonCancellable) {
                deletePart()
                log(LogSeverity.WARNING, LogAction.STOPPED, currentFile, "Stopped by user")
                finish(OperationStatus.STOPPED_BY_USER)
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            withContext(NonCancellable) {
                deletePart()
                log(
                    LogSeverity.CRITICAL,
                    LogAction.OPERATION_FINISHED,
                    currentFile,
                    "Unexpected error (${e.javaClass.simpleName}); copy stopped",
                )
                finish(OperationStatus.COMPLETED_WITH_ERRORS)
            }
        } finally {
            runCatching { session?.close() }
            request.credential.wipe()
        }

        private suspend fun copy(): CopyOperation {
            val listed = try {
                localFiles.listFilesRecursive(request.localFolder.treeUri)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                log(LogSeverity.CRITICAL, LogAction.SOURCE_UNREADABLE, null, "Cannot read the local folder")
                return finish(OperationStatus.COMPLETED_WITH_ERRORS)
            }
            val filter = settings?.fileFilter?.first() ?: FileFilter.ALL
            val typed = listed.filter(filter::matchesType)
            setTotals(typed)

            val pattern = when (val parsed = PathPattern.parse(settings?.pathPattern?.first()?.trim().orEmpty())) {
                is PatternResult.Valid -> parsed.pattern

                is PatternResult.Invalid -> {
                    log(LogSeverity.CRITICAL, LogAction.FAILED, null, "The folder pattern is invalid; nothing copied")
                    typed.forEach {
                        log(LogSeverity.ERROR, LogAction.FAILED, it.relativePath, "Not copied: invalid folder pattern")
                    }
                    operation = operation.copy(filteredFiles = listed.size - typed.size)
                    count(Outcome.FAILED, typed.size)
                    return finish(OperationStatus.COMPLETED_WITH_ERRORS)
                }
            }
            if (!pattern.isEmpty && !pattern.hasVariables) {
                target = join(target, TargetPathResolver.targetFor(pattern, FileDate.Unknown).folder)
            }
            val bounds = filter.bounds(today())
            datesForFilterOnly = !pattern.hasVariables
            val dated = if (bounds != null || pattern.hasVariables) readDates(typed) else null
            val kept = if (dated == null) {
                typed.map { it to FileDate.Unknown }
            } else {
                dated.filter { (_, date) -> filter.matchesDate(date, bounds) }
            }
            val files = kept.map { it.first }
            val resolved = if (pattern.hasVariables) {
                kept.map { (file, date) -> file to TargetPathResolver.targetFor(pattern, date) }
            } else {
                null
            }
            operation = operation.copy(filteredFiles = listed.size - files.size)
            setTotals(files)
            if (filter.isRestrictive) {
                val summary = filter.summary()
                if (files.isEmpty() && operation.filteredFiles > 0) {
                    log(
                        LogSeverity.WARNING,
                        LogAction.FILTERED,
                        null,
                        "No files match the filter ($summary); nothing copied",
                    )
                    return finish(OperationStatus.COMPLETED)
                }
                log(
                    LogSeverity.INFO,
                    LogAction.FILTERED,
                    null,
                    "Filtered out ${operation.filteredFiles} files ($summary)",
                )
            }

            checkpoint()
            val connected = connect()
            if (connected is SmbResult.Err) {
                return failAll(
                    files,
                    LogAction.CONNECTION_FAILED,
                    "Cannot connect",
                    connected.type,
                )
            }
            val open = session!!
            log(
                LogSeverity.INFO,
                LogAction.CONNECTED,
                null,
                "Connected (${displayDialect(
                    open.dialect,
                )}, signing ${onOff(open.signed)}, encryption ${onOff(open.encrypted)})",
            )

            checkpoint()
            emit(CopyPhase.SCANNING_REMOTE)
            index = when (val scanned = scanner.scan(open, opId, target)) {
                is SmbResult.Ok -> scanned.value

                is SmbResult.Err -> return failAll(
                    files,
                    LogAction.CONNECTION_FAILED,
                    "Cannot read the target folder",
                    scanned.type,
                )
            }
            val plan = if (resolved != null) {
                planner.planWithPattern(opId, resolved, index).files
            } else {
                planner.plan(opId, files, index).files
            }
            uploadTotalBytes = plan.filterNot { it.alreadyExists }.sumOf { it.source.sizeBytes }

            emit(CopyPhase.COPYING)
            for ((i, file) in plan.withIndex()) {
                checkpoint()
                currentFile = file.remoteRelativePath
                retryAttempt = 0
                val outcome = if (file.alreadyExists) {
                    log(LogSeverity.INFO, LogAction.SKIPPED, file.remoteRelativePath, "Skipped: already exists")
                    Outcome.SKIPPED
                } else {
                    transfer(file)
                }
                if (outcome == Outcome.DISK_FULL) {
                    log(
                        LogSeverity.CRITICAL,
                        LogAction.DISK_FULL,
                        file.remoteRelativePath,
                        "Remote share is full; copy stopped",
                    )
                    plan.subList(i, plan.size).forEach {
                        log(
                            LogSeverity.ERROR,
                            LogAction.FAILED,
                            it.remoteRelativePath,
                            "Not copied: insufficient space",
                        )
                    }
                    count(Outcome.FAILED, plan.size - i)
                    return finish(OperationStatus.STOPPED_DISK_FULL)
                }
                count(outcome, 1)
                if (processed % COUNTER_INTERVAL == 0) operations.updateCounters(operation)
                emit(CopyPhase.COPYING)
            }
            return finish(
                if (operation.failedFiles ==
                    0
                ) {
                    OperationStatus.COMPLETED
                } else {
                    OperationStatus.COMPLETED_WITH_ERRORS
                },
            )
        }

        /** Reads every file's date once, in listing order, for the time filter and the pattern (research R14). */
        private suspend fun readDates(files: List<SourceFile>): List<Pair<SourceFile, FileDate>> {
            emit(CopyPhase.READING_DATES)
            val dated = files.map { file ->
                checkpoint()
                val date = targetResolver?.dateOf(file) ?: FileDate.Unknown
                processed++
                emit(CopyPhase.READING_DATES)
                file to date
            }
            processed = 0
            return dated
        }

        private suspend fun setTotals(files: List<SourceFile>) {
            operation = operation.copy(totalFiles = files.size, totalBytes = files.sumOf { it.sizeBytes })
            operations.updateCounters(operation)
        }

        private fun today(): LocalDate =
            Instant.ofEpochMilli(clock.nowEpochMs()).atZone(ZoneId.systemDefault()).toLocalDate()

        /** Creates a pattern folder once per run and logs each level that did not exist yet (FR-024). */
        private suspend fun ensureFolder(open: SmbSession, folder: String): Step.Fail? {
            if (folder.lowercase() in ensuredFolders) return null
            val segments = folder.split('/')
            val missing = segments.indices.map { segments.subList(0, it + 1).joinToString("/") }
                .filterNot { index.containsFolder(it) }
            open.ensureDirectories(join(target, folder)).failure()?.let { return it }
            missing.forEach { log(LogSeverity.INFO, LogAction.FOLDER_CREATED, it, "Folder created") }
            index.addFolder(folder)
            ensuredFolders += folder.lowercase()
            return null
        }

        private fun count(outcome: Outcome, n: Int) {
            processed += n
            operation = when (outcome) {
                Outcome.COPIED -> operation.copy(copiedFiles = operation.copiedFiles + n)
                Outcome.SKIPPED -> operation.copy(skippedFiles = operation.skippedFiles + n)
                Outcome.FAILED, Outcome.DISK_FULL -> operation.copy(failedFiles = operation.failedFiles + n)
            }
        }

        private suspend fun failAll(
            files: List<SourceFile>,
            action: LogAction,
            what: String,
            type: SmbErrorType,
        ): CopyOperation {
            log(LogSeverity.CRITICAL, action, null, "$what: ${reason(type)}")
            files.forEach { log(LogSeverity.ERROR, LogAction.FAILED, it.relativePath, "Not copied: ${reason(type)}") }
            count(Outcome.FAILED, files.size)
            return finish(OperationStatus.COMPLETED_WITH_ERRORS)
        }

        private suspend fun transfer(file: PlannedFile): Outcome {
            val path = file.remoteRelativePath
            var attempt = 1
            while (true) {
                checkpoint()
                retryAttempt = attempt - 1
                val step = attemptUnlessPaused(file)
                if (step == null) {
                    // Aborted by pause/stop: not a failed attempt; the next checkpoint pauses or stops.
                    deletePart()
                    continue
                }
                when {
                    step == Step.Done -> {
                        operation =
                            operation.copy(bytesTransferred = operation.bytesTransferred + file.source.sizeBytes)
                        log(LogSeverity.INFO, LogAction.COPIED, path, "Copied (${formatSize(file.source.sizeBytes)})")
                        return Outcome.COPIED
                    }

                    step == Step.TargetExists -> {
                        deletePart()
                        log(
                            LogSeverity.INFO,
                            LogAction.SKIPPED,
                            path,
                            "Skipped: already exists (created during the copy)",
                        )
                        return Outcome.SKIPPED
                    }
                }
                val fail = step as Step.Fail
                if (fail.type == SmbErrorType.DISK_FULL) {
                    deletePart()
                    return Outcome.DISK_FULL
                }
                if (fail.sizeMismatch) deletePart()
                if (!fail.sizeMismatch && !network.isOnline.first()) {
                    waitForNetwork()
                    continue
                }
                val retryable = fail.sizeMismatch || (fail.type != null && retryPolicy.isTransient(fail.type))
                if (!retryable || attempt >= retryPolicy.maxAttemptsPerFile) {
                    deletePart()
                    val suffix = if (retryable) " after $attempt attempts" else ""
                    log(LogSeverity.ERROR, LogAction.FAILED, path, "Not copied: ${fail.reason}$suffix")
                    return Outcome.FAILED
                }
                val next = "retrying (attempt ${attempt + 1}/${retryPolicy.maxAttemptsPerFile})"
                if (fail.sizeMismatch) {
                    log(LogSeverity.ERROR, LogAction.RETRYING, path, "${fail.reason}; $next")
                } else {
                    log(LogSeverity.WARNING, LogAction.RETRYING, path, "${fail.reason}; $next")
                }
                retryAttempt = attempt
                emit(CopyPhase.COPYING)
                withTimeoutOrNull(retryPolicy.delayForAttempt(attempt)) {
                    runControl.command.first { it != RunCommand.RUN }
                }
                if (!fail.sizeMismatch) connect()
                attempt++
            }
        }

        /** Runs one attempt; returns null when a pause or stop request aborted it (research R15). */
        private suspend fun attemptUnlessPaused(file: PlannedFile): Step? = coroutineScope {
            val attempt = async { attemptOnce(file) }
            val watcher = launch {
                runControl.command.first { it != RunCommand.RUN }
                attempt.cancel()
            }
            try {
                attempt.await()
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                null
            } finally {
                watcher.cancel()
            }
        }

        /** Honors a pause (waits, then resumes) or stop (throws [StopRequested]) request. */
        private suspend fun checkpoint() {
            when (runControl.command.value) {
                RunCommand.RUN -> return
                RunCommand.STOP -> throw StopRequested()
                RunCommand.PAUSE -> Unit
            }
            deletePart()
            val resumeIn = phase ?: CopyPhase.PREPARING
            emit(CopyPhase.PAUSED)
            log(LogSeverity.INFO, LogAction.PAUSED, currentFile, "Paused by user")
            logger.flush()
            if (runControl.command.first { it != RunCommand.PAUSE } == RunCommand.STOP) throw StopRequested()
            log(LogSeverity.INFO, LogAction.RESUMED, currentFile, "Resumed")
            // The server may have dropped an idle session while paused.
            if (session != null) connect()
            emit(resumeIn)
        }

        private suspend fun attemptOnce(file: PlannedFile): Step {
            val open = session ?: when (val reconnected = connect()) {
                is SmbResult.Ok -> reconnected.value
                is SmbResult.Err -> return Step.Fail(reconnected.type, reason(reconnected.type))
            }
            val finalPath = join(target, file.remoteRelativePath)
            val partPath = finalPath + RemoteScanner.PART_SUFFIX
            val folder = file.createsFolder
            if (folder != null) {
                ensureFolder(open, folder)?.let { return it }
            } else {
                val parent = finalPath.substringBeforeLast('/', "")
                if (parent.isNotEmpty()) open.ensureDirectories(parent).failure()?.let { return it }
            }

            currentPart = partPath
            inFlightBytes = 0
            val uploaded = try {
                localFiles.openInput(file.source.documentUri).use { input ->
                    open.upload(input, partPath) { bytes ->
                        inFlightBytes = bytes
                        emit(CopyPhase.COPYING)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                return Step.Fail(null, "cannot read the local file")
            } finally {
                inFlightBytes = 0
            }
            uploaded.failure()?.let { return it }

            val size = when (val checked = open.size(partPath)) {
                is SmbResult.Ok -> checked.value
                is SmbResult.Err -> return checked.failure()!!
            }
            if (size != file.source.sizeBytes) {
                return Step.Fail(
                    null,
                    "Size mismatch (expected ${file.source.sizeBytes} B, got $size B)",
                    sizeMismatch = true,
                )
            }
            keepLastModified(open, file, partPath)
            return when (val renamed = open.rename(partPath, finalPath)) {
                is SmbResult.Err -> renamed.failure()!!

                is SmbResult.Ok -> if (renamed.value == RenameOutcome.RENAMED) {
                    currentPart = null
                    Step.Done
                } else {
                    Step.TargetExists
                }
            }
        }

        /** FR-038: a server that rejects the time only costs a warning; the copy itself succeeded. */
        private suspend fun keepLastModified(open: SmbSession, file: PlannedFile, partPath: String) {
            val modified = file.source.lastModifiedMs
            if (modified <= 0) return
            open.setLastModified(partPath, modified).failure()?.let {
                log(
                    LogSeverity.WARNING,
                    LogAction.TIMESTAMP_NOT_SET,
                    file.remoteRelativePath,
                    "Modified time not kept (${it.reason})",
                )
            }
        }

        private suspend fun waitForNetwork() {
            emit(CopyPhase.WAITING_FOR_NETWORK)
            log(LogSeverity.ERROR, LogAction.WAITING_FOR_NETWORK, currentFile, "Network lost; waiting for it to return")
            var tick = 1
            while (true) {
                withTimeoutOrNull(retryPolicy.delayForAttempt(tick)) {
                    merge(
                        network.isOnline.filter { it },
                        runControl.command.filter { it != RunCommand.RUN },
                    ).first()
                }
                if (runControl.command.value != RunCommand.RUN) {
                    checkpoint()
                    continue
                }
                if (connect() is SmbResult.Ok) break
                tick++
            }
            log(LogSeverity.INFO, LogAction.NETWORK_RESTORED, currentFile, "Network restored; resuming")
            emit(CopyPhase.COPYING)
        }

        /** Opens a fresh session; the gateway wipes the credential it gets, so it gets a copy. */
        private suspend fun connect(): SmbResult<SmbSession> {
            session?.let { runCatching { it.close() } }
            session = null
            val result = smb.open(request.connection, SmbCredential(request.credential.password.copyOf()))
            if (result is SmbResult.Ok) session = result.value
            return result
        }

        private suspend fun deletePart() {
            val part = currentPart ?: return
            currentPart = null
            session?.delete(part)
        }

        private suspend fun finish(status: OperationStatus): CopyOperation {
            emit(CopyPhase.FINISHING)
            operation = operation.copy(status = status, finishedAtEpochMs = clock.nowEpochMs())
            if (status != OperationStatus.INTERRUPTED) {
                log(
                    LogSeverity.INFO,
                    LogAction.OPERATION_FINISHED,
                    null,
                    "Finished: copied ${operation.copiedFiles}, skipped ${operation.skippedFiles}, " +
                        "failed ${operation.failedFiles}",
                )
            }
            operations.finish(operation)
            logger.flush()
            currentFile = null
            emit(CopyPhase.DONE)
            return operation
        }

        /** Emits on every phase change, otherwise at most every [PROGRESS_INTERVAL_MS]. */
        private var datesForFilterOnly = false

        private fun emit(newPhase: CopyPhase) {
            val now = clock.nowEpochMs()
            val changed = newPhase != phase
            phase = newPhase
            if (newPhase == CopyPhase.COPYING && copyingStartedAt == null) copyingStartedAt = now
            val transferred = operation.bytesTransferred + inFlightBytes
            rate.record(now, transferred)
            if (!changed && now - lastEmitAt < PROGRESS_INTERVAL_MS) return
            lastEmitAt = now
            val bytesPerSecond = rate.bytesPerSecond()
            val started = copyingStartedAt
            val eta = if (newPhase != CopyPhase.COPYING || started == null || now - started < ETA_WARMUP_MS ||
                bytesPerSecond == 0L
            ) {
                null
            } else {
                val remaining = (uploadTotalBytes - transferred).coerceAtLeast(0)
                (remaining + bytesPerSecond - 1) / bytesPerSecond
            }
            onProgress(
                CopyProgress(
                    operationId = opId,
                    phase = newPhase,
                    currentFile = currentFile,
                    processedFiles = processed,
                    totalFiles = operation.totalFiles,
                    bytesTransferred = transferred,
                    totalBytes = uploadTotalBytes,
                    bytesPerSecond = bytesPerSecond,
                    etaSeconds = eta,
                    retryAttempt = retryAttempt,
                    datesForFilterOnly = newPhase == CopyPhase.READING_DATES && datesForFilterOnly,
                ),
            )
        }

        private fun log(severity: LogSeverity, action: LogAction, path: String?, message: String) =
            logger.log(opId, severity, action, path, message)
    }

    private fun SmbResult<*>.failure(): Step.Fail? = (this as? SmbResult.Err)?.let {
        Step.Fail(it.type, reason(it.type))
    }

    /** Average transfer rate over the last [WINDOW_MS]. */
    private class RateWindow {
        private val times = ArrayDeque<Long>()
        private val bytes = ArrayDeque<Long>()

        fun record(now: Long, transferred: Long) {
            if (times.isNotEmpty() && now - times.last() < SAMPLE_INTERVAL_MS) return
            times.addLast(now)
            bytes.addLast(transferred)
            while (now - times.first() > WINDOW_MS) {
                times.removeFirst()
                bytes.removeFirst()
            }
        }

        fun bytesPerSecond(): Long {
            if (times.size < 2) return 0
            val elapsed = times.last() - times.first()
            return if (elapsed <= 0) 0 else (bytes.last() - bytes.first()) * MS_PER_SECOND / elapsed
        }
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 250L
        const val ETA_WARMUP_MS = 3_000L
        const val COUNTER_INTERVAL = 50
        const val WINDOW_MS = 5_000L
        const val SAMPLE_INTERVAL_MS = 100L
        const val MS_PER_SECOND = 1_000L

        fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"

        fun onOff(enabled: Boolean) = if (enabled) "on" else "off"

        fun reason(type: SmbErrorType) = when (type) {
            SmbErrorType.NETWORK_UNREACHABLE -> "server not reachable"
            SmbErrorType.AUTHENTICATION_FAILED -> "authentication error"
            SmbErrorType.SHARE_NOT_FOUND -> "share not found"
            SmbErrorType.TIMEOUT -> "timeout"
            SmbErrorType.ACCESS_DENIED -> "access denied"
            SmbErrorType.DISK_FULL -> "insufficient space"
            SmbErrorType.PATH_NOT_FOUND -> "remote path not found"
            SmbErrorType.UNKNOWN -> "unexpected error"
        }

        fun formatSize(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024))
            else -> String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
        }
    }
}
