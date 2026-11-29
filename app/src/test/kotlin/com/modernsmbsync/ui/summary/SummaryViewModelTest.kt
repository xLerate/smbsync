package com.modernsmbsync.ui.summary

import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SummaryViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val operations = FakeOperationRepository()
    private val done = CopyOperation("op-1", 1_000, 61_000, OperationStatus.COMPLETED, "s", "d", 3, 30, 2, 1, 0, 20)

    @Test
    fun loadsTheOperation() = runTest {
        operations.start(done)
        val vm = SummaryViewModel("op-1", operations)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(SummaryUiState.Loaded(done), vm.uiState.value)
    }

    @Test
    fun anUnknownOperationIsNotFound() = runTest {
        val vm = SummaryViewModel("missing", operations)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(SummaryUiState.NotFound, vm.uiState.value)
    }
}
