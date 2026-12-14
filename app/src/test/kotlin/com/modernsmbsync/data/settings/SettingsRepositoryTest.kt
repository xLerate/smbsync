package com.modernsmbsync.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class SettingsRepositoryTest : SettingsRepositoryContract() {
    @get:Rule
    val tmp = TemporaryFolder()

    private var scope: CoroutineScope? = null

    private val file: File by lazy { File(tmp.root, "settings.preferences_pb") }

    // DataStore allows one active instance per file, so the previous one is cancelled before re-creating.
    override fun newRepository(): SettingsRepository {
        closeStore()
        val newScope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scope = it }
        return DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(migrations = DataStoreSettingsRepository.migrations, scope = newScope) {
                file
            },
        )
    }

    /** Cancelling is asynchronous; DataStore releases the file only once the scope has completed. */
    private fun closeStore() {
        scope?.let { runBlocking { it.coroutineContext.job.cancelAndJoin() } }
    }

    /** The same file without migrations, to write or read raw keys. */
    private fun rawStore(): DataStore<Preferences> {
        closeStore()
        val newScope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scope = it }
        return PreferenceDataStoreFactory.create(scope = newScope) { file }
    }

    private suspend fun raw(name: String): String? = rawStore().data.first()[stringPreferencesKey(name)]

    @Test
    fun aNewSetupDefaultsToImagesAndVideos() = runTest {
        assertEquals(FileFilter.NEW_SETUP_DEFAULT, newRepository().fileFilter.first())
        assertEquals("IMAGE,VIDEO", raw("filter_types"))
    }

    @Test
    fun aSetupWithALocalFolderFromBeforeTheFilterKeepsAllFileTypes() = runTest {
        rawStore().edit { it[stringPreferencesKey("local_tree_uri")] = "content://tree/x" }

        assertEquals(FileFilter.ALL, newRepository().fileFilter.first())
        assertEquals("ALL", raw("filter_types"))
    }

    @Test
    fun aSetupWithAServerFromBeforeTheFilterKeepsAllFileTypes() = runTest {
        rawStore().edit { it[stringPreferencesKey("smb_host")] = "nas" }

        assertEquals(FileFilter.ALL, newRepository().fileFilter.first())
    }

    @Test
    fun theMigrationRunsOnlyOnce() = runTest {
        val repo = newRepository()
        assertEquals(FileFilter.NEW_SETUP_DEFAULT, repo.fileFilter.first())
        repo.saveLocalFolder(LocalFolder("content://tree/x", "x"))
        repo.saveFileFilter(FileFilter(TypeSelection.Selected(setOf(MediaKind.VIDEO), emptySet()), TimeRange.ThisYear))

        assertEquals(
            FileFilter(TypeSelection.Selected(setOf(MediaKind.VIDEO), emptySet()), TimeRange.ThisYear),
            newRepository().fileFilter.first(),
        )
    }

    @Test
    fun theFilterIsStoredUnderItsKeys() = runTest {
        newRepository().saveFileFilter(
            FileFilter(
                TypeSelection.Selected(setOf(MediaKind.IMAGE, MediaKind.VIDEO), setOf("pdf", "mp3")),
                TimeRange.Custom(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)),
            ),
        )
        assertEquals("IMAGE,VIDEO", raw("filter_types"))
        assertEquals("pdf,mp3", raw("filter_extensions"))
        assertEquals("CUSTOM", raw("filter_range"))
        assertEquals("2025-01-01", raw("filter_from"))
        assertEquals("2025-03-31", raw("filter_to"))

        newRepository().saveFileFilter(FileFilter(TypeSelection.All, TimeRange.Last30Days))
        assertEquals("ALL", raw("filter_types"))
        assertEquals("LAST_30_DAYS", raw("filter_range"))
        assertEquals(null, raw("filter_from"))
        assertEquals(null, raw("filter_to"))

        newRepository().saveFileFilter(FileFilter(TypeSelection.All, TimeRange.Last7Days))
        assertEquals("LAST_7_DAYS", raw("filter_range"))
        newRepository().saveFileFilter(FileFilter(TypeSelection.All, TimeRange.ThisYear))
        assertEquals("THIS_YEAR", raw("filter_range"))
        newRepository().saveFileFilter(FileFilter.ALL)
        assertEquals("ALL", raw("filter_range"))
    }

    /** Installs from 001 have no `smb_remote_selected` key; their saved target stays valid (research R5). */
    @Test
    fun aMissingSelectedFlagCountsAsSelected() = runTest {
        val newScope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scope = it }
        val store = PreferenceDataStoreFactory.create(scope = newScope) { file }
        store.edit {
            it[stringPreferencesKey("smb_host")] = "nas"
            it[stringPreferencesKey("smb_share")] = "photos"
            it[stringPreferencesKey("smb_remote_path")] = ""
        }

        val connection = DataStoreSettingsRepository(store).smbConnection.first()

        assertEquals(SmbConnection("nas", "photos", "", "", "", remoteFolderSelected = true), connection)
    }

    @After
    fun tearDown() {
        closeStore()
    }
}
