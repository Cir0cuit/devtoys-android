package com.cir0cuit.devtoys.tools.text

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import com.cir0cuit.devtoys.core.ui.R as UiR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

private val english = EnglishStrings(R.string::class.java, R.plurals::class.java, UiR.string::class.java, UiR.plurals::class.java)

class StringEscapeTest {
    private val sample = "Say \"hi\"\n\tto caf" + Char(0xE9) + " \\ $5 'quoted' " + String(Character.toChars(0x1F600)) + Char(1)

    @Test fun roundTripsEveryFormat() {
        EscapeFormat.entries.forEach { f ->
            assertEquals(english.of(f.label), sample, unescapeString(escapeString(sample, f), f))
        }
    }

    @Test fun jsonEscapes() {
        assertEquals("a\\\"b\\\\c\\nd\\u0001", escapeString("a\"b\\c\nd" + Char(1), EscapeFormat.JSON))
    }

    @Test fun kotlinEscapesDollar() {
        assertEquals("\\\$x", escapeString("\$x", EscapeFormat.KOTLIN))
        assertEquals("\$x", escapeString("\$x", EscapeFormat.JAVA))
    }

    @Test fun sqlShellCsv() {
        assertEquals("it''s", escapeString("it's", EscapeFormat.SQL))
        assertEquals("'it'\\''s'", escapeString("it's", EscapeFormat.SHELL))
        assertEquals("\"a \"\"b\"\"\"", escapeString("a \"b\"", EscapeFormat.CSV))
        assertEquals("a b\$c", unescapeString("\"a b\\\$c\"", EscapeFormat.SHELL))
    }

    @Test fun regexEscape() {
        assertEquals("a\\.b\\*\\(c\\)", escapeString("a.b*(c)", EscapeFormat.REGEX))
    }

    @Test fun unicodeEscapes() {
        val smile = String(Character.toChars(0x1F600))
        assertEquals("\\uD83D\\uDE00", escapeString(smile, EscapeFormat.UNICODE))
        assertEquals("\\u{1F600}", escapeString(smile, EscapeFormat.UNICODE_BRACES))
        assertEquals(smile + "x", unescapeString("\\u{1F600}x", EscapeFormat.JAVASCRIPT))
        assertEquals("A", unescapeString("\\x41", EscapeFormat.PYTHON))
    }

    @Test fun invalidEscapeReportsPosition() {
        try {
            unescapeString("ab\\q", EscapeFormat.JSON)
            fail()
        } catch (e: IllegalArgumentException) {
            assertEquals("Unknown escape \\q at position 3. Write a literal backslash as \\\\.", english.of(e))
        }
        assertFails { unescapeString("\\u12", EscapeFormat.JAVA) }
        assertFails { unescapeString("abc\\", EscapeFormat.JAVA) }
        assertFails { unescapeString("\"a\"b\"", EscapeFormat.CSV) }
    }

    @Test fun errorTexts() {
        fun error(s: String, format: EscapeFormat) = english.of(runCatching { unescapeString(s, format) }.exceptionOrNull())
        assertEquals("Invalid escape at position 1: expected 4 hex digits. Write a literal backslash as \\\\.", error("\\u12", EscapeFormat.JAVA))
        val oneDigit = error("\\u{g}", EscapeFormat.JAVA)!!
        assertTrue(oneDigit, oneDigit.endsWith(": expected 1 hex digit. Write a literal backslash as \\\\."))
        assertEquals("Lone backslash at position 4. Write a literal backslash as \\\\.", error("abc\\", EscapeFormat.JAVA))
        assertEquals("Invalid \\u{…} escape at position 1. Use 1 to 6 hex digits between the braces.", error("\\u{}", EscapeFormat.JAVA))
        assertEquals("Code point at position 1 is above U+10FFFF. Use at most 6 hex digits up to 10FFFF.", error("\\u{110000}", EscapeFormat.UNICODE))
        assertEquals("Unclosed single quote at position 1. Add the closing '.", error("'a", EscapeFormat.SHELL))
        assertEquals("Unclosed double quote. Add the closing \".", error("\"a", EscapeFormat.SHELL))
        assertEquals("The field starts with a quote but does not end with one. Add the closing \".", error("\"a", EscapeFormat.CSV))
        assertEquals("Unpaired quote inside the field. Double every quote inside a quoted field (\"\").", error("\"a\"b\"", EscapeFormat.CSV))
    }

