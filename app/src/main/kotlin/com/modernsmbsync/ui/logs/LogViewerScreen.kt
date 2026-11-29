package com.modernsmbsync.ui.logs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Suppress("UnusedParameter")
@Composable
fun LogViewerScreen(
    state: LogViewerUiState,
    onEvent: (LogViewerEvent) -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) = Unit
