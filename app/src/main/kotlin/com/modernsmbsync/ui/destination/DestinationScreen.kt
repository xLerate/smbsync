package com.modernsmbsync.ui.destination

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.ui.components.AppSnackbarHost
import com.modernsmbsync.ui.components.BackTopBar
import com.modernsmbsync.ui.components.EditorScreen
import com.modernsmbsync.ui.components.HubRow
import com.modernsmbsync.ui.components.readableWidth
import com.modernsmbsync.ui.components.rememberSnackbarHost
import kotlinx.coroutines.launch

@Composable
fun DestinationRoute(
    viewModel: DestinationViewModel,
    onNavigate: (DestinationEvent) -> Unit,
    onNavigateUp: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DestinationScreen(
        state = state,
        onEvent = {
            viewModel.onEvent(it)
            if (it.isNavigation()) onNavigate(it)
        },
        onNavigateUp = onNavigateUp,
    )
}

private fun DestinationEvent.isNavigation() = this == DestinationEvent.OpenShare ||
    this == DestinationEvent.OpenFolder ||
    this == DestinationEvent.OpenPattern ||
    this == DestinationEvent.OpenFilter

/** The Destination hub: one row per section, each opening its own screen (FR-045, R5). */
@Composable
fun DestinationScreen(
    state: DestinationUiState,
    onEvent: (DestinationEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
) {
    val snackbar = rememberSnackbarHost()
    val savedText = stringResource(R.string.dest_saved)
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.savedMessage) {
        if (state.savedMessage) {
            // Shown in its own coroutine: consuming the flag restarts this effect.
            scope.launch { snackbar.showSnackbar(savedText) }
            onEvent(DestinationEvent.SavedMessageShown)
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = { BackTopBar(stringResource(R.string.dest_title), onNavigateUp) },
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .readableWidth(),
        ) {
            val share = state.share
            val disabled = if (state.sectionsEnabled) null else stringResource(R.string.dest_choose_share_first)
            HubRow(
                title = stringResource(R.string.dest_share_title),
                value = when {
                    share == null -> stringResource(R.string.dest_not_set)
                    share.username.isEmpty() -> share.path
                    else -> "${share.path} · ${share.username}"
                },
                tag = "dest_share",
                onClick = { onEvent(DestinationEvent.OpenShare) },
            )
            HorizontalDivider()
            val folder = state.folder
            HubRow(
                title = stringResource(R.string.dest_folder_title),
                value = when (folder) {
                    FolderUi.NotSelected -> stringResource(R.string.dest_select_folder)
                    is FolderUi.Selected -> folder.display
                },
                warning = folder == FolderUi.NotSelected,
                tag = "dest_folder",
                disabledReason = disabled,
                onClick = { onEvent(DestinationEvent.OpenFolder) },
            )
            HorizontalDivider()
            HubRow(
                title = stringResource(R.string.dest_pattern_title),
                value = state.savedPattern.ifEmpty { stringResource(R.string.dest_pattern_none) },
                tag = "dest_pattern",
                disabledReason = disabled,
                onClick = { onEvent(DestinationEvent.OpenPattern) },
            )
            HorizontalDivider()
            HubRow(
                title = stringResource(R.string.dest_filter_title),
                value = (state.savedFilter ?: FileFilter.ALL).let { it.summary() ?: FileFilter.ALL_SUMMARY },
                tag = "dest_filter",
                disabledReason = disabled,
                onClick = { onEvent(DestinationEvent.OpenFilter) },
            )
        }
    }
}

@Composable
fun PatternEditorRoute(viewModel: DestinationViewModel, onNavigateUp: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.effects.collect { onNavigateUp() } }
    PatternEditorScreen(state, viewModel::onEvent, onNavigateUp = onNavigateUp)
}

/** The folder pattern editor (FR-016–FR-019, FR-024, FR-047). */
@Composable
fun PatternEditorScreen(
    state: DestinationUiState,
    onEvent: (DestinationEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
) {
    EditorScreen(
        title = stringResource(R.string.dest_pattern_title),
        dirty = state.patternDirty,
        canSave = state.canSavePattern,
        onSave = { onEvent(DestinationEvent.SavePattern) },
        onBack = onNavigateUp,
        modifier = modifier,
    ) {
        PatternSection(state.pattern, onEvent)
    }
    if (state.patternNotice) {
        AlertDialog(
            onDismissRequest = { onEvent(DestinationEvent.NoticeDismissed) },
            text = { Text(stringResource(R.string.pattern_change_message)) },
            confirmButton = {
                TextButton(onClick = { onEvent(DestinationEvent.NoticeDismissed) }) {
                    Text(stringResource(R.string.btn_ok))
                }
            },
        )
    }
}

@Composable
fun FilterEditorRoute(viewModel: DestinationViewModel, onNavigateUp: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.effects.collect { onNavigateUp() } }
    FilterEditorScreen(state, viewModel::onEvent, onNavigateUp = onNavigateUp)
}

/** The file type and time range editor (FR-032–FR-035, FR-047). */
@Composable
fun FilterEditorScreen(
    state: DestinationUiState,
    onEvent: (DestinationEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
) {
    EditorScreen(
        title = stringResource(R.string.dest_filter_title),
        dirty = state.filterDirty,
        canSave = state.canSaveFilter,
        onSave = { onEvent(DestinationEvent.SaveFilter) },
        onBack = onNavigateUp,
        modifier = modifier,
    ) {
        FilterSection(state.filter, onEvent)
    }
}
