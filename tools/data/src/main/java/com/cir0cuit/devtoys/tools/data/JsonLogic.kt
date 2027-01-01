package com.cir0cuit.devtoys.tools.data

import androidx.compose.runtime.Composable
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.uiPlural
import com.cir0cuit.devtoys.core.ui.uiText
import com.google.gson.FormattingStyle
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSyntaxException
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.MalformedJsonException
import org.yaml.snakeyaml.error.MarkedYAMLException
import java.io.StringReader
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Date

internal enum class JsonIndent(private val text: UiText) {
    TWO(UiText.Plain("2")), FOUR(UiText.Plain("4")), TAB(uiText(R.string.json_indent_tab)), MINIFY(uiText(R.string.data_minify));

    val label: String @Composable get() = text.asString()
}

/** Independent texts below each other, or null when there are none. */
internal fun uiLines(texts: List<UiText>): UiText? = texts.reduceOrNull { a, b -> uiText(R.string.json_two_lines, a, b) }

private const val TRAILING_CONTENT = "Unexpected content after the JSON value"

private fun jsonReader(text: String, lenient: Boolean) =
    JsonReader(StringReader(text)).apply { setStrictness(if (lenient) Strictness.LENIENT else Strictness.STRICT) }

/**
 * Parses one JSON document and rejects anything after it. Lenient accepts comments, single quotes,
 * unquoted keys and trailing commas.
 */
internal fun parseJson(input: String, lenient: Boolean = false): JsonElement {
    val reader = jsonReader(if (lenient) scanLenientJson(input).text else input, lenient)
    val element = JsonParser.parseReader(reader)
    // JsonReader.toString() is "JsonReader at line X column Y path $"
    val location = try {
        if (reader.peek() == JsonToken.END_DOCUMENT) return element
        reader.toString().removePrefix("JsonReader ")
    } catch (e: MalformedJsonException) {
        // A stray '}' or ':' fails peek() with "Expected value" at the character itself; every other failure
        // is one past it. Shift to one past, which describeJsonError moves back onto the character.
        val m = Regex("""at line (\d+) column (\d+)""").find(e.message.orEmpty()) ?: throw e
        val column = m.groupValues[2].toInt() + if (e.message!!.startsWith("Expected value")) 1 else 0
        "at line ${m.groupValues[1]} column $column"
    }
    throw JsonSyntaxException("$TRAILING_CONTENT $location")
}

/** Lenient input as Gson should read it, and whether it holds unquoted numbers that JSON does not know. */
internal class LenientScan(val text: String, val hasForeignNumber: Boolean)

private val JSON_NUMBER = Regex("""-?(0|[1-9]\d*)(\.\d+)?([eE][+-]?\d+)?""")

private fun isForeignNumber(token: String) =
    (token[0].isDigit() || token[0] in "+-." || token == "NaN" || token == "Infinity") && !JSON_NUMBER.matches(token)

/**
 * Blanks trailing commas, which Gson would read as an extra null in arrays and reject in objects. The length stays
 * the same, so reported positions still fit [input]. Strings and all comment forms Gson accepts are skipped.
 */
internal fun scanLenientJson(input: String): LenientScan {
    var out: StringBuilder? = null
    var foreign = false
    var number = false // the last token looks like a number; it counts once it turns out not to be a key
    var last = '[' // last significant character: a structural one, or 'v' after a value or name
    var comma = -1
    var i = 0
    while (i < input.length) {
        val c = input[i]
        val next = input.getOrNull(i + 1)
        when {
            c == '#' || (c == '/' && next == '/') -> i = input.indexOf('\n', i).let { if (it < 0) input.length else it }
            c == '/' && next == '*' -> i = input.indexOf("*/", i + 2).let { if (it < 0) input.length else it + 2 }
            c == '"' || c == '\'' -> {
                i++
                while (i < input.length && input[i] != c) i += if (input[i] == '\\') 2 else 1
                i++
                last = 'v'
                number = false
            }
            isJsonLiteralChar(c) -> {
                val start = i
                while (i < input.length && isJsonLiteralChar(input[i])) i++
                number = isForeignNumber(input.substring(start, i))
                last = 'v'
            }
            else -> {
                if (!c.isWhitespace()) {
                    if (number && c != ':' && c != '=') foreign = true
                    number = false
                    val closes = c == ']' || c == '}'
                    if (closes && last == ',' && comma >= 0) out = (out ?: StringBuilder(input)).apply { setCharAt(comma, ' ') }
                    val separates = c == ',' || c == ';' // lenient Gson takes both
                    comma = if (separates && last == 'v') i else -1
                    last = if (closes) 'v' else if (separates) ',' else c
                }
                i++
            }
        }
    }
    return LenientScan(out?.toString() ?: input, foreign || number)
}

