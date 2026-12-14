package com.modernsmbsync.ui.remotefolder

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Crumb
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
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
    ) = RemoteFolderViewModel(settings, credentials, gateway, mainRule.dispatcher, onSelected = { selected += it })
        .also {
            it.open()
            advanceUntilIdle()
        }

    private val selected = mutableListOf<String>()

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

        assertEquals(listOf(""), selected)
        assertFalse(settings.smbConnection.value!!.remoteFolderSelected)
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
        vm.open()

        advanceTimeBy(9_999)
        runCurrent()
        assertEquals(Listing.Loading, vm.state.listing)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(Listing.Error(SmbErrorType.TIMEOUT), vm.state.listing)
    }

    @Test
    fun selectReportsTheNormalizedPathWithoutSaving() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.NavigateTo("\\a\\b\\"))

        go(vm, RemoteFolderEvent.Select)

        assertEquals(listOf("a/b"), selected)
        assertEquals("", settings.smbConnection.first()?.remotePath)
    }

    @Test
    fun sessionIsClosedWhenCleared() = runTest {
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer { RemoteFolderViewModel(settings, credentials, gateway, mainRule.dispatcher) }
        }
        ViewModelProvider.create(store, factory)[RemoteFolderViewModel::class].open()
        advanceUntilIdle()
        assertEquals(1 to 0, gateway.opens to gateway.closes)

        store.clear()
        advanceUntilIdle()

        assertEquals(1, gateway.closes)
    }

    @Test
    fun openingAgainStartsFromTheSavedFolderAndReconnectsAfterAShareChange() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.NavigateTo("a/b"))
        settings.saveSmbConnection(connection.copy(remotePath = "x"))

        vm.open()
        advanceUntilIdle()
        assertEquals(RemoteFolderUiState("public", "x", Listing.Empty, host = "nas"), vm.state)
        assertEquals(1, gateway.opens)

        settings.saveSmbConnection(connection.copy(share = "media", remoteFolderSelected = false))
        vm.open()
        advanceUntilIdle()
        assertEquals(2 to 1, gateway.opens to gateway.closes)
        assertTrue(vm.state.needsSelection)
        assertEquals("", vm.state.path)
    }

    @Test
    fun newFolderIsCreatedInTheCurrentFolderAndOpened() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.Open(RemoteFolder("a", "a")))

        go(vm, RemoteFolderEvent.NewFolder)
        go(vm, RemoteFolderEvent.NewFolderNameChanged("2026"))
        assertTrue(vm.state.newFolder!!.canCreate)
        go(vm, RemoteFolderEvent.CreateFolder)

        assertNull(vm.state.newFolder)
        assertEquals("a/2026", vm.state.path)
        assertEquals(Listing.Empty, vm.state.listing)
        go(vm, RemoteFolderEvent.Up)
        assertEquals(folders("a/2026", "a/b"), vm.state.listing)
    }

    @Test
    fun invalidNewFolderNamesCannotBeCreated() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.NewFolder)

        for (name in listOf("a/b", "..", "x:y", "   ")) {
            go(vm, RemoteFolderEvent.NewFolderNameChanged(name))
            assertFalse(name, vm.state.newFolder!!.canCreate)
            go(vm, RemoteFolderEvent.CreateFolder)
        }
        assertEquals(folders("a", "x"), vm.state.listing)

        go(vm, RemoteFolderEvent.DismissNewFolder)
        assertNull(vm.state.newFolder)
    }

    @Test
    fun failedNewFolderShowsTheErrorInTheDialog() = runTest {
        val vm = viewModel()
        go(vm, RemoteFolderEvent.NewFolder)
        go(vm, RemoteFolderEvent.NewFolderNameChanged("new"))
        fake.goOffline()

        go(vm, RemoteFolderEvent.CreateFolder)

        assertEquals(SmbErrorType.NETWORK_UNREACHABLE, vm.state.newFolder?.error)
        assertFalse(vm.state.newFolder!!.creating)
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
