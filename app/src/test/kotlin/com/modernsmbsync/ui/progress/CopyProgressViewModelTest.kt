package com.modernsmbsync.ui.progress

import app.cash.turbine.test
import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CopyProgressViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val holder = CopyStateHolder()

    private fun result(id: String) = CopyOperation(id, 1, 2, OperationStatus.COMPLETED, "s", "d", 1, 1, 1, 0, 0, 1)

    private fun progress(id: String) = CopyProgress(id, CopyPhase.COPYING, "a.jpg", 1, 2, 10, 20, 5, 4, 0)

    @Test
    fun mirrorsTheServiceProgress() = runTest {
        val vm = CopyProgressViewModel(holder)
        backgroundScope.launch { vm.uiState.collect {} }
        holder.request("op-2")
        holder.tryStart()

        holder.update(progress("op-2"))
        advanceUntilIdle()

        assertEquals(progress("op-2"), vm.uiState.value.progress)
    }

    @Test
    fun navigatesToTheSummaryOnlyForTheRequestedRun() = runTest {
        holder.tryStart()
        holder.finish(result("op-1"))
        holder.request("op-2")
        val vm = CopyProgressViewModel(holder)

        vm.effects.test {
            advanceUntilIdle()
            expectNoEvents()

            holder.tryStart()
            holder.finish(result("op-2"))
            advanceUntilIdle()

            assertEquals(CopyProgressEffect.ShowSummary("op-2"), awaitItem())
        }
    }

    @Test
    fun aRunThatFinishedBeforeTheScreenOpenedStillNavigates() = runTest {
        holder.request("op-2")
        holder.tryStart()
        holder.finish(result("op-2"))
        val vm = CopyProgressViewModel(holder)

        vm.effects.test {
            advanceUntilIdle()
            assertEquals(CopyProgressEffect.ShowSummary("op-2"), awaitItem())
        }
    }
}