/** "Duplicate key ..." for the first repeated name in [input], which must have parsed. RFC 8259 allows it, but only the last value survives. */
private fun duplicateKeyNotice(input: String, lenient: Boolean): UiText? {
    val reader = jsonReader(input, lenient)
    val names = ArrayDeque<HashSet<String>>()
    while (true) {
        when (reader.peek()) {
            JsonToken.BEGIN_OBJECT -> { reader.beginObject(); names.addLast(HashSet()) }
            JsonToken.END_OBJECT -> { reader.endObject(); names.removeLast() }
            JsonToken.BEGIN_ARRAY -> reader.beginArray()
            JsonToken.END_ARRAY -> reader.endArray()
            JsonToken.NAME -> {
                val name = reader.nextName()
                if (!names.last().add(name)) {
                    val line = Regex("""at line (\d+)""").find(reader.toString())?.groupValues?.get(1)?.toInt() ?: 0
                    return uiText(R.string.json_notice_duplicate_key, name.take(60), line)
                }
            }
            JsonToken.END_DOCUMENT, null -> return null
            else -> reader.skipValue()
        }
    }
}

/** What parsing [input] changed without failing: repeated keys, and in [lenient] mode numbers that became strings. */
internal fun jsonNotice(input: String, lenient: Boolean = false): UiText? {
    val scan = if (lenient) scanLenientJson(input) else LenientScan(input, false)
    return uiLines(
        listOfNotNull(
            duplicateKeyNotice(scan.text, lenient),
            if (scan.hasForeignNumber) uiText(R.string.json_notice_foreign_numbers) else null
        )
    )
}

/** Where a document is wrong and why; [reason] is a [UiText], or the text of the parser. */
internal class JsonProblem(val line: Int, val column: Int, val reason: Any) {
    val text: UiText get() = uiText(R.string.json_error_position, line, column, reason)
}

/** Turns a Gson parse failure into "Line X, column Y: reason." without the troubleshooting URL. See [jsonProblem] for [input]. */
internal fun describeJsonError(e: Throwable, input: String? = null): UiText {
    jsonProblem(e, input)?.let { return it.text }
    val c = rootCause(e)
    if (c is UiException) return c.text
    return c.message?.let { UiText.Plain("${withoutUrl(it).trimEnd('.')}.") } ?: uiText(R.string.json_error_invalid)
}

private fun rootCause(e: Throwable): Throwable {
    var c = e
    while (c !is UiException && c.cause != null && c.cause !== c) c = c.cause!!
    return c
}

private fun withoutUrl(message: String) = message.substringBefore("\nSee ").trim()

/**
 * The position and reason in a Gson parse failure, or null when it names no position.
 * With the parsed [input], a column Gson reports one past the rejected character is moved back onto it.
 */
internal fun jsonProblem(e: Throwable, input: String? = null): JsonProblem? {
    val c = rootCause(e)
    if (c is UiException) return null
    val m = Regex("""^(.*?)\s*at line (\d+) column (\d+)""", RegexOption.DOT_MATCHES_ALL).find(withoutUrl(c.message.orEmpty())) ?: return null
    val raw = m.groupValues[1].trim()
    val reason: Any = when {
        raw.contains("lenient", ignoreCase = true) -> uiText(R.string.json_reason_malformed)
        raw.isEmpty() -> uiText(R.string.json_reason_invalid)
        raw.startsWith(BAD_UNICODE_ESCAPE) -> uiText(R.string.json_reason_bad_unicode_escape, raw.removePrefix(BAD_UNICODE_ESCAPE))
        else -> PARSER_REASONS[raw]?.let { uiText(it) } ?: raw
    }
    val line = m.groupValues[2].toInt()
    val reported = m.groupValues[3].toInt()
    val column = if (gsonColumnIsPastError(raw, input, line, reported)) (reported - 1).coerceAtLeast(1) else reported
    return JsonProblem(line, column, reason)
}

private const val BAD_UNICODE_ESCAPE = "Malformed Unicode escape "

