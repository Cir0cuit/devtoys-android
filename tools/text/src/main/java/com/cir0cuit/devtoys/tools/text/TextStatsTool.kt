package com.cir0cuit.devtoys.tools.text

import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.roundToInt

internal data class TextStats(
    val chars: Int,
    val codePoints: Int,
    val graphemes: Int,
    val words: Int,
    val sentences: Int,
    val lines: Int,
    val nonBlankLines: Int,
    val longestLine: Int,
    val utf8Bytes: Int,
    val latin1Bytes: Int?,
    val lineEndings: UiText,
    val topWords: List<Pair<String, Int>>
)

// The sentence iterator ends a sentence at every line break. A line that goes on in lower case is wrapped text.
private val WRAPPED_LINE = Regex("\\r?\\n(?=[ \\t]*\\p{Ll})")

private val EMPTY_STATS = computeTextStats("")

class TextStatsTool : Tool {
    override val descriptor = ToolDescriptor(
        "text-stats", R.string.text_stats_title, R.string.text_stats_description,
        Icons.Default.QueryStats, ToolCategory.TEXT,
        R.string.text_stats_keywords,
        accepts = setOf(ShareKind.TEXT),
        fileTypes = setOf("txt", "log", "text")
    )

    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText()
        OnSharedText { input = it }
        val stats by rememberDebounced(EMPTY_STATS, input) { computeTextStats(input) }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(input, { input = it }, stringResource(R.string.text_shared_text), minLines = 6, maxLines = 14)
            Spacer(Modifier.height(16.dp))
            ValueRowsSlab(statRows(stats, rememberStrings()))
            if (stats.topWords.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                OutputPanel(topWordsText(stats.topWords), label = stringResource(R.string.text_stats_top_words))
            }
        }
    }
}

/** One "word  count" row per word, counts aligned in a column (the panel is monospaced). */
internal fun topWordsText(words: List<Pair<String, Int>>): String {
    val width = words.maxOfOrNull { (w, _) -> w.codePointCount(0, w.length) } ?: 0
    return words.joinToString("\n") { (w, n) -> w + " ".repeat(width - w.codePointCount(0, w.length) + 2) + n }
}

internal fun statRows(s: TextStats, strings: Strings): List<Pair<String, String>> {
    val minutes = s.words / 230.0
    return listOf(
        strings.get(R.string.text_stats_chars) to "${s.chars}",
        strings.get(R.string.text_stats_code_points) to "${s.codePoints}",
        strings.get(R.string.text_stats_graphemes) to "${s.graphemes}",
        strings.get(R.string.text_stats_words) to "${s.words}",
        strings.get(R.string.text_stats_sentences) to "${s.sentences}",
        strings.get(R.string.text_stats_lines) to strings.plural(R.plurals.text_stats_lines_value, s.nonBlankLines, s.lines, s.nonBlankLines),
        strings.get(R.string.text_stats_longest_line) to strings.plural(R.plurals.text_stats_longest_line_value, s.longestLine),
        strings.get(R.string.text_stats_line_endings) to s.lineEndings.get(strings),
        strings.get(R.string.text_stats_bytes) to
            "UTF-8 ${s.utf8Bytes} · UTF-16 ${s.chars * 2} · ${if (s.latin1Bytes != null) "Latin-1 ${s.latin1Bytes}" else strings.get(R.string.text_stats_latin1_not_encodable)}",
        strings.get(R.string.text_stats_reading_time) to
            if (s.words > 0 && minutes < 1) strings.get(R.string.text_stats_under_one_minute) else strings.plural(R.plurals.text_stats_minutes, minutes.roundToInt())
    )
}

private fun BreakIterator.segments(text: String): Sequence<String> {
    setText(text)
    var start = first()
    return generateSequence { next().takeIf { it != BreakIterator.DONE }?.let { end -> text.substring(start, end).also { start = end } } }
}

internal fun computeTextStats(text: String, topWordLimit: Int = 10): TextStats {
    val words = BreakIterator.getWordInstance(Locale.ROOT).segments(text)
        .filter { w -> w.codePoints().anyMatch { Character.isLetterOrDigit(it) } }.toList()
    val lines = if (text.isEmpty()) emptyList() else text.removeSuffix("\n").removeSuffix("\r").lines()
    val endings = lineBreaks(text)
    return TextStats(
        chars = text.length,
        codePoints = text.codePointCount(0, text.length),
        graphemes = BreakIterator.getCharacterInstance(Locale.ROOT).segments(text).count(),
        words = words.size,
        sentences = BreakIterator.getSentenceInstance(Locale.ROOT).segments(WRAPPED_LINE.replace(text, " ")).count { it.isNotBlank() },
        lines = lines.size,
        nonBlankLines = lines.count { it.isNotBlank() },
        longestLine = lines.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0,
        utf8Bytes = text.toByteArray(Charsets.UTF_8).size,
        latin1Bytes = text.length.takeIf { text.all { it.code <= 0xFF } },
        lineEndings = when (endings.size) {
            0 -> uiText(R.string.text_stats_line_endings_none)
            1 -> UiText.Plain(endings[0].first)
            else -> uiText(R.string.text_stats_line_endings_mixed, endings.joinToString { "${it.second} ${it.first}" })
        },
        topWords = words.groupingBy { it.lowercase() }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(topWordLimit).map { it.key to it.value }
    )
}
