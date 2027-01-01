package com.cir0cuit.devtoys.tools.developer

import androidx.annotation.StringRes
import com.cir0cuit.devtoys.core.ui.Strings
import java.util.regex.Pattern

internal const val REGEX_MAX_MATCHES = 1000

internal enum class RegexMode(@StringRes val label: Int) {
    MATCH(R.string.regex_mode_match), REPLACE(R.string.regex_mode_replace), SPLIT(R.string.regex_mode_split)
}

/** Flags shown as chips, in display order. LITERAL is applied with Pattern.quote so it works on every engine. */
internal val REGEX_FLAGS = listOf(
    Pattern.CASE_INSENSITIVE to R.string.regex_flag_ignore_case,
    Pattern.MULTILINE to R.string.regex_flag_multiline,
    Pattern.DOTALL to R.string.regex_flag_dot_all,
    Pattern.COMMENTS to R.string.regex_flag_comments,
    Pattern.LITERAL to R.string.regex_flag_literal,
    Pattern.UNIX_LINES to R.string.regex_flag_unix_lines
)

internal data class GroupHit(val label: String, val start: Int, val end: Int, val value: String?)
internal data class MatchHit(val start: Int, val end: Int, val value: String, val groups: List<GroupHit>)

/** Text output plus the match positions in [input] used for highlighting; [isError] when [text] explains a failure. */
internal data class RegexRun(val text: String, val hits: List<MatchHit> = emptyList(), val isError: Boolean = false, val input: String = "")

internal fun compileRegex(pattern: String, flags: Int): Pattern =
    if (flags and Pattern.LITERAL != 0) Pattern.compile(Pattern.quote(pattern), flags and Pattern.LITERAL.inv())
    else Pattern.compile(pattern, flags)

/** Capturing group number to name for every (?<name>...) in [pattern]. */
internal fun groupNames(pattern: String, flags: Int = 0): Map<Int, String> {
    val names = mutableMapOf<Int, String>()
    var group = 0
    var i = 0
    var inClass = false
    while (i < pattern.length) {
        val c = pattern[i]
        when {
            // Quoted text and comments may hold parentheses that are no groups.
            pattern.startsWith("\\Q", i) -> i = pattern.indexOf("\\E", i + 2).let { if (it < 0) pattern.length else it + 1 }
            c == '\\' -> i++
            inClass -> if (c == ']') inClass = false
            c == '#' && flags and Pattern.COMMENTS != 0 -> i = pattern.indexOf('\n', i).let { if (it < 0) pattern.length else it }
            c == '[' -> inClass = true
            c == '(' && pattern.startsWith("(?<", i) && i + 3 < pattern.length && pattern[i + 3] !in "=!" -> {
                group++
                names[group] = pattern.substring(i + 3, pattern.indexOf('>', i).takeIf { it > 0 } ?: pattern.length)
            }
            c == '(' && !pattern.startsWith("(?", i) -> group++
        }
        i++
    }
    return names
}

/** [checkActive] is called between matches and may throw to stop a run nobody waits for. */
internal fun findMatches(pattern: String, input: String, flags: Int, checkActive: () -> Unit = {}): Pair<List<MatchHit>, Boolean> {
    val m = compileRegex(pattern, flags).matcher(input)
    val names = if (flags and Pattern.LITERAL != 0) emptyMap() else groupNames(pattern, flags)
    val hits = mutableListOf<MatchHit>()
    while (m.find()) {
        checkActive()
        if (hits.size == REGEX_MAX_MATCHES) return hits to true
        val groups = (1..m.groupCount()).map { g -> GroupHit(names[g] ?: g.toString(), m.start(g), m.end(g), m.group(g)) }
        hits += MatchHit(m.start(), m.end(), m.group(), groups)
    }
    return hits to false
}

