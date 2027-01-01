package com.cir0cuit.devtoys.tools.reference

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class UnitConverterTest {
    private val english = EnglishStrings(R.string::class.java)

    private fun convert(quantity: String, value: String, from: String, to: String): String {
        val units = QUANTITIES.first { english.get(it.name) == quantity }.units
        return formatQuantity(convertUnit(BigDecimal(value), units.first { it.symbol == from }, units.first { it.symbol == to }))
    }

    @Test fun bitPrefixes() {
        assertEquals("125000", convert("Data size", "1", "Mbit", "B"))
        assertEquals("1073741824", convert("Data size", "1", "GiB", "B"))
        assertEquals("1024", convert("Data size", "1", "Mibit", "Kibit"))
        assertEquals("125", convert("Data rate", "1", "Gbit/s", "MB/s"))
    }

    private fun parsed(text: String, decimal: Char = '.') = parseQuantity(text, decimal)?.stripTrailingZeros()?.toPlainString()

    @Test fun readsSeparators() {
        assertEquals("1500", parsed("1,500"))
        assertEquals("1.5", parsed("1,500", ','))
        listOf('.', ',').forEach { decimal ->
            assertEquals("1.5", parsed("1,5", decimal))
            assertEquals("1.5", parsed("1.5", decimal))
            assertEquals("0.5", parsed("0,500", decimal))
            assertEquals("1234.5", parsed("1,234.5", decimal))
            assertEquals("1234.5", parsed("1.234,5", decimal))
            assertEquals("1000000", parsed("1,000,000", decimal))
            assertEquals("1000000", parsed("1.000.000", decimal))
            assertEquals("-1234567", parsed("-12,34,567", decimal))
            assertEquals("1000.5", parsed("1\u202F000,5", decimal))
            assertEquals("2000", parsed("2e3", decimal))
            listOf("", "abc", "1,2,3", "1,234.567.8", "1.5f", "1e", "NaN", ".").forEach { assertNull(it, parsed(it, decimal)) }
        }
    }

    @Test fun flagsAmbiguousSeparators() {
        assertTrue(hasAmbiguousSeparator("1,500", '.'))
        assertTrue(hasAmbiguousSeparator("1.500", ','))
        assertTrue(hasAmbiguousSeparator("1,234.5", '.'))
        listOf("1.500", "1,5", "1500", "0,500").forEach { assertFalse(it, hasAmbiguousSeparator(it, '.')) }
    }

    @Test fun rejectsNumbersTooLargeToExpand() {
        listOf("1e9999999", "1e-9999999", "1e401", "1e99999999999").forEach { assertThrows(it, ArithmeticException::class.java) { parseQuantity(it, '.') } }
        assertEquals(BigDecimal.ZERO, parseQuantity("0e999999999", '.'))
        assertEquals("1e399", formatQuantity(parseQuantity("1e399", '.')!!))
    }

    @Test fun isoDurations() {
        fun seconds(s: String) = parseIsoDuration(s)?.stripTrailingZeros()?.toPlainString()
        assertEquals("5400", seconds("PT1H30M"))
        assertEquals("1209600", seconds("P2W"))
        assertEquals("-3600", seconds("-PT1H"))
        assertEquals("-3600", seconds("pt-1h"))
        assertEquals("1.5", seconds("PT1.5S"))
        listOf("90", "P", "PT", "Pizza", "P1H").forEach { assertNull(it, seconds(it)) }
        listOf("P1Y", "P3M", "P1Y2M3DT4H").forEach { assertThrows(it, IllegalArgumentException::class.java) { parseIsoDuration(it) } }
    }

    @Test fun temperatures() {
        assertEquals("-40", convert("Temperature", "-40", "°C", "°F"))
        assertEquals("212", convert("Temperature", "100", "°C", "°F"))
        assertEquals("0", convert("Temperature", "-273.15", "°C", "K"))
    }

    @Test fun changingTheSignMovesTheCursorAlong() {
        fun toggled(text: String, cursor: Int) = toggleSign(TextFieldValue(text, TextRange(cursor))).let { it.text to it.selection.start }
        assertEquals("-" to 1, toggled("", 0))
        assertEquals("-40" to 3, toggled("40", 2))
        assertEquals("-40" to 1, toggled("40", 0))
        assertEquals("40" to 1, toggled("-40", 2))
        assertEquals("40" to 0, toggled("-40", 0))
        assertEquals("-40" to 3, toggled("+40", 3))
        assertEquals("40" to 2, toggled(" \u221240", 4))
    }

    @Test fun symbolsAreUnique() {
        QUANTITIES.forEach { q -> assertEquals(q.id, q.units.size, q.units.map { it.symbol }.toSet().size) }
    }
}
