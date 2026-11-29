package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import kotlinx.coroutines.CancellationException

/** [credential] is wiped when the run ends. */
data class CopyRequest(
    val operationId: String,
    val localFolder: LocalFolder,
    val connection: SmbConnection,
    val credential: SmbCredential,
)

/** Cancels a run because Android's foreground-service time limit was reached (research.md R3). */
class CopyTimeLimitException : CancellationException("Android time limit reached")
