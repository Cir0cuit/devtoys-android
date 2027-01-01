package com.cir0cuit.devtoys.tools.developer

import com.cir0cuit.devtoys.core.ui.Strings
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Text
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

// Pure Markdown editing helpers behind MarkdownTool's toolbar and HTML export.

/** Text plus a selection (start <= end), independent of Compose so it can be unit tested. */
internal data class TextEdit(val text: String, val start: Int, val end: Int)

/**
 * Wraps the selection in [before]/[after] and keeps the inner text selected. Unwraps it when the markers are
 * already around the selection. With no selection, inserts [placeholder] and selects it.
 */
internal fun wrapSelection(e: TextEdit, before: String, after: String, placeholder: String): TextEdit {
    val s = minOf(e.start, e.end).coerceIn(0, e.text.length)
    val en = maxOf(e.start, e.end).coerceIn(0, e.text.length)
    val t = e.text
    // One star is italic, two are bold, three are both: italic is there to remove only with one or three.
    val stars = minOf(t.substring(0, s).takeLastWhile { it == '*' }.length, t.substring(en).takeWhile { it == '*' }.length)
    val wrapped = s >= before.length && t.startsWith(before, s - before.length) && t.startsWith(after, en)
    if (wrapped && (before != "*" || stars == 1 || stars == 3)) {
        val unwrapped = t.substring(0, s - before.length) + t.substring(s, en) + t.substring(en + after.length)
        return TextEdit(unwrapped, s - before.length, en - before.length)
    }
    val inner = t.substring(s, en).ifEmpty { placeholder }
    return TextEdit(t.substring(0, s) + before + inner + after + t.substring(en), s + before.length, s + before.length + inner.length)
}

/** Fenced code block around the selection, or around [placeholder] without one, on lines of its own. */
internal fun wrapCodeBlock(e: TextEdit, placeholder: String): TextEdit {
    val s = minOf(e.start, e.end)
    val lead = if (s == 0 || e.text[s - 1] == '\n') "" else "\n"
    return wrapSelection(e, "$lead```\n", "\n```\n", placeholder)
}

private val HEADING = Regex("^#{1,6} ")

/**
 * Adds [prefix] to every line the selection touches, or removes it when all of them already have it.
 * Headings replace an existing heading level instead of stacking. A selection grows to the affected lines;
 * a plain cursor stays where it was in the text, so typing goes on after the marker.
 */
internal fun toggleLinePrefix(e: TextEdit, prefix: String): TextEdit {
    val t = e.text
    val s = minOf(e.start, e.end).coerceIn(0, t.length)
    val en = maxOf(e.start, e.end).coerceIn(0, t.length)
    val blockStart = t.lastIndexOf('\n', s - 1) + 1
    val blockEnd = t.indexOf('\n', en).let { if (it < 0) t.length else it }
    val lines = t.substring(blockStart, blockEnd).split('\n')
    val heading = HEADING.matches(prefix)
    val changed = if (lines.all { it.startsWith(prefix) }) {
        lines.map { it.removePrefix(prefix) }
    } else {
        lines.map { line -> prefix + if (heading) line.replaceFirst(HEADING, "") else line }
    }.joinToString("\n")
    val text = t.substring(0, blockStart) + changed + t.substring(blockEnd)
    if (s == en) {
        val cursor = maxOf(blockStart, s + changed.length - (blockEnd - blockStart))
        return TextEdit(text, cursor, cursor)
    }
    return TextEdit(text, blockStart, blockStart + changed.length)
}

/** Replaces the selection with [snippet] on its own line and puts the cursor after it. */
internal fun insertBlock(e: TextEdit, snippet: String): TextEdit {
    val t = e.text
    val s = minOf(e.start, e.end).coerceIn(0, t.length)
    val en = maxOf(e.start, e.end).coerceIn(0, t.length)
    val lead = if (s == 0 || t[s - 1] == '\n') "" else "\n"
    val inserted = "$lead$snippet\n"
    return TextEdit(t.substring(0, s) + inserted + t.substring(en), s + inserted.length, s + inserted.length)
}

