package com.cir0cuit.devtoys.tools.text

import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.previewOf
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.shareText
import com.cir0cuit.devtoys.core.ui.systemLocales
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

// Combining marks (\p{M}) belong to the letter before them.
private val WORD = Regex(
    "\\p{Lu}[\\p{Lu}\\p{M}]*(?![\\p{Ll}\\p{M}])\\p{N}*|(?:\\p{Lu}\\p{M}*)?\\p{Ll}[\\p{Ll}\\p{M}]*\\p{N}*|\\p{N}+|\\p{L}[\\p{L}\\p{M}]*\\p{N}*"
)
// An apostrophe continues a word only after a letter or digit: don't, but 'hello'.
private val WORD_START = Regex("(?<![\\p{L}\\p{N}\\p{M}])(?<![\\p{L}\\p{N}\\p{M}]['’])\\p{L}")
// A sentence starts at the beginning, after . ! ? (closing quotes and brackets may follow only a full stop: "Stop!" he said), after a blank line and at a list item; other line breaks may be wrapped prose.
private val SENTENCE_START = Regex(
    "(^\\s*+(?:\\d+[.)][ \\t]+)?|(?:\\.[\"'”’)\\]]*+|[!?])\\s++|\\n[ \\t\\r]*+\\n\\s*+|\\n[ \\t]*+(?:[-*+•–]|\\d+[.)])[ \\t]++)" +
        "([^\\p{L}\\p{N}\\n]*+)(\\p{L})"
)
private val MARKS = Regex("\\p{Mn}+")
private val NON_SLUG = Regex("[^a-z0-9]+")

// Letters NFD does not decompose into a base letter plus a combining mark.
private val FOLD = mapOf(
    'ß' to "ss", 'æ' to "ae", 'Æ' to "AE", 'œ' to "oe", 'Œ' to "OE", 'ø' to "o", 'Ø' to "O",
    'ł' to "l", 'Ł' to "L", 'đ' to "d", 'Đ' to "D", 'ð' to "d", 'Ð' to "D", 'þ' to "th", 'Þ' to "Th", 'ı' to "i"
)

// Kotlin's uppercase()/lowercase() without a locale argument are locale-invariant (Locale.ROOT).
private fun words(line: String) = WORD.findAll(Normalizer.normalize(line, Normalizer.Form.NFC)).map { it.value.lowercase() }.toList()
private fun String.cap() = replaceFirstChar { it.uppercase() }

/** Removes diacritics and folds common ligatures and special letters to ASCII. */
internal fun asciiFold(s: String): String {
    val stripped = MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "")
    return buildString(stripped.length) { stripped.forEach { c -> append(FOLD[c] ?: c) } }
}

internal fun slugify(s: String): String = NON_SLUG.replace(asciiFold(s).lowercase(), "-").trim('-')

/**
 * Case name to conversion. Identifier cases are applied per line and always locale-invariant;
 * [locale] only affects the prose cases (upper, lower, title, sentence).
 */
internal fun caseConversions(locale: Locale = Locale.ROOT): List<Pair<UiText, (String) -> String>> = listOf(
    uiText(R.string.case_upper) to { s: String -> s.uppercase(locale) },
    uiText(R.string.case_lower) to { s: String -> s.lowercase(locale) },
    uiText(R.string.case_title_case) to { s: String -> WORD_START.replace(s.lowercase(locale)) { it.value.uppercase(locale) } },
    uiText(R.string.case_sentence) to { s: String ->
        SENTENCE_START.replace(s.lowercase(locale)) { it.groupValues[1] + it.groupValues[2] + it.groupValues[3].uppercase(locale) }
    },
    UiText.Plain("camelCase") to perLine { w -> w.mapIndexed { i, x -> if (i == 0) x else x.cap() }.joinToString("") },
    UiText.Plain("PascalCase") to perLine { w -> w.joinToString("") { it.cap() } },
    UiText.Plain("snake_case") to perLine { w -> w.joinToString("_") },
    UiText.Plain("kebab-case") to perLine { w -> w.joinToString("-") },
    UiText.Plain("CONSTANT_CASE") to perLine { w -> w.joinToString("_").uppercase() },
    UiText.Plain("Train-Case") to perLine { w -> w.joinToString("-") { it.cap() } },
    UiText.Plain("COBOL-CASE") to perLine { w -> w.joinToString("-").uppercase() },
    UiText.Plain("dot.case") to perLine { w -> w.joinToString(".") },
    UiText.Plain("path/case") to perLine { w -> w.joinToString("/") },
    UiText.Plain("flatcase") to perLine { w -> w.joinToString("") },
    UiText.Plain("UPPERFLATCASE") to perLine { w -> w.joinToString("").uppercase() },
    uiText(R.string.case_slug) to { s: String -> s.lines().joinToString("\n") { slugify(it) } },
    uiText(R.string.case_ascii_fold) to ::asciiFold,
    uiText(R.string.case_swap) to { s: String ->
        s.map { c -> if (c.isUpperCase()) c.lowercaseChar() else if (c.isLowerCase()) c.uppercaseChar() else c }.joinToString("")
    },
    uiText(R.string.case_alternating) to { s: String ->
        var upper = false
        s.map { c -> if (c.isLetter()) { upper = !upper; if (upper) c.lowercaseChar() else c.uppercaseChar() } else c }.joinToString("")
    }
)

