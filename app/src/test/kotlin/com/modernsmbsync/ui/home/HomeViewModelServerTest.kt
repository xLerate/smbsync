package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class HomeViewModelServerTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private suspend fun HomeViewModel.settled() = uiState.first { it.local != LocalFolderUiState.Loading }

    @Test
    fun exposesTheServerPath() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", ""))

        val state = homeViewModel(settings).settled()

        assertEquals("\\\\nas\\photos", state.serverPath)
    }

    @Test
    fun serverPathIsNullWhenNotConfigured() = runTest {
        val state = homeViewModel().settled()

        assertNull(state.serverPath)
    }

    @Test
    fun exposesTheRemoteFolderPathSeparately() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b"))

        val state = homeViewModel(settings).settled()

        assertEquals("\\\\nas\\photos", state.serverPath)
        assertEquals("\\\\nas\\photos\\a\\b", state.remoteFolderPath)
    }

    @Test
    fun exposesTheSavedPathPattern() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b"))
        settings.savePathPattern("Photos/{year}/{month}")

        val state = homeViewModel(settings).settled()

        assertEquals("Photos/{year}/{month}", state.pathPattern)
    }
}
