package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

fun homeViewModel(
    settings: FakeSettingsRepository = FakeSettingsRepository(),
    localFiles: FakeLocalFileRepository = FakeLocalFileRepository(),
    credentials: FakeCredentialRepository = FakeCredentialRepository("pw"),
    gateway: FakeSmbGateway = FakeSmbGateway(),
    network: FakeNetworkMonitor = FakeNetworkMonitor(),
    copyState: CopyStateHolder = CopyStateHolder(),
    operations: FakeOperationRepository = FakeOperationRepository(),
    io: CoroutineDispatcher = Dispatchers.Unconfined,
    newOperationId: () -> String = { "op-1" },
) = HomeViewModel(settings, localFiles, credentials, gateway, network, copyState, operations, io, newOperationId)
