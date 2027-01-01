package com.cir0cuit.devtoys.tools.generators

import androidx.annotation.StringRes
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiPlural
import com.cir0cuit.devtoys.core.ui.uiText
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.datamatrix.encoder.SymbolShapeHint
import com.google.zxing.oned.UPCEReader
import java.nio.charset.StandardCharsets
import java.util.EnumMap

/** Barcode symbologies the generator can write; [symbology] is the untranslated name used in file names, [quiet] is the recommended quiet zone in modules, [example] shows a required format. */
internal enum class BarcodeKind(val format: BarcodeFormat, val symbology: String, val is2D: Boolean, val quiet: Int, val example: String) {
    QR(BarcodeFormat.QR_CODE, "QR code", true, 4, ""),
    DATA_MATRIX(BarcodeFormat.DATA_MATRIX, "Data Matrix", true, 2, ""),
    AZTEC(BarcodeFormat.AZTEC, "Aztec", true, 2, ""),
    PDF_417(BarcodeFormat.PDF_417, "PDF417", true, 2, ""),
    CODE_128(BarcodeFormat.CODE_128, "Code 128", false, 10, "DEVTOYS-128"),
    CODE_39(BarcodeFormat.CODE_39, "Code 39", false, 10, "DEVTOYS 39"),
    CODE_93(BarcodeFormat.CODE_93, "Code 93", false, 10, "DEVTOYS93"),
    EAN_13(BarcodeFormat.EAN_13, "EAN-13", false, 10, "590123412345"),
    EAN_8(BarcodeFormat.EAN_8, "EAN-8", false, 10, "9638507"),
    UPC_A(BarcodeFormat.UPC_A, "UPC-A", false, 10, "03600029145"),
    UPC_E(BarcodeFormat.UPC_E, "UPC-E", false, 10, "0123456"),
    ITF(BarcodeFormat.ITF, "ITF", false, 10, "12345678"),
    CODABAR(BarcodeFormat.CODABAR, "Codabar", false, 10, "A40156B");

    val label: UiText get() = if (this == QR) uiText(R.string.qr_gen_format_qr) else UiText.Plain(symbology)
    val hasErrorCorrection get() = this == QR || this == AZTEC || this == PDF_417
    val supportsGs1 get() = this == CODE_128 || this == DATA_MATRIX
    val digitsOnly get() = this == EAN_13 || this == EAN_8 || this == UPC_A || this == UPC_E || this == ITF
}

/** Error correction, mapped onto each symbology's own scale. */
internal enum class EcLevel(val qrPercent: Int, val aztecPercent: Int, val pdfLevel: Int) {
    L(7, 10, 1), M(15, 23, 2), Q(25, 36, 4), H(30, 50, 6);

    fun describe(kind: BarcodeKind): UiText = when (kind) {
        BarcodeKind.QR -> uiText(R.string.qr_gen_ec_qr, qrPercent)
        BarcodeKind.AZTEC -> uiText(R.string.qr_gen_ec_aztec, aztecPercent)
        BarcodeKind.PDF_417 -> uiText(R.string.qr_gen_ec_pdf417, pdfLevel)
        else -> UiText.Plain("")
    }
}

internal enum class DmShape(@StringRes val label: Int, val hint: SymbolShapeHint) {
    AUTO(R.string.qr_gen_shape_auto, SymbolShapeHint.FORCE_NONE), SQUARE(R.string.qr_gen_shape_square, SymbolShapeHint.FORCE_SQUARE), RECTANGLE(R.string.qr_gen_shape_rectangle, SymbolShapeHint.FORCE_RECTANGLE)
}

internal data class BarcodeOptions(
    val ec: EcLevel = EcLevel.M,
    val dmShape: DmShape = DmShape.AUTO,
    val pdfCompact: Boolean = false,
    val gs1: Boolean = false,
)

/** Limit for 1D codes without a fixed length. A longer one is too wide to print or scan, and its image too large for memory. */
private const val MAX_1D_CHARS = 80

/** ZXing's stand-in for the FNC1 character in Code 128 input. */
private const val CODE128_FNC1 = "\u00f1"

private const val CODE39_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ -.$/+%"
private const val CODABAR_BODY = "0123456789-$:/.+"
private const val CODABAR_GUARDS = "ABCDTN*E"

