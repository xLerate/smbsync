package com.modernsmbsync.integration.samba

import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.core.SystemClock
import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.smb.SmbEndpointConfig
import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.data.smb.SmbErrorMessages
import com.modernsmbsync.data.smb.SmbjGateway
import com.modernsmbsync.domain.copy.CopyEngine
import com.modernsmbsync.domain.copy.CopyRequest
import com.modernsmbsync.domain.copy.OperationLogger
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.pattern.TargetPathResolver
import com.modernsmbsync.domain.retry.RetryPolicy
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeMediaDateReader
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/** Copying with a folder pattern against the Samba container (quickstart P2–P4). */
class PatternCopySambaTest {
    private val dispatchers = AppDispatchers(Dispatchers.Default, Dispatchers.IO, Dispatchers.Default)
    private val gateway = SmbjGateway(
        endpoint = SmbEndpointConfig(SambaContainer.port),
        errorMapper = SmbErrorMapper(SmbErrorMessages { it.name }),
        dispatchers = dispatchers,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val logs = FakeLogRepository()
    private val operations = FakeOperationRepository(logs)
    private val local = FakeLocalFileRepository()
    private val settings = FakeSettingsRepository()
    private val dates = FakeMediaDateReader()
    private val root = "p-${UUID.randomUUID()}"
    private val tree = "content://tree/pattern"
    private val connection = SmbConnection(SambaContainer.host, "public", "", SambaContainer.USER, root)

    @After
    fun tearDown() = scope.cancel()

    private fun copy(): CopyOperation = runBlocking {
        val engine = CopyEngine(
            local,
            gateway,
            operations,
            OperationLogger(logs, SystemClock, scope),
            FakeNetworkMonitor(),
            RetryPolicy(),
            SystemClock,
            dispatchers,
            settings,
            TargetPathResolver(dates),
        )
        val request = CopyRequest(
            "op-${UUID.randomUUID()}",
            LocalFolder(tree, "Pattern"),
            connection,
            SmbCredential(SambaContainer.PASSWORD.toCharArray()),
        )
        engine.run(request) {}
    }

    private fun remoteFiles(): Map<String, Long> = runBlocking {
        val opened = gateway.open(connection, SmbCredential(SambaContainer.PASSWORD.toCharArray()))
        (opened as SmbResult.Ok).value.use { session ->
            (session.listTree(root) as SmbResult.Ok).value
                .filterNot { it.isDirectory }
                .associate { it.path.removePrefix("$root/") to it.sizeBytes }
        }
    }

    @Test
    fun sortsIntoDateFoldersRenamesClashesAndSkipsOnRerun() {
        local.addTree(
            tree,
            mapOf(
                "IMG_X.jpg" to "april photo",
                "sub/IMG_X.jpg" to "march",
                "sub/deeper/IMG_X.jpg" to "another march photo",
                "nodate.pdf" to "pdf",
            ),
        )
        local.grant(tree)
        dates.dates = mapOf(
            "IMG_X.jpg" to FileDate.Known(LocalDate.of(2025, 4, 1), DateSource.EXIF),
            "sub/IMG_X.jpg" to FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF),
            "sub/deeper/IMG_X.jpg" to FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF),
        )
        runBlocking { settings.savePathPattern("Photos/{year}/{month}") }

        val first = copy()

        assertEquals(OperationStatus.COMPLETED, first.status)
        assertEquals(4, first.copiedFiles)
        assertEquals(
            mapOf(
                "Photos/2025/04/IMG_X.jpg" to 11L,
                "Photos/2025/03/IMG_X.jpg" to 5L,
                "Photos/2025/03/IMG_X_1.jpg" to 19L,
                "Photos/Unknown date/nodate.pdf" to 3L,
            ),
            remoteFiles(),
        )
        assertEquals(1, logs.all.count { it.action == LogAction.RENAMED })
        assertEquals(1, logs.all.count { it.action == LogAction.DATE_FALLBACK })
        assertTrue(logs.all.count { it.action == LogAction.FOLDER_CREATED } >= 3)
        val logsAfterFirst = logs.all.size

        val second = copy()

        assertEquals(OperationStatus.COMPLETED, second.status)
        assertEquals(4, second.skippedFiles)
        assertEquals(0, second.copiedFiles)
        assertEquals(4, remoteFiles().size)
        val secondRun = logs.all.drop(logsAfterFirst)
        assertTrue(secondRun.none { it.action == LogAction.RENAMED || it.action == LogAction.FOLDER_CREATED })
    }
}
