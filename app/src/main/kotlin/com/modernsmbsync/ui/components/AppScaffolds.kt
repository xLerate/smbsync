package com.modernsmbsync.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R

/*
 * The app-wide interaction patterns (contracts/ui-contracts.md, rules R1–R7): every configuration or choice is a
 * full screen with ←, pickers share [PickerScreen], editors share [EditorScreen], hubs use [HubRow].
 */

private const val DIMMED_ALPHA = 0.5f

private val READABLE_WIDTH = 600.dp

/** Full width on phones; on tablets and in landscape the content stays a centered 600 dp column (F-10). */
fun Modifier.readableWidth(): Modifier = fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = READABLE_WIDTH)
    .fillMaxWidth()

/** The top bar every screen uses: title, ← and optional actions (R1). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("nav_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
            }
        },
        actions = { actions() },
    )
}

/** The status line of a picker: what is going on, and Retry after an error (R3). */
sealed interface PickerStatus {
    data object None : PickerStatus

    data class Loading(val text: String) : PickerStatus

    data class Message(val text: String) : PickerStatus

    data class Error(val text: String) : PickerStatus
}

/**
 * One layout for choosing a server, a share or a remote folder (R3): ← cancels, ⟳ reloads (or ✕ stops a running
 * search), a status line, the entries, and an optional footer such as "Enter manually" or "Use this folder".
 */
@Composable
fun PickerScreen(
    title: String,
    tag: String,
    status: PickerStatus,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onStop: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = onRefresh,
    header: @Composable ColumnScope.() -> Unit = {},
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onBack)
    val loading = status is PickerStatus.Loading
    Scaffold(
        modifier = modifier.testTag(tag),
        topBar = {
            BackTopBar(title, onBack) {
                if (loading && onStop != null) {
                    IconButton(onClick = onStop, modifier = Modifier.testTag("picker_stop")) {
                        Icon(Icons.Filled.Close, stringResource(R.string.picker_stop))
                    }
                } else {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !loading,
                        modifier = Modifier.testTag("picker_refresh"),
                    ) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.picker_refresh))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .readableWidth(),
        ) {
            header()
            StatusLine(status, onRetry)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { content() }
            HorizontalDivider()
            Column(modifier = Modifier.navigationBarsPadding()) { footer() }
        }
    }
}

@Composable
private fun StatusLine(status: PickerStatus, onRetry: (() -> Unit)?) {
    when (status) {
        PickerStatus.None -> Unit

        is PickerStatus.Loading -> Column(
            modifier = Modifier.testTag("picker_status").semantics(mergeDescendants = true) {
            },
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                status.text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        is PickerStatus.Message -> Text(
            status.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(16.dp)
                .testTag("picker_status"),
        )

        is PickerStatus.Error -> Column(
            modifier = Modifier
                .padding(16.dp)
                .testTag("picker_status"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(status.text, color = MaterialTheme.colorScheme.error)
            if (onRetry != null) {
                OutlinedButton(onClick = onRetry, modifier = Modifier.testTag("picker_retry")) {
                    Text(stringResource(R.string.picker_retry))
                }
            }
        }
    }
}

/** A picker entry: tap picks it; the current value has ✓ (R3). */
@Composable
fun PickerRow(
    title: String,
    tag: String,
    onClick: () -> Unit,
    supporting: String? = null,
    current: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = leading,
        trailingContent = if (current) {
            { Icon(Icons.Filled.Check, stringResource(R.string.picker_current)) }
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
    )
}

/** The "Enter manually" footer entry; it returns to the editor where the field can be typed in. */
@Composable
fun EnterManuallyRow(onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.discovery_enter_manually)) },
        leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null) },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("picker_manual"),
    )
}

/**
 * One layout for editing a setting (R4): Save pinned at the bottom, and ← or system back with unsaved changes asks
 * "Discard changes?".
 */
@Composable
fun EditorScreen(
    title: String,
    dirty: Boolean,
    canSave: Boolean,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val leave = { if (dirty) askDiscard = true else onBack() }
    BackHandler(enabled = dirty) { askDiscard = true }
    Scaffold(
        modifier = modifier,
        topBar = { BackTopBar(title, leave) },
        bottomBar = {
            Surface(tonalElevation = 2.dp) {
                Button(
                    onClick = onSave,
                    enabled = canSave,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding()
                        .readableWidth()
                        .padding(16.dp)
                        .testTag("editor_save"),
                ) { Text(stringResource(R.string.btn_save)) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .readableWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            modifier = Modifier.testTag("discard_dialog"),
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        askDiscard = false
                        onBack()
                    },
                    modifier = Modifier.testTag("discard_confirm"),
                ) { Text(stringResource(R.string.discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { askDiscard = false }, modifier = Modifier.testTag("discard_cancel")) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
        )
    }
}

/** A hub entry: title, current value and › ; dimmed with [disabledReason] while it cannot be used (R5). */
@Composable
fun HubRow(
    title: String,
    value: String,
    tag: String,
    onClick: () -> Unit,
    disabledReason: String? = null,
    warning: Boolean = false,
) {
    val enabled = disabledReason == null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else DIMMED_ALPHA),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (warning && enabled) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                    )
                }
                Text(
                    disabledReason ?: value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (enabled) Modifier else Modifier.testTag("${tag}_disabled"),
                )
            }
        }
        if (enabled) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

/** Remembers the host for short confirmations such as "Saved" (R7). */
@Composable
fun rememberSnackbarHost(): SnackbarHostState = remember { SnackbarHostState() }

@Composable
fun AppSnackbarHost(state: SnackbarHostState) {
    SnackbarHost(state, modifier = Modifier.testTag("snackbar"))
}