internal fun needsUtf8(input: String) = !StandardCharsets.ISO_8859_1.newEncoder().canEncode(input)

/** GS1 mod-10 check digit for the digits in [data] (EAN, UPC, ITF-14). */
internal fun gtinCheckDigit(data: String): Char {
    var sum = 0
    data.reversed().forEachIndexed { i, c -> sum += (c - '0') * if (i % 2 == 0) 3 else 1 }
    return '0' + (10 - sum % 10) % 10
}

/** Digits without the check digit for EAN/UPC kinds, null for the rest. */
private fun gtinDataLength(kind: BarcodeKind) = when (kind) {
    BarcodeKind.EAN_13 -> 12
    BarcodeKind.EAN_8, BarcodeKind.UPC_E -> 7
    BarcodeKind.UPC_A -> 11
    else -> null
}

private fun checkDigitFor(kind: BarcodeKind, data: String): Char =
    if (kind == BarcodeKind.UPC_E) gtinCheckDigit(UPCEReader.convertUPCEtoUPCA(data + "0").dropLast(1)) else gtinCheckDigit(data)

/** The number printed under an EAN/UPC code: [input] with its check digit appended when missing. */
internal fun withCheckDigit(input: String, kind: BarcodeKind): String {
    val len = gtinDataLength(kind) ?: return input
    return if (input.length == len && input.all { it in '0'..'9' }) input + checkDigitFor(kind, input) else input
}

/** Explains why [kind] cannot encode [input] and how to fix it, or null when it can. */
internal fun validateBarcodeInput(input: String, kind: BarcodeKind): UiText? {
    if (input.isEmpty()) return null
    val digitsOnly = input.all { it in '0'..'9' }
    gtinDataLength(kind)?.let { len ->
        if (!digitsOnly) return uiText(R.string.qr_gen_error_digits_only_example, kind.label, kind.example)
        if (kind == BarcodeKind.UPC_E && input[0] != '0' && input[0] != '1') return uiText(R.string.qr_gen_error_upce_start)
        if (input.length != len && input.length != len + 1) {
            return uiPlural(R.plurals.qr_gen_error_digit_count, len, kind.label, len, len + 1, input.length)
        }
        if (input.length == len + 1) {
            val expected = checkDigitFor(kind, input.dropLast(1))
            if (input.last() != expected) return uiText(R.string.qr_gen_error_check_digit, expected.toString(), input.last().toString())
        }
        return null
    }
    val bad: (String) -> Char? = { allowed -> input.firstOrNull { it !in allowed } }
    return when (kind) {
        BarcodeKind.ITF -> when {
            !digitsOnly -> uiText(R.string.qr_gen_error_itf_digits_only)
            input.length % 2 != 0 -> uiText(R.string.qr_gen_error_itf_even)
            else -> null
        }
        BarcodeKind.CODE_39 -> bad(CODE39_CHARS)?.let { uiText(R.string.qr_gen_error_code39_chars, it.toString()) }
        BarcodeKind.CODE_93, BarcodeKind.CODE_128 -> input.firstOrNull { it.code > 127 }
            ?.let { uiText(R.string.qr_gen_error_ascii_only, kind.label, it.toString()) }
        BarcodeKind.CODABAR -> {
            val body = if (input.length >= 2 && input.first().uppercaseChar() in CODABAR_GUARDS && input.last().uppercaseChar() in CODABAR_GUARDS) input.substring(1, input.length - 1) else input
            body.firstOrNull { it !in CODABAR_BODY }
                ?.let { uiText(R.string.qr_gen_error_codabar_chars, it.toString()) }
        }
        BarcodeKind.PDF_417 ->
            if (input.any { it.isSurrogate() }) uiText(R.string.qr_gen_error_emoji, kind.label) else null
        else -> null
    } ?: if (!kind.is2D && input.length > MAX_1D_CHARS) uiText(R.string.qr_gen_error_1d_too_long, kind.label, MAX_1D_CHARS, input.length) else null
}

/**
 * Encodes [input] at its minimum size with no quiet zone: one pixel per module, and a single
 * row for 1D codes. Throws [UiException] with a readable message when it cannot.
 */