    @Test fun octalEscapes() {
        val esc = Char(27).toString()
        listOf(EscapeFormat.JAVA, EscapeFormat.PYTHON, EscapeFormat.JAVASCRIPT).forEach { f ->
            assertEquals(esc + "[31mred", unescapeString("\\033[31mred", f))
            assertEquals("A", unescapeString("\\101", f))
            assertEquals(Char(0) + "x", unescapeString("\\0x", f))
        }
        // JLS 3.10.7: three digits only when the first is 0 to 3.
        assertEquals("'7", unescapeString("\\477", EscapeFormat.JAVA))
        assertEquals(Char(0xFF).toString(), unescapeString("\\377", EscapeFormat.JAVA))
        assertEquals(Char(0) + "33", unescapeString("\\033", EscapeFormat.KOTLIN))
        assertFails { unescapeString("\\101", EscapeFormat.JSON) }
    }

    @Test fun shellLineContinuationAndTrailingBackslash() {
        assertEquals("abcdef", unescapeString("abc\\\ndef", EscapeFormat.SHELL))
        assertEquals("abcdef", unescapeString("\"abc\\\ndef\"", EscapeFormat.SHELL))
        assertEquals("abc\\\ndef", unescapeString("'abc\\\ndef'", EscapeFormat.SHELL))
        assertEquals("a ", unescapeString("a\\ ", EscapeFormat.SHELL))
        assertEquals("a\\", unescapeString("a\\\\ ", EscapeFormat.SHELL))
        assertEquals("abc", unescapeString(" 'abc' ", EscapeFormat.SHELL))
        assertFails { unescapeString("a\\", EscapeFormat.SHELL) }
    }

    private fun assertFails(block: () -> Unit) {
        try { block(); fail() } catch (e: IllegalArgumentException) {}
    }
}

class TextStatsTest {
    @Test fun countsBasics() {
        val s = computeTextStats("Hello world. Hello again!\r\nSecond line\r\n")
        assertEquals(6, s.words)
        assertEquals(2, s.lines)
        assertEquals("CRLF", english.of(s.lineEndings))
        assertEquals("hello" to 2, s.topWords.first())
        assertEquals(25, s.longestLine)
    }

    @Test fun graphemesAndBytes() {
        val s = computeTextStats("e" + Char(0x301) + String(Character.toChars(0x1F600)))
        assertEquals(4, s.chars)
        assertEquals(3, s.codePoints)
        assertEquals(2, s.graphemes)
        assertEquals(1 + 2 + 4, s.utf8Bytes)
        assertNull(s.latin1Bytes)
        assertEquals(1, computeTextStats("caf" + Char(0xE9)).words)
        assertEquals(4, computeTextStats("caf" + Char(0xE9)).latin1Bytes)
    }

    @Test fun lettersOutsideTheBasicPlane() {
        val styled = listOf(0x1D4D7, 0x1D4EE).joinToString("") { String(Character.toChars(it)) } // mathematical script "He"
        assertEquals(2, computeTextStats("$styled $styled").words)
        assertEquals(2, computeTextStats("\uD83D\uDE00\uD83D\uDE00\na").longestLine)
    }

    @Test fun wrappedLinesAreOneSentence() {
        assertEquals(1, computeTextStats("This is a hard\nwrapped sentence.").sentences)
        assertEquals(1, computeTextStats("This is a hard\r\nwrapped sentence.").sentences)
        assertEquals(2, computeTextStats("First sentence.\nSecond sentence.").sentences)
    }