private fun perLine(join: (List<String>) -> String): (String) -> String =
    { s -> s.lines().joinToString("\n") { join(words(it)) } }

// Most specific first: a one-word input matches several patterns.
private val CASE_PATTERNS: List<Pair<UiText, Regex>> = listOf(
    UiText.Plain("camelCase") to Regex("[a-z][a-z0-9]*(?:[A-Z][a-z0-9]*)+"),
    UiText.Plain("PascalCase") to Regex("[A-Z][a-z0-9]+(?:[A-Z][a-z0-9]*)+"),
    UiText.Plain("snake_case") to Regex("[a-z0-9]+(?:_[a-z0-9]+)+"),
    UiText.Plain("CONSTANT_CASE") to Regex("[A-Z0-9]+(?:_[A-Z0-9]+)+"),
    UiText.Plain("kebab-case") to Regex("[a-z0-9]+(?:-[a-z0-9]+)+"),
    UiText.Plain("COBOL-CASE") to Regex("[A-Z0-9]+(?:-[A-Z0-9]+)+"),
    UiText.Plain("Train-Case") to Regex("[A-Z][a-z0-9]*(?:-[A-Z][a-z0-9]*)+"),
    UiText.Plain("dot.case") to Regex("[a-z0-9]+(?:\\.[a-z0-9]+)+"),
    UiText.Plain("path/case") to Regex("[a-z0-9]+(?:/[a-z0-9]+)+"),
    UiText.Plain("flatcase") to Regex("[a-z][a-z0-9]*"),
    UiText.Plain("UPPERFLATCASE") to Regex("[A-Z][A-Z0-9]*")
)
private val TITLE = Regex("[A-Z]\\S*(?:\\s+[A-Z]\\S*)+")
private val SENTENCE = Regex("[A-Z](?:[^A-Z]|(?<=[.!?]\\s)[A-Z])*")

/** Names the case of the first non-blank line, or null when it does not match a known case. */
internal fun detectCase(text: String): UiText? {
    val line = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return null
    CASE_PATTERNS.firstOrNull { it.second.matches(line) }?.let { return it.first }
    return when {
        line == line.uppercase() && line != line.lowercase() -> uiText(R.string.case_upper)
        line == line.lowercase() && line != line.uppercase() -> uiText(R.string.case_lower)
        TITLE.matches(line) -> uiText(R.string.case_title_case)
        SENTENCE.matches(line) -> uiText(R.string.case_sentence)
        else -> null
    }
}

class CaseConverterTool : Tool {
    override val descriptor = ToolDescriptor(
        "case", R.string.case_title, R.string.case_description,
        Icons.Default.FormatSize, ToolCategory.TEXT,
        R.string.case_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @OptIn(ExperimentalFoundationApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("The quick brown fox")
        OnSharedText { input = it }
        var deviceLocale by rememberSaveable { mutableStateOf(false) }
        val clipboard = LocalClipboardManager.current
        val context = LocalContext.current

        // Detected case to (case name, converted text) rows.
        val result by produceState<Pair<UiText?, List<Pair<UiText, String>>>?>(null, input, deviceLocale) {
            if (value != null) delay(150)
            val locale = if (deviceLocale) context.systemLocales()[0] else Locale.ROOT
            value = withContext(Dispatchers.Default) {
                detectCase(input) to caseConversions(locale).map { (name, convert) -> name to convert(input) }
            }
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            PaneHeader(stringResource(UiR.string.common_input), onPaste = { input = it })
            MonoTextField(input, { input = it }, stringResource(R.string.text_shared_text), minLines = 3, pasteButton = false)
            result?.first?.let {
                Text(
                    stringResource(R.string.case_detected, it.asString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            FilterChip(
                selected = deviceLocale,
                onClick = { deviceLocale = !deviceLocale },
                // The padding only shows when a long translation takes two lines.
                label = { Text(stringResource(R.string.case_device_locale), Modifier.padding(vertical = 4.dp)) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    result?.second.orEmpty().forEach { (case, value) ->
                        val name = case.asString()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    enabled = value.isNotEmpty(),
                                    onLongClick = { shareText(context, value) },
                                    onLongClickLabel = stringResource(R.string.case_share_named, name),
                                    onClick = { clipboard.setText(AnnotatedString(value)) }
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(previewOf(value, 1_000).ifEmpty { "–" }, style = CodeTextStyle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            if (value.isNotEmpty()) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = stringResource(UiR.string.common_copy_named, name),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp).size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.case_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
