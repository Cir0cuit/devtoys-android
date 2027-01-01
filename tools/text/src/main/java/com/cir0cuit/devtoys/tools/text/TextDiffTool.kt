package com.cir0cuit.devtoys.tools.text

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.LongTextNote
import com.cir0cuit.devtoys.core.ui.MAX_SHOWN_CHARS
import com.cir0cuit.devtoys.core.ui.NumberedTextField
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.previewOf
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.rememberTextFileOpener
import com.cir0cuit.devtoys.core.ui.shareText
import com.cir0cuit.devtoys.core.ui.uiPlural
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import com.github.difflib.DiffUtils
import com.github.difflib.UnifiedDiffUtils
import com.github.difflib.algorithm.DiffAlgorithmListener
import com.github.difflib.patch.ChangeDelta
import com.github.difflib.patch.Chunk
import com.github.difflib.patch.Patch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

private val diffModes = listOf(R.string.text_diff_mode_words, R.string.text_diff_mode_chars, R.string.text_diff_mode_patch)

class TextDiffTool : Tool {
    override val descriptor = ToolDescriptor(
        "text-diff", R.string.text_diff_title, R.string.text_diff_description,
        Icons.Default.Difference, ToolCategory.TEXT, R.string.text_diff_keywords
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        var tabIndex by rememberSaveable { mutableStateOf(0) }
        var oldText by rememberText()
        var newText by rememberText()
        var mode by rememberSaveable { mutableStateOf(0) }
        var ignoreCase by rememberSaveable { mutableStateOf(false) }
        var trim by rememberSaveable { mutableStateOf(false) }
        var ignoreSpace by rememberSaveable { mutableStateOf(false) }
        var ignoreBlank by rememberSaveable { mutableStateOf(false) }
        val options = DiffOptions(ignoreCase, trim, ignoreSpace, ignoreBlank, charLevel = mode == 1)
        val patchMode = mode == 2

        fun loaded(text: String, set: (String) -> Unit) {
            if (text.contains('\u0000')) {
                Toast.makeText(context, context.getString(R.string.text_diff_binary_file), Toast.LENGTH_LONG).show()
            } else {
                set(text)
            }
        }
        val openOld = rememberTextFileOpener { _, text -> loaded(text) { oldText = it } }
        val openNew = rememberTextFileOpener { _, text -> loaded(text) { newText = it } }
        val savePatch = rememberFileSaver("text/x-patch")
        val swap = { val t = oldText; oldText = newText; newText = t }

        var result by remember { mutableStateOf<DiffResult?>(null) }
        var resultKey by remember { mutableStateOf<List<Any>?>(null) }
        val key = listOf(oldText, newText, options, patchMode)
        val ready = resultKey == key
        LaunchedEffect(key, tabIndex) {
            if (tabIndex != 2 || ready) return@LaunchedEffect
            result = withContext(Dispatchers.Default) {
                if (patchMode) unifiedDiffResult(oldText, newText, options) { ensureActive() }
                else computeDiff(oldText, newText, options) { ensureActive() }
            }
            resultKey = key
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { FitText(stringResource(R.string.text_diff_old_text)) })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { FitText(stringResource(R.string.text_diff_new_text)) })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { FitText(stringResource(R.string.text_diff_differences)) })
            }
            Spacer(modifier = Modifier.height(8.dp))
            val paneModifier = Modifier.weight(1f).fillMaxWidth()
            when (tabIndex) {
                0 -> {
                    InputHeader(stringResource(R.string.text_diff_old_text), stringResource(R.string.text_diff_open_old), onPaste = { oldText = it }, onClear = { oldText = "" }.takeIf { oldText.isNotEmpty() }, onOpen = openOld, onSwap = swap)
                    NumberedTextField(oldText, { oldText = it }, modifier = paneModifier, label = stringResource(R.string.text_diff_old_text))
                }
                1 -> {
                    InputHeader(stringResource(R.string.text_diff_new_text), stringResource(R.string.text_diff_open_new), onPaste = { newText = it }, onClear = { newText = "" }.takeIf { newText.isNotEmpty() }, onOpen = openNew, onSwap = swap)
                    NumberedTextField(newText, { newText = it }, modifier = paneModifier, label = stringResource(R.string.text_diff_new_text))
                }
                else -> {
                    SegmentedRow(diffModes.indices.toList(), mode, { mode = it }) { stringResource(diffModes[it]) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(ignoreCase, { ignoreCase = !ignoreCase }, label = { Text(stringResource(R.string.text_shared_ignore_case), maxLines = 1) })
                        FilterChip(trim, { trim = !trim }, label = { Text(stringResource(R.string.text_diff_trim_lines), maxLines = 1) })
                        FilterChip(ignoreSpace, { ignoreSpace = !ignoreSpace }, label = { Text(stringResource(R.string.text_diff_ignore_spaces), maxLines = 1) })
                        FilterChip(
                            ignoreBlank && !patchMode, { ignoreBlank = !ignoreBlank },
                            label = { Text(stringResource(R.string.text_diff_ignore_blank_lines), maxLines = 1) },
                            enabled = !patchMode
                        )
                    }
                    val shown = result.takeIf { ready }
                    val text = shown?.text.orEmpty()
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            shown?.summary?.asString() ?: stringResource(R.string.text_diff_differences),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (shown?.summary != null) {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(text)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.text_diff_copy_differences), modifier = Modifier.size(20.dp))
                            }
                            if (patchMode) {
                                IconButton(onClick = { shareText(context, text, "changes.patch") }) {
                                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.text_diff_share_patch), modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { savePatch("changes.patch", text.toByteArray()) }) {
                                    Icon(Icons.Default.Save, contentDescription = stringResource(R.string.text_diff_save_patch), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    val notice = if (shown == null) stringResource(R.string.text_diff_computing) else shown.message?.asString()
                    Surface(modifier = paneModifier, color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
                        Column {
                            Box(Modifier.weight(1f).padding(16.dp).horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) {
                                Text(if (shown == null || notice != null) AnnotatedString(notice.orEmpty()) else shown.view, style = CodeTextStyle)
                            }
                            if (shown != null && shown.view.length < text.length) LongTextNote(shown.view.length, text.length)
                        }
                    }
                }
            }
        }
    }
}

