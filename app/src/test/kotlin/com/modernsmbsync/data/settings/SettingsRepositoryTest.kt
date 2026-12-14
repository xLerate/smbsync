package com.modernsmbsync.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest : SettingsRepositoryContract() {
    @get:Rule
    val tmp = TemporaryFolder()

    private var scope: CoroutineScope? = null

    private val file: File by lazy { File(tmp.root, "settings.preferences_pb") }

    // DataStore allows one active instance per file, so the previous one is cancelled before re-creating.
    override fun newRepository(): SettingsRepository {
        scope?.cancel()
        val newScope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scope = it }
        return DataStoreSettingsRepository(PreferenceDataStoreFactory.create(scope = newScope) { file })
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
        scope?.cancel()
    }
}
