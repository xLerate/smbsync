package com.modernsmbsync.integration

import com.modernsmbsync.testing.SambaAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.AssumptionViolatedException
import org.junit.Test

class SambaAvailabilityTest {
    @Test
    fun reachableDoesNothing() {
        SambaAvailability.requireOrSkip(reachable = true, required = true)
        SambaAvailability.requireOrSkip(reachable = true, required = false)
    }

    @Test
    fun unreachableAndRequiredFails() {
        val error =
            assertThrows(AssertionError::class.java) {
                SambaAvailability.requireOrSkip(reachable = false, required = true)
            }
        assertEquals("Samba required but not reachable", error.message)
    }

    @Test
    fun unreachableAndOptionalSkips() {
        assertThrows(AssumptionViolatedException::class.java) {
            SambaAvailability.requireOrSkip(reachable = false, required = false)
        }
    }
}
