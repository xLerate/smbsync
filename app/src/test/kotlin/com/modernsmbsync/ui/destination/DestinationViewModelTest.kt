package com.modernsmbsync.ui.destination

import androidx.lifecycle.SavedStateHandle
import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.FilterError
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TimeRangeKind
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.pattern.PatternError
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeMediaDateReader
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class DestinationViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val connection = SmbConnection("nas", "public", "", "ronald", "a")
    private val tree = "content://tree/photos"
    private val local = FakeLocalFileRepository().apply {
        addTree(tree, mapOf("old.jpg" to "o", "sub/IMG_2.jpg" to "new", "z.txt" to "z"))
        grant(tree)
        lastModified = mapOf("old.jpg" to 1_000L, "sub/IMG_2.jpg" to 9_000L, "z.txt" to 5_000L)
    }
    private val dates = FakeMediaDateReader(
        mapOf("sub/IMG_2.jpg" to FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF)),
    )
    private val operations = FakeOperationRepository()
    private val settings = FakeSettingsRepository(LocalFolder(tree, "Photos"), connection)

    private fun TestScope.viewModel(
        settings: FakeSettingsRepository = this@DestinationViewModelTest.settings,
        handle: SavedStateHandle = SavedStateHandle(),
    ) = DestinationViewModel(
        settings,
        handle,
        localFileRepository = local,
        mediaDateReader = dates,
        operationRepository = operations,
        today = { LocalDate.of(2026, 12, 14) },
    ).also { advanceUntilIdle() }

    private val DestinationViewModel.state get() = uiState.value

    private fun TestScope.go(vm: DestinationViewModel, event: DestinationEvent) {
        vm.onEvent(event)
        advanceUntilIdle()
    }

    private fun TestScope.type(vm: DestinationViewModel, text: String, cursor: Int = text.length) =
        go(vm, DestinationEvent.PatternChanged(text, cursor, cursor))

    private suspend fun earlierCopy() = operations.start(
        CopyOperation("op-old", 1, 2, OperationStatus.COMPLETED, "Photos", "\\\\nas\\public", 1, 1, 1, 0, 0, 1),
    )

    // --- Share and root folder ---

    @Test
    fun withoutAShareTheOtherSectionsAreDisabled() = runTest {
        val vm = viewModel(FakeSettingsRepository())

        assertNull(vm.state.share)
        assertFalse(vm.state.sectionsEnabled)
        go(vm, DestinationEvent.OpenFolderChooser)
        assertFalse(vm.state.chooserOpen)
    }

    @Test
    fun showsShareAndFolder() = runTest {
        val vm = viewModel()

        assertEquals(ShareUi("\\\\nas\\public", "ronald"), vm.state.share)
        assertEquals(FolderUi.Selected("a"), vm.state.folder)
        assertEquals("/a", (vm.state.folder as FolderUi.Selected).display)
        assertTrue(vm.state.sectionsEnabled)
    }

    @Test
    fun aResetFolderIsNotSelected() = runTest {
        val vm = viewModel(
            FakeSettingsRepository(smbConnection = connection.copy(remotePath = "", remoteFolderSelected = false)),
        )

        assertEquals(FolderUi.NotSelected, vm.state.folder)
    }

    @Test
    fun selectingAFolderSavesItAndClosesTheChooser() = runTest {
        val vm = viewModel()
        go(vm, DestinationEvent.OpenFolderChooser)
        assertTrue(vm.state.chooserOpen)

        go(vm, DestinationEvent.FolderSelected("x/y"))

        assertFalse(vm.state.chooserOpen)
        assertEquals(connection.copy(remotePath = "x/y"), settings.smbConnection.value)
        assertEquals(FolderUi.Selected("x/y"), vm.state.folder)
    }

    @Test
    fun dismissingTheChooserChangesNothing() = runTest {
        val vm = viewModel()
        go(vm, DestinationEvent.OpenFolderChooser)

        go(vm, DestinationEvent.CloseFolderChooser)

        assertFalse(vm.state.chooserOpen)
        assertEquals(connection, settings.smbConnection.value)
    }

    @Test
    fun theOpenFolderChooserFlagOpensTheChooserOnce() = runTest {
        val handle = SavedStateHandle(mapOf(DestinationViewModel.KEY_OPEN_FOLDER_CHOOSER to true))
        val vm = viewModel(handle = handle)

        assertTrue(vm.state.chooserOpen)
        assertEquals(false, handle.get<Boolean>(DestinationViewModel.KEY_OPEN_FOLDER_CHOOSER))

        go(vm, DestinationEvent.CloseFolderChooser)
        assertFalse(vm.state.chooserOpen)

        handle[DestinationViewModel.KEY_OPEN_FOLDER_CHOOSER] = true
        advanceUntilIdle()
        assertTrue(vm.state.chooserOpen)
    }

    // --- Folder pattern ---

    @Test
    fun theSavedPatternIsLoaded() = runTest {
        settings.savePathPattern("Photos/{year}")

        val vm = viewModel()

        assertEquals("Photos/{year}", vm.state.pattern.text)
        assertTrue(vm.state.pattern.hasVariables)
    }

    @Test
    fun aValidChangedPatternIsSavedOnCommitOnly() = runTest {
        val vm = viewModel()

        type(vm, " Photos/{year} ")
        assertEquals("", settings.pathPattern.value)

        go(vm, DestinationEvent.PatternCommitted)
        assertEquals("Photos/{year}", settings.pathPattern.value)
        assertFalse(vm.state.patternNotice)
    }

    @Test
    fun aChangedPatternAfterEarlierCopiesShowsTheNotice() = runTest {
        earlierCopy()
        val vm = viewModel()
        type(vm, "{year}")

        go(vm, DestinationEvent.PatternCommitted)

        assertEquals("{year}", settings.pathPattern.value)
        assertTrue(vm.state.patternNotice)
        go(vm, DestinationEvent.NoticeDismissed)
        assertFalse(vm.state.patternNotice)

        go(vm, DestinationEvent.PatternCommitted)
        assertFalse(vm.state.patternNotice)
    }

    @Test
    fun anInvalidPatternIsNotSavedAndKeepsTheLastSavedOne() = runTest {
        settings.savePathPattern("Photos")
        val vm = viewModel()

        type(vm, "Photos/{hour}")
        go(vm, DestinationEvent.PatternCommitted)

        assertEquals(PatternResult.Invalid(PatternError.UnknownVariable("hour"), 7), vm.state.pattern.error)
        assertEquals("Photos", settings.pathPattern.value)

        type(vm, "Photos/{year}")
        assertNull(vm.state.pattern.error)
    }

    @Test
    fun chipsInsertAtTheCursorOrReplaceTheSelection() = runTest {
        val vm = viewModel()
        type(vm, "Photos//x", cursor = 7)

        go(vm, DestinationEvent.InsertVariable(PatternVariable.YEAR))
        assertEquals("Photos/{year}/x", vm.state.pattern.text)
        assertEquals(13 to 13, vm.state.pattern.selectionStart to vm.state.pattern.selectionEnd)

        go(vm, DestinationEvent.PatternChanged("Photos/{year}/x", 14, 15))
        go(vm, DestinationEvent.InsertVariable(PatternVariable.MONTH))
        assertEquals("Photos/{year}/{month}", vm.state.pattern.text)
        assertEquals(21 to 21, vm.state.pattern.selectionStart to vm.state.pattern.selectionEnd)
    }

    @Test
    fun previewUsesTheSavedFolderAndTheNewestLocalFile() = runTest {
        val gate = CompletableDeferred<Unit>().also { dates.gate = it }
        val vm = viewModel()

        type(vm, "Photos/{year}/{month}")
        assertEquals(PatternPreview.Loading, vm.state.pattern.preview)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            PatternPreview.Ready("\\\\nas\\public\\a\\Photos\\2025\\03\\IMG_2.jpg"),
            vm.state.pattern.preview,
        )
        assertEquals(listOf("sub/IMG_2.jpg"), dates.requested)
    }

    @Test
    fun previewOfAPatternWithoutVariablesKeepsTheLocalSubfolders() = runTest {
        val vm = viewModel()

        type(vm, "Backup")

        assertEquals(PatternPreview.Ready("\\\\nas\\public\\a\\Backup\\sub\\IMG_2.jpg"), vm.state.pattern.preview)
    }

    @Test
    fun previewWithoutLocalFilesUsesToday() = runTest {
        val vm = viewModel(FakeSettingsRepository(smbConnection = connection.copy(remotePath = "")))

        type(vm, "{year}/{month}/{day}")

        assertEquals(PatternPreview.Ready("\\\\nas\\public\\2026\\12\\14\\IMG_0001.jpg"), vm.state.pattern.preview)
    }

    // --- Filter ---

    private val imagesAndVideos = FileFilter.NEW_SETUP_DEFAULT

    private fun FakeSettingsRepository.withFilter(filter: FileFilter) = apply { fileFilterState.value = filter }

    @Test
    fun theSavedFilterIsShown() = runTest {
        val vm = viewModel(
            settings.withFilter(
                FileFilter(
                    TypeSelection.Selected(setOf(MediaKind.IMAGE), setOf("pdf", "mp3")),
                    TimeRange.Custom(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)),
                ),
            ),
        )

        assertEquals(
            FilterUi(
                allTypes = false,
                kinds = setOf(MediaKind.IMAGE),
                extensions = "pdf, mp3",
                range = TimeRangeKind.CUSTOM,
                from = LocalDate.of(2025, 1, 1),
                to = LocalDate.of(2025, 3, 31),
            ),
            vm.state.filter,
        )
    }

    @Test
    fun filterChangesAreSavedImmediately() = runTest {
        val vm = viewModel(settings.withFilter(imagesAndVideos))

        go(vm, DestinationEvent.ToggleKind(MediaKind.VIDEO))
        assertEquals(FileFilter(TypeSelection.Selected(setOf(MediaKind.IMAGE), emptySet()), TimeRange.All), saved())

        go(vm, DestinationEvent.RangeSelected(TimeRangeKind.LAST_30_DAYS))
        assertEquals(TimeRange.Last30Days, saved().range)
    }

    @Test
    fun noSelectedTypeShowsAnErrorAndKeepsTheLastValidFilter() = runTest {
        val vm = viewModel(settings.withFilter(imagesAndVideos))

        go(vm, DestinationEvent.ToggleKind(MediaKind.VIDEO))
        go(vm, DestinationEvent.ToggleKind(MediaKind.IMAGE))

        assertEquals(FilterError.NoType, vm.state.filter.error)
        assertEquals(FileFilter(TypeSelection.Selected(setOf(MediaKind.IMAGE), emptySet()), TimeRange.All), saved())

        go(vm, DestinationEvent.ExtensionsChanged(" .PDF, pdf"))
        assertEquals(" .PDF, pdf", vm.state.filter.extensions)
        go(vm, DestinationEvent.ExtensionsCommitted)

        assertNull(vm.state.filter.error)
        assertEquals("pdf", vm.state.filter.extensions)
        assertEquals(FileFilter(TypeSelection.Selected(emptySet(), setOf("pdf")), TimeRange.All), saved())
    }

    @Test
    fun anInvalidExtensionIsNamedAndNotSaved() = runTest {
        val vm = viewModel(settings.withFilter(imagesAndVideos))

        go(vm, DestinationEvent.ExtensionsChanged("pdf, a/b"))
        assertEquals(imagesAndVideos, saved())
        go(vm, DestinationEvent.ExtensionsCommitted)

        assertEquals(FilterError.InvalidExtension("a/b"), vm.state.filter.error)
        assertEquals(imagesAndVideos, saved())
    }

    @Test
    fun allFileTypesDisablesKindsAndExtensions() = runTest {
        val vm = viewModel(settings.withFilter(imagesAndVideos))

        go(vm, DestinationEvent.ToggleAllTypes(true))

        assertEquals(FileFilter.ALL, saved())
        assertTrue(vm.state.filter.allTypes)
        assertFalse(vm.state.filter.typesEnabled)

        go(vm, DestinationEvent.ToggleAllTypes(false))
        assertEquals(imagesAndVideos, saved())
        assertTrue(vm.state.filter.typesEnabled)
    }

    @Test
    fun aCustomRangeIsSavedOnceBothDatesAreValid() = runTest {
        val vm = viewModel(settings.withFilter(FileFilter.ALL))

        go(vm, DestinationEvent.RangeSelected(TimeRangeKind.CUSTOM))
        assertEquals(FileFilter.ALL, saved())
        assertNull(vm.state.filter.error)

        go(vm, DestinationEvent.CustomFrom(LocalDate.of(2025, 4, 1)))
        go(vm, DestinationEvent.CustomTo(LocalDate.of(2025, 3, 31)))
        assertEquals(FilterError.RangeOrder, vm.state.filter.error)
        assertEquals(FileFilter.ALL, saved())

        go(vm, DestinationEvent.CustomFrom(LocalDate.of(2025, 1, 1)))
        assertNull(vm.state.filter.error)
        assertEquals(TimeRange.Custom(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)), saved().range)
    }

    private fun saved() = settings.fileFilter.value
}
