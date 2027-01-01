package com.cir0cuit.devtoys.tools.data

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import com.google.gson.JsonElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class JsonMode(@StringRes val label: Int) {
    FORMAT(R.string.json_formatter_mode_format), ESCAPE(R.string.json_formatter_mode_escape), UNESCAPE(R.string.json_formatter_mode_unescape)
}

/** Output text plus the parsed tree when there is one, or an [error] to show instead. */
internal data class JsonResult(val text: String, val tree: JsonElement? = null, val notice: UiText? = null, val error: UiText? = null)

/**
 * Format: parse and re-indent. Escape: text to a JSON string literal.
 * Unescape: string literal to text, formatted when the text is itself a JSON object or array.
 * Throws [UiException].
 */
internal fun runJsonTool(input: String, mode: JsonMode, indent: JsonIndent, sort: Boolean, lenient: Boolean): JsonResult = when (mode) {
    JsonMode.ESCAPE -> JsonResult(escapeJsonString(input))
    JsonMode.UNESCAPE -> {
        val text = try { unescapeJsonString(input) } catch (e: Exception) {
            throw UiException(R.string.json_formatter_error_string, describeJsonError(e))
        }
        // Sorted before it is returned, so the tree view shows the same key order as the text.
        val nested = runCatching { parseJson(text, lenient) }.getOrNull()?.takeIf { it.isJsonObject || it.isJsonArray }
            ?.let { if (sort) sortKeys(it) else it }
        if (nested != null) JsonResult(formatJson(nested, indent), nested, jsonNotice(text, lenient)) else JsonResult(text)
    }
    JsonMode.FORMAT -> try {
        val tree = parseJson(input, lenient).let { if (sort) sortKeys(it) else it }
        JsonResult(formatJson(tree, indent), tree, jsonNotice(input, lenient))
    } catch (e: Exception) {
        val msg = describeJsonError(e, input)
        val lenientHelps = !lenient && runCatching { parseJson(input, lenient = true) }.isSuccess
        throw UiException(if (lenientHelps) uiText(R.string.json_formatter_error_try_lenient, msg) else msg)
    }
}

/** [runJsonTool] with every failure as an error text. */
internal fun jsonResult(input: String, mode: JsonMode, indent: JsonIndent, sort: Boolean, lenient: Boolean): JsonResult = try {
    if (input.isBlank()) JsonResult("") else runJsonTool(input, mode, indent, sort, lenient)
} catch (e: Exception) {
    JsonResult("", error = uiText(R.string.data_error_parse, e.uiText() ?: describeJsonError(e)))
} catch (e: StackOverflowError) {
    JsonResult("", error = TOO_DEEP)
}

class JsonFormatterTool : Tool {
    override val descriptor = ToolDescriptor(
        "json-formatter", R.string.json_formatter_title, R.string.json_formatter_description, Icons.Default.DataObject,
        ToolCategory.FORMATTERS, R.string.json_formatter_keywords,
        accepts = setOf(ShareKind.TEXT),
        fileTypes = setOf("json", "geojson", "har", "webmanifest")
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("{\"name\":\"devtoys\",\"tags\":[\"json\",\"format\"],\"stars\":42}")
        OnSharedText { input = it }
        var mode by rememberSaveable { mutableStateOf(JsonMode.FORMAT) }
        var indent by rememberSaveable { mutableStateOf(JsonIndent.TWO) }
        var sort by rememberSaveable { mutableStateOf(false) }
        var lenient by rememberSaveable { mutableStateOf(false) }
        var tree by rememberSaveable { mutableStateOf(false) }
        var result by remember { mutableStateOf(JsonResult("")) }
        val debounce = rememberDebounce()
        LaunchedEffect(input, mode, indent, sort, lenient) {
            if (input.isNotBlank()) debounce.await(300)
            result = withContext(Dispatchers.Default) { jsonResult(input, mode, indent, sort, lenient) }
        }
        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            FileInput(input, { input = it }, stringResource(if (mode == JsonMode.ESCAPE) R.string.json_formatter_text_input else R.string.data_json_input), isError = result.error != null)
            SegmentedRow(JsonMode.entries, mode, { mode = it }) { stringResource(it.label) }
            if (mode != JsonMode.ESCAPE) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.json_indentation), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                SegmentedRow(JsonIndent.entries, indent, { indent = it }) { it.label }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sort, onClick = { sort = !sort }, label = { Text(stringResource(R.string.json_sort_keys)) })
                    FilterChip(selected = lenient, onClick = { lenient = !lenient }, label = { Text(stringResource(R.string.json_formatter_lenient)) })
                    FilterChip(selected = tree, onClick = { tree = !tree }, label = { Text(stringResource(R.string.json_formatter_tree_view)) })
                }
            }
            Spacer(Modifier.height(12.dp))
            val r = result
            val root = r.tree
            if (tree && mode != JsonMode.ESCAPE && root != null) JsonTree(root)
            else ResultPanel(r.text, r.error)
            if (r.notice != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(r.notice)
            }
            if (r.text.isNotEmpty()) {
                OutputActions(r.text, if (root != null) "formatted.json" else "output.txt", if (root != null) "application/json" else "text/plain")
            }
        }
    }
}