    @Test fun emptyAndMixed() {
        val empty = computeTextStats("")
        assertEquals(0, empty.lines)
        assertEquals("None", english.of(empty.lineEndings))
        assertEquals("Mixed (1 LF, 1 CRLF)", english.of(computeTextStats("a\nb\r\nc").lineEndings))
    }

    @Test fun rowsForTheScreen() {
        val rows = statRows(computeTextStats("Hello world\n\n€"), english).toMap()
        assertEquals("3 (2 not blank)", rows["Lines"])
        assertEquals("11 characters", rows["Longest line"])
        assertEquals("LF", rows["Line endings"])
        assertEquals("UTF-8 16 · UTF-16 28 · Latin-1 not encodable", rows["Bytes"])
        assertEquals("under 1 min", rows["Reading time"])
        assertEquals("0 min", statRows(computeTextStats(""), english).toMap()["Reading time"])
    }
}

class UnicodeInspectorTest {
    @Test fun codePointDetails() {
        val info = codePointInfo(0x1F600)
        assertEquals("U+1F600", info.hex)
        assertEquals("GRINNING FACE", info.name)
        assertEquals("F0 9F 98 80", info.utf8)
        assertEquals("D83D DE00", info.utf16)
        assertTrue(info.escapes.contains("%F0%9F%98%80"))
        assertTrue(codePointInfo('A'.code).category.startsWith("Lu"))
    }

    @Test fun flagsInvisibleAndBidi() {
        listOf(0x200B, 0x200D, 0xFEFF, 0xA0, 0xAD, 0x202E, 0x2066, 0x2028, 0x0).forEach { assertTrue(Integer.toHexString(it), isInvisibleOrBidi(it)) }
        listOf('a'.code, ' '.code, '\n'.code, '\t'.code, 0x1F600).forEach { assertFalse(Integer.toHexString(it), isInvisibleOrBidi(it)) }
    }

    @Test fun cleansAndDetectsMixedScripts() {
        val s = "pay" + Char(0x200B) + "pal" + Char(0xA0) + Char(0x0430) + "pple" + Char(0x202E)
        assertEquals("paypal " + Char(0x0430) + "pple", removeInvisible(s))
        val inspection = inspect(s)
        assertEquals(3, inspection.suspiciousCount)
        assertEquals(listOf("Latin", "Cyrillic"), inspection.scripts)
    }

    private fun text(vararg cps: Int) = String(cps, 0, cps.size)
    private fun flagged(vararg cps: Int) = suspiciousFlags(cps).count { it }

    @Test fun flagsHiddenVariationSelectorsAndBlanks() {
        assertEquals(2, flagged('a'.code, 0xE0100, 0xE01EF))
        assertEquals(1, flagged('a'.code, 0x034F, 'b'.code))
        assertEquals(1, flagged('a'.code, 0x2800, 'b'.code))
        assertEquals(1, flagged('a'.code, 0xFE0F))
        assertEquals(1, flagged(0x2764, 0xFE0F, 0xFE0F))
        assertEquals("ab", removeInvisible(text('a'.code, 0xE0100, 0xE0101, 'b'.code)))
    }

    @Test fun keepsSelectorsWhereTheyBelong() {
        assertEquals(0, flagged(0x2764, 0xFE0F)) // red heart
        assertEquals(0, flagged('1'.code, 0xFE0F, 0x20E3)) // keycap
        assertEquals(0, flagged(0x845B, 0xE0100)) // Japanese name variant
        assertEquals(0, flagged(0x182D, 0x180B)) // Mongolian letter
        assertEquals(0, flagged(0x2813, 0x2800, 0x2801)) // Braille words
    }

