package com.modernsmbsync.ui.summary

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SummaryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val routes = mutableListOf<String>()
    private val done = CopyOperation(
        id = "op-1",
        startedAtEpochMs = 1_000,
        finishedAtEpochMs = 181_000,
        status = OperationStatus.COMPLETED,
        sourceDisplayPath = "Internal storage/Pictures",
        targetDisplayPath = "\\\\nas\\share",
        totalFiles = 10,
        totalBytes = 3_145_728,
        copiedFiles = 7,
        skippedFiles = 2,
        failedFiles = 1,
        bytesTransferred = 2_097_152,
    )

    private fun show(operation: CopyOperation) = compose.setContent {
        SummaryScreen(SummaryUiState.Loaded(operation), onNavigate = { routes += it }, onNavigateUp = {})
    }

    @Test
    fun showsCountsBytesAndDuration() {
        show(done)

        compose.onNodeWithTag("summary_copied", useUnmergedTree = true).assertTextEquals("7")
        compose.onNodeWithTag("summary_skipped", useUnmergedTree = true).assertTextEquals("2")
        compose.onNodeWithTag("summary_failed", useUnmergedTree = true).assertTextEquals("1")
        compose.onNodeWithTag("summary_transferred", useUnmergedTree = true).assertTextEquals("2.0 MB")
        compose.onNodeWithTag("summary_duration", useUnmergedTree = true).assertTextEquals("3 min")
    }

    @Test
    fun filteredFilesAreShownOnlyWhenThereAreSome() {
        var operation by mutableStateOf(done)
        compose.setContent {
            SummaryScreen(SummaryUiState.Loaded(operation), onNavigate = {}, onNavigateUp = {})
        }
        compose.onNodeWithTag("summary_filtered", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Filtered out").assertDoesNotExist()

        operation = done.copy(filteredFiles = 37)

        compose.onNodeWithTag("summary_filtered", useUnmergedTree = true).assertTextEquals("37")
        compose.onNodeWithText("Filtered out").assertExists()
    }

    @Test
    fun eachEndStateHasItsOwnStatusText() {
        val expected = mapOf(
            OperationStatus.COMPLETED to "Copy complete",
            OperationStatus.COMPLETED_WITH_ERRORS to "Completed with errors",
            OperationStatus.STOPPED_DISK_FULL to "Stopped: remote share is full",
            OperationStatus.INTERRUPTED to "Copy was interrupted",
        )
        var status by mutableStateOf(OperationStatus.COMPLETED)
        compose.setContent {
            SummaryScreen(SummaryUiState.Loaded(done.copy(status = status)), onNavigate = {}, onNavigateUp = {})
        }

        for ((s, text) in expected) {
            status = s
            compose.onNodeWithTag("summary_status", useUnmergedTree = true).assertTextEquals(text)
        }
    }

    @Test
    fun viewLogsOpensTheLog() {
        show(done)

        compose.onNodeWithText("View logs").performClick()

        assertEquals(listOf(Routes.logs("op-1")), routes)
    }
}
