package com.cir0cuit.devtoys.tools.reference

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import com.cir0cuit.devtoys.core.ui.UiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class MathEvaluatorTest {
    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)

    private fun rows(expr: String) = resultRows(evaluateExpression(expr)).associate { (label, value) -> english.get(label) to value }
    private fun decimal(expr: String) = rows(expr).getValue("Decimal")
    private fun hex(expr: String) = rows(expr)["Hex"]
    private fun error(expr: String) = english.of(assertThrows(expr, UiException::class.java) { evaluateExpression(expr) }).orEmpty()

    @Test fun precedence() {
        assertEquals("2048", decimal("(0xFF + 1) * 2 ^ 3"))
        assertEquals("14", decimal("2 + 3 * 4"))
        assertEquals("512", decimal("2 ^ 3 ^ 2"))
        assertEquals("-4", decimal("-2 ^ 2"))
        assertEquals("0.3", decimal("0.1 + 0.2"))
        assertEquals("0.33333333333333333333", decimal("1 / 3"))
        assertEquals("1", decimal("1 / 3 * 3"))
    }

    @Test fun largeWholeNumbersAreExact() {
        val max128 = "0x" + "F".repeat(32)
        listOf("2^128 - 1", "$max128 + 0", "$max128 * 1", "(1 << 128) - 1", "(2^256 - 2^128) / 2^128").forEach { assertEquals(it, max128, hex(it)) }
        assertEquals("0x1" + "0".repeat(64), hex("2^256"))
        assertEquals("0x8" + "0".repeat(49), hex("2^200 / 2"))
        assertEquals("0x1" + "0".repeat(512), hex("2^2048"))
        assertEquals("1180591620717411303424", decimal("2^70"))
        assertEquals("1267650600228229401496703205376", decimal("1 << 100"))
        assertEquals("4", decimal("(1 << 128) % 7")) // 2^128 = 2^2 mod 7
        assertEquals(BigInteger.TEN.pow(40).toString(), decimal("10^40"))
    }

    @Test fun roundedResultsDoNotLookExact() {
        assertEquals("3.3333333333333333333E+39", decimal("10^40 / 3"))
        assertEquals(null, hex("10^40 / 3"))
        assertEquals(null, hex("exp(80)"))
        assertEquals("0x4", hex("sqrt(16)"))
        assertEquals("1.1805916207174113034E+21", decimal("2^70 + 0.5"))
    }

    // Expected values from Python integers and its decimal module.
    @Test fun digitsOfLargeQuotientsAreRight() {
        assertEquals("0x93", hex("floor(2^128 / 1000) & 0xFF"))
        assertEquals("5", decimal("floor(2^128 / 10) % 10"))
        assertEquals("0x0", hex("2^128 - 2^128 / 10 * 10"))
        assertEquals("1", decimal("floor(10^40 / 3) % 7"))
        assertEquals("1.3333333333333333333", decimal("10^40 / 3 % 7"))
        assertEquals("0x" + (BigInteger.valueOf(3).pow(200) / BigInteger.valueOf(7).pow(20)).toString(16).uppercase(), hex("floor(3^200 / 7^20)"))
    }

    @Test fun uncertainDigitsAreNotUsed() {
        listOf("floor(exp(80)) & 0xFF", "exp(80) % 10", "floor(sqrt(2^129)) >> 3", "~round(exp(80))").forEach { assertTrue(it, "needs every digit" in error(it)) }
        assertTrue("no certain digit" in error("floor(sqrt(2^129)) - 26087635650665564424"))
        assertTrue("apart from zero" in error("1 / (1 - 1 / 3 * 3)"))
        assertEquals(null, hex("round(log2(5) * 10^20)"))
    }

    @Test fun roundingAFunctionMakesItExact() {
        assertEquals("147573952589676412928", decimal("1 << ceil(log2(10^20))")) // 2^67
        assertEquals("0x80000000000000000", hex("1 << ceil(log2(10^20))"))
        assertEquals("0x20000000000000000", hex("round(log2(5)) << 64"))
        assertEquals("1", decimal("floor(1 / 3 * 3)"))
        assertEquals("-140000000000000000098", decimal("ceil(-10000000000000000007 / (1 / 14))"))
        assertEquals("39", decimal("floor(log2(2^40 - 1))"))
        assertEquals("0x40000000000000000", hex("floor(10 / 3 + 1) << 64"))
    }

    @Test fun showsOnlyCertainDigits() {
        assertEquals("1.739274941520501E+18", decimal("exp(42)")) // 1739274941520501047.39
        assertEquals("2.6087635650665", decimal("sqrt(2^129)").take(15)) // 26087635650665564424.7
        assertTrue(decimal("sqrt(2^129)").endsWith("E+19"))
        assertEquals("18446744073709551616", decimal("sqrt(2^128)"))
        assertEquals("0x10000000000000000", hex("cbrt(2^192)"))
        assertEquals("1.4142135623730951", decimal("sqrt(2)"))
    }

    @Test fun log2OfPowersOfTwoIsWhole() {
        for (n in 0..1023) assertEquals("$n", decimal("log2(2^$n)"))
        assertEquals("31", decimal("log2(2^31) | 0"))
        assertTrue(decimal("log2(10)").startsWith("3.32192809488736"))
        assertTrue("undefined" in error("log2(0)"))
    }

    @Test fun hugeExponentsAreRejectedQuickly() {
        listOf("1e9999999", "1e-9999999", "sqrt(1e9999999)", "floor(1e99999999)", "1e99999 * 1e99999").forEach { assertTrue(it, "too large or too small" in error(it)) }
        assertTrue(error("sqrt(1e400)").length < 100)
        assertTrue(decimal("9999^9999").endsWith("E+39995")) // 9999 * log10(9999) = 39995.57
        assertEquals("1E+5000", decimal("1e5000"))
        assertEquals("0", decimal("0e999999"))
    }

    @Test fun wordsIgnoreCase() {
        assertEquals("6", decimal("5 XOR 3"))
        assertEquals("2", decimal("SQRT(4)"))
        assertFalse(error("5 xorx 3").isEmpty())
    }
}
