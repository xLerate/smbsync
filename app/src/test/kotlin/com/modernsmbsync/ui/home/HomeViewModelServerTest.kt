package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.fakes.FakeLocalFileRepository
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

        val state = HomeViewModel(settings, FakeLocalFileRepository()).settled()

        assertEquals("\\\\nas\\photos", state.serverPath)
    }

    @Test
    fun serverPathIsNullWhenNotConfigured() = runTest {
        val state = HomeViewModel(FakeSettingsRepository(), FakeLocalFileRepository()).settled()

        assertNull(state.serverPath)
    }

    @Test
    fun exposesTheRemoteFolderPathSeparately() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b"))

        val state = HomeViewModel(settings, FakeLocalFileRepository()).settled()

        assertEquals("\\\\nas\\photos", state.serverPath)
        assertEquals("\\\\nas\\photos\\a\\b", state.remoteFolderPath)
    }
}
