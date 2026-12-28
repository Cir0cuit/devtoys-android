package com.cir0cuit.devtoys.tools.data

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import com.google.gson.JsonElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class JsonMode(val label: String) { FORMAT("Format"), ESCAPE("Escape"), UNESCAPE("Unescape") }

/** Output text plus the parsed tree when there is one, or an [error] to show instead. */
internal data class JsonResult(val text: String, val tree: JsonElement? = null, val notice: String? = null, val error: String? = null)

/**
 * Format: parse and re-indent. Escape: text to a JSON string literal.
 * Unescape: string literal to text, formatted when the text is itself a JSON object or array.
 * Throws IllegalArgumentException with a user-facing message.
 */
internal fun runJsonTool(input: String, mode: JsonMode, indent: JsonIndent, sort: Boolean, lenient: Boolean): JsonResult = when (mode) {
    JsonMode.ESCAPE -> JsonResult(escapeJsonString(input))
    JsonMode.UNESCAPE -> {
        val text = try { unescapeJsonString(input) } catch (e: Exception) {
            throw IllegalArgumentException("Not a valid JSON string. ${e.message}")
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
        throw IllegalArgumentException(
            if (lenientHelps) "$msg Fix it there, or turn on Lenient to accept comments, single quotes, unquoted keys and trailing commas." else msg
        )
    }
}

/** [runJsonTool] with every failure as an error text. */
internal fun jsonResult(input: String, mode: JsonMode, indent: JsonIndent, sort: Boolean, lenient: Boolean): JsonResult = try {
    if (input.isBlank()) JsonResult("") else runJsonTool(input, mode, indent, sort, lenient)
} catch (e: Exception) {
    JsonResult("", error = "Couldn't parse the input. ${e.message}")
} catch (e: StackOverflowError) {
    JsonResult("", error = TOO_DEEP)
}

class JsonFormatterTool : Tool {
    override val descriptor = ToolDescriptor(
        "json-formatter", "JSON Formatter", "Format, validate and escape JSON", Icons.Default.DataObject,
        ToolCategory.FORMATTERS, listOf("json", "format", "minify", "validate", "escape", "stringify", "tree", "sort"),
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
        ToolScaffold(descriptor.title, modifier = modifier) {
            FileInput(input, { input = it }, if (mode == JsonMode.ESCAPE) "Text input" else "JSON input", isError = result.error != null)
            SegmentedRow(JsonMode.entries, mode, { mode = it }) { it.label }
            if (mode != JsonMode.ESCAPE) {
                Spacer(Modifier.height(12.dp))
                Text("Indentation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                SegmentedRow(JsonIndent.entries, indent, { indent = it }) { it.label }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sort, onClick = { sort = !sort }, label = { Text("Sort keys") })
                    FilterChip(selected = lenient, onClick = { lenient = !lenient }, label = { Text("Lenient") })
                    FilterChip(selected = tree, onClick = { tree = !tree }, label = { Text("Tree view") })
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
