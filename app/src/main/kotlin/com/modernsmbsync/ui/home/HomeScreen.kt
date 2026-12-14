package com.modernsmbsync.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.setup.SetupStep
import com.modernsmbsync.domain.setup.StepState
import com.modernsmbsync.service.CopyNotifications
import com.modernsmbsync.service.CopyService
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.localfolder.messageRes
import com.modernsmbsync.ui.navigation.Routes
import com.modernsmbsync.ui.summary.labelRes

@Composable
fun HomeRoute(viewModel: HomeViewModel, onNavigate: (String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is HomeEffect.StartCopy -> {
                    CopyService.start(context, effect.operationId)
                    onNavigate(Routes.COPY_PROGRESS)
                }
            }
        }
    }
    HomeScreen(state = state, onNavigate = onNavigate, onEvent = viewModel::onEvent)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    onEvent: (HomeEvent) -> Unit = {},
) {
    val context = LocalContext.current
    var showRationale by rememberSaveable { mutableStateOf(false) }
    var notificationsPrompted by rememberSaveable { mutableStateOf(false) }
    var notificationsDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsDenied = !granted
        onEvent(HomeEvent.Confirm)
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                CopySection(
                    state = state,
                    notificationsDenied = notificationsDenied,
                    onNavigate = onNavigate,
                    onEvent = onEvent,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(16.dp),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.lastOperation?.takeUnless { state.isRunning }?.let { LastCopyCard(it, onNavigate) }

            LocalFolderCard(
                local = state.local,
                stepState = state.steps.getValue(SetupStep.LOCAL_FOLDER),
                onClick = { onNavigate(Routes.LOCAL_FOLDER) },
            )

            DestinationCard(state, onNavigate)
        }
    }

    (state.copyStep as? CopyStep.Confirm)?.let { confirm ->
        ConfirmDialog(
            confirm = confirm,
            target = state.destinationPath.orEmpty(),
            onConfirm = {
                if (!notificationsPrompted && needsNotificationPermission(context)) {
                    showRationale = true
                } else {
                    onEvent(HomeEvent.Confirm)
                }
            },
            onDismiss = { onEvent(HomeEvent.Dismiss) },
        )
    }

    if (showRationale) {
        val proceed = {
            showRationale = false
            notificationsPrompted = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onEvent(HomeEvent.Confirm)
            }
        }
        AlertDialog(
            onDismissRequest = proceed,
            title = { Text(stringResource(R.string.home_notification_rationale_title)) },
            text = { Text(stringResource(R.string.home_notification_rationale)) },
            confirmButton = {
                TextButton(onClick = proceed) { Text(stringResource(R.string.home_notification_continue)) }
            },
        )
    }
}

