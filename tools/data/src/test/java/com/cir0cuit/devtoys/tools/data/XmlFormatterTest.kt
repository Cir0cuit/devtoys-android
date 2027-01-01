package com.cir0cuit.devtoys.tools.data

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

class XmlFormatterTest {

    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)

    private fun fmt(s: String, indentUnit: String? = "  "): String {
        val result = formatXml(s, indentUnit)
        assertNull(english.of(result.error))
        return result.text.replace("\r\n", "\n")
    }

    /** The error the user sees; there must be no result next to it. */
    private fun errorOf(s: String): String {
        val result = formatXml(s)
        assertEquals("", result.text)
        return english.of(result.error).orEmpty()
    }

    private fun assertXPath(label: String, text: String, result: XPathResult?) {
        assertEquals(label to text, english.of(result?.label) to result?.text)
        assertNull(english.of(result?.error))
    }

    private fun parse(s: String) = DocumentBuilderFactory.newInstance()
        .newDocumentBuilder().parse(InputSource(StringReader(s)))

    @Test
    fun indentsNestedElementsWithTwoSpaces() {
        val out = fmt("<a><b>1</b><c x=\"1\"/></a>")
        assertTrue(out, out.contains("<a>\n  <b>1</b>\n  <c x=\"1\"/>\n</a>"))
    }

    @Test
    fun reformatsAlreadyIndentedInputWithoutBlankLines() {
        val out = fmt("<a>\n\n      <b>t</b>\n\n</a>")
        assertTrue(out, out.contains("<a>\n  <b>t</b>\n</a>"))
        assertFalse(out, out.contains("\n\n"))
    }

    @Test
    fun escapedCharactersStayEscaped() {
        val out = fmt("<a>&lt;&amp;&gt;</a>")
        assertTrue(out, out.contains("<a>&lt;&amp;&gt;</a>"))
    }

    @Test
    fun cdataIsPreserved() {
        val out = fmt("<a><![CDATA[x<y]]></a>")
        assertTrue(out, out.contains("<![CDATA[x<y]]>"))
    }

    @Test
    fun namespacesArePreserved() {
        val out = fmt("<r xmlns=\"urn:a\" xmlns:p=\"urn:p\"><p:c/></r>")
        assertTrue(out, out.contains("xmlns=\"urn:a\""))
        assertTrue(out, out.contains("<p:c/>"))
    }

    @Test
    fun mixedContentTextIsNotAltered() {
        // XML 1.0 sec 2.10: whitespace in mixed content is significant; a pretty printer
        // must not inject indentation into text that sits next to non-whitespace text.
        val out = fmt("<p>Hello <b>world</b> !</p>")
        assertEquals("Hello world !", parse(out).documentElement.textContent)
    }

    @Test
    fun malformedInputReturnsError() {
        assertTrue(errorOf("<a><b/>").startsWith("Couldn't parse the input. "))
        assertTrue(errorOf("not xml").startsWith("Couldn't parse the input. "))
    }

    @Test
    fun internalDtdSubsetIsRejected() {
        assertEquals(
            "Couldn't parse the input. DTD internal subsets are not supported",
            errorOf("<!DOCTYPE a [<!ENTITY x \"y\">]><a>&x;</a>")
        )
    }

    @Test
    fun externalEntityIsRejected() {
        val out = errorOf("<?xml version=\"1.0\"?>\n<!DOCTYPE a [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><a>&xxe;</a>")
        assertTrue(out, out.startsWith("Couldn't parse the input. "))
    }

    @Test
    fun billionLaughsIsRejected() {
        val bomb = "<!DOCTYPE lolz [<!ENTITY lol \"lol\"><!ENTITY lol2 \"&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;\">]><lolz>&lol2;</lolz>"
        assertTrue(errorOf(bomb).startsWith("Couldn't parse the input. "))
    }

    @Test
    fun dtdSubsetDetectionSkipsPrologAndBom() {
        assertTrue(hasInternalDtdSubset("${Char(0xFEFF)}<?xml version=\"1.0\"?>\n<!-- c -->\n<!DOCTYPE a [ ]><a/>"))
        assertTrue(hasInternalDtdSubset("<!DOCTYPE a SYSTEM 'x.dtd' [<!ENTITY e 'v'>]><a/>"))
    }

    @Test
    fun dtdSubsetDetectionIgnoresBracketsInQuotesAndComments() {
        assertFalse(hasInternalDtdSubset("<!DOCTYPE a SYSTEM \"foo[1].dtd\"><a/>"))
        assertFalse(hasInternalDtdSubset("<!DOCTYPE a PUBLIC '-//X[y]//EN' 'z.dtd'><a/>"))
        assertFalse(hasInternalDtdSubset("<!-- [not a subset] --><!DOCTYPE a><a/>"))
        assertFalse(hasInternalDtdSubset("<a>[text]</a>"))
        assertFalse(hasInternalDtdSubset("<a><![CDATA[<!DOCTYPE x [ ]>]]></a>"))
    }

    @Test
    fun doctypeWithoutSubsetIsFormattedWithoutFetchingDtd() {
        val out = fmt("<!DOCTYPE a SYSTEM \"http://invalid.example/foo[1].dtd\"><a><b/></a>")
        assertTrue(out, out.contains("<a>\n  <b/>\n</a>"))
    }

    @Test
    fun doctypeDeclarationIsKeptInOutput() {
        // A formatter must not drop the document type declaration (XML 1.0 sec 2.8).
        val out = fmt("<!DOCTYPE html SYSTEM \"about:legacy-compat\"><html/>")
        assertTrue(out, out.contains("<!DOCTYPE html"))
    }

    @Test
    fun indentsWithFourSpaces() {
        val out = fmt("<a><b>1</b></a>", "    ")
        assertTrue(out, out.contains("<a>\n    <b>1</b>\n</a>"))
    }

    @Test
    fun minifyDropsCommentsAndIndentationButKeepsMixedText() {
        val out = fmt("<a>\n  <!-- c -->\n  <b> x </b>\n  <p>Hi <i>u</i> !</p>\n</a>", null)
        assertTrue(out, out.endsWith("?><a><b> x </b><p>Hi <i>u</i> !</p></a>"))
    }

    @Test
    fun meaningfulWhitespaceIsKept() {
        // XSLT 1.0 sec 3.4 keeps blank text in xsl:text; XML 1.0 sec 2.10 defines xml:space.
        val xsl = "<x:s xmlns:x=\"http://www.w3.org/1999/XSL/Transform\"><x:text> </x:text></x:s>"
        assertTrue(fmt(xsl), fmt(xsl).contains("\n  <x:text> </x:text>\n"))
        assertTrue(fmt(xsl, null).contains("<x:text> </x:text>"))
        val preserve = "<r><a xml:space=\"preserve\"> <b/> </a></r>"
        assertTrue(fmt(preserve), fmt(preserve).contains("<r>\n  <a xml:space=\"preserve\"> <b/> </a>\n</r>"))
        assertTrue(fmt(preserve, null).endsWith(preserve))
        val reset = "<a xml:space=\"preserve\"> <b xml:space=\"default\"> <c/> </b> </a>"
        assertTrue(fmt(reset, null).endsWith("<a xml:space=\"preserve\"> <b xml:space=\"default\"><c/></b> </a>"))
    }

    @Test
    fun deepNestingIsAnErrorAndNotACrash() {
        val deep = "<a>".repeat(20_000) + "</a>".repeat(20_000)
        assertTrue(errorOf(deep).startsWith("Couldn't parse the input. "))
        evaluateXPath(deep, "/a")
    }

    @Test
    fun parseErrorReportsLineAndColumn() {
        val out = errorOf("<a>\n<b></a>")
        assertTrue(out, out.startsWith("Couldn't parse the input. Line 2, column "))
    }

    @Test
    fun xpathListsMatchingAttributesAndElements() {
        val xml = "<r><i id=\"1\">a</i><i id=\"2\">b</i></r>"
        assertXPath("2 matches", "id=\"1\"\nid=\"2\"", evaluateXPath(xml, "//i/@id"))
        assertXPath("1 match", "<i id=\"1\">a</i>", evaluateXPath(xml, "//i[1]"))
        assertXPath("No matches", "", evaluateXPath(xml, "//x"))
    }

    @Test
    fun xpathScalarResults() {
        val xml = "<r><i>a</i><i>b</i></r>"
        assertXPath("Result", "2", evaluateXPath(xml, "count(//i)"))
        assertXPath("Result", "true", evaluateXPath(xml, "boolean(//i)"))
    }

    @Test
    fun xpathResolvesDocumentPrefixesAndDefaultNamespace() {
        val xml = "<r xmlns=\"urn:a\" xmlns:p=\"urn:p\"><p:c>v</p:c><i>1</i></r>"
        assertEquals("v", evaluateXPath(xml, "string(//p:c)")?.text)
        assertEquals("1", evaluateXPath(xml, "count(//d:i)")?.text)
    }

    @Test
    fun xpathInvalidExpressionAndInvalidXml() {
        assertTrue(evaluateXPath("<r/>", "//i[")?.error != null)
        assertNull(evaluateXPath("<r>", "//r"))
        val error = english.of(evaluateXPath("<r/>", "//to/text()[")?.error)!!
        assertFalse(error, error.contains(".."))
    }

    @Test
    fun androidPullParserMessageIsCleanedUp() {
        val e = SAXParseException("expected: /b read: a (position:END_TAG </a>@1:12 in java.io.StringReader@250ebe8)", null, null, 1, 12)
        assertEquals("Line 1, column 12: expected </b> but found </a>", english.of(xmlErrorMessage(e)))
    }
}
