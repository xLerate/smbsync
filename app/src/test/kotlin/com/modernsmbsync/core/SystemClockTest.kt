package com.modernsmbsync.core

import org.junit.Assert.assertTrue
import org.junit.Test

class SystemClockTest {
    @Test
    fun nowEpochMs_liesBetweenTwoSystemReads() {
        val before = System.currentTimeMillis()
        val now = SystemClock.nowEpochMs()
        val after = System.currentTimeMillis()
        assertTrue(now in before..after)
    }
}
