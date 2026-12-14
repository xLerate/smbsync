package com.modernsmbsync.data.smb

import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeSmbGateway
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSmbGatewayTest : SmbGatewayContract() {
    private val gateway = FakeSmbGateway(password = "pw").apply {
        serverShares = listOf(
            RawShare("public", STYPE_DISKTREE, "Family pics"),
            RawShare("IPC$", STYPE_IPC_SPECIAL, "IPC Service"),
            RawShare("Zeta", STYPE_DISKTREE, ""),
            RawShare("printer", STYPE_PRINTQ, ""),
            RawShare("hidden$", STYPE_DISKTREE, ""),
            RawShare("alpha", STYPE_DISKTREE, "r".repeat(200)),
        )
    }
    private val connection = SmbConnection("nas", "public", "", "user", "")

    override val root = ""

    override val expectedShares = listOf("alpha", "public", "Zeta")

    override suspend fun listShares(password: String?) =
        gateway.listShares("nas", "", "user", SmbCredential((password ?: "pw").toCharArray()))

    override suspend fun openSession(): SmbSession = gateway.open(connection, SmbCredential("pw".toCharArray())).ok()

    override fun lastModifiedOf(path: String) = gateway.lastModified(path)

    private fun SmbResult<*>.errType() = (this as SmbResult.Err).type

    @Test
    fun lookupsAreCaseInsensitive() = runBlocking {
        put("Photos.TXT", "abc")
        assertEquals(3L, session.size("photos.txt").ok())
    }

    @Test
    fun failNextFailsOnlyTheNextCallOnThatPath() = runBlocking {
        put("a.txt", "x")
        gateway.failNext("a.txt", SmbErrorType.ACCESS_DENIED)

        assertEquals(SmbErrorType.ACCESS_DENIED, session.size("a.txt").errType())
        assertEquals(1L, session.size("a.txt").ok())
    }

    @Test
    fun goOfflineFailsEverythingUntilBackOnline() = runBlocking {
        gateway.goOffline()
        assertEquals(SmbErrorType.NETWORK_UNREACHABLE, session.listTree("").errType())
        assertTrue(gateway.testConnection(connection, SmbCredential(CharArray(0))) is ConnectionTestResult.Failure)

        gateway.goOnline()
        assertEquals(emptyList<RemoteEntry>(), session.listTree("").ok())
    }

    @Test
    fun diskFullAfterBytesFailsTheUploadThatCrossesTheLimit() = runBlocking {
        gateway.diskFullAfterBytes(5)
        put("a.txt", "1234")

        val err = session.upload("12".byteInputStream(), "b.txt") {}
        assertEquals(SmbErrorType.DISK_FULL, err.errType())
    }

    @Test
    fun listSharesKeepsRemarksUpTo120Chars() = runBlocking {
        val shares = listShares().ok()

        assertEquals(ShareInfo("public", "Family pics"), shares[1])
        assertEquals("r".repeat(120), shares[0].remark)
    }

    @Test
    fun listSharesAccessDeniedIsTyped() = runBlocking {
        gateway.listSharesFailure = SmbErrorType.ACCESS_DENIED

        assertEquals(SmbErrorType.ACCESS_DENIED, listShares().errType())
    }

    @Test
    fun listSharesConsumesTheCredential() = runBlocking {
        val credential = SmbCredential("pw".toCharArray())

        gateway.listShares("nas", "", "user", credential).ok()

        assertTrue(credential.password.all { it == '\u0000' })
    }

    @Test
    fun listSharesIsCappedAt10Seconds() = runTest {
        gateway.unresponsive = true

        val result = listShares()

        assertEquals(SmbErrorType.TIMEOUT, result.errType())
        assertEquals(10_000L, currentTime)
    }

    private companion object {
        const val STYPE_DISKTREE = 0
        const val STYPE_PRINTQ = 1
        const val STYPE_IPC_SPECIAL = 0x80000003.toInt()
    }
}
