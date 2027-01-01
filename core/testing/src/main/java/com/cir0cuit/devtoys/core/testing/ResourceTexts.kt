package com.cir0cuit.devtoys.core.testing

import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.resolved
import com.cir0cuit.devtoys.core.ui.uiText
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** One `<string>` or `<plurals>`; a string has a single form with the key "". [raw] keeps the escapes of the file. */
class ResourceText(val name: String, val file: File, val translatable: Boolean, val raw: Map<String, String>) {
    val isPlural get() = "" !in raw
    val forms get() = raw.mapValues { unescape(it.value) }
}

/** The project's root folder; unit tests run in the folder of their module. */
val projectRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

/** Every module's main resource folder. */
private val resourceDirs: List<File> by lazy {
    projectRoot.walkTopDown().onEnter { it.name != "build" && !it.name.startsWith(".") }.filter { it.isDirectory && it.path.replace('\\', '/').endsWith("src/main/res") }.toList()
}

/** All texts of the app in the resource folder with this [qualifier], for example "pt-rBR"; "" is English. */
fun resourceTexts(qualifier: String = ""): List<ResourceText> = resourceDirs
    .flatMap { File(it, if (qualifier.isEmpty()) "values" else "values-$qualifier").listFiles { f -> f.extension == "xml" }.orEmpty().sorted() }
    .flatMap(::readTexts)

private fun readTexts(file: File): List<ResourceText> {
    val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
    return root.children().mapNotNull { e ->
        val forms = when (e.tagName) {
            "string" -> mapOf("" to e.textContent)
            "plurals" -> e.children().associate { it.getAttribute("quantity") to it.textContent }
            else -> return@mapNotNull null
        }
        ResourceText(e.getAttribute("name"), file, e.getAttribute("translatable") != "false", forms)
    }
}

private fun Element.children(): List<Element> = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

/** What Android shows for the content of a string resource. */
private fun unescape(raw: String): String {
    val out = StringBuilder()
    var quoted = false
    var i = 0
    while (i < raw.length) {
        val c = raw[i++]
        when {
            c == '\\' && i < raw.length -> when (val e = raw[i++]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'u' -> { out.append(raw.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                else -> out.append(e)
            }
            c == '"' -> quoted = !quoted
            // Outside quotes, line breaks and repeated spaces of the XML file collapse. A no-break space stays.
            !quoted && c in " \n\r\t" -> if (out.isNotEmpty() && !(raw[i - 2] in " \n\r\t")) out.append(' ')
            else -> out.append(c)
        }
    }
    return if (raw.trimEnd().endsWith('"')) out.toString() else out.trimEnd(' ').toString()
}

/** The app's English texts for JVM tests, where Android's resources are not available. Pass the `R.string` and `R.plurals` classes the code under test uses. */
class EnglishStrings(vararg ids: Class<*>) : Strings {
    private val names = HashMap<Int, String>().apply {
        for (c in ids) for (f in c.declaredFields) if (f.type == Int::class.javaPrimitiveType) {
            f.isAccessible = true
            check(put(f.getInt(null), c.simpleName + "/" + f.name) == null) { "Two resources share the id of ${c.name}.${f.name}" }
        }
    }

    private fun text(type: String, id: Int): ResourceText {
        val name = checkNotNull(names[id]) { "Unknown resource id $id" }
        check(name.startsWith("$type/")) { "$name is not a $type" }
        return checkNotNull(english[name]) { "No English text for $name" }
    }

    override fun get(id: Int, vararg args: Any): String = format(text("string", id).forms.getValue(""), args)

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val forms = text("plurals", id).forms
        return format(forms[if (count == 1) "one" else "other"] ?: forms.getValue("other"), if (args.isEmpty()) arrayOf(count) else args)
    }

    private fun format(text: String, args: Array<out Any>) = if (args.isEmpty()) text else String.format(Locale.ENGLISH, text, *resolved(args))

    fun of(text: UiText?): String? = text?.get(this)

    /** What the user sees for this error. */
    fun of(error: Throwable?): String? = error?.uiText()?.get(this)

    private companion object {
        val english: Map<String, ResourceText> by lazy { resourceTexts().associateBy { (if (it.isPlural) "plurals/" else "string/") + it.name } }
    }
}
