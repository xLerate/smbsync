package com.modernsmbsync.ui.remotefolder

import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbErrorType

/**
 * The folder chooser on the Destination screen. [path] is relative to the share root and `/`-separated; `""` is
 * the share root. [needsSelection] is true after a server or share change, until the user selects a folder.
 */
data class RemoteFolderUiState(
    val share: String = "",
    val path: String = "",
    val listing: Listing = Listing.Loading,
    val host: String = "",
    val needsSelection: Boolean = false,
    /** The "New folder" dialog, or null while it is closed. */
    val newFolder: NewFolderUi? = null,
) {
    /** `\\\\host\\share`, or empty while the connection is not loaded. */
    val sharePath: String get() = if (host.isEmpty()) "" else "\\\\$host\\$share"

    /** The share root first, then one entry per path segment. */
    val breadcrumb: List<Crumb>
        get() {
            val segments = path.split('/').filter { it.isNotEmpty() }
            return listOf(Crumb(share, "")) +
                segments.mapIndexed { i, name -> Crumb(name, segments.take(i + 1).joinToString("/")) }
        }

    val canGoUp: Boolean get() = path.isNotEmpty() && listing != Listing.NotConfigured

    val canSelect: Boolean get() = listing is Listing.Folders || listing == Listing.Empty

    val canCreateFolder: Boolean get() = canSelect

    data class Crumb(val label: String, val path: String)

    sealed interface Listing {
        data object Loading : Listing

        data object NotConfigured : Listing

        data object Empty : Listing

        data class Folders(val folders: List<RemoteFolder>) : Listing

        data class Error(val type: SmbErrorType) : Listing
    }
}

data class NewFolderUi(
    val name: String = "",
    val invalidName: Boolean = false,
    val creating: Boolean = false,
    val error: SmbErrorType? = null,
) {
    val canCreate: Boolean get() = name.isNotBlank() && !invalidName && !creating
}

sealed interface RemoteFolderEvent {
    data class Open(val folder: RemoteFolder) : RemoteFolderEvent

    /** Jumps to a breadcrumb entry. */
    data class NavigateTo(val path: String) : RemoteFolderEvent

    data object Up : RemoteFolderEvent

    data object Retry : RemoteFolderEvent

    data object Select : RemoteFolderEvent

    data object NewFolder : RemoteFolderEvent

    data class NewFolderNameChanged(val name: String) : RemoteFolderEvent

    data object CreateFolder : RemoteFolderEvent

    data object DismissNewFolder : RemoteFolderEvent
}
