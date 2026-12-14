package com.modernsmbsync.data.settings

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TimeRangeKind
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeParseException

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { DataStoreSettingsRepository.migrations },
)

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

        val FILTER_TYPES = stringPreferencesKey("filter_types")
        val FILTER_EXTENSIONS = stringPreferencesKey("filter_extensions")
        val FILTER_RANGE = stringPreferencesKey("filter_range")
        val FILTER_FROM = stringPreferencesKey("filter_from")
        val FILTER_TO = stringPreferencesKey("filter_to")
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

    override val fileFilter: Flow<FileFilter> = dataStore.data.map(::readFilter).distinctUntilChanged()

    override suspend fun saveFileFilter(filter: FileFilter) {
        dataStore.edit { prefs ->
            when (val types = filter.types) {
                TypeSelection.All -> {
                    prefs[Keys.FILTER_TYPES] = ALL
                    prefs.remove(Keys.FILTER_EXTENSIONS)
                }

                is TypeSelection.Selected -> {
                    prefs[Keys.FILTER_TYPES] = MediaKind.entries.filter { it in types.kinds }.joinToString(",")
                    prefs[Keys.FILTER_EXTENSIONS] = types.extensions.map(FileFilter::normalize).distinct()
                        .filter { it.isNotEmpty() }.joinToString(",")
                }
            }
            prefs[Keys.FILTER_RANGE] = filter.range.kind.name
            writeCustomDays(prefs, filter.range as? TimeRange.Custom)
        }
    }

    private fun writeCustomDays(prefs: MutablePreferences, custom: TimeRange.Custom?) {
        if (custom == null) {
            prefs.remove(Keys.FILTER_FROM)
            prefs.remove(Keys.FILTER_TO)
        } else {
            prefs[Keys.FILTER_FROM] = custom.from.toString()
            prefs[Keys.FILTER_TO] = custom.to.toString()
        }
    }

    private fun readFilter(prefs: Preferences): FileFilter {
        val storedTypes = prefs[Keys.FILTER_TYPES] ?: return FileFilter.NEW_SETUP_DEFAULT
        val types = if (storedTypes == ALL) {
            TypeSelection.All
        } else {
            TypeSelection.Selected(
                kinds = storedTypes.split(',').mapNotNull { name -> MediaKind.entries.find { it.name == name } }
                    .filter { it != MediaKind.OTHER }.toSet(),
                extensions = FileFilter.parseExtensions(prefs[Keys.FILTER_EXTENSIONS].orEmpty()),
            )
        }
        val kind = TimeRangeKind.entries.find { it.name == prefs[Keys.FILTER_RANGE] } ?: TimeRangeKind.ALL
        val range = kind.toRange(day(prefs[Keys.FILTER_FROM]), day(prefs[Keys.FILTER_TO])) ?: TimeRange.All
        return FileFilter(types, range)
    }

    private fun day(text: String?): LocalDate? = try {
        text?.let(LocalDate::parse)
    } catch (_: DateTimeParseException) {
        null
    }

    companion object {
        private const val ALL = "ALL"

        /**
         * Sets the filter once (research R13): setups from before the filter keep copying all file types,
         * new setups start with Images and Videos.
         */
        val migrations: List<DataMigration<Preferences>> = listOf(
            object : DataMigration<Preferences> {
                override suspend fun shouldMigrate(currentData: Preferences) = currentData[Keys.FILTER_TYPES] == null

                override suspend fun migrate(currentData: Preferences): Preferences {
                    val existing = currentData[Keys.LOCAL_TREE_URI] != null || currentData[Keys.SMB_HOST] != null
                    return currentData.toMutablePreferences().apply {
                        this[Keys.FILTER_TYPES] = if (existing) ALL else "IMAGE,VIDEO"
                    }
                }

                override suspend fun cleanUp() = Unit
            },
        )
    }
}
