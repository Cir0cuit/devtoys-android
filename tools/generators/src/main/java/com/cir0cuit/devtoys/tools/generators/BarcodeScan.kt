package com.cir0cuit.devtoys.tools.generators

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.ReaderException
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.BitArray
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import com.google.zxing.oned.MultiFormatOneDReader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Brightness of an image, one byte per pixel. */
internal class GrayImage(private val px: ByteArray, w: Int, h: Int) : LuminanceSource(w, h) {
    private fun at(x: Int, y: Int) = px[y * width + x].toInt() and 0xFF

    override fun getMatrix() = px
    override fun getRow(y: Int, row: ByteArray?): ByteArray =
        (if (row == null || row.size < width) ByteArray(width) else row).also { System.arraycopy(px, y * width, it, 0, width) }

    // Makes the source work with GenericMultipleBarcodeReader, which looks for more codes beside each one it finds.
    override fun isCropSupported() = true
    override fun crop(left: Int, top: Int, width: Int, height: Int) = image(width, height) { x, y -> at(left + x, top + y) }

    /** Row [y] in black and white, each pixel compared with its surroundings, so a shadow across the row does not matter. */
    fun blackRow(y: Int): BitArray {
        val row = IntArray(width) { x -> at(x, maxOf(0, y - 1)) + 2 * at(x, y) + at(x, minOf(height - 1, y + 1)) } // 4 times the brightness
        val sums = IntArray(width + 1)
        for (x in 0 until width) sums[x + 1] = sums[x] + row[x]
        val reach = maxOf(12, width / 8)
        val out = BitArray(width)
        for (x in 0 until width) {
            val from = maxOf(0, x - reach); val to = minOf(width, x + reach + 1)
            if (row[x] + 16 < (sums[to] - sums[from]) / (to - from)) out.set(x)
        }
        return out
    }

    fun turned() = image(height, width) { x, y -> at(y, height - 1 - x) }
    fun inverted() = image(width, height) { x, y -> 255 - at(x, y) }

    /** Half the size; averaging four pixels also removes noise and moiré. */
    fun halved() = image(width / 2, height / 2) { x, y -> (at(2 * x, 2 * y) + at(2 * x + 1, 2 * y) + at(2 * x, 2 * y + 1) + at(2 * x + 1, 2 * y + 1) + 2) / 4 }

    /** Twice the size with blended pixels, for codes with only one or two pixels per module. */
    fun doubled() = image(width * 2, height * 2) { x, y ->
        val x0 = (x - 1).coerceAtLeast(0) / 2; val x1 = minOf(x0 + 1, width - 1)
        val y0 = (y - 1).coerceAtLeast(0) / 2; val y1 = minOf(y0 + 1, height - 1)
        val dx = if (x % 2 == 0) 3 else 1; val dy = if (y % 2 == 0) 3 else 1
        ((at(x0, y0) * (4 - dx) + at(x1, y0) * dx) * (4 - dy) + (at(x0, y1) * (4 - dx) + at(x1, y1) * dx) * dy + 8) / 16
    }

    /** Brings out edges: each pixel moves away from the average of its [r]-pixel surroundings, or is measured against it when [flat]. */
    fun contrasted(r: Int, flat: Boolean): GrayImage {
        val sums = IntArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var line = 0
            for (x in 0 until width) { line += at(x, y); sums[(y + 1) * (width + 1) + x + 1] = sums[y * (width + 1) + x + 1] + line }
        }
        return image(width, height) { x, y ->
            val x0 = maxOf(0, x - r); val x1 = minOf(width, x + r + 1); val y0 = maxOf(0, y - r) * (width + 1); val y1 = minOf(height, y + r + 1) * (width + 1)
            val mean = (sums[y1 + x1] - sums[y1 + x0] - sums[y0 + x1] + sums[y0 + x0]) / ((x1 - x0) * ((y1 - y0) / (width + 1)))
            (if (flat) 128 + at(x, y) - mean else at(x, y) + (at(x, y) - mean) * 3 / 2).coerceIn(0, 255)
        }
    }

    /** Turned by [degrees] around its centre, on mid-gray. */
    fun tilted(degrees: Double): GrayImage {
        val c = cos(Math.toRadians(degrees)); val s = sin(Math.toRadians(degrees))
        val w = (width * abs(c) + height * abs(s)).toInt(); val h = (width * abs(s) + height * abs(c)).toInt()
        return image(w, h) { x, y ->
            val dx = x - w / 2.0; val dy = y - h / 2.0
            val fx = dx * c + dy * s + width / 2.0; val fy = dy * c - dx * s + height / 2.0
            val x0 = floor(fx).toInt(); val y0 = floor(fy).toInt()
            if (x0 < 0 || y0 < 0 || x0 + 1 >= width || y0 + 1 >= height) 128
            else { val u = fx - x0; val v = fy - y0; ((at(x0, y0) * (1 - u) + at(x0 + 1, y0) * u) * (1 - v) + (at(x0, y0 + 1) * (1 - u) + at(x0 + 1, y0 + 1) * u) * v).toInt() }
        }
    }

    companion object {
        inline fun image(w: Int, h: Int, value: (x: Int, y: Int) -> Int): GrayImage {
            val out = ByteArray(w * h)
            for (y in 0 until h) for (x in 0 until w) out[y * w + x] = value(x, y).toByte()
            return GrayImage(out, w, h)
        }
        fun of(argb: IntArray, w: Int, h: Int) = image(w, h) { x, y -> argb[y * w + x].let { ((it shr 16 and 0xFF) + 2 * (it shr 8 and 0xFF) + (it and 0xFF)) / 4 } }
    }
}

