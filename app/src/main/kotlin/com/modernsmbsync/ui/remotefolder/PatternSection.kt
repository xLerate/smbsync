package com.modernsmbsync.ui.remotefolder

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternError
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable

/** Collapsible "Sort into subfolders" section below the folder browser (contracts/ui-contracts.md). */
@Composable
internal fun PatternSection(pattern: PatternUiState, onEvent: (RemoteFolderEvent) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        val expandedState = stringResource(
            if (pattern.expanded) R.string.pattern_state_expanded else R.string.pattern_state_collapsed,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("pattern_toggle")
                .clickable { onEvent(RemoteFolderEvent.TogglePattern) }
                .semantics { stateDescription = expandedState }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.pattern_section_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(if (pattern.expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        }
        if (pattern.expanded) PatternEditor(pattern, onEvent)
    }
    if (pattern.showChangeDialog) {
        AlertDialog(
            onDismissRequest = { onEvent(RemoteFolderEvent.DismissPatternChange) },
            title = { Text(stringResource(R.string.pattern_change_title)) },
            text = { Text(stringResource(R.string.pattern_change_message)) },
            confirmButton = {
                TextButton(onClick = { onEvent(RemoteFolderEvent.ConfirmPatternChange) }) {
                    Text(stringResource(R.string.pattern_change_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(RemoteFolderEvent.DismissPatternChange) }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
        )
    }
}

@Composable
private fun PatternEditor(pattern: PatternUiState, onEvent: (RemoteFolderEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        val error = pattern.error
        OutlinedTextField(
            value = TextFieldValue(pattern.text, TextRange(pattern.selectionStart, pattern.selectionEnd)),
            onValueChange = {
                onEvent(RemoteFolderEvent.PatternChanged(it.text, it.selection.start, it.selection.end))
            },
            label = { Text(stringResource(R.string.pattern_field_label)) },
            placeholder = { Text(stringResource(R.string.pattern_field_placeholder)) },
            supportingText = { if (error == null) Text(stringResource(R.string.pattern_helper)) },
            isError = error != null,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pattern_field"),
        )
        // Outside the field so screen readers and tests see it as its own node.
        if (error != null) {
            Text(
                errorText(error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("pattern_error"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PatternVariable.entries.forEach { variable ->
                AssistChip(
                    onClick = { onEvent(RemoteFolderEvent.InsertVariable(variable)) },
                    label = { Text(variable.placeholder) },
                    modifier = Modifier.testTag("pattern_chip_${variable.token}"),
                )
            }
        }
        when (val preview = pattern.preview) {
            PatternPreview.Hidden -> Unit
            PatternPreview.Loading -> PreviewText(stringResource(R.string.pattern_preview, "…"))
            is PatternPreview.Ready -> PreviewText(stringResource(R.string.pattern_preview, preview.path))
        }
        if (pattern.hasVariables) {
            Text(
                stringResource(R.string.pattern_flatten_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("pattern_flatten_note"),
            )
        }
    }
}

@Composable
private fun PreviewText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 2,
        overflow = TextOverflow.MiddleEllipsis,
        modifier = Modifier.testTag("pattern_preview"),
    )
}

@Composable
private fun errorText(error: PatternResult.Invalid): String {
    val position = error.position + 1
    return when (val type = error.error) {
        is PatternError.UnknownVariable -> stringResource(R.string.pattern_error_unknown_variable, type.name)
        PatternError.UnbalancedBrace -> stringResource(R.string.pattern_error_brace, position)
        PatternError.EmptySegment -> stringResource(R.string.pattern_error_empty_segment, position)
        PatternError.DotSegment -> stringResource(R.string.pattern_error_dot_segment, position)
        PatternError.Backslash -> stringResource(R.string.pattern_error_backslash, position)
        PatternError.TooLong -> stringResource(R.string.pattern_error_too_long, PathPattern.MAX_LENGTH)
    }
}
