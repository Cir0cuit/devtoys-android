package com.cir0cuit.devtoys.tools.crypto

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException

class TextEncryptionTest {

    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)

    private val text = "Zażółć gęślą jaźń — hello"

    private fun decrypt(blob: String, gcm: Boolean, usePassword: Boolean, secret: String, iterations: Int) =
        decryptedText(decryptBytes(blob, gcm, usePassword, secret, iterations)).text

    private fun hex(s: String) = parseHex(s)

    @Test
    fun decryptsOpenSslOutput() {
        // printf 'hello world' | openssl enc -aes-256-cbc -pbkdf2 -iter 1000 -salt -base64 -pass pass:secret
        assertEquals("hello world", decrypt("U2FsdGVkX18wktG4Ada7ztC7MUDbnWtApHUFHRJOAaQ=", gcm = false, usePassword = true, secret = "secret", iterations = 1000))
    }

    @Test
    fun passwordRoundTrips() {
        for (gcm in listOf(true, false)) {
            val blob = encryptText(text, gcm, true, "pw", 1000)
            assertEquals(text, decrypt(blob, gcm, true, "pw", 1000))
            assertNotEquals(blob, encryptText(text, gcm, true, "pw", 1000))
        }
        assertTrue(encryptText(text, false, true, "pw", 1000).startsWith("U2FsdGVkX1"))
    }

    @Test
    fun rawKeyRoundTrips() {
        val hexKey = "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
        for (gcm in listOf(true, false)) {
            assertEquals(text, decrypt(encryptText(text, gcm, false, hexKey, 0), gcm, false, hexKey, 0))
        }
        val b64Key = "AAECAwQFBgcICQoLDA0ODw==" // 16 bytes
        assertEquals(text, decrypt(encryptText(text, true, false, b64Key, 0), true, false, b64Key, 0))
    }

    @Test
    fun wrongPasswordFailsAuthentication() {
        val blob = encryptText(text, true, true, "right", 1000)
        try {
            decrypt(blob, true, true, "wrong", 1000)
            fail()
        } catch (e: AEADBadTagException) {
            assertTrue(english.of(cipherErrorMessage(e, true))!!.startsWith("Authentication failed"))
        }
    }

    @Test(expected = BadPaddingException::class)
    fun tamperedCbcFails() {
        val key = "AAECAwQFBgcICQoLDA0ODw=="
        val blob = java.util.Base64.getDecoder().decode(encryptText("x", false, false, key, 0))
        // Flipping the last IV byte flips the last padding byte of the single block, so the padding check fails.
        blob[15] = (blob[15].toInt() xor 1).toByte()
        decrypt(java.util.Base64.getEncoder().encodeToString(blob), false, false, key, 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsShortKey() {
        parseRawAesKey("0011")
    }

    @Test
    fun nonBase64InputIsReportedAsSuch() {
        try {
            decrypt("meet at noon", true, true, "pw", 1000)
            fail()
        } catch (e: IllegalArgumentException) {
            assertTrue(english.of(e)!!.contains("not valid Base64"))
        }
    }

    @Test
    fun decryptsOpenSslOutputWithNonAsciiPasswordAndText() {
        // printf 'cześć' | openssl enc -aes-256-cbc -pbkdf2 -iter 1000 -base64 -pass pass:zażółć
        assertEquals("cześć", decrypt("U2FsdGVkX1+lYCmrH/rIfpzEDAcHDdneWDiRdMQnhZ8=", gcm = false, usePassword = true, secret = "zażółć", iterations = 1000))
    }

    @Test
    fun pbkdf2MatchesRfc7914Section11() {
        assertEquals(
            "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783",
            pbkdf2Sha256("passwd", "salt".toByteArray(), 1, 64).toLowerHex(),
        )
    }

    @Test
    fun gcmMatchesTestCase3OfTheGcmSpecification() {
        // McGrew and Viega, "The Galois/Counter Mode of Operation (GCM)", test case 3: iv, ciphertext and tag as this tool joins them.
        val blob = hex(
            "cafebabefacedbaddecaf888" +
                "42831ec2217774244b7221b784d0d49ce3aa212f2c02a4e035c17e2329aca12e" +
                "21d514b25466931c7d8f6a5aac84aa051ba30b396a0aac973d58e091473f5985" +
                "4d5c2af327cd64a62cf35abd2ba6fab4"
        )
        val plain = decryptBytes(formatBytes(blob, 2), gcm = true, usePassword = false, secret = "feffe9928665731c6d6a8f9467308308", iterations = 0)
        assertEquals(
            "d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a72" +
                "1c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b391aafd255",
            plain.toLowerHex(),
        )
        assertFalse(decryptedText(plain).isUtf8)
    }

    @Test
    fun bytesThatAreNotUtf8AreShownButFlagged() {
        assertTrue(decryptedText(text.toByteArray()).isUtf8)
        val latin1 = decryptedText("café".toByteArray(Charsets.ISO_8859_1))
        assertFalse(latin1.isUtf8)
        assertEquals("caf\uFFFD", latin1.text)
    }
}
