package com.modernsmbsync.ui.home

import androidx.annotation.StringRes
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.setup.SetupStep
import com.modernsmbsync.domain.setup.StepState
import com.modernsmbsync.domain.setup.setupSteps
import com.modernsmbsync.ui.localfolder.LocalFolderUiState

data class HomeUiState(
    val local: LocalFolderUiState = LocalFolderUiState.Loading,
    val smbConnection: SmbConnection? = null,
    val hasPassword: Boolean = false,
    val isOnline: Boolean = true,
    val isRunning: Boolean = false,
    val lastOperation: CopyOperation? = null,
    val copyStep: CopyStep = CopyStep.Idle,
    /** The folder pattern below the remote folder (US3); "" when files are mirrored. */
    val pathPattern: String = "",
    val fileFilter: FileFilter = FileFilter.ALL,
) {
    val serverPath: String? get() = smbConnection?.copy(remotePath = "")?.displayPath()

    /** The copy target; null while no server is saved or no folder is selected on it. */
    val destinationPath: String? get() = smbConnection?.takeIf { it.remoteFolderSelected }?.displayPath()

    /** The copy target including the folder pattern, e.g. \\nas\share\Photos\{year}. */
    val confirmTarget: String?
        get() = destinationPath?.let { path ->
            (listOf(path.trimEnd('\\')) + pathPattern.split('/').filter { it.isNotBlank() }).joinToString("\\")
        }

    /** "/root/pattern" as entered (FR-010); null while no folder is selected. */
    val destinationFolder: String?
        get() = smbConnection?.takeIf { it.remoteFolderSelected }?.let { connection ->
            "/" + listOf(connection.remotePath.trim('/'), pathPattern.trim('/')).filter { it.isNotEmpty() }
                .joinToString("/")
        }

    val steps: Map<SetupStep, StepState>
        get() = setupSteps(
            local = when (local) {
                is LocalFolderUiState.Selected -> StepState.READY

                LocalFolderUiState.PermissionNeeded -> StepState.NEEDS_ATTENTION

                is LocalFolderUiState.NotSelected ->
                    if (local.reason == null) StepState.NOT_SET else StepState.NEEDS_ATTENTION

                LocalFolderUiState.Loading -> StepState.NOT_SET
            },
            connection = smbConnection,
            hasPassword = hasPassword,
            isOnline = isOnline,
        )

    val isConfigured: Boolean get() = local is LocalFolderUiState.Selected && smbConnection != null

    /** Local checks that block Copy Now (FR-022); empty while the folder is still being counted. */
    val copyBlockers: List<CopyBlocker>
        get() = buildList {
            if (local !is LocalFolderUiState.Selected && local != LocalFolderUiState.Loading) add(CopyBlocker.FOLDER)
            if (smbConnection == null) add(CopyBlocker.CONFIG)
            if (smbConnection != null && !hasPassword) add(CopyBlocker.PASSWORD)
            if (smbConnection != null && !smbConnection.remoteFolderSelected) add(CopyBlocker.REMOTE_FOLDER)
            if (!isOnline) add(CopyBlocker.OFFLINE)
        }

    val canCopy: Boolean
        get() = !isRunning && local is LocalFolderUiState.Selected && copyBlockers.isEmpty() &&
            copyStep != CopyStep.Checking
}

enum class CopyBlocker { FOLDER, CONFIG, PASSWORD, REMOTE_FOLDER, OFFLINE }

sealed interface CopyStep {
    data object Idle : CopyStep

    /** Server pre-flight is running. */
    data object Checking : CopyStep

    data object Confirm : CopyStep

    data class Failed(@param:StringRes val messageRes: Int) : CopyStep
}

sealed interface HomeEvent {
    data object CopyNow : HomeEvent

    /** The user confirmed the dialog (after the notification permission flow). */
    data object Confirm : HomeEvent

    /** Dismisses the confirmation dialog or the error. */
    data object Dismiss : HomeEvent
}

sealed interface HomeEffect {
    data class StartCopy(val operationId: String) : HomeEffect
}