    @Test fun keepsJoinersThatEmojiAndLanguagesNeed() {
        val family = intArrayOf(0x1F468, 0x200D, 0x1F469, 0x200D, 0x1F467)
        assertEquals(1, flagged(*family, 0x200B))
        assertEquals(text(*family), removeInvisible(text(*family, 0x200B)))
        assertEquals(0, flagged(0x1F3C3, 0x1F3FD, 0x200D, 0x2640, 0xFE0F)) // woman running, medium skin
        assertEquals(0, flagged(0x1F441, 0xFE0F, 0x200D, 0x1F5E8, 0xFE0F)) // eye in speech bubble
        assertEquals(0, flagged(0x0645, 0x06CC, 0x200C, 0x062E, 0x0648, 0x0627, 0x0647, 0x0645)) // Persian "mikhaham"
        assertEquals(0, flagged(0x0915, 0x094D, 0x200D, 0x0937)) // Devanagari half form
        assertEquals(1, flagged('a'.code, 0x200D, 'b'.code))
        assertEquals(1, flagged('a'.code, 0x200C, 'b'.code))
    }

    @Test fun keepsTheVowelSeparatorOnlyInsideMongolianWords() {
        assertEquals(0, flagged(0x182A, 0x180E, 0x1820)) // Unicode core specification, Mongolian: separates the final a or e
        assertEquals(0, flagged(0x182D, 0x180B, 0x180E, 0x1820))
        assertEquals(1, flagged('a'.code, 0x180E, 'b'.code))
        assertEquals(1, flagged(0x182A, 0x180E))
        assertEquals(1, flagged(0x180E, 0x1820))
    }

    @Test fun keepsRegionFlagsButNotHiddenTagText() {
        val england = intArrayOf(0x1F3F4, 0xE0067, 0xE0062, 0xE0065, 0xE006E, 0xE0067, 0xE007F)
        assertEquals(0, flagged(*england))
        assertEquals(6, flagged(*england.copyOf(6), 0xE0061)) // no cancel tag
        assertEquals(9, flagged(0x1F3F4, *IntArray(8) { 0xE0061 }, 0xE007F)) // too long
        assertEquals(1, flagged('a'.code, 0xE0061))
    }

    @Test fun mixedScriptsAreJudgedPerWord() {
        val cyrillicA = Char(0x0430)
        assertTrue(inspect("日本語のテキスト").mixedScripts.isEmpty())
        assertTrue(inspect("Tシャツ").mixedScripts.isEmpty())
        val separate = inspect("hello Москва")
        assertTrue(separate.mixedScripts.isEmpty())
        assertEquals(listOf("Latin", "Cyrillic"), separate.scripts)
        assertEquals(listOf("Cyrillic", "Latin"), inspect("an ${cyrillicA}pple").mixedScripts)
        assertEquals(listOf("Latin", "Cyrillic"), inspect("p" + Char(0x200B) + cyrillicA).mixedScripts)
    }

    @Test fun asciiTable() {
        assertEquals("NUL", asciiName(0))
        assertEquals("ESC", asciiName(27))
        assertEquals("SP", asciiName(32))
        assertEquals("DEL", asciiName(127))
        assertEquals(" 65  41   101  1000001  A", asciiRow(65))
    }

    @Test fun normalization() {
        val rows = normalizationRows("e" + Char(0x301), english)
        assertEquals(Char(0xE9).toString(), rows[0].second)
        assertTrue(rows[1].first.contains("same as input"))
    }
}

class ListCompareTest {
    @Test fun setOperations() {
        val r = compareLists("b\na\nc\na\n", " A\nd\nc", ignoreCase = true, trim = true, skipEmpty = true)
        assertEquals(listOf("a", "c"), r.both)
        assertEquals(listOf("b"), r.onlyA)
        assertEquals(listOf("d"), r.onlyB)
        assertEquals(listOf("b", "a", "c", "d"), r.union)
        assertEquals(listOf("b", "d"), r.eitherNotBoth)
    }

    @Test fun caseAndWhitespaceMatterWhenOff() {
        val r = compareLists("a\n", "A\n a", ignoreCase = false, trim = false, skipEmpty = false)
        assertEquals(listOf("a", ""), r.onlyA)
        assertEquals(listOf("A", " a"), r.onlyB)
    }
}

