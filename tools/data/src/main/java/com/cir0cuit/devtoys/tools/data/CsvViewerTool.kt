package com.cir0cuit.devtoys.tools.data

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.cir0cuit.devtoys.core.ui.R as UiR

/** Delimiters the viewer can read; index 0 of the picker is "Auto". */
internal val CSV_DELIMITERS = listOf(',', ';', '\t', '|')
private val DELIMITER_LABELS = listOf(
    R.string.csv_viewer_delimiter_auto, R.string.csv_viewer_delimiter_comma, R.string.csv_viewer_delimiter_semicolon,
    R.string.csv_viewer_delimiter_tab, R.string.csv_viewer_delimiter_pipe
)

/** The "Auto" option once it has picked the delimiter with the same index in [CSV_DELIMITERS]. */
private val AUTO_DELIMITER_LABELS = listOf(
    R.string.csv_viewer_delimiter_auto_comma, R.string.csv_viewer_delimiter_auto_semicolon,
    R.string.csv_viewer_delimiter_auto_tab, R.string.csv_viewer_delimiter_auto_pipe
)

private class CsvExport(val label: String, val mimeType: String, val fileName: String)
private val CSV_EXPORTS = listOf(
    CsvExport("CSV", "text/csv", "table.csv"),
    CsvExport("Markdown", "text/markdown", "table.md"),
    CsvExport("HTML", "text/html", "table.html"),
    CsvExport("JSON", "application/json", "table.json"),
    CsvExport("SQL INSERT", "application/sql", "table.sql"),
)

/** Rows and columns shown in the on-screen table; exports always use all of them. */
private const val DISPLAY_ROWS = 1000
private const val DISPLAY_COLUMNS = 100

class CsvViewerTool : Tool {
    override val descriptor = ToolDescriptor("csv-viewer", R.string.csv_viewer_title, R.string.csv_viewer_description, Icons.Default.GridOn, ToolCategory.CONVERTERS, R.string.csv_viewer_keywords, accepts = setOf(ShareKind.TEXT), fileTypes = setOf("csv", "tsv"))
    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("id,name,age\n1,Alice,30\n2,Bob,25")
        var fileName by rememberSaveable { mutableStateOf<String?>(null) }
        OnSharedText { input = it; fileName = null }
        var delimiterChoice by rememberSaveable { mutableStateOf(0) }
        var hasHeader by rememberSaveable { mutableStateOf(true) }
        var exportIndex by rememberSaveable { mutableStateOf(1) }
        var inferTypes by rememberSaveable { mutableStateOf(true) }
        var tableName by rememberText("my_table")
        var emptyAsNull by rememberSaveable { mutableStateOf(false) }
        var table by remember { mutableStateOf<CsvTable?>(null) }
        // Row and column of the cell opened in full.
        var openCell by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
        val debounce = rememberDebounce()
        LaunchedEffect(input, delimiterChoice, hasHeader) {
            debounce.await(200)
            table = withContext(Dispatchers.Default) { readCsvTable(input, CSV_DELIMITERS.getOrNull(delimiterChoice - 1), hasHeader) }
        }

