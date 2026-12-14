package com.modernsmbsync.data.discovery

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import kotlin.coroutines.resume

/** DNS-SD / mDNS browse for `_smb._tcp` (NAS, macOS, Samba with Avahi), research R1. */
class NsdServerDiscovery(private val nsdManager: NsdManager) : DiscoverySource {
    override fun servers(): Flow<DiscoveredServer> = callbackFlow {
        // Resolves run one at a time: before API 34 a second resolve fails with FAILURE_ALREADY_ACTIVE (R2).
        val found = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                found.trySend(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                close(IllegalStateException("NSD discovery failed: $errorCode"))
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        launch {
            for (info in found) {
                val resolved = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { resolve(info) } ?: continue

                @Suppress("DEPRECATION")
                val address = (resolved.host as? Inet4Address)?.hostAddress ?: continue
                send(DiscoveredServer(address, resolved.serviceName.orEmpty(), DiscoveryProtocol.DNS_SD))
            }
        }
        awaitClose {
            found.close()
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? = suspendCancellableCoroutine { cont ->
        try {
            nsdManager.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(serviceInfo)
                    }
                },
            )
        } catch (_: IllegalArgumentException) {
            if (cont.isActive) cont.resume(null)
        }
    }

    private companion object {
        const val SERVICE_TYPE = "_smb._tcp"
        const val RESOLVE_TIMEOUT_MS = 3_000L
    }
}
