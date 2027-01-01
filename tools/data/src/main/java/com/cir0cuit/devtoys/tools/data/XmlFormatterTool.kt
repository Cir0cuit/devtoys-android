package com.cir0cuit.devtoys.tools.data
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.IntegrationInstructions
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import javax.xml.XMLConstants
import javax.xml.namespace.NamespaceContext
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.Transformer
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import javax.xml.xpath.XPathConstants
import javax.xml.xpath.XPathExpressionException
import javax.xml.xpath.XPathFactory
import java.io.StringReader
import java.io.StringWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Document
import org.w3c.dom.DocumentType
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException

/** Indentation per level for each layout; null minifies. */
private val XML_INDENT_UNITS = listOf("  ", "    ", null)
private const val MAX_XPATH_NODES = 200
private const val XPATH_EXAMPLE = "//item[@id='1']/name"
internal val XML_TYPES = arrayOf("text/xml", "application/xml", "text/*", "application/octet-stream")

class XmlFormatterTool : Tool {
    override val descriptor = ToolDescriptor("xml-formatter", R.string.xml_formatter_title, R.string.xml_formatter_description, Icons.Default.IntegrationInstructions, ToolCategory.FORMATTERS, R.string.xml_formatter_keywords, accepts = setOf(ShareKind.TEXT), fileTypes = setOf("xml", "xsd", "xsl", "xslt", "svg", "plist"))
    @Composable override fun Content(modifier: Modifier) {
        var input by rememberText("<note><to>Tove</to><from>Jani</from><body>Don't forget me this weekend!</body></note>")
        OnSharedText { input = it }
        var layout by rememberSaveable { mutableStateOf(0) }
        var xpath by rememberText()
        var result by remember { mutableStateOf(Converted("")) }
        var xpathResult by remember { mutableStateOf<XPathResult?>(null) }
        val debounce = rememberDebounce()
        LaunchedEffect(input, layout) {
            if (input.isEmpty()) {
                result = Converted("")
                return@LaunchedEffect
            }
            debounce.await(300)
            result = withContext(Dispatchers.Default) { formatXml(input, XML_INDENT_UNITS[layout]) }
        }
        val xpathDebounce = rememberDebounce()
        LaunchedEffect(input, xpath) {
            if (input.isEmpty() || xpath.isBlank()) {
                xpathResult = null
                return@LaunchedEffect
            }
            xpathDebounce.await(300)
            xpathResult = withContext(Dispatchers.Default) { evaluateXPath(input, xpath) }
        }
        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            FileInput(input, { input = it }, stringResource(R.string.xml_formatter_input), mimeTypes = XML_TYPES, isError = result.error != null)
            SegmentedRow(XML_INDENT_UNITS.indices.toList(), layout, { layout = it }) {
                val spaces = XML_INDENT_UNITS[it]?.length
                if (spaces == null) stringResource(R.string.data_minify) else pluralStringResource(R.plurals.data_indent_spaces, spaces, spaces)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = xpath,
                onValueChange = { xpath = it },
                label = { Text(stringResource(R.string.xml_formatter_xpath)) },
                placeholder = { Text("//item/@id", style = CodeTextStyle) },
                supportingText = { Text(stringResource(R.string.xml_formatter_xpath_hint)) },
                singleLine = true,
                isError = xpathResult?.error != null,
                keyboardOptions = KeyboardOptions(autoCorrect = false),
                textStyle = CodeTextStyle,
                modifier = Modifier.fillMaxWidth()
            )
            xpathResult?.let { r ->
                Spacer(modifier = Modifier.height(8.dp))
                ResultPanel(r.text, r.error, label = r.label.asString())
            }
            Spacer(modifier = Modifier.height(16.dp))
            ResultPanel(result.text, result.error, label = stringResource(if (layout == 2) R.string.xml_formatter_minified else R.string.xml_formatter_formatted))
            if (result.text.isNotEmpty()) OutputActions(result.text, "formatted.xml", "application/xml")
        }
    }
}

/** Formats [input] with [indentUnit] per level, or minifies it when [indentUnit] is null. */
internal fun formatXml(input: String, indentUnit: String? = "  "): Converted = try {
    Converted(serializeXml(parseXmlDocument(input), indentUnit))
} catch (e: Exception) {
    Converted("", uiText(R.string.data_error_parse, xmlErrorMessage(e)))
} catch (e: StackOverflowError) {
    Converted("", uiText(R.string.data_error_parse, TOO_DEEP))
}

/** Document builder hardened against XXE and entity expansion. */
internal fun secureDocumentBuilder(): DocumentBuilder = DocumentBuilderFactory.newInstance().apply {
    isNamespaceAware = true
    isExpandEntityReferences = false
    runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
    runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
}.newDocumentBuilder()

/** Parses untrusted XML; documents with an internal DTD subset are rejected. */
internal fun parseXmlDocument(input: String): Document {
    requireUi(!hasInternalDtdSubset(input)) { uiText(R.string.xml_formatter_error_dtd) }
    return secureDocumentBuilder().parse(InputSource(StringReader(input.removePrefix("\uFEFF"))))
}

