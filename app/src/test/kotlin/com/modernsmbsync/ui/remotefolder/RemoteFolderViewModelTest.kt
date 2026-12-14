package com.modernsmbsync.ui.remotefolder

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.test
import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.pattern.PatternError
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeMediaDateReader
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Crumb
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class RemoteFolderViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val connection = SmbConnection("nas", "public", "", "ronald", "")
    private val fake = FakeSmbGateway().apply {
        runBlocking {
            val session = (open(connection, SmbCredential("pw".toCharArray())) as SmbResult.Ok).value
            session.ensureDirectories("a/b/c")
            session.ensureDirectories("x")
        }
    }
    private val gateway = CountingGateway(fake)
    private val settings = FakeSettingsRepository(smbConnection = connection)
    private val credentials = FakeCredentialRepository("pw")

    private fun TestScope.viewModel(
        settings: FakeSettingsRepository = this@RemoteFolderViewModelTest.settings,
        credentials: FakeCredentialRepository = this@RemoteFolderViewModelTest.credentials,
    ) = RemoteFolderViewModel(settings, credentials, gateway, mainRule.dispatcher).also { advanceUntilIdle() }

    private val RemoteFolderViewModel.state get() = uiState.value

    private fun TestScope.go(vm: RemoteFolderViewModel, event: RemoteFolderEvent) {
        vm.onEvent(event)
        advanceUntilIdle()
    }

    private fun folders(vararg paths: String) = Listing.Folders(
        paths.map {
            RemoteFolder(it, it.substringAfterLast('/'))
        },
    )

    @Test
    fun aResetFolderStartsAtTheShareRootAndIsSelectedOnlyBySelect() = runTest {
        val settings = FakeSettingsRepository(smbConnection = connection.copy(remoteFolderSelected = false))
        val vm = viewModel(settings = settings)

        assertEquals(RemoteFolderUiState("public", "", folders("a", "x"), "nas", needsSelection = true), vm.state)
        assertFalse(settings.smbConnection.value!!.remoteFolderSelected)

        go(vm, RemoteFolderEvent.Select)

        assertEquals(connection, settings.smbConnection.value)
    }

    @Test
    fun withoutSavedConnectionItIsNotConfigured() = runTest {
        assertEquals(Listing.NotConfigured, viewModel(settings = FakeSettingsRepository()).state.listing)
        assertEquals(0, gateway.opens)
    }

    @Test
    fun withoutStoredPasswordItIsNotConfigured() = runTest {
        assertEquals(Listing.NotConfigured, viewModel(credentials = FakeCredentialRepository()).state.listing)
    }

    @Test
    fun browsesWithOneSessionAndDerivesTheBreadcrumb() = runTest {
        val vm = viewModel()
        assertEquals(RemoteFolderUiState("public", "", folders("a", "x"), host = "nas"), vm.state)
        assertFalse(vm.state.canGoUp)

        go(vm, RemoteFolderEvent.Open(RemoteFolder("a", "a")))
        go(vm, RemoteFolderEvent.Open(RemoteFolder("a/b", "b")))

        assertEquals(folders("a/b/c"), vm.state.listing)
        assertEquals(listOf(Crumb("public", ""), Crumb("a", "a"), Crumb("b", "a/b")), vm.state.breadcrumb)
        assertEquals(1, gateway.opens)

        go(vm, RemoteFolderEvent.Up)
        assertEquals("a", vm.state.path)
        assertEquals(folders("a/b"), vm.state.listing)
    }

    @Test
    fun emptyFolderIsEmpty() = runTest {
        val vm = viewModel()

        go(vm, RemoteFolderEvent.NavigateTo("a/b/c"))

        assertEquals(Listing.Empty, vm.state.listing)
    }

    @Test
    fun networkErrorRetriesTheSamePath() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.Open(RemoteFolder("a", "a")))
        fake.goOffline()

        go(vm, RemoteFolderEvent.Open(RemoteFolder("a/b", "b")))
        assertEquals(
            RemoteFolderUiState("public", "a/b", Listing.Error(SmbErrorType.NETWORK_UNREACHABLE), host = "nas"),
            vm.state,
        )

        fake.goOnline()
        go(vm, RemoteFolderEvent.Retry)
        assertEquals(RemoteFolderUiState("public", "a/b", folders("a/b/c"), host = "nas"), vm.state)
    }

    @Test
    fun sessionDroppedWhileIdleIsReopenedWithoutAnError() = runTest {
        val vm = viewModel()
        fake.dropOpenSessions()

        go(vm, RemoteFolderEvent.Open(RemoteFolder("a", "a")))

        assertEquals(RemoteFolderUiState("public", "a", folders("a/b"), host = "nas"), vm.state)
        assertEquals(2 to 1, gateway.opens to gateway.closes)
    }

    @Test
    fun unresponsiveServerTimesOutAfter10s() = runTest {
        fake.unresponsive = true
        val vm = RemoteFolderViewModel(settings, credentials, gateway, mainRule.dispatcher)

        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(Listing.Loading, vm.state.listing)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(Listing.Error(SmbErrorType.TIMEOUT), vm.state.listing)
    }

    @Test
    fun selectSavesTheNormalizedPath() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.NavigateTo("\\a\\b\\"))

        vm.effects.test {
            go(vm, RemoteFolderEvent.Select)
            assertEquals(RemoteFolderEffect.Selected, awaitItem())
        }
        assertEquals("a/b", settings.smbConnection.first()?.remotePath)
    }

    @Test
    fun sessionIsClosedWhenCleared() = runTest {
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer { RemoteFolderViewModel(settings, credentials, gateway, mainRule.dispatcher) }
        }
        ViewModelProvider.create(store, factory)[RemoteFolderViewModel::class]
        advanceUntilIdle()
        assertEquals(1 to 0, gateway.opens to gateway.closes)

        store.clear()
        advanceUntilIdle()

        assertEquals(1, gateway.closes)
    }

    // --- Folder pattern (US3) ---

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
    private val withFolder = FakeSettingsRepository(LocalFolder(tree, "Photos"), connection)

    private fun TestScope.patternViewModel(
        settings: FakeSettingsRepository = withFolder,
        localFiles: FakeLocalFileRepository? = local,
    ) = RemoteFolderViewModel(
        settings,
        credentials,
        gateway,
        mainRule.dispatcher,
        localFileRepository = localFiles,
        mediaDateReader = dates,
        operationRepository = operations,
        today = { LocalDate.of(2026, 12, 14) },
    ).also { advanceUntilIdle() }

    private fun TestScope.type(vm: RemoteFolderViewModel, text: String, cursor: Int = text.length) =
        go(vm, RemoteFolderEvent.PatternChanged(text, cursor, cursor))

    private suspend fun earlierCopy() = operations.start(
        CopyOperation("op-old", 1, 2, OperationStatus.COMPLETED, "Photos", "\\\\nas\\public", 1, 1, 1, 0, 0, 1),
    )

    @Test
    fun withoutPatternTheSectionIsCollapsedAndNothingIsRead() = runTest {
        val vm = patternViewModel()

        assertEquals(PatternUiState(), vm.state.pattern)
        assertTrue(dates.requested.isEmpty())
    }

    @Test
    fun savedPatternIsLoadedExpanded() = runTest {
        withFolder.savePathPattern("Photos/{year}")

        val vm = patternViewModel()

        assertEquals("Photos/{year}", vm.state.pattern.text)
        assertTrue(vm.state.pattern.expanded)
        assertTrue(vm.state.pattern.hasVariables)
    }

    @Test
    fun toggleExpandsAndCollapses() = runTest {
        val vm = patternViewModel()

        go(vm, RemoteFolderEvent.TogglePattern)
        assertTrue(vm.state.pattern.expanded)
        go(vm, RemoteFolderEvent.TogglePattern)
        assertFalse(vm.state.pattern.expanded)
    }

    @Test
    fun invalidPatternShowsTheErrorAndDisablesSelect() = runTest {
        val vm = patternViewModel()

        type(vm, "Photos/{hour}")

        assertEquals(PatternResult.Invalid(PatternError.UnknownVariable("hour"), 7), vm.state.pattern.error)
        assertFalse(vm.state.canSelect)
        go(vm, RemoteFolderEvent.Select)
        assertEquals("", withFolder.pathPattern.first())

        type(vm, "Photos/{year}")
        assertNull(vm.state.pattern.error)
        assertTrue(vm.state.canSelect)
    }

    @Test
    fun chipsInsertAtTheCursorOrReplaceTheSelection() = runTest {
        val vm = patternViewModel()
        type(vm, "Photos//x", cursor = 7)

        go(vm, RemoteFolderEvent.InsertVariable(PatternVariable.YEAR))
        assertEquals("Photos/{year}/x", vm.state.pattern.text)
        assertEquals(13 to 13, vm.state.pattern.selectionStart to vm.state.pattern.selectionEnd)

        go(vm, RemoteFolderEvent.PatternChanged("Photos/{year}/x", 14, 15))
        go(vm, RemoteFolderEvent.InsertVariable(PatternVariable.MONTH))
        assertEquals("Photos/{year}/{month}", vm.state.pattern.text)
        assertEquals(21 to 21, vm.state.pattern.selectionStart to vm.state.pattern.selectionEnd)
    }

    @Test
    fun previewUsesTheNewestLocalFileAndItsDate() = runTest {
        val gate = CompletableDeferred<Unit>().also { dates.gate = it }
        val vm = patternViewModel()
        go(vm, RemoteFolderEvent.NavigateTo("a"))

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
        val vm = patternViewModel()

        type(vm, "Backup")

        assertEquals(PatternPreview.Ready("\\\\nas\\public\\Backup\\sub\\IMG_2.jpg"), vm.state.pattern.preview)
        assertFalse(vm.state.pattern.hasVariables)
    }

    @Test
    fun previewWithoutLocalFilesUsesToday() = runTest {
        val vm = patternViewModel(settings = FakeSettingsRepository(smbConnection = connection), localFiles = null)

        type(vm, "{year}/{month}/{day}")

        assertEquals(
            PatternPreview.Ready("\\\\nas\\public\\2026\\12\\14\\IMG_0001.jpg"),
            vm.state.pattern.preview,
        )
    }

    @Test
    fun selectSavesThePatternWithoutDialogWhenNothingWasCopiedYet() = runTest {
        val vm = patternViewModel()
        type(vm, " Photos/{year} ")

        vm.effects.test {
            go(vm, RemoteFolderEvent.Select)
            assertEquals(RemoteFolderEffect.Selected, awaitItem())
        }
        assertEquals("Photos/{year}", withFolder.pathPattern.first())
        assertFalse(vm.state.pattern.showChangeDialog)
    }

    @Test
    fun changedPatternAfterEarlierCopiesAsksFirst() = runTest {
        earlierCopy()
        val vm = patternViewModel()
        type(vm, "{year}")

        vm.effects.test {
            go(vm, RemoteFolderEvent.Select)
            assertTrue(vm.state.pattern.showChangeDialog)
            expectNoEvents()
            assertEquals("", withFolder.pathPattern.first())

            go(vm, RemoteFolderEvent.DismissPatternChange)
            assertFalse(vm.state.pattern.showChangeDialog)

            go(vm, RemoteFolderEvent.Select)
            go(vm, RemoteFolderEvent.ConfirmPatternChange)
            assertEquals(RemoteFolderEffect.Selected, awaitItem())
        }
        assertEquals("{year}", withFolder.pathPattern.first())
        assertFalse(vm.state.pattern.showChangeDialog)
    }

    @Test
    fun unchangedPatternNeedsNoDialog() = runTest {
        earlierCopy()
        withFolder.savePathPattern("{year}")
        val vm = patternViewModel()

        vm.effects.test {
            go(vm, RemoteFolderEvent.Select)
            assertEquals(RemoteFolderEffect.Selected, awaitItem())
        }
        assertFalse(vm.state.pattern.showChangeDialog)
    }

    @Test
    fun patternIsKeptWhenTheServerChanges() = runTest {
        withFolder.savePathPattern("Photos/{year}")
        withFolder.saveSmbConnection(connection.copy(host = "other", share = "media"))

        val vm = patternViewModel()

        assertEquals("Photos/{year}", vm.state.pattern.text)
    }

    private class CountingGateway(private val delegate: SmbGateway) : SmbGateway by delegate {
        var opens = 0
        var closes = 0

        override suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession> {
            opens++
            return when (val result = delegate.open(connection, credential)) {
                is SmbResult.Ok -> SmbResult.Ok(
                    object : SmbSession by result.value {
                        override fun close() {
                            closes++
                            result.value.close()
                        }
                    },
                )

                is SmbResult.Err -> result
            }
        }
    }
}
