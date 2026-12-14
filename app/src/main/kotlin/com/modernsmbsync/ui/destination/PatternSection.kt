package com.modernsmbsync.ui.destination

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternError
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.PatternVariable

/** Folder pattern field with chips, preview and flatten note; saved with the editor's Save (FR-047). */
@Composable
internal fun PatternSection(pattern: PatternUiState, onEvent: (DestinationEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val error = pattern.error
        OutlinedTextField(
            value = TextFieldValue(pattern.text, TextRange(pattern.selectionStart, pattern.selectionEnd)),
            onValueChange = {
                onEvent(DestinationEvent.PatternChanged(it.text, it.selection.start, it.selection.end))
            },
            label = { Text(stringResource(R.string.pattern_field_label)) },
            placeholder = { Text(stringResource(R.string.pattern_field_placeholder)) },
            supportingText = { if (error == null) Text(stringResource(R.string.pattern_helper)) },
            isError = error != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PatternVariable.entries.forEach { variable ->
                AssistChip(
                    onClick = { onEvent(DestinationEvent.InsertVariable(variable)) },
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
