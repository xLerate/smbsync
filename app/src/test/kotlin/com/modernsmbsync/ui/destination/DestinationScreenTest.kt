package com.modernsmbsync.ui.destination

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
import com.modernsmbsync.domain.filter.FileFilter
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

    private var leftEditor = 0

    private fun show(state: DestinationUiState) = compose.setContent {
        DestinationScreen(state = state, onEvent = { events += it })
    }

    private fun showPattern(state: DestinationUiState) = compose.setContent {
        PatternEditorScreen(state = state, onEvent = { events += it }, onNavigateUp = { leftEditor++ })
    }

    private fun showFilter(state: DestinationUiState) = compose.setContent {
        FilterEditorScreen(state = state, onEvent = { events += it }, onNavigateUp = { leftEditor++ })
    }

    private val ready = DestinationUiState(
        share = ShareUi("\\\\NAS\\photos", "ronald"),
        folder = FolderUi.Selected("Handy"),
        savedPattern = "Photos/{year}/{month}",
        savedFilter = FileFilter.NEW_SETUP_DEFAULT,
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
            compose.onNodeWithTag("dest_${name}_disabled", useUnmergedTree = true)
                .assertTextEquals("Choose a share first")
            compose.onNodeWithTag("dest_$name").assertIsNotEnabled().performClick()
        }

        compose.onNodeWithTag("dest_share").performClick()
        assertEquals(listOf<DestinationEvent>(DestinationEvent.OpenShare), events)
    }

    @Test
    fun everyRowShowsItsValueAndOpensItsScreen() {
        show(ready)

        compose.onNodeWithTag("dest_share").assertTextContains("\\\\NAS\\photos · ronald")
        compose.onNodeWithTag("dest_folder").assertTextContains("/Handy")
        compose.onNodeWithTag("dest_pattern").assertTextContains("Photos/{year}/{month}")
        compose.onNodeWithTag("dest_filter").assertTextContains("Images, Videos · All time")
        compose.onNodeWithTag("dest_folder_disabled", useUnmergedTree = true).assertDoesNotExist()

        for (row in listOf("share", "folder", "pattern", "filter")) compose.onNodeWithTag("dest_$row").performClick()
        assertEquals(
            listOf(
                DestinationEvent.OpenShare,
                DestinationEvent.OpenFolder,
                DestinationEvent.OpenPattern,
                DestinationEvent.OpenFilter,
            ),
            events,
        )
    }

    @Test
    fun withoutPatternAndFilterTheHubSaysSo() {
        show(ready.copy(savedPattern = "", savedFilter = FileFilter.ALL))

        compose.onNodeWithTag("dest_pattern").assertTextContains("None")
        compose.onNodeWithTag("dest_filter").assertTextContains("All file types · All time")
    }

    @Test
    fun savedShowsASnackbarOnce() {
        show(ready.copy(savedMessage = true))

        compose.onNodeWithText("Saved").assertExists()
        assertEquals(listOf<DestinationEvent>(DestinationEvent.SavedMessageShown), events)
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
        showPattern(ready)

        compose.onNodeWithTag("pattern_field").performScrollTo().assertTextContains("Photos/{year}/{month}")
        compose.onNodeWithTag("pattern_preview")
            .assertTextEquals("Example: \\\\NAS\\photos\\Handy\\Photos\\2025\\03\\IMG_4711.jpg")
        compose.onNodeWithTag("pattern_flatten_note")
            .assertTextEquals("Files are placed directly into these folders; local subfolders are not kept.")
        compose.onNodeWithTag("pattern_chip_month").performScrollTo().performClick()

        assertEquals(listOf<DestinationEvent>(DestinationEvent.InsertVariable(PatternVariable.MONTH)), events)
    }

    @Test
    fun typingEmitsTextAndCursor() {
        showPattern(ready.copy(pattern = PatternUiState()))

        compose.onNodeWithTag("pattern_field").performTextInput("A")

        assertEquals(listOf<DestinationEvent>(DestinationEvent.PatternChanged("A", 1, 1)), events)
    }

    @Test
    fun saveIsEnabledOnlyForAValidChange() {
        var state by mutableStateOf(ready.copy(pattern = PatternUiState(text = "Photos/{year}/{month}")))
        compose.setContent { PatternEditorScreen(state = state, onEvent = { events += it }) }
        compose.onNodeWithTag("editor_save").assertIsNotEnabled()

        state = ready.copy(pattern = PatternUiState(text = "Photos/{year}"))
        compose.onNodeWithTag("editor_save").assertIsEnabled().performClick()
        assertEquals(listOf<DestinationEvent>(DestinationEvent.SavePattern), events)

        state = ready.copy(
            pattern = PatternUiState(
                text = "Photos/{hour}",
                error = PatternResult.Invalid(PatternError.UnknownVariable("hour"), 7),
            ),
        )
        compose.onNodeWithTag("editor_save").assertIsNotEnabled()
    }

    @Test
    fun leavingWithChangesAsksToDiscard() {
        showPattern(ready.copy(pattern = PatternUiState(text = "Other")))

        compose.onNodeWithTag("nav_back").performClick()
        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithTag("discard_cancel").performClick()
        compose.onNodeWithTag("discard_dialog").assertDoesNotExist()
        assertEquals(0, leftEditor)

        compose.onNodeWithTag("nav_back").performClick()
        compose.onNodeWithTag("discard_confirm").performClick()
        assertEquals(1, leftEditor)
        assertTrue(events.none { it == DestinationEvent.SavePattern })
    }

    @Test
    fun leavingWithoutChangesDoesNotAsk() {
        showFilter(ready.copy(filter = FilterUi.of(FileFilter.NEW_SETUP_DEFAULT)))

        compose.onNodeWithTag("nav_back").performClick()

        compose.onNodeWithTag("discard_dialog").assertDoesNotExist()
        assertEquals(1, leftEditor)
    }

    @Test
    fun anInvalidPatternShowsTheError() {
        showPattern(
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
        showPattern(ready.copy(patternNotice = true))

        compose.onNodeWithText("Files already on the server are not moved. The next copy uses the new folders.")
            .assertExists()
        compose.onNodeWithText("OK").performClick()

        assertEquals(listOf<DestinationEvent>(DestinationEvent.NoticeDismissed), events)
    }

    @Test
    fun filterShowsTypesAndRangeAndEmitsEvents() {
        showFilter(ready.copy(filter = FilterUi(extensions = "pdf, mp3")))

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
        showFilter(ready.copy(filter = FilterUi(allTypes = true)))

        compose.onNodeWithTag("filter_all_types").performScrollTo().assertIsOn()
        compose.onNodeWithTag("filter_kind_image").assertIsNotEnabled()
        compose.onNodeWithTag("filter_kind_video").assertIsNotEnabled()
        compose.onNodeWithTag("filter_extensions").assertIsNotEnabled()
    }

    @Test
    fun extensionsAreCommittedWithDone() {
        showFilter(ready)

        compose.onNodeWithTag("filter_extensions").performScrollTo().performTextInput("pdf")
        compose.onNodeWithTag("filter_extensions").performImeAction()

        assertEquals(DestinationEvent.ExtensionsChanged("pdf"), events.first())
        assertTrue(events.toString(), DestinationEvent.ExtensionsCommitted in events)
    }

    @Test
    fun customRangeShowsBothDates() {
        showFilter(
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
        compose.setContent { FilterEditorScreen(state = state, onEvent = {}) }
        assertError("Select at least one file type")

        state = ready.copy(filter = FilterUi(extensions = "pdf, a/b", error = FilterError.InvalidExtension("a/b")))
        assertError("\"a/b\" is not a valid extension")

        state = ready.copy(filter = FilterUi(range = TimeRangeKind.CUSTOM, error = FilterError.RangeOrder))
        assertError("Start date is after end date")
        compose.onNodeWithTag("editor_save").assertIsNotEnabled()
    }

    @Test
    fun filterSaveIsEnabledForAValidChange() {
        showFilter(ready.copy(filter = FilterUi(allTypes = true)))

        compose.onNodeWithTag("editor_save").assertIsEnabled().performClick()

        assertEquals(listOf<DestinationEvent>(DestinationEvent.SaveFilter), events)
    }
}
