package com.cir0cuit.devtoys.tools.text

import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.NumberedTextField
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.util.regex.PatternSyntaxException
import kotlin.random.Random

// Operation key (saved state, applyLineOperation) to menu label.
private val operations = listOf(
    "Sort" to "Sort A–Z",
    "Sort Desc" to "Sort Z–A",
    "Natural" to "Natural sort",
    "Sort Ci" to "Sort, ignoring case",
    "Sort Length" to "Sort by length",
    "Reverse" to "Reverse",
    "Shuffle" to "Shuffle",
    "Dedupe" to "Remove duplicates",
    "Dedupe Ci" to "Remove duplicates, ignoring case",
    "Duplicates" to "Keep only duplicates",
    "Count Each" to "Count occurrences",
    "Filter" to "Filter lines (grep)",
    "Join" to "Join lines into a list",
    "Split" to "Split into lines",
    "Remove Blank" to "Remove blank lines",
    "Trim" to "Trim lines",
    "Trim End" to "Strip trailing whitespace",
    "Number" to "Number lines",
    "Unnumber" to "Remove line numbers",
    "Tabs To Spaces" to "Tabs to spaces",
    "Spaces To Tabs" to "Leading spaces to tabs",
    "To LF" to "Line endings to LF",
    "To CRLF" to "Line endings to CRLF",
    "Remove BOM" to "Remove BOM"
)

private val quotes = listOf("" to "None", "'" to "'a' (doubles ' inside)", "\"" to "\"a\" (\\\" inside)")
private val wraps = listOf("" to "None", "()" to "( )", "[]" to "[ ]", "{}" to "{ }")

/** Settings used by some operations; the defaults suit every other operation. */
internal data class LineOptions(
    val pattern: String = "",
    val regex: Boolean = false,
    val ignoreCase: Boolean = false,
    val invert: Boolean = false,
    val separator: String = ", ",
    val quote: String = "",
    val wrap: String = "",
    val delimiter: String = ",",
    val tabWidth: Int = 4,
    val seed: Int = 0
)

