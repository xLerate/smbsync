package com.modernsmbsync.ui.destination

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R
import com.modernsmbsync.domain.filter.FilterError
import com.modernsmbsync.domain.filter.TimeRangeKind
import com.modernsmbsync.domain.model.MediaKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** File types and time range; every valid change is saved right away (FR-032–FR-036). */
@Composable
internal fun FilterSection(filter: FilterUi, onEvent: (DestinationEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(R.string.filter_types_label)
        CheckRow(R.string.filter_all_types, filter.allTypes, "filter_all_types") {
            onEvent(DestinationEvent.ToggleAllTypes(it))
        }
        FlowRow {
            CheckRow(
                R.string.filter_images,
                MediaKind.IMAGE in filter.kinds,
                "filter_kind_image",
                filter.typesEnabled,
            ) {
                onEvent(DestinationEvent.ToggleKind(MediaKind.IMAGE))
            }
            CheckRow(
                R.string.filter_videos,
                MediaKind.VIDEO in filter.kinds,
                "filter_kind_video",
                filter.typesEnabled,
            ) {
                onEvent(DestinationEvent.ToggleKind(MediaKind.VIDEO))
            }
        }
        ExtensionsField(filter, onEvent)
        Label(R.string.filter_range_label)
        FlowRow {
            TimeRangeKind.entries.forEach { kind ->
                RadioRow(rangeLabel(kind), filter.range == kind, "filter_range_${kind.name}") {
                    onEvent(DestinationEvent.RangeSelected(kind))
                }
            }
        }
        if (filter.range == TimeRangeKind.CUSTOM) {
            DateField(R.string.filter_from, filter.from, "filter_from") { onEvent(DestinationEvent.CustomFrom(it)) }
            DateField(R.string.filter_to, filter.to, "filter_to") { onEvent(DestinationEvent.CustomTo(it)) }
        }
        filter.error?.let { error ->
            Text(
                errorText(error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("filter_error"),
            )
        }
    }
}

@Composable
private fun Label(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun CheckRow(
    @StringRes label: Int,
    checked: Boolean,
    tag: String,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .testTag(tag)
            .padding(end = 16.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(stringResource(label), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun RadioRow(@StringRes label: Int, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
            .padding(end = 16.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun ExtensionsField(filter: FilterUi, onEvent: (DestinationEvent) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = filter.extensions,
        onValueChange = { onEvent(DestinationEvent.ExtensionsChanged(it)) },
        label = { Text(stringResource(R.string.filter_extensions)) },
        placeholder = { Text(stringResource(R.string.filter_extensions_placeholder)) },
        enabled = filter.typesEnabled,
        isError = filter.error is FilterError.InvalidExtension,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEvent(DestinationEvent.ExtensionsCommitted) }),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (focused && !it.isFocused) onEvent(DestinationEvent.ExtensionsCommitted)
                focused = it.isFocused
            }
            .testTag("filter_extensions"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(@StringRes label: Int, date: LocalDate?, tag: String, onPicked: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), modifier = Modifier.padding(end = 16.dp))
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.testTag(tag)) {
            Text(date?.toString() ?: stringResource(R.string.filter_pick_date))
            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (picking) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        picking = false
                        pickerState.selectedDateMillis?.let {
                            onPicked(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                    },
                ) { Text(stringResource(R.string.btn_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.btn_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@StringRes
private fun rangeLabel(kind: TimeRangeKind): Int = when (kind) {
    TimeRangeKind.ALL -> R.string.filter_range_all
    TimeRangeKind.LAST_7_DAYS -> R.string.filter_range_last_7_days
    TimeRangeKind.LAST_30_DAYS -> R.string.filter_range_last_30_days
    TimeRangeKind.THIS_YEAR -> R.string.filter_range_this_year
    TimeRangeKind.CUSTOM -> R.string.filter_range_custom
}

@Composable
private fun errorText(error: FilterError): String = when (error) {
    FilterError.NoType -> stringResource(R.string.filter_error_no_type)
    is FilterError.InvalidExtension -> stringResource(R.string.filter_error_extension, error.extension)
    FilterError.RangeOrder -> stringResource(R.string.filter_error_range)
}
