package com.modernsmbsync.domain.retry

import com.hierynomus.protocol.transport.TransportException
import com.modernsmbsync.domain.model.SmbErrorType
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlin.math.roundToLong
import kotlin.random.Random

/** Backoff and error classification for per-file retries (research.md R5). */
class RetryPolicy(
    val maxAttemptsPerFile: Int = 5,
    val initialDelayMs: Long = 1_000,
    val maxDelayMs: Long = 30_000,
    val jitterRatio: Double = 0.2,
    private val random: Random = Random.Default,
) {
    /** [attempt] is 1-based; the result never exceeds [maxDelayMs]. */
    fun delayForAttempt(attempt: Int): Long {
        val base = (initialDelayMs shl (attempt - 1).coerceIn(0, MAX_SHIFT)).coerceAtMost(maxDelayMs)
        val jitter = base * jitterRatio * (random.nextDouble() * 2 - 1)
        return (base + jitter).roundToLong().coerceIn(0, maxDelayMs)
    }

    /** UNKNOWN counts as transient: the attempt limit bounds the cost of retrying it. */
    fun isTransient(type: SmbErrorType, cause: Throwable? = null): Boolean = when (type) {
        SmbErrorType.TIMEOUT, SmbErrorType.NETWORK_UNREACHABLE -> true
        SmbErrorType.UNKNOWN -> true
        else -> cause is SocketTimeoutException || cause is ConnectException || cause is TransportException
    }

    private companion object {
        const val MAX_SHIFT = 20
    }
}
