package com.cir0cuit.devtoys.tools.developer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern

/**
 * A running match cannot be stopped, also not by closing the tool, so at most this many run at once. More
 * than one, so a corrected pattern still works while an earlier one is stuck.
 */
private const val MAX_RUNS = 3

@OptIn(ExperimentalCoroutinesApi::class)
private val regexDispatcher = Dispatchers.IO.limitedParallelism(MAX_RUNS)

/** Longest sample text shown with inline highlights; longer text only gets the match list. */
private const val MAX_HIGHLIGHT_CHARS = 20_000

class RegexTesterTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "regex",
        title = R.string.regex_title,
        description = R.string.regex_description,
        icon = Icons.Default.FindInPage,
        category = ToolCategory.TEXT,
        keywords = R.string.regex_keywords
    )

    @OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
    @Composable override fun Content(modifier: Modifier) {
        var regex by rememberText("""(?<user>\w+)@(\w+\.\w+)""")
        var input by rememberText("Write to ada@example.com or grace@example.org.")
        var flags by rememberSaveable { mutableIntStateOf(Pattern.MULTILINE) }
        var mode by rememberSaveable { mutableStateOf(RegexMode.MATCH) }
        var replacement by rememberText("\${user} at $2")
        var outcome by remember { mutableStateOf(RegexRun("")) }
        var copyMenu by remember { mutableStateOf(false) }
        val clipboard = LocalClipboardManager.current
        val strings = rememberStrings()

        LaunchedEffect(regex, input, flags, mode, replacement, strings) {
            if (regex.isEmpty()) {
                outcome = RegexRun("")
                return@LaunchedEffect
            }
            delay(250)
            val started = AtomicBoolean()
            val slowNotice = launch {
                delay(2000)
                outcome = RegexRun(
                    if (started.get()) strings.get(R.string.regex_slow)
                    else strings.plural(R.plurals.regex_too_many_running, MAX_RUNS)
                )
            }
            outcome = withContext(regexDispatcher) {
                started.set(true)
                runRegex(mode, regex, input, flags, strings, replacement) { ensureActive() }
            }
            slowNotice.cancel()
        }

        // A failed run marks the replacement only when the pattern itself compiles.
        val patternCompiles = remember(regex, flags) { runCatching { compileRegex(regex, flags) }.isSuccess }
        val replacementError = outcome.isError && patternCompiles && mode == RegexMode.REPLACE

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoInputField(regex, { regex = it }, stringResource(R.string.regex_pattern), isError = outcome.isError && !replacementError, maxLines = Int.MAX_VALUE)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.regex_engine_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    TextButton(onClick = { copyMenu = true }) {
                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.regex_copy_as))
                    }
                    DropdownMenu(copyMenu, { copyMenu = false }) {
                        CODE_LANGUAGES.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang) },
                                onClick = {
                                    clipboard.setText(AnnotatedString(regexAsCode(regex, flags, lang)))
                                    copyMenu = false
                                }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            MonoTextField(input, { input = it }, stringResource(R.string.regex_sample_text), minLines = 4)
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                REGEX_FLAGS.forEach { (flag, label) ->
                    FilterChip(flags and flag != 0, { flags = flags xor flag }, label = { Text(stringResource(label)) })
                }
            }
            Spacer(Modifier.height(8.dp))
            SegmentedRow(RegexMode.entries, mode, { mode = it }) { stringResource(it.label) }
            if (mode == RegexMode.REPLACE) {
                Spacer(Modifier.height(8.dp))
                MonoInputField(replacement, { replacement = it }, stringResource(R.string.regex_replacement), isError = replacementError, maxLines = Int.MAX_VALUE)
            }
            Spacer(Modifier.height(16.dp))
            // The text the hits belong to, not the field's: while typing, that is already a different one.
            if (mode == RegexMode.MATCH && outcome.hits.isNotEmpty() && outcome.input.length <= MAX_HIGHLIGHT_CHARS) {
                HighlightedText(outcome.input, outcome.hits)
                Spacer(Modifier.height(16.dp))
            }
            if (outcome.isError) {
                Text(outcome.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            } else {
                OutputPanel(
                    outcome.text,
                    label = stringResource(
                        when (mode) { RegexMode.MATCH -> R.string.regex_matches; RegexMode.REPLACE -> R.string.regex_result; RegexMode.SPLIT -> R.string.regex_parts }
                    )
                )
            }
        }
    }
}

/** Sample text with alternating tints per match and underlined capture groups. */
@Composable
private fun HighlightedText(text: String, hits: List<MatchHit>) {
    val even = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val odd = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
    val annotated = remember(text, hits, even, odd) {
        buildAnnotatedString {
            append(text)
            hits.forEachIndexed { i, h ->
                if (h.end > h.start && h.end <= text.length) addStyle(SpanStyle(background = if (i % 2 == 0) even else odd), h.start, h.end)
                h.groups.forEach { g ->
                    if (g.value != null && g.end > g.start && g.end <= text.length) addStyle(SpanStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold), g.start, g.end)
                }
            }
        }
    }
    Surface(Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.regex_highlighted), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SelectionContainer { Text(annotated, style = CodeTextStyle) }
        }
    }
}