/** Pane header with Paste and Clear, plus Open file and Swap old/new actions. */
@Composable
private fun InputHeader(title: String, openLabel: String, onPaste: (String) -> Unit, onClear: (() -> Unit)?, onOpen: () -> Unit, onSwap: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { PaneHeader(title, onPaste = onPaste, onClear = onClear) }
        IconButton(onClick = onOpen) {
            Icon(Icons.Default.FolderOpen, contentDescription = openLabel, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onSwap) {
            Icon(Icons.Default.SwapVert, contentDescription = stringResource(R.string.text_diff_swap), modifier = Modifier.size(20.dp))
        }
    }
}

internal data class DiffOptions(
    val ignoreCase: Boolean = false,
    val trim: Boolean = false,
    val ignoreAllSpace: Boolean = false,
    val ignoreBlankLines: Boolean = false,
    val charLevel: Boolean = false
) {
    val plain get() = !ignoreCase && !trim && !ignoreAllSpace

    fun normalize(line: String): String {
        var s = if (ignoreAllSpace) WHITESPACE.replace(line, "") else if (trim) line.trim() else line
        if (ignoreCase) s = s.lowercase()
        return s
    }
}

/**
 * [view] is what fits on screen, [text] the complete result for Copy, Share and Save.
 * [summary] is null when there is nothing to report (empty input or no differences); [message] then says why.
 */
internal class DiffResult(val view: AnnotatedString, val summary: UiText?, val text: String = view.text, val message: UiText? = null)

/** Lines [oldStart, oldEnd) were replaced by lines [newStart, newEnd); one of the ranges may be empty. */
internal data class LineChange(val oldStart: Int, val oldEnd: Int, val newStart: Int, val newEnd: Int)

private class TooManyDifferences : RuntimeException()

private const val MAX_DIFF_MILLIS = 10_000L
/** Time for the highlights inside lines; the lines left after it are only coloured as a whole. */
private const val MAX_INLINE_MILLIS = 2_000L
private const val MAX_SHOWN_LINES = 3_000

