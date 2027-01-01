package com.cir0cuit.devtoys.tools.encoders

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * The bytes as text when they are valid UTF-8 without control characters (tab, line feed and
 * carriage return are allowed), otherwise null, so binary data is shown as a hex dump.
 */
internal fun utf8OrNull(bytes: ByteArray): String? =
    try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
            .takeIf { text -> text.none { Character.isISOControl(it) && it !in "\t\n\r" } }
    } catch (e: CharacterCodingException) {
        null
    }

/** Whether decoded [bytes] make sense, so that the text they came from was really encoded and not an ordinary word. */
internal fun isMeaningful(bytes: ByteArray): Boolean =
    bytes.isNotEmpty() && (utf8OrNull(bytes) != null || detectFileType(bytes) != null)

private fun hexDigits(upper: Boolean) = if (upper) "0123456789ABCDEF" else "0123456789abcdef"

/** Two hex digits per byte. A table, because String.format takes seconds on large data. */
internal fun ByteArray.toHex(upper: Boolean = false, separator: String = "", prefix: String = ""): String {
    val bytes = this
    val digits = hexDigits(upper)
    return buildString(bytes.size * (2 + separator.length + prefix.length)) {
        for (i in bytes.indices) {
            if (i > 0) append(separator)
            val b = bytes[i].toInt()
            append(prefix).append(digits[(b shr 4) and 15]).append(digits[b and 15])
        }
    }
}

/** `hexdump -C` style lines: offset, 16 hex bytes, printable ASCII. */
internal fun hexDump(bytes: ByteArray, upper: Boolean = false): String = buildString {
    val digits = hexDigits(upper)
    for (offset in bytes.indices step 16) {
        val row = bytes.copyOfRange(offset, minOf(offset + 16, bytes.size))
        append("%08x  ".format(offset))
        for (i in 0 until 16) {
            if (i < row.size) append(digits[(row[i].toInt() shr 4) and 15]).append(digits[row[i].toInt() and 15]).append(' ')
            else append("   ")
            if (i == 7) append(' ')
        }
        append(" |")
        row.forEach { b -> append(if (b in 0x20..0x7e) b.toInt().toChar() else '.') }
        append("|\n")
    }
}.trimEnd()

/** File type guessed from magic bytes, as (string resource of the name, file extension), or null when unknown. */
internal fun detectFileType(b: ByteArray): Pair<Int, String>? {
    fun starts(vararg sig: Int) = b.size >= sig.size && sig.indices.all { b[it] == sig[it].toByte() }
    return when {
        starts(0x89, 0x50, 0x4E, 0x47) -> R.string.encoders_type_png to "png"
        starts(0xFF, 0xD8, 0xFF) -> R.string.encoders_type_jpeg to "jpg"
        starts(0x47, 0x49, 0x46, 0x38) -> R.string.encoders_type_gif to "gif"
        starts(0x52, 0x49, 0x46, 0x46) && b.size >= 12 && String(b, 8, 4, Charsets.US_ASCII) == "WEBP" -> R.string.encoders_type_webp to "webp"
        starts(0x25, 0x50, 0x44, 0x46) -> R.string.encoders_type_pdf to "pdf"
        starts(0x50, 0x4B, 0x03, 0x04) -> R.string.encoders_type_zip to "zip"
        starts(0x1F, 0x8B) -> R.string.encoders_type_gzip to "gz"
        starts(0x30, 0x82) -> R.string.encoders_type_der to "der"
        starts(0x7F, 0x45, 0x4C, 0x46) -> R.string.encoders_type_elf to "elf"
        else -> null
    }
}

internal fun formatSize(n: Int): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / (1024.0 * 1024))
}
