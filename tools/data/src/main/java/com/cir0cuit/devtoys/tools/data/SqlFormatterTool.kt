package com.cir0cuit.devtoys.tools.data
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Spaces per level of the layouts; null is Minify. */
private val SQL_LAYOUTS = listOf(2, 4, null)
private val SQL_TYPES = arrayOf("application/sql", "text/*", "application/octet-stream")
private val SQL_CASES = listOf(
    R.string.sql_formatter_case_upper to SqlKeywordCase.UPPER,
    R.string.sql_formatter_case_lower to SqlKeywordCase.LOWER,
    R.string.sql_formatter_case_keep to SqlKeywordCase.KEEP
)

class SqlFormatterTool : Tool {
    override val descriptor = ToolDescriptor("sql-formatter", R.string.sql_formatter_title, R.string.sql_formatter_description, Icons.Default.Storage, ToolCategory.FORMATTERS, R.string.sql_formatter_keywords, accepts = setOf(ShareKind.TEXT), fileTypes = setOf("sql"))
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("select id, name from users where active = 1 and age > 18 order by name")
        OnSharedText { input = it }
        var layout by rememberSaveable { mutableStateOf(0) }
        var case by rememberSaveable { mutableStateOf(0) }
        var result by remember { mutableStateOf(Converted("")) }
        val debounce = rememberDebounce()
        LaunchedEffect(input, layout, case) {
            if (input.isNotBlank()) debounce.await(200)
            val keywordCase = SQL_CASES[case].second
            result = withContext(Dispatchers.Default) {
                converting({ uiText(R.string.sql_formatter_error, it.uiText() ?: it.javaClass.simpleName) }) {
                    Converted(
                        if (layout == 2) minifySql(input, keywordCase) else formatSql(input, if (layout == 0) 2 else 4, keywordCase),
                        notice = if (hasUnterminatedSql(input)) uiText(R.string.sql_formatter_not_closed) else null
                    )
                }
            }
        }
        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            FileInput(input, { input = it }, stringResource(R.string.sql_formatter_input), mimeTypes = SQL_TYPES, isError = result.error != null || result.notice != null)
            SegmentedRow(SQL_LAYOUTS.indices.toList(), layout, { layout = it }) {
                SQL_LAYOUTS[it]?.let { n -> pluralStringResource(R.plurals.data_indent_spaces, n, n) } ?: stringResource(R.string.data_minify)
            }
            Spacer(modifier = Modifier.height(8.dp))
            SegmentedRow(SQL_CASES.indices.toList(), case, { case = it }) { stringResource(SQL_CASES[it].first) }
            Spacer(modifier = Modifier.height(16.dp))
            result.notice?.let {
                ErrorText(it)
                Spacer(modifier = Modifier.height(8.dp))
            }
            ResultPanel(result.text, result.error, label = stringResource(if (layout == 2) R.string.sql_formatter_output_minified else R.string.sql_formatter_output_formatted))
            if (result.text.isNotEmpty()) OutputActions(result.text, "formatted.sql", "application/sql")
        }
    }
}

internal enum class SqlKeywordCase { UPPER, LOWER, KEEP }

/** NAME is a word that is never a keyword: a column after a dot, or a parameter such as :limit, @set or #{limit}. */
private enum class SqlKind { WORD, NAME, LITERAL, LINE_COMMENT, BLOCK_COMMENT, OTHER }

private class SqlToken(val text: String, val kind: SqlKind, val spaceBefore: Boolean)

