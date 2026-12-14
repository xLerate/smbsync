package com.modernsmbsync.ui.destination

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.ui.remotefolder.FolderBrowser
import com.modernsmbsync.ui.remotefolder.RemoteFolderViewModel

@Composable
fun DestinationRoute(
    viewModel: DestinationViewModel,
    browserViewModel: RemoteFolderViewModel,
    onOpenShare: () -> Unit,
    onNavigateUp: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.chooserOpen) { if (state.chooserOpen) browserViewModel.open() }
    // Leaving the screen saves a valid changed pattern (FR-031).
    DisposableEffect(viewModel) { onDispose { viewModel.onEvent(DestinationEvent.PatternCommitted) } }
    DestinationScreen(
        state = state,
        onEvent = { if (it == DestinationEvent.OpenShare) onOpenShare() else viewModel.onEvent(it) },
        onNavigateUp = onNavigateUp,
        folderChooser = {
            val browser by browserViewModel.uiState.collectAsStateWithLifecycle()
            FolderBrowser(browser, browserViewModel::onEvent, Modifier.fillMaxSize())
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DestinationScreen(
    state: DestinationUiState,
    onEvent: (DestinationEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
    folderChooser: @Composable () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dest_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ShareSection(state, onEvent)
            HorizontalDivider()
            FolderSection(state, onEvent)
            HorizontalDivider()
            Section(R.string.dest_pattern_title, "pattern", state.sectionsEnabled, optional = true) {
                PatternSection(state.pattern, onEvent)
            }
            HorizontalDivider()
            Section(R.string.dest_filter_title, "filter", state.sectionsEnabled) {
                FilterSection(state.filter, onEvent)
            }
        }
    }
    if (state.chooserOpen) FolderChooser(onEvent, folderChooser)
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
private fun ShareSection(state: DestinationUiState, onEvent: (DestinationEvent) -> Unit) {
    val share = state.share
    LinkRow(
        title = R.string.dest_share_title,
        value = when {
            share == null -> stringResource(R.string.dest_not_set)
            share.username.isEmpty() -> share.path
            else -> "${share.path} · ${share.username}"
        },
        warning = false,
        tag = "dest_share",
        onClick = { onEvent(DestinationEvent.OpenShare) },
    )
}

@Composable
private fun FolderSection(state: DestinationUiState, onEvent: (DestinationEvent) -> Unit) {
    if (!state.sectionsEnabled) {
        Section(R.string.dest_folder_title, "folder", enabled = false) {}
        return
    }
    val folder = state.folder
    LinkRow(
        title = R.string.dest_folder_title,
        value = when (folder) {
            FolderUi.NotSelected -> stringResource(R.string.dest_select_folder)
            is FolderUi.Selected -> folder.display
        },
        warning = folder == FolderUi.NotSelected,
        tag = "dest_folder",
        onClick = { onEvent(DestinationEvent.OpenFolderChooser) },
    )
}

@Composable
private fun LinkRow(@StringRes title: Int, value: String, warning: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle(title, enabled = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (warning) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

/** A section edited in place, or its dimmed title with "Choose a share first". */
@Composable
private fun Section(
    @StringRes title: Int,
    name: String,
    enabled: Boolean,
    optional: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (enabled) "dest_$name" else "dest_section_$name")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionTitle(title, enabled, optional)
        if (enabled) {
            content()
        } else {
            Text(
                stringResource(R.string.dest_choose_share_first),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("dest_section_disabled_$name"),
            )
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int, enabled: Boolean, optional: Boolean = false) {
    val text = stringResource(title).uppercase() + if (optional) " " + stringResource(R.string.dest_optional) else ""
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Full-height sheet over the screen; swipe down or ✕ closes it without a change (FR-030). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderChooser(onEvent: (DestinationEvent) -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = { onEvent(DestinationEvent.CloseFolderChooser) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("folder_chooser"),
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            ) {
                Text(
                    stringResource(R.string.folder_chooser_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onEvent(DestinationEvent.CloseFolderChooser) },
                    modifier = Modifier.testTag("folder_chooser_close"),
                ) {
                    Icon(Icons.Filled.Close, stringResource(R.string.folder_chooser_close))
                }
            }
            content()
        }
    }
}
