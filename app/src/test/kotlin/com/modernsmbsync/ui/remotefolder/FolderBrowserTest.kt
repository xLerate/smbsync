package com.modernsmbsync.ui.remotefolder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FolderBrowserTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<RemoteFolderEvent>()

    private fun show(state: RemoteFolderUiState) = compose.setContent {
        FolderBrowser(state = state, onEvent = { events += it })
    }

    private val inB = RemoteFolderUiState("public", "a/b", Listing.Folders(listOf(RemoteFolder("a/b/c", "c"))))

    @Test
    fun foldersBreadcrumbUpAndSelectEmitEvents() {
        show(inB)

        compose.onNodeWithText("c").performClick()
        compose.onNodeWithText("public").performClick()
        compose.onNodeWithContentDescription("Parent folder").performClick()
        compose.onNodeWithText("Select this folder").performClick()

        assertEquals(
            listOf(
                RemoteFolderEvent.Open(RemoteFolder("a/b/c", "c")),
                RemoteFolderEvent.NavigateTo(""),
                RemoteFolderEvent.Up,
                RemoteFolderEvent.Select,
            ),
            events,
        )
        compose.onNodeWithText("a").assertExists()
        compose.onNodeWithText("b").assertExists()
    }

    @Test
    fun upIsDisabledAtTheShareRoot() {
        show(inB.copy(path = ""))

        compose.onNodeWithContentDescription("Parent folder").assertIsNotEnabled()
    }

    @Test
    fun loadingAndEmptyStatesRender() {
        var state by mutableStateOf(inB.copy(listing = Listing.Loading))
        compose.setContent { FolderBrowser(state = state, onEvent = {}) }
        compose.onNodeWithTag("remote_loading").assertExists()

        state = inB.copy(listing = Listing.Empty)
        compose.onNodeWithText("No subfolders here").assertExists()
    }

    @Test
    fun errorShowsTheMessageAndRetry() {
        show(inB.copy(listing = Listing.Error(SmbErrorType.TIMEOUT)))

        compose.onNodeWithText("The server did not respond in time").assertExists()
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("Select this folder").assertIsNotEnabled()

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.Retry), events)
    }

    @Test
    fun theHeaderShowsTheShare() {
        show(inB.copy(host = "nas"))

        compose.onNodeWithText("Folders on \\\\nas\\public").assertExists()
    }

    @Test
    fun anUnselectedFolderShowsTheHint() {
        show(inB.copy(host = "nas", needsSelection = true))

        compose.onNodeWithText("Select a folder for the copy").assertExists()
    }

    @Test
    fun newFolderOpensTheDialogAndEmitsTheName() {
        show(inB.copy(newFolder = NewFolderUi(name = "")))

        compose.onNodeWithTag("folder_new_name").performTextInput("2026")
        compose.onNodeWithTag("folder_new_error").assertDoesNotExist()

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.NewFolderNameChanged("2026")), events)
    }

    @Test
    fun invalidNewFolderNameShowsTheErrorAndDisablesCreate() {
        show(inB.copy(newFolder = NewFolderUi(name = "a/b", invalidName = true)))

        compose.onNodeWithTag("folder_new_error").assertExists()
        compose.onNodeWithText("Create").assertIsNotEnabled()
    }

    @Test
    fun newFolderButtonIsAccessible() {
        show(inB)

        compose.onNodeWithTag("folder_new").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.NewFolder), events)
    }
}
