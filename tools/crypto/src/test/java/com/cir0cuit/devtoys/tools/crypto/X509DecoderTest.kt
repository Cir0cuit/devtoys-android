package com.cir0cuit.devtoys.tools.crypto

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.util.Base64

/** Expected values from `openssl x509 -fingerprint` and `openssl pkey -pubin -outform der | sha256 | base64`. */
class X509DecoderTest {

    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)

    // openssl req -x509 -newkey ec (P-256), CN=test.example, SAN DNS/IP/email, KU, EKU, CA:TRUE pathlen:2, valid to 2126.
    private val pem = """
        -----BEGIN CERTIFICATE-----
        MIIB3zCCAYWgAwIBAgIUalaUKlAsJlMOzWGsKOdERVSVY60wCgYIKoZIzj0EAwIw
        FzEVMBMGA1UEAwwMdGVzdC5leGFtcGxlMCAXDTI2MTAxNjIyMjcyNloYDzIxMjYw
        OTIyMjIyNzI2WjAXMRUwEwYDVQQDDAx0ZXN0LmV4YW1wbGUwWTATBgcqhkjOPQIB
        BggqhkjOPQMBBwNCAAR95FksVWcyeLg1uEkD1oiRlr39u+xlhNEPZmm3UQY78XuR
        yk6cHzRTZc63zpGmzKwt6eTQU6Sfx9RndGSutlSzo4GsMIGpMB0GA1UdDgQWBBTd
        mJtbe8M0BxV6sgw7kMDVnCTqgzAfBgNVHSMEGDAWgBTdmJtbe8M0BxV6sgw7kMDV
        nCTqgzAkBgNVHREEHTAbggx0ZXN0LmV4YW1wbGWHBAoAAAGBBWFAYi5jMA4GA1Ud
        DwEB/wQEAwIChDAdBgNVHSUEFjAUBggrBgEFBQcDAQYIKwYBBQUHAwIwEgYDVR0T
        AQH/BAgwBgEB/wIBAjAKBggqhkjOPQQDAgNIADBFAiEAuDHdk0k3ZgGplAOJYPMu
        vBYesVlJMwRaQGV0BXUZrMMCIHDEZ192xaxsAcvLBNHCduYuT0WZmymC+BNrz1MX
        MPGf
        -----END CERTIFICATE-----
    """.trimIndent()

    private val keyId = "DD:98:9B:5B:7B:C3:34:07:15:7A:B2:0C:3B:90:C0:D5:9C:24:EA:83"

    @Test
    fun decodesExtensionsFingerprintsAndPin() {
        val fields = parseCertificates(pem).certificates.single().fields(english).toMap()
        assertEquals("DNS:test.example, IP:10.0.0.1, email:a@b.c", fields["Subject alternative names"])
        assertEquals("digitalSignature, keyCertSign", fields["Key usage"])
        assertEquals("serverAuth, clientAuth", fields["Extended key usage"])
        assertEquals("CA, path length 2", fields["Basic constraints"])
        assertEquals("EC 256 bits", fields["Public key"])
        assertEquals("6A56942A502C26530ECD61AC28E74445549563AD", fields["Serial number"])
        assertEquals(
            "22:66:A0:FA:61:55:76:9E:60:F8:06:35:A8:FF:10:79:11:1F:C2:7B:B9:61:10:88:38:FE:C9:35:E9:00:0D:12",
            fields["SHA-256 fingerprint"],
        )
        assertEquals("1E:31:C8:D7:87:7B:9B:D0:0B:DB:B2:61:92:96:2B:CE:91:D7:94:85", fields["SHA-1 fingerprint"])
        assertEquals("fyYJmZwvNBPafp1bV4ThmAXibgwQgQ+Z5MCG+MiN8x0=", fields["Public key pin (SHA-256)"])
        assertEquals(keyId, fields["Subject key identifier"])
        assertEquals(keyId, fields["Authority key identifier"])
        assertTrue(fields["Status"]!!.startsWith("Valid"))
    }

    @Test
    fun serialKeepsLeadingZeroLikeOpenssl() {
        assertEquals("024D1A4B30D6E73EAD77A098CA08337743333673", serialHex(BigInteger("024D1A4B30D6E73EAD77A098CA08337743333673", 16)))
        assertEquals("01", serialHex(BigInteger.ONE))
    }

    @Test
    fun acceptsBareBase64BodyWithLineBreaks() {
        val body = pem.lines().filterNot { it.startsWith("-----") }.joinToString("\n")
        assertEquals(parseCertificates(pem).certificates.single(), parseCertificates(body).certificates.single())
    }

    @Test
    fun derFileBecomesPemAndRoundTrips() {
        val cert = parseCertificates(pem).certificates.single()
        val text = certificateFileToText(cert.encoded)
        assertTrue(text.startsWith("-----BEGIN CERTIFICATE-----\n"))
        assertEquals(cert, parseCertificates(text).certificates.single())
        assertEquals(cert, parseCertificates(cert.toPem()).certificates.single())
    }

    @Test
    fun pemFileIsKeptAsText() {
        assertEquals(pem, certificateFileToText(pem.toByteArray()))
    }

    @Test
    fun readsSeveralConcatenatedPemBlocks() {
        assertEquals(2, parseCertificates(pem + "\n" + pem).certificates.size)
    }

    @Test(expected = Exception::class)
    fun rejectsGarbage() {
        parseCertificates(Base64.getEncoder().encodeToString("not a certificate".toByteArray()))
    }

    @Test
    fun fingerprintsWrapOnlyAfterColons() {
        assertEquals("AB:\u200B0F:\u200B12", wrapAtColons("AB:0F:12"))
        assertEquals("12:30:45 UTC", wrapAtColons("12:30:45 UTC"))
    }

    @Test
    fun readsEveryBlockAroundOtherText() {
        // The shapes of cacert.pem, `openssl s_client -showcerts` and `openssl pkcs12` output.
        val text = "## CA bundle\r\n\r\nBag Attributes\n    friendlyName: a\n$pem\n\n 1 s:CN=test.example\n   i:CN=test.example\n" +
            pem.replace("\n", "\r\n") + "\r\n---\nServer certificate\n-----BEGIN PRIVATE KEY-----\nAAAA\n-----END PRIVATE KEY-----\n"
        val parsed = parseCertificates(text)
        assertEquals(2, parsed.certificates.size)
        assertEquals(0, parsed.unreadable)
    }

    @Test
    fun countsBlocksThatCannotBeRead() {
        val truncated = pem.substringBefore("-----END")
        val damaged = "-----BEGIN CERTIFICATE-----\nMIIB\n-----END CERTIFICATE-----"
        val parsed = parseCertificates("$truncated\n$pem\n$damaged")
        assertEquals(1, parsed.certificates.size)
        assertEquals(2, parsed.unreadable)
    }

    @Test
    fun readsPkcs7AndTrustedCertificateBlocks() {
        val expected = parseCertificates(pem).certificates.single()
        assertEquals(expected, parseCertificates(pkcs7).certificates.single())
        assertEquals(expected, parseCertificates(trusted).certificates.single())
        val der = Base64.getMimeDecoder().decode(pkcs7.lines().filterNot { it.startsWith("-----") }.joinToString(""))
        assertEquals(expected, parseCertificates(certificateFileToText(der)).certificates.single())
        // The form that large bundles need on Android 8 to 10.
        assertEquals(expected, readCertificates(toPem("PKCS7", der).toByteArray()).single())
    }

    @Test(expected = Exception::class)
    fun derFileWithoutACertificateIsRejected() {
        certificateFileToText(generateKeyPair(KeyType.EC_P256).private.encoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun privateKeyBlockIsNotACertificate() {
        parseCertificates(toPem("PRIVATE KEY", generateKeyPair(KeyType.EC_P256).private.encoded))
    }

    // openssl crl2pkcs7 -nocrl -certfile cert.pem
    private val pkcs7 = """
        -----BEGIN PKCS7-----
        MIICDgYJKoZIhvcNAQcCoIIB/zCCAfsCAQExADALBgkqhkiG9w0BBwGgggHjMIIB
        3zCCAYWgAwIBAgIUalaUKlAsJlMOzWGsKOdERVSVY60wCgYIKoZIzj0EAwIwFzEV
        MBMGA1UEAwwMdGVzdC5leGFtcGxlMCAXDTI2MTAxNjIyMjcyNloYDzIxMjYwOTIy
        MjIyNzI2WjAXMRUwEwYDVQQDDAx0ZXN0LmV4YW1wbGUwWTATBgcqhkjOPQIBBggq
        hkjOPQMBBwNCAAR95FksVWcyeLg1uEkD1oiRlr39u+xlhNEPZmm3UQY78XuRyk6c
        HzRTZc63zpGmzKwt6eTQU6Sfx9RndGSutlSzo4GsMIGpMB0GA1UdDgQWBBTdmJtb
        e8M0BxV6sgw7kMDVnCTqgzAfBgNVHSMEGDAWgBTdmJtbe8M0BxV6sgw7kMDVnCTq
        gzAkBgNVHREEHTAbggx0ZXN0LmV4YW1wbGWHBAoAAAGBBWFAYi5jMA4GA1UdDwEB
        /wQEAwIChDAdBgNVHSUEFjAUBggrBgEFBQcDAQYIKwYBBQUHAwIwEgYDVR0TAQH/
        BAgwBgEB/wIBAjAKBggqhkjOPQQDAgNIADBFAiEAuDHdk0k3ZgGplAOJYPMuvBYe
        sVlJMwRaQGV0BXUZrMMCIHDEZ192xaxsAcvLBNHCduYuT0WZmymC+BNrz1MXMPGf
        MQA=
        -----END PKCS7-----
    """.trimIndent()

    // openssl x509 -in cert.pem -trustout -addtrust serverAuth
    private val trusted = """
        Certificate may not verify: error certificate rejected
        Ignoring certificate rejection error
        -----BEGIN TRUSTED CERTIFICATE-----
        MIIB3zCCAYWgAwIBAgIUalaUKlAsJlMOzWGsKOdERVSVY60wCgYIKoZIzj0EAwIw
        FzEVMBMGA1UEAwwMdGVzdC5leGFtcGxlMCAXDTI2MTAxNjIyMjcyNloYDzIxMjYw
        OTIyMjIyNzI2WjAXMRUwEwYDVQQDDAx0ZXN0LmV4YW1wbGUwWTATBgcqhkjOPQIB
        BggqhkjOPQMBBwNCAAR95FksVWcyeLg1uEkD1oiRlr39u+xlhNEPZmm3UQY78XuR
        yk6cHzRTZc63zpGmzKwt6eTQU6Sfx9RndGSutlSzo4GsMIGpMB0GA1UdDgQWBBTd
        mJtbe8M0BxV6sgw7kMDVnCTqgzAfBgNVHSMEGDAWgBTdmJtbe8M0BxV6sgw7kMDV
        nCTqgzAkBgNVHREEHTAbggx0ZXN0LmV4YW1wbGWHBAoAAAGBBWFAYi5jMA4GA1Ud
        DwEB/wQEAwIChDAdBgNVHSUEFjAUBggrBgEFBQcDAQYIKwYBBQUHAwIwEgYDVR0T
        AQH/BAgwBgEB/wIBAjAKBggqhkjOPQQDAgNIADBFAiEAuDHdk0k3ZgGplAOJYPMu
        vBYesVlJMwRaQGV0BXUZrMMCIHDEZ192xaxsAcvLBNHCduYuT0WZmymC+BNrz1MX
        MPGfMAwwCgYIKwYBBQUHAwE=
        -----END TRUSTED CERTIFICATE-----
    """.trimIndent()
}
