package com.modernsmbsync.domain.copy

import com.modernsmbsync.core.Clock
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.OperationLogEntry
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.pattern.TargetPathResolver
import com.modernsmbsync.domain.retry.RetryPolicy
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeMediaDateReader
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.testAppDispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import kotlin.random.Random

/** A clock on the test scheduler's virtual time. */
class VirtualClock(private val scheduler: TestCoroutineScheduler) : Clock {
    override fun nowEpochMs(): Long = BASE + scheduler.currentTime

    companion object {
        const val BASE = 1_700_000_000_000L
    }
}

/** Wires a [CopyEngine] to fakes; the local tree is [TREE], the remote target is [TARGET]. */
class CopyEngineHarness(
    private val scope: TestScope,
    files: Map<String, String>,
    val password: String = "secret",
    private val credentialPassword: String = password,
) {
    val local = FakeLocalFileRepository().apply {
        addTree(TREE, files)
        grant(TREE)
    }
    val gateway = FakeSmbGateway(password)
    val logs = FakeLogRepository()
    val operations = FakeOperationRepository(logs)
    val network = FakeNetworkMonitor()
    val clock = VirtualClock(scope.testScheduler)
    val logger = OperationLogger(logs, clock, scope.backgroundScope)
    val settings = FakeSettingsRepository()
    val dates = FakeMediaDateReader()
    val runControl = RunControl()
    val engine = CopyEngine(
        local,
        gateway,
        operations,
        logger,
        network,
        RetryPolicy(random = Random(42)),
        clock,
        testAppDispatchers(StandardTestDispatcher(scope.testScheduler)),
        settings,
        TargetPathResolver(dates),
        runControl = runControl,
    )

    /** The run wipes it; [rerun] starts with a fresh one. */
    var credential = SmbCredential(credentialPassword.toCharArray())
        private set

    /** Every progress update with the virtual time it arrived at. */
    val progress = mutableListOf<Pair<Long, CopyProgress>>()

    fun request(id: String = OP) =
        CopyRequest(id, LocalFolder(TREE, "Photos"), SmbConnection("nas", "share", "", "user", TARGET), credential)

    suspend fun run(id: String = OP): CopyOperation =
        engine.run(request(id)) { progress += scope.testScheduler.currentTime to it }

    /** A further run with a fresh credential, as the service loads one per run. */
    suspend fun rerun(id: String): CopyOperation {
        credential = SmbCredential(credentialPassword.toCharArray())
        return run(id)
    }

    fun entries(action: LogAction): List<OperationLogEntry> = logs.all.filter { it.action == action }

    fun uploadsOf(path: String): Int = gateway.calls.count { it == "upload:${part(path)}" }

    fun assertNoPartialFiles() {
        assertEquals(emptyList<String>(), gateway.files().filter { it.endsWith(RemoteScanner.PART_SUFFIX) })
    }

    companion object {
        const val TREE = "content://tree/photos"
        const val TARGET = "backup"
        const val OP = "op-1"

        fun remote(path: String) = "$TARGET/$path"

        fun part(path: String) = remote(path) + RemoteScanner.PART_SUFFIX

        /** [count] files named `f1.jpg`… with [size] bytes each. */
        fun files(count: Int, size: Int = 10): Map<String, String> =
            (1..count).associate { "f$it.jpg" to "x".repeat(size) }
    }
}
