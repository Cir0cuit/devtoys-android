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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Names the input that failed to parse. */
internal class JsonDiffException(val inOriginal: Boolean, val text: UiText) : IllegalArgumentException(text.toString())

/** Returns (summary, change list) or throws [JsonDiffException]. */
internal fun compareJson(original: String, changed: String, ignoreArrayOrder: Boolean): Pair<UiText, UiText> {
    fun parse(text: String, inOriginal: Boolean) = try { parseJson(text) } catch (e: Exception) {
        val problem = jsonProblem(e, text)
        throw JsonDiffException(
            inOriginal,
            if (problem == null) aboutDocument(inOriginal, describeJsonError(e, text))
            else uiText(if (inOriginal) R.string.json_diff_error_original else R.string.json_diff_error_changed, problem.line, problem.column, problem.reason)
        )
    }
    val changes = diffJson(parse(original, true), parse(changed, false), ignoreArrayOrder)
    return changeSummary(changes) to
        if (changes.isEmpty()) uiText(R.string.json_diff_equal) else UiText.Plain(describeChanges(changes))
}

private fun aboutDocument(original: Boolean, text: UiText) =
    uiText(if (original) R.string.json_diff_about_original else R.string.json_diff_about_changed, text)

/** Repeated keys in either document, which the comparison cannot see. */
internal fun diffNotice(original: String, changed: String): UiText? = uiLines(
    listOfNotNull(jsonNotice(original)?.let { aboutDocument(true, it) }, jsonNotice(changed)?.let { aboutDocument(false, it) })
)

private class DiffResult(val summary: UiText? = null, val lines: UiText? = null, val notice: UiText? = null, val error: UiText? = null, val inOriginal: Boolean? = null)

private fun diffResult(original: String, changed: String, ignoreOrder: Boolean): DiffResult = try {
    val (summary, lines) = compareJson(original, changed, ignoreOrder)
    DiffResult(summary, lines, diffNotice(original, changed))
} catch (e: JsonDiffException) {
    DiffResult(error = uiText(R.string.data_error_parse, e.text), inOriginal = e.inOriginal)
} catch (e: Exception) {
    DiffResult(error = uiText(R.string.data_error_parse, e.uiText() ?: describeJsonError(e)))
} catch (e: StackOverflowError) {
    DiffResult(error = TOO_DEEP)
}

class JsonDiffTool : Tool {
    override val descriptor = ToolDescriptor(
        "json-diff", R.string.json_diff_title, R.string.json_diff_description,
        Icons.Default.Difference, ToolCategory.TEXT, R.string.json_diff_keywords
    )

    @Composable override fun Content(modifier: Modifier) {
        var original by rememberText("{\"name\":\"devtoys\",\"tags\":[\"json\"],\"stars\":42}")
        var changed by rememberText("{\"stars\":43,\"name\":\"devtoys\",\"tags\":[\"json\",\"diff\"]}")
        var ignoreOrder by rememberSaveable { mutableStateOf(false) }
        var result by remember { mutableStateOf(DiffResult()) }
        val debounce = rememberDebounce()
        LaunchedEffect(original, changed, ignoreOrder) {
            if (original.isBlank() || changed.isBlank()) {
                result = DiffResult()
                return@LaunchedEffect
            }
            debounce.await(300)
            result = withContext(Dispatchers.Default) { diffResult(original, changed, ignoreOrder) }
        }
        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            FileInput(original, { original = it }, stringResource(R.string.json_diff_original), minLines = 5, isError = result.inOriginal == true)
            FileInput(changed, { changed = it }, stringResource(R.string.json_diff_changed), minLines = 5, isError = result.inOriginal == false)
            FilterChip(selected = ignoreOrder, onClick = { ignoreOrder = !ignoreOrder }, label = { Text(stringResource(R.string.json_diff_ignore_order)) })
            Spacer(Modifier.height(8.dp))
            val r = result
            if (r.error != null || r.lines != null) ResultPanel(r.lines?.asString().orEmpty(), r.error, label = r.summary?.asString().orEmpty())
            if (r.notice != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(r.notice)
            }
        }
    }
}
