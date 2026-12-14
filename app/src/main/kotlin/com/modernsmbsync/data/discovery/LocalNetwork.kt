package com.modernsmbsync.data.discovery

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address

/** The IPv4 subnets of the active Wi-Fi/Ethernet network; empty [subnets] accept any address. */
data class LocalNetwork(val subnets: List<Ipv4Subnet> = emptyList()) {
    fun contains(address: String): Boolean = subnets.isEmpty() || subnets.any { it.contains(address) }
}

data class Ipv4Subnet(val address: String, val prefixLength: Int) {
    fun contains(other: String): Boolean {
        val network = parseIpv4(address) ?: return false
        val candidate = parseIpv4(other) ?: return false
        val mask = if (prefixLength <= 0) 0 else -1 shl (32 - prefixLength.coerceAtMost(32))
        return network and mask == candidate and mask
    }
}

/** `null` when the device is not on Wi-Fi or Ethernet, so discovery must not start (FR-008, research R2). */
fun interface LocalNetworkProvider {
    fun current(): LocalNetwork?
}

class ConnectivityLocalNetworkProvider(private val connectivityManager: ConnectivityManager) : LocalNetworkProvider {
    override fun current(): LocalNetwork? {
        val network = connectivityManager.activeNetwork ?: return null
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
        val local = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (!local) return null
        val subnets = connectivityManager.getLinkProperties(network)?.linkAddresses.orEmpty().mapNotNull { link ->
            (link.address as? Inet4Address)?.hostAddress?.let { Ipv4Subnet(it, link.prefixLength) }
        }
        return LocalNetwork(subnets)
    }
}

/** Strict dotted-quad parser (no leading zeros, no host names); `null` if [text] is not an IPv4 literal. */
internal fun parseIpv4(text: String): Int? {
    val parts = text.split('.')
    if (parts.size != 4) return null
    var value = 0
    for (part in parts) {
        if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return null
        if (part.length > 1 && part[0] == '0') return null
        val octet = part.toInt()
        if (octet > 255) return null
        value = value shl 8 or octet
    }
    return value
}
