package com.cir0cuit.devtoys.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor

/**
 * Recessed, selectable mono pane for tool results. Only the first [MAX_SHOWN_CHARS] characters are laid out;
 * the copy button still copies all of [content]. Set [sensitive] for keys, passwords and decrypted text.
 */
@Composable
fun OutputPanel(
    content: String,
    modifier: Modifier = Modifier,
    isCopyable: Boolean = true,
    label: String = stringResource(R.string.common_output),
    sensitive: Boolean = false
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val shown = remember(content) { previewOf(content) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = LocalSlabColor.current,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (isCopyable && content.isNotEmpty()) {
                    IconButton(onClick = { if (sensitive) copySensitive(context, content) else clipboardManager.setText(AnnotatedString(content)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.common_copy_named, label), modifier = Modifier.size(20.dp))
                    }
                }
            }
            SelectionContainer {
                Text(
                    text = shown.ifEmpty { stringResource(R.string.common_output_empty) },
                    style = CodeTextStyle,
                    color = if (content.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                )
            }
            if (shown.length < content.length) LongTextNote(shown.length, content.length)
        }
    }
}

/** Says that a result is longer than what is on screen. */
@Composable
fun LongTextNote(shown: Int, total: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.common_long_text_note, shown, total),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    )
}
