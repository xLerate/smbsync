package com.modernsmbsync.data.discovery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Runs all [sources] in parallel for at most `timeoutMs` and merges their results by address (research R1). */
class CompositeServerDiscovery(
    private val sources: List<DiscoverySource>,
    private val localNetwork: LocalNetworkProvider,
) : ServerDiscovery {
    override fun discover(timeoutMs: Long): Flow<DiscoveryUpdate> = channelFlow {
        val network = localNetwork.current()
        if (network == null) {
            send(DiscoveryUpdate.Unavailable(DiscoveryUnavailableReason.NO_LOCAL_NETWORK))
            return@channelFlow
        }
        val merged = LinkedHashMap<String, DiscoveredServer>()
        val lock = Mutex()
        var failures = 0
        withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                for (source in sources) {
                    launch {
                        try {
                            source.servers().collect { found ->
                                val server = sanitized(found, network) ?: return@collect
                                lock.withLock {
                                    if (merge(merged, server)) send(DiscoveryUpdate.Servers(merged.values.toList()))
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            lock.withLock { failures++ }
                        }
                    }
                }
            }
        }
        if (sources.isNotEmpty() && failures == sources.size && merged.isEmpty()) {
            send(DiscoveryUpdate.Unavailable(DiscoveryUnavailableReason.FAILED))
        }
    }

    private fun sanitized(server: DiscoveredServer, network: LocalNetwork): DiscoveredServer? {
        if (parseIpv4(server.address) == null || !network.contains(server.address)) return null
        val name = server.displayName.filterNot { it.isISOControl() }.trim().take(MAX_NAME_LENGTH).trim()
        return server.copy(displayName = name.ifEmpty { server.address }, isCurrent = false)
    }

    /** DNS-SD names win; a real name replaces an address-only entry of the same source. */
    private fun merge(merged: MutableMap<String, DiscoveredServer>, server: DiscoveredServer): Boolean {
        val existing = merged[server.address]
        val replace = when {
            existing == null -> true

            existing.source == DiscoveryProtocol.WS_DISCOVERY && server.source == DiscoveryProtocol.DNS_SD -> true

            existing.source == server.source ->
                existing.displayName == existing.address &&
                    server.displayName != server.address

            else -> false
        }
        if (replace && existing != server) {
            merged[server.address] = server
            return true
        }
        return false
    }

    private companion object {
        const val MAX_NAME_LENGTH = 63
    }
}