/** The reasons of [parseJson] and Gson's JsonReader, word for word, and their texts for the user. */
private val PARSER_REASONS = mapOf(
    TRAILING_CONTENT to R.string.json_reason_trailing,
    "End of input" to R.string.json_reason_end_of_input,
    "Expected name" to R.string.json_reason_expected_name,
    "Expected ':'" to R.string.json_reason_expected_colon,
    "Expected value" to R.string.json_reason_expected_value,
    "Unexpected value" to R.string.json_reason_unexpected_value,
    "Unterminated array" to R.string.json_reason_unterminated_array,
    "Unterminated object" to R.string.json_reason_unterminated_object,
    "Unterminated string" to R.string.json_reason_unterminated_string,
    "Unterminated comment" to R.string.json_reason_unterminated_comment,
    "Unterminated escape sequence" to R.string.json_reason_unterminated_escape,
    "Invalid escape sequence" to R.string.json_reason_invalid_escape,
    "Invalid escaped character \"'\" in strict mode" to R.string.json_reason_escaped_apostrophe,
    "Cannot escape a newline character in strict mode" to R.string.json_reason_escaped_newline,
    "Unescaped control characters (\\u0000-\\u001F) are not allowed in strict mode" to R.string.json_reason_control_characters
)

private val GSON_READ_AHEAD_REASONS = Regex("""^(Unterminated (object|array)|Expected name|Expected ':'|Unexpected value|Invalid escape)""")

private fun isJsonLiteralChar(c: Char) = c !in "/\\;#={}[]:, \t\u000c\r\n"

/**
 * Gson reads structural characters, names and trailing content before rejecting them, so its column
 * is then one past the character at fault. A rejected unquoted value is reported at its first character.
 */
private fun gsonColumnIsPastError(raw: String, input: String?, line: Int, column: Int): Boolean {
    if (GSON_READ_AHEAD_REASONS.containsMatchIn(raw)) return true
    if (input == null || !(raw.contains("lenient", ignoreCase = true) || raw.startsWith(TRAILING_CONTENT))) return false
    // ponytail: a value right after a rejected '[', ',' or '=' still looks like a value start and stays one column late.
    val text = input.splitToSequence('\n').elementAtOrNull(line - 1).orEmpty()
    val at = text.getOrNull(column - 1)
    val before = text.getOrNull(column - 2)
    val atValueStart = at != null && isJsonLiteralChar(at) && (before == null || !isJsonLiteralChar(before))
    return column > 1 && !atValueStart
}

internal fun describeYamlError(e: Throwable): UiText {
    if (e is UiException) return e.text
    if (e is MarkedYAMLException) {
        val mark = e.problemMark ?: e.contextMark
        val problem = e.problem ?: e.context ?: uiText(R.string.json_reason_invalid_yaml)
        if (mark != null) return uiText(R.string.json_error_position, mark.line + 1, mark.column + 1, problem)
    }
    return e.message?.lineSequence()?.firstOrNull()?.let { UiText.Plain(it) } ?: uiText(R.string.json_error_invalid_yaml)
}

/** Recursively rebuilds objects with their members in alphabetical key order. */
internal fun sortKeys(e: JsonElement): JsonElement = when {
    e.isJsonObject -> JsonObject().also { o -> e.asJsonObject.entrySet().sortedBy { it.key }.forEach { (k, v) -> o.add(k, sortKeys(v)) } }
    e.isJsonArray -> JsonArray().also { a -> e.asJsonArray.forEach { a.add(sortKeys(it)) } }
    else -> e
}

internal fun formatJson(e: JsonElement, indent: JsonIndent = JsonIndent.TWO, sort: Boolean = false): String {
    val style = when (indent) {
        JsonIndent.TWO -> FormattingStyle.PRETTY
        JsonIndent.FOUR -> FormattingStyle.PRETTY.withIndent("    ")
        JsonIndent.TAB -> FormattingStyle.PRETTY.withIndent("\t")
        JsonIndent.MINIFY -> FormattingStyle.COMPACT
    }
    return GsonBuilder().setFormattingStyle(style).disableHtmlEscaping().serializeNulls().create().toJson(if (sort) sortKeys(e) else e)
}

/** Text as a JSON string literal, ready to embed in another document. */
internal fun escapeJsonString(text: String): String = formatJson(JsonPrimitive(text), JsonIndent.MINIFY)