internal fun runRegex(
    mode: RegexMode, pattern: String, input: String, flags: Int, strings: Strings, replacement: String = "", checkActive: () -> Unit = {}
): RegexRun = try {
    when (mode) {
        RegexMode.MATCH -> {
            val (hits, truncated) = findMatches(pattern, input, flags, checkActive)
            val lines = hits.flatMapIndexed { i, h ->
                listOf(strings.get(R.string.regex_match_line, i + 1, h.start, h.end, h.value)) + h.groups.map { g ->
                    "  " + if (g.value == null) strings.get(R.string.regex_group_line_null, g.label)
                    else strings.get(R.string.regex_group_line, g.label, g.start, g.end, g.value)
                }
            } + if (truncated) listOf(strings.plural(R.plurals.regex_matches_truncated, REGEX_MAX_MATCHES)) else emptyList()
            RegexRun(if (hits.isEmpty()) strings.get(R.string.regex_no_matches) else lines.joinToString("\n"), hits, input = input)
        }
        RegexMode.REPLACE -> try {
            RegexRun(compileRegex(pattern, flags).matcher(input).replaceAll(replacement))
        } catch (e: IndexOutOfBoundsException) {
            RegexRun(strings.get(R.string.regex_error_group, e.message.toString()), isError = true)
        }
        RegexMode.SPLIT -> {
            val parts = compileRegex(pattern, flags).split(input, -1)
            val shown = parts.take(REGEX_MAX_MATCHES).mapIndexed { i, s -> "${i + 1}: $s" }
            RegexRun((shown + if (parts.size > REGEX_MAX_MATCHES) listOf(strings.plural(R.plurals.regex_parts_truncated, REGEX_MAX_MATCHES)) else emptyList()).joinToString("\n"))
        }
    }
} catch (e: Throwable) {
    if (e is kotlinx.coroutines.CancellationException) throw e
    // StackOverflowError from heavy backtracking lands here too.
    RegexRun(strings.get(R.string.regex_error, e.message ?: e.javaClass.simpleName), isError = true)
}

/** Match-mode text, kept for tests. */
internal fun regexMatchText(regex: String, input: String, strings: Strings, flags: Int = Pattern.MULTILINE): String =
    runRegex(RegexMode.MATCH, regex, input, flags, strings).text

internal val CODE_LANGUAGES = listOf("Kotlin", "Java", "JavaScript", "Python", "Go", "grep")

/** Matches in front of a character that no backslash escapes; group 1 is the run of escaped backslashes there. */
private const val UNESCAPED = """(?<!\\)((?:\\\\)*)"""