class LineToolsTool : Tool {
    override val descriptor = ToolDescriptor(
        "line-tools", "Line Tools", "Sort, filter, dedupe, join or fix lines",
        Icons.AutoMirrored.Filled.Sort, ToolCategory.TEXT,
        listOf("line", "sort", "dedupe", "count", "grep", "filter", "join", "split", "crlf", "uniq", "shuffle"),
        accepts = setOf(ShareKind.TEXT),
        fileTypes = setOf("txt", "log", "text")
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("banana\napple\ncherry\napple")
        OnSharedText { input = it }
        var operation by rememberSaveable { mutableStateOf("Sort") }
        val op = operation.takeIf { saved -> operations.any { it.first == saved } } ?: "Sort"
        var pattern by rememberText()
        var regex by rememberSaveable { mutableStateOf(false) }
        var ignoreCase by rememberSaveable { mutableStateOf(false) }
        var invert by rememberSaveable { mutableStateOf(false) }
        var separator by rememberText(", ")
        var quote by rememberSaveable { mutableStateOf("") }
        var wrap by rememberSaveable { mutableStateOf("") }
        var delimiter by rememberText(",")
        var tabWidth by rememberSaveable { mutableStateOf(4) }
        var seed by rememberSaveable { mutableStateOf(Random.nextInt()) }
        val options = LineOptions(pattern, regex, ignoreCase, invert, separator, quote, wrap, delimiter, tabWidth, seed)

        val result by rememberDebounced<LineResult?>(null, input, op, options) {
            try {
                if (regex && (op == "Filter" || op == "Split")) regexRunner.run { computeLines(input, op, options) } else computeLines(input, op, options)
            } catch (e: SlowRegexException) {
                LineResult("", 0, 0, false, e.message)
            }
        }
        val output = result?.output.orEmpty()
        val error = result?.error

        ToolScaffold(descriptor.title, modifier = modifier, scrollable = false) {
            PaneHeader("Input", onPaste = { input = it }, onClear = { input = "" }.takeIf { input.isNotEmpty() })
            NumberedTextField(input, { input = it }, modifier = Modifier.weight(1f).fillMaxWidth(), label = "Input")
            Spacer(Modifier.height(8.dp))
            OptionDropdown("Operation", op, operations, { operation = it }, Modifier.fillMaxWidth())
            when (op) {
                "Filter" -> {
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text(if (regex) "Regular expression" else "Text to find") },
                        singleLine = true,
                        textStyle = CodeTextStyle,
                        isError = error != null,
                        supportingText = if (error != null) { { Text(error) } } else null,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(regex, { regex = !regex }, label = { Text("Regex", maxLines = 1) })
                        FilterChip(ignoreCase, { ignoreCase = !ignoreCase }, label = { Text("Ignore case", maxLines = 1) })
                        FilterChip(invert, { invert = !invert }, label = { Text("Invert", maxLines = 1) })
                    }
                }
                "Shuffle" -> TextButton(onClick = { seed = Random.nextInt() }) { Text("Shuffle again") }
                "Join" -> {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = separator,
                            onValueChange = { separator = it },
                            label = { Text("Separator", maxLines = 1) },
                            singleLine = true,
                            textStyle = CodeTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        OptionDropdown("Wrap", wrap, wraps, { wrap = it }, Modifier.weight(1f))
                    }
                    OptionDropdown("Quote", quote, quotes, { quote = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                "Split" -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = delimiter,
                        onValueChange = { delimiter = it },
                        label = { Text("Delimiter", maxLines = 1) },
                        singleLine = true,
                        textStyle = CodeTextStyle,
                        isError = error != null,
                        supportingText = { Text(error ?: "Leave empty to split on whitespace") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(regex, { regex = !regex }, label = { Text("Regex", maxLines = 1) }, modifier = Modifier.padding(start = 8.dp))
                }
                "Tabs To Spaces", "Spaces To Tabs" -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tab width", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    SegmentedRow(listOf(2, 4, 8), tabWidth, { tabWidth = it }, Modifier.weight(2f))
                }
            }
            PaneHeader(outputTitle(result), copyText = output)
            NumberedTextField(output, { }, modifier = Modifier.weight(1f).fillMaxWidth(), readOnly = true, label = "Output")
        }
    }
}

/** Dropdown over key-to-label pairs; [selected] and [onSelect] use the key. */
@Composable
private fun OptionDropdown(
    label: String,
    selected: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) = SelectField(label, options.firstOrNull { it.first == selected } ?: options.first(), options, { onSelect(it.first) }, modifier) { it.second }

internal data class LineResult(val output: String, val inputLines: Int, val outputLines: Int, val filtered: Boolean, val error: String? = null)

internal fun outputTitle(r: LineResult?): String {
    // On an error there is no output to count; the error shows under the input field.
    if (r == null || r.error != null) return "Output"
    val count = when {
        r.filtered -> "${r.outputLines} of ${r.inputLines} lines"
        r.outputLines == 1 -> "1 line"
        else -> "${r.outputLines} lines"
    }
    val ending = describeLineEnding(r.output)
    return if (ending.isEmpty()) "Output, $count" else "Output, $count, $ending"
}

internal fun computeLines(input: String, operation: String, options: LineOptions): LineResult = try {
    val out = applyLineOperation(input, operation, options)
    LineResult(out, countLines(input), countLines(out), operation == "Filter")
} catch (e: PatternSyntaxException) {
    LineResult("", countLines(input), 0, false, "Invalid regex: ${regexErrorDescription(e)}. Escape special characters such as ( [ . * with \\.")
} catch (e: StackOverflowError) {
    LineResult("", countLines(input), 0, false, DEEP_REGEX)
} catch (e: OutOfMemoryError) {
    LineResult("", countLines(input), 0, false, RESULT_TOO_LARGE)
}

internal const val RESULT_TOO_LARGE = "The result is too large for the memory of this device."

/** The parser's description, except for an unclosed '[', which Java and ICU report as an illegal or reversed range. */
internal fun regexErrorDescription(e: PatternSyntaxException): String =
    if (hasUnclosedClass(e.pattern.orEmpty())) "Missing ] to close the character class" else e.description

