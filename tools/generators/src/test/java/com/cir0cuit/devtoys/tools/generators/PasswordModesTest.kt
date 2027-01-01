package com.cir0cuit.devtoys.tools.generators

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.log2

class PasswordModesTest {
    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)
    private val allSets = listOf(PASSWORD_UPPER, PASSWORD_LOWER, PASSWORD_DIGITS, PASSWORD_SYMBOLS)

    @Test
    fun minEachIsHonoured() {
        val rng = Random(1)
        repeat(1_000) {
            val pw = generatePassword(8, allSets, rng, minEach = 2)!!
            assertEquals(8, pw.length)
            for (s in allSets) assertTrue(pw.count { it in s } >= 2)
        }
    }

    @Test
    fun noRepeatGivesDistinctCharacters() {
        val rng = Random(2)
        repeat(500) {
            val pw = generatePassword(10, listOf(PASSWORD_DIGITS), rng, noRepeat = true)!!
            assertEquals(10, pw.toSet().size)
        }
        assertNull(generatePassword(11, listOf(PASSWORD_DIGITS), rng, noRepeat = true))
    }

    @Test
    fun entropyAndStrength() {
        assertEquals(128.0, entropyBits(16, 256), 1e-9)
        assertEquals("Weak", english.get(strengthLabel(30.0)))
        assertEquals("Very strong", english.get(strengthLabel(100.0)))
        assertEquals("Less than a second to guess at 10 billion guesses per second.", english.of(crackTime(20.0)))
        assertEquals("More than a million years to guess at 10 billion guesses per second.", english.of(crackTime(128.0)))
        assertEquals("About 55 seconds to guess at 10 billion guesses per second.", english.of(crackTime(40.0)))
        // Thousands are grouped.
        assertEquals("About 350,270 years to guess at 10 billion guesses per second.", english.of(crackTime(1 + log2(1e10 * 31_557_600.0 * 350_270.0))))
    }

    @Test
    fun passwordBitsCountWhatTheRulesAllow() {
        assertEquals(8 * log2(10.0), passwordBits(8, listOf(PASSWORD_DIGITS)), 1e-9)
        assertEquals(log2(3_628_800.0), passwordBits(10, listOf(PASSWORD_DIGITS), noRepeat = true), 1e-9) // 10!
        assertEquals(88.38, passwordBits(26, listOf(PASSWORD_LOWER), noRepeat = true), 0.01) // 26!
        // 20! / 5!^4 * 26^15 * 10^5
        assertEquals(120.57, passwordBits(20, allSets, minEach = 5), 0.01)
        assertEquals(120.57, passwordBits(8, allSets, minEach = 5), 0.01) // raised to 20 characters
        // 27 strings of 3 over "abc", less 8 without c and 1 without a and b.
        assertEquals(log2(18.0), passwordBits(3, listOf("ab", "c")), 1e-9)
        // Permutations of "abc".
        assertEquals(log2(6.0), passwordBits(3, listOf("ab", "c"), noRepeat = true), 1e-9)
        assertEquals(0.0, passwordBits(8, emptyList()), 0.0)
    }

    @Test
    fun allowedSymbolsAreCleaned() {
        assertEquals(listOf(PASSWORD_LOWER, "!A?"), passwordSets(false, true, false, "!a A?😀!", false))
        assertEquals(listOf(PASSWORD_DIGITS), passwordSets(false, false, true, "😀 7", false))
        assertEquals(listOf("23456789", "#"), passwordSets(false, false, true, "|#", true))
        assertTrue(passwordSets(false, false, false, null, false).isEmpty())
    }

    @Test
    fun passphraseShape() {
        val words = listOf("alpha", "bravo", "charlie")
        val p = generatePassphrase(words, 5, ".", capitalize = true, addDigit = true, rng = Random(3))
        val parts = p.split(".")
        assertEquals(5, parts.size)
        assertTrue(parts.all { it[0].isUpperCase() })
        assertEquals(1, p.count { it.isDigit() })
    }

    @Test
    fun passphraseChunksKeepSeparatorsAndRejoin() {
        assertEquals(listOf("retiring.", "footpath.", "Cab3"), passphraseChunks("retiring.footpath.Cab3", "."))
        assertEquals(listOf("a ", "b"), passphraseChunks("a b", " "))
        val p = generatePassphrase(listOf("alpha", "bravo"), 6, "_", capitalize = false, addDigit = true, rng = Random(5))
        assertEquals(p, passphraseChunks(p, "_").joinToString(""))
    }

    @Test
    fun trivialPins() {
        for (pin in listOf("0000", "1234", "9876", "7890", "123456")) assertTrue(pin, isTrivialPin(pin))
        for (pin in listOf("1357", "2580", "1123")) assertFalse(pin, isTrivialPin(pin))
        val rng = Random(4)
        repeat(1_000) { assertFalse(isTrivialPin(generatePin(4, true, rng))) }
    }

    @Test
    fun bundledWordlistIsTheEffLargeList() {
        val words = File("src/main/assets/$EFF_WORDLIST_ASSET").useLines(block = ::parseWordlist)
        assertEquals(7776, words.size)
        assertEquals(7776, words.toSet().size)
        assertEquals("abacus", words.first())
        assertEquals(6 * 12.925, passphraseBits(words.size, 6, false), 0.01)
    }
}
