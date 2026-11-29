package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.OperationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyStateHolderTest {
    private val holder = CopyStateHolder()
    private val progress = CopyProgress("op", CopyPhase.COPYING, "a.jpg", 1, 2, 10, 20, 5, null, 0)
    private val result = CopyOperation("op", 1, 2, OperationStatus.COMPLETED, "src", "dst", 2, 20, 2, 0, 0, 20)

    @Test
    fun aRunGoesFromStartThroughProgressToResult() {
        assertFalse(holder.isRunning.value)
        assertNull(holder.progress.value)
        assertNull(holder.lastResult.value)

        assertTrue(holder.tryStart())
        assertTrue(holder.isRunning.value)
        holder.update(progress)
        assertEquals(progress, holder.progress.value)
        holder.finish(result)

        assertFalse(holder.isRunning.value)
        assertEquals(result, holder.lastResult.value)
    }

    @Test
    fun onlyOneRunAtATime() {
        assertTrue(holder.tryStart())
        assertFalse(holder.tryStart())
        holder.finish(result)
        assertTrue(holder.tryStart())
        assertNull(holder.progress.value)
    }

    @Test
    fun requestingARunClearsTheOldProgressButKeepsTheOldResult() {
        holder.tryStart()
        holder.update(progress)
        holder.finish(result)

        holder.request("next")

        assertEquals("next", holder.requestedId.value)
        assertNull(holder.progress.value)
        assertEquals(result, holder.lastResult.value)
    }
}
