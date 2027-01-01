package com.cir0cuit.devtoys.tools.data

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberTextFileOpener
import com.cir0cuit.devtoys.core.ui.shareText
import com.google.gson.JsonElement
import com.cir0cuit.devtoys.core.ui.R as UiR

private const val TREE_ROW_STEP = 500

private val JSON_TYPES = arrayOf("application/json", "text/*", "application/octet-stream")

/** Mono input with "Open file" and "Paste" actions under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FileInput(value: String, onValueChange: (String) -> Unit, label: String, minLines: Int = 6, mimeTypes: Array<String> = JSON_TYPES, isError: Boolean = false) {
    val clipboard = LocalClipboardManager.current
    val open = rememberTextFileOpener(mimeTypes) { _, text -> onValueChange(text) }
    MonoTextField(value, onValueChange, label, minLines = minLines, isError = isError, pasteButton = false)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        IconTextButton(Icons.Default.FolderOpen, stringResource(UiR.string.common_open_file), open)
        IconTextButton(Icons.Default.ContentPaste, stringResource(UiR.string.common_paste)) { clipboard.getText()?.text?.let(onValueChange) }
    }
}

/** "Save as" and "Share" for a result. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OutputActions(text: String, fileName: String, mimeType: String) {
    val context = LocalContext.current
    val save = rememberFileSaver(mimeType)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        IconTextButton(Icons.Default.Save, stringResource(R.string.json_save_as)) { save(fileName, text.toByteArray()) }
        IconTextButton(Icons.Default.Share, stringResource(UiR.string.common_share)) { shareText(context, text) }
    }
}

/** A converter's result, or its error, with the notice, file actions and "Use result as input" under it. */
@Composable
internal fun ConvertedPanel(result: Converted, label: String, fileName: String, mimeType: String, onUseAsInput: () -> Unit) {
    ResultPanel(result.text, result.error, label)
    if (result.notice != null) {
        Spacer(Modifier.height(8.dp))
        NoticeText(result.notice)
    }
    if (result.text.isNotEmpty()) {
        OutputActions(result.text, fileName, mimeType)
        IconTextButton(Icons.Default.SwapVert, stringResource(R.string.json_use_result), onUseAsInput)
    }
}

@Composable
internal fun IconTextButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(label)
    }
}

/** Collapsible tree: tap a container to expand it or a value to copy it; long-press copies the JSONPath. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun JsonTree(root: JsonElement, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    var limit by remember(root) { mutableIntStateOf(TREE_ROW_STEP) }
    // Paths whose open/closed state differs from the default (first two levels open).
    var toggled by remember(root) { mutableStateOf(emptySet<String>()) }
    val rows = remember(root, toggled, limit) { jsonRows(root, { path, depth -> (depth < 2) != (path in toggled) }, limit + 1) }
    fun copy(text: String) = clipboard.setText(AnnotatedString(text))
    val keyColor = MaterialTheme.colorScheme.primary
    Surface(modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(vertical = 8.dp)) {
            rows.take(limit).forEach { row ->
                key(row.path) {
                    val container = row.value.isJsonObject || row.value.isJsonArray
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (container) toggled = if (row.path in toggled) toggled - row.path else toggled + row.path
                                    else copy(if (row.value.isJsonPrimitive) row.value.asString else "null")
                                },
                                onClickLabel = stringResource(if (!container) R.string.json_tree_copy_value else if (row.expanded) R.string.json_tree_collapse else R.string.json_tree_expand),
                                onLongClick = { copy(row.path) },
                                onLongClickLabel = stringResource(R.string.json_tree_copy_path)
                            )
                            .padding(start = (8 + row.depth * 16).dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (container) Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = stringResource(if (row.expanded) R.string.json_tree_collapse else R.string.json_tree_expand),
                            modifier = Modifier.size(16.dp).rotate(if (row.expanded) 0f else -90f)
                        ) else Spacer(Modifier.width(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = keyColor)) { append(row.label) }
                                append(": ")
                                append(summarize(row.value))
                            },
                            style = CodeTextStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            // Rows are not lazy, so more are added in steps instead of all at once.
            if (rows.size > limit) TextButton(onClick = { limit += TREE_ROW_STEP }, modifier = Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.json_tree_show_more, TREE_ROW_STEP)) }
            Text(
                stringResource(R.string.json_tree_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}
