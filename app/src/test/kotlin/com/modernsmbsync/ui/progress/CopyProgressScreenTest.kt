package com.modernsmbsync.ui.progress

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.copy.RunCommand
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CopyProgressScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val copying = CopyProgress(
        operationId = "op",
        phase = CopyPhase.COPYING,
        currentFile = "2024/b.jpg",
        processedFiles = 3,
        totalFiles = 10,
        bytesTransferred = 1_048_576,
        totalBytes = 10_485_760,
        bytesPerSecond = 524_288,
        etaSeconds = 240,
        retryAttempt = 0,
    )

    private val events = mutableListOf<CopyProgressEvent>()

    private fun show(progress: CopyProgress?) = show(CopyProgressUiState(progress))

    private fun show(state: CopyProgressUiState) = compose.setContent {
        CopyProgressScreen(state, onEvent = { events += it }, onNavigateUp = {})
    }

    @Test
    fun showsAllProgressDetails() {
        show(copying)

        compose.onNodeWithText("Copying files").assertExists()
        compose.onNodeWithText("2024/b.jpg").assertExists()
        compose.onNodeWithText("3/10 files").assertExists()
        compose.onNodeWithText("10%").assertExists()
        compose.onNodeWithText("1.0 MB of 10.0 MB").assertExists()
        compose.onNodeWithText("512.0 KB/s").assertExists()
        compose.onNodeWithText("about 4 min left").assertExists()
    }

    @Test
    fun longEtasShowHoursAndMinutes() {
        show(copying.copy(etaSeconds = 3_900))

        compose.onNodeWithText("about 1 h 5 min left").assertExists()
    }

    @Test
    fun anUnknownEtaIsCalculating() {
        show(copying.copy(etaSeconds = null))

        compose.onNodeWithText("Calculating…").assertExists()
    }

    @Test
    fun showsTheWaitingForNetworkState() {
        show(copying.copy(phase = CopyPhase.WAITING_FOR_NETWORK))

        compose.onNodeWithText("Waiting for network…").assertExists()
    }

    @Test
    fun showsStartingBeforeTheFirstUpdateAndHasNoCancel() {
        show(null)

        compose.onNodeWithText("Starting copy…").assertExists()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun showsTheReadingDatesPhaseWithCounts() {
        show(copying.copy(phase = CopyPhase.READING_DATES, processedFiles = 812, totalFiles = 1_248, totalBytes = 0))

        compose.onNodeWithText("Reading photo dates… (812 / 1248)").assertExists()
    }

    @Test
    fun datesReadOnlyForTheTimeFilterAreCalledChecking() {
        show(
            copying.copy(
                phase = CopyPhase.READING_DATES,
                processedFiles = 5,
                totalFiles = 9,
                datesForFilterOnly = true,
            ),
        )

        compose.onNodeWithText("Checking file dates… (5 / 9)").assertExists()
    }

    @Test
    fun aRunningCopyOffersPauseAndStop() {
        show(copying)

        compose.onNodeWithTag("progress_pause").performClick()
        compose.onNodeWithTag("progress_stop").performClick()
        compose.onNodeWithTag("progress_resume").assertDoesNotExist()

        assertEquals(listOf(CopyProgressEvent.Pause, CopyProgressEvent.Stop), events)
    }

    @Test
    fun aPausedCopyShowsPausedOffersResumeAndHidesSpeedAndEta() {
        show(CopyProgressUiState(copying.copy(phase = CopyPhase.PAUSED), command = RunCommand.PAUSE))

        compose.onNodeWithText("Paused").assertExists()
        compose.onNodeWithText("512.0 KB/s").assertDoesNotExist()
        compose.onNodeWithText("about 4 min left").assertDoesNotExist()
        compose.onNodeWithTag("progress_pause").assertDoesNotExist()
        compose.onNodeWithTag("progress_resume").performClick()

        assertEquals(listOf<CopyProgressEvent>(CopyProgressEvent.Resume), events)
    }

    @Test
    fun pausingDoesNotMoveTheButtons() {
        var state by mutableStateOf(CopyProgressUiState(copying))
        compose.setContent { CopyProgressScreen(state, onEvent = {}, onNavigateUp = {}) }
        val running = compose.onNodeWithTag("progress_stop").getBoundsInRoot().top

        state = CopyProgressUiState(copying.copy(phase = CopyPhase.PAUSED), command = RunCommand.PAUSE)

        assertEquals(running, compose.onNodeWithTag("progress_stop").getBoundsInRoot().top)
    }

    @Test
    fun stopConfirmationExplainsThatCopiedFilesStay() {
        show(CopyProgressUiState(copying, confirmStop = true))

        compose.onNodeWithText("Stop copy?").assertExists()
        compose.onNodeWithText("Files already copied stay on the server.").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag("stop_confirm").performClick()

        assertEquals(listOf(CopyProgressEvent.StopDismissed, CopyProgressEvent.StopConfirmed), events)
    }

    @Test
    fun noControlsWhileStartingOrAfterStop() {
        show(CopyProgressUiState(copying, command = RunCommand.STOP))

        compose.onNodeWithTag("progress_pause").assertDoesNotExist()
        compose.onNodeWithTag("progress_stop").assertDoesNotExist()
    }
}
