package com.modernsmbsync.ui.destination

import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.FilterError
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TimeRangeKind
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable
import java.time.LocalDate

/** The Destination screen: Share · Root folder · Folder pattern · Filter (contracts/ui-contracts.md). */
data class DestinationUiState(
    val share: ShareUi? = null,
    val folder: FolderUi = FolderUi.NotSelected,
    val pattern: PatternUiState = PatternUiState(),
    val filter: FilterUi = FilterUi(),
    val chooserOpen: Boolean = false,
    /** FR-024: shown once after a changed pattern was saved while earlier copies exist. */
    val patternNotice: Boolean = false,
) {
    /** Root folder, pattern and filter need a share first. */
    val sectionsEnabled: Boolean get() = share != null
}

/** [path] is `\\host\share`. */
data class ShareUi(val path: String, val username: String)

sealed interface FolderUi {
    data object NotSelected : FolderUi

    /** [path] is relative to the share root and `/`-separated; `""` is the root. */
    data class Selected(val path: String) : FolderUi {
        val display: String get() = "/$path"
    }
}

/** The optional folder pattern below the root folder (FR-016..FR-019, FR-024, FR-031). */
data class PatternUiState(
    val text: String = "",
    val selectionStart: Int = 0,
    val selectionEnd: Int = 0,
    val error: PatternResult.Invalid? = null,
    val preview: PatternPreview = PatternPreview.Hidden,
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

/** The filter as edited; [extensions] is the field text, [from]/[to] are kept while another range is chosen. */
data class FilterUi(
    val allTypes: Boolean = false,
    val kinds: Set<MediaKind> = setOf(MediaKind.IMAGE, MediaKind.VIDEO),
    val extensions: String = "",
    val range: TimeRangeKind = TimeRangeKind.ALL,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val error: FilterError? = null,
) {
    /** "All file types" disables the kind checkboxes and the extension field. */
    val typesEnabled: Boolean get() = !allTypes

    /** The filter this state describes, or null while a Custom range lacks a day. */
    fun toFilter(): FileFilter? {
        val types = if (allTypes) {
            TypeSelection.All
        } else {
            TypeSelection.Selected(kinds, FileFilter.parseExtensions(extensions))
        }
        val timeRange: TimeRange = range.toRange(from, to) ?: return null
        return FileFilter(types, timeRange)
    }

    companion object {
        fun of(filter: FileFilter): FilterUi {
            val types = filter.types
            val custom = filter.range as? TimeRange.Custom
            return FilterUi(
                allTypes = types == TypeSelection.All,
                kinds = (types as? TypeSelection.Selected)?.kinds ?: setOf(MediaKind.IMAGE, MediaKind.VIDEO),
                extensions = (types as? TypeSelection.Selected)?.extensions?.let(
                    FileFilter::formatExtensions,
                ).orEmpty(),
                range = filter.range.kind,
                from = custom?.from,
                to = custom?.to,
            )
        }
    }
}

sealed interface DestinationEvent {
    data object OpenShare : DestinationEvent

    data object OpenFolderChooser : DestinationEvent

    data object CloseFolderChooser : DestinationEvent

    data class FolderSelected(val path: String) : DestinationEvent

    /** Carries the selection so chips insert at the cursor. */
    data class PatternChanged(val text: String, val selectionStart: Int, val selectionEnd: Int) : DestinationEvent

    /** Replaces the current selection with the variable's placeholder. */
    data class InsertVariable(val variable: PatternVariable) : DestinationEvent

    /** Focus loss, Done or leaving the screen. */
    data object PatternCommitted : DestinationEvent

    data object NoticeDismissed : DestinationEvent

    data class ToggleAllTypes(val on: Boolean) : DestinationEvent

    data class ToggleKind(val kind: MediaKind) : DestinationEvent

    data class ExtensionsChanged(val text: String) : DestinationEvent

    /** Focus loss or Done in the extension field. */
    data object ExtensionsCommitted : DestinationEvent

    data class RangeSelected(val range: TimeRangeKind) : DestinationEvent

    data class CustomFrom(val date: LocalDate) : DestinationEvent

    data class CustomTo(val date: LocalDate) : DestinationEvent
}