private fun hasUnclosedClass(p: String): Boolean {
    var depth = 0
    var i = 0
    while (i < p.length) {
        when (p[i]) {
            '\\' -> if (p.startsWith("\\Q", i)) {
                val end = p.indexOf("\\E", i + 2)
                if (end < 0) return depth > 0
                i = end + 1
            } else i++
            '[' -> {
                depth++
                // A ']' right after '[' or '[^' is a literal member, not the end of the class.
                if (p.getOrNull(i + 1) == '^') i++
                if (p.getOrNull(i + 1) == ']') i++
            }
            ']' -> if (depth > 0) depth--
        }
        i++
    }
    return depth > 0
}

/** The kinds of line break in [s] with their counts, without the kinds that do not occur. */
internal fun lineBreaks(s: String): List<Pair<String, Int>> {
    val crlf = (0 until s.length - 1).count { s[it] == '\r' && s[it + 1] == '\n' }
    return listOf("LF" to s.count { it == '\n' } - crlf, "CRLF" to crlf, "CR" to s.count { it == '\r' } - crlf).filter { it.second > 0 }
}

/** Number of lines; a final line break ends the last line instead of starting a new one. */
internal fun countLines(s: String): Int =
    if (s.isEmpty()) 0 else lineBreaks(s).sumOf { it.second } + if (s.endsWith("\n") || s.endsWith("\r")) 0 else 1

/** "CRLF", "CR", "Mixed line endings" and/or "BOM"; empty for plain LF text without a BOM. */
internal fun describeLineEnding(s: String): String {
    val kinds = lineBreaks(s).map { it.first }
    val ending = if (kinds.size > 1) "Mixed line endings" else kinds.firstOrNull { it != "LF" }
    return listOfNotNull(ending, "BOM".takeIf { s.startsWith(Char(0xFEFF)) }).joinToString(", ")
}

private val CHUNK = Regex("[0-9]+|[^0-9]+")

/** Compares digit runs by numeric value, so "file2" sorts before "file10". */
internal val naturalOrder = Comparator<String> { a, b ->
    val x = CHUNK.findAll(a).iterator()
    val y = CHUNK.findAll(b).iterator()
    while (x.hasNext() && y.hasNext()) {
        val p = x.next().value
        val q = y.next().value
        val c = if (p[0] in '0'..'9' && q[0] in '0'..'9') {
            val pt = p.trimStart('0')
            val qt = q.trimStart('0')
            if (pt.length != qt.length) pt.length - qt.length else pt.compareTo(qt)
        } else {
            p.compareTo(q)
        }
        if (c != 0) return@Comparator c
    }
    if (x.hasNext()) 1 else if (y.hasNext()) -1 else a.compareTo(b)
}

private val LINE_NUMBER = Regex("^\\s*\\d+[.:)|]?[ \\t]+")

/** Resolves \n, \t and \\ escapes typed into a separator field. */
private fun unescape(s: String) = SEPARATOR_ESCAPE.replace(s) {
    when (it.groupValues[1]) { "n" -> "\n"; "t" -> "\t"; else -> "\\" }
}

private val SEPARATOR_ESCAPE = Regex("\\\\([nt\\\\])")

/** Puts [quote] around [s]: inner ' is doubled (SQL), inner " and \ get a backslash (JSON and code). */
private fun quoted(s: String, quote: String) = when (quote) {
    "'" -> "'" + s.replace("'", "''") + "'"
    "\"" -> "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    else -> s
}

private fun expandTabs(line: String, width: Int) = buildString {
    line.forEach { c -> if (c == '\t') repeat(width - length % width) { append(' ') } else append(c) }
}

private fun leadingSpacesToTabs(line: String, width: Int): String {
    val spaces = line.length - line.trimStart(' ').length
    return "\t".repeat(spaces / width) + line.substring(spaces - spaces % width)
}

