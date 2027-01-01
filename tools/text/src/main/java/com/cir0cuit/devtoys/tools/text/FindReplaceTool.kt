package com.cir0cuit.devtoys.tools.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.LongTextNote
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.previewOf
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.shareText
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

internal data class ReplaceOptions(
    val regex: Boolean = false,
    val ignoreCase: Boolean = false,
    val wholeWord: Boolean = false,
    val multiline: Boolean = false,
    val dotAll: Boolean = false
)

/** Result text, number of matches and the ranges of the inserted replacements in the result; or an error. */
internal data class ReplaceResult(val text: String, val count: Int, val highlights: List<IntRange>, val error: UiText? = null)

private const val MAX_HIGHLIGHTS = 2_000

class FindReplaceTool : Tool {
    override val descriptor = ToolDescriptor(
        "find-replace", R.string.find_replace_title, R.string.find_replace_description,
        Icons.Default.FindReplace, ToolCategory.TEXT,
        R.string.find_replace_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText()
        OnSharedText { input = it }
        var find by rememberText()
        var replace by rememberText()
        var regex by rememberSaveable { mutableStateOf(false) }
        var ignoreCase by rememberSaveable { mutableStateOf(false) }
        var wholeWord by rememberSaveable { mutableStateOf(false) }
        var multiline by rememberSaveable { mutableStateOf(false) }
        var dotAll by rememberSaveable { mutableStateOf(false) }
        val options = ReplaceOptions(regex, ignoreCase, wholeWord, multiline, dotAll)

        val result by rememberDebounced(ReplaceResult(input, 0, emptyList()), input, find, replace, options) {
            try {
                if (regex) regexRunner.run { findAndReplace(input, find, replace, options) } else findAndReplace(input, find, replace, options)
            } catch (e: SlowRegexException) {
                ReplaceResult(input, 0, emptyList(), e.text)
            } catch (e: OutOfMemoryError) {
                ReplaceResult(input, 0, emptyList(), RESULT_TOO_LARGE)
            }
        }
        val highlight = SpanStyle(background = MaterialTheme.colorScheme.primaryContainer, color = MaterialTheme.colorScheme.onPrimaryContainer)
        val annotated = remember(result, highlight) {
            buildAnnotatedString {
                append(previewOf(result.text))
                result.highlights.forEach { if (it.first < length) addStyle(highlight, it.first, minOf(it.last + 1, length)) }
            }
        }
        val clipboard = LocalClipboardManager.current
        val context = LocalContext.current

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(input, { input = it }, stringResource(R.string.text_shared_text), minLines = 4, maxLines = 10)
            Spacer(Modifier.height(8.dp))
            MonoTextField(find, { find = it }, stringResource(R.string.find_replace_find), minLines = 1, maxLines = 3)
            Spacer(Modifier.height(8.dp))
            MonoTextField(replace, { replace = it }, if (regex) stringResource(R.string.find_replace_with_syntax, "$1, \${name}, \\n") else stringResource(R.string.find_replace_with), minLines = 1, maxLines = 3)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = regex, onClick = { regex = !regex }, label = { Text(stringResource(R.string.text_shared_regex), maxLines = 1) })
                FilterChip(selected = ignoreCase, onClick = { ignoreCase = !ignoreCase }, label = { Text(stringResource(R.string.text_shared_ignore_case), maxLines = 1) })
                FilterChip(selected = wholeWord, onClick = { wholeWord = !wholeWord }, label = { Text(stringResource(R.string.find_replace_whole_word), maxLines = 1) })
                if (regex) {
                    FilterChip(selected = multiline, onClick = { multiline = !multiline }, label = { Text(stringResource(R.string.find_replace_multiline), maxLines = 1) })
                    FilterChip(selected = dotAll, onClick = { dotAll = !dotAll }, label = { Text(stringResource(R.string.find_replace_dot_all), maxLines = 1) })
                }
            }
            Spacer(Modifier.height(16.dp))
            val error = result.error
            if (error != null) {
                Text(error.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            } else {
                Surface(Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (input.isEmpty() || find.isEmpty()) stringResource(R.string.find_replace_result)
                                else pluralStringResource(R.plurals.find_replace_count, result.count, result.count),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { input = result.text }, enabled = result.count > 0) {
                                Icon(Icons.Default.Upload, contentDescription = stringResource(R.string.text_shared_use_result), modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { shareText(context, result.text) }, enabled = result.text.isNotEmpty()) {
                                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.find_replace_share_result), modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(result.text)) }, enabled = result.text.isNotEmpty()) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.find_replace_copy_result), modifier = Modifier.size(20.dp))
                            }
                        }
                        SelectionContainer {
                            if (result.text.isEmpty()) Text(stringResource(UiR.string.common_output_empty), style = CodeTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                            else Text(annotated, style = CodeTextStyle, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                        }
                        if (annotated.length < result.text.length) LongTextNote(annotated.length, result.text.length)
                    }
                }
            }
        }
    }
}

