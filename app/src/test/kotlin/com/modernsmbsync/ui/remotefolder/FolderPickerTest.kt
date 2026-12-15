package com.modernsmbsync.ui.remotefolder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
class FolderPickerTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<RemoteFolderEvent>()

    private var backs = 0

    private fun show(state: RemoteFolderUiState) = compose.setContent {
        FolderPicker(state = state, onEvent = { events += it }, onBack = { backs++ })
    }

    private val inB = RemoteFolderUiState(
        "public",
        "a/b",
        Listing.Folders(listOf(RemoteFolder("a/b/c", "c"))),
        host = "nas",
    )

    @Test
    fun foldersBreadcrumbUpAndSelectEmitEvents() {
        show(inB)

        compose.onNodeWithTag("folder_item_c").performClick()
        compose.onNodeWithText("\\\\nas\\public").performClick()
        compose.onNodeWithContentDescription("Parent folder").performClick()
        compose.onNodeWithTag("folder_select").assertTextEquals("Use this folder").performClick()
        compose.onNodeWithTag("picker_refresh").performClick()
        compose.onNodeWithTag("nav_back").performClick()

        assertEquals(
            listOf(
                RemoteFolderEvent.Open(RemoteFolder("a/b/c", "c")),
                RemoteFolderEvent.NavigateTo(""),
                RemoteFolderEvent.Up,
                RemoteFolderEvent.Select,
                RemoteFolderEvent.Retry,
            ),
            events,
        )
        assertEquals(1, backs)
        compose.onNodeWithText("a").assertExists()
        compose.onNodeWithText("b").assertExists()
    }

    @Test
    fun theCurrentFolderIsPlainEnabledTextAndSeparatorsAreSilent() {
        show(inB)

        compose.onNodeWithText("b").assertIsEnabled().assert(hasNoClickAction())
        compose.onNodeWithText("a").assertHasClickAction()
        compose.onAllNodesWithText("›").assertCountEquals(0)
    }

    @Test
    fun upIsDisabledAtTheShareRoot() {
        show(inB.copy(path = ""))

        compose.onNodeWithContentDescription("Parent folder").assertIsNotEnabled()
    }

    @Test
    fun loadingAndEmptyStatesRender() {
        var state by mutableStateOf(inB.copy(listing = Listing.Loading))
        compose.setContent { FolderPicker(state = state, onEvent = {}, onBack = {}) }
        compose.onNodeWithTag("picker_status").assertTextContains("Loading folders", substring = true)

        state = inB.copy(listing = Listing.Empty)
        compose.onNodeWithText("No subfolders here").assertExists()
    }

    @Test
    fun errorShowsTheMessageAndRetry() {
        show(inB.copy(listing = Listing.Error(SmbErrorType.TIMEOUT)))

        compose.onNodeWithText("The server did not respond in time").assertExists()
        compose.onNodeWithTag("picker_retry").performClick()
        compose.onNodeWithTag("folder_select").assertIsNotEnabled()

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.Retry), events)
    }

    @Test
    fun anUnselectedFolderShowsTheHint() {
        show(inB.copy(needsSelection = true))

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
