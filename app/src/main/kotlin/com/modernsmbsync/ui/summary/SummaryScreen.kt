package com.modernsmbsync.ui.summary

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.service.CopyNotifications
import com.modernsmbsync.ui.components.readableWidth
import com.modernsmbsync.ui.navigation.Routes

@Composable
fun SummaryRoute(viewModel: SummaryViewModel, onNavigate: (String) -> Unit, onNavigateUp: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SummaryScreen(state, onNavigate, onNavigateUp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    state: SummaryUiState,
    onNavigate: (String) -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.summary_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .readableWidth(),
        ) {
            when (state) {
                SummaryUiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                SummaryUiState.NotFound -> Text(
                    text = stringResource(R.string.summary_not_found),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                )

                is SummaryUiState.Loaded -> Summary(state.operation, state.filteredOut, onNavigate)
            }
        }
    }
}

@Composable
private fun Summary(operation: CopyOperation, filteredOut: Int?, onNavigate: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(operation.status.labelRes()),
            style = MaterialTheme.typography.headlineSmall,
            color = if (operation.status.isProblem()) MaterialTheme.colorScheme.error else Color.Unspecified,
            modifier = Modifier.testTag("summary_status"),
        )
        Text(
            text = "${operation.sourceDisplayPath} → ${operation.targetDisplayPath}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Card {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure(R.string.summary_copied, operation.copiedFiles.toString(), "summary_copied")
                Figure(R.string.summary_skipped, operation.skippedFiles.toString(), "summary_skipped")
                Figure(R.string.summary_failed, operation.failedFiles.toString(), "summary_failed")
                filteredOut?.let { Figure(R.string.summary_filtered, it.toString(), "summary_filtered") }
                Figure(
                    R.string.summary_transferred,
                    CopyNotifications.formatSize(operation.bytesTransferred),
                    "summary_transferred",
                )
                Figure(R.string.summary_duration, CopyNotifications.formatDuration(operation), "summary_duration")
            }
        }
        Button(onClick = { onNavigate(Routes.logs(operation.id)) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.summary_view_logs))
        }
    }
}

@Composable
private fun Figure(@StringRes label: Int, value: String, tag: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag(tag))
    }
}

private fun OperationStatus.isProblem() = this != OperationStatus.COMPLETED && this != OperationStatus.RUNNING

@StringRes
fun OperationStatus.labelRes(): Int = when (this) {
    OperationStatus.RUNNING -> R.string.summary_status_running
    OperationStatus.COMPLETED -> R.string.summary_status_completed
    OperationStatus.COMPLETED_WITH_ERRORS -> R.string.summary_status_with_errors
    OperationStatus.STOPPED_DISK_FULL -> R.string.summary_status_disk_full
    OperationStatus.INTERRUPTED -> R.string.summary_status_interrupted
    OperationStatus.STOPPED_BY_USER -> R.string.summary_status_stopped_by_user
}
