package com.modernsmbsync.integration.samba

import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.data.smb.SmbEndpointConfig
import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.data.smb.SmbErrorMessages
import com.modernsmbsync.data.smb.SmbjGateway
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SRVSVC NetrShareEnum against the Samba test server (research R3, FR-004a). */
class ShareListSambaTest {
    private val gateway = SmbjGateway(
        endpoint = SmbEndpointConfig(SambaContainer.port),
        errorMapper = SmbErrorMapper(SmbErrorMessages { it.name }),
        dispatchers = AppDispatchers(Dispatchers.Default, Dispatchers.IO, Dispatchers.Default),
    )

    private suspend fun listShares(password: String = SambaContainer.PASSWORD, host: String = SambaContainer.host) =
        gateway.listShares(host, "", SambaContainer.USER, SmbCredential(password.toCharArray()))

    @Test
    fun listsTheDiskSharesWithoutIpc() = runBlocking {
        val result = listShares()

        assertTrue("$result", result is SmbResult.Ok)
        assertEquals(listOf("encrypted", "public", "readonly"), (result as SmbResult.Ok).value.map { it.name })
    }

    @Test
    fun wrongPasswordIsAuthenticationFailed() = runBlocking {
        assertEquals(SmbErrorType.AUTHENTICATION_FAILED, (listShares(password = "wrong") as SmbResult.Err).type)
    }

    @Test
    fun blackHoledHostFailsWithin10s() = runBlocking {
        val start = System.nanoTime()
        val result = listShares(host = "10.255.255.1")
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertTrue("took $elapsedMs ms", elapsedMs <= 10_500)
        assertTrue(
            "$result",
            (result as SmbResult.Err).type in setOf(SmbErrorType.TIMEOUT, SmbErrorType.NETWORK_UNREACHABLE),
        )
    }
}