private fun needsNotificationPermission(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
    PackageManager.PERMISSION_GRANTED

@Composable
private fun CopySection(
    state: HomeUiState,
    notificationsDenied: Boolean,
    onNavigate: (String) -> Unit,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.testTag("step_copy"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StepHeader(number = 3, title = stringResource(R.string.step_copy), step = SetupStep.COPY, state = state)
        state.copyBlockers.forEach { blocker ->
            Text(
                text = stringResource(blocker.messageRes()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when (val step = state.copyStep) {
            CopyStep.Checking -> Row(
                modifier = Modifier.testTag("home_copy_checking"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Text(stringResource(R.string.home_copy_checking))
            }

            is CopyStep.Failed -> Text(
                text = stringResource(step.messageRes),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("home_copy_error"),
            )

            else -> Unit
        }
        if (notificationsDenied) {
            Text(
                text = stringResource(R.string.home_notifications_denied),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(
            onClick = { if (state.isRunning) onNavigate(Routes.COPY_PROGRESS) else onEvent(HomeEvent.CopyNow) },
            enabled = state.isRunning || state.canCopy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Text(
                text = stringResource(if (state.isRunning) R.string.home_copy_in_progress else R.string.btn_copy_now),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@StringRes
private fun CopyBlocker.messageRes(): Int = when (this) {
    CopyBlocker.FOLDER -> R.string.home_blocker_folder
    CopyBlocker.CONFIG -> R.string.home_blocker_config
    CopyBlocker.PASSWORD -> R.string.home_blocker_password
    CopyBlocker.REMOTE_FOLDER -> R.string.home_blocker_remote_folder
    CopyBlocker.OFFLINE -> R.string.home_blocker_offline
}

@Composable
private fun ConfirmDialog(confirm: CopyStep.Confirm, target: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_confirm_title)) },
        text = {
            Text(
                pluralStringResource(
                    R.plurals.home_confirm_message,
                    confirm.fileCount,
                    confirm.fileCount,
                    CopyNotifications.formatSize(confirm.totalSizeBytes),
                    target,
                ),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.home_confirm_start)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

@Composable
private fun LastCopyCard(operation: CopyOperation, onNavigate: (String) -> Unit) {
    val interrupted = operation.status == OperationStatus.INTERRUPTED
    Card(
        onClick = { onNavigate(Routes.summary(operation.id)) },
        colors = if (interrupted) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (interrupted) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null)
                    Text(stringResource(R.string.home_interrupted), style = MaterialTheme.typography.titleMedium)
                }
                TextButton(onClick = { onNavigate(Routes.logs(operation.id)) }) {
                    Text(stringResource(R.string.home_view_log))
                }
            } else {
                Text(stringResource(R.string.home_last_copy), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(operation.status.labelRes()), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun LocalFolderCard(local: LocalFolderUiState, stepState: StepState, onClick: () -> Unit) {
    val selected = local as? LocalFolderUiState.Selected
    StepCard(
        number = 1,
        title = stringResource(R.string.local_folder_title),
        step = SetupStep.LOCAL_FOLDER,
        stepState = stepState,
        value = when (local) {
            is LocalFolderUiState.Selected -> local.displayPath
            LocalFolderUiState.Loading -> stringResource(R.string.local_folder_loading)
            else -> stringResource(R.string.local_folder_not_selected)
        },
        valueTag = "home_local_path".takeIf { selected != null },
        details = when (local) {
            is LocalFolderUiState.Selected ->
                pluralStringResource(R.plurals.local_folder_file_count, local.fileCount, local.fileCount)

            is LocalFolderUiState.NotSelected ->
                stringResource(local.reason?.messageRes() ?: R.string.local_folder_select_home)

            LocalFolderUiState.PermissionNeeded -> stringResource(R.string.local_folder_select_home)

            LocalFolderUiState.Loading -> null
        },
        detailsTag = "home_local_count".takeIf { selected != null },
        onClick = onClick,
    )
}

/** Server, share and remote folder as one step (FR-009); taps go to the server form only while none is saved. */
@Composable
private fun DestinationCard(state: HomeUiState, onNavigate: (String) -> Unit) {
    val connection = state.smbConnection
    val destination = state.destinationPath
    StepCard(
        number = 2,
        title = stringResource(R.string.step_destination),
        step = SetupStep.DESTINATION,
        stepState = state.steps.getValue(SetupStep.DESTINATION),
        value = when {
            connection == null -> stringResource(R.string.destination_not_set)
            destination == null -> stringResource(R.string.destination_select_folder, state.serverPath.orEmpty())
            else -> stringResource(R.string.destination_detail, destination, connection.username)
        },
        valueTag = "home_destination_path".takeIf { destination != null },
        details = pathPatternLine(state.pathPattern.takeIf { destination != null }),
        detailsTag = "home_path_pattern",
        warning = stringResource(R.string.destination_password_missing).takeIf {
            connection != null &&
                !state.hasPassword
        },
        onClick = { onNavigate(if (connection == null) Routes.SMB_CONFIG else Routes.REMOTE_FOLDER) },
    )
}

private fun SetupStep.tagName() = when (this) {
    SetupStep.LOCAL_FOLDER -> "local"
    SetupStep.DESTINATION -> "destination"
    SetupStep.COPY -> "copy"
}

@Composable
private fun StepStateIcon(step: SetupStep, state: StepState) {
    val (icon, description) = when (state) {
        StepState.READY -> Icons.Filled.CheckCircle to R.string.step_state_ready
        StepState.NEEDS_ATTENTION -> Icons.Filled.Warning to R.string.step_state_needs_attention
        StepState.NOT_SET -> Icons.Filled.RadioButtonUnchecked to R.string.step_state_not_set
        StepState.BLOCKED -> Icons.Filled.Lock to R.string.step_state_blocked
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(description),
        tint = when (state) {
            StepState.READY -> MaterialTheme.colorScheme.primary
            StepState.NEEDS_ATTENTION -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.testTag("step_state_${step.tagName()}"),
    )
}

@Composable
private fun StepHeader(number: Int, title: String, step: SetupStep, state: HomeUiState) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        StepStateIcon(step, state.steps.getValue(step))
        Text(text = stringResource(R.string.step_title, number, title), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun StepCard(
    number: Int,
    title: String,
    step: SetupStep,
    stepState: StepState,
    value: String,
    details: String?,
    onClick: () -> Unit,
    valueTag: String? = null,
    detailsTag: String? = null,
    warning: String? = null,
) {
    Card(onClick = onClick, modifier = Modifier.testTag("step_${step.tagName()}")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepStateIcon(step, stepState)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.step_title, number, title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = valueTag?.let { Modifier.testTag(it) } ?: Modifier,
                )
                details?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = detailsTag?.let { tag -> Modifier.testTag(tag) } ?: Modifier,
                    )
                }
                warning?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "→ Photos/{year}/{month}" below the remote folder, or null without a pattern (US3). */
private fun pathPatternLine(pattern: String?): String? = pattern?.takeIf { it.isNotEmpty() }?.let { "→ $it" }