// Strings, quoted identifiers and comments are single tokens, so nothing inside them is ever rewritten.
// An unclosed string, quoted identifier or block comment runs to the end of the input. Possessive loops keep long literals
// from using up the regex stack.
// Group 1 is a MySQL comment. "#name" can also be a SQL Server temporary table, so the rest of its line is kept as it is, with
// the line break when more SQL follows: that is correct for both. CREATE TABLE #name (, #{parameter} and the PostgreSQL
// operators #>, #- and #= are never comments.
private val SQL_TOKEN = Regex(
    "'(?:[^']++|'')*+'?|\"(?:[^\"]++|\"\")*+\"?|`[^`]*`?|\\[[^\\]]*]|--[^\\n]*|((?<![^\\s,;(])#(?:(?=\\s|\\z)|" +
        "(?![>{]|[-=]\\s)(?!(?<=\\b(?i:table)\\s{1,9}#)[\\p{L}\\p{N}_$#]+\\s*\\()(?=[^\\n]*\\n\\s*\\S))[^\\n]*)|/\\*[\\s\\S]*?(?:\\*/|\\z)" +
        "|[\\p{L}_][\\p{L}\\p{N}_$]*|\\d+(?:\\.\\d*)?(?:[eE][+-]?\\d+)?|\\.\\d+" +
        "|::|<=|>=|<>|!=|\\|\\||->>|->|\\S"
)

private val PARAMETER_MARKS = setOf(":", "@", "$", "#", "{")

private fun tokenizeSql(input: String): List<SqlToken> {
    val tokens = mutableListOf<SqlToken>()
    var end = 0
    for (m in SQL_TOKEN.findAll(input)) {
        val t = m.value
        val kind = when {
            t.startsWith("--") || m.groups[1] != null -> SqlKind.LINE_COMMENT
            t.startsWith("/*") -> SqlKind.BLOCK_COMMENT
            t[0] == '\'' || t[0] == '"' || t[0] == '`' || (t[0] == '[' && t.length > 1) -> SqlKind.LITERAL
            t[0].isLetter() || t[0] == '_' -> {
                val before = tokens.lastOrNull()?.text
                val joined = m.range.first == end
                if (before == "." || (joined && before in PARAMETER_MARKS)) SqlKind.NAME else SqlKind.WORD
            }
            else -> SqlKind.OTHER
        }
        tokens += SqlToken(t, kind, m.range.first > end)
        end = m.range.last + 1
    }
    return tokens
}

private val CLOSED_SQL_QUOTE = Regex("'(?:[^']++|'')*+'|\"(?:[^\"]++|\"\")*+\"|`[^`]*`|\\[[^\\]]*]")

/** True when a string, quoted identifier or block comment in [input] is never closed. */
internal fun hasUnterminatedSql(input: String): Boolean = tokenizeSql(input).any {
    when (it.kind) {
        SqlKind.LITERAL -> !CLOSED_SQL_QUOTE.matches(it.text)
        SqlKind.BLOCK_COMMENT -> it.text.length < 4 || !it.text.endsWith("*/")
        else -> false
    }
}

private val SQL_KEYWORDS = setOf(
    "SELECT", "DISTINCT", "FROM", "WHERE", "AND", "OR", "NOT", "IN", "IS", "NULL", "LIKE", "ILIKE", "BETWEEN", "AS", "ON",
    "USING", "JOIN", "LEFT", "RIGHT", "INNER", "OUTER", "FULL", "CROSS", "NATURAL", "GROUP", "ORDER", "BY", "HAVING",
    "LIMIT", "OFFSET", "FETCH", "NEXT", "ROWS", "ROW", "ONLY", "TOP", "UNION", "ALL", "EXCEPT", "INTERSECT", "INSERT",
    "INTO", "VALUES", "UPDATE", "SET", "DELETE", "WITH", "RECURSIVE", "CASE", "WHEN", "THEN", "ELSE", "END", "RETURNING",
    "ASC", "DESC", "EXISTS", "ANY", "SOME", "CREATE", "TABLE", "DROP", "ALTER", "ADD", "COLUMN", "PRIMARY", "KEY",
    "FOREIGN", "REFERENCES", "DEFAULT", "INDEX", "VIEW", "UNIQUE", "CHECK", "CONSTRAINT", "IF", "TRUE", "FALSE",
    "COUNT", "SUM", "AVG", "MIN", "MAX", "CAST", "COALESCE", "OVER", "PARTITION", "WINDOW", "CONFLICT", "DO", "NOTHING",
    "INTERVAL", "LATERAL", "FOR", "BEGIN", "COMMIT", "ROLLBACK", "TRUNCATE", "REPLACE", "NULLS", "FIRST", "LAST",
)

private enum class PhraseKind { CLAUSE, SET_OPERATOR, JOIN }