private val REPLACEMENT_ESCAPE = Regex("\\\\(.)", RegexOption.DOT_MATCHES_ALL)

/** Turns \n, \r and \t into the characters they stand for; Java's replacement syntax would insert the letters. */
private fun expandReplacement(s: String) = REPLACEMENT_ESCAPE.replace(s) {
    when (it.groupValues[1]) { "n" -> "\n"; "r" -> "\r"; "t" -> "\t"; else -> it.value }
}

internal fun findAndReplace(input: String, find: String, replace: String, options: ReplaceOptions, timeoutMs: Long = 2_000): ReplaceResult {
    if (find.isEmpty()) return ReplaceResult(input, 0, emptyList())
    val body = if (options.regex) find else Pattern.quote(find)
    val source = if (options.wholeWord) "(?<![\\p{L}\\p{N}_])(?:$body)(?![\\p{L}\\p{N}_])" else body
    var flags = 0
    if (options.ignoreCase) flags = flags or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
    if (options.regex && options.multiline) flags = flags or Pattern.MULTILINE
    if (options.regex && options.dotAll) flags = flags or Pattern.DOTALL
    val pattern = try {
        // The user's own pattern first, so that an error names a position in it and not in the wrapped one.
        Pattern.compile(body, flags)
        Pattern.compile(source, flags)
    } catch (e: PatternSyntaxException) {
        val description = regexErrorDescription(e)
        return ReplaceResult(
            input, 0, emptyList(),
            if (e.index >= 0) uiText(R.string.find_replace_error_pattern_at, description, e.index + 1) else uiText(R.string.find_replace_error_pattern, description)
        )
    }
    val replacement = if (options.regex) expandReplacement(replace) else Matcher.quoteReplacement(replace)
    // Checked between matches; RegexRunner covers a single match that does not end.
    val deadline = System.nanoTime() + timeoutMs * 1_000_000
    val matcher = pattern.matcher(input)
    val out = StringBuffer()
    val highlights = ArrayList<IntRange>()
    var count = 0
    var lastEnd = 0
    var searchFrom = 0
    try {
        while (matcher.find()) {
            if (System.nanoTime() > deadline) {
                return ReplaceResult(input, 0, emptyList(), SLOW_REGEX)
            }
            val replStart = out.length + (matcher.start() - lastEnd)
            matcher.appendReplacement(out, replacement)
            if (out.length > replStart && highlights.size < MAX_HIGHLIGHTS) highlights += replStart until out.length
            lastEnd = matcher.end()
            searchFrom = if (matcher.start() == lastEnd) lastEnd + 1 else lastEnd
            count++
        }
        if (searchGaveUp(pattern, input, searchFrom)) return ReplaceResult(input, 0, emptyList(), DEEP_REGEX)
        matcher.appendTail(out)
        // With no match the replacement never ran; check it against an empty match with the same groups.
        if (count == 0 && options.regex) {
            val probe = try { Pattern.compile("(?:$source)|", flags).matcher("") } catch (e: PatternSyntaxException) { null }
            if (probe != null && probe.find()) probe.appendReplacement(StringBuffer(), replacement)
        }
    } catch (e: IllegalArgumentException) {
        // U+2060 (word joiner) stops the line from wrapping between the two backslashes of \\.
        return ReplaceResult(input, 0, emptyList(), uiText(R.string.find_replace_error_replacement, e.message.toString(), "\\$", "\\${Char(0x2060)}\\"))
    } catch (e: IndexOutOfBoundsException) {
        return ReplaceResult(input, 0, emptyList(), uiText(R.string.find_replace_error_group, e.message.toString()))
    } catch (e: StackOverflowError) {
        return ReplaceResult(input, 0, emptyList(), DEEP_REGEX)
    } catch (e: RuntimeException) {
        return ReplaceResult(input, 0, emptyList(), DEEP_REGEX)
    }
    return ReplaceResult(out.toString(), count, highlights)
}