/** Table snippet with blank lines around it: without them it joins the paragraph above or takes in the line below. */
internal fun tableSnippet(strings: Strings): String {
    fun header(n: Int) = strings.get(R.string.markdown_placeholder_table_header, n)
    fun cell(n: Int) = strings.get(R.string.markdown_placeholder_table_cell, n)
    return "\n| ${header(1)} | ${header(2)} |\n|----------|----------|\n| ${cell(1)} | ${cell(2)} |\n"
}

private val MD_EXTENSIONS = listOf(TablesExtension.create(), StrikethroughExtension.create())

private val TASK = Regex("^\\[([ xX])] ")
private val URL = Regex("https?://[^\\s<>\"]+")

/** Adds the task list boxes and links for bare URLs that the preview shows and the parser does not know. */
private class PreviewExtras : AbstractVisitor() {
    private var inHtmlLink = false

    override fun visit(listItem: ListItem) {
        val text = listItem.firstChild?.firstChild as? Text
        val task = text?.let { TASK.find(it.literal) }
        if (text != null && task != null) {
            text.literal = text.literal.substring(task.value.length)
            val checked = if (task.groupValues[1] == " ") "" else " checked"
            text.insertBefore(HtmlInline().apply { literal = "<input type=\"checkbox\" disabled$checked> " })
        }
        visitChildren(listItem)
    }

    override fun visit(htmlInline: HtmlInline) {
        if (htmlInline.literal.startsWith("<a ", ignoreCase = true)) inHtmlLink = true
        if (htmlInline.literal.startsWith("</a", ignoreCase = true)) inHtmlLink = false
    }

    override fun visit(link: Link) {}
    override fun visit(image: Image) {}

    override fun visit(text: Text) {
        if (inHtmlLink) return
        val literal = text.literal
        var from = 0
        for (match in URL.findAll(literal)) {
            val url = trimUrl(match.value)
            if (match.range.first > from) text.insertBefore(Text(literal.substring(from, match.range.first)))
            text.insertBefore(Link(url, null).apply { appendChild(Text(url)) })
            from = match.range.first + url.length
        }
        text.literal = literal.substring(from)
    }
}

/** Drops punctuation that belongs to the sentence, and a closing bracket without its opening one. */
private fun trimUrl(url: String): String {
    var end = url.length
    while (url[end - 1] in "?!.,:;*_~'" || url[end - 1] == ')' && url.substring(0, end).let { u -> u.count { it == ')' } > u.count { it == '(' } }) end--
    return url.substring(0, end)
}

/** Renders Markdown (GFM tables, strikethrough, task lists and bare URLs) to an HTML fragment, or a standalone page with light styling. */
internal fun markdownToHtml(markdown: String, standalone: Boolean): String {
    val body = HtmlRenderer.builder().extensions(MD_EXTENSIONS).build()
        .render(Parser.builder().extensions(MD_EXTENSIONS).build().parse(markdown).also { it.accept(PreviewExtras()) })
    if (!standalone) return body
    return """
        |<!doctype html>
        |<html>
        |<head>
        |<meta charset="utf-8">
        |<meta name="viewport" content="width=device-width, initial-scale=1">
        |<title>Document</title>
        |<style>
        |body { font-family: system-ui, sans-serif; line-height: 1.6; max-width: 46em; margin: 2em auto; padding: 0 1em; color: #1f2328; }
        |pre, code { font-family: ui-monospace, monospace; background: #f3f4f6; border-radius: 4px; }
        |code { padding: 0.1em 0.3em; } pre { padding: 1em; overflow-x: auto; } pre code { padding: 0; }
        |blockquote { margin: 0; padding-left: 1em; border-left: 4px solid #d0d7de; color: #59636e; }
        |table { border-collapse: collapse; } th, td { border: 1px solid #d0d7de; padding: 0.4em 0.8em; }
        |img { max-width: 100%; }
        |</style>
        |</head>
        |<body>
        |""".trimMargin() + body + "</body>\n</html>\n"
}
