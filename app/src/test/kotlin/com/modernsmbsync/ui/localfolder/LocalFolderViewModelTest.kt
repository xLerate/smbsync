package com.modernsmbsync.ui.localfolder

import app.cash.turbine.test
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LocalFolderViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADCIM%2FCamera"
    private val displayPath = "Internal storage/DCIM/Camera"
    private val localFiles = FakeLocalFileRepository().apply {
        addTree(treeUri, mapOf("a.jpg" to "aaa", "2024/b.jpg" to "bb"))
    }

    private fun viewModel(settings: FakeSettingsRepository = FakeSettingsRepository()) =
        LocalFolderViewModel(settings, localFiles)

    @Test
    fun restoresThePersistedFolderOnStart() = runTest {
        localFiles.grant(treeUri)
        val vm = viewModel(FakeSettingsRepository(localFolder = LocalFolder(treeUri, displayPath)))

        vm.uiState.test {
            assertEquals(LocalFolderUiState.Loading, awaitItem())
            assertEquals(LocalFolderUiState.Selected(displayPath, 2, 5), awaitItem())
        }
    }

    @Test
    fun startsNotSelectedWithoutAPersistedFolder() = runTest {
        val vm = viewModel()

        vm.uiState.test {
            assertEquals(LocalFolderUiState.Loading, awaitItem())
            assertEquals(LocalFolderUiState.NotSelected(), awaitItem())
        }
    }

    @Test
    fun persistedFolderWithoutPermissionIsNotSelectedWithReason() = runTest {
        val vm = viewModel(FakeSettingsRepository(localFolder = LocalFolder(treeUri, displayPath)))

        vm.uiState.test {
            assertEquals(LocalFolderUiState.Loading, awaitItem())
            assertEquals(LocalFolderUiState.NotSelected(NotSelectedReason.ACCESS_REMOVED), awaitItem())
        }
    }

    @Test
    fun selectingAFolderTakesPermissionSavesItAndShowsStats() = runTest {
        val settings = FakeSettingsRepository()
        val vm = viewModel(settings)

        vm.uiState.test {
            assertEquals(LocalFolderUiState.Loading, awaitItem())
            assertEquals(LocalFolderUiState.NotSelected(), awaitItem())

            vm.onEvent(LocalFolderEvent.FolderPicked(treeUri))

            assertEquals(LocalFolderUiState.Loading, awaitItem())
            assertEquals(LocalFolderUiState.Selected(displayPath, 2, 5), awaitItem())
        }
        assertTrue(localFiles.hasPermission(treeUri))
        assertEquals(LocalFolder(treeUri, displayPath), settings.localFolder.value)
    }

    @Test
    fun cancelledPickerNeedsPermission() = runTest {
        val vm = viewModel()

        vm.uiState.test {
            skipItems(2)
            vm.onEvent(LocalFolderEvent.FolderPicked(null))
            assertEquals(LocalFolderUiState.PermissionNeeded, awaitItem())
        }
    }

    @Test
    fun deniedPermissionNeedsPermissionAndSavesNothing() = runTest {
        localFiles.denyPermission = true
        val settings = FakeSettingsRepository()
        val vm = viewModel(settings)

        vm.uiState.test {
            skipItems(2)
            vm.onEvent(LocalFolderEvent.FolderPicked(treeUri))
            assertEquals(LocalFolderUiState.Loading, awaitItem())
            assertEquals(LocalFolderUiState.PermissionNeeded, awaitItem())
        }
        assertNull(settings.localFolder.value)
    }

    @Test
    fun retryAndPickFolderLaunchThePicker() = runTest {
        val vm = viewModel()

        vm.effects.test {
            vm.onEvent(LocalFolderEvent.Retry)
            assertEquals(LocalFolderEffect.LaunchPicker, awaitItem())
            vm.onEvent(LocalFolderEvent.PickFolder)
            assertEquals(LocalFolderEffect.LaunchPicker, awaitItem())
        }
    }
}
