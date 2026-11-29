package com.modernsmbsync.domain.copy

import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.network.NetworkMonitor
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.retry.RetryPolicy

/** Copies a local folder to the SMB target (contracts/service-interfaces.md › CopyEngine, behaviors 1–14). */
class CopyEngine(
    private val localFiles: LocalFileRepository,
    private val smb: SmbGateway,
    private val operations: OperationRepository,
    private val logger: OperationLogger,
    private val network: NetworkMonitor,
    private val retryPolicy: RetryPolicy,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
) {
    suspend fun run(request: CopyRequest, onProgress: (CopyProgress) -> Unit): CopyOperation = TODO()
}