/** Decodes a JSON string literal; the surrounding quotes are optional. Throws [UiException] with the position in [input]. */
internal fun unescapeJsonString(input: String): String {
    val body = input.trim()
    if (body.startsWith("\"")) {
        val text = input.trimEnd()
        return try { parseJson(text).asString } catch (e: Exception) { throw UiException(describeJsonError(e, text)) }
    }
    return try { parseJson("\"$body\"").asString } catch (e: Exception) {
        // Positions count from the added quote; move them back onto the input.
        val problem = jsonProblem(e, "\"$body\"") ?: throw UiException(describeJsonError(e))
        val lead = input.takeWhile { it.isWhitespace() }
        val line = problem.line
        val column = problem.column + if (line == 1) lead.length - lead.lastIndexOf('\n') - 2 else 0
        throw UiException(JsonProblem(line + lead.count { it == '\n' }, column.coerceAtLeast(1), problem.reason).text)
    }
}

private val identifier = Regex("[A-Za-z_$][A-Za-z0-9_$]*")

internal fun childPath(parent: String, key: String): String =
    if (identifier.matches(key)) "$parent.$key" else "$parent['${key.replace("\\", "\\\\").replace("'", "\\'")}']"

internal fun childPath(parent: String, index: Int): String = "$parent[$index]"

// ---- Tree view ----

internal class JsonRow(val path: String, val depth: Int, val label: String, val value: JsonElement, val expanded: Boolean)

/** Visible rows of the tree, depth first, skipping children of collapsed containers; stops after [limit] rows. */
internal fun jsonRows(root: JsonElement, isExpanded: (path: String, depth: Int) -> Boolean, limit: Int): List<JsonRow> {
    val rows = ArrayList<JsonRow>()
    fun walk(e: JsonElement, path: String, depth: Int, label: String) {
        if (rows.size >= limit) return
        val container = e.isJsonObject || e.isJsonArray
        val open = container && isExpanded(path, depth)
        rows += JsonRow(path, depth, label, e, open)
        if (!open) return
        if (e.isJsonObject) e.asJsonObject.entrySet().forEach { (k, v) -> walk(v, childPath(path, k), depth + 1, k) }
        else e.asJsonArray.forEachIndexed { i, v -> walk(v, childPath(path, i), depth + 1, "[$i]") }
    }
    walk(root, "$", 0, "$")
    return rows
}

internal fun summarize(e: JsonElement, max: Int = 200): String = when {
    e.isJsonObject -> "{${e.asJsonObject.size()}}"
    e.isJsonArray -> "[${e.asJsonArray.size()}]"
    else -> formatJson(e, JsonIndent.MINIFY).let { if (it.length > max) it.take(max) + "…" else it }
}

// ---- YAML ----

private const val MAX_YAML_VALUES = 1_000_000
private const val MAX_YAML_CHARS = 10_000_000

/** Counts what a YAML document expands to: a few lines of nested aliases can stand for billions of values. */
private class YamlBudget {
    private var values = 0
    private var chars = 0

    fun spend(length: Int) {
        values++
        chars += length
        if (values > MAX_YAML_VALUES || chars > MAX_YAML_CHARS) throw UiException(R.string.json_error_yaml_too_large)
    }
}

/** Converts SnakeYAML's loaded objects to a Gson tree (keeps BigInteger and decimals exact, no "\/" escaping). */
internal fun yamlToJsonElement(v: Any?): JsonElement = yamlToJsonElement(v, YamlBudget())

private fun yamlToJsonElement(v: Any?, budget: YamlBudget): JsonElement {
    budget.spend(if (v is String) v.length else 0)
    return when (v) {
        null -> JsonNull.INSTANCE
        is Map<*, *> -> JsonObject().also { o ->
            v.forEach { (k, x) ->
                val key = k?.toString() ?: "null"
                budget.spend(key.length)
                o.add(key, yamlToJsonElement(x, budget))
            }
        }
        is Collection<*> -> JsonArray().also { a -> v.forEach { a.add(yamlToJsonElement(it, budget)) } }
        is Array<*> -> yamlToJsonElement(v.asList(), budget)
        is ByteArray -> JsonPrimitive(java.util.Base64.getEncoder().encodeToString(v))
        is Date -> JsonPrimitive(DateTimeFormatter.ISO_INSTANT.format(v.toInstant()))
        is Double -> if (v.isNaN() || v.isInfinite()) JsonPrimitive(v.toString()) else JsonPrimitive(v)
        is Float -> if (v.isNaN() || v.isInfinite()) JsonPrimitive(v.toString()) else JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is String -> JsonPrimitive(v)
        else -> JsonPrimitive(v.toString())
    }
}

