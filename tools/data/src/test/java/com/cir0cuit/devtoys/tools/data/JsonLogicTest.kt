package com.cir0cuit.devtoys.tools.data

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.yaml.snakeyaml.Yaml

class JsonLogicTest {
    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java, UiR.string::class.java, UiR.plurals::class.java)

    private fun errorOf(block: () -> Unit): Throwable {
        try { block() } catch (e: Throwable) { return e }
        fail("expected an exception")
        throw AssertionError()
    }

    @Test
    fun sortKeysAndTabIndent() {
        val out = formatJson(parseJson("{\"b\":1,\"a\":{\"d\":2,\"c\":3}}"), JsonIndent.TAB, sort = true)
        assertEquals("{\n\t\"a\": {\n\t\t\"c\": 3,\n\t\t\"d\": 2\n\t},\n\t\"b\": 1\n}", out)
        assertEquals("{\"a\":[1,2.50]}", formatJson(parseJson("{ \"a\" : [ 1, 2.50 ] }"), JsonIndent.MINIFY))
    }

    @Test
    fun lenientAcceptsCommentsAndSingleQuotes() {
        val input = "{\n  // comment\n  'a': 'x', b: 1\n}"
        assertEquals("{\"a\":\"x\",\"b\":1}", formatJson(parseJson(input, lenient = true), JsonIndent.MINIFY))
        val msg = english.of(describeJsonError(errorOf { parseJson(input) }))!!
        assertTrue(msg, msg.startsWith("Line 2, column "))
    }

    @Test
    fun errorsNameLineAndColumn() {
        val msg = english.of(describeJsonError(errorOf { parseJson("{\n\"a\":\n}") }))!!
        assertTrue(msg, msg.startsWith("Line 3, column "))
        assertFalse(msg, msg.contains("http"))
        val trailing = english.of(describeJsonError(errorOf { parseJson("{} []", lenient = true) }))!!
        assertTrue(trailing, trailing.startsWith("Line 1, column ") && trailing.contains("Unexpected content"))
        val strictTrailing = english.of(runCatching { runJsonTool("{} x", JsonMode.FORMAT, JsonIndent.TWO, false, false) }.exceptionOrNull())!!
        assertTrue(strictTrailing, strictTrailing.startsWith("Line 1, column ") && !strictTrailing.contains("Lenient"))
    }

    @Test
    fun errorColumnPointsAtTheRejectedCharacter() {
        fun at(input: String) = english.of(describeJsonError(errorOf { parseJson(input) }, input))!!.substringBefore(":")
        assertEquals("Line 2, column 1", at("{\nx"))           // unquoted key, read before it is rejected
        assertEquals("Line 2, column 1", at("[1,\nx]"))        // unquoted value, reported where it starts
        assertEquals("Line 2, column 3", at("{\"a\":1\n  x}")) // unterminated object
        assertEquals("Line 1, column 4", at("{} x"))           // trailing content
        assertEquals("Line 1, column 6", at("{\"a\":tru}"))
        assertEquals("Line 1, column 2", at("{'a':1}"))
    }

    @Test
    fun parserReasonsAreTranslatable() {
        val reasons = mapOf(
            "[1" to "End of input",
            "[1 2]" to "Unterminated array",
            "{\"a\":1 2}" to "Unterminated object",
            "{\"a\" 1}" to "Expected ':'",
            "\"abc" to "Unterminated string",
            "\"\\q\"" to "Invalid escape sequence",
            "\"\\u00zz\"" to "Malformed Unicode escape \\u00zz",
            "\"\\'\"" to "Invalid escaped character \"'\" in strict mode",
            "\"a\tb\"" to "Unescaped control characters (\\u0000-\\u001F) are not allowed in strict mode"
        )
        for ((input, reason) in reasons) {
            val problem = jsonProblem(errorOf { parseJson(input) }, input)!!
            assertTrue(input, problem.reason is UiText)
            assertEquals(input, reason, english.of(problem.reason as UiText))
        }
    }

    @Test
    fun strayCloserAfterTheValueIsTrailingContent() {
        for (lenient in listOf(true, false)) for ((input, column) in listOf("{\"a\":1}}" to 8, "{\"a\":1}]" to 8, "[1] :" to 5)) {
            val msg = english.of(describeJsonError(errorOf { parseJson(input, lenient) }, input))
            assertEquals("$input lenient=$lenient", "Line 1, column $column: Unexpected content after the JSON value.", msg)
        }
    }

    @Test
    fun escapeAndUnescape() {
        val text = "{\"a\":\"x\"}\n<b>"
        val escaped = escapeJsonString(text)
        assertEquals("\"{\\\"a\\\":\\\"x\\\"}\\n<b>\"", escaped)
        assertEquals(text, unescapeJsonString(escaped))
        assertEquals("a\tb", unescapeJsonString("a\\tb"))
        val (out, tree) = runJsonTool("\"{\\\"a\\\":1}\"", JsonMode.UNESCAPE, JsonIndent.TWO, false, false)
        assertEquals("{\n  \"a\": 1\n}", out)
        assertTrue(tree!!.isJsonObject)
    }

    @Test
    fun jsonPaths() {
        assertEquals("$.ok_1", childPath("$", "ok_1"))
        assertEquals("$['a b']", childPath("$", "a b"))
        assertEquals("$['it\\'s']", childPath("$", "it's"))
        assertEquals("$.a[2]", childPath("$.a", 2))
    }

    @Test
    fun treeRowsFollowExpansion() {
        val root = parseJson("{\"a\":{\"b\":1},\"c\":[1,2]}")
        assertEquals(listOf("$", "$.a", "$.c"), jsonRows(root, { _, d -> d < 1 }, 100).map { it.path })
        val all = jsonRows(root, { _, _ -> true }, 100)
        assertEquals(listOf("$", "$.a", "$.a.b", "$.c", "$.c[0]", "$.c[1]"), all.map { it.path })
        assertEquals("[1]", all.last().label)
        assertEquals("[2]", summarize(all[3].value))
        assertEquals(2, jsonRows(root, { _, _ -> true }, 2).size)
    }

    @Test
    fun yamlMultiDocumentAndExactNumbers() {
        assertEquals("[{\"a\":1},{\"b\":2}]", yamlToJson("a: 1\n---\nb: 2\n", JsonIndent.MINIFY, false))
        assertEquals(
            "{\"a\":\"http://x/y\",\"n\":12345678901234567890,\"d\":0.1}",
            yamlToJson("a: http://x/y\nn: 12345678901234567890\nd: 0.1\n", JsonIndent.MINIFY, false)
        )
        assertEquals("{\"a\":2,\"b\":1}", yamlToJson("b: 1\na: 2\n", JsonIndent.MINIFY, true))
        assertEquals("", yamlToJson("", JsonIndent.MINIFY, false))
    }

    @Test
    fun yamlUsesTheCoreSchema() {
        val yaml = "on: yes\nver: 1.10\nd: 2024-01-01\nn: ~\nzip: 012\noct: 0o17\nhex: 0x1F\nt: True\nf: FALSE\n" +
            "time: 1:30\ninf: -.inf\nbase: &a {x: 1}\nref: *a\nm:\n  <<: *a\n  y: 2\n"
        assertEquals(
            parseJson(
                "{\"on\":\"yes\",\"ver\":1.1,\"d\":\"2024-01-01\",\"n\":null,\"zip\":12,\"oct\":15,\"hex\":31,\"t\":true,\"f\":false," +
                    "\"time\":\"1:30\",\"inf\":\"-Infinity\",\"base\":{\"x\":1},\"ref\":{\"x\":1},\"m\":{\"x\":1,\"y\":2}}"
            ),
            parseJson(yamlToJson(yaml, JsonIndent.MINIFY, false))
        )
        assertEquals("{\"on\":\"off\"}", yamlToJson("on: off\n", JsonIndent.MINIFY, false))
    }

    @Test
    fun jsonToYamlQuotesStringsThatYaml11Or12WouldRetype() {
        val json = "{\"a\":\"0o17\",\"b\":\"on\",\"c\":\"012\",\"d\":\"2024-01-01\",\"e\":\"null\",\"f\":\"1:30\"}"
        val yaml = jsonToYaml(json, 2, false, false)
        assertEquals(parseJson(json), parseJson(yamlToJson(yaml, JsonIndent.MINIFY, false)))
        val yaml11 = Yaml().load<Map<String, Any?>>(yaml)
        assertEquals("on", yaml11["b"])
        assertEquals("2024-01-01", yaml11["d"])
    }

    @Test
    fun treeFollowsSortKeys() {
        val (_, tree) = runJsonTool("{\"b\":1,\"a\":{\"d\":2,\"c\":3}}", JsonMode.FORMAT, JsonIndent.TWO, sort = true, lenient = false)
        assertEquals(listOf("a", "b"), tree!!.asJsonObject.keySet().toList())
        assertEquals(listOf("c", "d"), tree.asJsonObject["a"].asJsonObject.keySet().toList())
    }

    @Test
    fun diffErrorDoesNotMentionLenient() {
        val msg = english.of((errorOf { compareJson("[1]", "[3,1,2],}", false) } as JsonDiffException).text)!!
        assertTrue(msg, msg.startsWith("Changed JSON, line 1, column ") && !msg.contains("Lenient"))
    }

    @Test
    fun yamlErrorsNameLineAndColumn() {
        val msg = english.of(describeYamlError(errorOf { yamlToJson("a: b: c\n", JsonIndent.TWO, false) }))!!
        assertTrue(msg, msg.startsWith("Line "))
    }

    @Test
    fun jsonToYamlIndentAndDocuments() {
        assertEquals("a:\n    b: 1\n", jsonToYaml("{\"a\":{\"b\":1}}", 4, false, false))
        val docs = jsonToYaml("[{\"a\":1},{\"b\":2}]", 2, false, true)
        assertTrue(docs, docs.contains("---"))
        assertEquals(listOf(mapOf("a" to 1), mapOf("b" to 2)), Yaml().loadAll(docs).toList())
        assertEquals("a: 1\nb: 2\n", jsonToYaml("{\"b\":2,\"a\":1}", 2, true, false))
    }

    @Test
    fun structuralDiff() {
        val a = parseJson("{\"name\":\"x\",\"tags\":[\"j\"],\"stars\":42,\"gone\":true,\"v\":1}")
        val b = parseJson("{\"stars\":43,\"v\":1.0,\"name\":\"x\",\"tags\":[\"j\",\"d\"],\"new\":null}")
        val changes = diffJson(a, b, ignoreArrayOrder = false)
        assertEquals(
            "+ $.tags[1]: \"d\"\n~ $.stars: 42 -> 43\n- $.gone: true\n+ $.new: null",
            describeChanges(changes)
        )
        assertEquals("2 added, 1 removed, 1 changed", english.of(changeSummary(changes)))
        assertTrue(diffJson(parseJson("{\"a\":1,\"b\":[2]}"), parseJson("{\"b\":[2],\"a\":1}"), false).isEmpty())
        assertEquals("No differences", english.of(changeSummary(emptyList())))
    }

    @Test
    fun diffArrayOrderAndPrecision() {
        assertTrue(diffJson(parseJson("[1,2,3]"), parseJson("[3,1,2]"), true).isEmpty())
        assertEquals(3, diffJson(parseJson("[1,2,3]"), parseJson("[3,1,2]"), false).size)
        assertEquals("- $[0]: 1\n+ $[1]: 3", describeChanges(diffJson(parseJson("[1,2]"), parseJson("[2,3]"), true)))
        assertEquals(1, diffJson(parseJson("9007199254740993"), parseJson("9007199254740992"), false).size)
        val (summary, _) = compareJson("{\"a\":[{\"x\":1},{\"y\":2}]}", "{\"a\":[{\"y\":2},{\"x\":1.0}]}", true)
        assertEquals("No differences", english.of(summary))
    }

    @Test
    fun yamlWithoutContentIsAnErrorAndNotAnEmptyResult() {
        for (input in listOf("# my config", "%YAML 1.2", "\uFEFF# only a comment\n")) {
            val result = convertYamlToJson(input, JsonIndent.TWO, false)
            assertTrue(input, english.of(result.error)!!.contains("no content") && result.text.isEmpty())
        }
        assertEquals(null, convertYamlToJson(" \n", JsonIndent.TWO, false).error)
        assertEquals("null", yamlToJson("---\n", JsonIndent.TWO, false))
    }

    @Test
    fun yamlDuplicateKeysAreAnError() {
        // YAML 1.2.2 sec 3.2.1.1: mapping keys are unique.
        val error = english.of(convertYamlToJson("a: 1\na: 2", JsonIndent.TWO, false).error)!!
        assertTrue(error, error.contains("Line 2, column 1"))
        assertEquals("{\"b\":{\"x\":1},\"m\":{\"x\":2}}", yamlToJson("b: &b {x: 1}\nm:\n  <<: *b\n  x: 2", JsonIndent.MINIFY, false))
    }

    @Test
    fun yamlDecimalsAndNumericKeysStayExact() {
        assertEquals("{\"3.10\":\"x\",\"3.1\":\"y\",\"1e3\":1}", yamlToJson("3.10: x\n3.1: y\n1e3: 1", JsonIndent.MINIFY, false))
        assertEquals(
            "{\"n\":3.14159265358979323846,\"v\":3.10,\"k\":12345678.9}",
            yamlToJson("n: 3.14159265358979323846\nv: 3.10\nk: 12345678.9", JsonIndent.MINIFY, false)
        )
        val big = parseJson(yamlToJson("m: 1e400", JsonIndent.MINIFY, false)).asJsonObject["m"].asBigDecimal
        assertEquals(0, big.compareTo(java.math.BigDecimal.TEN.pow(400)))
        assertTrue(english.of(convertYamlToJson("m: 1e99999999999", JsonIndent.TWO, false).error)!!.contains("1e99999999999"))
    }

    @Test
    fun yamlNumericKeyDoesNotRetypeItsAnchor() {
        // YAML 1.2.2 sec 7.1: an alias stands for the anchored node, so its type is the same everywhere.
        assertEquals("{\"port\":8080,\"map\":{\"8080\":\"web\"}}", yamlToJson("port: &p 8080\nmap:\n  *p : web", JsonIndent.MINIFY, false))
        assertEquals("{\"3.10\":\"foo\",\"bar\":3.10}", yamlToJson("&x 3.10: foo\nbar: *x", JsonIndent.MINIFY, false))
    }

    @Test
    fun negativeZeroKeepsItsSign() {
        // IEEE 754: -0.0 and 0.0 are different values.
        assertEquals("{\"n\":-0.0,\"p\":0.0}", yamlToJson("n: -0.0\np: 0.0", JsonIndent.MINIFY, false))
        assertEquals("n: -0.0\n", jsonToYaml("{\"n\":-0.0}", 2, false, false))
    }

    @Test
    fun yamlLocalTagsAreKept() {
        val result = convertYamlToJson("a: !Ref Foo\nb: !Sub [x, 1]\nc: !Map {k: v}", JsonIndent.MINIFY, false)
        assertEquals("{\"a\":{\"!Ref\":\"Foo\"},\"b\":{\"!Sub\":[\"x\",1]},\"c\":{\"!Map\":{\"k\":\"v\"}}}", result.text)
        assertTrue(english.of(result.notice)!!.contains("!Ref"))
        assertTrue(convertYamlToJson("a: !!itn 1", JsonIndent.TWO, false).error != null)
    }

    @Test
    fun yamlAliasesWorkInNumbersButCannotExplode() {
        val many = "d: &d {x: 1}\nl:\n" + "  - *d\n".repeat(200)
        assertEquals(200, parseJson(yamlToJson(many, JsonIndent.MINIFY, false)).asJsonObject["l"].asJsonArray.size())
        val nested = "[".repeat(60) + "]".repeat(60)
        assertEquals(nested, yamlToJson(nested, JsonIndent.MINIFY, false))
        val bomb = "a0: &a0 [x,x]\n" + (1..22).joinToString("\n") { "a$it: &a$it [*a${it - 1},*a${it - 1}]" }
        assertTrue(english.of(convertYamlToJson(bomb, JsonIndent.TWO, false).error)!!.contains("too large"))
        val text = "s: &s ${"x".repeat(100_000)}\nl:\n" + "  - *s\n".repeat(200)
        assertTrue(english.of(convertYamlToJson(text, JsonIndent.TWO, false).error)!!.contains("too large"))
    }

    @Test
    fun jsonToYamlEmptyArrayAndLongStrings() {
        assertEquals(emptyList<Any>(), Yaml().load<Any>(jsonToYaml("[]", 2, false, split = true)))
        val long = "word ".repeat(40).trim()
        assertEquals("d: $long\n", jsonToYaml("{\"d\":\"$long\"}", 2, false, false))
    }

    @Test
    fun resultThatStartsWithErrorIsNotAnError() {
        val yaml = convertJsonToYaml("{\"Error\":\"disk full\"}", 2, false, false)
        assertEquals("Error: disk full\n", yaml.text)
        assertEquals(null, yaml.error)
        val plain = jsonResult("Error: disk full", JsonMode.UNESCAPE, JsonIndent.TWO, false, false)
        assertEquals("Error: disk full" to null, plain.text to plain.error)
    }

    @Test
    fun duplicateJsonKeysAreReported() {
        val notice = english.of(jsonNotice("{\"a\":1,\n\"b\":{\"a\":1},\n\"a\":2}"))!!
        assertTrue(notice, notice.contains("\"a\" on line 3"))
        assertEquals(null, jsonNotice("[{\"a\":1},{\"a\":{\"a\":[]}}]"))
        assertTrue(english.of(diffNotice("{\"a\":1,\"a\":2}", "{\"a\":2}"))!!.startsWith("Original JSON: "))
    }

    @Test
    fun lenientDropsTrailingCommasOnly() {
        fun lenient(s: String) = formatJson(parseJson(s, lenient = true), JsonIndent.MINIFY)
        assertEquals("[1,2]", lenient("[1,2,]"))
        assertEquals("{\"a\":[1]}", lenient("{\"a\":[1, // one,\n], /* , */ # x\n}"))
        assertEquals("[\",]\",\"it's,]\"]", lenient("[\",]\",'it\\'s,]',]"))
        assertEquals("[1,null,2]", lenient("[1,,2]"))
        val hint = english.of(jsonResult("{\"a\":1,}", JsonMode.FORMAT, JsonIndent.TWO, false, false).error)!!
        assertTrue(hint, hint.contains("trailing commas"))
    }

    @Test
    fun lenientReportsNumbersThatBecameStrings() {
        for (n in listOf("0xFF", ".5", "+1", "NaN", "-Infinity", "012")) assertTrue(n, jsonNotice("{a: $n}", lenient = true) != null)
        for (n in listOf("foo", "'0xFF'", "-0.5e+3", "true", "10")) assertEquals(n, null, jsonNotice("{a: $n}", lenient = true))
        assertEquals(null, jsonNotice("{0x1: 1}", lenient = true))
    }

    @Test
    fun invalidEscapesAreLocatedInTheInput() {
        fun unescapeError(input: String) = english.of(errorOf { unescapeJsonString(input) })!!
        assertTrue(unescapeError("a\\qb"), unescapeError("a\\qb").startsWith("Line 1, column 3:"))
        assertTrue(unescapeError("\n  a\\qb").startsWith("Line 2, column 5:"))
        assertTrue(unescapeError("  \"a\\qb\"").startsWith("Line 1, column 6:"))
        val input = "{\"a\":\"\\q\"}"
        assertTrue(english.of(describeJsonError(errorOf { parseJson(input) }, input))!!.startsWith("Line 1, column 8:"))
    }

    @Test
    fun deepNestingIsAnErrorAndNotACrash() {
        val deep = "[".repeat(50_000) + "]".repeat(50_000)
        assertEquals(TOO_DEEP, jsonResult(deep, JsonMode.FORMAT, JsonIndent.TWO, false, false).error)
    }

    @Test
    fun diffNamesTheDocumentThatFailed() {
        assertEquals(true, (errorOf { compareJson("{", "{}", false) } as JsonDiffException).inOriginal)
        assertEquals(false, (errorOf { compareJson("{}", "{", false) } as JsonDiffException).inOriginal)
    }
}
