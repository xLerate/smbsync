package com.modernsmbsync.ui.logs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.ui.components.readableWidth

@Composable
fun LogViewerRoute(viewModel: LogViewerViewModel, onNavigateUp: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        viewModel.onEvent(LogViewerEvent.ExportTo(it?.toString()))
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is LogViewerEffect.ChooseExportFile -> exportLauncher.launch(effect.defaultName)
            }
        }
    }
    LogViewerScreen(state, viewModel::onEvent, onNavigateUp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewerScreen(
    state: LogViewerUiState,
    onEvent: (LogViewerEvent) -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    val exportMessage = state.exportMessage?.let { stringResource(it) }
    LaunchedEffect(exportMessage) {
        exportMessage?.let {
            snackbar.showSnackbar(it)
            onEvent(LogViewerEvent.MessageShown)
        }
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.logs_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    IconButton(onClick = { onEvent(LogViewerEvent.Export) }) {
                        Icon(Icons.Filled.Share, stringResource(R.string.logs_export))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .readableWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LogSeverity.entries.forEach { severity ->
                    FilterChip(
                        selected = severity in state.selected,
                        onClick = { onEvent(LogViewerEvent.ToggleSeverity(severity)) },
                        label = { Text(stringResource(severity.labelRes())) },
                        modifier = Modifier.testTag("log_filter_${severity.name}"),
                    )
                }
            }
            if (state.entries.isEmpty()) {
                Text(
                    text = stringResource(
                        if (LogSeverity.INFO in
                            state.selected
                        ) {
                            R.string.logs_empty
                        } else {
                            R.string.logs_empty_without_info
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp).testTag("log_empty"),
                )
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.entries, key = { it.id }) { row ->
                    LogRowItem(row)
                    HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun LogRowItem(row: LogRow) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(row.severity.labelRes()),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = row.severity.color(),
                modifier = Modifier.testTag("log_severity_${row.id}"),
            )
            Text(row.time, style = MaterialTheme.typography.labelMedium)
        }
        row.path?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text(row.message, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LogSeverity.color(): Color = when (this) {
    LogSeverity.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    LogSeverity.WARNING -> MaterialTheme.colorScheme.tertiary
    LogSeverity.ERROR, LogSeverity.CRITICAL -> MaterialTheme.colorScheme.error
}

@StringRes
private fun LogSeverity.labelRes(): Int = when (this) {
    LogSeverity.INFO -> R.string.severity_info
    LogSeverity.WARNING -> R.string.severity_warning
    LogSeverity.ERROR -> R.string.severity_error
    LogSeverity.CRITICAL -> R.string.severity_critical
}
