package com.cir0cuit.devtoys.tools.reference

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReferenceLogicTest {
    private val english = EnglishStrings(R.string::class.java)
    private val sheets = cheatsheets(english)

    @Test
    fun placeholdersAreParsedAndFilled() {
        val cmd = "docker build -t <name>:<tag> . && echo <name>"
        assertEquals(listOf("name", "tag"), placeholdersIn(cmd))
        assertEquals("docker build -t app:<tag> . && echo app", fillPlaceholders(cmd, mapOf("name" to "app", "tag" to " ")))
        // Comparisons and redirects are not placeholders.
        assertEquals(emptyList<String>(), placeholdersIn("jq 'select(.a > 1)' | x < y"))
        assertEquals("a\$1b", fillPlaceholders("a<x>b", mapOf("x" to "\$1")))
    }

    @Test
    fun searchSpansAllCheatsheets() {
        val hits = searchCheatsheets(sheets, "worktree")
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { it.name.startsWith("Git · ") })
        assertTrue(searchCheatsheets(sheets, "port").map { it.name.substringBefore(" · ") }.toSet().size > 1)
        assertTrue(searchCheatsheets(sheets, "zzzz-no-match").isEmpty())
        // The name of a sheet or category finds everything on it.
        listOf("SQL", "Regex", "PowerShell", "systemd", "Kubernetes").forEach { title ->
            val all = sheets.first { it.title == title }.categories.sumOf { it.commands.size }
            val found = searchCheatsheets(sheets, title.lowercase()).filter { it.name.startsWith("$title · ") }.sumOf { it.commands.size }
            assertEquals(title, all, found)
        }
        assertTrue(searchCheatsheets(sheets, "docker compose").flatMap { it.commands }.any { it.command == "docker compose up -d" })
    }

    @Test
    fun cheatsheetKeysAreUnique() {
        assertEquals(sheets.size, sheets.map { it.title }.toSet().size)
        sheets.forEach { sheet ->
            assertEquals(sheet.title, sheet.categories.size, sheet.categories.map { it.name }.toSet().size)
            sheet.categories.forEach { cat ->
                assertEquals("${sheet.title}/${cat.name}", cat.commands.size, cat.commands.map { it.title }.toSet().size)
            }
        }
    }

    @Test
    fun httpSpecSections() {
        assertEquals("RFC 9110 §15.5.5", httpSpec(404, english))
        assertEquals("RFC 9110 §15.4.9", httpSpec(308, english))
        assertEquals("RFC 9110 §15.5.21", httpSpec(422, english))
        assertEquals("RFC 9110 §15.6.4", httpSpec(503, english))
        assertEquals("RFC 6585", httpSpec(429, english))
        assertEquals("Not standardized", httpSpec(599, english))
    }

    @Test
    fun httpFlagsAndFilters() {
        assertTrue(!httpHasBody(204) && !httpHasBody(304) && !httpHasBody(101) && httpHasBody(404))
        assertEquals(listOf(404), filterStatuses("404", httpStatuses(english)).flatMap { it.second }.map { it.code })
        assertEquals(listOf(413), filterStatuses("content too large", httpStatuses(english)).flatMap { it.second }.map { it.code })
        assertEquals(listOf(413), filterStatuses("payload too large", httpStatuses(english)).flatMap { it.second }.map { it.code })
        assertEquals(listOf(422), filterStatuses("unprocessable entity", httpStatuses(english)).flatMap { it.second }.map { it.code })
        assertTrue(filterHeaders("access-control", httpHeaders(english)).flatMap { it.second }.size >= 7)
        val headers = httpHeaders(english).flatMap { it.second }
        assertEquals(headers.size, headers.map { it.name }.toSet().size)
    }

    @Test
    fun mimeLookup() {
        assertEquals("image/jpeg", lookupMime("Photo.JPG").first().type)
        assertEquals("image/png", lookupMime(".png").first().type)
        assertEquals("application/json", lookupMime("json").first().type)
        assertTrue(lookupMime("image/").all { it.type.startsWith("image/") })
        assertEquals(lookupMime("image/"), lookupMime("image/*"))
        assertEquals("text/html", lookupMime("text/html; charset=utf-8").first().type)
        assertEquals("text/html", lookupMime("Content-Type: text/html; charset=utf-8").first().type)
        assertTrue(lookupMime("nope-nothing").isEmpty())
        assertEquals(MIME_TYPES.size, MIME_TYPES.map { it.type }.toSet().size)
    }

    @Test
    fun magicBytes() {
        fun detectFileType(header: ByteArray) = english.of(com.cir0cuit.devtoys.tools.reference.detectFileType(header))
        fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
        assertTrue(detectFileType(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0))!!.startsWith("PNG"))
        assertTrue(detectFileType("\u0000\u0000\u0000\u0018ftypheic".toByteArray(Charsets.ISO_8859_1))!!.startsWith("HEIC"))
        assertTrue(detectFileType("\u0000\u0000\u0000\u0018ftypisom".toByteArray(Charsets.ISO_8859_1))!!.startsWith("MP4"))
        assertTrue(detectFileType("RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.ISO_8859_1))!!.startsWith("WebP"))
        assertTrue(detectFileType(bytes(0x50, 0x4B, 0x03, 0x04))!!.startsWith("ZIP"))
        fun ftyp(brand: String) = detectFileType("\u0000\u0000\u0000\u0018ftyp$brand".toByteArray(Charsets.ISO_8859_1))!!
        assertTrue(ftyp("heix").startsWith("HEIC") && ftyp("hevc").startsWith("HEIC") && ftyp("msf1").startsWith("HEIF"))
        assertTrue("image/avif" in ftyp("avis"))
        listOf(0xFB, 0xFA, 0xF3, 0xF2, 0xE3, 0xE2).forEach { assertTrue(detectFileType(bytes(0xFF, it, 0x90, 0))!!.startsWith("MP3")) }
        assertTrue("Office" in detectFileType(bytes(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1))!!)
        assertTrue("image/jxl" in detectFileType(bytes(0, 0, 0, 0x0C, 0x4A, 0x58, 0x4C, 0x20, 0x0D, 0x0A, 0x87, 0x0A))!!)
        assertTrue(detectFileType(bytes(0x0A, 0x0D, 0x0D, 0x0A))!!.startsWith("pcapng"))
        assertTrue(detectFileType(bytes(0xFF, 0xFE, 0x41, 0))!!.startsWith("UTF-16"))
        assertNull(detectFileType(bytes(0x12, 0x34)))
        assertNull(detectFileType(ByteArray(0)))
        assertEquals("00 FF 10", toHex(bytes(0, 255, 16)))
    }

    @Test
    fun ports() {
        assertEquals(PORTS.size, PORTS.map { it.number }.toSet().size)
        assertEquals(5432, filterPorts("postgres", english).single().number)
        assertTrue(filterPorts("udp", english).all { "UDP" in it.protocol })
        val random = Random(42)
        repeat(1000) {
            val port = randomFreePort(random)
            assertTrue(port in 49152..65535)
            assertTrue(PORTS.none { it.number == port })
        }
    }
}