// Longest first, so "LEFT OUTER JOIN" wins over "LEFT JOIN".
private val SQL_PHRASES: List<Pair<List<String>, PhraseKind>> = (
    listOf(
        "SELECT DISTINCT", "SELECT", "FROM", "WHERE", "GROUP BY", "HAVING", "ORDER BY", "LIMIT", "OFFSET", "INSERT INTO",
        "VALUES", "UPDATE", "SET", "DELETE FROM", "WITH RECURSIVE", "WITH", "RETURNING",
    ).map { it to PhraseKind.CLAUSE } +
        listOf("UNION ALL", "UNION", "EXCEPT", "INTERSECT").map { it to PhraseKind.SET_OPERATOR } +
        listOf(
            "LEFT OUTER JOIN", "RIGHT OUTER JOIN", "FULL OUTER JOIN", "LEFT JOIN", "RIGHT JOIN", "FULL JOIN",
            "INNER JOIN", "CROSS JOIN", "NATURAL JOIN", "JOIN",
        ).map { it to PhraseKind.JOIN }
    ).map { (p, k) -> p.split(' ') to k }.sortedByDescending { it.first.size }

// Phrases that contain a clause keyword but stay on their line. Longest first.
private val SQL_INLINE_PHRASES: List<List<String>> = listOf(
    "FOR UPDATE", "FOR NO KEY UPDATE", "DO UPDATE SET", "DO UPDATE", "ON UPDATE", "ON UPDATE SET", "ON DELETE SET",
    "ON DUPLICATE KEY UPDATE", "IS DISTINCT FROM", "IS NOT DISTINCT FROM", "WITH TIME ZONE", "WITH LOCAL TIME ZONE", "WITHOUT TIME ZONE",
).map { it.split(' ') }.sortedByDescending { it.size }

private fun SqlToken?.isWord(word: String) = this != null && kind == SqlKind.WORD && text.equals(word, ignoreCase = true)

private fun wordsAt(tokens: List<SqlToken>, at: Int, words: List<String>) = words.indices.all { tokens.getOrNull(at + it).isWord(words[it]) }

private fun matchPhrase(tokens: List<SqlToken>, at: Int): Pair<Int, PhraseKind>? =
    SQL_PHRASES.firstOrNull { (words, _) -> wordsAt(tokens, at, words) }?.let { (words, kind) -> words.size to kind }

/** Number of words at [at] that belong together on the current line, or 0. */
private fun matchInlinePhrase(tokens: List<SqlToken>, at: Int): Int = when {
    // ALTER COLUMN name SET ...
    tokens[at].isWord("SET") && tokens.getOrNull(at - 2).isWord("COLUMN") && tokens.getOrNull(at - 3).isWord("ALTER") -> 1
    else -> SQL_INLINE_PHRASES.firstOrNull { wordsAt(tokens, at, it) }?.size ?: 0
}

/** Index of the parenthesis that opens the column list when a CREATE TABLE statement starts at [start], or -1. */
private fun columnListStart(tokens: List<SqlToken>, start: Int): Int {
    val statement = (start until tokens.size).asSequence()
        .filter { tokens[it].kind != SqlKind.LINE_COMMENT && tokens[it].kind != SqlKind.BLOCK_COMMENT }.iterator()
    fun next() = if (statement.hasNext()) statement.next() else -1
    if (!tokens.getOrNull(next()).isWord("CREATE")) return -1
    var i = next()
    while (listOf("GLOBAL", "LOCAL", "TEMP", "TEMPORARY", "UNLOGGED").any { tokens.getOrNull(i).isWord(it) }) i = next()
    if (!tokens.getOrNull(i).isWord("TABLE")) return -1
    i = next()
    if (tokens.getOrNull(i).isWord("IF")) repeat(3) { i = next() } // IF NOT EXISTS
    var named = false
    while (i >= 0) {
        val t = tokens[i]
        when {
            t.text == "(" -> return if (named) i else -1
            t.text == "." -> named = false
            t.text == "#" -> {}
            t.kind == SqlKind.OTHER || named -> return -1 // CREATE TABLE t AS ..., CREATE TABLE t LIKE ...
            else -> named = true
        }
        i = next()
    }
    return -1
}

