package com.modernsmbsync.ui.progress

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.service.CopyNotifications.Companion.formatSize

@Composable
fun CopyProgressRoute(viewModel: CopyProgressViewModel, onNavigateUp: () -> Unit, onFinished: (String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CopyProgressEffect.ShowSummary -> onFinished(effect.operationId)
            }
        }
    }
    CopyProgressScreen(state, onNavigateUp)
}

/** No cancel button: copies run unattended to the end (spec US4). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CopyProgressScreen(state: CopyProgressUiState, onNavigateUp: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.progress_title)) },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val progress = state.progress
            if (progress == null) {
                Text(stringResource(R.string.progress_starting), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                ProgressDetails(progress, state.percent)
            }
        }
    }
}

@Composable
private fun ProgressDetails(progress: CopyProgress, percent: Int) {
    val title = if (progress.phase == CopyPhase.READING_DATES) {
        stringResource(R.string.progress_phase_reading_dates, progress.processedFiles, progress.totalFiles)
    } else {
        stringResource(progress.phase.labelRes())
    }
    Text(title, style = MaterialTheme.typography.titleMedium)
    progress.currentFile?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
    }
    LinearProgressIndicator(progress = { percent / PERCENT }, modifier = Modifier.fillMaxWidth())
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            pluralStringResource(
                R.plurals.progress_files,
                progress.totalFiles,
                progress.processedFiles,
                progress.totalFiles,
            ),
        )
        Text(stringResource(R.string.progress_percent, percent))
    }
    Text(
        stringResource(
            R.string.progress_bytes,
            formatSize(progress.bytesTransferred),
            formatSize(progress.totalBytes),
        ),
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.progress_speed, formatSize(progress.bytesPerSecond)))
        Text(etaText(progress.etaSeconds))
    }
}

@Composable
private fun etaText(etaSeconds: Long?): String {
    if (etaSeconds == null) return stringResource(R.string.progress_eta_calculating)
    val minutes = ((etaSeconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE).toInt().coerceAtLeast(1)
    return if (minutes < MINUTES_PER_HOUR) {
        stringResource(R.string.progress_eta_minutes, minutes)
    } else {
        stringResource(R.string.progress_eta_hours, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
    }
}

@StringRes
private fun CopyPhase.labelRes(): Int = when (this) {
    CopyPhase.PREPARING -> R.string.progress_phase_preparing
    CopyPhase.READING_DATES -> R.string.progress_phase_reading_dates
    CopyPhase.SCANNING_REMOTE -> R.string.progress_phase_scanning
    CopyPhase.COPYING -> R.string.progress_phase_copying
    CopyPhase.WAITING_FOR_NETWORK -> R.string.progress_phase_waiting
    CopyPhase.PAUSED -> R.string.progress_phase_paused
    CopyPhase.FINISHING -> R.string.progress_phase_finishing
    CopyPhase.DONE -> R.string.progress_phase_done
}

private const val PERCENT = 100f
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60
