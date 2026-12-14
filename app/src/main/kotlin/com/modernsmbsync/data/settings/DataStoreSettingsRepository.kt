package com.modernsmbsync.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {
    private object Keys {
        val LOCAL_TREE_URI = stringPreferencesKey("local_tree_uri")
        val LOCAL_DISPLAY_PATH = stringPreferencesKey("local_display_path")
        val SMB_HOST = stringPreferencesKey("smb_host")
        val SMB_SHARE = stringPreferencesKey("smb_share")
        val SMB_DOMAIN = stringPreferencesKey("smb_domain")
        val SMB_USERNAME = stringPreferencesKey("smb_username")
        val SMB_REMOTE_PATH = stringPreferencesKey("smb_remote_path")
        val PATH_PATTERN = stringPreferencesKey("path_pattern")

        /** Missing on installs from 001, whose saved folder stays valid (research R5). */
        val SMB_REMOTE_SELECTED = booleanPreferencesKey("smb_remote_selected")
    }

    override val localFolder: Flow<LocalFolder?> = dataStore.data.map { prefs ->
        prefs[Keys.LOCAL_TREE_URI]?.takeIf { it.isNotBlank() }?.let { uri ->
            LocalFolder(treeUri = uri, displayPath = prefs[Keys.LOCAL_DISPLAY_PATH].orEmpty())
        }
    }.distinctUntilChanged()

    override val smbConnection: Flow<SmbConnection?> = dataStore.data.map { prefs ->
        val host = prefs[Keys.SMB_HOST]
        val share = prefs[Keys.SMB_SHARE]
        if (host.isNullOrEmpty() || share.isNullOrEmpty()) {
            null
        } else {
            SmbConnection(
                host = host,
                share = share,
                domain = prefs[Keys.SMB_DOMAIN].orEmpty(),
                username = prefs[Keys.SMB_USERNAME].orEmpty(),
                remotePath = prefs[Keys.SMB_REMOTE_PATH].orEmpty(),
                remoteFolderSelected = prefs[Keys.SMB_REMOTE_SELECTED] ?: true,
            )
        }
    }.distinctUntilChanged()

    override suspend fun saveLocalFolder(folder: LocalFolder) {
        dataStore.edit {
            it[Keys.LOCAL_TREE_URI] = folder.treeUri
            it[Keys.LOCAL_DISPLAY_PATH] = folder.displayPath
        }
    }

    override suspend fun saveSmbConnection(connection: SmbConnection) {
        dataStore.edit {
            it[Keys.SMB_HOST] = connection.host
            it[Keys.SMB_SHARE] = connection.share
            it[Keys.SMB_DOMAIN] = connection.domain
            it[Keys.SMB_USERNAME] = connection.username
            it[Keys.SMB_REMOTE_PATH] = connection.remotePath
            it[Keys.SMB_REMOTE_SELECTED] = connection.remoteFolderSelected
        }
    }

    override suspend fun saveRemotePath(path: String) {
        dataStore.edit {
            it[Keys.SMB_REMOTE_PATH] = path
            it[Keys.SMB_REMOTE_SELECTED] = true
        }
    }

    override val pathPattern: Flow<String> = dataStore.data.map { it[Keys.PATH_PATTERN].orEmpty() }

    override suspend fun savePathPattern(pattern: String) {
        dataStore.edit { it[Keys.PATH_PATTERN] = pattern }
    }
}
