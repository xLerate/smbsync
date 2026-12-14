package com.modernsmbsync.integration.samba

import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.data.smb.RenameOutcome
import com.modernsmbsync.data.smb.SmbEndpointConfig
import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.data.smb.SmbErrorMessages
import com.modernsmbsync.data.smb.SmbGatewayContract
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.data.smb.SmbjGateway
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.CountDownLatch

class SmbjGatewaySambaTest : SmbGatewayContract() {
    private fun gateway(port: Int = SambaContainer.port) = SmbjGateway(
        endpoint = SmbEndpointConfig(port),
        errorMapper = SmbErrorMapper(SmbErrorMessages { it.name }),
        dispatchers = AppDispatchers(Dispatchers.Default, Dispatchers.IO, Dispatchers.Default),
    )

    private fun connection(share: String = "public", host: String = SambaContainer.host) =
        SmbConnection(host, share, "", SambaContainer.USER, "")

    private fun credential(password: String = SambaContainer.PASSWORD) = SmbCredential(password.toCharArray())

    override val root = "t-${UUID.randomUUID()}"

    override val expectedShares = listOf("encrypted", "public", "readonly")

    override suspend fun listShares(password: String?) = gateway().listShares(
        SambaContainer.host,
        "",
        SambaContainer.USER,
        credential(password ?: SambaContainer.PASSWORD),
    )

    override suspend fun openSession(): SmbSession {
        val session = (gateway().open(connection(), credential()) as SmbResult.Ok).value
        session.ensureDirectories(root).ok()
        return session
    }

    override fun lastModifiedOf(path: String): Long = SMBClient().use { client ->
        val session = client.connect(SambaContainer.host, SambaContainer.port)
            .authenticate(AuthenticationContext(SambaContainer.USER, SambaContainer.PASSWORD.toCharArray(), ""))
        (session.connectShare("public") as DiskShare).use {
            it.getFileInformation(path.replace('/', '\\')).basicInformation.lastWriteTime.toEpochMillis()
        }
    }

    private fun assertFailsWithin10s(expected: Set<SmbErrorType>, block: suspend () -> ConnectionTestResult) =
        runBlocking {
            val start = System.nanoTime()
            val result = block()
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            assertTrue("took $elapsedMs ms", elapsedMs <= 10_500)
            assertTrue("$result", result is ConnectionTestResult.Failure && result.reason in expected)
        }

    @Test
    fun wrongPasswordIsAuthenticationFailed() = assertFailsWithin10s(setOf(SmbErrorType.AUTHENTICATION_FAILED)) {
        gateway().testConnection(connection(), credential("wrong"))
    }

    @Test
    fun missingShareIsShareNotFound() = assertFailsWithin10s(setOf(SmbErrorType.SHARE_NOT_FOUND)) {
        gateway().testConnection(connection(share = "nope"), credential())
    }

    @Test
    fun blackHoledHostFailsWithin10s() =
        assertFailsWithin10s(setOf(SmbErrorType.NETWORK_UNREACHABLE, SmbErrorType.TIMEOUT)) {
            gateway().testConnection(connection(host = "10.255.255.1"), credential())
        }

    @Test
    fun stoppedServerIsNetworkUnreachable() = assertFailsWithin10s(setOf(SmbErrorType.NETWORK_UNREACHABLE)) {
        val closedPort = ServerSocket(0).use { it.localPort }
        gateway(closedPort).testConnection(connection(host = "127.0.0.1"), credential())
    }

    @Test
    fun encryptedShareNegotiatesSmb311WithEncryption() = runBlocking {
        val result = gateway().testConnection(connection(share = "encrypted"), credential())
        assertEquals(
            ConnectionTestResult.Success("SMB_3_1_1", signed = result.signedOrFalse(), encrypted = true),
            result,
        )
        gateway().open(connection(share = "encrypted"), credential()).ok().use { assertTrue(it.encrypted) }
    }

    @Test
    fun writingToReadonlyShareIsAccessDenied() = runBlocking {
        gateway().open(connection(share = "readonly"), credential()).ok().use { readonly ->
            val result = readonly.upload("x".byteInputStream(), "new.txt") {}
            assertEquals(SmbErrorType.ACCESS_DENIED, (result as SmbResult.Err).type)
        }
    }

    @Test
    fun listingMissingFolderIsPathNotFound() = runBlocking {
        val result = session.listFolders("does/not/exist")
        assertEquals(SmbErrorType.PATH_NOT_FOUND, (result as SmbResult.Err).type)
    }

    @Test
    fun aHandleLeftOpenByADroppedSessionDoesNotBlockTheRetry() = runBlocking {
        val part = "$root/stale.jpg.smbsync.part"
        val handleOpen = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        // Stands in for the session that lost its network mid-upload: its write handle stays open on the server.
        val stalled = object : InputStream() {
            private var sent = false

            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (!sent) {
                    sent = true
                    b[off] = 1
                    return 1
                }
                release.await()
                return -1
            }
        }
        val dropped = gateway().open(connection(), credential()).ok()
        val stalledUpload = launch(Dispatchers.IO) { dropped.upload(stalled, part) { handleOpen.complete(Unit) } }
        handleOpen.await()
        try {
            assertEquals(SmbResult.Ok(3L), session.upload("new".byteInputStream(), part) {})
            assertEquals(SmbResult.Ok(RenameOutcome.RENAMED), session.rename(part, "$root/stale.jpg"))
            assertEquals(SmbResult.Ok(3L), session.upload("new".byteInputStream(), part) {})
            assertEquals(SmbResult.Ok(Unit), session.delete(part))
        } finally {
            release.countDown()
            stalledUpload.join()
            dropped.close()
        }
    }

    private fun ConnectionTestResult.signedOrFalse() = (this as? ConnectionTestResult.Success)?.signed ?: false
}
