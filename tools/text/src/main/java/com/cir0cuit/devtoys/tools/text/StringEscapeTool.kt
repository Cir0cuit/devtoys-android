package com.cir0cuit.devtoys.tools.text

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiPlural
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor

internal enum class EscapeFormat(val label: UiText) {
    JSON("JSON"),
    JAVA("Java"),
    KOTLIN("Kotlin"),
    JAVASCRIPT("JavaScript"),
    CSHARP("C#"),
    PYTHON("Python"),
    SQL(uiText(R.string.string_escape_format_sql)),
    SHELL("Shell (POSIX)"),
    CSV(uiText(R.string.string_escape_format_csv)),
    REGEX(uiText(R.string.string_escape_format_regex)),
    UNICODE("Unicode \\uXXXX"),
    UNICODE_BRACES("Unicode \\u{X}");

    constructor(name: String) : this(UiText.Plain(name))
}

class StringEscapeTool : Tool {
    override val descriptor = ToolDescriptor(
        "string-escape", R.string.string_escape_title, R.string.string_escape_description,
        Icons.Default.FormatQuote, ToolCategory.TEXT,
        R.string.string_escape_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("Say \"hi\"\n\tto café")
        OnSharedText { input = it }
        var formatName by rememberSaveable { mutableStateOf(EscapeFormat.JSON.name) }
        var unescape by rememberSaveable { mutableStateOf(false) }
        val format = EscapeFormat.entries.firstOrNull { it.name == formatName } ?: EscapeFormat.JSON

        val result by rememberDebounced(Result.success(""), input, format, unescape) {
            runCatching { if (unescape) unescapeString(input, format) else escapeString(input, format) }
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(input, { input = it }, stringResource(UiR.string.common_input), minLines = 4)
            Spacer(Modifier.height(16.dp))
            SelectField(stringResource(R.string.string_escape_format), format, EscapeFormat.entries, { formatName = it.name }, Modifier.fillMaxWidth()) { it.label.asString() }
            Spacer(Modifier.height(8.dp))
            SegmentedRow(listOf(false, true), unescape, { unescape = it }) { stringResource(if (it) R.string.string_escape_unescape else R.string.string_escape_escape) }
            Spacer(Modifier.height(16.dp))
            val error = result.exceptionOrNull()
            if (error != null) {
                Text(error.uiText()?.asString() ?: stringResource(R.string.string_escape_error_unknown), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            } else {
                val output = result.getOrDefault("")
                OutputPanel(output, label = stringResource(if (unescape) R.string.string_escape_unescaped else R.string.string_escape_escaped))
                if (output.isNotEmpty()) {
                    TextButton(onClick = { input = output; unescape = !unescape }) {
                        Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.text_shared_use_result))
                    }
                }
            }
        }
    }
}

private fun hex4(c: Int) = Integer.toHexString(c).uppercase().padStart(4, '0')

/** Escapes [s] so it can be pasted inside a string literal (or field) of [format]. */
internal fun escapeString(s: String, format: EscapeFormat): String = when (format) {
    EscapeFormat.SQL -> s.replace("'", "''")
    EscapeFormat.SHELL -> "'" + s.replace("'", "'\\''") + "'"
    EscapeFormat.CSV -> "\"" + s.replace("\"", "\"\"") + "\""
    EscapeFormat.REGEX -> buildString { s.forEach { if (it in "\\^$.|?*+()[]{}") append('\\'); append(it) } }
    EscapeFormat.UNICODE -> buildString { s.forEach { if (it.code in 0x20..0x7E) append(it) else append("\\u").append(hex4(it.code)) } }
    EscapeFormat.UNICODE_BRACES -> buildString {
        s.codePoints().forEach { if (it in 0x20..0x7E) appendCodePoint(it) else append("\\u{").append(Integer.toHexString(it).uppercase()).append('}') }
    }
    else -> buildString {
        for (c in s) {
            when {
                c == '\\' -> append("\\\\")
                c == '"' -> append("\\\"")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c == '\b' -> append("\\b")
                c == '\u000C' && format != EscapeFormat.KOTLIN -> append("\\f")
                c == '$' && format == EscapeFormat.KOTLIN -> append("\\$")
                c.code < 0x20 || c.code == 0x7F || c.code == 0x2028 || c.code == 0x2029 -> append("\\u").append(hex4(c.code))
                else -> append(c)
            }
        }
    }
}

/**
 * Reverses [escapeString]. The C-style formats share one lenient decoder that accepts the escapes of
 * all of them. Throws UiException naming the 1-based position of an invalid escape.
 */
