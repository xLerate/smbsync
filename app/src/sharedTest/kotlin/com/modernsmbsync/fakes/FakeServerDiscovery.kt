package com.modernsmbsync.fakes

import com.modernsmbsync.data.discovery.DiscoveryUpdate
import com.modernsmbsync.data.discovery.ServerDiscovery
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** A scan stays open until [finish]; updates are pushed with [emit]. */
class FakeServerDiscovery : ServerDiscovery {
    private var current: Channel<DiscoveryUpdate>? = null

    /** Number of scans started. */
    var scans = 0
        private set

    /** True while a scan is collected and neither finished nor cancelled. */
    var scanning = false
        private set

    val timeouts = mutableListOf<Long>()

    override fun discover(timeoutMs: Long): Flow<DiscoveryUpdate> = flow {
        val channel = Channel<DiscoveryUpdate>(Channel.UNLIMITED)
        current = channel
        scans++
        timeouts += timeoutMs
        scanning = true
        try {
            for (update in channel) emit(update)
        } finally {
            scanning = false
        }
    }

    fun emit(update: DiscoveryUpdate) {
        checkNotNull(current) { "no scan started" }.trySend(update)
    }

    fun finish() {
        current?.close()
    }
}
