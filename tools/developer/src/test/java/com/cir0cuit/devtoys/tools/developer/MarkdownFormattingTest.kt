package com.cir0cuit.devtoys.tools.developer

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownFormattingTest {
    private val english = EnglishStrings(R.string::class.java)

    @Test fun wrapsAndUnwrapsSelection() {
        val wrapped = wrapSelection(TextEdit("say hi now", 4, 6), "**", "**", "bold")
        assertEquals(TextEdit("say **hi** now", 6, 8), wrapped)
        assertEquals(TextEdit("say hi now", 4, 6), wrapSelection(wrapped, "**", "**", "bold"))
    }

    @Test fun insertsPlaceholderWithoutSelection() {
        assertEquals(TextEdit("a[link text](https://)", 2, 11), wrapSelection(TextEdit("a", 1, 1), "[", "](https://)", "link text"))
    }

    @Test fun codeBlockStartsOnItsOwnLine() {
        assertEquals("x\n```\ncode\n```\n", wrapCodeBlock(TextEdit("x", 1, 1), english.get(R.string.markdown_placeholder_code)).text)
    }

    @Test fun togglesLinePrefixOnAllSelectedLines() {
        val listed = toggleLinePrefix(TextEdit("one\ntwo\nthree", 1, 5), "- ")
        assertEquals("- one\n- two\nthree", listed.text)
        assertEquals("one\ntwo\nthree", toggleLinePrefix(listed, "- ").text)
    }

    @Test fun headingReplacesLevel() {
        assertEquals("## Title", toggleLinePrefix(TextEdit("# Title", 3, 3), "## ").text)
        assertEquals("Title", toggleLinePrefix(TextEdit("## Title", 0, 0), "## ").text)
    }

    @Test fun insertsBlockOnNewLine() {
        assertEquals(TextEdit("ab\n---\n", 7, 7), insertBlock(TextEdit("ab", 2, 2), "---"))
    }

    @Test fun rendersHtmlWithGfm() {
        val html = markdownToHtml("# T\n\n~~x~~\n\n| a | b |\n|---|---|\n| 1 | 2 |", standalone = false)
        assertTrue(html, html.contains("<h1>T</h1>"))
        assertTrue(html, html.contains("<del>x</del>"))
        assertTrue(html, html.contains("<table>"))
        val page = markdownToHtml("hi", standalone = true)
        assertTrue(page.startsWith("<!doctype html>") && page.contains("<p>hi</p>") && page.endsWith("</html>\n"))
    }

    @Test fun cursorStaysBehindAnInsertedPrefix() {
        assertEquals(TextEdit("- ", 2, 2), toggleLinePrefix(TextEdit("", 0, 0), "- "))
        assertEquals(TextEdit("a\n> Groceries", 6, 6), toggleLinePrefix(TextEdit("a\nGroceries", 4, 4), "> "))
        // Removing the prefix never moves the cursor to the line above.
        assertEquals(TextEdit("a\nb", 2, 2), toggleLinePrefix(TextEdit("a\n- b", 3, 3), "- "))
    }

    @Test fun italicAndBoldCombine() {
        val bold = TextEdit("**hi**", 2, 4)
        val both = wrapSelection(bold, "*", "*", "x")
        assertEquals(TextEdit("***hi***", 3, 5), both)
        assertEquals(bold, wrapSelection(both, "*", "*", "x"))
        assertEquals(TextEdit("*hi*", 1, 3), wrapSelection(both, "**", "**", "x"))
        assertEquals(TextEdit("hi", 0, 2), wrapSelection(TextEdit("*hi*", 1, 3), "*", "*", "x"))
    }

    @Test fun tableStandsApartFromTheTextAroundIt() {
        val html = markdownToHtml(insertBlock(TextEdit("Intro text\nfoo", 10, 10), tableSnippet(english)).text, standalone = false)
        assertTrue(html, html.contains("<p>Intro text</p>\n<table>") && html.contains("<p>foo</p>"))
        val before = markdownToHtml(insertBlock(TextEdit("foo", 0, 0), tableSnippet(english)).text, standalone = false)
        assertTrue(before, before.contains("<p>foo</p>"))
    }

    @Test fun htmlHasTaskBoxesLikeThePreview() {
        assertEquals(
            "<ul>\n<li><input type=\"checkbox\" disabled checked> Done</li>\n<li><input type=\"checkbox\" disabled> <strong>Todo</strong></li>\n<li>[y] no</li>\n</ul>\n",
            markdownToHtml("- [x] Done\n- [ ] **Todo**\n- [y] no", standalone = false)
        )
    }

    @Test fun htmlLinksBareUrls() {
        fun html(s: String) = markdownToHtml(s, standalone = false).trim()
        assertEquals("<p>See <a href=\"https://example.com/a_b_c?x=1\">https://example.com/a_b_c?x=1</a>, ok</p>", html("See https://example.com/a_b_c?x=1, ok"))
        assertEquals("<p>(<a href=\"http://a.b/c_(d)\">http://a.b/c_(d)</a>)</p>", html("(http://a.b/c_(d))"))
        // Links and code stay as they are.
        assertEquals("<p><a href=\"http://a\">http://b</a> <code>http://c</code></p>", html("[http://b](http://a) `http://c`"))
        assertEquals("<p><a href=\"http://a\">http://a</a></p>", html("<a href=\"http://a\">http://a</a>"))
    }
}
