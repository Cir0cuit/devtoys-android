package com.cir0cuit.devtoys.tools.text

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import com.cir0cuit.devtoys.core.ui.R as UiR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class CaseConverterTest {

    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java, UiR.string::class.java, UiR.plurals::class.java)

    private fun convert(case: String, s: String) = caseConversions().first { english.of(it.first) == case }.second(s)

    @Test
    fun identifierCasesSplitMixedInput() {
        val input = "parseHTTPServer response_code-2"
        assertEquals("parseHttpServerResponseCode2", convert("camelCase", input))
        assertEquals("ParseHttpServerResponseCode2", convert("PascalCase", input))
        assertEquals("parse_http_server_response_code_2", convert("snake_case", input))
        assertEquals("parse-http-server-response-code-2", convert("kebab-case", input))
        assertEquals("PARSE_HTTP_SERVER_RESPONSE_CODE_2", convert("CONSTANT_CASE", input))
    }

    @Test
    fun identifierCasesKeepLines() {
        assertEquals("fooBar\nbazQux", convert("camelCase", "foo bar\nBaz qux"))
    }

    @Test
    fun titleAndSentenceCase() {
        assertEquals("Don't Stop Me Now", convert("Title case", "don't STOP me now"))
        assertEquals("Hello world. Bye now!", convert("Sentence case", "HELLO WORLD. bye NOW!"))
    }

    @Test
    fun moreIdentifierCases() {
        val input = "content type v2"
        assertEquals("Content-Type-V2", convert("Train-Case", input))
        assertEquals("CONTENT-TYPE-V2", convert("COBOL-CASE", input))
        assertEquals("content.type.v2", convert("dot.case", input))
        assertEquals("content/type/v2", convert("path/case", input))
        assertEquals("contenttypev2", convert("flatcase", input))
        assertEquals("CONTENTTYPEV2", convert("UPPERFLATCASE", input))
    }

    @Test
    fun swapAndAlternatingCase() {
        assertEquals("hELLO wORLD 1", convert("Swap case", "Hello World 1"))
        assertEquals("aBc-D", convert("Alternating case", "abc-d"))
    }

    @Test
    fun slugAndAsciiFold() {
        assertEquals("zazolc-gesla-jazn-strasse-aero", slugify("  Zażółć gęślą jaźń -- Straße, Ærø! "))
        assertEquals("Creme brulee, Lodz, Malmo", asciiFold("Crème brûlée, Łódź, Malmö"))
        assertEquals("a-b\nc", convert("Slug", "A B\nc"))
    }

    @Test
    fun identifierCasesIgnoreTurkishDefaultLocale() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("USER_ID", convert("CONSTANT_CASE", "user id"))
            assertEquals("ID", convert("Uppercase", "id"))
            assertEquals("İD", caseConversions(Locale.forLanguageTag("tr-TR")).first { english.of(it.first) == "Uppercase" }.second("id"))
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun detectsCase() {
        assertEquals("camelCase", english.of(detectCase("parseHttpServer")))
        assertEquals("PascalCase", english.of(detectCase("ParseHttp")))
        assertEquals("snake_case", english.of(detectCase("user_id")))
        assertEquals("CONSTANT_CASE", english.of(detectCase("MAX_SIZE")))
        assertEquals("kebab-case", english.of(detectCase("my-value")))
        assertEquals("Train-Case", english.of(detectCase("Content-Type")))
        assertEquals("dot.case", english.of(detectCase("com.example.app")))
        assertEquals("Uppercase", english.of(detectCase("HELLO WORLD")))
        assertEquals("Lowercase", english.of(detectCase("hello world")))
        assertEquals("Title case", english.of(detectCase("Hello World")))
        assertEquals("Sentence case", english.of(detectCase("Hello world. Bye now")))
        assertNull(detectCase("   "))
    }

    @Test
    fun titleCaseHandlesApostrophesAndCombiningMarks() {
        assertEquals("Don’t Stop", convert("Title case", "don’t stop"))
        assertEquals("'Hello' World", convert("Title case", "'hello' world"))
        assertEquals("Re\u0301sume\u0301's", convert("Title case", "re\u0301sume\u0301's"))
    }

    @Test
    fun identifierCasesKeepCombiningMarks() {
        assertEquals("r\u00E9sum\u00E9_file", convert("snake_case", "re\u0301sume\u0301 file"))
        assertEquals("हिन्दी_पाठ", convert("snake_case", "हिन्दी पाठ"))
        // x with a tilde has no composed form, so the mark stays separate.
        assertEquals("ax\u0303_b", convert("snake_case", "ax\u0303B"))
        assertEquals("ax\u0303_bcd", convert("snake_case", "AX\u0303 bcd"))
    }

    @Test
    fun sentenceCaseStartsAfterQuotesBlankLinesAndListMarkers() {
        assertEquals("  Hello world", convert("Sentence case", "  HELLO WORLD"))
        assertEquals("\"Hello\" he said", convert("Sentence case", "\"HELLO\" HE SAID"))
        assertEquals("He said \"stop.\" Then left", convert("Sentence case", "he said \"stop.\" then left"))
        assertEquals("\"Stop!\" he said.", convert("Sentence case", "\"STOP!\" HE SAID."))
        assertEquals("He asked (why?) and left", convert("Sentence case", "he asked (why?) and left"))
        assertEquals("- First item\n- Second item\n1) Third\n2. Fourth", convert("Sentence case", "- FIRST ITEM\n- SECOND ITEM\n1) THIRD\n2. FOURTH"))
        assertEquals("Heading\n\nText", convert("Sentence case", "HEADING\n\nTEXT"))
        assertEquals("This is wrapped\nprose here", convert("Sentence case", "this is wrapped\nprose here"))
        assertEquals("Version 3.5b is out", convert("Sentence case", "version 3.5b is out"))
    }
}
