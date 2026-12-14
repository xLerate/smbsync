package com.modernsmbsync

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.wifi.WifiManager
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
import com.modernsmbsync.data.db.LogRepository
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.db.RoomLogRepository
import com.modernsmbsync.data.db.RoomOperationRepository
import com.modernsmbsync.data.discovery.CompositeServerDiscovery
import com.modernsmbsync.data.discovery.ConnectivityLocalNetworkProvider
import com.modernsmbsync.data.discovery.NsdServerDiscovery
import com.modernsmbsync.data.discovery.ServerDiscovery
import com.modernsmbsync.data.discovery.WifiMulticastLockFactory
import com.modernsmbsync.data.discovery.WsDiscoveryProbe
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.local.SafLocalFileRepository
import com.modernsmbsync.data.media.AndroidMediaDateReader
import com.modernsmbsync.data.media.MediaDateReader
import com.modernsmbsync.data.media.RetrieverVideoDateSource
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
import com.modernsmbsync.domain.copy.CopyEngine
import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.domain.copy.InterruptedOperationDetector
import com.modernsmbsync.domain.copy.OperationLogger
import com.modernsmbsync.domain.copy.RunControl
import com.modernsmbsync.domain.pattern.TargetPathResolver
import com.modernsmbsync.domain.retry.RetryPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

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
    /** DNS-SD and WS-Discovery merged (research R1); never touches credentials. */
    val serverDiscovery: ServerDiscovery = CompositeServerDiscovery(
        listOf(
            NsdServerDiscovery(context.getSystemService(NsdManager::class.java)),
            WsDiscoveryProbe(
                WifiMulticastLockFactory(context.applicationContext.getSystemService(WifiManager::class.java)),
                dispatchers.io,
            ),
        ),
        ConnectivityLocalNetworkProvider(context.getSystemService(ConnectivityManager::class.java)),
    ),
    val database: AppDatabase =
        Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build(),
    val localFileRepository: LocalFileRepository =
        SafLocalFileRepository(context.applicationContext.contentResolver, dispatchers),
    val mediaDateReader: MediaDateReader = AndroidMediaDateReader(
        localFileRepository::openInput,
        RetrieverVideoDateSource(context.applicationContext),
        dispatchers,
    ),
    /** Outlives screens and the copy service; used for log flushes and start-up work. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatchers.io),
    val operationRepository: OperationRepository = RoomOperationRepository(database),
    val logRepository: LogRepository = RoomLogRepository(database, dispatchers.io),
    val operationLogger: OperationLogger = OperationLogger(logRepository, clock, applicationScope),
    val runControl: RunControl = RunControl(),
    val copyEngine: CopyEngine = CopyEngine(
        localFileRepository,
        smbGateway,
        operationRepository,
        operationLogger,
        networkMonitor,
        RetryPolicy(),
        clock,
        dispatchers,
        settingsRepository,
        TargetPathResolver(mediaDateReader),
        runControl = runControl,
    ),
    val copyStateHolder: CopyStateHolder = CopyStateHolder(),
    val interruptedOperationDetector: InterruptedOperationDetector =
        InterruptedOperationDetector(operationRepository, operationLogger, clock),
)
