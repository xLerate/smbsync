package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.setup.SetupStep
import com.modernsmbsync.domain.setup.StepState
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun exposesTheDestinationPath() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b"))

        val state = homeViewModel(settings).settled()

        assertEquals("\\\\nas\\photos\\a\\b", state.destinationPath)
        assertEquals(StepState.READY, state.steps[SetupStep.DESTINATION])
    }

    @Test
    fun aResetFolderNeedsAttentionAndBlocksCopy() = runTest {
        val connection = SmbConnection("nas", "media", "", "ronald", "", remoteFolderSelected = false)
        val folder = LocalFolder("content://tree/dcim", "DCIM")
        val settings = FakeSettingsRepository(localFolder = folder, smbConnection = connection)
        val local = FakeLocalFileRepository().apply {
            addTree(folder.treeUri, mapOf("a.jpg" to "a"))
            grant(folder.treeUri)
        }

        val state = homeViewModel(settings, local).settled()

        assertEquals(StepState.NEEDS_ATTENTION, state.steps[SetupStep.DESTINATION])
        assertEquals(StepState.BLOCKED, state.steps[SetupStep.COPY])
        assertEquals(listOf(CopyBlocker.REMOTE_FOLDER), state.copyBlockers)
        assertFalse(state.canCopy)
    }

    @Test
    fun exposesTheSavedPathPattern() = runTest {
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b"))
        settings.savePathPattern("Photos/{year}/{month}")

        val state = homeViewModel(settings).settled()

        assertEquals("Photos/{year}/{month}", state.pathPattern)
    }

    @Test
    fun exposesTheSavedFileFilter() = runTest {
        val filter = FileFilter(TypeSelection.Selected(setOf(MediaKind.VIDEO), emptySet()), TimeRange.ThisYear)
        val settings = FakeSettingsRepository(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a"))
        settings.saveFileFilter(filter)

        val state = homeViewModel(settings).settled()

        assertEquals(filter, state.fileFilter)
    }
}
