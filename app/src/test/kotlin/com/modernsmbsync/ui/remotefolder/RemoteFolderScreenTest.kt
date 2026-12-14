package com.modernsmbsync.ui.remotefolder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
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
import com.modernsmbsync.domain.pattern.PatternError
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RemoteFolderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<RemoteFolderEvent>()

    private var changeClicks = 0

    private fun show(state: RemoteFolderUiState) = compose.setContent {
        RemoteFolderScreen(state = state, onEvent = { events += it }, onChangeServer = { changeClicks++ })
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
        compose.setContent { RemoteFolderScreen(state = state, onEvent = {}) }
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
    fun theHeaderShowsTheShareAndChangeOpensTheServerForm() {
        show(inB.copy(host = "nas"))

        compose.onNodeWithText("Folders on \\\\nas\\public").assertExists()
        compose.onNodeWithTag("remote_change_server").performClick()

        assertEquals(1, changeClicks)
    }

    @Test
    fun anUnselectedFolderShowsTheHint() {
        show(inB.copy(host = "nas", needsSelection = true))

        compose.onNodeWithText("Select a folder for the copy").assertExists()
    }

    private val withPattern = inB.copy(
        pattern = PatternUiState(
            text = "Photos/{year}/{month}",
            selectionStart = 21,
            selectionEnd = 21,
            expanded = true,
            preview = PatternPreview.Ready("\\\\NAS\\photos\\Photos\\2025\\03\\IMG_4711.jpg"),
        ),
    )

    @Test
    fun collapsedPatternSectionExpandsOnTap() {
        show(inB)

        compose.onNodeWithTag("pattern_field").assertDoesNotExist()
        compose.onNodeWithText("Sort into subfolders (optional)").performClick()

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.TogglePattern), events)
    }

    @Test
    fun expandedPatternShowsFieldChipsPreviewAndFlattenNote() {
        show(withPattern)

        compose.onNodeWithTag("pattern_field").assertTextContains("Photos/{year}/{month}")
        compose.onNodeWithTag("pattern_preview")
            .assertTextEquals("Example: \\\\NAS\\photos\\Photos\\2025\\03\\IMG_4711.jpg")
        compose.onNodeWithTag("pattern_flatten_note")
            .assertTextEquals("Files are placed directly into these folders; local subfolders are not kept.")
        compose.onNodeWithTag("pattern_error").assertDoesNotExist()

        compose.onNodeWithTag("pattern_chip_month").performClick()
        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.InsertVariable(PatternVariable.MONTH)), events)
    }

    @Test
    fun typingEmitsTextAndCursor() {
        show(withPattern.copy(pattern = withPattern.pattern.copy(text = "", selectionStart = 0, selectionEnd = 0)))

        compose.onNodeWithTag("pattern_field").performTextInput("A")

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.PatternChanged("A", 1, 1)), events)
    }

    @Test
    fun previewShowsAnEllipsisWhileLoading() {
        show(withPattern.copy(pattern = withPattern.pattern.copy(preview = PatternPreview.Loading)))

        compose.onNodeWithTag("pattern_preview").assertTextEquals("Example: …")
    }

    @Test
    fun invalidPatternShowsTheErrorAndDisablesSelect() {
        show(
            withPattern.copy(
                pattern = withPattern.pattern.copy(
                    text = "Photos/{hour}",
                    error = PatternResult.Invalid(PatternError.UnknownVariable("hour"), 7),
                    preview = PatternPreview.Hidden,
                ),
            ),
        )

        compose.onNodeWithTag(
            "pattern_error",
        ).assertTextEquals("Unknown variable {hour}. Use {year}, {month} or {day}.")
        compose.onNodeWithTag("pattern_preview").assertDoesNotExist()
        compose.onNodeWithText("Select this folder").assertIsNotEnabled()
    }

    @Test
    fun patternWithoutVariablesHasNoFlattenNote() {
        show(withPattern.copy(pattern = withPattern.pattern.copy(text = "Backup")))

        compose.onNodeWithTag("pattern_flatten_note").assertDoesNotExist()
    }

    @Test
    fun changeDialogExplainsThatFilesAreNotMoved() {
        show(withPattern.copy(pattern = withPattern.pattern.copy(showChangeDialog = true)))

        compose.onNodeWithText("Files already on the server are not moved. The next copy uses the new folders.")
            .assertExists()
        compose.onNodeWithText("OK").performClick()

        assertEquals(listOf<RemoteFolderEvent>(RemoteFolderEvent.ConfirmPatternChange), events)
    }

    @Test
    fun changeAndPatternToggleAreAccessible() {
        show(inB.copy(host = "nas"))

        compose.onNodeWithTag("remote_change_server").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("pattern_toggle")
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
    }
}
