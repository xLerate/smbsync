package com.modernsmbsync.ui.summary

import androidx.lifecycle.ViewModel
import com.modernsmbsync.data.db.OperationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Suppress("UnusedPrivateProperty")
class SummaryViewModel(operationId: String, operationRepository: OperationRepository) : ViewModel() {
    val uiState: StateFlow<SummaryUiState> = MutableStateFlow(SummaryUiState.Loading)
}
