package com.modernsmbsync.domain.retry

import com.modernsmbsync.domain.model.SmbErrorType
import kotlin.random.Random

class RetryPolicy(
    val maxAttemptsPerFile: Int = 5,
    val initialDelayMs: Long = 1_000,
    val maxDelayMs: Long = 30_000,
    val jitterRatio: Double = 0.2,
    private val random: Random = Random.Default,
) {
    fun delayForAttempt(attempt: Int): Long = TODO()

    fun isTransient(type: SmbErrorType, cause: Throwable? = null): Boolean = TODO()
}
