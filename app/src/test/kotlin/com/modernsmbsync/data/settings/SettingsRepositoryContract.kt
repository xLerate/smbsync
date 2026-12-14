package com.modernsmbsync.data.settings

import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** contracts/repository-interfaces.md › SettingsRepository; run against the real store and the fake. */
abstract class SettingsRepositoryContract {
    /** Returns a fresh repository instance backed by the same persisted state as earlier calls in this test. */
    abstract fun newRepository(): SettingsRepository

    private val folder =
        LocalFolder("content://com.android.externalstorage.documents/tree/primary%3ADCIM", "Internal storage/DCIM")
    private val connection = SmbConnection("nas.local", "data", "WORKGROUP", "user", "backup/photos")

    @Test
    fun initiallyEmpty() = runTest {
        val repo = newRepository()
        assertNull(repo.localFolder.first())
        assertNull(repo.smbConnection.first())
    }

    @Test
    fun savedValuesAreEmitted() = runTest {
        val repo = newRepository()
        repo.saveLocalFolder(folder)
        repo.saveSmbConnection(connection)
        assertEquals(folder, repo.localFolder.first())
        assertEquals(connection, repo.smbConnection.first())
    }

    @Test
    fun saveRemotePath_updatesOnlyTheRemotePath() = runTest {
        val repo = newRepository()
        repo.saveSmbConnection(connection)
        repo.saveRemotePath("archive/2024")
        assertEquals(connection.copy(remotePath = "archive/2024"), repo.smbConnection.first())
    }

    @Test
    fun anUnselectedRemoteFolderIsPersisted() = runTest {
        val reset = connection.copy(remotePath = "", remoteFolderSelected = false)
        newRepository().saveSmbConnection(reset)

        assertEquals(reset, newRepository().smbConnection.first())
    }

    @Test
    fun saveRemotePath_marksTheFolderAsSelected() = runTest {
        val repo = newRepository()
        repo.saveSmbConnection(connection.copy(remotePath = "", remoteFolderSelected = false))

        repo.saveRemotePath("")

        assertEquals(connection.copy(remotePath = "", remoteFolderSelected = true), repo.smbConnection.first())
    }

    @Test
    fun pathPatternDefaultsToEmpty() = runTest {
        assertEquals("", newRepository().pathPattern.first())
    }

    @Test
    fun pathPatternIsSavedAndSurvivesARecreatedRepository() = runTest {
        newRepository().savePathPattern("Photos/{year}/{month}")
        assertEquals("Photos/{year}/{month}", newRepository().pathPattern.first())
    }

    @Test
    fun pathPatternIsKeptWhenTheConnectionChanges() = runTest {
        val repo = newRepository()
        repo.savePathPattern("{year}")
        repo.saveSmbConnection(connection)
        repo.saveSmbConnection(connection.copy(host = "other", remotePath = ""))
        repo.saveRemotePath("x")
        assertEquals("{year}", repo.pathPattern.first())
    }

    @Test
    fun valuesSurviveARecreatedRepository() = runTest {
        newRepository().apply {
            saveLocalFolder(folder)
            saveSmbConnection(connection)
        }
        val recreated = newRepository()
        assertEquals(folder, recreated.localFolder.first())
        assertEquals(connection, recreated.smbConnection.first())
    }

    @Test
    fun fileFilterRoundTripsForEveryTimeRange() = runTest {
        val types = TypeSelection.Selected(setOf(MediaKind.IMAGE), setOf("pdf", "mp3"))
        val ranges = listOf(
            TimeRange.All,
            TimeRange.Last7Days,
            TimeRange.Last30Days,
            TimeRange.ThisYear,
            TimeRange.Custom(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)),
        )
        for (range in ranges) {
            val filter = FileFilter(types, range)
            newRepository().saveFileFilter(filter)
            assertEquals(filter, newRepository().fileFilter.first())
        }
        newRepository().saveFileFilter(FileFilter.ALL)
        assertEquals(FileFilter.ALL, newRepository().fileFilter.first())
    }

    @Test
    fun savedExtensionsAreNormalized() = runTest {
        val repo = newRepository()
        repo.saveFileFilter(FileFilter(TypeSelection.Selected(emptySet(), setOf(" .PDF", "pdf", "Mp3")), TimeRange.All))
        assertEquals(
            FileFilter(TypeSelection.Selected(emptySet(), setOf("pdf", "mp3")), TimeRange.All),
            repo.fileFilter.first(),
        )
    }
}