private val LINEAR = listOf(
    BarcodeFormat.EAN_13, BarcodeFormat.UPC_A, BarcodeFormat.EAN_8, BarcodeFormat.UPC_E, BarcodeFormat.CODE_39,
    BarcodeFormat.CODE_93, BarcodeFormat.CODE_128, BarcodeFormat.ITF, BarcodeFormat.CODABAR
)
private val SQUARE = listOf(BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417, BarcodeFormat.MAXICODE)
private val DATABAR = listOf(BarcodeFormat.RSS_14, BarcodeFormat.RSS_EXPANDED)
private val PRODUCT = setOf(BarcodeFormat.EAN_13, BarcodeFormat.UPC_A, BarcodeFormat.EAN_8, BarcodeFormat.UPC_E)

/** Rows read per image. */
private const val SCAN_LINES = 320

/** From this many agreeing scan lines on, a reading is not questioned because of a similar one next to it. */
private const val CERTAIN_LINES = 12

/** How many times more lines have to agree in an image that was sharpened, resized or evened out, because that also creates false bars. */
private const val PROCESSED = 3

/**
 * Scan lines that have to agree before a linear barcode counts. One line across text or stripes easily passes for a
 * short product code, whose only protection is a check digit; Code 128 and Code 93 have stronger checks.
 */
private fun minLines(format: BarcodeFormat) = when (format) {
    BarcodeFormat.UPC_E, BarcodeFormat.EAN_8 -> 8
    BarcodeFormat.CODE_128, BarcodeFormat.CODE_93 -> 2
    BarcodeFormat.EAN_13, BarcodeFormat.UPC_A -> 3
    else -> 4
}

/** A reading of a linear barcode, the area it covers in fractions of the image and how many scan lines agree on it. */
internal class Reading(val hit: ScanHit, var lines: Int, var left: Float, var top: Float, var right: Float, var bottom: Float) {
    /** The last image row counted in [lines]. */
    var lastRow = -1


    private fun sharesColumns(o: Reading) = minOf(right, o.right) - maxOf(left, o.left) > 0.3f * minOf(right - left, o.right - o.left)
    private fun sharesRows(o: Reading) = minOf(bottom, o.bottom) >= maxOf(top, o.top)

    /** A code of the same length with at least half of its characters equal: likely one barcode, misread in part of its height. */
    private fun resembles(o: Reading) = hit.text.length == o.hit.text.length &&
        hit.text.indices.count { hit.text[it] == o.hit.text[it] } * 2 >= hit.text.length

    /** Whether [o] is the same reading of the same barcode, and not of an equal one further up or down. */
    fun isSameCode(o: Reading) = hit == o.hit && minOf(right, o.right) > maxOf(left, o.left) && maxOf(top, o.top) - minOf(bottom, o.bottom) < 0.05f

    fun add(o: Reading) {
        lines += o.lines
        left = minOf(left, o.left); right = maxOf(right, o.right)
        top = minOf(top, o.top); bottom = maxOf(bottom, o.bottom)
    }

    /**
     * Whether [o] reads something else in the same place and is at least half as well supported. With a [factor] above 1 every
     * format can be misread in part; without processing only product codes are, and similar labels below each other are kept.
     */
    fun isDisputedBy(o: Reading, factor: Int) = o.hit.text != hit.text && o.lines * 2 > lines && sharesColumns(o) &&
        (sharesRows(o) || lines < CERTAIN_LINES * factor && (factor > 1 || hit.format in PRODUCT) && resembles(o))
}

