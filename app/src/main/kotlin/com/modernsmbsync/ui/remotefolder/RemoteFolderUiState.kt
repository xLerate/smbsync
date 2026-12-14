package com.modernsmbsync.ui.remotefolder

import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable

/**
 * [path] is relative to the share root and `/`-separated; `""` is the share root. [needsSelection] is true
 * after a server or share change, until the user selects a folder.
 */
data class RemoteFolderUiState(
    val share: String = "",
    val path: String = "",
    val listing: Listing = Listing.Loading,
    val host: String = "",
    val needsSelection: Boolean = false,
    val pattern: PatternUiState = PatternUiState(),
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

    val canSelect: Boolean get() = (listing is Listing.Folders || listing == Listing.Empty) && pattern.error == null

    data class Crumb(val label: String, val path: String)

    sealed interface Listing {
        data object Loading : Listing

        data object NotConfigured : Listing

        data object Empty : Listing

        data class Folders(val folders: List<RemoteFolder>) : Listing

        data class Error(val type: SmbErrorType) : Listing
    }
}

/** The optional folder pattern below the selected folder (FR-016..FR-019, FR-024). */
data class PatternUiState(
    val text: String = "",
    val selectionStart: Int = 0,
    val selectionEnd: Int = 0,
    val expanded: Boolean = false,
    val error: PatternResult.Invalid? = null,
    val preview: PatternPreview = PatternPreview.Hidden,
    val showChangeDialog: Boolean = false,
) {
    val hasVariables: Boolean
        get() = (PathPattern.parse(text.trim()) as? PatternResult.Valid)?.pattern?.hasVariables == true
}

sealed interface PatternPreview {
    data object Hidden : PatternPreview

    data object Loading : PatternPreview

    /** A full `\\host\share\…` example path. */
    data class Ready(val path: String) : PatternPreview
}

sealed interface RemoteFolderEvent {
    data class Open(val folder: RemoteFolder) : RemoteFolderEvent

    /** Jumps to a breadcrumb entry. */
    data class NavigateTo(val path: String) : RemoteFolderEvent

    data object Up : RemoteFolderEvent

    data object Retry : RemoteFolderEvent

    data object Select : RemoteFolderEvent

    data object TogglePattern : RemoteFolderEvent

    data class PatternChanged(val text: String, val selectionStart: Int, val selectionEnd: Int) : RemoteFolderEvent

    /** Replaces the current selection with the variable's placeholder. */
    data class InsertVariable(val variable: PatternVariable) : RemoteFolderEvent

    data object ConfirmPatternChange : RemoteFolderEvent

    data object DismissPatternChange : RemoteFolderEvent
}

sealed interface RemoteFolderEffect {
    data object Selected : RemoteFolderEffect
}
