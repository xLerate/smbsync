package com.modernsmbsync

import android.content.Context
import android.net.ConnectivityManager
import androidx.room.Room
import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.core.Clock
import com.modernsmbsync.core.SystemClock
import com.modernsmbsync.core.defaultAppDispatchers
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.credentials.KeystoreCipher
import com.modernsmbsync.data.credentials.KeystoreCredentialRepository
import com.modernsmbsync.data.credentials.credentialsDataStore
import com.modernsmbsync.data.db.AppDatabase
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.local.SafLocalFileRepository
import com.modernsmbsync.data.network.ConnectivityNetworkMonitor
import com.modernsmbsync.data.network.NetworkMonitor
import com.modernsmbsync.data.settings.DataStoreSettingsRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.settings.settingsDataStore
import com.modernsmbsync.data.smb.ResourceSmbErrorMessages
import com.modernsmbsync.data.smb.SmbEndpointConfig
import com.modernsmbsync.data.smb.SmbErrorMapper
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbjGateway

/** Manual DI: real defaults, overridable per parameter in tests. */
class AppContainer(
    context: Context,
    val dispatchers: AppDispatchers = defaultAppDispatchers(),
    val clock: Clock = SystemClock,
    val settingsRepository: SettingsRepository =
        DataStoreSettingsRepository(context.applicationContext.settingsDataStore),
    val credentialRepository: CredentialRepository =
        KeystoreCredentialRepository(context.applicationContext.credentialsDataStore, KeystoreCipher()),
    val smbGateway: SmbGateway = SmbjGateway(
        SmbEndpointConfig.fromBuildConfig(),
        SmbErrorMapper(ResourceSmbErrorMessages(context.resources)),
        dispatchers,
    ),
    val networkMonitor: NetworkMonitor =
        ConnectivityNetworkMonitor(context.getSystemService(ConnectivityManager::class.java)),
    val database: AppDatabase =
        Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, AppDatabase.NAME).build(),
    val localFileRepository: LocalFileRepository =
        SafLocalFileRepository(context.applicationContext.contentResolver, dispatchers),
)