internal fun encodeBarcode(input: String, kind: BarcodeKind, opts: BarcodeOptions = BarcodeOptions()): BitMatrix {
    requireUi(input.isNotEmpty()) { uiText(R.string.qr_gen_enter_content) }
    validateBarcodeInput(input, kind)?.let { throw UiException(it) }
    val gs1 = opts.gs1 && kind.supportsGs1
    requireUi(!gs1 || input.all { it.code < 128 }) { uiText(R.string.qr_gen_error_gs1_ascii) }
    // Readers guess the charset of a QR code without a marker and get short accented texts wrong.
    val utf8 = if (kind == BarcodeKind.QR) input.any { it.code > 127 } else needsUtf8(input)
    val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
    hints[EncodeHintType.MARGIN] = 0
    if (kind.is2D && utf8) hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
    when (kind) {
        BarcodeKind.QR -> hints[EncodeHintType.ERROR_CORRECTION] = opts.ec.name
        BarcodeKind.AZTEC -> hints[EncodeHintType.ERROR_CORRECTION] = opts.ec.aztecPercent
        BarcodeKind.PDF_417 -> {
            hints[EncodeHintType.ERROR_CORRECTION] = opts.ec.pdfLevel
            hints[EncodeHintType.PDF417_COMPACT] = opts.pdfCompact
        }
        BarcodeKind.DATA_MATRIX -> hints[EncodeHintType.DATA_MATRIX_SHAPE] = opts.dmShape.hint
        else -> Unit
    }
    try {
        if (kind == BarcodeKind.DATA_MATRIX && (gs1 || utf8)) return encodeDataMatrix(input, gs1, opts.dmShape.hint)
        // Code128Writer ignores the GS1 hint.
        return MultiFormatWriter().encode(if (gs1) CODE128_FNC1 + input else input, kind.format, 0, 0, hints)
    } catch (e: Exception) {
        // WriterException for QR, Aztec and PDF417; IllegalArgument/IllegalState from the other writers.
        if (e !is WriterException && e !is IllegalArgumentException && e !is IllegalStateException) throw e
        val msg = e.message.orEmpty()
        if (SIZE_ERRORS.any { msg.contains(it, ignoreCase = true) }) {
            val text = if (kind.hasErrorCorrection) R.string.qr_gen_error_too_long_ec else R.string.qr_gen_error_too_long
            throw UiException(uiText(text, kind.label), e)
        }
        throw UiException(uiText(R.string.qr_gen_error_cannot_encode, kind.label, msg), e)
    }
}

private val SIZE_ERRORS = listOf("too big", "too large", "too many", "fit", "symbol arrangement", "less than 80")

/** Geometry in modules: quiet zones, bar height for 1D codes and room for the text line. */
internal data class BarcodeLayout(val cols: Int, val rows: Int, val qx: Int, val qy: Int, val barRows: Int, val textRows: Int)

internal fun barcodeLayout(m: BitMatrix, quiet: Int, withText: Boolean): BarcodeLayout {
    val oneD = m.height == 1
    val bar = if (oneD) maxOf(m.width * 2 / 5, 20) else m.height
    val qy = if (oneD) minOf(quiet, 4) else quiet
    val text = if (oneD && withText) 12 else 0
    return BarcodeLayout(m.width + 2 * quiet, bar + 2 * qy + text, quiet, qy, bar, text)
}

/** PNG geometry whose longer side is exactly [target] px: whole pixels per module, the rest added as margin. */
internal data class ExportSize(val scale: Int, val padX: Int, val padY: Int, val width: Int, val height: Int)

internal fun exportSize(l: BarcodeLayout, target: Int): ExportSize {
    val long = maxOf(l.cols, l.rows)
    val scale = maxOf(1, target / long)
    // A code wider than target at 1 px per module is left at its natural size.
    val extra = maxOf(0, target - long * scale)
    return ExportSize(scale, extra / 2, extra / 2, l.cols * scale + extra, l.rows * scale + extra)
}

