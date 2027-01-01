package com.cir0cuit.devtoys.tools.generators

import com.google.zxing.BarcodeFormat
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeScanTest {
    private fun reading(format: BarcodeFormat, text: String, lines: Int, left: Float = 0.2f, top: Float = 0.2f, right: Float = 0.8f, bottom: Float = 0.8f) =
        Reading(ScanHit(format, text, null), lines, left, top, right, bottom)

    private fun texts(vararg readings: Reading, factor: Int = 1) = agreedHits(readings.toList(), factor).map { it.text }

    @Test
    fun aProductCodeNeedsSeveralAgreeingLines() {
        assertEquals(emptyList<String>(), texts(reading(BarcodeFormat.UPC_E, "01234565", 7)))
        assertEquals(listOf("01234565"), texts(reading(BarcodeFormat.UPC_E, "01234565", 8)))
        assertEquals(emptyList<String>(), texts(reading(BarcodeFormat.EAN_13, "4006381333931", 2)))
        assertEquals(emptyList<String>(), texts(reading(BarcodeFormat.EAN_13, "4006381333931", 8), factor = 3))
    }

    @Test
    fun disputedReadingsAreLeftOut() {
        val right = reading(BarcodeFormat.EAN_13, "9780441014989", 10)
        val wrong = reading(BarcodeFormat.EAN_13, "5780407014989", 9)
        assertEquals(emptyList<String>(), texts(right, wrong))
        // Clearly outvoted readings do not count as a dispute.
        assertEquals(listOf("9780441014989"), texts(reading(BarcodeFormat.EAN_13, "9780441014989", 40), wrong))
        // A misread part above or below the rest of the same barcode.
        assertEquals(emptyList<String>(), texts(reading(BarcodeFormat.EAN_13, "9780441014989", 10, bottom = 0.4f), reading(BarcodeFormat.EAN_13, "5780407014989", 9, top = 0.5f)))
    }

    @Test
    fun separateBarcodesInOnePhotoAreAllKept() {
        val isbn = reading(BarcodeFormat.EAN_13, "9784872348880", 60, bottom = 0.4f)
        val price = reading(BarcodeFormat.EAN_13, "1920081045006", 55, top = 0.6f)
        assertEquals(setOf("9784872348880", "1920081045006"), texts(isbn, price).toSet())
    }

    @Test
    fun dataBarNeedsAValidProductNumber() {
        // GS1 General Specifications, check digit example 0 95 01101 53000 3.
        assertTrue(hasValidGtin(ScanHit(BarcodeFormat.RSS_14, "09501101530003", null)))
        assertFalse(hasValidGtin(ScanHit(BarcodeFormat.RSS_14, "09501101530004", null)))
        assertTrue(hasValidGtin(ScanHit(BarcodeFormat.RSS_EXPANDED, "(01)09501101530003(17)261231", null)))
        assertFalse(hasValidGtin(ScanHit(BarcodeFormat.RSS_EXPANDED, "(01)141982885759659", null)))
        assertTrue(hasValidGtin(ScanHit(BarcodeFormat.RSS_EXPANDED, "(10)12A", null)))
    }

    /** [kind] with [scale] pixels per module on a wide margin, low in contrast, darker to one side and noisy. */
    private fun photo(text: String, kind: BarcodeKind, scale: Int, seed: Long): Triple<IntArray, Int, Int> {
        val m = encodeBarcode(text, kind)
        val rows = if (m.height == 1) 60 / scale else m.height
        val w = (m.width + 24) * scale
        val h = (rows + 24) * scale
        val r = Random(seed)
        val px = IntArray(w * h) { i ->
            val x = i % w / scale - 12
            val y = i / w / scale - 12
            val dark = x in 0 until m.width && y in 0 until rows && m.get(x, if (m.height == 1) 0 else y)
            val light = 1 - 0.4 * (i % w) / w
            val v = ((if (dark) 60 else 180) * light + r.nextGaussian() * 6).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return Triple(px, w, h)
    }

    @Test
    fun readsPoorPhotosWithoutInventingOtherCodes() {
        for ((kind, text) in listOf(
            BarcodeKind.QR to "https://example.com/a", BarcodeKind.DATA_MATRIX to "Lot 4711", BarcodeKind.AZTEC to "Ticket 99",
            BarcodeKind.EAN_13 to "4006381333931", BarcodeKind.EAN_8 to "96385074", BarcodeKind.UPC_E to "01234565", BarcodeKind.CODE_128 to "Item-128"
        )) {
            val (px, w, h) = photo(text, kind, 3, seed = 7)
            assertEquals(kind.symbology, listOf(text), decodeBarcodes(px, w, h).map { it.text })
        }
    }

    @Test
    fun picturesWithoutACodeGiveNothing() {
        for (seed in 1L..12L) {
            val r = Random(seed)
            val w = 480
            val h = 320
            val px = IntArray(w * h) { 0xFFDDDDDD.toInt() }
            // Short dark marks in rows, like text.
            repeat(700) {
                val x0 = r.nextInt(w - 8)
                val y0 = r.nextInt(h / 16) * 16
                val wide = 1 + r.nextInt(6)
                for (y in y0 until minOf(h, y0 + 10)) for (x in x0 until x0 + wide) px[y * w + x] = 0xFF202020.toInt()
            }
            assertEquals("seed $seed", emptyList<String>(), decodeBarcodes(px, w, h).map { it.text })
        }
    }

    @Test
    fun aCancelledScanStops() {
        var passes = 0
        val blank = IntArray(200 * 200) { -1 }
        val stopped = runCatching { decodeBarcodes(blank, 200, 200) { if (++passes == 3) error("cancelled") } }
        assertTrue(stopped.isFailure)
        assertEquals(3, passes)
    }

    @Test
    fun equalLabelsAboveAndBelowDoNotHideTheOneBetween() {
        val (a, w, h) = photo("Item-A1", BarcodeKind.CODE_128, 2, seed = 1)
        val (b, w2, _) = photo("Item-B2", BarcodeKind.CODE_128, 2, seed = 2)
        assertEquals(w, w2)
        assertEquals(setOf("Item-A1", "Item-B2"), decodeBarcodes(a + b + a, w, h * 3).map { it.text }.toSet())
    }

    @Test
    fun aCutOffItfCodeIsNotReadAsAShorterNumber() {
        val (px, w, h) = photo("91778774783564", BarcodeKind.ITF, 3, seed = 3)
        assertEquals(listOf("91778774783564"), decodeBarcodes(px, w, h).map { it.text })
        for (cut in w / 10 until w / 2 step 5) {
            val part = IntArray((w - cut) * h) { px[it / (w - cut) * w + cut + it % (w - cut)] }
            val found = decodeBarcodes(part, w - cut, h).map { it.text }
            assertTrue("cut at $cut: $found", found.isEmpty() || found == listOf("91778774783564"))
        }
    }

    @Test
    fun tinyImagesGiveNothing() {
        for ((w, h) in listOf(1 to 1, 300 to 1, 1 to 300, 2 to 300, 3 to 3)) assertTrue(decodeBarcodes(IntArray(w * h) { -1 }, w, h).isEmpty())
    }
}