// Android's XmlPullParser appends "(position:END_TAG </a>@1:12 in java.io.StringReader@250ebe8)".
private val PULL_PARSER_POSITION = Regex("""\s*\(position:.*\)\s*$""", RegexOption.DOT_MATCHES_ALL)
private val PULL_PARSER_END_TAG = Regex("""^expected: /(\S+) read: (\S+)$""")

/** Parser message with the line and column when the parser reports them. */
internal fun xmlErrorMessage(e: Exception): UiText {
    if (e is UiException) return e.text
    val message = (e.message ?: e.javaClass.simpleName).replace(PULL_PARSER_POSITION, "")
    val reason = PULL_PARSER_END_TAG.find(message)?.destructured?.let { (expected, found) ->
        uiText(R.string.xml_formatter_error_end_tag, "</$expected>", "</$found>")
    } ?: UiText.Plain(message)
    return if (e is SAXParseException && e.lineNumber > 0) uiText(R.string.data_error_position, e.lineNumber, e.columnNumber, reason) else reason
}

private fun newXmlTransformer(): Transformer = TransformerFactory.newInstance().apply {
    runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
}.newTransformer().apply {
    setOutputProperty(OutputKeys.METHOD, "xml") // JDK would otherwise switch to HTML output for a root named <html>
    setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
}

private fun nodeToString(node: Node, transformer: Transformer): String =
    StringWriter().also { transformer.transform(DOMSource(node), StreamResult(it)) }.toString()