/** ARGB pixels of [m] drawn with [scale] pixels per module, offset by [padX] and [padY] in a [w] x [h] image. */
internal fun rasterize(
    m: BitMatrix, l: BarcodeLayout, scale: Int, fg: Int, bg: Int,
    padX: Int = 0, padY: Int = 0, w: Int = l.cols * scale + 2 * padX, h: Int = l.rows * scale + 2 * padY,
): IntArray {
    val px = IntArray(w * h) { bg }
    for (y in 0 until l.barRows) {
        val my = if (m.height == 1) 0 else y
        for (x in 0 until m.width) {
            if (!m.get(x, my)) continue
            val top = (y + l.qy) * scale + padY
            val left = (x + l.qx) * scale + padX
            for (dy in 0 until scale) px.fill(fg, (top + dy) * w + left, (top + dy) * w + left + scale)
        }
    }
    return px
}

/** Scalable SVG of [m]; dark modules are merged into one path of horizontal runs. */
internal fun barcodeSvg(m: BitMatrix, l: BarcodeLayout, fg: String, bg: String?, text: String?): String = buildString {
    append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ${l.cols} ${l.rows}\" ")
    append("width=\"${l.cols * 8}\" height=\"${l.rows * 8}\" shape-rendering=\"crispEdges\">")
    if (bg != null) append("<rect width=\"100%\" height=\"100%\" fill=\"$bg\"/>")
    append("<path fill=\"$fg\" d=\"")
    val runHeight = if (m.height == 1) l.barRows else 1
    for (y in 0 until m.height) {
        var x = 0
        while (x < m.width) {
            if (!m.get(x, y)) { x++; continue }
            val start = x
            while (x < m.width && m.get(x, y)) x++
            append("M${start + l.qx},${y + l.qy}h${x - start}v${runHeight}h${start - x}z")
        }
    }
    append("\"/>")
    if (text != null && l.textRows > 0) {
        val escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val fit = if (text.length * 9 * 0.6 > m.width) " textLength=\"${m.width}\" lengthAdjust=\"spacingAndGlyphs\"" else ""
        append("<text x=\"${l.cols / 2.0}\" y=\"${l.qy + l.barRows + 10}\" font-family=\"monospace\" font-size=\"9\" text-anchor=\"middle\" fill=\"$fg\"$fit>$escaped</text>")
    }
    append("</svg>")
}

private val SECRET_CODES = listOf("WIFI:", "otpauth://", "otpauth-migration://")

/** One decoded code. */
internal data class ScanHit(val format: BarcodeFormat, val text: String, val ecLevel: String?) {
    /** A Wi-Fi code carries the network password, a two-factor code its secret. */
    val isSecret get() = text.removePrefix("\uFEFF").let { t -> SECRET_CODES.any { t.startsWith(it, ignoreCase = true) } }
}

/** [hits] as one string, so they can be kept like any other text; [unpackHits] reads it back. */
internal fun packHits(hits: List<ScanHit>): String =
    hits.joinToString("") { "${it.format.name} ${it.ecLevel.orEmpty()} ${it.text.length} ${it.text}" }

internal fun unpackHits(packed: String): List<ScanHit> = buildList {
    var at = 0
    while (at < packed.length) {
        val (format, ec, length) = packed.substring(at).split(' ', limit = 4)
        val start = at + format.length + ec.length + length.length + 3
        at = start + length.toInt()
        add(ScanHit(BarcodeFormat.valueOf(format), packed.substring(start, at), ec.ifEmpty { null }))
    }
}

/** ARGB [pixels] drawn over a white or black background. */
internal fun flatten(pixels: IntArray, background: Int): IntArray = IntArray(pixels.size) { i ->
    val p = pixels[i]
    val alpha = p ushr 24
    fun channel(shift: Int) = (((p shr shift) and 0xFF) * alpha + ((background shr shift) and 0xFF) * (255 - alpha)) / 255 shl shift
    (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

internal fun formatLabel(format: BarcodeFormat): UiText =
    BarcodeKind.entries.firstOrNull { it.format == format }?.label ?: when (format) {
        BarcodeFormat.MAXICODE -> UiText.Plain("MaxiCode")
        BarcodeFormat.RSS_14 -> UiText.Plain("GS1 DataBar")
        BarcodeFormat.RSS_EXPANDED -> UiText.Plain("GS1 DataBar Expanded")
        BarcodeFormat.UPC_EAN_EXTENSION -> uiText(R.string.qr_gen_format_upc_ean_extension)
        else -> UiText.Plain(format.name)
    }
