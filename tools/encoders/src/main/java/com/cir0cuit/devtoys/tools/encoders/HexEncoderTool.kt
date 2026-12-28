package com.cir0cuit.devtoys.tools.encoders

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor

internal enum class HexFormat(val label: String) {
    PLAIN("Plain"), SPACED("Spaced"), COLONS("Colons"), ESCAPED("\\x escapes"), LIST("0x list"),
    C_ARRAY("C array"), KOTLIN("Kotlin bytes"), PYTHON("Python bytes"), DUMP("Hex dump")
}

internal fun hexEncode(input: String, format: HexFormat = HexFormat.PLAIN, upper: Boolean = false): String {
    val bytes = input.toByteArray(Charsets.UTF_8)
    if (bytes.isEmpty()) return ""
    // Code formats break every 16 bytes so long arrays stay readable.
    fun lines(row: (List<Byte>) -> String) = bytes.toList().chunked(16).joinToString(",\n    ", transform = row)
    return when (format) {
        HexFormat.PLAIN -> bytes.toHex(upper)
        HexFormat.SPACED -> bytes.toHex(upper, " ")
        HexFormat.COLONS -> bytes.toHex(upper, ":")
        HexFormat.ESCAPED -> bytes.toHex(upper, prefix = "\\x")
        HexFormat.LIST -> bytes.toHex(upper, ", ", "0x")
        HexFormat.C_ARRAY -> "{\n    " + lines { it.toByteArray().toHex(upper, ", ", "0x") } + "\n}"
        HexFormat.KOTLIN -> "byteArrayOf(\n    " + lines { it.joinToString(", ") } + "\n)"
        HexFormat.PYTHON -> "b'" + bytes.toHex(upper, prefix = "\\x") + "'"
        HexFormat.DUMP -> hexDump(bytes, upper)
    }
}

internal fun isHexDigit(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

private val HEX_MARKS = Regex("""0[xX]|\\x|[,:\-]""")
private val HEX_SEPARATORS = Regex("""0[xX]|\\x|[\s:,{}\-]+""")

/**
 * Parses hex digits, ignoring whitespace, `:` `-` `,` separators, braces and `0x` / `\x` byte prefixes.
 * With separators or prefixes a single digit is a whole byte, so `1:2` is 01 02. Also reads `hexdump -C` and
 * `xxd` dumps, Python `b'\x..'` and Kotlin `byteArrayOf(..)`.
 */
internal fun hexDecodeBytes(input: String): ByteArray {
    val text = input.trim()
    if (text.startsWith("byteArrayOf(") && text.endsWith(")")) return kotlinBytes(text.substring(12, text.length - 1))
    val body = pythonEscapes(text) ?: dumpDigits(text) ?: text
    val marked = HEX_MARKS.containsMatchIn(body)
    val digits = body.split(HEX_SEPARATORS).joinToString("") { if (marked && it.length == 1) "0$it" else it }
    require(digits.all(::isHexDigit)) { "The input contains characters that are not hex digits (0-9, a-f)." }
    require(digits.length % 2 == 0) { "Hex needs an even number of digits. Add a leading 0 or remove a digit." }
    return ByteArray(digits.length / 2) { (Character.digit(digits[it * 2], 16) * 16 + Character.digit(digits[it * 2 + 1], 16)).toByte() }
}

private fun kotlinBytes(list: String): ByteArray =
    list.split(',').map { it.trim().removeSuffix(".toByte()") }.filter { it.isNotEmpty() }.map { item ->
        val value = if (item.startsWith("0x", ignoreCase = true)) item.drop(2).toIntOrNull(16) else item.toIntOrNull()
        require(value != null && value in -128..255) { "'${item.take(20)}' is not a byte value." }
        value.toByte()
    }.toByteArray()

/** The inside of `b'\x48\x69'`. Null when [text] is something else, also when it has plain characters, which are not hex. */
private fun pythonEscapes(text: String): String? {
    if (text.length < 3 || text[0] != 'b' || text[1] !in "'\"" || text.last() != text[1]) return null
    val inner = text.substring(2, text.length - 1)
    return inner.takeIf { it.length % 4 == 0 && (it.indices step 4).all { i -> it.startsWith("\\x", i) } }
}

private val DUMP_LINES = listOf(
    Regex("""[0-9a-fA-F]{6,} +((?:[0-9a-fA-F]{2} +)+)\|.*"""), // hexdump -C
    Regex("""[0-9a-fA-F]{6,}: +([0-9a-fA-F]+(?: [0-9a-fA-F]+)*)(?:  .*)?""") // xxd
)
private val DUMP_END = Regex("[0-9a-fA-F]{6,}")
private const val MAX_DUMP_LINE = 300

/** The hex columns of a dump, without offsets and text, or null when [text] does not start like a dump. */
private fun dumpDigits(text: String): String? {
    fun row(line: String) = if (line.length > MAX_DUMP_LINE) null else DUMP_LINES.firstNotNullOfOrNull { it.matchEntire(line)?.groupValues?.get(1) }
    if (row(text.lineSequence().first().trim()) == null) return null
    return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") { line ->
        require(line != "*") { "This dump leaves out repeated lines (*). Make it again with hexdump -Cv." }
        row(line) ?: if (line.matches(DUMP_END)) "" else throw IllegalArgumentException("This line is not part of a hex dump: ${line.take(40)}")
    }
}

class HexEncoderTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "hex",
        title = "Hex Encoder / Decoder",
        description = "Convert text to hex bytes and back",
        icon = Icons.Default.Numbers,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = listOf("hex", "encode", "hexdump", "bytes", "c array"),
        accepts = setOf(ShareKind.TEXT)
    )

    @OptIn(ExperimentalMaterial3Api::class) // FilterChip
    @Composable
    override fun Content(modifier: Modifier) {
        var format by rememberSaveable { mutableStateOf(HexFormat.PLAIN) }
        var upper by rememberSaveable { mutableStateOf(false) }
        ToolScaffold(descriptor.title, modifier = modifier) {
            EncodeDecodePane(
                encode = { hexEncode(it, format, upper) },
                decodeBytes = ::hexDecodeBytes,
                optionsKey = format to upper,
                encodedIsDump = format == HexFormat.DUMP,
                options = { isEncode ->
                    if (isEncode) {
                        SelectField("Format", format, HexFormat.entries, { format = it }, optionLabel = { it.label })
                        // Kotlin bytes are decimal numbers.
                        FilterChip(selected = upper, onClick = { upper = !upper }, enabled = format != HexFormat.KOTLIN, label = { Text("Uppercase") })
                        Spacer(Modifier.height(8.dp))
                    }
                }
            )
        }
    }
}
