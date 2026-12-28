package com.cir0cuit.devtoys.tools.data

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Names the input that failed to parse. */
internal class JsonDiffException(val inOriginal: Boolean, reason: String) :
    IllegalArgumentException("${if (inOriginal) "Original" else "Changed"} JSON, ${reason.replaceFirstChar { it.lowercase() }}")

/** Returns (summary, change list) or throws [JsonDiffException]. */
internal fun compareJson(original: String, changed: String, ignoreArrayOrder: Boolean): Pair<String, String> {
    fun parse(text: String, inOriginal: Boolean) = try { parseJson(text) } catch (e: Exception) {
        throw JsonDiffException(inOriginal, describeJsonError(e, text))
    }
    val changes = diffJson(parse(original, true), parse(changed, false), ignoreArrayOrder)
    return changeSummary(changes) to describeChanges(changes).ifEmpty { "The documents are equal." }
}

/** Repeated keys in either document, which the comparison cannot see. */
internal fun diffNotice(original: String, changed: String): String? = listOfNotNull(
    jsonNotice(original)?.let { "Original JSON: $it" },
    jsonNotice(changed)?.let { "Changed JSON: $it" }
).joinToString("\n").ifEmpty { null }

private class DiffResult(val summary: String, val lines: String, val notice: String? = null, val error: String? = null, val inOriginal: Boolean? = null)

private fun diffResult(original: String, changed: String, ignoreOrder: Boolean): DiffResult = try {
    val (summary, lines) = compareJson(original, changed, ignoreOrder)
    DiffResult(summary, lines, diffNotice(original, changed))
} catch (e: Exception) {
    DiffResult("", "", error = "Couldn't parse the input. ${e.message}", inOriginal = (e as? JsonDiffException)?.inOriginal)
} catch (e: StackOverflowError) {
    DiffResult("", "", error = TOO_DEEP)
}

class JsonDiffTool : Tool {
    override val descriptor = ToolDescriptor(
        "json-diff", "JSON Diff", "Compare two JSON documents by structure",
        Icons.Default.Difference, ToolCategory.TEXT, listOf("json", "diff", "compare")
    )

    @Composable override fun Content(modifier: Modifier) {
        var original by rememberText("{\"name\":\"devtoys\",\"tags\":[\"json\"],\"stars\":42}")
        var changed by rememberText("{\"stars\":43,\"name\":\"devtoys\",\"tags\":[\"json\",\"diff\"]}")
        var ignoreOrder by rememberSaveable { mutableStateOf(false) }
        var result by remember { mutableStateOf(DiffResult("", "")) }
        val debounce = rememberDebounce()
        LaunchedEffect(original, changed, ignoreOrder) {
            if (original.isBlank() || changed.isBlank()) {
                result = DiffResult("", "")
                return@LaunchedEffect
            }
            debounce.await(300)
            result = withContext(Dispatchers.Default) { diffResult(original, changed, ignoreOrder) }
        }
        ToolScaffold(descriptor.title, modifier = modifier) {
            FileInput(original, { original = it }, "Original JSON", minLines = 5, isError = result.inOriginal == true)
            FileInput(changed, { changed = it }, "Changed JSON", minLines = 5, isError = result.inOriginal == false)
            FilterChip(selected = ignoreOrder, onClick = { ignoreOrder = !ignoreOrder }, label = { Text("Ignore array order") })
            Spacer(Modifier.height(8.dp))
            val r = result
            if (r.error != null || r.lines.isNotEmpty()) ResultPanel(r.lines, r.error, label = r.summary)
            if (r.notice != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(r.notice)
            }
        }
    }
}
