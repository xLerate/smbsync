package com.modernsmbsync.ui.remotefolder

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Suppress("UNUSED_PARAMETER")
@Composable
fun RemoteFolderRoute(viewModel: RemoteFolderViewModel, onNavigateUp: () -> Unit, onSelected: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
fun RemoteFolderScreen(
    state: RemoteFolderUiState,
    onEvent: (RemoteFolderEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
) = Unit
