package com.cir0cuit.devtoys.tools.developer

import com.cir0cuit.devtoys.core.testing.EnglishStrings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64

class JwtLogicTest {
    private val english = EnglishStrings(R.string::class.java, R.plurals::class.java)
    private val sample = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c"

    private fun pem(type: String, der: ByteArray) =
        "-----BEGIN $type-----\n" + Base64.getMimeEncoder().encodeToString(der) + "\n-----END $type-----"

    private fun b64u(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

    private fun keys(alg: String, spec: Any): KeyPair = KeyPairGenerator.getInstance(alg).run {
        if (spec is Int) initialize(spec) else initialize(spec as ECGenParameterSpec)
        generateKeyPair()
    }

    @Test fun extractsTokensFromHeadersUrlsAndJson() {
        assertEquals(listOf(sample), extractTokens("Authorization: Bearer $sample\r\nHost: x"))
        assertEquals(listOf(sample), extractTokens("https://app/cb#id_token=$sample&state=1"))
        assertEquals(listOf(sample), extractTokens("Cookie: session=$sample; theme=dark"))
        assertEquals(listOf(sample), extractTokens("Token: $sample."))
        assertEquals(2, extractTokens("""{"id_token":"$sample","access_token":"eyJhbGciOiJub25lIn0.eyJhIjoxfQ."}""").size)
        assertEquals(listOf("abc"), extractTokens("bearer abc"))
        assertTrue(extractTokens("  ").isEmpty())
    }

    @Test fun decodesAndRejectsMalformed() {
        val jwt = decodeJwt(sample)
        assertEquals("John Doe", jwt.payload!!["name"])
        assertEquals(32, jwt.signatureBytes)
        assertTrue(english.of(runCatching { decodeJwt("abc") }.exceptionOrNull())!!.startsWith("Not a JWT"))
    }

    @Test fun claimRowsAndWarnings() {
        val jwt = DecodedJwt(jsonObject("""{"alg":"none","kid":"k1"}"""), jsonObject("""{"exp":1000,"aud":["a","b"]}"""), 0)
        val rows = jwtClaimRows(jwt, Instant.ofEpochSecond(4600), ZoneOffset.UTC, english).toMap()
        assertEquals("1970-01-01 00:16:40 +00:00 (expired 1 hour ago)", rows["Expires (exp)"])
        assertEquals("a, b", rows["Audience (aud)"])
        assertEquals("k1", rows["Key ID (kid)"])
        assertEquals("none, signature empty", rows["Algorithm (alg)"])
        assertTrue(english.of(jwtWarning(jwt))!!.startsWith("alg is none"))
        assertEquals(null, jwtNote(jwt))
    }

    @Test fun verifiesHmacSample() {
        assertTrue(verifyJwt(sample, "your-256-bit-secret", false).valid)
        assertFalse(verifyJwt(sample, "wrong", false).valid)
        val b64 = Base64.getEncoder().encodeToString("your-256-bit-secret".toByteArray())
        assertTrue(verifyJwt(sample, b64, true).valid)
        assertTrue(verifyJwt(sample, """{"kty":"oct","k":"${b64u("your-256-bit-secret".toByteArray())}"}""", false).valid)
    }

    @Test fun signsAndVerifiesEveryAlgorithm() {
        val rsa = keys("RSA", 2048)
        val ec = mapOf("ES256" to "secp256r1", "ES384" to "secp384r1", "ES512" to "secp521r1").mapValues { keys("EC", ECGenParameterSpec(it.value)) }
        for (alg in JWT_SIGN_ALGS) {
            val pair = if (alg.startsWith("ES")) ec.getValue(alg) else rsa
            val (priv, pub) = if (alg.startsWith("HS")) "s3cret" to "s3cret"
            else pem("PRIVATE KEY", pair.private.encoded) to pem("PUBLIC KEY", pair.public.encoded)
            val token = signJwt("{}", """{"sub":"x","url":"https://a/b"}""", alg, priv, false)
            assertTrue(alg, verifyJwt(token, pub, false).valid)
            val parts = token.split(".")
            assertEquals("https://a/b", decodeJwt(token).payload!!["url"])
            val tampered = parts[0] + "." + b64u("""{"sub":"y"}""".toByteArray()) + "." + parts[2]
            assertFalse(alg, verifyJwt(tampered, pub, false).valid)
        }
    }

    @Test fun verifiesWithJwkAndJwkSet() {
        val ec = keys("EC", ECGenParameterSpec("secp256r1"))
        val token = signJwt("""{"kid":"b"}""", "{}", "ES256", pem("PRIVATE KEY", ec.private.encoded), false)
        val w = (ec.public as ECPublicKey).w
        fun coord(v: BigInteger) = b64u(v.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else ByteArray(32 - it.size) + it })
        val jwk = """{"kty":"EC","crv":"P-256","kid":"b","x":"${coord(w.affineX)}","y":"${coord(w.affineY)}"}"""
        assertTrue(verifyJwt(token, jwk, false).valid)
        assertTrue(verifyJwt(token, """{"keys":[{"kty":"oct","kid":"a","k":"AA"},$jwk]}""", false).valid)

        val rsa = keys("RSA", 2048)
        val rsToken = signJwt("{}", "{}", "RS256", pem("PRIVATE KEY", rsa.private.encoded), false)
        val pub = rsa.public as RSAPublicKey
        fun unsigned(v: BigInteger) = b64u(v.toByteArray().let { if (it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it })
        assertTrue(verifyJwt(rsToken, """{"kty":"RSA","n":"${unsigned(pub.modulus)}","e":"${unsigned(pub.publicExponent)}"}""", false).valid)
    }

    @Test fun keyMismatchAndNoneExplainTheProblem() {
        val rsa = keys("RSA", 2048)
        val pub = pem("PUBLIC KEY", rsa.public.encoded)
        assertTrue(english.of(verifyJwt(sample, pub, false).message)!!.contains("shared secret"))
        val es = signJwt("{}", "{}", "ES256", pem("PRIVATE KEY", keys("EC", ECGenParameterSpec("secp256r1")).private.encoded), false)
        assertFalse(verifyJwt(es, pub, false).valid)
        assertFalse(verifyJwt("eyJhbGciOiJub25lIn0.eyJhIjoxfQ.", "x", false).valid)
    }

    @Test fun ecdsaSignatureFormatRoundTrips() {
        val raw = ByteArray(64) { (it + 1).toByte() }.also { it[0] = 0x80.toByte(); it[32] = 0 }
        assertTrue(raw.contentEquals(derToJose(joseToDer(raw), 32)))
        val big = ByteArray(132) { 0xff.toByte() }
        assertTrue(big.contentEquals(derToJose(joseToDer(big), 66)))
    }

    @Test fun setClaimAddsTimestamp() {
        assertEquals(1700000000L, JSONObject(setClaim("""{"sub":"x"}""", "exp", 1700000000L)).getLong("exp"))
    }

    @Test fun rejectsTextAfterTheJsonObject() {
        val reason = english.of(runCatching { signJwt("{}", """{"sub":"x"}xx""", "HS256", "secret", false) }.exceptionOrNull()).orEmpty()
        assertTrue(reason, reason.contains("after the closing brace"))
        assertTrue(runCatching { signJwt("""{"kid":"a"} x""", "{}", "HS256", "secret", false) }.isFailure)
        assertTrue(runCatching { setClaim("""{"sub":"x"}}""", "exp", 1L) }.isFailure)
        // Whitespace around the object is fine.
        assertTrue(runCatching { signJwt("{}", "  {\"sub\":\"x\"}\n ", "HS256", "secret", false) }.isSuccess)
    }

    @Test fun signingKeepsTheKeyOrder() {
        // The jwt.io example: any other order of the claims gives a different token.
        val payload = "{\"sub\": \"1234567890\", \"name\": \"John Doe\", \"iat\": 1516239022}"
        assertEquals(sample, signJwt("{\"alg\":\"none\",\"typ\":\"JWT\"}", payload, "HS256", "your-256-bit-secret", false))
        assertEquals("{\n  \"sub\": \"1234567890\",\n  \"name\": \"John Doe\",\n  \"iat\": 1516239022\n}", jwtPrettyJson(decodeJwt(sample).payload!!))
        assertEquals("""{"b":[1,{"d":null,"c":[]}],"a":"x\\/\"\n"}""", writeJson(jsonObject("""{"b":[1,{"d":null,"c":[]}],"a":"x\\/\"\n"}""")))
    }

    @Test fun joinsATokenBrokenOverLines() {
        assertEquals(listOf(sample), extractTokens(sample.chunked(60).joinToString("\r\n  ")))
        assertEquals(listOf(sample), extractTokens("Bearer " + sample.chunked(76).joinToString("\n") + "\n"))
        val other = "eyJhbGciOiJub25lIn0.eyJhIjoxfQ.c2ln"
        assertEquals(listOf(sample, other), extractTokens("$sample\n$other"))
        // The JWE of RFC 7516 appendix A.3, shortened: five parts and "enc" in the header.
        val jwe = "eyJhbGciOiJBMTI4S1ciLCJlbmMiOiJBMTI4Q0JDLUhTMjU2In0.6KB707dM9YTIgHtLvtgWQ8mKwb.AxY8DCtDaGlsbGljb3RoZQ.KDlTtXchhZTGufMYmOYGS4HffxPS.U0m_YmjN04DJvceFICbCVQ"
        assertEquals(listOf(jwe), extractTokens(jwe.chunked(50).joinToString("\n")))
    }

    @Test fun textOnTheLineAfterATokenIsNotPartOfIt() {
        for (rest in listOf("\n\nrefresh_token_abc123", "\nyour-256-bit-secret", "\r\nab")) {
            assertEquals(listOf(sample), extractTokens(sample + rest))
            assertEquals(listOf(sample), extractTokens(sample.chunked(60).joinToString("\n") + rest))
        }
        assertEquals(listOf("eyJhbGciOiJub25lIn0.eyJhIjoxfQ."), extractTokens("eyJhbGciOiJub25lIn0.eyJhIjoxfQ.\nword"))
        // RFC 7518 section 3.3: an RS256 signature is as long as the key, here 2048 bits or 342 characters.
        val rs = b64u("""{"alg":"RS256"}""".toByteArray()) + ".e30." + "A".repeat(342)
        assertEquals(listOf(rs), extractTokens(rs.chunked(200).joinToString("\n")))
        assertEquals(listOf(rs), extractTokens(rs.chunked(200).joinToString("\n") + "\nword"))
    }

    @Test fun esAlgorithmsNeedTheirOwnCurve() {
        val p256 = keys("EC", ECGenParameterSpec("secp256r1"))
        val priv = pem("PRIVATE KEY", p256.private.encoded)
        assertEquals("ES384 needs a P-384 key.", english.of(runCatching { signJwt("{}", "{}", "ES384", priv, false) }.exceptionOrNull()))
        val parts = signJwt("{}", "{}", "ES256", priv, false).split(".")
        val es384 = b64u("""{"alg":"ES384"}""".toByteArray()) + ".${parts[1]}.${parts[2]}"
        assertEquals("ES384 needs a P-384 key.", english.of(verifyJwt(es384, pem("PUBLIC KEY", p256.public.encoded), false).message))
        val short = "${parts[0]}.${parts[1]}." + b64u(ByteArray(62) { 1 })
        assertTrue(english.of(verifyJwt(short, pem("PUBLIC KEY", p256.public.encoded), false).message)!!.contains("62 bytes"))
    }

    @Test fun picksTheFittingKeyFromASet() {
        val secret = b64u("your-256-bit-secret".toByteArray())
        val named = signJwt("""{"kid":"b"}""", "{}", "HS256", "your-256-bit-secret", false)
        assertTrue(verifyJwt(named, """{"keys":[{"kty":"oct","kid":"a","k":"AAAA"},{"kty":"oct","kid":"b","k":"$secret"}]}""", false).valid)
        // No kid in the token: every key of the right type is tried, also after one that cannot be loaded.
        assertTrue(verifyJwt(sample, """{"keys":[{"kty":"EC"},{"kty":"oct"},{"kty":"oct","k":"AAAA"},{"kty":"oct","k":"$secret"}]}""", false).valid)
        assertFalse(verifyJwt(sample, """{"keys":[{"kty":"oct","k":"AAAA"}]}""", false).valid)
    }

    @Test fun verifiesTheEd25519ExampleOfRfc8037() {
        val token = "eyJhbGciOiJFZERTQSJ9.RXhhbXBsZSBvZiBFZDI1NTE5IHNpZ25pbmc.hgyY0il_MGCjP0JzlnLWG1PPOt7-09PGcvMg3AIbQR6dWbhijcNR4ki4iylGjg5BhVsPt9g7sVvpAr_MuM0KAg"
        val key = """{"kty":"OKP","crv":"Ed25519","x":"11qYAYKxCrfVS_7TyWQHOg7hcvPapiMlrwIaaPcHURo"}"""
        assertTrue(verifyJwt(token, """{"keys":[{"kty":"RSA"},$key]}""", false).valid)
    }

    @Test fun readsPemFromEnvFilesAndOneLine() {
        val rsa = keys("RSA", 2048)
        val priv = pem("PRIVATE KEY", rsa.private.encoded)
        val pub = pem("PUBLIC KEY", rsa.public.encoded)
        val token = signJwt("{}", "{}", "RS256", "\"" + priv.replace("\r\n", "\\n").replace("\n", "\\n") + "\\n\"", false)
        assertTrue(verifyJwt(token, pub.replace("\r\n", "\\n").replace("\n", "\\n"), false).valid)
        assertTrue(verifyJwt(token, pub.replace("\r\n", " ").replace("\n", " "), false).valid)
    }

    @Test fun wrongKeyTypeForSigningIsExplained() {
        val ec = pem("PRIVATE KEY", keys("EC", ECGenParameterSpec("secp256r1")).private.encoded)
        assertTrue(english.of(runCatching { signJwt("{}", "{}", "RS256", ec, false) }.exceptionOrNull())!!.startsWith("This key cannot sign RS256."))
    }

    @Test fun lineBreakAfterTheSecretIsReported() {
        val verdict = verifyJwt(sample, "your-256-bit-secret\n", false)
        assertTrue(verdict.valid && english.of(verdict.message)!!.contains("line break"))
        val signedWithBreak = signJwt("{}", "{}", "HS256", "secret\n", false)
        assertEquals("Signature valid (HS256)", english.of(verifyJwt(signedWithBreak, "secret\n", false).message))
    }

    @Test fun missingExpiryIsANoteNotAWarning() {
        val jwt = decodeJwt(sample)
        assertEquals(null, jwtWarning(jwt))
        assertEquals("No exp claim, so the token never expires.", english.of(jwtNote(jwt)))
    }
}