class FindReplaceTest {
    @Test fun literalReplaceIgnoresRegexSyntax() {
        val r = findAndReplace("a.b a.b axb", "a.b", "\$1", ReplaceOptions())
        assertEquals("\$1 \$1 axb", r.text)
        assertEquals(2, r.count)
        assertEquals(listOf(0..1, 3..4), r.highlights)
    }

    @Test fun regexBackreferencesAndNamedGroups() {
        assertEquals("[2023] [2024]", findAndReplace("2023 2024", "(\\d+)", "[$1]", ReplaceOptions(regex = true)).text)
        assertEquals("b-a", findAndReplace("a-b", "(?<x>a)-(?<y>b)", "\${y}-\${x}", ReplaceOptions(regex = true)).text)
    }

    @Test fun wholeWordAndIgnoreCase() {
        val r = findAndReplace("Cat concat cat", "cat", "dog", ReplaceOptions(ignoreCase = true, wholeWord = true))
        assertEquals("dog concat dog", r.text)
    }

    @Test fun deletionHasNoHighlights() {
        val r = findAndReplace("aXbX", "X", "", ReplaceOptions())
        assertEquals("ab", r.text)
        assertEquals(2, r.count)
        assertTrue(r.highlights.isEmpty())
    }

    @Test fun replacementEscapes() {
        val regex = ReplaceOptions(regex = true)
        assertEquals("a\nb", findAndReplace("a,b", ",", "\\n", regex).text)
        assertEquals("a\tb", findAndReplace("a,b", ",", "\\t", regex).text)
        assertEquals("a\\nb", findAndReplace("a,b", ",", "\\\\n", regex).text)
        assertEquals("a\$b", findAndReplace("a,b", ",", "\\$", regex).text)
        assertEquals("a\\nb", findAndReplace("a,b", ",", "\\n", ReplaceOptions()).text)
    }

    @Test fun wholeWordErrorsReferToTheTypedPattern() {
        val plain = findAndReplace("abc", "(a", "", ReplaceOptions(regex = true)).error
        assertEquals(plain, findAndReplace("abc", "(a", "", ReplaceOptions(regex = true, wholeWord = true)).error)
        assertNotNull(findAndReplace("ab", "a)(b", "", ReplaceOptions(regex = true, wholeWord = true)).error)
    }

    @Test fun deepRecursionIsAnErrorNotACrash() {
        assertEquals(DEEP_REGEX, findAndReplace("a\n".repeat(200_000), "(.|\\n)*x", "", ReplaceOptions(regex = true)).error)
    }

    @Test fun longTextWithoutAFurtherMatchIsNotAnError() {
        val regex = ReplaceOptions(regex = true)
        val long = "a".repeat(20_000)
        assertEquals(ReplaceResult(long, 0, emptyList()), findAndReplace(long, "b", "", regex))
        assertEquals(ReplaceResult("c$long", 1, listOf(0..0)), findAndReplace("b$long", "^b", "c", regex))
        assertEquals(20_001, findAndReplace(long, "x*", "-", regex).count)
        assertEquals(ReplaceResult(long, 0, emptyList()), findAndReplace(long, "\\Qb", "", regex))
        assertEquals(long, applyLineOperation("$long\nb", "Filter", LineOptions("b", regex = true, invert = true)))
        assertEquals("b\n$long", applyLineOperation("b,$long", "Split", LineOptions(delimiter = "[,;]", regex = true)))
    }

    @Test fun errors() {
        assertNotNull(findAndReplace("abc", "(a", "", ReplaceOptions(regex = true)).error)
        assertNotNull(findAndReplace("abc", "(a)", "$2", ReplaceOptions(regex = true)).error)
        assertNull(findAndReplace("abc", "", "x", ReplaceOptions()).error)
    }