private fun MutableList<Reading>.addReading(r: Reading) {
    val same = firstOrNull { it.isSameCode(r) }
    if (same == null) add(r) else same.add(r)
}

/** Linear barcodes on which enough scan lines agree and that no other reading disputes; [factor] raises the number of lines. */
internal fun agreedHits(readings: List<Reading>, factor: Int): List<ScanHit> = readings.sortedByDescending { it.lines }
    .filter { r -> r.lines >= minLines(r.hit.format) * factor && readings.none { r.isDisputedBy(it, factor) } }
    .map { it.hit }.distinct()

/**
 * Whether the lines of a reading could come from a cut through part of a barcode, or from chance. [width], [height] and [rows]
 * describe the scanned image and the number of rows read.
 */
private fun Reading.isDoubtful(width: Int, height: Int, rows: Int): Boolean = when (hit.format) {
    // An Interleaved 2 of 5 code that is cut off or crossed at an angle leaves a shorter valid code: it needs a minimum
    // height, unless its check digit fits, and the quiet zone of the standard: with the start pattern about 1.5 digits wide.
    BarcodeFormat.ITF -> (bottom - top) * height < 0.08f * (right - left) * width && !(hit.text.length == 14 && gtinCheckDigit(hit.text.dropLast(1)) == hit.text.last()) ||
        minOf(left, 1 - right) < 1.5f * (right - left) / hit.text.length
    // A few lines scattered over the height of a product code, while most lines fail, are likely misread.
    BarcodeFormat.EAN_13, BarcodeFormat.UPC_A -> lines < 6 && lines < 0.25f * (bottom - top) * rows
    else -> false
}

/** Reads [g] row by row in both directions, and again beside each barcode found. [turned] tells that [g] is the image turned by 90 degrees. */
private fun readLinear(g: GrayImage, turned: Boolean): List<Reading> {
    val hints = mapOf<DecodeHintType, Any>(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to LINEAR)
    val reader = MultiFormatOneDReader(hints)
    val binarizer = GlobalHistogramBinarizer(g)
    val step = maxOf(1, g.height / SCAN_LINES)
    val found = ArrayList<Reading>()
    fun scan(y: Int, row: BitArray, from: Int, to: Int, flipped: Boolean, depth: Int) {
        if (to - from < 30 || depth > 3) return
        val part = if (from == 0 && to == g.width) row else BitArray(g.width).also { p -> for (i in from until to) if (row.get(i)) p.set(i) }
        val result = try { reader.decodeRow(y, part, hints) } catch (e: ReaderException) { return }
        val start = result.resultPoints.minOf { it.x }
        val end = result.resultPoints.maxOf { it.x }
        val left = (if (flipped) g.width - end else start) / g.width
        val right = (if (flipped) g.width - start else end) / g.width
        val reading = Reading(ScanHit(result.barcodeFormat, result.text, null), 1, left, y.toFloat() / g.height, right, (y + step).toFloat() / g.height)
        // A row counts once, however often it was tried.
        val same = found.firstOrNull { it.isSameCode(reading) }
        if (same == null) found += reading else if (same.lastRow != y) same.add(reading)
        (same ?: reading).lastRow = y
        scan(y, row, from, start.toInt(), flipped, depth + 1)
        scan(y, row, end.toInt() + 1, to, flipped, depth + 1)
    }
    for (y in step / 2 until g.height step step) {
        val global = try { binarizer.getBlackRow(y, BitArray(g.width)) } catch (e: NotFoundException) { null }
        for (row in listOfNotNull(global, g.blackRow(y))) {
            scan(y, row, 0, g.width, false, 0)
            scan(y, row.clone().apply { reverse() }, 0, g.width, true, 0)
        }
    }
    found.removeAll { it.isDoubtful(g.width, g.height, g.height / step) }
    return if (turned) found.map { Reading(it.hit, it.lines, it.top, 1 - it.right, it.bottom, 1 - it.left) } else found
}

