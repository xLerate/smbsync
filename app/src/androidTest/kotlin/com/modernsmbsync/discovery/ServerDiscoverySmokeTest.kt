package com.modernsmbsync.discovery

import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.modernsmbsync.data.discovery.CompositeServerDiscovery
import com.modernsmbsync.data.discovery.ConnectivityLocalNetworkProvider
import com.modernsmbsync.data.discovery.DiscoveryUpdate
import com.modernsmbsync.data.discovery.NsdServerDiscovery
import com.modernsmbsync.data.discovery.ServerDiscovery
import com.modernsmbsync.data.discovery.WifiMulticastLockFactory
import com.modernsmbsync.data.discovery.WsDiscoveryProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SC-002 on real hardware: the Samba container from testing/samba (avahi + wsdd, host networking) must be found
 * within 10 s. Emulators cannot see LAN multicast, so the test is skipped there. Run with
 * `-Pandroid.testInstrumentationRunnerArguments.discoveryHost=<IPv4 of the Docker host>`.
 */
@RunWith(AndroidJUnit4::class)
class ServerDiscoverySmokeTest {
    @Test
    fun sambaHostIsFoundWithin10Seconds() = runBlocking {
        assumeFalse("Emulators have no LAN multicast", isEmulator())
        val host = InstrumentationRegistry.getArguments().getString(HOST_ARGUMENT)
        assumeTrue("Pass -e $HOST_ARGUMENT <IPv4>", !host.isNullOrBlank())

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Same wiring as AppContainer.serverDiscovery, without building the rest of the container.
        val discovery = CompositeServerDiscovery(
            listOf(
                NsdServerDiscovery(context.getSystemService(NsdManager::class.java)),
                WsDiscoveryProbe(
                    WifiMulticastLockFactory(context.getSystemService(WifiManager::class.java)),
                    Dispatchers.IO,
                ),
            ),
            ConnectivityLocalNetworkProvider(context.getSystemService(ConnectivityManager::class.java)),
        )

        val found = discovery.discover(ServerDiscovery.DEFAULT_TIMEOUT_MS)
            .filterIsInstance<DiscoveryUpdate.Servers>()
            .firstOrNull { update -> update.servers.any { it.address == host } }

        assertNotNull("$host not discovered within 10 s", found)
    }

    private fun isEmulator(): Boolean = Build.FINGERPRINT.startsWith("generic") ||
        Build.FINGERPRINT.contains("emulator") ||
        Build.PRODUCT.contains("sdk") ||
        Build.HARDWARE in setOf("goldfish", "ranchu")

    private companion object {
        const val HOST_ARGUMENT = "discoveryHost"
    }
}
