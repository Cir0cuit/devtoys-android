package com.cir0cuit.devtoys.tools.encoders

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.LongTextNote
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.previewOf
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.uiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Result of a conversion: [text] or [bytes], or an [error] to show instead. */
internal class Conversion(val text: String = "", val bytes: ByteArray? = null, val error: UiText? = null, val warning: UiText? = null)

/** Decoded [bytes] as text when they are text. */
internal fun conversionOf(bytes: ByteArray): Conversion = utf8OrNull(bytes)?.let { Conversion(it) } ?: Conversion(bytes = bytes)

/**
 * Runs [compute] off the main thread when [input], [settings] or [live] changes; an IllegalArgumentException
 * becomes an error. The previous result stays up while a new one is computed, unless [settings] changed.
 * Every option that [compute] reads must be part of [settings] or [live]. Null while there is nothing to show.
 */
@Composable
internal fun rememberConversion(input: String, settings: Any?, live: Any? = null, compute: (String) -> Conversion): Conversion? {
    val result by produceState<Pair<Any?, Conversion>?>(null, input, settings, live) {
        // Debounce typing in large inputs (a newer change cancels this), but not the first run after opening.
        if (value != null && input.length > 2_000) delay(150)
        value = settings to withContext(Dispatchers.Default) {
            try {
                if (input.isEmpty()) Conversion() else compute(input)
            } catch (e: IllegalArgumentException) {
                Conversion(error = e.uiText() ?: uiText(R.string.encoders_error_not_converted))
            }
        }
    }
    return result?.takeIf { it.first == settings && input.isNotEmpty() }?.second
}

/** Runs [launch] for an activity launcher and says so when no app can handle it. */
internal fun launchPicker(context: Context, launch: () -> Unit) {
    try {
        launch()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, UiR.string.common_no_file_manager, Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun SaveButton(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) {
        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(UiR.string.common_save), maxLines = 1)
    }
}

private const val MAX_ROW_CHARS = 5_000

/** One recessed slab of labeled values; tapping a row (or its icon) copies the value, or [copyText] of the row index. */
@Composable
internal fun ValueSlab(rows: List<Pair<String, String>>, modifier: Modifier = Modifier, copyText: (Int) -> String = { rows[it].second }) {
    val clipboard = LocalClipboardManager.current
    Surface(modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(vertical = 4.dp)) {
            rows.forEachIndexed { i, (label, value) ->
                val copy = { clipboard.setText(AnnotatedString(copyText(i))) }
                val shown = previewOf(value, MAX_ROW_CHARS)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = value.isNotEmpty(), onClick = copy)
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(shown.ifEmpty { "-" }, style = CodeTextStyle, color = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = copy, enabled = value.isNotEmpty()) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(UiR.string.common_copy_named, label), modifier = Modifier.size(20.dp))
                    }
                }
                if (shown.length < value.length) LongTextNote(shown.length, value.length)
            }
        }
    }
}

@Composable
internal fun ErrorText(message: UiText, modifier: Modifier = Modifier) {
    ErrorText(message.asString(), modifier)
}

@Composable
internal fun ErrorText(message: String, modifier: Modifier = Modifier) {
    Text(message, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

/** Like OutputPanel, but lines never wrap and scroll sideways, so hex dump columns stay aligned. */
@Composable
internal fun NoWrapOutputPanel(content: String, label: String, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val shown = remember(content) { previewOf(content) }
    Surface(modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (content.isNotEmpty()) {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(content)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(UiR.string.common_copy_named, label), modifier = Modifier.size(20.dp))
                    }
                }
            }
            SelectionContainer {
                Text(
                    shown.ifEmpty { stringResource(UiR.string.common_output_empty) },
                    style = CodeTextStyle,
                    color = if (content.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    softWrap = false,
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                )
            }
            if (shown.length < content.length) LongTextNote(shown.length, content.length)
        }
    }
}

private const val DUMP_MAX_BYTES = 4096

/**
 * Bytes that are not text: a hex dump with the detected file type and a button to save them, as [fileName] when it is known.
 * [save] belongs to the tool, because this output can be gone when the file picker returns.
 */
@Composable
internal fun BinaryOutput(
    bytes: ByteArray, modifier: Modifier = Modifier, fileName: String? = null,
    save: (fileName: String, content: ByteArray) -> Unit = rememberFileSaver("application/octet-stream")
) {
    val type = remember(bytes) { detectFileType(bytes) }
    val dump = remember(bytes) { hexDump(bytes.copyOf(minOf(bytes.size, DUMP_MAX_BYTES))) }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.encoders_binary_summary, stringResource(type?.first ?: R.string.encoders_type_unknown), formatSize(bytes.size)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            SaveButton { save(fileName ?: "decoded.${type?.second ?: "bin"}", bytes) }
        }
        Spacer(Modifier.height(8.dp))
        NoWrapOutputPanel(dump, label = stringResource(if (bytes.size > DUMP_MAX_BYTES) R.string.encoders_hex_dump_beginning else R.string.encoders_hex_dump))
    }
}