internal fun unescapeString(s: String, format: EscapeFormat): String = when (format) {
    EscapeFormat.SQL -> s.replace("''", "'")
    EscapeFormat.SHELL -> unescapeShell(s)
    EscapeFormat.CSV -> unescapeCsv(s)
    EscapeFormat.REGEX -> Regex("\\\\([\\\\^$.|?*+()\\[\\]{}])").replace(s) { it.groupValues[1] }
    EscapeFormat.UNICODE, EscapeFormat.UNICODE_BRACES ->
        Regex("\\\\u\\{([0-9A-Fa-f]{1,6})\\}|\\\\u([0-9A-Fa-f]{4})|\\\\U([0-9A-Fa-f]{8})").replace(s) { m ->
            val hex = m.groupValues.drop(1).first { it.isNotEmpty() }
            codePointString(hex.toLong(16).toInt(), m.range.first)
        }
    else -> unescapeCStyle(s, octal = format == EscapeFormat.JAVA || format == EscapeFormat.PYTHON || format == EscapeFormat.JAVASCRIPT)
}

/** How the user writes a backslash that starts no escape. */
private const val LITERAL_BACKSLASH = "\\\\"

private fun codePointString(cp: Int, index: Int): String {
    requireUi(Character.isValidCodePoint(cp)) { uiText(R.string.string_escape_error_code_point, index + 1) }
    return String(Character.toChars(cp))
}

private fun unescapeCStyle(s: String, octal: Boolean): String = buildString {
    var i = 0
    fun hexAt(start: Int, len: Int): Int {
        val digits = s.substring(start, minOf(start + len, s.length))
        requireUi(digits.length == len && digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            uiPlural(R.plurals.string_escape_error_hex_digits, len, start - 1, len, LITERAL_BACKSLASH)
        }
        return digits.toLong(16).toInt()
    }
    while (i < s.length) {
        val c = s[i]
        if (c != '\\') { append(c); i++; continue }
        requireUi(i + 1 < s.length) { uiText(R.string.string_escape_error_lone_backslash, i + 1, LITERAL_BACKSLASH) }
        val e = s[i + 1]
        i += 2
        if (octal && e in '0'..'7') {
            // Java's rule: up to three digits, but only two when the first is above 3 (\377 is the highest).
            val max = if (e <= '3') 3 else 2
            val digits = s.substring(i - 1, minOf(i - 1 + max, s.length)).takeWhile { it in '0'..'7' }
            append(digits.toInt(8).toChar())
            i += digits.length - 1
            continue
        }
        when (e) {
            'n' -> append('\n'); 'r' -> append('\r'); 't' -> append('\t'); 'b' -> append('\b')
            'f' -> append('\u000C'); 'v' -> append('\u000B'); '0' -> append('\u0000'); 'a' -> append('\u0007')
            '\\', '"', '\'', '/', '$', '`', '?' -> append(e)
            '\n' -> {} // line continuation
            'x' -> { append(hexAt(i, 2).toChar()); i += 2 }
            'U' -> { append(codePointString(hexAt(i, 8), i - 2)); i += 8 }
            'u' -> if (i < s.length && s[i] == '{') {
                val close = s.indexOf('}', i)
                requireUi(close > i + 1 && close - i <= 7) { uiText(R.string.string_escape_error_braces, "\\u{…}", i - 1) }
                append(codePointString(hexAt(i + 1, close - i - 1), i - 2))
                i = close + 1
            } else {
                append(hexAt(i, 4).toChar()); i += 4
            }
            else -> throw UiException(R.string.string_escape_error_unknown_escape, "\\$e", i - 1, LITERAL_BACKSLASH)
        }
    }
}

/** Decodes one POSIX shell word: single quotes, double quotes and backslashes. */
private fun unescapeShell(s: String): String = buildString {
    var i = 0
    val start = s.trimStart()
    var t = start.trimEnd()
    // The last space of "a\ " is escaped and belongs to the word.
    if (t.length < start.length && t.takeLastWhile { it == '\\' }.length % 2 == 1) t = start.take(t.length + 1)
    while (i < t.length) {
        when (val c = t[i]) {
            '\'' -> {
                val end = t.indexOf('\'', i + 1)
                requireUi(end >= 0) { uiText(R.string.string_escape_error_single_quote, i + 1) }
                append(t, i + 1, end); i = end + 1
            }
            '"' -> {
                i++
                while (true) {
                    requireUi(i < t.length) { uiText(R.string.string_escape_error_double_quote) }
                    val d = t[i]
                    if (d == '"') { i++; break }
                    if (d == '\\' && i + 1 < t.length && t[i + 1] in "$`\"\\\n") {
                        if (t[i + 1] != '\n') append(t[i + 1]) // backslash and line break: the line goes on
                        i += 2
                    } else { append(d); i++ }
                }
            }
            '\\' -> {
                requireUi(i + 1 < t.length) { uiText(R.string.string_escape_error_lone_backslash, i + 1, LITERAL_BACKSLASH) }
                if (t[i + 1] != '\n') append(t[i + 1])
                i += 2
            }
            else -> { append(c); i++ }
        }
    }
}

private fun unescapeCsv(s: String): String {
    val t = s.trim()
    if (!t.startsWith('"')) return s
    requireUi(t.length >= 2 && t.endsWith('"')) { uiText(R.string.string_escape_error_csv_end) }
    val inner = t.substring(1, t.length - 1)
    requireUi('"' !in inner.replace("\"\"", "")) { uiText(R.string.string_escape_error_csv_unpaired) }
    return inner.replace("\"\"", "\"")
}
