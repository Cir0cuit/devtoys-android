package com.cir0cuit.devtoys.tools.data

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XmlJsonTest {

    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)

    private val book = "<book id=\"1\"><title>Dune</title><tag>sf</tag><tag>classic</tag></book>"

    @Test
    fun xmlMapsAttributesTextAndRepeatedSiblings() {
        assertEquals(
            JsonParser.parseString("{\"book\":{\"@id\":\"1\",\"title\":\"Dune\",\"tag\":[\"sf\",\"classic\"]}}"),
            JsonParser.parseString(xmlToJson(book))
        )
        assertEquals(
            JsonParser.parseString("{\"a\":{\"@x\":\"1\",\"#text\":\"hi\"}}"),
            JsonParser.parseString(xmlToJson("<a x=\"1\"> hi </a>"))
        )
        assertEquals(JsonParser.parseString("{\"a\":\"\"}"), JsonParser.parseString(xmlToJson("<a/>")))
    }

    @Test
    fun jsonToXmlRoundTrips() {
        val xml = jsonToXml(xmlToJson(book), "").replace("\r\n", "\n")
        assertTrue(xml, xml.contains("<book id=\"1\">\n  <title>Dune</title>\n  <tag>sf</tag>\n  <tag>classic</tag>\n</book>"))
    }

    @Test
    fun rootNameWrapsJsonAndArraysBecomeItems() {
        val xml = jsonToXml("{\"a\":1,\"b\":[true,null]}", "root").replace("\r\n", "\n")
        assertTrue(xml, xml.contains("<root>\n  <a>1</a>\n  <b>true</b>\n  <b/>\n</root>"))
        val list = jsonToXml("[1,2]", "list").replace("\r\n", "\n")
        assertTrue(list, list.contains("<list>\n  <item>1</item>\n  <item>2</item>\n</list>"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun severalTopLevelKeysNeedARootName() {
        jsonToXml("{\"a\":1,\"b\":2}", "")
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidElementNameIsReported() {
        jsonToXml("{\"bad name\":1}", "")
    }

    @Test
    fun conversionErrorsAreReadable() {
        val parse = english.of(convertXmlJson("{\"a\":1}\nx", toXml = true, rootName = "").error)!!
        assertTrue(parse, parse.startsWith("Couldn't parse the input. Line ") && !parse.contains("setStrictness"))
        // Gson reports one column past an unquoted key; the message points at the key itself.
        val atLineStart = english.of(convertXmlJson("{\nx: 1}", toXml = true, rootName = "").error)!!
        assertTrue(atLineStart, atLineStart.startsWith("Couldn't parse the input. Line 2, column 1:"))
        val shape = english.of(convertXmlJson("{\"a\":1,\"b\":2}", toXml = true, rootName = "").error)!!
        assertTrue(shape, shape.startsWith("The JSON needs exactly one top-level key"))
        val xml = english.of(convertXmlJson("<a><b>x</a>", toXml = false, rootName = "").error)!!
        assertTrue(xml, xml.startsWith("Couldn't parse the input. Line 1, column "))
    }

    @Test
    fun emptyArrayBecomesAnEmptyElement() {
        val xml = jsonToXml("{\"a\":{\"b\":[],\"c\":{}}}", "").replace("\r\n", "\n")
        assertTrue(xml, xml.contains("<a>\n  <b/>\n  <c/>\n</a>"))
    }

    @Test
    fun blankTextSurvivesTheConversion() {
        assertTrue(jsonToXml("{\"a\":{\"b\":\"  \"}}", "").contains("<b>  </b>"))
    }

    @Test
    fun sharedTextPicksTheDirection() {
        assertTrue(looksLikeJson(" {\"a\":1}"))
        assertTrue(looksLikeJson("[1]"))
        assertFalse(looksLikeJson("<a/>"))
    }

    @Test
    fun duplicateKeysAreReportedAndDeepNestingIsAnError() {
        assertTrue(english.of(convertXmlJson("{\"r\":{\"a\":1,\"a\":2}}", toXml = true, rootName = "").notice)!!.contains("\"a\""))
        val deep = "<a>".repeat(20_000) + "</a>".repeat(20_000)
        assertTrue(english.of(convertXmlJson(deep, toXml = false, rootName = "").error)!!.isNotEmpty())
    }

    @Test
    fun xmlTextIsEscaped() {
        val xml = jsonToXml("{\"a\":\"<&>\"}", "")
        assertTrue(xml, xml.contains("<a>&lt;&amp;&gt;</a>"))
    }
}