private fun setCase(word: String, case: SqlKeywordCase): String = when (case) {
    SqlKeywordCase.KEEP -> word
    SqlKeywordCase.UPPER -> word.uppercase()
    SqlKeywordCase.LOWER -> word.lowercase()
}

private fun applyCase(word: String, case: SqlKeywordCase): String = if (word.uppercase() in SQL_KEYWORDS) setCase(word, case) else word

private fun sqlNeedsSpace(prev: String?, text: String, spaceBefore: Boolean): Boolean = when {
    prev == null || prev == "(" || prev == "." -> false
    text == ")" || text == "," || text == ";" || text == "." -> false
    prev == "," -> true
    else -> spaceBefore
}

/**
 * A paren or CASE scope. Commas, AND/OR and clause keywords only break lines in a [BLOCK] (statement or subquery);
 * in the column list of a CREATE TABLE ([COLUMNS]) only commas do.
 */
private class SqlFrame(val type: Int, val level: Int, val closeLevel: Int = 0) {
    companion object { const val BLOCK = 0; const val INLINE = 1; const val CASE = 2; const val COLUMNS = 3 }
}

/**
 * Puts each clause on its own line with its content indented below it, one select column or
 * condition per line, subqueries, CASE and the columns of a CREATE TABLE indented, and statements separated by a blank line.
 */