        val context = LocalContext.current
        val strings = rememberStrings()
        val scope = rememberCoroutineScope()
        val clipboard = LocalClipboardManager.current
        // Rebuilt from the current input when needed, so it also works after the activity was recreated.
        fun exportText(format: Int): String {
            val parsed = readCsvTable(input, CSV_DELIMITERS.getOrNull(delimiterChoice - 1), hasHeader)
            val rows = parsed.rows
            if (rows.isEmpty()) return ""
            return when (format) {
                0 -> toCsv(rows)
                1 -> toMarkdown(parsed.shownRows(strings))
                2 -> toHtmlDocument(toHtmlTable(parsed.shownRows(strings)))
                3 -> csvToJson(rows, inferTypes)
                else -> toSqlInsert(rows, tableName, emptyAsNull)
            }
        }
        val savers = CSV_EXPORTS.map { rememberFileSaver(it.mimeType) }
        fun export(deliver: (String) -> Unit) {
            val format = exportIndex
            scope.launch {
                // Also an OutOfMemoryError: an export can be several times larger than its input.
                val text = withContext(Dispatchers.Default) { runCatching { exportText(format) }.getOrNull() }
                if (text != null) deliver(text) else Toast.makeText(context, context.getString(R.string.csv_viewer_export_failed, CSV_EXPORTS[format].label), Toast.LENGTH_LONG).show()
            }
        }
        val openFile = rememberTextFileOpener(arrayOf("text/*", "application/vnd.ms-excel", "application/json", "application/octet-stream")) { name, text ->
            fileName = name
            input = text
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(
                input, { input = it; if (it.isEmpty()) fileName = null }, fileName ?: stringResource(R.string.csv_viewer_input),
                minLines = 4, maxLines = 6, isError = table?.error != null, pasteButton = false
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconTextButton(Icons.Default.FileOpen, stringResource(UiR.string.common_open_file), openFile)
                IconTextButton(Icons.Default.ContentPaste, stringResource(UiR.string.common_paste)) { clipboard.getText()?.text?.let { input = it; fileName = null } }
            }

            val current = table
            val fromJson = current?.fromJson == true
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SelectField(
                    label = stringResource(R.string.csv_viewer_delimiter),
                    selected = delimiterChoice,
                    options = DELIMITER_LABELS.indices.toList(),
                    optionLabel = { i ->
                        val auto = current?.autoDelimiter
                        val known = auto?.let { AUTO_DELIMITER_LABELS.getOrNull(CSV_DELIMITERS.indexOf(it)) }
                        if (i != 0 || auto == null) stringResource(DELIMITER_LABELS[i])
                        else if (known != null) stringResource(known)
                        else stringResource(R.string.csv_viewer_delimiter_auto_other, auto.toString())
                    },
                    onSelect = { delimiterChoice = it },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                SwitchRow(stringResource(R.string.csv_viewer_header), hasHeader || fromJson, { hasHeader = it }, enabled = !fromJson)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SelectField(
                    label = stringResource(R.string.csv_viewer_export_as),
                    selected = exportIndex,
                    options = CSV_EXPORTS.indices.toList(),
                    optionLabel = { CSV_EXPORTS[it].label },
                    onSelect = { exportIndex = it },
                    modifier = Modifier.weight(1f)
                )
                val export = CSV_EXPORTS[exportIndex]
                val saver = savers[exportIndex]
                val enabled = !current?.rows.isNullOrEmpty()
                IconButton(enabled = enabled, onClick = { export { clipboard.setText(AnnotatedString(it)) } }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(UiR.string.common_copy_named, export.label))
                }
                IconButton(enabled = enabled, onClick = { export { saver(export.fileName, it.toByteArray()) } }) {
                    Icon(Icons.Default.Save, contentDescription = stringResource(R.string.csv_viewer_save_file, export.label))
                }
            }
            when (exportIndex) {
                3 -> SwitchRow(stringResource(R.string.csv_viewer_infer_types), inferTypes, { inferTypes = it }, Modifier.fillMaxWidth())
                4 -> {
                    Spacer(Modifier.height(8.dp))
                    MonoTextField(tableName, { tableName = it }, stringResource(R.string.csv_viewer_table_name), maxLines = 1, pasteButton = false)
                    SwitchRow(stringResource(R.string.csv_viewer_empty_as_null), emptyAsNull, { emptyAsNull = it }, Modifier.fillMaxWidth())
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (current == null) return@ToolScaffold
            if (current.error != null) {
                ErrorText(current.error)
                return@ToolScaffold
            }
            if (current.rows.isEmpty()) {
                Text(stringResource(R.string.csv_viewer_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@ToolScaffold
            }
            if (current.notice != null) {
                NoticeText(current.notice)
                Spacer(Modifier.height(8.dp))
            }
            val rows = remember(current, strings) { current.shownRows(strings) }
            val columns = remember(rows) { rows.maxOf { it.size } }
            val dataRows = rows.size - 1
            Text(
                csvSize(dataRows, columns, fromJson, strings) + " " + stringResource(R.string.csv_viewer_tap_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            CsvGrid(rows, columns) { row, column -> openCell = row to column }
            openCell?.let { (row, column) ->
                val value = rows.getOrNull(row)?.getOrNull(column) ?: ""
                CellDialog(rows.first().getOrNull(column).orEmpty().ifEmpty { stringResource(R.string.csv_viewer_column, column + 1) }, value, { clipboard.setText(AnnotatedString(value)) }) { openCell = null }
            }
        }
    }
}

/** The size of the table, how much of it is on the screen and whether it came [fromJson]. */
internal fun csvSize(dataRows: Int, columns: Int, fromJson: Boolean, strings: Strings): String {
    val rowCount = strings.plural(R.plurals.csv_viewer_data_rows, dataRows)
    val columnCount = strings.plural(R.plurals.csv_viewer_columns, columns)
    fun text(@StringRes csv: Int, @StringRes json: Int, vararg shown: Any) = strings.get(if (fromJson) json else csv, rowCount, columnCount, *shown)
    val moreRows = dataRows > DISPLAY_ROWS
    val moreColumns = columns > DISPLAY_COLUMNS
    return when {
        moreRows && moreColumns -> text(R.string.csv_viewer_size_first_both, R.string.csv_viewer_size_first_both_json, DISPLAY_ROWS, DISPLAY_COLUMNS)
        moreRows -> text(R.string.csv_viewer_size_first_rows, R.string.csv_viewer_size_first_rows_json, DISPLAY_ROWS)
        moreColumns -> text(R.string.csv_viewer_size_first_columns, R.string.csv_viewer_size_first_columns_json, DISPLAY_COLUMNS)
        else -> text(R.string.csv_viewer_size, R.string.csv_viewer_size_json)
    }
}

/** A label and its switch as one control. */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier.toggleable(checked, enabled, Role.Switch, onChange),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(vertical = 8.dp))
    }
}

/** The first rows and columns of the table under one shared horizontal scroll. */
@Composable
private fun CsvGrid(rows: List<List<String>>, columns: Int, onOpen: (row: Int, column: Int) -> Unit) {
    val shown = remember(rows) { rows.take(DISPLAY_ROWS + 1) }
    val openLabel = stringResource(R.string.csv_viewer_open_cell)
    // Fixed widths from the longest cell, so the columns of all rows line up. Measured, because they have to grow with the font size.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val headerStyle = remember { CodeTextStyle.copy(fontWeight = FontWeight.SemiBold) }
    val widths = remember(shown, density) {
        (0 until minOf(columns, DISPLAY_COLUMNS)).map { c ->
            val chars = shown.maxOf { it.getOrNull(c)?.length ?: 0 }.coerceIn(3, 24)
            // The spare character absorbs rounding, which otherwise cuts the longest cell at large font sizes.
            with(density) { measurer.measure("0".repeat(chars + 1), headerStyle).size.width.toDp() } + 24.dp
        }
    }
    val hScroll = rememberScrollState()
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp.coerceAtLeast(240.dp)
    Surface(color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        // The page scrolls too, so the list needs a limit of its own to stay lazy.
        LazyColumn(Modifier.heightIn(max = maxHeight), contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(shown) { index, row ->
                Row(Modifier.horizontalScroll(hScroll).padding(horizontal = 4.dp)) {
                    widths.forEachIndexed { c, width ->
                        Text(
                            previewOf(row.getOrNull(c) ?: "", 100),
                            style = if (index == 0) headerStyle else CodeTextStyle,
                            color = if (index == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .width(width)
                                .clickable(onClickLabel = openLabel) { onOpen(index, c) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                if (index == 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun CellDialog(column: String, value: String, onCopy: () -> Unit, onDismiss: () -> Unit) {
    val shown = remember(value) { previewOf(value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(column, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SelectionContainer { Text(shown.ifEmpty { stringResource(R.string.csv_viewer_cell_empty) }, style = CodeTextStyle) }
                if (shown.length < value.length) LongTextNote(shown.length, value.length)
            }
        },
        confirmButton = { TextButton(onClick = onCopy, enabled = value.isNotEmpty()) { Text(stringResource(UiR.string.common_copy)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_close)) } }
    )
}

/** Parsed input: [rows] with the header first, the [delimiter] used and the one Auto picks, a [notice] about the data, or an [error] to show. [generatedHeader] when the header is not from the input. */
internal class CsvTable(
    val rows: List<List<String>>, val delimiter: Char?, val fromJson: Boolean, val error: UiText? = null,
    val notice: UiText? = null, val autoDelimiter: Char? = null, val generatedHeader: Boolean = false
)

/** The rows for people to read: generated column names follow the app's language. CSV, JSON and SQL keep the names of [readCsvTable]. */
internal fun CsvTable.shownRows(strings: Strings): List<List<String>> =
    if (!generatedHeader) rows
    else listOf(List(rows.first().size) { strings.get(R.string.csv_viewer_column, it + 1) }) + rows.drop(1)

// A first header such as [ID] or {3F-1} followed by a delimiter; [1, or {"a": is JSON with a mistake.
private val BRACKETED_HEADER = Regex("""^\s*(\[\p{L}[^\]"\r\n]*]|\{[^}":\r\n]*\})[ ]*[,;\t|]""")

/**
 * Reads [input] as JSON when it starts with '[' or '{', otherwise as delimited text using [delimiter]
 * (auto-detected when null). Without a header row, "Column 1".."Column N" is added as the header.
 */
internal fun readCsvTable(input: String, delimiter: Char?, hasHeader: Boolean): CsvTable {
    val text = input.removePrefix("\uFEFF")
    if (looksLikeJson(text)) {
        try {
            return CsvTable(jsonToCsvRows(text), null, true, notice = jsonNotice(text, lenient = true))
        } catch (e: StackOverflowError) {
            return CsvTable(emptyList(), null, true, TOO_DEEP)
        } catch (e: TooManyCellsException) {
            return CsvTable(emptyList(), null, true, e.text)
        } catch (e: Exception) {
            if (delimiter == null && !BRACKETED_HEADER.containsMatchIn(text)) {
                return CsvTable(emptyList(), null, true, uiText(R.string.csv_viewer_error_json, describeJsonError(e, text)))
            }
        }
    }
    val auto = detectCsvDelimiter(text)
    val d = delimiter ?: auto
    val hint = SEP_LINE.find(text)
    var notice: UiText? = null
    val rows = parseCsv(text.substring(hint?.range?.let { it.last + 1 } ?: 0), d) { line ->
        notice = uiText(R.string.csv_viewer_notice_unclosed_quote, line + if (hint != null) 1 else 0)
    }
    if (hasHeader || rows.isEmpty()) return CsvTable(rows, d, false, notice = notice, autoDelimiter = auto)
    val columns = rows.maxOf { it.size }
    return CsvTable(listOf((1..columns).map { "Column $it" }) + rows, d, false, notice = notice, autoDelimiter = auto, generatedHeader = true)
}

// Excel's first line that names the delimiter; it is not data.
private val SEP_LINE = Regex("""^sep=([^\r\n])(\r\n|\r|\n|$)""")

/** The delimiter named by a "sep=" line, or the one that occurs most often outside quotes in the first record; comma on a tie or none. */
internal fun detectCsvDelimiter(text: String): Char {
    SEP_LINE.find(text)?.let { return it.groupValues[1][0] }
    val counts = IntArray(CSV_DELIMITERS.size)
    var inQuotes = false
    for (c in text) {
        if (c == '"') inQuotes = !inQuotes
        else if (!inQuotes) {
            if (c == '\n' || c == '\r') break
            val k = CSV_DELIMITERS.indexOf(c)
            if (k >= 0) counts[k]++
        }
    }
    val best = counts.indices.maxBy { counts[it] }
    return if (counts[best] == 0) ',' else CSV_DELIMITERS[best]
}

/** Rows of [text]; lines may end in LF, CRLF or a single CR. [onUnclosedQuote] gets the line of a quote that never ends. */
internal fun parseCsv(text: String, delimiter: Char = ',', onUnclosedQuote: (line: Int) -> Unit = {}): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var fieldStarted = false
    var quoteAt = 0
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (inQuotes) {
            if (c == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') {
                    field.append('"')
                    i++
                } else {
                    inQuotes = false
                }
            } else {
                field.append(c)
            }
        } else {
            when (c) {
                '"' -> if (fieldStarted) field.append(c) else { inQuotes = true; fieldStarted = true; quoteAt = i }
                delimiter -> { row.add(field.toString()); field.clear(); fieldStarted = false }
                '\r', '\n' -> if (c == '\n' || text.getOrNull(i + 1) != '\n') {
                    row.add(field.toString()); field.clear(); fieldStarted = false
                    rows.add(row); row = mutableListOf()
                }
                else -> { field.append(c); fieldStarted = true }
            }
        }
        i++
    }
    if (inQuotes) onUnclosedQuote(LINE_BREAK.findAll(text.substring(0, quoteAt)).count() + 1)
    if (field.isNotEmpty() || row.isNotEmpty()) {
        row.add(field.toString())
        rows.add(row)
    }
    return rows.filterNot { it.size == 1 && it[0].isEmpty() }
}

/** RFC 4180 output: fields with the delimiter, a quote or a line break are quoted, quotes doubled. */
internal fun toCsv(rows: List<List<String>>, delimiter: Char = ','): String = rows.joinToString("\n") { row ->
    row.joinToString(delimiter.toString()) { f ->
        if (f.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) "\"" + f.replace("\"", "\"\"") + "\"" else f
    }
}

/** One name per column for exports that need them unique: blank headers become "columnN", repeats get a free suffix. */
internal fun csvColumnNames(header: List<String>, columns: Int): List<String> {
    val names = (0 until columns).map { header.getOrNull(it)?.takeIf { name -> name.isNotEmpty() } ?: "column${it + 1}" }
    val taken = names.toHashSet()
    val lastSuffix = HashMap<String, Int>()
    return names.map { name ->
        val last = lastSuffix[name]
        if (last == null) name.also { lastSuffix[name] = 1 }
        else {
            var n = last + 1
            while (!taken.add("${name}_$n")) n++
            lastSuffix[name] = n
            "${name}_$n"
        }
    }
}

// An exponent only counts after decimals: 7e10 is more likely an id, and a huge exponent does not fit a BigDecimal.
private val CSV_JSON_NUMBER = Regex("-?(0|[1-9]\\d*)(\\.\\d+([eE][+-]?\\d{1,3})?)?")

/** Array of objects keyed by the header row; [inferTypes] turns numbers, true/false and empty or "null" cells into JSON types. */
internal fun csvToJson(rows: List<List<String>>, inferTypes: Boolean): String {
    val columns = rows.maxOf { it.size }
    val names = csvColumnNames(rows.first(), columns)
    val array = JsonArray()
    for (row in rows.drop(1)) {
        val obj = JsonObject()
        for (c in 0 until columns) {
            val v = row.getOrElse(c) { "" }
            obj.add(names[c], if (inferTypes) csvInferJsonValue(v) else JsonPrimitive(v))
        }
        array.add(obj)
    }
    return GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create().toJson(array)
}

private fun csvInferJsonValue(v: String): JsonElement = when {
    v.isEmpty() || v == "null" -> JsonNull.INSTANCE
    v == "true" || v == "false" -> JsonPrimitive(v.toBoolean())
    CSV_JSON_NUMBER.matches(v) -> JsonPrimitive(BigDecimal(v))
    else -> JsonPrimitive(v)
}

private const val MAX_JSON_CELLS = 2_000_000L

private class TooManyCellsException(rows: Int, columns: Int) : Exception() {
    val text = uiText(R.string.csv_viewer_error_too_many_cells, uiPlural(R.plurals.csv_viewer_needed_rows, rows), uiPlural(R.plurals.csv_viewer_needed_columns, columns))
}

/**
 * Rows from a JSON array of objects (or one object): nested keys become dot paths, the header is
 * the union of keys in first-seen order. An array of arrays is taken as rows as-is.
 */
internal fun jsonToCsvRows(json: String): List<List<String>> {
    val root = parseJson(json, lenient = true)
    val items = if (root.isJsonArray) root.asJsonArray.toList() else listOf(root)
    if (items.isEmpty()) return emptyList()
    if (items.all { it.isJsonArray }) return items.map { row -> row.asJsonArray.map(::csvJsonCell) }
    val flat = items.map { LinkedHashMap<String, String>().also { map -> csvFlattenJson(it, "", map) } }
    val header = LinkedHashSet<String>().apply { flat.forEach { addAll(it.keys) } }.toList()
    if (flat.size.toLong() * header.size > MAX_JSON_CELLS) throw TooManyCellsException(flat.size, header.size)
    return listOf(header) + flat.map { m -> header.map { m[it] ?: "" } }
}

private fun csvJsonCell(e: JsonElement): String = when {
    e.isJsonNull -> ""
    e.isJsonPrimitive -> e.asString
    else -> e.toString()
}

private fun csvFlattenJson(e: JsonElement, path: String, out: MutableMap<String, String>) {
    if (e.isJsonObject && e.asJsonObject.size() > 0) {
        for ((k, v) in e.asJsonObject.entrySet()) csvFlattenJson(v, if (path.isEmpty()) k else "$path.$k", out)
    } else {
        out[path.ifEmpty { "value" }] = csvJsonCell(e)
    }
}

private val CSV_SIMPLE_SQL_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")

private fun csvSqlName(name: String) = if (CSV_SIMPLE_SQL_NAME.matches(name)) name else "\"" + name.replace("\"", "\"\"") + "\""

/** One multi-row INSERT; every value is a quoted string literal, empty cells become NULL when [emptyAsNull]. */
internal fun toSqlInsert(rows: List<List<String>>, table: String, emptyAsNull: Boolean): String {
    if (rows.size < 2) return "-- No data rows to insert"
    val columns = rows.maxOf { it.size }
    val tableSql = table.trim().ifEmpty { "my_table" }.split('.').joinToString(".") { csvSqlName(it) }
    val columnSql = csvColumnNames(rows.first(), columns).joinToString(", ") { csvSqlName(it) }
    val values = rows.drop(1).joinToString(",\n") { row ->
        "  (" + (0 until columns).joinToString(", ") { c ->
            val v = row.getOrElse(c) { "" }
            if (emptyAsNull && v.isEmpty()) "NULL" else "'" + v.replace("'", "''") + "'"
        } + ")"
    }
    return "INSERT INTO $tableSql ($columnSql) VALUES\n$values;"
}

private val LINE_BREAK = Regex("\r\n|\r|\n")

internal fun mdEscape(s: String) = s.replace("\\", "\\\\").replace("|", "\\|").replace(LINE_BREAK, "<br>")

internal fun htmlEscape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

/** Pads every row to the widest one; Markdown viewers hide cells beyond the header. */
private fun padded(rows: List<List<String>>): List<List<String>> {
    val columns = rows.maxOfOrNull { it.size } ?: 0
    return rows.map { row -> if (row.size == columns) row else List(columns) { row.getOrElse(it) { "" } } }
}

internal fun toMarkdown(rows: List<List<String>>): String = buildString {
    padded(rows).forEachIndexed { index, cols ->
        append("| " + cols.joinToString(" | ") { mdEscape(it) } + " |\n")
        if (index == 0) {
            append("|" + cols.joinToString("|") { "---" } + "|\n")
        }
    }
}

internal fun toHtmlTable(rows: List<List<String>>): String = buildString {
    append("<table>\n")
    padded(rows).forEachIndexed { index, cols ->
        val tag = if (index == 0) "th" else "td"
        append("  <tr>")
        cols.forEach { append("<$tag>${htmlEscape(it)}</$tag>") }
        append("</tr>\n")
    }
    append("</table>")
}

private fun toHtmlDocument(table: String): String =
    "<!DOCTYPE html>\n<html><head><meta charset=\"utf-8\"><title>table</title></head><body>\n" + table + "\n</body></html>\n"