/** Serializes [doc] (mutating it) indented by [indentUnit], or on one line without comments when it is null. */
internal fun serializeXml(doc: Document, indentUnit: String?): String {
    // Indentation is done in the DOM (Android's and the JDK's indent=yes differ, and both
    // mangle mixed content); top-level nodes are serialized one per line.
    if (indentUnit == null) minifyNode(doc, preserve = false) else doc.documentElement?.let { indentElement(it, 0, indentUnit, preserve = false) }
    val transformer = newXmlTransformer()
    val parts = mutableListOf("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
    var node = doc.firstChild
    while (node != null) {
        parts += if (node is DocumentType) doctypeDeclaration(node) else nodeToString(node, transformer)
        node = node.nextSibling
    }
    return parts.joinToString(if (indentUnit == null) "" else "\n")
}

internal fun hasInternalDtdSubset(input: String): Boolean {
    var i = if (input.startsWith(Char(0xFEFF))) 1 else 0
    while (true) {
        while (i < input.length && input[i].isWhitespace()) i++
        when {
            input.startsWith("<?", i) -> {
                val end = input.indexOf("?>", i + 2)
                if (end < 0) return false
                i = end + 2
            }
            input.startsWith("<!--", i) -> {
                val end = input.indexOf("-->", i + 4)
                if (end < 0) return false
                i = end + 3
            }
            input.startsWith("<!DOCTYPE", i) -> {
                var quote: Char? = null
                for (j in i + 9 until input.length) {
                    val c = input[j]
                    when {
                        quote != null -> if (c == quote) quote = null
                        c == '"' || c == '\'' -> quote = c
                        c == '[' -> return true
                        c == '>' -> return false
                    }
                }
                return false
            }
            else -> return false
        }
    }
}

private fun doctypeDeclaration(dt: DocumentType): String {
    fun quote(s: String) = if ('"' in s) "'$s'" else "\"$s\""
    val id = when {
        dt.publicId != null -> " PUBLIC ${quote(dt.publicId)}" + (dt.systemId?.let { " " + quote(it) } ?: "")
        dt.systemId != null -> " SYSTEM ${quote(dt.systemId)}"
        else -> ""
    }
    return "<!DOCTYPE ${dt.name}$id>"
}

private fun children(node: Node): List<Node> = generateSequence(node.firstChild) { it.nextSibling }.toList()

private fun hasText(children: List<Node>) =
    children.any { it.nodeType == Node.CDATA_SECTION_NODE || (it.nodeType == Node.TEXT_NODE && it.nodeValue.isNotBlank()) }

/** xml:space on [node] itself, or what its nearest ancestor said (XML 1.0 sec 2.10). */
private fun preservesSpace(node: Node, inherited: Boolean): Boolean = when ((node as? Element)?.getAttribute("xml:space")) {
    "preserve" -> true
    "default" -> false
    else -> inherited
}

/** An element with nothing but text, even blank text as in <xsl:text> </xsl:text>, holds content and not indentation. */
private fun onlyText(children: List<Node>) = children.all { it.nodeType == Node.TEXT_NODE }

/** Re-indents element-only content; mixed content, plain text and xml:space="preserve" (XML 1.0 sec 2.10) are left untouched. */
private fun indentElement(element: Node, depth: Int, unit: String, preserve: Boolean) {
    val children = children(element)
    val keep = preservesSpace(element, preserve)
    if (keep) {
        // A descendant can switch back with xml:space="default".
        children.filter { it.nodeType == Node.ELEMENT_NODE }.forEach { indentElement(it, depth + 1, unit, keep) }
        return
    }
    if (hasText(children) || onlyText(children)) return
    children.filter { it.nodeType == Node.TEXT_NODE }.forEach { element.removeChild(it) }
    val doc = element.ownerDocument
    for (child in children.filter { it.nodeType != Node.TEXT_NODE }) {
        element.insertBefore(doc.createTextNode("\n" + unit.repeat(depth + 1)), child)
        if (child.nodeType == Node.ELEMENT_NODE) indentElement(child, depth + 1, unit, keep)
    }
    element.appendChild(doc.createTextNode("\n" + unit.repeat(depth)))
}

/** Drops comments everywhere and whitespace in element-only content; other text is kept as in [indentElement]. */
private fun minifyNode(node: Node, preserve: Boolean) {
    val children = children(node)
    val keep = preservesSpace(node, preserve)
    val dropText = !keep && !hasText(children) && !onlyText(children)
    for (child in children) when {
        child.nodeType == Node.COMMENT_NODE -> node.removeChild(child)
        child.nodeType == Node.TEXT_NODE && dropText -> node.removeChild(child)
        child.nodeType == Node.ELEMENT_NODE -> minifyNode(child, keep)
    }
}

/** XPath outcome: [label] and [text] for the result slab, or an [error] for an invalid expression. */
internal data class XPathResult(val label: UiText, val text: String, val error: UiText? = null)

/** Evaluates [expression] against [input]; returns null when the XML itself does not parse. */
internal fun evaluateXPath(input: String, expression: String): XPathResult? = try {
    queryXml(input, expression)
} catch (e: Exception) {
    xpathError(uiText(R.string.xml_formatter_error_query, e.uiText() ?: e.javaClass.simpleName))
} catch (e: StackOverflowError) {
    xpathError(TOO_DEEP)
}

private fun xpathError(error: UiText) = XPathResult(UiText.Plain(""), "", error)

private fun queryXml(input: String, expression: String): XPathResult? {
    val doc = try { parseXmlDocument(input) } catch (e: Exception) { return null }
    val xpath = XPathFactory.newInstance().newXPath().apply { namespaceContext = namespacesOf(doc) }
    return try {
        val nodes = xpath.evaluate(expression, doc, XPathConstants.NODESET) as NodeList
        val transformer = newXmlTransformer()
        val total = nodes.length
        val text = (0 until minOf(total, MAX_XPATH_NODES)).joinToString("\n") { i ->
            val node = nodes.item(i)
            when (node.nodeType) {
                Node.ATTRIBUTE_NODE -> "${node.nodeName}=\"${node.nodeValue}\""
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE, Node.COMMENT_NODE -> node.nodeValue
                Node.DOCUMENT_NODE -> nodeToString((node as Document).documentElement, transformer)
                else -> nodeToString(node, transformer)
            }
        }
        val label = when (total) {
            0 -> uiText(R.string.xml_formatter_no_matches)
            in 1..MAX_XPATH_NODES -> uiPlural(R.plurals.xml_formatter_matches, total)
            else -> uiPlural(R.plurals.xml_formatter_matches_limited, total, total, MAX_XPATH_NODES)
        }
        XPathResult(label, text)
    } catch (e: XPathExpressionException) {
        // Not a node set: count(), string(), boolean() and friends.
        try {
            XPathResult(uiText(R.string.xml_formatter_xpath_result), xpath.evaluate(expression, doc))
        } catch (e2: XPathExpressionException) {
            val reason = (e2.cause?.message ?: e2.message)?.let { it.trimEnd().trimEnd('.') }
            xpathError(
                if (reason == null) uiText(R.string.xml_formatter_error_xpath, XPATH_EXAMPLE)
                else uiText(R.string.xml_formatter_error_xpath_reason, reason, XPATH_EXAMPLE)
            )
        }
    }
}

/** Prefixes used in the document, plus "d" for the default namespace (XPath 1.0 cannot address it unprefixed). */
private fun namespacesOf(doc: Document): NamespaceContext {
    val map = HashMap<String, String>()
    fun add(node: Node) {
        val uri = node.namespaceURI ?: return
        if (uri == XMLConstants.XMLNS_ATTRIBUTE_NS_URI) return
        map.putIfAbsent(node.prefix ?: "d", uri)
    }
    val elements = doc.getElementsByTagName("*")
    for (i in 0 until elements.length) {
        val el = elements.item(i) as Element
        add(el)
        val attrs = el.attributes
        for (j in 0 until attrs.length) attrs.item(j).takeIf { it.prefix != null }?.let(::add)
    }
    return object : NamespaceContext {
        override fun getNamespaceURI(prefix: String?): String = prefix?.let { map[it] } ?: XMLConstants.NULL_NS_URI
        override fun getPrefix(namespaceURI: String?): String? = null
        override fun getPrefixes(namespaceURI: String?): Iterator<String> = emptyList<String>().iterator()
    }
}