/** The pattern and flags as source code in [language]. Flags the language lacks are listed in a comment. */
internal fun regexAsCode(pattern: String, flags: Int, language: String): String {
    fun has(f: Int) = flags and f != 0
    val literal = has(Pattern.LITERAL)
    // Languages without a literal flag get the metacharacters escaped instead.
    val p = if (literal && language !in setOf("Kotlin", "Java")) pattern.replace(Regex("""[\\.\[\]{}()*+?^$|/]"""), "\\\\$0") else pattern
    val missing = mutableListOf<String>()
    fun note(comment: String, code: String) =
        if (missing.isEmpty()) code else "$comment no equivalent for: ${missing.joinToString()}\n$code"
    return when (language) {
        "Kotlin" -> {
            val opts = listOf(
                Pattern.CASE_INSENSITIVE to "IGNORE_CASE", Pattern.MULTILINE to "MULTILINE", Pattern.DOTALL to "DOT_MATCHES_ALL",
                Pattern.COMMENTS to "COMMENTS", Pattern.LITERAL to "LITERAL", Pattern.UNIX_LINES to "UNIX_LINES"
            ).filter { has(it.first) }.map { "RegexOption.${it.second}" }
            val str = if ("\"\"\"" in p) javaString(p).replace("$", "\\$")
            else "\"\"\"" + p.replace(Regex("""\$(?=[A-Za-z_{])""")) { "\${'\$'}" } + "\"\"\""
            when (opts.size) {
                0 -> "Regex($str)"
                1 -> "Regex($str, ${opts[0]})"
                else -> "Regex($str, setOf(${opts.joinToString()}))"
            }
        }
        "Java" -> {
            val opts = listOf(
                Pattern.CASE_INSENSITIVE to "CASE_INSENSITIVE", Pattern.MULTILINE to "MULTILINE", Pattern.DOTALL to "DOTALL",
                Pattern.COMMENTS to "COMMENTS", Pattern.LITERAL to "LITERAL", Pattern.UNIX_LINES to "UNIX_LINES"
            ).filter { has(it.first) }.joinToString(" | ") { "Pattern.${it.second}" }
            "Pattern.compile(${javaString(p)}" + (if (opts.isEmpty()) ")" else ", $opts)")
        }
        "JavaScript" -> {
            if (has(Pattern.COMMENTS)) missing += "comments"
            if (has(Pattern.UNIX_LINES)) missing += "unix lines"
            val f = "g" + (if (has(Pattern.CASE_INSENSITIVE)) "i" else "") + (if (has(Pattern.MULTILINE)) "m" else "") + (if (has(Pattern.DOTALL)) "s" else "")
            val body = if (literal) p else p.replace(Regex("$UNESCAPED/"), "$1\\\\/")
            note("//", "/${body.replace("\n", "\\n")}/$f")
        }
        "Python" -> {
            if (has(Pattern.UNIX_LINES)) missing += "unix lines"
            val f = listOf(Pattern.CASE_INSENSITIVE to "re.I", Pattern.MULTILINE to "re.M", Pattern.DOTALL to "re.S", Pattern.COMMENTS to "re.X")
                .filter { has(it.first) }.joinToString(" | ") { it.second }
            val renamed = if (literal) p else p.replace("(?<", "(?P<").replace("(?P<=", "(?<=").replace("(?P<!", "(?<!")
                .replace(Regex("""$UNESCAPED\\k<(\w+)>"""), "$1(?P=$2)")
            // In a raw string a backslash keeps the quote from ending it, so an escaped quote needs no second one.
            val body = renamed.replace(Regex("$UNESCAPED'"), "$1\\\\'")
            // A comment in the pattern ends at a real line break only.
            val str = if (has(Pattern.COMMENTS) && '\n' in body) "r'''$body'''" else "r'${body.replace("\n", "\\n")}'"
            note("#", "re.compile($str" + (if (f.isEmpty()) ")" else ", $f)"))
        }
        "Go" -> {
            if (has(Pattern.COMMENTS)) missing += "comments"
            if (has(Pattern.UNIX_LINES)) missing += "unix lines"
            if (!literal && Regex("""$UNESCAPED\(\?<?[=!]""").containsMatchIn(p)) missing += "lookaround"
            if (!literal && Regex("""$UNESCAPED\\([1-9]|k<)""").containsMatchIn(p)) missing += "backreferences"
            val f = (if (has(Pattern.CASE_INSENSITIVE)) "i" else "") + (if (has(Pattern.MULTILINE)) "m" else "") + (if (has(Pattern.DOTALL)) "s" else "")
            val body = (if (f.isEmpty()) "" else "(?$f)") + p
            note("//", "regexp.MustCompile(" + (if ('`' in body) javaString(body) else "`$body`") + ")")
        }
        else -> {
            // grep matches line by line, so multiline anchors already behave per line.
            if (has(Pattern.DOTALL)) missing += "dot all"
            if (has(Pattern.UNIX_LINES)) missing += "unix lines"
            val body = (if (has(Pattern.COMMENTS)) "(?x)" else "") + p
            // Without -e, grep reads a leading dash as an option.
            note("#", "grep -oP" + (if (has(Pattern.CASE_INSENSITIVE)) "i" else "") + (if (body.startsWith("-")) " -e" else "") + " '" + body.replace("'", "'\\''") + "'")
        }
    }
}

private fun javaString(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\t", "\\t") + "\""