private val WHITESPACE = Regex("\\s+")
private val TOKEN = Regex("[\\p{L}\\p{N}_]+|\\s+|.")
private const val MAX_INLINE_TOKENS = 4_000
private val RED = Color(0xFFE53935)
private val GREEN = Color(0xFF43A047)

private fun message(@StringRes text: Int) = DiffResult(AnnotatedString(""), null, message = uiText(text))

private fun summary(changes: List<LineChange>): UiText {
    val added = changes.sumOf { it.newEnd - it.newStart }
    val removed = changes.sumOf { it.oldEnd - it.oldStart }
    return uiText(
        R.string.text_diff_summary,
        uiPlural(R.plurals.text_diff_summary_lines, removed, added, removed),
        uiPlural(R.plurals.text_diff_summary_changes, changes.size)
    )
}

/** Calls [check] on every step of the diff, so a cancelled run stops, and gives up after [MAX_DIFF_MILLIS]. */
private inline fun limited(noinline check: () -> Unit, compare: (onStep: () -> Unit) -> DiffResult): DiffResult {
    val deadline = System.nanoTime() + MAX_DIFF_MILLIS * 1_000_000
    return try {
        compare {
            check()
            if (System.nanoTime() > deadline) throw TooManyDifferences()
        }
    } catch (e: TooManyDifferences) {
        message(R.string.text_diff_too_many_differences)
    } catch (e: OutOfMemoryError) {
        message(R.string.text_diff_too_large)
    }
}

/**
 * Myers diff of two line lists. Lines that occur on one side only cannot match, so they are set aside first;
 * that changes nothing in the result and keeps very different texts fast.
 */
internal fun diffLines(a: List<String>, b: List<String>, onStep: () -> Unit = {}): List<LineChange> {
    val inA = a.toHashSet()
    val inB = b.toHashSet()
    val commonA = a.indices.filter { a[it] in inB }
    val commonB = b.indices.filter { b[it] in inA }
    val keptA = BooleanArray(a.size).also { kept -> commonA.forEach { kept[it] = true } }
    val keptB = BooleanArray(b.size).also { kept -> commonB.forEach { kept[it] = true } }
    val listener = object : DiffAlgorithmListener {
        override fun diffStart() {}
        override fun diffStep(value: Int, max: Int) = onStep()
        override fun diffEnd() {}
    }
    DiffUtils.diff(commonA.map { a[it] }, commonB.map { b[it] }, listener).deltas.forEach { d ->
        repeat(d.source.size()) { keptA[commonA[d.source.position + it]] = false }
        repeat(d.target.size()) { keptB[commonB[d.target.position + it]] = false }
    }
    // The kept lines pair up in order; everything between two pairs is one change.
    val changes = mutableListOf<LineChange>()
    var i = 0
    var j = 0
    while (i < a.size || j < b.size) {
        val oldStart = i
        val newStart = j
        while (i < a.size && !keptA[i]) i++
        while (j < b.size && !keptB[j]) j++
        if (i > oldStart || j > newStart) {
            changes += LineChange(oldStart, i, newStart, j)
        } else {
            i++
            j++
        }
    }
    return changes
}

private fun characters(s: String) = s.codePoints().toArray().map { String(Character.toChars(it)) }

/** Character ranges that differ between two lines, compared by word or by character. */
internal fun changedRanges(a: String, b: String, byChar: Boolean): Pair<List<IntRange>, List<IntRange>> {
    val ta = if (byChar) characters(a) else TOKEN.findAll(a).map { it.value }.toList()
    val tb = if (byChar) characters(b) else TOKEN.findAll(b).map { it.value }.toList()
    // Long lines fall back to whole-line highlighting; Myers is O(N*D) per line pair.
    if (ta.size + tb.size > MAX_INLINE_TOKENS) return emptyList<IntRange>() to emptyList()
    val offA = ta.runningFold(0) { acc, t -> acc + t.length }
    val offB = tb.runningFold(0) { acc, t -> acc + t.length }
    val ra = mutableListOf<IntRange>()
    val rb = mutableListOf<IntRange>()
    DiffUtils.diff(ta, tb).deltas.forEach { d ->
        val s = d.source
        val t = d.target
        if (s.lines.isNotEmpty()) ra += offA[s.position] until offA[s.position + s.lines.size]
        if (t.lines.isNotEmpty()) rb += offB[t.position] until offB[t.position + t.lines.size]
    }
    return ra to rb
}

