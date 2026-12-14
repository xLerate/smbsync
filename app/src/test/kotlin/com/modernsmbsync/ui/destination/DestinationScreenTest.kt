package com.modernsmbsync.ui.destination

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.filter.FilterError
import com.modernsmbsync.domain.filter.TimeRangeKind
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.pattern.PatternError
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DestinationScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<DestinationEvent>()

    private fun show(state: DestinationUiState) = compose.setContent {
        DestinationScreen(state = state, onEvent = { events += it }, folderChooser = { Text("browser stub") })
    }

    private val ready = DestinationUiState(
        share = ShareUi("\\\\NAS\\photos", "ronald"),
        folder = FolderUi.Selected("Handy"),
        pattern = PatternUiState(
            text = "Photos/{year}/{month}",
            selectionStart = 21,
            selectionEnd = 21,
            preview = PatternPreview.Ready("\\\\NAS\\photos\\Handy\\Photos\\2025\\03\\IMG_4711.jpg"),
        ),
        filter = FilterUi(),
    )

    @Test
    fun withoutAShareTheOtherSectionsAskForAShareFirst() {
        show(DestinationUiState())

        compose.onNodeWithTag("dest_share").assertTextContains("Not set")
        for (name in listOf("folder", "pattern", "filter")) {
            compose.onNodeWithTag("dest_section_disabled_$name", useUnmergedTree = true)
                .performScrollTo()
                .assertTextEquals("Choose a share first")
        }
        compose.onNodeWithTag("pattern_field").assertDoesNotExist()
        compose.onNodeWithTag("filter_all_types").assertDoesNotExist()

        compose.onNodeWithTag("dest_share").performClick()
        assertEquals(listOf<DestinationEvent>(DestinationEvent.OpenShare), events)
    }

    @Test
    fun showsShareAndFolderAndTheyOpenTheirEditors() {
        show(ready)

        compose.onNodeWithTag("dest_share").assertTextContains("\\\\NAS\\photos · ronald")
        compose.onNodeWithTag("dest_folder").assertTextContains("/Handy")
        compose.onNodeWithTag("dest_section_disabled_folder").assertDoesNotExist()

        compose.onNodeWithTag("dest_share").performClick()
        compose.onNodeWithTag("dest_folder").performClick()
        assertEquals(listOf(DestinationEvent.OpenShare, DestinationEvent.OpenFolderChooser), events)
    }

    @Test
    fun aFolderThatIsNotSelectedAsksToSelectOne() {
        show(ready.copy(folder = FolderUi.NotSelected))

        compose.onNodeWithTag("dest_folder").assertTextContains("Select a folder", substring = true)
    }

    @Test
    fun theShareRootIsShownAsSlash() {
        show(ready.copy(folder = FolderUi.Selected("")))

        compose.onNodeWithTag("dest_folder").assertTextContains("/")
    }

    @Test
    fun patternShowsFieldChipsPreviewAndFlattenNote() {
        show(ready)

        compose.onNodeWithTag("pattern_field").performScrollTo().assertTextContains("Photos/{year}/{month}")
        compose.onNodeWithTag("pattern_preview")
            .assertTextEquals("Example: \\\\NAS\\photos\\Handy\\Photos\\2025\\03\\IMG_4711.jpg")
        compose.onNodeWithTag("pattern_flatten_note")
            .assertTextEquals("Files are placed directly into these folders; local subfolders are not kept.")
        compose.onNodeWithTag("pattern_chip_month").performScrollTo().performClick()

        assertEquals(listOf<DestinationEvent>(DestinationEvent.InsertVariable(PatternVariable.MONTH)), events)
    }

    @Test
    fun typingEmitsTextAndCursorAndDoneCommits() {
        show(ready.copy(pattern = PatternUiState()))

        compose.onNodeWithTag("pattern_field").performScrollTo().performTextInput("A")
        compose.onNodeWithTag("pattern_field").performImeAction()

        assertEquals(DestinationEvent.PatternChanged("A", 1, 1), events.first())
        assertTrue(events.toString(), DestinationEvent.PatternCommitted in events)
    }

    @Test
    fun anInvalidPatternShowsTheError() {
        show(
            ready.copy(
                pattern = ready.pattern.copy(
                    text = "Photos/{hour}",
                    error = PatternResult.Invalid(PatternError.UnknownVariable("hour"), 7),
                    preview = PatternPreview.Hidden,
                ),
            ),
        )

        compose.onNodeWithTag("pattern_error")
            .assertTextEquals("Unknown variable {hour}. Use {year}, {month} or {day}.")
        compose.onNodeWithTag("pattern_preview").assertDoesNotExist()
    }

    @Test
    fun thePatternNoticeExplainsThatFilesAreNotMoved() {
        show(ready.copy(patternNotice = true))

        compose.onNodeWithText("Files already on the server are not moved. The next copy uses the new folders.")
            .assertExists()
        compose.onNodeWithText("OK").performClick()

        assertEquals(listOf<DestinationEvent>(DestinationEvent.NoticeDismissed), events)
    }

    @Test
    fun filterShowsTypesAndRangeAndEmitsEvents() {
        show(ready.copy(filter = FilterUi(extensions = "pdf, mp3")))

        compose.onNodeWithTag("filter_all_types").performScrollTo().assertIsOff()
        compose.onNodeWithTag("filter_kind_image").assertIsOn().assertIsEnabled()
        compose.onNodeWithTag("filter_kind_video").assertIsOn()
        compose.onNodeWithTag("filter_extensions").assertTextContains("pdf, mp3")
        compose.onNodeWithTag("filter_range_ALL").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("filter_from").assertDoesNotExist()

        compose.onNodeWithTag("filter_kind_video").performScrollTo().performClick()
        compose.onNodeWithTag("filter_all_types").performScrollTo().performClick()
        compose.onNodeWithTag("filter_range_LAST_30_DAYS").performScrollTo().performClick()

        assertEquals(
            listOf(
                DestinationEvent.ToggleKind(MediaKind.VIDEO),
                DestinationEvent.ToggleAllTypes(true),
                DestinationEvent.RangeSelected(TimeRangeKind.LAST_30_DAYS),
            ),
            events,
        )
    }

    @Test
    fun allFileTypesDisablesKindsAndExtensions() {
        show(ready.copy(filter = FilterUi(allTypes = true)))

        compose.onNodeWithTag("filter_all_types").performScrollTo().assertIsOn()
        compose.onNodeWithTag("filter_kind_image").assertIsNotEnabled()
        compose.onNodeWithTag("filter_kind_video").assertIsNotEnabled()
        compose.onNodeWithTag("filter_extensions").assertIsNotEnabled()
    }

    @Test
    fun extensionsAreCommittedWithDone() {
        show(ready)

        compose.onNodeWithTag("filter_extensions").performScrollTo().performTextInput("pdf")
        compose.onNodeWithTag("filter_extensions").performImeAction()

        assertEquals(DestinationEvent.ExtensionsChanged("pdf"), events.first())
        assertTrue(events.toString(), DestinationEvent.ExtensionsCommitted in events)
    }

    @Test
    fun customRangeShowsBothDates() {
        show(
            ready.copy(
                filter = FilterUi(
                    range = TimeRangeKind.CUSTOM,
                    from = LocalDate.of(2025, 1, 1),
                    to = LocalDate.of(2025, 3, 31),
                ),
            ),
        )

        compose.onNodeWithTag("filter_from").performScrollTo().assertTextContains("2025-01-01", substring = true)
        compose.onNodeWithTag("filter_to").performScrollTo().assertTextContains("2025-03-31", substring = true)
    }

    @Test
    fun filterErrorsAreShownAsWireframed() {
        fun assertError(expected: String) =
            compose.onNodeWithTag("filter_error").performScrollTo().assertTextEquals(expected)
        var state by mutableStateOf(ready.copy(filter = FilterUi(kinds = emptySet(), error = FilterError.NoType)))
        compose.setContent { DestinationScreen(state = state, onEvent = {}) }
        assertError("Select at least one file type")

        state = ready.copy(filter = FilterUi(extensions = "pdf, a/b", error = FilterError.InvalidExtension("a/b")))
        assertError("\"a/b\" is not a valid extension")

        state = ready.copy(filter = FilterUi(range = TimeRangeKind.CUSTOM, error = FilterError.RangeOrder))
        assertError("Start date is after end date")
    }

    @Test
    fun theFolderChooserShowsTitleShareAndBrowserAndCloses() {
        show(ready.copy(chooserOpen = true))

        compose.onNodeWithTag("folder_chooser").assertExists()
        compose.onNodeWithText("Choose root folder").assertExists()
        compose.onNodeWithText("browser stub").assertExists()
        compose.onNodeWithTag("folder_chooser_close").performClick()

        assertEquals(listOf<DestinationEvent>(DestinationEvent.CloseFolderChooser), events)
    }
}
