package com.modernsmbsync.fakes

import com.modernsmbsync.core.Clock

class FakeClock(var nowEpochMs: Long = 1_700_000_000_000L) : Clock {
    override fun nowEpochMs(): Long = nowEpochMs

    fun advanceBy(ms: Long) {
        nowEpochMs += ms
    }
}
