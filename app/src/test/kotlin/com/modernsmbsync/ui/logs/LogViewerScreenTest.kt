package com.modernsmbsync.ui.logs

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.LogSeverity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LogViewerScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<LogViewerEvent>()
    private val rows = listOf(
        LogRow(1, LogSeverity.WARNING, "22:13:20", "2024/b.jpg", "Retrying upload"),
        LogRow(2, LogSeverity.CRITICAL, "22:13:21", null, "Server disk full"),
    )

    private fun show(state: LogViewerUiState) = compose.setContent {
        LogViewerScreen(state, onEvent = { events += it }, onNavigateUp = {})
    }

    @Test
    fun rowsShowSeverityLabelTimePathAndMessage() {
        show(LogViewerUiState(entries = rows))

        compose.onNodeWithTag("log_severity_1", useUnmergedTree = true).assertTextEquals("Warning")
        compose.onNodeWithText("22:13:20").assertExists()
        compose.onNodeWithText("2024/b.jpg").assertExists()
        compose.onNodeWithText("Retrying upload").assertExists()
        compose.onNodeWithText("Server disk full").assertExists()
    }

    @Test
    fun filterChipsToggleSeverities() {
        show(LogViewerUiState(entries = rows))

        compose.onNodeWithTag("log_filter_INFO").performClick()

        assertEquals(listOf<LogViewerEvent>(LogViewerEvent.ToggleSeverity(LogSeverity.INFO)), events)
    }

    @Test
    fun emptyListWithDefaultFilterExplainsHowToSeeInfoEntries() {
        show(LogViewerUiState())

        compose.onNodeWithText("No warnings or errors. Turn on Info to see all entries.").assertExists()
    }

    @Test
    fun exportButtonSendsTheEvent() {
        show(LogViewerUiState(entries = rows))

        compose.onNodeWithContentDescription("Export log").performClick()

        assertEquals(listOf<LogViewerEvent>(LogViewerEvent.Export), events)
    }

    @Test
    fun exportResultIsShownAsASnackbar() {
        show(LogViewerUiState(exportMessage = R.string.logs_export_done))

        compose.waitUntil { compose.onAllNodesWithText("Log exported").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(timeoutMillis = 10_000) { LogViewerEvent.MessageShown in events }
    }
}
