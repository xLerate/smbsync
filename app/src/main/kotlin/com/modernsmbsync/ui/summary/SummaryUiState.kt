package com.modernsmbsync.ui.summary

import com.modernsmbsync.domain.model.CopyOperation

sealed interface SummaryUiState {
    data object Loading : SummaryUiState

    /** The operation was pruned or never existed. */
    data object NotFound : SummaryUiState

    data class Loaded(val operation: CopyOperation) : SummaryUiState {
        /** Files the filter left out; null when none, so the row is hidden. */
        val filteredOut: Int? get() = operation.filteredFiles.takeIf { it > 0 }
    }
}
