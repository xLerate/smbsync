package com.modernsmbsync.ui.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.db.OperationRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SummaryViewModel(operationId: String, operationRepository: OperationRepository) : ViewModel() {
    val uiState: StateFlow<SummaryUiState> = operationRepository.observe(operationId)
        .map { operation -> operation?.let(SummaryUiState::Loaded) ?: SummaryUiState.NotFound }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SummaryUiState.Loading)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
