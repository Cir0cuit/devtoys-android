package com.cir0cuit.devtoys.tools.generators

import com.google.zxing.common.BitMatrix
import com.google.zxing.datamatrix.encoder.DefaultPlacement
import com.google.zxing.datamatrix.encoder.ErrorCorrection
import com.google.zxing.datamatrix.encoder.SymbolInfo
import com.google.zxing.datamatrix.encoder.SymbolShapeHint

// Codeword values from ISO/IEC 16022.
private const val PAD = 129
private const val DIGIT_PAIR = 130
private const val BASE_256 = 231
private const val FNC1 = 232
private const val ECI = 241
private const val ECI_UTF8 = 26
private const val GROUP_SEPARATOR = '\u001D'

/**
 * Data Matrix with a GS1 or UTF-8 marker. ZXing writes these markers only with its minimal encoder, which
 * leaves garbage after some texts and fails for others, so this builds the codewords itself: ASCII encodation
 * for GS1, one Base 256 segment for UTF-8.
 */
internal fun encodeDataMatrix(input: String, gs1: Boolean, shape: SymbolShapeHint): BitMatrix {
    val data = StringBuilder()
    fun add(codeword: Int) { data.append(codeword.toChar()) }
    if (gs1) {
        add(FNC1)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            val next = input.getOrNull(i + 1)
            if (c in '0'..'9' && next != null && next in '0'..'9') {
                add(DIGIT_PAIR + (c - '0') * 10 + (next - '0'))
                i += 2
            } else {
                add(if (c == GROUP_SEPARATOR) FNC1 else c.code + 1)
                i++
            }
        }
    } else {
        val bytes = input.toByteArray(Charsets.UTF_8)
        add(ECI)
        add(ECI_UTF8 + 1)
        add(BASE_256)
        // The 255-state algorithm hides the bytes; positions count from 1.
        fun addHidden(value: Int) = add((value + 149 * (data.length + 1) % 255 + 1) % 256)
        if (bytes.size > 249) addHidden(bytes.size / 250 + 249)
        addHidden(if (bytes.size > 249) bytes.size % 250 else bytes.size)
        bytes.forEach { addHidden(it.toInt() and 0xFF) }
    }
    val symbol = SymbolInfo.lookup(data.length, shape, null, null, true)
    if (data.length < symbol.dataCapacity) add(PAD)
    while (data.length < symbol.dataCapacity) {
        val pad = PAD + 149 * (data.length + 1) % 253 + 1
        add(if (pad > 254) pad - 254 else pad)
    }
    val placement = DefaultPlacement(ErrorCorrection.encodeECC200(data.toString(), symbol), symbol.symbolDataWidth, symbol.symbolDataHeight)
    placement.place()

    // Each region has a solid left and bottom border and a dotted top and right one.
    val regionWidth = symbol.matrixWidth + 2
    val regionHeight = symbol.matrixHeight + 2
    val matrix = BitMatrix(symbol.symbolWidth, symbol.symbolHeight)
    for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
        val rx = x % regionWidth
        val ry = y % regionHeight
        val dark = when {
            rx == 0 || ry == regionHeight - 1 -> true
            ry == 0 -> x % 2 == 0
            rx == regionWidth - 1 -> y % 2 == 1
            else -> placement.getBit(x / regionWidth * symbol.matrixWidth + rx - 1, y / regionHeight * symbol.matrixHeight + ry - 1)
        }
        if (dark) matrix.set(x, y)
    }
    return matrix
}