// ---- Structural diff ----

internal class JsonChange(val kind: Char, val path: String, val old: JsonElement?, val new: JsonElement?)

/** Key-order-insensitive canonical form; numbers compare by value (1 == 1.0). */
internal fun canonical(e: JsonElement, sortArrays: Boolean): String = when {
    e.isJsonObject -> e.asJsonObject.entrySet().sortedBy { it.key }
        .joinToString(",", "{", "}") { (k, v) -> escapeJsonString(k) + ":" + canonical(v, sortArrays) }
    e.isJsonArray -> e.asJsonArray.map { canonical(it, sortArrays) }.let { if (sortArrays) it.sorted() else it }.joinToString(",", "[", "]")
    e.isJsonPrimitive && e.asJsonPrimitive.isNumber -> runCatching { BigDecimal(e.asString).stripTrailingZeros().toString() }.getOrDefault(e.asString)
    else -> formatJson(e, JsonIndent.MINIFY)
}

internal fun diffJson(a: JsonElement, b: JsonElement, ignoreArrayOrder: Boolean): List<JsonChange> {
    val out = ArrayList<JsonChange>()
    fun walk(a: JsonElement, b: JsonElement, path: String) {
        when {
            a.isJsonObject && b.isJsonObject -> {
                val ao = a.asJsonObject
                val bo = b.asJsonObject
                for ((k, v) in ao.entrySet()) {
                    val p = childPath(path, k)
                    if (bo.has(k)) walk(v, bo[k], p) else out += JsonChange('-', p, v, null)
                }
                for ((k, v) in bo.entrySet()) if (!ao.has(k)) out += JsonChange('+', childPath(path, k), null, v)
            }
            a.isJsonArray && b.isJsonArray && ignoreArrayOrder -> {
                // ponytail: unmatched items are reported as removed + added, not paired into "changed"
                val unmatched = HashMap<String, ArrayDeque<Int>>()
                b.asJsonArray.forEachIndexed { j, v -> unmatched.getOrPut(canonical(v, true)) { ArrayDeque() }.addLast(j) }
                a.asJsonArray.forEachIndexed { i, v ->
                    if (unmatched[canonical(v, true)]?.removeFirstOrNull() == null) out += JsonChange('-', childPath(path, i), v, null)
                }
                unmatched.values.flatten().sorted().forEach { j -> out += JsonChange('+', childPath(path, j), null, b.asJsonArray[j]) }
            }
            a.isJsonArray && b.isJsonArray -> {
                val aa = a.asJsonArray
                val ba = b.asJsonArray
                for (i in 0 until minOf(aa.size(), ba.size())) walk(aa[i], ba[i], childPath(path, i))
                for (i in ba.size() until aa.size()) out += JsonChange('-', childPath(path, i), aa[i], null)
                for (i in aa.size() until ba.size()) out += JsonChange('+', childPath(path, i), null, ba[i])
            }
            canonical(a, ignoreArrayOrder) != canonical(b, ignoreArrayOrder) -> out += JsonChange('~', path, a, b)
        }
    }
    walk(a, b, "$")
    return out
}

internal fun describeChanges(changes: List<JsonChange>): String = changes.joinToString("\n") { c ->
    when (c.kind) {
        '+' -> "+ ${c.path}: ${summarize(c.new!!, 80)}"
        '-' -> "- ${c.path}: ${summarize(c.old!!, 80)}"
        else -> "~ ${c.path}: ${summarize(c.old!!, 80)} -> ${summarize(c.new!!, 80)}"
    }
}

internal fun changeSummary(changes: List<JsonChange>): UiText {
    if (changes.isEmpty()) return uiText(R.string.json_diff_no_differences)
    val counts = changes.groupingBy { it.kind }.eachCount()
    val parts = listOfNotNull(
        counts['+']?.let { uiPlural(R.plurals.json_diff_added, it) },
        counts['-']?.let { uiPlural(R.plurals.json_diff_removed, it) },
        counts['~']?.let { uiPlural(R.plurals.json_diff_modified, it) },
    )
    return when (parts.size) {
        1 -> parts[0]
        2 -> uiText(R.string.json_diff_summary_two, parts[0], parts[1])
        else -> uiText(R.string.json_diff_summary_three, parts[0], parts[1], parts[2])
    }
}
