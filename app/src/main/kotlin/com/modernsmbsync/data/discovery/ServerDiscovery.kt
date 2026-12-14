package com.modernsmbsync.data.discovery

import kotlinx.coroutines.flow.Flow

/** Finds SMB servers on the local network without credentials (FR-001–FR-008, research R1). */
interface ServerDiscovery {
    /** Emits the growing, de-duplicated list; completes after [timeoutMs] or on cancellation. */
    fun discover(timeoutMs: Long = DEFAULT_TIMEOUT_MS): Flow<DiscoveryUpdate>

    companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000L
    }
}

sealed interface DiscoveryUpdate {
    data class Servers(val servers: List<DiscoveredServer>) : DiscoveryUpdate

    data class Unavailable(val reason: DiscoveryUnavailableReason) : DiscoveryUpdate
}

enum class DiscoveryUnavailableReason { NO_LOCAL_NETWORK, FAILED }

enum class DiscoveryProtocol { DNS_SD, WS_DISCOVERY }

/** In memory only; [address] (IPv4 literal) is the identity key (data-model.md). */
data class DiscoveredServer(
    val address: String,
    val displayName: String,
    val source: DiscoveryProtocol,
    val isCurrent: Boolean = false,
)

/** One discovery mechanism; its flow runs until cancelled and must release its resources then. */
fun interface DiscoverySource {
    fun servers(): Flow<DiscoveredServer>
}
