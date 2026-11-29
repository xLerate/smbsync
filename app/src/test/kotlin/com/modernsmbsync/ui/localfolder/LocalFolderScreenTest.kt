package com.modernsmbsync.ui.localfolder

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalFolderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<LocalFolderEvent>()

    private fun show(state: LocalFolderUiState) = compose.setContent {
        LocalFolderScreen(state = state, onEvent = { events += it })
    }

    @Test
    fun selectedShowsPathAndRecursiveCount() {
        show(LocalFolderUiState.Selected("Internal storage/DCIM", fileCount = 3, totalSizeBytes = 1_234))

        compose.onNodeWithTag("local_path").assertTextEquals("Internal storage/DCIM")
        compose.onNodeWithTag("local_count").assertTextEquals("3 files")
    }

    @Test
    fun loadingShowsProgress() {
        show(LocalFolderUiState.Loading)

        compose.onNodeWithTag("local_loading").assertExists()
    }

    @Test
    fun permissionNeededExplainsAndRetries() {
        show(LocalFolderUiState.PermissionNeeded)

        compose.onNodeWithText("No folder access was granted", substring = true).assertExists()
        compose.onNodeWithText("Retry").performClick()

        assertEquals(listOf(LocalFolderEvent.Retry), events)
    }

    @Test
    fun accessRemovedIsExplained() {
        show(LocalFolderUiState.NotSelected(NotSelectedReason.ACCESS_REMOVED))

        compose.onNodeWithText("Folder access was removed", substring = true).assertExists()
    }

    @Test
    fun selectFolderPicks() {
        show(LocalFolderUiState.NotSelected())

        compose.onNodeWithText("Select folder").performClick()

        assertEquals(listOf(LocalFolderEvent.PickFolder), events)
    }
}