/** The part of a result that is laid out on screen: whole lines, up to [MAX_SHOWN_CHARS] characters and [MAX_SHOWN_LINES] lines. */
private fun shownPart(full: AnnotatedString): AnnotatedString {
    val limit = previewOf(full.text).length
    var lines = 0
    for (i in 0 until limit) {
        if (full.text[i] == '\n' && ++lines == MAX_SHOWN_LINES) return full.subSequence(0, i + 1)
    }
    return if (limit == full.length) full else full.subSequence(0, limit)
}

internal fun buildDiff(oldText: String, newText: String, options: DiffOptions = DiffOptions()): AnnotatedString =
    computeDiff(oldText, newText, options).view

/** Line diff with context and inline highlights. [check] is called often and may throw to stop the work. */
internal fun computeDiff(oldText: String, newText: String, options: DiffOptions = DiffOptions(), check: () -> Unit = {}): DiffResult {
    if (oldText.isEmpty() && newText.isEmpty()) return message(R.string.text_diff_empty)
    if (oldText == newText) return message(R.string.text_diff_identical)
    return limited(check) { onStep ->
        val oldAll = oldText.lines()
        val newAll = newText.lines()
        // Indexes of the lines taking part in the comparison; skipped blank lines keep their original numbers.
        val oldIdx = oldAll.indices.filter { !options.ignoreBlankLines || oldAll[it].isNotBlank() }
        val newIdx = newAll.indices.filter { !options.ignoreBlankLines || newAll[it].isNotBlank() }
        val changes = diffLines(oldIdx.map { options.normalize(oldAll[it]) }, newIdx.map { options.normalize(newAll[it]) }, onStep)
        if (changes.isEmpty()) {
            return message(if (oldAll == newAll) R.string.text_diff_only_line_endings else R.string.text_diff_none_with_options)
        }

        val inlineDeadline = System.nanoTime() + MAX_INLINE_MILLIS * 1_000_000
        val full = buildAnnotatedString {
            var printed = 0
            var offset = 0
            fun gap() = withStyle(SpanStyle(color = Color.Gray)) { append(" ... |  ... | \n") }
            fun context(from: Int, to: Int) {
                for (i in from until to) {
                    append(String.format(Locale.ROOT, "%4d | %4d |   ", oldIdx[i] + 1, newIdx[i + offset] + 1))
                    append(oldAll[oldIdx[i]])
                    append("\n")
                }
            }
            fun changed(prefix: String, text: String, color: Color, ranges: List<IntRange>) {
                val from = length
                append(prefix)
                val start = length
                append(text)
                append("\n")
                if (from >= MAX_SHOWN_CHARS) return
                addStyle(SpanStyle(color = color, background = color.copy(alpha = 0.13f)), from, length)
                ranges.forEach { addStyle(SpanStyle(background = color.copy(alpha = 0.4f)), start + it.first, start + it.last + 1) }
            }

            changes.forEachIndexed { index, change ->
                check()
                val start = maxOf(printed, change.oldStart - 3)
                if (start > printed) gap()
                context(start, change.oldStart)

                val oldLines = (change.oldStart until change.oldEnd).map { oldAll[oldIdx[it]] }
                val newLines = (change.newStart until change.newEnd).map { newAll[newIdx[it]] }
                // Inline highlights pair the n-th removed line with the n-th added line; what is not shown needs none.
                var estimate = length
                val inline = (0 until minOf(oldLines.size, newLines.size)).asSequence()
                    .takeWhile { i -> (System.nanoTime() < inlineDeadline && estimate < MAX_SHOWN_CHARS).also { estimate += oldLines[i].length } }
                    .map { check(); changedRanges(oldLines[it], newLines[it], options.charLevel) }
                    .toList()
                oldLines.forEachIndexed { i, line ->
                    val number = String.format(Locale.ROOT, "%4d | %4s | - ", oldIdx[change.oldStart + i] + 1, "")
                    changed(number, line, RED, inline.getOrNull(i)?.first.orEmpty())
                }
                newLines.forEachIndexed { i, line ->
                    val number = String.format(Locale.ROOT, "%4s | %4d | + ", "", newIdx[change.newStart + i] + 1)
                    changed(number, line, GREEN, inline.getOrNull(i)?.second.orEmpty())
                }

                offset = change.newEnd - change.oldEnd
                val end = minOf(change.oldEnd + 3, changes.getOrNull(index + 1)?.oldStart ?: oldIdx.size)
                context(change.oldEnd, end)
                printed = end
            }
            if (printed < oldIdx.size) gap()
        }
        DiffResult(shownPart(full), summary(changes), full.text)
    }
}

