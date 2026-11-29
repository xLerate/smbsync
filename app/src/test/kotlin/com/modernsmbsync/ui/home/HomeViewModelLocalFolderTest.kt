package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.testutil.MainDispatcherRule
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeViewModelLocalFolderTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic"
    private val localFiles = FakeLocalFileRepository().apply {
        addTree(treeUri, mapOf("a.mp3" to "a", "x/b.mp3" to "b", "x/y/c.mp3" to "c"))
        grant(treeUri)
    }

    private suspend fun HomeViewModel.settledLocal() = uiState.first { it.local != LocalFolderUiState.Loading }.local

    @Test
    fun exposesDisplayPathAndRecursiveCount() = runTest {
        val settings = FakeSettingsRepository(localFolder = LocalFolder(treeUri, "Internal storage/Music"))

        val local = HomeViewModel(settings, localFiles).settledLocal()

        assertEquals(LocalFolderUiState.Selected("Internal storage/Music", 3, 3), local)
    }

    @Test
    fun notSelectedWithoutAFolder() = runTest {
        val local = HomeViewModel(FakeSettingsRepository(), localFiles).settledLocal()

        assertEquals(LocalFolderUiState.NotSelected(), local)
    }
}
