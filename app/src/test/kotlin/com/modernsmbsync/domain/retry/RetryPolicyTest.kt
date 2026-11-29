package com.modernsmbsync.domain.retry

import com.hierynomus.protocol.transport.TransportException
import com.modernsmbsync.domain.model.SmbErrorType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlin.random.Random

class RetryPolicyTest {
    @Test
    fun baseDelaysDoubleUpTo30Seconds() {
        val policy = RetryPolicy(jitterRatio = 0.0, random = Random(1))
        assertEquals(
            listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L),
            (1..7).map(policy::delayForAttempt),
        )
    }

    @Test
    fun jitterStaysWithin20PercentAndNeverExceedsTheCap() {
        val policy = RetryPolicy(random = Random(42))
        val bases = listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L)
        repeat(500) {
            bases.forEachIndexed { i, base ->
                val delay = policy.delayForAttempt(i + 1)
                assertTrue("$delay for $base", delay >= base * 8 / 10 && delay <= base * 12 / 10)
                assertTrue(delay <= 30_000)
            }
        }
    }

    @Test
    fun jitterVaries() {
        val policy = RetryPolicy(random = Random(7))
        assertTrue((1..20).map { policy.delayForAttempt(3) }.toSet().size > 1)
    }

    @Test
    fun fiveAttemptsPerFile() {
        assertEquals(5, RetryPolicy(random = Random(1)).maxAttemptsPerFile)
    }

    @Test
    fun classifiesTransientErrors() {
        val policy = RetryPolicy(random = Random(1))
        assertTrue(policy.isTransient(SmbErrorType.TIMEOUT))
        assertTrue(policy.isTransient(SmbErrorType.NETWORK_UNREACHABLE))
        assertTrue(policy.isTransient(SmbErrorType.UNKNOWN, SocketTimeoutException()))
        assertTrue(policy.isTransient(SmbErrorType.UNKNOWN, ConnectException()))
        assertTrue(policy.isTransient(SmbErrorType.UNKNOWN, TransportException("reset")))
        listOf(
            SmbErrorType.ACCESS_DENIED,
            SmbErrorType.AUTHENTICATION_FAILED,
            SmbErrorType.PATH_NOT_FOUND,
            SmbErrorType.DISK_FULL,
        ).forEach { assertFalse(it.name, policy.isTransient(it)) }
    }
}
