package com.modernsmbsync.ui.localfolder

import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.domain.model.LocalFolder
import kotlinx.coroutines.CancellationException

sealed interface LocalFolderUiState {
    data class NotSelected(val reason: NotSelectedReason? = null) : LocalFolderUiState

    data object Loading : LocalFolderUiState

    data class Selected(val displayPath: String, val fileCount: Int, val totalSizeBytes: Long) : LocalFolderUiState

    /** The picker was cancelled or access was denied (US1 scenario 5). */
    data object PermissionNeeded : LocalFolderUiState
}

enum class NotSelectedReason { ACCESS_REMOVED, READ_FAILED }

sealed interface LocalFolderEvent {
    data object PickFolder : LocalFolderEvent

    data object Retry : LocalFolderEvent

    /** Picker result; `null` when cancelled. */
    data class FolderPicked(val treeUri: String?) : LocalFolderEvent
}

sealed interface LocalFolderEffect {
    data object LaunchPicker : LocalFolderEffect
}

/** Resolves a persisted folder to a state; a folder without a persisted permission counts as not selected. */
suspend fun LocalFileRepository.describe(folder: LocalFolder?): LocalFolderUiState = when {
    folder == null -> LocalFolderUiState.NotSelected()

    !hasPermission(folder.treeUri) -> LocalFolderUiState.NotSelected(NotSelectedReason.ACCESS_REMOVED)

    else -> try {
        val stats = stats(folder.treeUri)
        LocalFolderUiState.Selected(folder.displayPath, stats.fileCount, stats.totalSizeBytes)
    } catch (e: CancellationException) {
        throw e
    } catch (_: SecurityException) {
        LocalFolderUiState.NotSelected(NotSelectedReason.ACCESS_REMOVED)
    } catch (_: Exception) {
        LocalFolderUiState.NotSelected(NotSelectedReason.READ_FAILED)
    }
}
