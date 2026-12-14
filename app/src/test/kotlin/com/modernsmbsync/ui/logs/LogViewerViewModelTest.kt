package com.modernsmbsync.ui.logs

import app.cash.turbine.test
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import com.modernsmbsync.fakes.FakeClock
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class LogViewerViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    // 2023-11-14T22:13:20Z
    private val clock = FakeClock(1_700_000_000_000L)
    private val logs = FakeLogRepository()
    private val output = ByteArrayOutputStream()
    private val opened = mutableListOf<String>()

    private fun entry(severity: LogSeverity, offsetMs: Long, path: String?) = OperationLogEntry(
        0,
        "op-1",
        clock.nowEpochMs + offsetMs,
        severity,
        LogAction.COPIED,
        path,
        "${severity.name} message",
    )

    private suspend fun TestScope.viewModel(): LogViewerViewModel {
        logs.append(
            listOf(
                entry(LogSeverity.INFO, 0, "a.jpg"),
                entry(LogSeverity.WARNING, 1_000, "b.jpg"),
                entry(LogSeverity.ERROR, 2_000, "c.jpg"),
                entry(LogSeverity.CRITICAL, 3_000, null),
            ),
        )
        val vm = LogViewerViewModel(
            "op-1",
            logs,
            clock,
            openOutput = {
                opened += it
                output
            },
            zone = ZoneOffset.UTC,
            ioDispatcher = mainRule.dispatcher,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    private fun TestScope.send(vm: LogViewerViewModel, event: LogViewerEvent) {
        vm.onEvent(event)
        advanceUntilIdle()
    }

    @Test
    fun warningsAndErrorsAreSelectedByDefaultNewestFirstWithFormattedRows() = runTest {
        val vm = viewModel()

        assertEquals(setOf(LogSeverity.WARNING, LogSeverity.ERROR, LogSeverity.CRITICAL), vm.uiState.value.selected)
        assertEquals(
            listOf(LogSeverity.CRITICAL, LogSeverity.ERROR, LogSeverity.WARNING),
            vm.uiState.value.entries.map { it.severity },
        )
        assertEquals(
            LogRow(2, LogSeverity.WARNING, "22:13:21", "b.jpg", "WARNING message"),
            vm.uiState.value.entries.last(),
        )
    }

    @Test
    fun togglingASeverityFiltersTheList() = runTest {
        val vm = viewModel()

        send(vm, LogViewerEvent.ToggleSeverity(LogSeverity.WARNING))

        assertEquals(setOf(LogSeverity.ERROR, LogSeverity.CRITICAL), vm.uiState.value.selected)
        assertEquals(listOf(LogSeverity.CRITICAL, LogSeverity.ERROR), vm.uiState.value.entries.map { it.severity })

        send(vm, LogViewerEvent.ToggleSeverity(LogSeverity.INFO))

        assertEquals(3, vm.uiState.value.entries.size)
        assertEquals("a.jpg", vm.uiState.value.entries.last().path)
    }

    @Test
    fun exportAsksForAFileNamedAfterTheCurrentTime() = runTest {
        val vm = viewModel()

        vm.effects.test {
            send(vm, LogViewerEvent.Export)

            assertEquals(LogViewerEffect.ChooseExportFile("smbsync-log-20231114-2213.txt"), awaitItem())
        }
    }

    @Test
    fun exportWritesTheLogAndReportsSuccess() = runTest {
        val vm = viewModel()

        send(vm, LogViewerEvent.ExportTo("content://docs/log.txt"))

        assertEquals(listOf("content://docs/log.txt"), opened)
        assertEquals(4, output.toString(Charsets.UTF_8).lines().count { it.isNotBlank() })
        assertEquals(R.string.logs_export_done, vm.uiState.value.exportMessage)

        send(vm, LogViewerEvent.MessageShown)
        assertNull(vm.uiState.value.exportMessage)
    }

    @Test
    fun aFailedExportReportsFailure() = runTest {
        logs.failExport = true
        val vm = viewModel()

        send(vm, LogViewerEvent.ExportTo("content://docs/log.txt"))

        assertEquals(R.string.logs_export_failed, vm.uiState.value.exportMessage)
    }

    @Test
    fun aCancelledPickerExportsNothing() = runTest {
        val vm = viewModel()

        send(vm, LogViewerEvent.ExportTo(null))

        assertEquals(emptyList<String>(), opened)
        assertNull(vm.uiState.value.exportMessage)
    }
}
