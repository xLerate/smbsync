package com.modernsmbsync.ui.progress

import androidx.lifecycle.ViewModel
import com.modernsmbsync.domain.copy.CopyStateHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

@Suppress("UnusedPrivateProperty")
class CopyProgressViewModel(private val copyStateHolder: CopyStateHolder) : ViewModel() {
    val uiState: StateFlow<CopyProgressUiState> = MutableStateFlow(CopyProgressUiState())

    val effects: Flow<CopyProgressEffect> = emptyFlow()
}