private fun decode(g: GrayImage, formats: List<BarcodeFormat>, hybrid: Boolean): List<ScanHit> {
    val hints = mapOf<DecodeHintType, Any>(DecodeHintType.TRY_HARDER to true, DecodeHintType.ALSO_INVERTED to true, DecodeHintType.POSSIBLE_FORMATS to formats)
    val image = BinaryBitmap(if (hybrid) HybridBinarizer(g) else GlobalHistogramBinarizer(g))
    val found = try { GenericMultipleBarcodeReader(MultiFormatReader()).decodeMultiple(image, hints) } catch (e: ReaderException) { return emptyList() }
    return found.map {
        // The reader turns the FNC1 that marks a GS1 Data Matrix into a leading separator.
        val text = if (it.barcodeFormat == BarcodeFormat.DATA_MATRIX) it.text.removePrefix("\u001D") else it.text
        ScanHit(it.barcodeFormat, text, it.resultMetadata?.get(ResultMetadataType.ERROR_CORRECTION_LEVEL)?.toString())
    }
}

/** Codes with error correction, which hardly ever read wrong. */
private fun readSquare(g: GrayImage) = decode(g, SQUARE, true).ifEmpty { decode(g, SQUARE, false) }

private val DATABAR_GTIN = Regex("""^\(01\)(\d+)""")

/** Whether the product number of a GS1 DataBar code has 14 digits and the right check digit. */
internal fun hasValidGtin(hit: ScanHit): Boolean {
    val gtin = if (hit.format == BarcodeFormat.RSS_14) hit.text else DATABAR_GTIN.find(hit.text)?.groupValues?.get(1) ?: return true
    return gtin.length == 14 && gtinCheckDigit(gtin.dropLast(1)) == gtin.last()
}

/**
 * Finds every barcode in an ARGB image. An image with transparency is read over white, then over black,
 * because the code itself may be dark or light. A code that cannot be read reliably is left out. [checkCancelled] runs between passes.
 */
internal fun decodeBarcodes(pixels: IntArray, width: Int, height: Int, checkCancelled: () -> Unit = {}): List<ScanHit> {
    if (pixels.all { it ushr 24 == 0xFF }) return decodeOpaque(pixels, width, height, checkCancelled)
    return decodeOpaque(flatten(pixels, 0xFFFFFF), width, height, checkCancelled)
        .ifEmpty { decodeOpaque(flatten(pixels, 0), width, height, checkCancelled) }
}

/** Tries the image as it is, then processed in ways that rescue small, blurred, unevenly lit and tilted codes, until one of them reads. */
private fun decodeOpaque(pixels: IntArray, width: Int, height: Int, checkCancelled: () -> Unit): List<ScanHit> {
    val full = GrayImage.of(pixels, width, height)
    val linear = ArrayList<Reading>()
    val databar = HashMap<ScanHit, Int>()
    fun pass(g: GrayImage, factor: Int, squares: Boolean = true): List<ScanHit> {
        val turned = g.turned()
        (readLinear(g, false) + readLinear(turned, true)).forEach(linear::addReading)
        // DataBar counts when two different images agree; without a first sign of it, processed images are not searched for it.
        if (factor == 1 || databar.isNotEmpty()) {
            for (image in listOf(g, turned)) {
                (decode(image, DATABAR, true) + decode(image, DATABAR, false)).distinct().forEach { databar[it] = (databar[it] ?: 0) + 1 }
            }
        }
        val codes = if (squares) readSquare(g).ifEmpty { readSquare(turned) } else emptyList()
        // The rows of a PDF417 code can pass for DataBar.
        val bars = if (codes.any { it.format == BarcodeFormat.PDF_417 }) emptyList() else databar.filterValues { it > 1 }.keys.filter(::hasValidGtin)
        return (codes + bars + agreedHits(linear, factor)).distinctBy { it.format to it.text }
    }
    val longEdge = maxOf(width, height)
    val divisible = minOf(width, height) > 1
    val work = if (longEdge > 1200 && divisible) full.halved() else full
    return sequenceOf(
        { pass(full, 1) },
        { pass(full.inverted(), 1, squares = false) }, // square codes were tried inverted already
        { if (divisible) pass(full.halved(), PROCESSED) else emptyList() },
        { if (longEdge <= 1000) pass(full.doubled(), PROCESSED) else emptyList() },
        { pass(work.contrasted(maxOf(work.width, work.height) / 12, flat = true), PROCESSED) },
        { pass(work.contrasted(3, flat = false), PROCESSED, squares = false) },
        { readSquare(work.tilted(15.0)) },
        { readSquare(work.tilted(-30.0)) },
    ).map { checkCancelled(); it() }.firstOrNull { it.isNotEmpty() }.orEmpty()
}
