package com.modernsmbsync.service

import android.content.Context
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowPowerManager
import java.io.IOException
import java.time.Duration

@RunWith(AndroidJUnit4::class)
class WakeLockHolderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val holder = WakeLockHolder(context.getSystemService(PowerManager::class.java))

    private fun latest(): PowerManager.WakeLock = ShadowPowerManager.getLatestWakeLock()

    @Test
    fun partialWakeLockIsHeldOnlyInsideTheBlock() = runTest {
        assertNull(ShadowPowerManager.getLatestWakeLock())

        val result = holder.withWakeLock {
            assertTrue(latest().isHeld)
            assertTrue(holder.isHeld)
            assertEquals("ModernSmbSync:copy", shadowOf(latest()).tag)
            assertEquals(PowerManager.PARTIAL_WAKE_LOCK, levelOf(latest()))
            42
        }

        assertEquals(42, result)
        assertFalse(latest().isHeld)
        assertFalse(holder.isHeld)
    }

    @Test
    fun releasedAfterAnException() = runTest {
        runCatching { holder.withWakeLock { throw IOException("boom") } }

        assertFalse(latest().isHeld)
    }

    @Test
    fun pauseReleasesAndResumeReacquiresTheLock() = runTest {
        holder.withWakeLock {
            holder.pause()
            assertFalse(holder.isHeld)
            holder.resume()
            assertTrue(holder.isHeld)
        }

        holder.resume()
        assertFalse(holder.isHeld)
    }

    @Test
    fun sixHourSafetyTimeout() = runTest {
        holder.withWakeLock {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofHours(6).minusMinutes(1))
            assertTrue(latest().isHeld)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(2))
            assertFalse(latest().isHeld)
        }
    }

    private fun levelOf(lock: PowerManager.WakeLock): Int =
        PowerManager.WakeLock::class.java.getDeclaredField("mFlags").apply { isAccessible = true }.getInt(lock) and
            LEVEL_MASK

    private companion object {
        const val LEVEL_MASK = 0x0000ffff
    }
}
