package com.modernsmbsync.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork

@RunWith(AndroidJUnit4::class)
class ConnectivityNetworkMonitorTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val network: Network = ShadowNetwork.newInstance(1)
    private val monitor = ConnectivityNetworkMonitor(cm)

    private fun callback() = shadowOf(cm).networkCallbacks.single()

    @Before
    fun startOffline() {
        shadowOf(cm).setDefaultNetworkActive(false)
        shadowOf(cm).setActiveNetworkInfo(null)
    }

    @Test
    fun emitsOnlineAndOfflineFromDefaultNetworkCallbacks() = runTest {
        monitor.isOnline.test {
            assertEquals(false, awaitItem())
            callback().onAvailable(network)
            assertEquals(true, awaitItem())
            callback().onLost(network)
            assertEquals(false, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun repeatedCallbacksAreDistinct() = runTest {
        monitor.isOnline.test {
            assertEquals(false, awaitItem())
            callback().onAvailable(network)
            callback().onAvailable(network)
            assertEquals(true, awaitItem())
            callback().onLost(network)
            assertEquals(false, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun unregistersCallbackWhenCollectionStops() = runTest {
        monitor.isOnline.test {
            awaitItem()
            assertEquals(1, shadowOf(cm).networkCallbacks.size)
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(shadowOf(cm).networkCallbacks.isEmpty())
    }
}
