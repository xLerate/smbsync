package com.modernsmbsync.integration.samba

import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.core.SystemClock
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
import com.modernsmbsync.domain.retry.RetryPolicy
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeOperationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/** The copy flow against the Samba container (T077); local files come from the in-memory SAF fake. */
class CopyEngineSambaTest {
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
    private val root = "t-${UUID.randomUUID()}"
    private val tree = "content://tree/samba"

    @After
    fun tearDown() = scope.cancel()

    private fun connection(share: String) = SmbConnection(SambaContainer.host, share, "", SambaContainer.USER, root)

    private fun copy(share: String): CopyOperation = runBlocking {
        val engine = CopyEngine(
            local,
            gateway,
            operations,
            OperationLogger(logs, SystemClock, scope),
            FakeNetworkMonitor(),
            RetryPolicy(),
            SystemClock,
            dispatchers,
        )
        val request = CopyRequest(
            "op-${UUID.randomUUID()}",
            LocalFolder(tree, "Samba"),
            connection(share),
            SmbCredential(SambaContainer.PASSWORD.toCharArray()),
        )
        engine.run(request) {}
    }

    private fun remoteFiles(share: String): List<String> = runBlocking {
        val session = (
            gateway.open(
                connection(share),
                SmbCredential(SambaContainer.PASSWORD.toCharArray()),
            ) as SmbResult.Ok
            ).value
        session.use { (it.listTree(root) as SmbResult.Ok).value.filterNot { e -> e.isDirectory }.map { e -> e.path } }
    }

    private fun addFiles(count: Int) {
        local.addTree(tree, (1..count).associate { "d${it % 5}/sub${it % 3}/file$it.txt" to "content $it ".repeat(it) })
        local.grant(tree)
    }

    @Test
    fun copiesNestedFilesAndSkipsThemOnTheSecondRun() {
        addFiles(50)
        runBlocking {
            val session = (
                gateway.open(
                    connection("public"),
                    SmbCredential(SambaContainer.PASSWORD.toCharArray()),
                ) as SmbResult.Ok
                ).value
            session.use {
                it.ensureDirectories("$root/d1")
                it.upload("left over".byteInputStream(), "$root/d1/old.txt.smbsync.part") {}
            }
        }

        val first = copy("public")
        assertEquals(OperationStatus.COMPLETED, first.status)
        assertEquals(50, first.copiedFiles)
        assertEquals(1, logs.all.count { it.action == LogAction.PART_FILE_REMOVED })
        val files = remoteFiles("public")
        assertEquals(50, files.size)
        assertFalse(files.any { it.endsWith(".smbsync.part") })
        assertTrue(files.contains("$root/d1/sub1/file1.txt"))

        val second = copy("public")
        assertEquals(OperationStatus.COMPLETED, second.status)
        assertEquals(50, second.skippedFiles)
        assertEquals(0, second.copiedFiles)
    }

    @Test
    fun copiesToTheEncryptedShare() {
        addFiles(5)

        val result = copy("encrypted")

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(5, result.copiedFiles)
        assertEquals(5, remoteFiles("encrypted").size)
    }
}
