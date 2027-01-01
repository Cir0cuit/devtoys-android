package com.cir0cuit.devtoys.tools.developer

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {
    private val english = EnglishStrings(R.string::class.java)

    private fun hex(c: Int?) = c?.let { "%08X".format(it) }

    @Test fun parsesHexForms() {
        assertEquals("FF6496FF", hex(parseColor("#6496FF")))
        assertEquals("FF6496FF", hex(parseColor("6496ff")))
        assertEquals("FFAABBCC", hex(parseColor("#abc")))
        assertEquals("88AABBCC", hex(parseColor("#abc8")))
        assertEquals("80112233", hex(parseColor("#11223380")))
        assertEquals("80112233", hex(parseColor("0x80112233"))) // Android order
        assertEquals("FF112233", hex(parseColor("0x112233")))
    }

    @Test fun parsesFunctionsAndNames() {
        assertEquals("FFFF0000", hex(parseColor("rgb(255, 0, 0)")))
        assertEquals("80FF0000", hex(parseColor("rgba(100%, 0%, 0%, 0.5)")))
        assertEquals("80FF0000", hex(parseColor("rgb(255 0 0 / 50%)")))
        assertEquals("FF00FF00", hex(parseColor("hsl(120, 100%, 50%)")))
        assertEquals("FF0000FF", hex(parseColor("hsla(240deg 100% 50% / 1)")))
        assertEquals("FF808080", hex(parseColor("hwb(0 50% 50%)")))
        assertEquals("FF6495ED", hex(parseColor("CornflowerBlue")))
        assertEquals("00000000", hex(parseColor("transparent")))
        assertEquals("FFFFFFFF", hex(parseColor("oklch(1 0 0)")))
        assertEquals("FFFF0000", hex(parseColor("oklch(0.62796 0.25768 29.234)")))
    }

    @Test fun parsesHsvLabLchCmykAndCompose() {
        assertEquals("FFFF0000", hex(parseColor("hsv(0, 100%, 100%)")))
        assertEquals("FF808080", hex(parseColor("hsb(120, 0%, 50.2%)")))
        assertEquals("80008000", hex(parseColor("hsva(120, 100%, 50%, 0.5)")))
        assertEquals("FFFF0000", hex(parseColor("cmyk(0%, 100%, 100%, 0%)")))
        assertEquals("FF000000", hex(parseColor("cmyk(0, 0, 0, 100)")))
        assertEquals("806496FF", hex(parseColor("Color(0x806496FF)")))
        // CSS Color 4 gives these for green (#008000) and for the percentages of a, b and chroma.
        assertNear(0xFF008000.toInt(), parseColor("lab(46.2775% -47.5621 48.5837)"))
        assertNear(0xFF008000.toInt(), parseColor("lch(46.2775% 67.9892 134.3912)"))
        assertEquals(parseColor("lab(50 62.5 -25)"), parseColor("lab(50% 50% -20%)"))
        assertEquals(parseColor("lch(50 30 200)"), parseColor("lch(50% 20% 200deg)"))
        assertEquals("FFFFFFFF", hex(parseColor("lab(100 40 40)")))
    }

    @Test fun parsesEveryAngleUnit() {
        val expected = parseColor("hsl(180, 50%, 50%)")
        listOf("180deg", "200grad", "0.5turn", "3.14159265rad").forEach { assertEquals(it, expected, parseColor("hsl($it 50% 50%)")) }
    }

    @Test fun hugeNumbersAreNoColorAndDoNotCrash() {
        listOf("hsl(1e999, 50%, 50%)", "hsl(1e308turn 50% 50%)", "oklch(0.5 0.1 1e999)", "lab(1e999 0 0)").forEach { assertNull(it, parseColor(it)) }
        listOf("oklch(0.5 1e300 40)", "oklab(0.5 1e308 1e308)", "lab(50 1e300 -1e300)", "lch(50 1e300 40)", "rgb(1e300, 0, 0)").forEach {
            assertNotNull(it, parseColor(it))
        }
    }

    @Test fun rejectsGarbage() {
        listOf("", "#12", "#12345", "rgb(1, 2)", "notacolor", "0x1234", "hsl(a, b, c)", "cmyk(1, 2, 3)", "color(0x12)").forEach { assertNull(it, parseColor(it)) }
    }

    private fun assertNear(expected: Int, actual: Int?, message: String = hex(expected)!!, tolerance: Int = 1) {
        assertNotNull(message, actual)
        listOf(::redOf, ::greenOf, ::blueOf).forEach { ch -> assertTrue("$message: ${hex(actual)}", kotlin.math.abs(ch(actual!!) - ch(expected)) <= tolerance) }
    }

    /** The rows are rounded: 0.05 degrees of hue at the chroma of blue is already two levels. */
    @Test fun primariesRoundTripThroughEveryNotation() {
        listOf(0x0000FF, 0xFFFF00, 0xFF0000, 0x00FF00, 0x00FFFF, 0xFF00FF, 0x000000, 0xFFFFFF, 0x808080, 0x0078D7).forEach { rgb ->
            val c = rgb or (0xFF shl 24)
            val rows = colorFormats(c, english).toMap()
            listOf("RGB", "HSL", "HSV", "HWB", "CMYK", "Lab", "LCH", "OKLab", "OKLCH", "Compose").forEach { assertNear(c, parseColor(rows.getValue(it)), "$it of ${hex(c)}", tolerance = 2) }
        }
    }

    @Test fun graysHaveNoHue() {
        assertEquals("lch(53.59 0 0)", colorFormats(0xFF808080.toInt(), english).toMap()["LCH"])
        assertEquals("lch(100 0 0)", colorFormats(0xFFFFFFFF.toInt(), english).toMap()["LCH"])
    }

    @Test fun namedTableHas148Colors() = assertEquals(148, CSS_NAMED_COLORS.size)

    @Test fun oklabAndLabOfRed() {
        val ok = toOklab(0xFFFF0000.toInt())
        assertEquals(0.62796, ok[0], 1e-3); assertEquals(0.22486, ok[1], 1e-3); assertEquals(0.12585, ok[2], 1e-3)
        val lab = toLab(0xFFFF0000.toInt())
        assertEquals(54.29, lab[0], 0.05); assertEquals(80.8, lab[1], 0.1); assertEquals(69.89, lab[2], 0.1)
    }

    @Test fun formatsRoundTripThroughParser() {
        val c = 0xFF6496FF.toInt()
        val rows = colorFormats(c, english).toMap()
        assertEquals("#6496FF", rows["Hex"])
        assertEquals("rgb(100, 150, 255)", rows["RGB"])
        assertEquals("Color(0xFF6496FF)", rows["Compose"])
        assertEquals((0xFF6496FF).toInt().toString(), rows["Android int"])
        assertEquals("≈ cornflowerblue", rows["Name"])
        listOf("RGB", "HSL", "HWB", "OKLCH", "OKLab").forEach { label ->
            val back = parseColor(rows.getValue(label))
            assertNotNull(label, back)
            listOf(::redOf, ::greenOf, ::blueOf).forEach { ch -> assertTrue(label, kotlin.math.abs(ch(back!!) - ch(c)) <= 1) }
        }
        assertEquals("rgba(100, 150, 255, 0.502)", colorFormats(0x806496FF.toInt(), english).toMap()["RGB"])
        assertEquals("#6496FF80", formatHex(0x806496FF.toInt()))
    }

    @Test fun contrastRatios() {
        assertEquals(21.0, contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 1e-9)
        assertEquals(1.0, contrastRatio(0xFF777777.toInt(), 0xFF777777.toInt()), 1e-9)
        assertEquals(4.48, contrastRatio(0xFF777777.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test fun suggestionReachesTarget() {
        val bg = 0xFFFFFFFF.toInt()
        val fixed = suggestForeground(0xFF6496FF.toInt(), bg, 4.5)!!
        assertTrue(contrastRatio(fixed, bg) >= 4.5)
        assertTrue(contrastRatio(fixed, bg) < 5.0) // closest passing shade, not just black
        assertNull(suggestForeground(0xFF777777.toInt(), 0xFF777777.toInt(), 21.0))
    }

    @Test fun ratioIsNeverRoundedUpToALimit() {
        val white = 0xFFFFFFFF.toInt()
        assertEquals("4.49:1", ratioText(contrastRatio(0xFF0078D7.toInt(), white))) // 4.4989
        assertEquals("21:1", ratioText(contrastRatio(0xFF000000.toInt(), white)))
    }

    @Test fun suggestionRaisesOpacityOnlyWhenNeeded() {
        val white = 0xFFFFFFFF.toInt()
        val fixed = suggestReadable(0x80000000.toInt(), white, 4.5)!!
        assertTrue(contrastRatio(fixed, white) >= 4.5)
        assertTrue("alpha ${alphaOf(fixed)}", alphaOf(fixed) in 129..150) // the least that works, not opaque
        assertEquals(suggestForeground(0xFF6496FF.toInt(), white, 4.5), suggestReadable(0xFF6496FF.toInt(), white, 4.5))
        assertNull(suggestReadable(0x80777777.toInt(), 0xFF777777.toInt(), 21.0))
    }

    @Test fun softenCapsContrast() {
        val white = 0xFFFFFFFF.toInt()
        val softened = softenForeground(0xFF000000.toInt(), white, COMFORT_MAX_CONTRAST)
        assertTrue(contrastRatio(softened, white) <= COMFORT_MAX_CONTRAST)
        assertTrue(contrastRatio(softened, white) > 14.0) // closest comfortable shade, not grey mush
        assertEquals(0xFF777777.toInt(), softenForeground(0xFF777777.toInt(), white, COMFORT_MAX_CONTRAST))
    }

    @Test fun scaleKeepsBaseAndGetsDarker() {
        val base = 0xFF3498DB.toInt()
        val scale = tintScale(base)
        assertEquals(SCALE_STEPS, scale.map { it.first })
        assertEquals(base, scale[5].second)
        val lightness = scale.map { toOklab(it.second)[0] }
        assertEquals(lightness.sortedDescending(), lightness)
        assertTrue(exportScale(scale, ScaleFormat.CSS).contains("--primary-500: #3498DB;"))
        assertTrue(exportScale(scale, ScaleFormat.COMPOSE).contains("val Primary500 = Color(0xFF3498DB)"))
    }

    @Test fun scaleStaysInOrderForExtremeBases() {
        listOf(0xFFFFFF, 0x000000, 0x0A0A0A, 0xF8F8F8, 0xFFFACD, 0x0000FF, 0xFFFF00).forEach { rgb ->
            val lightness = tintScale(rgb).map { toOklab(it.second)[0] }
            // 8-bit channels move the lightness by about 0.001.
            lightness.zipWithNext { a, b -> assertTrue("%06X: $lightness".format(rgb), b <= a + 0.002) }
        }
        assertEquals(11, tintScale(0x0A0A0A).map { it.second }.toSet().size)
    }

    @Test fun imagesAreSampledByPowersOfTwo() {
        assertEquals(1, sampleSize(1000, 800, 1024))
        assertEquals(1, sampleSize(2047, 10, 1024))
        assertEquals(2, sampleSize(1536, 2048, 1024))
        assertEquals(4, sampleSize(4096, 3072, 1024))
    }

    @Test fun colorVisionKeepsGrays() {
        ColorVision.entries.forEach { v ->
            val gray = v.simulate(0xFF808080.toInt())
            assertTrue(english.get(v.label), kotlin.math.abs(redOf(gray) - 128) <= 2 && kotlin.math.abs(blueOf(gray) - 128) <= 2)
        }
    }

    @Test fun monochromaticStaysClearOfBlackAndWhite() {
        for (v in listOf(0f, 0.1f, 0.3f, 0.5f, 0.55f, 0.6f, 0.8f, 0.9f, 1f)) {
            val base = floatArrayOf(270f, 0.5f, v)
            val mono = monochromatic(base)
            assertEquals(4, mono.size)
            assertTrue(mono.any { it === base })
            val others = mono.filter { it !== base }.map { it[2] }
            assertTrue("v=$v: $others", others.all { it in 0.149f..0.951f && kotlin.math.abs(it - v) > 0.1f })
            assertEquals(mono.map { it[2] }.sortedDescending(), mono.map { it[2] })
            assertTrue(mono.all { it[0] == 270f && it[1] == 0.5f })
        }
    }
}