internal fun formatSql(input: String, indentWidth: Int = 2, keywordCase: SqlKeywordCase = SqlKeywordCase.KEEP): String {
    val tokens = tokenizeSql(input)
    val unit = " ".repeat(indentWidth)
    val out = StringBuilder()
    val frames = ArrayDeque<SqlFrame>().apply { add(SqlFrame(SqlFrame.BLOCK, 0)) }
    var lineLevel = 0
    var pendingBreak: Int? = null
    var blankLine = false
    var prev: String? = null
    var inBetween = false
    var columnList = columnListStart(tokens, 0)

    fun emit(text: String, spaceBefore: Boolean) {
        val level = pendingBreak
        when {
            out.isEmpty() -> lineLevel = 0
            level != null -> {
                out.append(if (blankLine) "\n\n" else "\n").append(unit.repeat(level))
                lineLevel = level
            }
            sqlNeedsSpace(prev, text, spaceBefore) -> out.append(' ')
        }
        out.append(text)
        pendingBreak = null
        blankLine = false
        prev = text
    }

    var i = 0
    while (i < tokens.size) {
        val t = tokens[i]
        val top = frames.last()
        val block = top.type == SqlFrame.BLOCK
        when (t.kind) {
            SqlKind.LINE_COMMENT -> {
                emit(t.text.trimEnd(), true)
                pendingBreak = lineLevel
            }
            SqlKind.BLOCK_COMMENT, SqlKind.LITERAL, SqlKind.NAME -> emit(t.text, t.spaceBefore)
            SqlKind.OTHER -> when (t.text) {
                "(" -> {
                    var n = i + 1
                    while (n < tokens.size && (tokens[n].kind == SqlKind.LINE_COMMENT || tokens[n].kind == SqlKind.BLOCK_COMMENT)) n++
                    val next = tokens.getOrNull(n)
                    val subquery = next?.kind == SqlKind.WORD && (next.text.equals("SELECT", true) || next.text.equals("WITH", true))
                    emit("(", t.spaceBefore)
                    if (subquery) {
                        frames.add(SqlFrame(SqlFrame.BLOCK, lineLevel + 1, lineLevel))
                        pendingBreak = lineLevel + 1
                    } else if (i == columnList) {
                        frames.add(SqlFrame(SqlFrame.COLUMNS, lineLevel + 1, lineLevel))
                        pendingBreak = lineLevel + 1
                    } else {
                        frames.add(SqlFrame(SqlFrame.INLINE, lineLevel))
                    }
                }
                ")" -> {
                    while (frames.size > 1 && frames.last().type == SqlFrame.CASE) frames.removeLast()
                    if (frames.size > 1) {
                        val closed = frames.removeLast()
                        if (closed.type == SqlFrame.BLOCK || closed.type == SqlFrame.COLUMNS) pendingBreak = closed.closeLevel
                    }
                    emit(")", t.spaceBefore)
                }
                "," -> {
                    emit(",", false)
                    if (block) pendingBreak = top.level + 1
                    else if (top.type == SqlFrame.COLUMNS) pendingBreak = top.level
                }
                ";" -> {
                    emit(";", false)
                    frames.clear()
                    frames.add(SqlFrame(SqlFrame.BLOCK, 0))
                    pendingBreak = 0
                    blankLine = true
                    inBetween = false
                    columnList = columnListStart(tokens, i + 1)
                }
                else -> emit(t.text, t.spaceBefore)
            }
            SqlKind.WORD -> {
                val inline = if (block) matchInlinePhrase(tokens, i) else 0
                if (inline > 0) {
                    emit(tokens.subList(i, i + inline).joinToString(" ") { setCase(it.text, keywordCase) }, t.spaceBefore)
                    i += inline
                    continue
                }
                val phrase = if (block) matchPhrase(tokens, i) else null
                if (phrase != null) {
                    val (count, kind) = phrase
                    val text = tokens.subList(i, i + count).joinToString(" ") { applyCase(it.text, keywordCase) }
                    when (kind) {
                        PhraseKind.CLAUSE -> {
                            pendingBreak = top.level
                            emit(text, t.spaceBefore)
                            pendingBreak = top.level + 1
                        }
                        PhraseKind.SET_OPERATOR -> {
                            pendingBreak = top.level
                            emit(text, t.spaceBefore)
                            pendingBreak = top.level
                        }
                        PhraseKind.JOIN -> {
                            pendingBreak = top.level + 1
                            emit(text, t.spaceBefore)
                        }
                    }
                    i += count
                    continue
                }
                val upper = t.text.uppercase()
                val text = applyCase(t.text, keywordCase)
                when {
                    upper == "AND" && inBetween -> {
                        inBetween = false
                        emit(text, t.spaceBefore)
                    }
                    (upper == "AND" || upper == "OR") && block -> {
                        pendingBreak = top.level + 1
                        emit(text, t.spaceBefore)
                    }
                    upper == "BETWEEN" -> {
                        inBetween = true
                        emit(text, t.spaceBefore)
                    }
                    upper == "CASE" -> {
                        emit(text, t.spaceBefore)
                        frames.add(SqlFrame(SqlFrame.CASE, lineLevel + 1))
                    }
                    (upper == "WHEN" || upper == "ELSE") && top.type == SqlFrame.CASE -> {
                        pendingBreak = top.level
                        emit(text, t.spaceBefore)
                    }
                    upper == "END" && top.type == SqlFrame.CASE -> {
                        frames.removeLast()
                        pendingBreak = top.level - 1
                        emit(text, t.spaceBefore)
                    }
                    else -> emit(text, t.spaceBefore)
                }
            }
        }
        i++
    }
    return out.toString()
}

/**
 * Collapses [input] onto one line and drops comments; literals and quoted identifiers are kept verbatim. Optimizer hints
 * and MySQL's executable comments stay, because they change what runs. A "#" comment stays with its line break: the
 * same text is an operator in PostgreSQL or a temporary table in SQL Server.
 */
internal fun minifySql(input: String, keywordCase: SqlKeywordCase = SqlKeywordCase.KEEP): String = buildString {
    var prev: String? = null
    var droppedComment = false
    for (t in tokenizeSql(input)) {
        val executed = t.text.startsWith("/*+") || t.text.startsWith("/*!")
        val hash = t.kind == SqlKind.LINE_COMMENT && t.text.startsWith("#")
        if ((t.kind == SqlKind.LINE_COMMENT && !hash) || (t.kind == SqlKind.BLOCK_COMMENT && !executed)) {
            droppedComment = true
            continue
        }
        val text = if (t.kind == SqlKind.WORD) applyCase(t.text, keywordCase) else t.text
        if (sqlNeedsSpace(prev, text, t.spaceBefore || droppedComment)) append(' ')
        append(if (hash) text.trimEnd() + "\n" else text)
        prev = if (hash) null else text
        droppedComment = false
    }
}
