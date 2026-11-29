package com.modernsmbsync.data.smb

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hierynomus.mssmb2.SMB2MessageCommandCode
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.protocol.transport.TransportException
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(AndroidJUnit4::class)
class SmbErrorMapperTest {
    private val mapper =
        SmbErrorMapper(
            ResourceSmbErrorMessages(ApplicationProvider.getApplicationContext<android.content.Context>().resources),
        )

    private fun status(code: Long) = SMBApiException(code, SMB2MessageCommandCode.SMB2_CREATE, null)

    private val timeoutCancellation: Throwable =
        runCatching { runBlocking { withTimeout(1) { delay(1_000) } } }.exceptionOrNull()!!

    @Test
    fun mapsDataModelTable() {
        val cases = mapOf(
            UnknownHostException("nas") to SmbErrorType.NETWORK_UNREACHABLE,
            ConnectException() to SmbErrorType.NETWORK_UNREACHABLE,
            NoRouteToHostException() to SmbErrorType.NETWORK_UNREACHABLE,
            TransportException("connection closed") to SmbErrorType.NETWORK_UNREACHABLE, // session dropped
            SocketException("Connection reset") to SmbErrorType.NETWORK_UNREACHABLE,
            status(0xC000006DL) to SmbErrorType.AUTHENTICATION_FAILED, // LOGON_FAILURE
            status(0xC0000072L) to SmbErrorType.AUTHENTICATION_FAILED, // ACCOUNT_DISABLED
            status(0xC0000234L) to SmbErrorType.AUTHENTICATION_FAILED, // ACCOUNT_LOCKED_OUT
            status(0xC0000071L) to SmbErrorType.AUTHENTICATION_FAILED, // PASSWORD_EXPIRED
            status(0xC0000224L) to SmbErrorType.AUTHENTICATION_FAILED, // PASSWORD_MUST_CHANGE
            status(0xC00000CCL) to SmbErrorType.SHARE_NOT_FOUND, // BAD_NETWORK_NAME
            SocketTimeoutException() to SmbErrorType.TIMEOUT,
            status(0xC00000B5L) to SmbErrorType.TIMEOUT, // IO_TIMEOUT
            timeoutCancellation to SmbErrorType.TIMEOUT,
            status(0xC0000022L) to SmbErrorType.ACCESS_DENIED,
            status(0xC000007FL) to SmbErrorType.DISK_FULL,
            status(0xC0000044L) to SmbErrorType.DISK_FULL, // QUOTA_EXCEEDED
            status(0xC000003AL) to SmbErrorType.PATH_NOT_FOUND,
            status(0xC0000034L) to SmbErrorType.PATH_NOT_FOUND,
            status(0xC0000001L) to SmbErrorType.UNKNOWN,
            IllegalStateException("boom") to SmbErrorType.UNKNOWN,
        )
        cases.forEach { (error, expected) -> assertEquals(error.toString(), expected, mapper.typeOf(error)) }
    }

    @Test
    fun findsTheCauseInsideWrappers() {
        assertEquals(SmbErrorType.NETWORK_UNREACHABLE, mapper.typeOf(IOException("transport", ConnectException())))
    }

    @Test
    fun messagesAreUserFacingAndNeverEchoTheException() {
        val expected = mapOf(
            SmbErrorType.NETWORK_UNREACHABLE to "Server not reachable - check the address and your network",
            SmbErrorType.AUTHENTICATION_FAILED to "Sign-in failed - check username and password",
            SmbErrorType.SHARE_NOT_FOUND to "Share not found on the server",
            SmbErrorType.TIMEOUT to "The server did not respond in time",
            SmbErrorType.ACCESS_DENIED to "Access denied - this user may not write here",
            SmbErrorType.DISK_FULL to "Not enough space on the server",
            SmbErrorType.PATH_NOT_FOUND to "Remote folder not found",
            SmbErrorType.UNKNOWN to "Unexpected error while talking to the server",
        )
        assertEquals(SmbErrorType.entries.toSet(), expected.keys)
        expected.forEach { (type, message) -> assertEquals(type.name, message, mapper.messages.messageFor(type)) }

        val err = mapper.toErr(IllegalStateException("auth with password hunter2 failed"))
        assertEquals(SmbResult.Err(SmbErrorType.UNKNOWN, expected.getValue(SmbErrorType.UNKNOWN)), err)
        assertFalse(err.message.contains("hunter2"))
    }
}
