package com.cir0cuit.devtoys.tools.data

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import org.w3c.dom.DOMException
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

class XmlJsonTool : Tool {
    override val descriptor = ToolDescriptor("xml-json", "XML ↔ JSON", "Convert between XML and JSON", Icons.Default.Transform, ToolCategory.CONVERTERS, listOf("xml", "json", "converter", "soap", "rss"), accepts = setOf(ShareKind.TEXT))
    @Composable override fun Content(modifier: Modifier) {
        val io = rememberTwoWayInput("<book id=\"1\"><title>Dune</title><tag>sf</tag><tag>classic</tag></book>")
        OnSharedText { io.open(it, reversed = looksLikeJson(it)) }
        val toXml = io.reversed
        val input = io.current
        var rootName by rememberText()
        fun convert(text: String, toXml: Boolean) = convertXmlJson(text, toXml, rootName)
        var conversion by remember { mutableStateOf(Conversion("", false, Converted(""))) }
        val debounce = rememberDebounce()
        LaunchedEffect(toXml, input, rootName) {
            if (input.isNotBlank()) debounce.await(300)
            conversion = Conversion(input, toXml, withContext(Dispatchers.Default) { convert(input, toXml) })
        }
        // A result is never shown under the other direction while the next one is pending.
        val result = conversion.takeIf { it.reversed == toXml }?.result ?: Converted("")
        ToolScaffold(descriptor.title, modifier = modifier) {
            SegmentedRow(listOf(false, true), toXml, { io.select(it, conversion, ::convert) }) { if (it) "JSON to XML" else "XML to JSON" }
            Spacer(modifier = Modifier.height(16.dp))
            if (toXml) {
                FileInput(input, io::type, "JSON input", isError = result.error != null)
                OutlinedTextField(
                    value = rootName,
                    onValueChange = { rootName = it },
                    label = { Text("Root element (optional)") },
                    supportingText = { Text("Empty uses the single top-level key") },
                    singleLine = true,
                    textStyle = CodeTextStyle,
                    keyboardOptions = KeyboardOptions(autoCorrect = false),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                FileInput(input, io::type, "XML input", mimeTypes = XML_TYPES, isError = result.error != null)
            }
            Spacer(modifier = Modifier.height(8.dp))
            ConvertedPanel(
                result, if (toXml) "XML" else "JSON",
                if (toXml) "converted.xml" else "converted.json", if (toXml) "application/xml" else "application/json"
            ) { io.useResult(result.text) }
        }
    }
}

internal fun looksLikeJson(text: String): Boolean = text.removePrefix("\uFEFF").trimStart().let { it.startsWith("{") || it.startsWith("[") }

internal fun convertXmlJson(input: String, toXml: Boolean, rootName: String): Converted = if (input.isBlank()) Converted("") else converting({ e ->
    when {
        !toXml -> "Couldn't parse the input. ${xmlErrorMessage(e)}"
        // Gson reports trailing content as MalformedJsonException, an IOException.
        e is JsonParseException || e is IOException -> "Couldn't parse the input. ${describeJsonError(e, input)}"
        // The JSON parsed, but its keys or shape cannot become XML; the message says what to change.
        else -> e.message ?: "Couldn't convert the JSON."
    }
}) {
    if (toXml) Converted(jsonToXml(input, rootName), notice = jsonNotice(input)) else Converted(xmlToJson(input))
}

/**
 * Elements become objects keyed by the root name, attributes "@name", text "#text", repeated
 * siblings arrays. An element with only text (or nothing) becomes a string. Values stay strings.
 */
internal fun xmlToJson(input: String): String {
    val root = parseXmlDocument(input).documentElement
    val result = JsonObject().apply { add(root.nodeName, xmlElementToJson(root)) }
    return GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(result)
}

private fun xmlElementToJson(element: Element): JsonElement {
    val obj = JsonObject()
    val attrs = element.attributes
    for (i in 0 until attrs.length) attrs.item(i).let { obj.addProperty("@" + it.nodeName, it.nodeValue) }
    val text = StringBuilder()
    var child = element.firstChild
    while (child != null) {
        when (child.nodeType) {
            Node.ELEMENT_NODE -> {
                val name = child.nodeName
                val value = xmlElementToJson(child as Element)
                when (val existing = obj.get(name)) {
                    null -> obj.add(name, value)
                    is JsonArray -> existing.add(value)
                    else -> obj.add(name, JsonArray().apply { add(existing); add(value) })
                }
            }
            Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> text.append(child.nodeValue)
        }
        child = child.nextSibling
    }
    if (obj.size() == 0) return JsonPrimitive(text.toString())
    if (text.isNotBlank()) obj.addProperty("#text", text.toString().trim())
    return obj
}

/**
 * Reverse of [xmlToJson]. With a blank [rootName] the JSON must be an object with one key, which
 * names the root element; otherwise the whole JSON goes inside <rootName>. Array items under the
 * root element are named "item". An empty array becomes one empty element, like null and {}.
 */
internal fun jsonToXml(input: String, rootName: String): String {
    val json = parseJson(input)
    val doc = secureDocumentBuilder().newDocument()
    val name = rootName.trim()
    if (name.isEmpty()) {
        val obj = json.takeIf { it.isJsonObject }?.asJsonObject
        require(obj != null && obj.size() == 1 && !obj.keySet().first().startsWith("@")) {
            "The JSON needs exactly one top-level key to name the root element. Enter a root element name to wrap it."
        }
        val (key, value) = obj.entrySet().first()
        require(!value.isJsonArray) {
            "\"$key\" holds an array, which would give several root elements. Enter a root element name to wrap it."
        }
        doc.appendChild(xmlElement(doc, key).also { fillXml(doc, it, value) })
    } else {
        doc.appendChild(xmlElement(doc, name).also { fillXml(doc, it, json) })
    }
    return serializeXml(doc, "  ")
}

private fun fillXml(doc: Document, element: Element, value: JsonElement) {
    when {
        value.isJsonNull -> {}
        value.isJsonPrimitive -> element.appendChild(doc.createTextNode(value.asString))
        value.isJsonArray -> value.asJsonArray.forEach { item -> element.appendChild(xmlElement(doc, "item").also { fillXml(doc, it, item) }) }
        else -> for ((key, v) in value.asJsonObject.entrySet()) when {
            key.startsWith("@") -> try {
                element.setAttribute(key.substring(1), if (v.isJsonPrimitive) v.asString else if (v.isJsonNull) "" else v.toString())
            } catch (e: DOMException) {
                throw IllegalArgumentException("\"${key.substring(1)}\" is not a valid XML attribute name. Rename the key.")
            }
            key == "#text" -> element.appendChild(doc.createTextNode(if (v.isJsonPrimitive) v.asString else if (v.isJsonNull) "" else v.toString()))
            v.isJsonArray && !v.asJsonArray.isEmpty -> v.asJsonArray.forEach { item -> element.appendChild(xmlElement(doc, key).also { fillXml(doc, it, item) }) }
            else -> element.appendChild(xmlElement(doc, key).also { fillXml(doc, it, v) })
        }
    }
}

private fun xmlElement(doc: Document, name: String): Element = try {
    doc.createElement(name)
} catch (e: DOMException) {
    throw IllegalArgumentException("\"$name\" is not a valid XML element name. Rename the key so it starts with a letter or underscore and has no spaces.")
}
