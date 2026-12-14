package com.modernsmbsync.smoke

import android.os.StrictMode
import android.os.strictmode.Violation
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.modernsmbsync.BuildConfig
import com.modernsmbsync.core.defaultAppDispatchers
import com.modernsmbsync.data.smb.RemoteEntry
import com.modernsmbsync.data.smb.RenameOutcome
import com.modernsmbsync.data.smb.ResourceSmbErrorMessages
import com.modernsmbsync.data.smb.SmbEndpointConfig
import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.data.smb.SmbjGateway
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.testing.SambaAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** Needs the Samba container from testing/samba/README.md; run with -PsmbTestPort=1445. */
@RunWith(AndroidJUnit4::class)
class SmbjSmokeTest {
    private val host = "10.0.2.2"
    private val connection = SmbConnection(host, "public", "", "smbtest", "")
    private val gateway = SmbjGateway(
        SmbEndpointConfig.fromBuildConfig(),
        SmbErrorMapper(ResourceSmbErrorMessages(InstrumentationRegistry.getInstrumentation().targetContext.resources)),
        defaultAppDispatchers(),
    )

    private fun credential() = SmbCredential("smbtest-pass".toCharArray())

    private fun <T> SmbResult<T>.ok(): T = (this as? SmbResult.Ok)?.value ?: throw AssertionError("$this")

    @Before
    fun requireServer() {
        val reachable = runCatching {
            Socket().use { it.connect(InetSocketAddress(host, BuildConfig.SMB_TEST_PORT), 2_000) }
        }.isSuccess
        SambaAvailability.requireOrSkip(reachable, required = BuildConfig.REQUIRE_SAMBA)
    }

    @Test
    fun connectListUploadRename() = runBlocking {
        assertTrue(gateway.testConnection(connection, credential()) is ConnectionTestResult.Success)

        gateway.open(connection, credential()).ok().use { session ->
            val root = "smoke-${UUID.randomUUID()}"
            session.ensureDirectories("$root/dir").ok()
            assertEquals(listOf(RemoteFolder("$root/dir", "dir")), session.listFolders(root).ok())

            assertEquals(5L, session.upload("hello".byteInputStream(), "$root/a.part") {}.ok())
            assertEquals(RenameOutcome.RENAMED, session.rename("$root/a.part", "$root/a.txt").ok())
            assertTrue(RemoteEntry("$root/a.txt", false, 5) in session.listTree(root).ok())
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 28)
    fun testConnectionDoesNoNetworkIoOnTheMainThread() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val violations = CopyOnWriteArrayList<Violation>()
        lateinit var previous: StrictMode.ThreadPolicy
        instrumentation.runOnMainSync {
            previous = StrictMode.getThreadPolicy()
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyListener(Runnable::run) { violations += it }
                    .build(),
            )
        }
        try {
            // ViewModels call the gateway from the main thread.
            val result = runBlocking(Dispatchers.Main) { gateway.testConnection(connection, credential()) }
            assertTrue("$result", result is ConnectionTestResult.Success)
            instrumentation.waitForIdleSync()
        } finally {
            instrumentation.runOnMainSync { StrictMode.setThreadPolicy(previous) }
        }
        assertEquals(emptyList<Violation>(), violations.toList())
    }
}
