package com.modernsmbsync.ui.smbconfig

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.model.SmbValidationError.Field
import com.modernsmbsync.domain.model.displayDialect
import com.modernsmbsync.ui.discovery.DiscoverySheet
import kotlinx.coroutines.flow.drop

@Composable
fun SmbConfigRoute(viewModel: SmbConfigViewModel, onNavigateUp: () -> Unit, onSaved: (folderReset: Boolean) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { if (it is SmbConfigEffect.Saved) onSaved(it.folderReset) }
    }
    SmbConfigScreen(state = state, onEvent = viewModel::onEvent, onNavigateUp = onNavigateUp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmbConfigScreen(
    state: SmbConfigUiState,
    onEvent: (SmbConfigEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.smb_config_title)) },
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
            val errors = state.fieldErrors
            FieldWithAction(
                action = R.string.smb_config_find_servers,
                actionTag = "smb_find_servers",
                actionEnabled = !state.isLoading,
                onAction = { onEvent(SmbConfigEvent.FindServers) },
            ) { fieldModifier ->
                ConfigField(
                    state.host,
                    R.string.smb_config_host,
                    "smb_host",
                    errors[Field.HOST],
                    fieldModifier,
                    KeyboardType.Uri,
                ) { onEvent(SmbConfigEvent.HostChanged(it)) }
            }
            FieldWithAction(
                action = R.string.smb_config_choose_share,
                actionTag = "smb_choose_share",
                actionEnabled = state.canChooseShare,
                onAction = { onEvent(SmbConfigEvent.ChooseShare) },
            ) { fieldModifier ->
                ConfigField(
                    state.share,
                    R.string.smb_config_share,
                    "smb_share",
                    errors[Field.SHARE],
                    modifier = fieldModifier,
                ) { onEvent(SmbConfigEvent.ShareChanged(it)) }
            }
            if (!state.isLoading && !state.canChooseShare && state.shareList == ShareListState.Idle) {
                Text(
                    stringResource(R.string.smb_config_choose_share_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ConfigField(state.domain, R.string.smb_config_domain, "smb_domain", null) {
                onEvent(SmbConfigEvent.DomainChanged(it))
            }
            ConfigField(state.username, R.string.smb_config_username, "smb_username", errors[Field.USERNAME]) {
                onEvent(SmbConfigEvent.UsernameChanged(it))
            }
            PasswordField(state) { onEvent(SmbConfigEvent.PasswordChanged(it)) }

            Text(
                text = state.preview,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("smb_preview"),
            )

            TestResult(state.test)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onEvent(SmbConfigEvent.TestConnection) }, enabled = state.canTest) {
                    Text(stringResource(R.string.smb_config_test))
                }
                Button(onClick = { onEvent(SmbConfigEvent.Save) }, enabled = state.canSave) {
                    Text(stringResource(R.string.smb_config_save))
                }
            }
        }
    }

    DiscoverySheet(
        state = state.discovery,
        onPick = { onEvent(SmbConfigEvent.ServerPicked(it)) },
        onStop = { onEvent(SmbConfigEvent.StopDiscovery) },
        onRescan = { onEvent(SmbConfigEvent.FindServers) },
        onDismiss = { onEvent(SmbConfigEvent.DismissDiscovery) },
    )

    SharePickerDialog(
        state = state.shareList,
        selected = state.share.trim(),
        onPick = { onEvent(SmbConfigEvent.SharePicked(it)) },
        onDismiss = { onEvent(SmbConfigEvent.DismissSharePicker) },
    )

    if (state.showUntestedWarning) {
        AlertDialog(
            onDismissRequest = { onEvent(SmbConfigEvent.DismissWarning) },
            title = { Text(stringResource(R.string.smb_config_untested_title)) },
            text = { Text(stringResource(R.string.smb_config_untested_message)) },
            confirmButton = {
                TextButton(onClick = { onEvent(SmbConfigEvent.ConfirmSave) }) {
                    Text(stringResource(R.string.smb_config_save_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(SmbConfigEvent.DismissWarning) }) {
                    Text(stringResource(R.string.smb_config_cancel))
                }
            },
        )
    }
}

@Composable
private fun ConfigField(
    value: String,
    @StringRes label: Int,
    tag: String,
    error: String?,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag),
    )
}

@Composable
private fun FieldWithAction(
    @StringRes action: Int,
    actionTag: String,
    actionEnabled: Boolean,
    onAction: () -> Unit,
    field: @Composable (Modifier) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        field(Modifier.weight(1f))
        OutlinedButton(onClick = onAction, enabled = actionEnabled, modifier = Modifier.testTag(actionTag)) {
            Text(stringResource(action))
        }
    }
}

@Composable
private fun PasswordField(state: SmbConfigUiState, onChange: (String) -> Unit) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val field = rememberTextFieldState(state.password)
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { currentOnChange(it) }
    }
    OutlinedSecureTextField(
        state = field,
        // Keeps the label minimized so the stored-password placeholder is visible without focus.
        labelPosition = TextFieldLabelPosition.Attached(alwaysMinimize = state.showsStoredPasswordPlaceholder),
        label = { Text(stringResource(R.string.smb_config_password)) },
        placeholder = if (state.showsStoredPasswordPlaceholder) {
            { Text(stringResource(R.string.smb_config_password_stored)) }
        } else {
            null
        },
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.smb_config_hide_password else R.string.smb_config_show_password,
                    ),
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smb_password"),
    )
}

@Composable
private fun TestResult(test: ConnectionTestState) {
    when (test) {
        ConnectionTestState.NotTested -> Unit

        ConnectionTestState.Testing -> CircularProgressIndicator(
            modifier = Modifier
                .size(24.dp)
                .testTag("smb_testing"),
        )

        is ConnectionTestState.Success -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.smb_config_connected, displayDialect(test.dialect)),
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (test.encrypted) StatusBadge(R.string.smb_config_encrypted)
                if (test.signed) StatusBadge(R.string.smb_config_signed)
            }
        }

        is ConnectionTestState.Failed -> Text(
            stringResource(test.type.messageRes()),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun StatusBadge(@StringRes label: Int) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