internal fun applyLineOperation(input: String, operation: String, options: LineOptions = LineOptions()): String {
    if (input.isEmpty()) return ""
    when (operation) {
        "To LF" -> return input.replace("\r\n", "\n").replace('\r', '\n')
        "To CRLF" -> return input.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\r\n")
        "Remove BOM" -> return input.removePrefix(Char(0xFEFF).toString())
    }
    // A BOM belongs to the file, not to its first line.
    val bom = if (input.startsWith(Char(0xFEFF))) input.take(1) else ""
    val body = input.removePrefix(bom)
    val trailing = when {
        body.endsWith("\r\n") -> "\r\n"
        body.endsWith("\n") -> "\n"
        body.endsWith("\r") -> "\r"
        else -> ""
    }
    val sep = if ("\r\n" in body) "\r\n" else if ('\r' in body && '\n' !in body) "\r" else "\n"
    val lines = body.removeSuffix(trailing).lines()
    fun join(l: List<String>) = if (l.isEmpty()) "" else bom + l.joinToString(sep) + trailing
    return when (operation) {
        "Sort" -> join(lines.sorted())
        "Sort Desc" -> join(lines.sortedDescending())
        "Natural" -> join(lines.sortedWith(naturalOrder))
        "Sort Ci" -> join(lines.sortedWith(String.CASE_INSENSITIVE_ORDER))
        "Sort Length" -> join(lines.sortedBy { it.length })
        "Reverse" -> join(lines.reversed())
        "Shuffle" -> join(lines.shuffled(Random(options.seed)))
        "Dedupe" -> join(lines.distinct())
        "Dedupe Ci" -> join(lines.distinctBy { it.lowercase() })
        "Duplicates" -> join(lines.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toList())
        "Count Each" -> {
            // Like `sort | uniq -c | sort -rn`, ties kept in first-seen order.
            val counts = lines.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            val width = counts.first().value.toString().length
            join(counts.map { "${it.value.toString().padStart(width)} ${it.key}" })
        }
        "Filter" -> {
            val matches: (String) -> Boolean = if (options.regex) {
                val re = if (options.ignoreCase) Regex(options.pattern, RegexOption.IGNORE_CASE) else Regex(options.pattern)
                val pattern = re.toPattern();
                { line -> re.containsMatchIn(line) || (searchGaveUp(pattern, line) && throw SlowRegexException(DEEP_REGEX)) }
            } else {
                { it.contains(options.pattern, options.ignoreCase) }
            }
            join(lines.filter { matches(it) != options.invert })
        }
        "Join" -> {
            val open = options.wrap.take(1)
            val close = options.wrap.drop(1)
            lines.map { it.trim() }.filter { it.isNotEmpty() }
                .joinToString(unescape(options.separator), open, close) { quoted(it, options.quote) }
        }
        "Split" -> {
            val delimiter = when {
                options.delimiter.isEmpty() -> Regex("\\s+")
                options.regex -> Regex(options.delimiter)
                else -> Regex(Regex.escape(unescape(options.delimiter)))
            }
            val pattern = delimiter.toPattern()
            join(lines.flatMap { line ->
                delimiter.split(line).also {
                    if (options.regex && searchGaveUp(pattern, line, line.length - it.last().length)) throw SlowRegexException(DEEP_REGEX)
                }
            }.map { it.trim() }.filter { it.isNotEmpty() })
        }
        "Remove Blank" -> join(lines.filter { it.isNotBlank() })
        "Trim" -> join(lines.map { it.trim() })
        "Trim End" -> join(lines.map { it.trimEnd() })
        "Number" -> {
            val width = lines.size.toString().length
            join(lines.mapIndexed { i, l -> "${(i + 1).toString().padStart(width)}. $l" })
        }
        "Unnumber" -> join(lines.map { LINE_NUMBER.replaceFirst(it, "") })
        "Tabs To Spaces" -> join(lines.map { expandTabs(it, options.tabWidth) })
        "Spaces To Tabs" -> join(lines.map { leadingSpacesToTabs(it, options.tabWidth) })
        "Count" -> "Lines: ${lines.size}"
        else -> input
    }
}
