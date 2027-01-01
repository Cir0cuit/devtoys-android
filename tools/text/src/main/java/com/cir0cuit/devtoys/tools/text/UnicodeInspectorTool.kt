package com.cir0cuit.devtoys.tools.text

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.text.Normalizer

/** [name] and [block] are null and [category] is empty when Unicode has none for the code point. */
internal data class CodePointInfo(
    val glyph: String,
    val hex: String,
    val name: String?,
    val category: String,
    val block: String?,
    val utf8: String,
    val utf16: String,
    val escapes: String,
    val suspicious: Boolean
)

/** [suspicious] marks each code point; [mixedScripts] are the scripts of the first word that mixes look-alike scripts. */
internal class Inspection(val codePoints: IntArray, val suspicious: BooleanArray, val scripts: List<String>, val mixedScripts: List<String>) {
    val suspiciousCount = suspicious.count { it }
}

private val EMPTY_INSPECTION = Inspection(IntArray(0), BooleanArray(0), emptyList(), emptyList())

class UnicodeInspectorTool : Tool {
    override val descriptor = ToolDescriptor(
        "unicode-inspector", R.string.unicode_inspector_title, R.string.unicode_inspector_description,
        Icons.Default.Translate, ToolCategory.TEXT,
        R.string.unicode_inspector_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @Composable override fun Content(modifier: Modifier) {
        var tab by rememberSaveable { mutableStateOf(0) }
        var input by rememberText("pay" + Char(0x200B) + "pal " + Char(0x0430) + "pple")
        OnSharedText { input = it; tab = 0 }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            TabRow(selectedTabIndex = tab) {
                listOf(R.string.unicode_inspector_tab_inspect, R.string.unicode_inspector_tab_normalize, R.string.unicode_inspector_tab_ascii).forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { FitText(stringResource(label)) })
                }
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                0 -> InspectPane(input) { input = it }
                1 -> NormalizePane(input) { input = it }
                else -> AsciiTable(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ColumnScope.InspectPane(input: String, onInput: (String) -> Unit) {
    val inspection by rememberDebounced(EMPTY_INSPECTION, input) { inspect(input) }
    MonoTextField(input, onInput, stringResource(R.string.text_shared_text), minLines = 2, maxLines = 4)
    val count = inspection.codePoints.size
    Text(
        pluralStringResource(R.plurals.unicode_inspector_code_points, count, count),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
    if (inspection.suspiciousCount > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                inspection.suspiciousCount.let { n -> pluralStringResource(R.plurals.unicode_inspector_suspicious, n, n) },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onInput(removeInvisible(input)) }) { Text(stringResource(R.string.unicode_inspector_remove), maxLines = 1) }
        }
    }
    if (inspection.scripts.size > 1) {
        val mixed = inspection.mixedScripts.isNotEmpty()
        Text(
            if (mixed) stringResource(R.string.unicode_inspector_mixed_scripts, inspection.mixedScripts.joinToString())
            else stringResource(R.string.unicode_inspector_scripts, inspection.scripts.joinToString()),
            color = if (mixed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
    Spacer(Modifier.height(8.dp))
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(inspection.codePoints.size) { i -> CodePointRow(codePointInfo(inspection.codePoints[i], inspection.suspicious[i])) }
    }
}

@Composable
private fun CodePointRow(info: CodePointInfo) {
    val name = info.name ?: stringResource(R.string.unicode_inspector_unassigned)
    val category = info.category.ifEmpty { stringResource(R.string.unicode_inspector_unknown_category) }
    val block = info.block ?: stringResource(R.string.unicode_inspector_no_block)
    val bg = if (info.suspicious) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.background
    Row(Modifier.fillMaxWidth().background(bg).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(info.glyph, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 48.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Column {
                Text("${info.hex}  $name", style = CodeTextStyle)
                Text(
                    "$category · $block\nUTF-8 ${info.utf8} · UTF-16 ${info.utf16}\n${info.escapes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun ColumnScope.NormalizePane(input: String, onInput: (String) -> Unit) {
    val strings = rememberStrings()
    val rows by rememberDebounced(emptyList<Pair<String, String>>(), input, strings) { normalizationRows(input, strings) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        MonoTextField(input, onInput, stringResource(R.string.text_shared_text), minLines = 3)
        Spacer(Modifier.height(16.dp))
        ValueRowsSlab(rows)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AsciiTable(modifier: Modifier) {
    // The columns only line up unwrapped, so wide rows scroll sideways at large font sizes.
    Box(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), propagateMinConstraints = true) {
        LazyColumn {
            item {
                Text(
                    asciiHeader(), style = CodeTextStyle, softWrap = false,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            items(128) { cp ->
                SelectionContainer { Text(asciiRow(cp), style = CodeTextStyle, softWrap = false, modifier = Modifier.padding(vertical = 4.dp)) }
            }
        }
    }
}

/** Column names, padded to stand above the columns of [asciiRow]. */
@Composable
private fun asciiHeader(): String =
    stringResource(R.string.unicode_inspector_ascii_dec).padEnd(5) + stringResource(R.string.unicode_inspector_ascii_hex).padEnd(5) +
        stringResource(R.string.unicode_inspector_ascii_oct).padEnd(5) + stringResource(R.string.unicode_inspector_ascii_binary).padEnd(9) +
        stringResource(R.string.unicode_inspector_ascii_char)

private val CONTROL_NAMES = ("NUL SOH STX ETX EOT ENQ ACK BEL BS HT LF VT FF CR SO SI " +
    "DLE DC1 DC2 DC3 DC4 NAK SYN ETB CAN EM SUB ESC FS GS RS US").split(' ')

/** Short name for an ASCII code: control abbreviation, SP, DEL or the character itself. */
internal fun asciiName(cp: Int): String = when {
    cp < 32 -> CONTROL_NAMES[cp]
    cp == 32 -> "SP"
    cp == 127 -> "DEL"
    else -> cp.toChar().toString()
}

internal fun asciiRow(cp: Int): String =
    cp.toString().padStart(3) + "  " + Integer.toHexString(cp).uppercase().padStart(2, '0') + "   " +
        Integer.toOctalString(cp).padStart(3, '0') + "  " + Integer.toBinaryString(cp).padStart(7, '0') + "  " + asciiName(cp)

private val INVISIBLE_LETTERS = setOf(0x034F, 0x115F, 0x1160, 0x17B4, 0x17B5, 0x2800, 0x3164, 0xFFA0)

private fun isVariationSelector(cp: Int) = cp in 0xFE00..0xFE0F || cp in 0xE0100..0xE01EF || cp in 0x180B..0x180D || cp == 0x180F

/**
 * True for characters that show nothing or change the direction: format (zero-width, bidi), separator and control
 * characters other than tab and newlines, variation selectors and blank letters. See [suspiciousFlags] for their context.
 */
internal fun isInvisibleOrBidi(cp: Int): Boolean = when (Character.getType(cp)) {
    Character.FORMAT.toInt(), Character.LINE_SEPARATOR.toInt(), Character.PARAGRAPH_SEPARATOR.toInt() -> true
    Character.SPACE_SEPARATOR.toInt() -> cp != 0x20
    Character.CONTROL.toInt() -> cp != 0x09 && cp != 0x0A && cp != 0x0D
    else -> cp in INVISIBLE_LETTERS || isVariationSelector(cp)
}

/** Scripts whose spelling needs ZWJ and ZWNJ. */
private val JOINER_SCRIPTS = setOf(
    Character.UnicodeScript.ARABIC, Character.UnicodeScript.SYRIAC, Character.UnicodeScript.MONGOLIAN, Character.UnicodeScript.DEVANAGARI,
    Character.UnicodeScript.BENGALI, Character.UnicodeScript.GURMUKHI, Character.UnicodeScript.GUJARATI, Character.UnicodeScript.ORIYA,
    Character.UnicodeScript.TAMIL, Character.UnicodeScript.TELUGU, Character.UnicodeScript.KANNADA, Character.UnicodeScript.MALAYALAM,
    Character.UnicodeScript.SINHALA, Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR
)

private fun isMark(cp: Int) = when (Character.getType(cp)) {
    Character.NON_SPACING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt(), Character.ENCLOSING_MARK.toInt() -> true
    else -> false
}

private fun isSymbol(cp: Int) = when (Character.getType(cp)) {
    Character.OTHER_SYMBOL.toInt(), Character.MATH_SYMBOL.toInt() -> true
    else -> false
}

// By range, because emoji newer than the system's Unicode data have no type.
private fun isEmoji(cp: Int) = cp in 0x1F000..0x1FAFF || cp in 0x2190..0x2BFF && isSymbol(cp)

/** Emoji that are punctuation or letters by type: keycaps # and *, double exclamation marks, wavy dash, information sign. */
private val OTHER_EMOJI_BASES = setOf(0x23, 0x2A, 0x203C, 0x2049, 0x2139, 0x3030)

private fun isMongolianLetter(cp: Int) = Character.isLetter(cp) && Character.UnicodeScript.of(cp) == Character.UnicodeScript.MONGOLIAN

/** Whether the variation selector [vs] can follow [base]; everything else is a stray or stacked selector. */
private fun takesSelector(base: Int, vs: Int): Boolean = when (vs) {
    in 0xE0100..0xE01EF -> Character.isIdeographic(base)
    in 0x180B..0x180F -> isMongolianLetter(base)
    else -> isEmoji(base) || isSymbol(base) || Character.isDigit(base) || Character.isIdeographic(base) || base in OTHER_EMOJI_BASES
}

private const val BLACK_FLAG = 0x1F3F4
private const val CANCEL_TAG = 0xE007F

/** Number of tag characters after the black flag at [flag] that spell a region flag (England is "gbeng"), or 0. */
private fun regionTags(cps: IntArray, flag: Int): Int {
    var end = flag + 1
    while (end < cps.size && (cps[end] in 0xE0030..0xE0039 || cps[end] in 0xE0061..0xE007A)) end++
    val letters = end - flag - 1
    return if (letters in 3..6 && cps.getOrNull(end) == CANCEL_TAG) letters + 1 else 0
}

private fun isNeededJoiner(cps: IntArray, i: Int): Boolean {
    val next = cps.getOrNull(i + 1) ?: return false
    var p = i - 1
    if (cps[i] == 0x200D && isEmoji(next)) {
        if (p >= 0 && cps[p] == 0xFE0F) p--
        // A region flag can be joined too; its tags lead back to the flag.
        return p >= 0 && (isEmoji(cps[p]) || cps[p] == CANCEL_TAG)
    }
    // Arabic vowel signs belong to no script of their own; the letter before them decides.
    while (p >= 0 && isMark(cps[p]) && Character.UnicodeScript.of(cps[p]) == Character.UnicodeScript.INHERITED) p--
    fun joins(cp: Int) = (Character.isLetter(cp) || isMark(cp)) && Character.UnicodeScript.of(cp) in JOINER_SCRIPTS
    return p >= 0 && joins(cps[p]) && joins(next)
}

/** The Mongolian vowel separator stands between a letter, which may carry a variation selector, and a final vowel. */
private fun isNeededVowelSeparator(cps: IntArray, i: Int): Boolean {
    val before = if (i > 1 && isVariationSelector(cps[i - 1])) i - 2 else i - 1
    return before >= 0 && i + 1 < cps.size && isMongolianLetter(cps[before]) && isMongolianLetter(cps[i + 1])
}

/** Blank Braille cells next to other Braille are spaces of that text. */
private fun isInBraille(cps: IntArray, i: Int): Boolean {
    var before = i
    while (before >= 0 && cps[before] == 0x2800) before--
    var after = i
    while (after < cps.size && cps[after] == 0x2800) after++
    return cps.getOrNull(before) in 0x2801..0x28FF || cps.getOrNull(after) in 0x2801..0x28FF
}

/** Marks the invisible and direction-changing characters, except where emoji or the spelling of a language need them. */
internal fun suspiciousFlags(cps: IntArray): BooleanArray {
    val flags = BooleanArray(cps.size)
    var i = 0
    while (i < cps.size) {
        val cp = cps[i]
        flags[i] = isInvisibleOrBidi(cp) && !when {
            cp == 0x200C || cp == 0x200D -> isNeededJoiner(cps, i)
            cp == 0x180E -> isNeededVowelSeparator(cps, i)
            cp == 0x2800 -> isInBraille(cps, i)
            isVariationSelector(cp) -> i > 0 && takesSelector(cps[i - 1], cp)
            else -> false
        }
        i += if (cp == BLACK_FLAG) 1 + regionTags(cps, i) else 1
    }
    return flags
}

/** Turns odd spaces into plain spaces and drops the other suspicious characters. */
internal fun removeInvisible(s: String): String {
    val cps = s.codePoints().toArray()
    val flags = suspiciousFlags(cps)
    return buildString {
        cps.forEachIndexed { i, cp ->
            if (!flags[i]) appendCodePoint(cp)
            else if (Character.getType(cp) == Character.SPACE_SEPARATOR.toInt()) append(' ')
        }
    }
}

private fun hexByte(b: Byte) = Integer.toHexString(b.toInt() and 0xFF).uppercase().padStart(2, '0')

private fun constantName(s: String) = s.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

private val UPPER_WORDS = setOf("CJK", "IPA")

/** Block and script constant as a Unicode-style name: BASIC_LATIN is "Basic Latin", CJK stays upper case. */
internal fun titleName(s: String): String = s.split('_').joinToString(" ") { w ->
    when (w) {
        in UPPER_WORDS -> w
        "AND" -> "and"
        else -> w.lowercase().replaceFirstChar { it.uppercase() }
    }
}

/** Scripts that are normally written together, also with Latin (the "highly restrictive" sets of UTS #39). */
private val COMBINED_SCRIPTS = listOf(
    setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA),
    setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.HAN, Character.UnicodeScript.HANGUL),
    setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.HAN, Character.UnicodeScript.BOPOMOFO)
)

internal fun inspect(s: String): Inspection {
    val cps = s.codePoints().toArray()
    val all = LinkedHashSet<Character.UnicodeScript>()
    val word = LinkedHashSet<Character.UnicodeScript>()
    var mixed = emptySet<Character.UnicodeScript>()
    fun endWord() {
        if (mixed.isEmpty() && word.size > 1 && COMBINED_SCRIPTS.none { it.containsAll(word) }) mixed = word.toSet()
        word.clear()
    }
    for (cp in cps) {
        if (Character.isLetter(cp)) {
            val script = Character.UnicodeScript.of(cp)
            if (script != Character.UnicodeScript.COMMON && script != Character.UnicodeScript.INHERITED) { all += script; word += script }
        } else if (!Character.isDigit(cp) && !isMark(cp) && Character.getType(cp) != Character.FORMAT.toInt()) {
            endWord() // digits, marks and hidden characters do not end a word
        }
    }
    endWord()
    return Inspection(cps, suspiciousFlags(cps), all.map { titleName(it.name) }, mixed.map { titleName(it.name) })
}

internal fun codePointInfo(cp: Int, suspicious: Boolean = isInvisibleOrBidi(cp)): CodePointInfo {
    val type = Character.getType(cp)
    val category = CharCategory.entries.firstOrNull { it.value == type }
    val text = String(Character.toChars(cp))
    val utf8 = text.toByteArray(Charsets.UTF_8)
    val hex = Integer.toHexString(cp).uppercase().padStart(4, '0')
    return CodePointInfo(
        glyph = when {
            type == Character.CONTROL.toInt() && cp < 0x20 -> String(Character.toChars(0x2400 + cp)) // Control Pictures block
            isInvisibleOrBidi(cp) -> "·"
            type == Character.NON_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt() -> String(Character.toChars(0x25CC)) + text
            else -> text
        },
        hex = "U+$hex",
        name = Character.getName(cp),
        category = if (category == null) "" else "${category.code} ${constantName(category.name)}",
        block = Character.UnicodeBlock.of(cp)?.let { titleName(it.toString()) },
        utf8 = utf8.joinToString(" ") { hexByte(it) },
        utf16 = text.map { Integer.toHexString(it.code).uppercase().padStart(4, '0') }.joinToString(" "),
        escapes = text.map { "\\u" + Integer.toHexString(it.code).uppercase().padStart(4, '0') }.joinToString("") +
            " · \\u{$hex} · &#x$hex; · " + utf8.joinToString("") { "%" + hexByte(it) },
        suspicious = suspicious
    )
}

internal fun normalizationRows(s: String, strings: Strings): List<Pair<String, String>> =
    listOf(Normalizer.Form.NFC, Normalizer.Form.NFD, Normalizer.Form.NFKC, Normalizer.Form.NFKD).map { form ->
        val out = Normalizer.normalize(s, form)
        val cps = out.codePointCount(0, out.length)
        val label = if (out == s) R.plurals.unicode_inspector_form_same else R.plurals.unicode_inspector_form_differs
        strings.plural(label, cps, form.name, cps) to out
    }
