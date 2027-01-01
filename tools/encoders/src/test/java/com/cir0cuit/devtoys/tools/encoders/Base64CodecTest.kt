package com.cir0cuit.devtoys.tools.encoders

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Base64CodecTest {

    private val english = EnglishStrings(R.string::class.java)

    private fun decode(s: String) = base64DecodeBytes(s).toString(Charsets.UTF_8)

    @Test
    fun rfc4648Vectors() {
        val vectors = listOf("" to "", "f" to "Zg==", "fo" to "Zm8=", "foo" to "Zm9v", "foob" to "Zm9vYg==", "fooba" to "Zm9vYmE=", "foobar" to "Zm9vYmFy")
        for ((plain, encoded) in vectors) {
            assertEquals(encoded, base64Encode(plain))
            assertEquals(plain, decode(encoded))
        }
    }

    @Test
    fun variants() {
        assertEquals("8J+YgMO/Pj8=", base64Encode("😀ÿ>?"))
        assertEquals("8J-YgMO_Pj8=", base64Encode("😀ÿ>?", urlSafe = true))
        assertEquals("8J-YgMO_Pj8", base64Encode("😀ÿ>?", urlSafe = true, padding = false))
        val wrapped = base64Encode("a".repeat(60), wrap = true)
        assertEquals(listOf(76, 4), wrapped.lines().map { it.length })
    }

    @Test
    fun decodeIsLenient() {
        assertEquals("😀ÿ>?", decode("8J-YgMO_Pj8"))
        assertEquals("😀ÿ>?", decode("8J+YgMO/Pj8="))
        assertEquals("foobar", decode(" Zm9v\nYmFy \r\n"))
        assertEquals("f", decode("Zg"))
        assertEquals("foobar", decode("data:text/plain;base64,Zm9vYmFy"))
        assertEquals("a".repeat(60), decode(base64Encode("a".repeat(60), wrap = true)))
    }

    @Test
    fun decodeKeepsBinary() {
        assertArrayEquals(byteArrayOf(-1, -2, 0), base64DecodeBytes("//4A"))
        assertNull(utf8OrNull(base64DecodeBytes("//4A")))
        // Valid UTF-8 but control characters (bytes 00..11): binary, not text.
        assertNull(utf8OrNull(base64DecodeBytes("AAECAwQFBgcICQoLDA0ODxAR")))
        assertEquals("a\tb\r\nc", utf8OrNull("a\tb\r\nc".toByteArray()))
    }

    @Test
    fun invalidInputIsRejectedWithAMessage() {
        for (bad in listOf("Zm9vY", "Zm9v!", "Zm9=v")) {
            try {
                base64DecodeBytes(bad)
                throw AssertionError("expected '$bad' to be rejected")
            } catch (e: IllegalArgumentException) {
                assertTrue(english.of(e)!!.isNotEmpty())
            }
        }
    }

    @Test
    fun invalidCharactersAreReportedBeforeLength() {
        fun message(s: String) = english.of(runCatching { base64DecodeBytes(s) }.exceptionOrNull())!!
        assertTrue(message("SGVsbG8$%").startsWith("This is not valid Base64"))
        assertTrue(message("Zm9vY").contains("too long or too short"))
    }

    @Test
    fun detectsFileTypes() {
        assertEquals("png", detectFileType(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D))?.second)
        assertEquals("gz", detectFileType(byteArrayOf(0x1F, 0x8B.toByte(), 8))?.second)
        assertNull(detectFileType(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun ordinaryWordsAreNotTakenForEncodedText() {
        // Both are valid Base64, but the bytes are neither text nor a known file type.
        assertFalse(isMeaningful(base64DecodeBytes("password")))
        assertFalse(isMeaningful(base64DecodeBytes("Hello world")))
        assertFalse(isMeaningful(hexDecodeBytes("cafe")))
        assertFalse(isMeaningful(base64DecodeBytes("  ")))
        assertTrue(isMeaningful(base64DecodeBytes("SGVsbG8=")))
        assertTrue(isMeaningful(base64DecodeBytes("iVBORw0KGgo=")))
    }

    @Test
    fun imageBodyDropsThePrefixAndUsesTheStandardAlphabet() {
        assertEquals("ab+/", imageBase64Body("data:image/png;base64,ab-_"))
        assertEquals("ab+/", imageBase64Body("ab+/"))
    }

    @Test
    fun exifOrientations() {
        // EXIF 2.3, tag 274: 1 upright, 3 upside down, 6 needs 90 degrees clockwise, 8 needs 270; 2, 4, 5 and 7 are mirrored.
        assertEquals(listOf(0, 0, 180, 180, 90, 90, 270, 270), (1..8).map { exifTransform(it).first })
        assertEquals(listOf(2, 4, 5, 7), (1..8).filter { exifTransform(it).second })
        assertEquals(0 to false, exifTransform(0))
    }
}