    @Test fun invalidReplacementIsReportedWithoutAMatch() {
        val regex = ReplaceOptions(regex = true)
        assertNotNull(findAndReplace("xyz", "a", "a $", regex).error)
        assertNotNull(findAndReplace("xyz", "(a)", "$2", regex).error)
        assertNotNull(findAndReplace("", "(?<n>a)", "\${m}", regex).error)
        val ok = findAndReplace("xyz", "(a)", "[$1]", regex)
        assertNull(ok.error)
        assertEquals("xyz", ok.text)
        assertEquals(0, ok.count)
        assertNull(findAndReplace("xyz", "a", "a $", ReplaceOptions()).error)
    }
}

class TextToolFixesTest {
    @Test fun topWordsAlignCounts() {
        assertEquals("hello  2\ncafé   1", topWordsText(listOf("hello" to 2, "café" to 1)))
    }

    @Test fun blockAndScriptNamesKeepTitleCase() {
        assertEquals("Basic Latin", titleName(Character.UnicodeBlock.of('a'.code).toString()))
        assertEquals("General Punctuation", titleName(Character.UnicodeBlock.of(0x200B).toString()))
        assertEquals("CJK Unified Ideographs", titleName("CJK_UNIFIED_IDEOGRAPHS"))
        assertEquals("Halfwidth and Fullwidth Forms", titleName("HALFWIDTH_AND_FULLWIDTH_FORMS"))
        assertEquals("Old Italic", titleName(Character.UnicodeScript.OLD_ITALIC.name))
    }

    @Test fun replacementHintKeepsDoubleBackslashTogether() {
        val error = english.of(findAndReplace("abc", "b", "a $", ReplaceOptions(regex = true)).error)!!
        assertTrue(error, error.endsWith("\\" + Char(0x2060) + "\\."))
    }

    @Test fun lineOutputTitleHasNoCountOnError() {
        assertEquals("Output", outputTitle(computeLines("a\nb", "Filter", LineOptions(pattern = "a(", regex = true)), english))
        assertEquals("Output, 1 of 2 lines", outputTitle(computeLines("a\nb", "Filter", LineOptions(pattern = "a")), english))
    }
}

class RegexRunnerTest {
    private fun endless(release: CountDownLatch): () -> Int = { release.await(); 0 }

    private fun slow(block: suspend () -> Unit) = runBlocking {
        try { block(); fail("no timeout") } catch (e: SlowRegexException) {}
    }

    @Test fun returnsResultsAndErrors() = runBlocking {
        val runner = RegexRunner()
        assertEquals(5, runner.run { 5 })
        try {
            runner.run { throw IllegalStateException("x") }
            fail()
        } catch (e: IllegalStateException) {
            assertEquals("x", e.message)
        }
    }

    @Test fun refusesNewMatchesOnlyWhileTooManyAreStuck() {
        val runner = RegexRunner(maxStuck = 2)
        val release = CountDownLatch(1)
        slow { runner.run(50, endless(release)) }
        assertEquals(1, runBlocking { runner.run { 1 } })
        slow { runner.run(50, endless(release)) }
        slow { runner.run { 1 } }
        release.countDown()
        val deadline = System.nanoTime() + 5_000_000_000
        while (true) {
            try {
                assertEquals(1, runBlocking { runner.run { 1 } })
                break
            } catch (e: SlowRegexException) {
                assertTrue("still refused", System.nanoTime() < deadline)
                Thread.sleep(10)
            }
        }
    }

    @Test fun aCancelledMatchBlocksTheNextUntilItTimesOut() = runBlocking {
        val runner = RegexRunner()
        val release = CountDownLatch(1)
        val running = AtomicInteger()
        val first = launch(Dispatchers.Default) { runner.run(300) { running.incrementAndGet(); release.await() } }
        while (running.get() == 0) delay(5)
        first.cancel()
        val start = System.nanoTime()
        assertEquals(1, runner.run { 1 })
        assertTrue((System.nanoTime() - start) / 1_000_000 >= 100)
        release.countDown()
    }
}
