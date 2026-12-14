package com.modernsmbsync.data.discovery

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CompositeServerDiscoveryTest {
    private val wifi = LocalNetworkProvider { LocalNetwork(listOf(Ipv4Subnet("192.168.1.0", 24))) }

    private fun server(address: String, name: String = address, source: DiscoveryProtocol = DiscoveryProtocol.DNS_SD) =
        DiscoveredServer(address, name, source)

    /** Emits [servers] one by one, [gapMs] apart, then stays open until cancelled. */
    private fun source(vararg servers: DiscoveredServer, gapMs: Long = 100, endless: Boolean = true) = DiscoverySource {
        flow {
            servers.forEach {
                delay(gapMs)
                emit(it)
            }
            if (endless) awaitCancellation()
        }
    }

    private fun failing() = DiscoverySource { flow<DiscoveredServer> { throw IOException("multicast blocked") } }

    private fun discovery(vararg sources: DiscoverySource, network: LocalNetworkProvider = wifi) =
        CompositeServerDiscovery(sources.toList(), network)

    private suspend fun Flow<DiscoveryUpdate>.last() = toList().last()

    @Test
    fun deDuplicatesByAddressAndDnsSdNameWins() = runTest {
        val ws = source(server("192.168.1.20", "192.168.1.20", DiscoveryProtocol.WS_DISCOVERY), gapMs = 10)
        val dnsSd = source(server("192.168.1.20", "NAS-Wohnzimmer"), gapMs = 200)
        val lateWs = source(server("192.168.1.20", "nas", DiscoveryProtocol.WS_DISCOVERY), gapMs = 500)

        val last = discovery(ws, dnsSd, lateWs).discover(1_000).last()

        assertEquals(DiscoveryUpdate.Servers(listOf(server("192.168.1.20", "NAS-Wohnzimmer"))), last)
    }

    @Test
    fun listGrowsWhileScanning() = runTest {
        val a = server("192.168.1.20", "NAS")
        val b = server("192.168.1.35", "DESKTOP", DiscoveryProtocol.WS_DISCOVERY)

        val updates = discovery(source(a, b)).discover(1_000).toList()

        assertEquals(
            listOf(DiscoveryUpdate.Servers(listOf(a)), DiscoveryUpdate.Servers(listOf(a, b))),
            updates,
        )
    }

    @Test
    fun displayNameIsTrimmedCleanedAndLimited() = runTest {
        val long = "N".repeat(100)
        val updates = discovery(
            source(
                server("192.168.1.20", "  NAS\u0007\nWohnzimmer\t "),
                server("192.168.1.21", long),
                server("192.168.1.22", " \u0000 "),
            ),
        ).discover(1_000).last() as DiscoveryUpdate.Servers

        assertEquals(listOf("NASWohnzimmer", "N".repeat(63), "192.168.1.22"), updates.servers.map { it.displayName })
    }

    @Test
    fun invalidOrForeignAddressesAreDropped() = runTest {
        val updates = discovery(
            source(server("nas.local"), server("10.0.0.5"), server("192.168.1.300"), server("192.168.1.9")),
        ).discover(1_000).last()

        assertEquals(DiscoveryUpdate.Servers(listOf(server("192.168.1.9"))), updates)
    }

    @Test
    fun oneFailingSourceIsIgnored() = runTest {
        val updates = discovery(failing(), source(server("192.168.1.20"))).discover(1_000).toList()

        assertEquals(listOf(DiscoveryUpdate.Servers(listOf(server("192.168.1.20")))), updates)
    }

    @Test
    fun allSourcesFailingIsUnavailableFailed() = runTest {
        val updates = discovery(failing(), failing()).discover(1_000).toList()

        assertEquals(listOf(DiscoveryUpdate.Unavailable(DiscoveryUnavailableReason.FAILED)), updates)
    }

    @Test
    fun noLocalNetworkIsUnavailableWithoutStartingSources() = runTest {
        var started = false
        val spy = DiscoverySource {
            started = true
            flow { awaitCancellation() }
        }

        val updates = discovery(spy, network = { null }).discover(1_000).toList()

        assertEquals(listOf(DiscoveryUpdate.Unavailable(DiscoveryUnavailableReason.NO_LOCAL_NETWORK)), updates)
        assertFalse(started)
    }

    @Test
    fun completesAfterTimeoutInVirtualTime() = runTest {
        val updates = discovery(source(server("192.168.1.20"))).discover(10_000).toList()

        assertEquals(10_000L, currentTime)
        assertEquals(1, updates.size)
    }

    @Test
    fun emptyScanCompletesWithoutUpdates() = runTest {
        val updates = discovery(source()).discover(10_000).toList()

        assertEquals(emptyList<DiscoveryUpdate>(), updates)
        assertEquals(10_000L, currentTime)
    }

    @Test
    fun cancellingTheCollectorReleasesSourceResources() = runTest {
        val released = CompletableDeferred<Unit>()
        val resourceful = DiscoverySource {
            flow<DiscoveredServer> {
                try {
                    awaitCancellation()
                } finally {
                    released.complete(Unit)
                }
            }
        }
        val job = launch { discovery(resourceful).discover(10_000).collect {} }
        runCurrent()

        advanceTimeBy(1_000)
        job.cancel()
        runCurrent()

        assertTrue(released.isCompleted)
        assertTrue(currentTime < 10_000)
    }
}
