package com.modernsmbsync.data.smb

import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeSmbGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSmbGatewayTest : SmbGatewayContract() {
    private val gateway = FakeSmbGateway()
    private val connection = SmbConnection("nas", "public", "", "user", "")

    override val root = ""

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
}
