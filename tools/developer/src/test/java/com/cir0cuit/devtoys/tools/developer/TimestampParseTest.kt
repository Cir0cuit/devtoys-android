package com.cir0cuit.devtoys.tools.developer

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class TimestampParseTest {
    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)
    private val ams = ZoneId.of("Europe/Amsterdam")
    private fun parse(s: String) = parseTimestamp(s, ams)
    private fun kind(s: String) = english.of(parse(s)?.kind)

    @Test fun detectsUnitsByMagnitude() {
        assertEquals("Unix seconds", kind("1792186953"))
        assertEquals(Instant.ofEpochSecond(1792186953), parse("1792186953")?.instant)
        assertEquals(Instant.ofEpochMilli(1792186953123), parse("1792186953123")?.instant)
        assertEquals(Instant.ofEpochSecond(1792186953, 123_456_000), parse("1792186953123456")?.instant)
        assertEquals(".NET ticks", kind("621355968000000000"))
        assertEquals(Instant.EPOCH, parse("621355968000000000")?.instant)
        assertEquals(Instant.ofEpochSecond(1792186953, 1), parse("1792186953000000001")?.instant)
        assertEquals(Instant.ofEpochSecond(-1, 500_000_000), parse("-0.5")?.instant)
        assertEquals("Unix seconds", kind("1792186953.5"))
        // performance.timeOrigin in JavaScript: milliseconds with a fraction.
        assertEquals("Unix milliseconds", kind("1792186953123.5"))
        assertEquals(Instant.ofEpochSecond(1792186953, 123_500_000), parse("1792186953123.5")?.instant)
        assertEquals("Windows FILETIME / LDAP", kind("134366605530000000"))
        // 116444736000000000 is the FILETIME of the Unix epoch.
        assertEquals(Instant.EPOCH, parse("116444736000000000")?.instant)
    }

    @Test fun refusesExtremeValues() {
        assertEquals("Unix microseconds", kind("31556889864403199.0")) // Instant.MAX when read as seconds
        assertNull(parse("9999999999999999999.0"))
        assertNull(parseAs("31556889864403199", Epoch.UNIX_S, ams))
        assertNull(parse("9".repeat(5000) + ".5"))
        assertNull(parse("+99999999-01-01T00:00:00Z"))
    }

    @Test fun readsItsOwnRowsAndLogOffsets() {
        val t = Instant.parse("2026-10-16T19:42:33Z")
        val rows = timestampRows(t, ams, english).associate { (label, value) -> english.of(label) to value }
        assertEquals("2026-10-16 21:42:33 +02:00", rows["Local, Amsterdam"])
        assertEquals("2026-10-16 19:42:33 UTC", rows["UTC"])
        for (row in listOf("Local, Amsterdam", "UTC", "ISO 8601", "RFC 1123", "Unix seconds", "Unix milliseconds")) {
            assertEquals(row, t, parse(rows.getValue(row))?.instant)
        }
        for (s in listOf("2026-10-16T21:42:33+0200", "2026-10-16 21:42:33 +0200", "2026-10-16T21:42:33+02", "2026-10-16 19:42:33 GMT", "2026-10-16 19:42:33.000Z", "Fri, 16 Oct 2026 21:42:33 +0200")) {
            assertEquals(s, t, parse(s)?.instant)
        }
    }

    @Test fun convertLinesBecomeCalculateDates() {
        assertEquals("1700000000" to "1700000001", calculateDates(listOf("1700000000", "1700000001", "0"), null, ams))
        assertEquals("5" to "", calculateDates(listOf("5"), null, ams))
        // Calculate auto-detects, so a chosen epoch is resolved first: 0 in Cocoa is 2001-01-01.
        assertEquals("2001-01-01T00:00:00Z" to "nonsense", calculateDates(listOf("0", "nonsense"), Epoch.COCOA, ams))
    }

    @Test fun handOverKeepsTypedDates() {
        assertEquals("1" to "1", handOver("", "", "1"))
        assertEquals("2" to "2", handOver("1", "1", "2"))
        assertEquals("" to "", handOver("1", "1", ""))
        assertEquals("typed" to "1", handOver("typed", "1", "2"))
    }

    @Test fun nowExtendsAList() {
        assertEquals("9", withNow("1", "9"))
        assertEquals("9", withNow("", "9"))
        assertEquals("1\n2\n9", withNow("1\n2\n", "9"))
    }

    @Test fun readsDateText() {
        assertEquals(Instant.parse("2026-10-16T21:42:33Z"), parse("2026-10-16T23:42:33+02:00")?.instant)
        assertEquals(Instant.parse("2026-10-16T21:42:33Z"), parse("2026-10-16 21:42:33Z")?.instant)
        // No offset: read in the chosen zone, DST from the zone rules (CEST in October, CET in January).
        assertEquals(Instant.parse("2026-10-16T21:42:33Z"), parse("2026-10-16T23:42:33")?.instant)
        assertEquals(Instant.parse("2026-01-16T22:42:33Z"), parse("2026-01-16T23:42:33")?.instant)
        assertEquals(Instant.parse("2026-10-15T22:00:00Z"), parse("2026-10-16")?.instant)
        assertEquals(Instant.parse("2026-10-16T21:42:33Z"), parse("Fri, 16 Oct 2026 21:42:33 GMT")?.instant)
        assertNull(parse("tomorrow"))
    }

    @Test fun relative() {
        val now = Instant.parse("2026-10-16T12:00:00Z")
        assertEquals("now", relativeTime(now, now, english))
        assertEquals("in 3 hours", relativeTime(now.plusSeconds(3 * 3600 + 5), now, english))
        assertEquals("2 days ago", relativeTime(now.minusSeconds(2 * 86400), now, english))
        assertEquals("1 minute ago", relativeTime(now.minusSeconds(61), now, english))
    }
}