private const val NO_FINAL_BREAK = "\n\\ No newline at end of file"

/**
 * Unified diff (`diff -u`, `git apply` format) over the original lines; blank lines always take part.
 * A \r stays part of its line, and a last line without a line break carries the marker git expects after it.
 */
internal fun unifiedDiff(
    oldText: String, newText: String, options: DiffOptions = DiffOptions(), onStep: () -> Unit = {}
): Pair<String, List<LineChange>> {
    fun split(s: String): List<String> {
        val lines = s.split('\n')
        return if (lines.last().isEmpty()) lines.dropLast(1) else lines.dropLast(1) + (lines.last() + NO_FINAL_BREAK)
    }
    val a = split(oldText)
    val b = split(newText)
    val changes = if (options.plain) {
        diffLines(a, b, onStep)
    } else {
        diffLines(a.map { options.normalize(it.removeSuffix(NO_FINAL_BREAK)) }, b.map { options.normalize(it.removeSuffix(NO_FINAL_BREAK)) }, onStep)
    }
    if (changes.isEmpty()) return "" to changes
    val patch = Patch<String>()
    changes.forEach {
        patch.addDelta(ChangeDelta(Chunk(it.oldStart, a.subList(it.oldStart, it.oldEnd)), Chunk(it.newStart, b.subList(it.newStart, it.newEnd))))
    }
    // java-diff-utils writes an empty range as "-1,0"; diff and git apply expect the line before it ("-0,0").
    val lines = UnifiedDiffUtils.generateUnifiedDiff("a/text", "b/text", a, patch, 3).map { line ->
        if (!line.startsWith("@@")) line
        else EMPTY_RANGE.replace(line) { "${it.groupValues[1]}${it.groupValues[2].toInt() - 1},0 " }
    }
    return lines.joinToString("\n", postfix = "\n") to changes
}

private val EMPTY_RANGE = Regex("([-+])(\\d+),0 ")

internal fun unifiedDiffResult(oldText: String, newText: String, options: DiffOptions, check: () -> Unit = {}): DiffResult {
    if (oldText.isEmpty() && newText.isEmpty()) return message(R.string.text_diff_empty)
    if (oldText == newText) return message(R.string.text_diff_identical)
    return limited(check) { onStep ->
        val (text, changes) = unifiedDiff(oldText, newText, options, onStep)
        if (changes.isEmpty()) return message(R.string.text_diff_none_with_options)
        val full = buildAnnotatedString {
            text.removeSuffix("\n").split("\n").forEachIndexed { i, line ->
                val color = when {
                    // Only the first two lines are file headers: a removed "-- x" also starts with "---".
                    i < 2 || line.startsWith("@@") || line.startsWith("\\") -> Color.Gray
                    line.startsWith("+") -> GREEN
                    line.startsWith("-") -> RED
                    else -> null
                }
                // Like git, show a carriage return only where a line changed.
                val shown = line.replace('\r', if (color == GREEN || color == RED) '␍' else ' ')
                if (color != null && length < MAX_SHOWN_CHARS) withStyle(SpanStyle(color = color)) { append(shown) } else append(shown)
                append("\n")
            }
        }
        DiffResult(shownPart(full), summary(changes), text)
    }
}
