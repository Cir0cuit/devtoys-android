package com.cir0cuit.devtoys.core.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor

/** Longest text shown in an editable field; laying out more blocks the main thread for seconds. */
const val MAX_EDITABLE_CHARS = 100_000

/** How far a text that is already being edited may grow past [MAX_EDITABLE_CHARS] before its field gives way to the summary. */
private const val EDIT_HEADROOM = 50_000

/** Whether [text] goes into an editable field. A field that is already open does not close in the middle of typing. */
@Composable
fun rememberEditable(text: String): Boolean {
    val open = remember { booleanArrayOf(false) }
    open[0] = text.length <= MAX_EDITABLE_CHARS + if (open[0]) EDIT_HEADROOM else 0
    return open[0]
}

private const val MAX_FIELD_LINES = 20
private val LineBreaks = Regex("[\\r\\n]+")

/**
 * Mono text input with a clear button, or a paste button while it is empty (turn it off with [pasteButton]
 * where the tool has its own). It scrolls inside after [maxLines]; a field with `maxLines = 1` takes no line breaks.
 * Text over [MAX_EDITABLE_CHARS] is shown as a read-only summary.
 */
@Composable
fun MonoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 8,
    maxLines: Int = MAX_FIELD_LINES,
    isError: Boolean = false,
    pasteButton: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    if (!rememberEditable(value)) {
        LongTextSummary(value, label, onClear = { onValueChange("") }, modifier = modifier)
        return
    }
    val clipboard = LocalClipboardManager.current
    val singleLine = maxLines == 1
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    // Pasted text can bring line breaks along even into a single-line field.
    val onInput: (String) -> Unit = if (singleLine) { { onValueChange(it.trimEnd('\r', '\n').replace(LineBreaks, " ")) } } else onValueChange
    val hasButton = value.isNotEmpty() || pasteButton
    // The button sits in the top corner, not the vertically centred trailing slot,
    // so it stays next to the first line when a long text is pasted.
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onInput,
            // Above the text there is room for one line; a second one would cover what is above the field.
            label = { Text(label, maxLines = if (value.isEmpty() && !focused) 2 else 1, overflow = TextOverflow.Ellipsis) },
            interactionSource = interactions,
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            minLines = if (singleLine) 1 else minLines,
            // A field as tall as a very long text exceeds what the layout system can measure and crashes.
            maxLines = maxLines.coerceAtMost(maxOf(MAX_FIELD_LINES, minLines)),
            isError = isError,
            textStyle = CodeTextStyle,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrect = false),
            trailingIcon = if (hasButton) {
                { Spacer(Modifier.width(48.dp)) } // keeps text clear of the button
            } else null
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = { onValueChange("") }, modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp)) {
                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.common_clear_named, label))
            }
        } else if (pasteButton) {
            IconButton(onClick = { clipboard.getText()?.text?.let(onInput) }, modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp)) {
                Icon(Icons.Default.ContentPaste, contentDescription = stringResource(R.string.common_paste_named, label), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Stands in for an input that is too long to edit on screen: its size, its first lines and a clear button. */
@Composable
internal fun LongTextSummary(value: String, label: String, onClear: (() -> Unit)?, modifier: Modifier = Modifier) {
    val lines = remember(value) { value.count { it == '\n' } + 1 }
    Surface(modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(
                            if (onClear != null) R.string.common_long_text_locked else R.string.common_long_text_beginning,
                            pluralStringResource(R.plurals.common_characters, value.length, value.length),
                            pluralStringResource(R.plurals.common_lines, lines, lines)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (onClear != null) IconButton(onClick = onClear) { Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.common_clear_named, label)) }
            }
            Text(
                previewOf(value, 2_000), style = CodeTextStyle, maxLines = 8, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp)
            )
        }
    }
}
