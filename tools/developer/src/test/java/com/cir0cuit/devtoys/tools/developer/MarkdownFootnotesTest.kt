package com.cir0cuit.devtoys.tools.developer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownFootnotesTest {
    private val tool = MarkdownTool()
    private fun render(s: String) = tool.renderFakeFootnotes(s)

    @Test fun referenceAndDefinition() {
        assertEquals(
            "Text<sup><a href=\"#fn1\" id=\"ref1\">1</a></sup>\n\n" +
                "\n<sup id=\"fn1\">1.</sup> Note <a href=\"#ref1\">↩</a>\n",
            render("Text[^1]\n\n[^1]: Note")
        )
    }

    @Test fun plainTextUnchanged() {
        val s = "# Title\n\nplain *text* with a [link](http://x) and [ref][1]\n\n[1]: http://y"
        assertEquals(s, render(s))
    }

    @Test fun footnoteInsideFencedCodeIsLiteral() {
        val s = "```\nx[^1]\n[^1]: def\n```\n"
        assertEquals(s, render(s))
    }

    @Test fun footnoteInsideTildeFenceIsLiteral() {
        val s = "~~~md\n[^a]\n~~~"
        assertEquals(s, render(s))
    }

    @Test fun unclosedFenceRunsToEndOfDocument() {
        // CommonMark 4.5: an unclosed fenced block extends to the end of the document.
        val s = "intro\n```\n[^1]\nmore"
        assertEquals(s, render(s))
    }

    @Test fun footnoteInsideInlineCodeIsLiteral() {
        assertEquals("use `[^1]` syntax", render("use `[^1]` syntax"))
        assertEquals("use ``a`[^1]`` syntax", render("use ``a`[^1]`` syntax"))
    }

    @Test fun footnoteOutsideCodeStillRenderedWhenCodePresent() {
        val out = render("`code` and[^n]")
        assertEquals("`code` and<sup><a href=\"#fnn\" id=\"refn\">n</a></sup>", out)
    }

    @Test fun footnoteInsideIndentedCodeBlockIsLiteral() {
        // CommonMark 4.4: indented code block content is literal text.
        val s = "para\n\n    x[^1]\n"
        assertEquals(s, render(s))
    }

    @Test fun footnoteIdIsHtmlEscaped() {
        val out = render("x[^<b\"&>]")
        assertFalse(out.contains("<b"))
        assertTrue(out.contains("&lt;b&quot;&amp;&gt;"))
    }

    @Test fun nulCannotForgePlaceholders() {
        // A raw "\u0000<n>\u0000" in user input must not be expanded into stashed code content.
        val out = render("`secret`\u00000\u0000")
        assertFalse(out.contains('\u0000'))
        assertEquals(1, Regex("`secret`").findAll(out).count())
    }

    @Test fun nulIsNotPassedThrough() {
        assertFalse(render("a\u0000b").contains('\u0000'))
    }

    @Test fun markdownInsideAFootnoteIsRendered() {
        val html = markdownToHtml(render("Text[^1]\n\n[^1]: See **bold** and [docs](http://a)\n[^2]: Two"), standalone = false)
        assertTrue(html, html.contains("<strong>bold</strong> and <a href=\"http://a\">docs</a>"))
        assertTrue(html, html.contains("<p><sup id=\"fn2\">2.</sup> Two"))
    }

    @Test fun wrappedFootnoteStaysOneParagraph() {
        for (next in listOf("\n    wraps `here`.", "\n\twraps `here`.", "\nwraps `here`.", "\r\n    wraps `here`.")) {
            val html = markdownToHtml(render("Text[^1] more.\n\n[^1]: A long footnote that" + next), standalone = false)
            assertTrue(html, html.contains("<p><sup id=\"fn1\">1.</sup> A long footnote that wraps <code>here</code>. <a href=\"#ref1\">↩</a></p>"))
        }
    }

    @Test fun blockAfterAFootnoteIsNotPartOfIt() {
        // CommonMark 5.2, 4.2, 4.5 and 4.1: these can interrupt a paragraph.
        for (block in listOf("- item", "# Title", "```\ncode\n```", "---", "> quote", "[^2]: Two", "| a |\n|---|\n| 1 |")) {
            val out = render("[^1]: Note\n$block")
            assertTrue(out, out.startsWith("\n<sup id=\"fn1\">1.</sup> Note <a href=\"#ref1\">↩</a>\n"))
        }
    }
}
