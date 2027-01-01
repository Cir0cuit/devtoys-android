package com.cir0cuit.devtoys.tools.developer

import androidx.annotation.StringRes
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiPlural
import com.cir0cuit.devtoys.core.ui.uiText
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.Key
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.interfaces.ECKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.PSSParameterSpec
import java.security.spec.RSAPublicKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal val JWT_SIGN_ALGS = listOf("HS256", "HS384", "HS512", "RS256", "RS384", "RS512", "PS256", "PS384", "PS512", "ES256", "ES384", "ES512")

// JWE (5 parts) first, then JWS (3 parts). Ends on a part, so a trailing sentence dot is not taken.
private val TOKEN_RE = Regex("""eyJ[\w-]+\.[\w-]*\.[\w-]+\.[\w-]+\.[\w-]+|eyJ[\w-]+\.[\w-]+\.[\w-]*""")

/** Tokens found anywhere in [text]: an Authorization header, cookie, redirect URL or JSON response. */
internal fun extractTokens(text: String): List<String> {
    val bare = text.trim().replace(Regex("^Bearer\\s+", RegexOption.IGNORE_CASE), "").trim()
    unwrapToken(bare)?.let { return listOf(it) }
    val found = TOKEN_RE.findAll(text).map { it.value }.distinct().toList()
    if (found.isNotEmpty()) return found
    return if (bare.isEmpty()) emptyList() else listOf(bare)
}

/** The single token in [text] when a terminal or mail program broke it over several lines, else null. */
private fun unwrapToken(text: String): String? {
    if (!text.startsWith("eyJ") || '\n' !in text && '\r' !in text) return null
    val lines = text.split(Regex("[ \\t]*[\\r\\n]+[ \\t]*"))
    val joined = lines.joinToString("")
    if (!TOKEN_RE.matches(joined)) return null
    val header = runCatching { jsonObject(b64urlText(joined.substringBefore('.'))) }.getOrNull()
    // Five parts are one encrypted token only when the header says so; otherwise these are two tokens.
    if (joined.count { it == '.' } != 2) return joined.takeIf { header != null && "enc" in header }
    // Lines after a complete signature are other text, such as the secret or a refresh token.
    val sizes = SIGNATURE_BYTES[header?.get("alg")] ?: RSA_SIGNATURE_BYTES
    val signatureStart = joined.lastIndexOf('.') + 1
    val end = lines.runningFold(0) { length, line -> length + line.length }
        .lastOrNull { end -> sizes.any { signatureStart + (it * 4 + 2) / 3 == end } }
    return joined.take(end ?: joined.length)
}

/** Signature length for each algorithm of fixed size (RFC 7518 sections 3.2, 3.4 and 3.6, RFC 8037 section 3.1). */
private val SIGNATURE_BYTES = mapOf(
    "none" to listOf(0), "HS256" to listOf(32), "HS384" to listOf(48), "HS512" to listOf(64),
    "ES256" to listOf(64), "ES384" to listOf(96), "ES512" to listOf(132), "EdDSA" to listOf(64)
)

/** An RSA signature is as long as the key: 1024, 2048, 3072 or 4096 bits. */
private val RSA_SIGNATURE_BYTES = listOf(128, 256, 384, 512)

internal class DecodedJwt(val header: JsonMap, val payload: JsonMap?, val signatureBytes: Int) {
    val alg get() = header["alg"] as? String ?: ""
}

/** The one object in [json], keys in their original order. Throws on anything else. */
internal fun jsonObject(json: String): JsonMap = parseJsonRoot(json) as JsonMap

/** Decodes one compact token; throws UiException with a message for the user. */
internal fun decodeJwt(token: String): DecodedJwt {
    val parts = token.split(".")
    requireUi(parts.size == 3 || parts.size == 5) { uiText(R.string.jwt_error_not_jwt) }
    val header = runCatching { jsonObject(b64urlText(parts[0])) }.getOrNull()
        ?: throw UiException(R.string.jwt_error_header)
    if (parts.size == 5) return DecodedJwt(header, null, 0)
    val payload = runCatching { jsonObject(b64urlText(parts[1])) }.getOrNull()
        ?: throw UiException(R.string.jwt_error_payload)
    val sig = runCatching { b64url(parts[2]).size }.getOrNull()
        ?: throw UiException(R.string.jwt_error_signature)
    return DecodedJwt(header, payload, sig)
}

internal fun jwtPrettyJson(o: JsonMap): String = writeJson(o, 2)

/** JSON text of [value] with keys in map order, on one line or indented by [indent] spaces per level. */
internal fun writeJson(value: Any?, indent: Int = 0, level: Int = 0): String {
    fun block(open: String, items: List<String>, close: String): String {
        if (items.isEmpty()) return open + close
        val end = if (indent == 0) "" else "\n" + " ".repeat(indent * level)
        val start = if (indent == 0) "" else end + " ".repeat(indent)
        return items.joinToString(",", open, end + close) { start + it }
    }
    return when (value) {
        is JsonMap -> block("{", value.map { (k, v) -> "\"${quoteLiteral(k)}\":" + (if (indent == 0) "" else " ") + writeJson(v, indent, level + 1) }, "}")
        is JSONArray -> block("[", List(value.length()) { writeJson(value.opt(it), indent, level + 1) }, "]")
        is String -> "\"${quoteLiteral(value)}\""
        is Number -> JSONObject.numberToString(value)
        else -> value.toString()
    }
}

private val TIME_CLAIMS = listOf(
    "exp" to R.string.jwt_claim_exp, "nbf" to R.string.jwt_claim_nbf, "iat" to R.string.jwt_claim_iat,
    "auth_time" to R.string.jwt_claim_auth_time, "updated_at" to R.string.jwt_claim_updated_at
)
private val PAYLOAD_CLAIMS = listOf(
    "iss" to R.string.jwt_claim_iss, "sub" to R.string.jwt_claim_sub, "aud" to R.string.jwt_claim_aud, "azp" to R.string.jwt_claim_azp,
    "jti" to R.string.jwt_claim_jti, "scope" to R.string.jwt_claim_scope, "scp" to R.string.jwt_claim_scp, "cnf" to R.string.jwt_claim_cnf
)
private val HEADER_CLAIMS = listOf("typ" to R.string.jwt_claim_typ, "kid" to R.string.jwt_claim_kid, "x5t" to R.string.jwt_claim_x5t)

/** Labeled rows: algorithm, known header and registered claims with meanings, and dates with a relative time. */
internal fun jwtClaimRows(jwt: DecodedJwt, now: Instant, zone: ZoneId, strings: Strings): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    val alg = jwt.alg.ifEmpty { strings.get(R.string.jwt_alg_missing) }
    rows += strings.get(R.string.jwt_claim_alg) to when {
        jwt.payload == null -> strings.get(R.string.jwt_alg_encrypted, alg)
        jwt.signatureBytes == 0 -> strings.get(R.string.jwt_alg_signature_empty, alg)
        else -> strings.plural(R.plurals.jwt_alg_signature_size, jwt.signatureBytes, alg, jwt.signatureBytes)
    }
    for ((name, label) in HEADER_CLAIMS) jwt.header[name]?.let { rows += strings.get(label) to claimText(it) }
    val payload = jwt.payload ?: return rows
    val format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss xxx").withZone(zone)
    for ((name, label) in TIME_CLAIMS) {
        val seconds = (payload[name] as? Number)?.toLong() ?: continue
        val t = runCatching { Instant.ofEpochSecond(seconds) }.getOrNull() ?: continue
        val date = runCatching { format.format(t) }.getOrNull() ?: continue
        val relative = relativeTime(t, now, strings)
        val text = when {
            name == "exp" && t.isBefore(now) -> R.string.jwt_time_expired
            name == "nbf" && t.isAfter(now) -> R.string.jwt_time_not_yet_valid
            else -> R.string.jwt_time
        }
        rows += strings.get(label) to strings.get(text, date, relative)
    }
    for ((name, label) in PAYLOAD_CLAIMS) payload[name]?.let { rows += strings.get(label) to claimText(it) }
    return rows
}

private fun claimText(v: Any): String = when (v) {
    is JSONArray -> (0 until v.length()).joinToString(", ") { claimText(v.opt(it)) }
    is JsonMap -> writeJson(v)
    else -> v.toString()
}

/** What is wrong with the token itself. */
internal fun jwtWarning(jwt: DecodedJwt): UiText? = when {
    jwt.alg.equals("none", ignoreCase = true) -> uiText(R.string.jwt_warning_none)
    jwt.alg.isEmpty() -> uiText(R.string.jwt_warning_no_alg)
    else -> null
}

/** What is worth knowing about a token that is fine. */
internal fun jwtNote(jwt: DecodedJwt): UiText? =
    if (jwt.payload != null && "exp" !in jwt.payload) uiText(R.string.jwt_note_no_exp) else null

/** True for algorithms checked with a public key; the others use a shared secret. */
internal fun usesPublicKey(alg: String) = alg.take(2) in setOf("RS", "PS", "ES", "Ed")

internal data class JwtVerdict(val valid: Boolean, val message: UiText)

/** Checks the signature with an HMAC secret, a PEM public key or certificate, or a JWK / JWK set. */
internal fun verifyJwt(token: String, keyText: String, secretIsBase64: Boolean): JwtVerdict {
    val parts = token.split(".")
    if (parts.size != 3) return JwtVerdict(false, uiText(R.string.jwt_verdict_not_signed))
    val header = runCatching { JSONObject(b64urlText(parts[0])) }.getOrElse { return JwtVerdict(false, uiText(R.string.jwt_verdict_header)) }
    val alg = header.optString("alg", "")
    if (alg.equals("none", ignoreCase = true)) return JwtVerdict(false, uiText(R.string.jwt_verdict_none))
    val data = "${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)
    return try {
        val sig = b64url(parts[2])
        val kid = header.optString("kid", "")
        fun hmacMatches(key: String) =
            anyPasses(hmacSecrets(key, secretIsBase64, alg, kid)) { load -> MessageDigest.isEqual(hmac(alg, load(), data), sig) }
        val copiedLine = keyText.trimEnd('\r', '\n')
        val ok = if (alg.startsWith("HS")) hmacMatches(keyText) else {
            signer(alg) // an unknown alg is reported before anything about the key
            anyPasses(publicKeys(keyText, alg, kid)) { load ->
                val key = load()
                checkCurve(key, alg)
                requireUi(!alg.startsWith("ES") || sig.size == 2 * ecSize(alg)) {
                    uiPlural(R.plurals.jwt_error_signature_size, sig.size, sig.size, alg, 2 * ecSize(alg))
                }
                signer(alg).run { initVerify(key); update(data); verify(if (alg.startsWith("ES")) joseToDer(sig) else sig) }
            }
        }
        when {
            ok -> JwtVerdict(true, uiText(R.string.jwt_verdict_valid, alg))
            alg.startsWith("HS") && copiedLine != keyText && copiedLine.isNotEmpty() && hmacMatches(copiedLine) ->
                JwtVerdict(true, uiText(R.string.jwt_verdict_valid_line_break, alg))
            else -> JwtVerdict(false, uiText(R.string.jwt_verdict_invalid))
        }
    } catch (e: NoSuchAlgorithmException) {
        JwtVerdict(false, if (alg.startsWith("Ed")) uiText(R.string.jwt_verdict_no_eddsa) else uiText(R.string.jwt_error_alg_device, alg))
    } catch (e: Exception) {
        JwtVerdict(false, e.takeIf { it is IllegalArgumentException }?.uiText()
            ?: uiText(R.string.jwt_verdict_wrong_key, alg))
    }
}

/**
 * True when one of [candidates] passes [check]. One that fails to load (say, a curve this device lacks)
 * must not hide another that fits, so its error only counts when no candidate could be checked.
 */
private fun <T> anyPasses(candidates: List<T>, check: (T) -> Boolean): Boolean {
    val results = candidates.map { runCatching { check(it) }.also { r -> if (r.getOrDefault(false)) return true } }
    if (results.none { it.isSuccess }) results.firstOrNull()?.getOrThrow()
    return false
}

/** Builds a signed compact token. [headerJson] gets alg set from [alg]. */
internal fun signJwt(headerJson: String, payloadJson: String, alg: String, keyText: String, secretIsBase64: Boolean): String {
    val header = jsonObjectOnly(headerJson.ifBlank { "{}" }, R.string.jwt_error_header_json, R.string.jwt_error_header_rest)
    val payload = jsonObjectOnly(payloadJson, R.string.jwt_error_payload_json, R.string.jwt_error_payload_rest)
    header["alg"] = alg
    header.putIfAbsent("typ", "JWT")
    fun part(o: JsonMap) = b64urlEncode(writeJson(o).toByteArray(Charsets.UTF_8))
    val input = part(header) + "." + part(payload)
    val data = input.toByteArray(Charsets.US_ASCII)
    val sig = try {
        if (alg.startsWith("HS")) hmac(alg, hmacSecrets(keyText, secretIsBase64, alg, header["kid"] as? String ?: "").first()(), data)
        else {
            val key = privateKey(keyText, alg)
            checkCurve(key, alg)
            signer(alg).run { initSign(key); update(data); sign() }.let { if (alg.startsWith("ES")) derToJose(it, ecSize(alg)) else it }
        }
    } catch (e: IllegalArgumentException) {
        throw e
    } catch (e: NoSuchAlgorithmException) {
        throw UiException(R.string.jwt_error_alg_device, alg)
    } catch (e: Exception) {
        throw UiException(R.string.jwt_error_cannot_sign, alg)
    }
    return input + "." + b64urlEncode(sig)
}

/** Returns [payloadJson] with [claim] set, pretty printed. */
internal fun setClaim(payloadJson: String, claim: String, value: Long): String {
    val payload = jsonObjectOnly(payloadJson.ifBlank { "{}" }, R.string.jwt_error_payload_json, R.string.jwt_error_payload_rest)
    return jwtPrettyJson(payload.also { it[claim] = value })
}

/** One JSON object and nothing after it, with messages for text typed by the user: [notObject] and [textAfter]. */
private fun jsonObjectOnly(text: String, @StringRes notObject: Int, @StringRes textAfter: Int): JsonMap {
    val tokener = OrderedTokener(text)
    val o = runCatching { tokener.nextValue() as JsonMap }
        .getOrElse { throw UiException(notObject) }
    requireUi(tokener.atEnd()) { uiText(textAfter) }
    return o
}

private fun b64url(s: String): ByteArray = Base64.getUrlDecoder().decode(s.trimEnd('='))
private fun b64urlText(s: String) = String(b64url(s), Charsets.UTF_8)
private fun b64urlEncode(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

private fun hmac(alg: String, secret: ByteArray, data: ByteArray): ByteArray {
    val name = when (alg) {
        "HS256" -> "HmacSHA256"; "HS384" -> "HmacSHA384"; "HS512" -> "HmacSHA512"
        else -> throw UiException(R.string.jwt_error_alg, alg)
    }
    requireUi(secret.isNotEmpty()) { uiText(R.string.jwt_error_secret_empty) }
    return Mac.getInstance(name).run { init(SecretKeySpec(secret, name)); doFinal(data) }
}

/** Loaders for the secret in [keyText], or for every candidate from a JWK set. */
private fun hmacSecrets(keyText: String, base64: Boolean, alg: String, kid: String): List<() -> ByteArray> {
    val t = keyText.trim()
    requireUi(!t.startsWith("-----BEGIN")) { uiText(R.string.jwt_error_secret_pem, alg) }
    if (t.startsWith("{")) return pickJwks(t, kid, alg).map { jwk ->
        {
            requireUi(jwk.optString("kty") == "oct") { uiText(R.string.jwt_error_secret_jwk, alg) }
            b64url(jwk.getString("k"))
        }
    }
    if (!base64) return listOf({ keyText.toByteArray(Charsets.UTF_8) })
    return listOf({
        runCatching { Base64.getDecoder().decode(t) }.recoverCatching { b64url(t) }
            .getOrElse { throw UiException(R.string.jwt_error_secret_base64) }
    })
}

private fun signer(alg: String): Signature {
    val bits = alg.drop(2)
    return when (alg.take(2)) {
        "RS" -> Signature.getInstance("SHA${bits}withRSA")
        "ES" -> Signature.getInstance("SHA${bits}withECDSA")
        // Android names it SHA256withRSA/PSS; desktop Java only has RSASSA-PSS with parameters.
        "PS" -> runCatching { Signature.getInstance("SHA${bits}withRSA/PSS") }.getOrElse {
            Signature.getInstance("RSASSA-PSS").apply {
                setParameter(PSSParameterSpec("SHA-$bits", "MGF1", MGF1ParameterSpec("SHA-$bits"), bits.toInt() / 8, 1))
            }
        }
        "Ed" -> Signature.getInstance("Ed25519")
        else -> throw UiException(R.string.jwt_error_alg_unknown, alg)
    }
}

private fun keyFactory(alg: String): KeyFactory = KeyFactory.getInstance(
    when (alg.take(2)) { "ES" -> "EC"; "Ed" -> "Ed25519"; else -> "RSA" }
)

private fun ecSize(alg: String) = when (alg) { "ES256" -> 32; "ES384" -> 48; else -> 66 }

/** RFC 7518 section 3.4 ties each ES algorithm to one curve; other libraries reject any other pairing. */
private fun checkCurve(key: Key, alg: String) {
    val bits = mapOf("ES256" to 256, "ES384" to 384, "ES512" to 521)[alg] ?: return
    requireUi(key !is ECKey || key.params.order.bitLength() == bits) { uiText(R.string.jwt_error_curve, alg, "P-$bits") }
}

/** [keyText] trimmed, and for PEM without the quotes and literal \n of a .env file or JSON string. */
private fun cleanKey(keyText: String): String {
    val t = keyText.trim()
    return if ("-----BEGIN" in t) t.trim('"', '\'').replace("\\r", "").replace("\\n", "\n").trim() else t
}

/** The bytes between the first BEGIN and END line, which may also be on one line. */
private fun pemBody(pem: String): ByteArray =
    Base64.getMimeDecoder().decode(pem.substringAfter("-----BEGIN").substringAfter("-----").substringBefore("-----"))

/** Loaders for the key in [keyText], or for every candidate from a JWK set. */
private fun publicKeys(keyText: String, alg: String, kid: String): List<() -> PublicKey> {
    val t = cleanKey(keyText)
    return if (t.startsWith("{")) pickJwks(t, kid, alg).map { { jwkPublicKey(it) } } else listOf({ publicKey(t, alg) })
}

private fun publicKey(t: String, alg: String): PublicKey {
    requireUi(t.isNotEmpty()) { uiText(R.string.jwt_error_public_empty) }
    return when {
        t.startsWith("-----BEGIN CERTIFICATE") ->
            CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(pemBody(t))).publicKey
        t.startsWith("-----BEGIN PUBLIC KEY") -> keyFactory(alg).generatePublic(X509EncodedKeySpec(pemBody(t)))
        t.startsWith("-----BEGIN RSA PUBLIC KEY") ->
            throw UiException(R.string.jwt_error_public_pkcs1, "openssl rsa -RSAPublicKey_in -in key.pem -pubout")
        t.contains("PRIVATE KEY") -> throw UiException(R.string.jwt_error_public_is_private)
        else -> throw UiException(R.string.jwt_error_public_format, alg)
    }
}

private const val PKCS8_COMMAND = "openssl pkcs8 -topk8 -nocrypt -in key.pem"

private fun privateKey(keyText: String, alg: String): PrivateKey {
    val t = cleanKey(keyText)
    requireUi(t.isNotEmpty()) { uiText(R.string.jwt_error_private_empty) }
    return when {
        t.startsWith("-----BEGIN PRIVATE KEY") -> keyFactory(alg).generatePrivate(PKCS8EncodedKeySpec(pemBody(t)))
        t.startsWith("-----BEGIN ENCRYPTED") -> throw UiException(R.string.jwt_error_private_encrypted, PKCS8_COMMAND)
        t.startsWith("-----BEGIN RSA PRIVATE") || t.startsWith("-----BEGIN EC PRIVATE") ->
            throw UiException(R.string.jwt_error_private_pkcs8, PKCS8_COMMAND)
        else -> throw UiException(R.string.jwt_error_private_format, alg)
    }
}

/** The JWK in [text], or the keys of a set that may fit [alg]: the one named [kid] when there is one. */
private fun pickJwks(text: String, kid: String, alg: String): List<JSONObject> {
    val o = runCatching { JSONObject(text) }.getOrElse { throw UiException(R.string.jwt_error_jwk_json) }
    val keys = o.optJSONArray("keys") ?: return listOf(o)
    val all = (0 until keys.length()).mapNotNull { keys.optJSONObject(it) }
    requireUi(all.isNotEmpty()) { uiText(R.string.jwt_error_jwk_empty) }
    val kty = when (alg.take(2)) { "HS" -> "oct"; "ES" -> "EC"; "Ed" -> "OKP"; else -> "RSA" }
    val fitting = all.filter { it.optString("kty") == kty }.ifEmpty { all }
    return fitting.filter { kid.isNotEmpty() && it.optString("kid") == kid }.ifEmpty { fitting }
}

// DER SubjectPublicKeyInfo prefixes; the raw key bytes follow.
private val SPKI_PREFIX = mapOf(
    "P-256" to "3059301306072a8648ce3d020106082a8648ce3d03010703420004",
    "P-384" to "3076301006072a8648ce3d020106052b8104002203620004",
    "P-521" to "30819b301006072a8648ce3d020106052b810400230381860004",
    "Ed25519" to "302a300506032b6570032100"
)
private val CURVE_SIZE = mapOf("P-256" to 32, "P-384" to 48, "P-521" to 66)

private fun jwkPublicKey(jwk: JSONObject): PublicKey = when (jwk.optString("kty")) {
    "RSA" -> KeyFactory.getInstance("RSA").generatePublic(
        RSAPublicKeySpec(BigInteger(1, b64url(jwk.getString("n"))), BigInteger(1, b64url(jwk.getString("e"))))
    )
    "EC" -> {
        val crv = jwk.optString("crv")
        val size = CURVE_SIZE[crv] ?: throw UiException(R.string.jwt_error_jwk_curve, crv)
        fun coord(name: String) = unsigned(BigInteger(1, b64url(jwk.getString(name))), size)
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(hex(SPKI_PREFIX.getValue(crv)) + coord("x") + coord("y")))
    }
    "OKP" -> KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(hex(SPKI_PREFIX.getValue("Ed25519")) + b64url(jwk.getString("x"))))
    "oct" -> throw UiException(R.string.jwt_error_jwk_secret)
    else -> throw UiException(R.string.jwt_error_jwk_type)
}

private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

/** Big-endian unsigned bytes of [v], left-padded to [size]. */
private fun unsigned(v: BigInteger, size: Int): ByteArray {
    val b = v.toByteArray().let { if (it.size > size && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
    requireUi(b.size <= size) { uiText(R.string.jwt_error_value_too_long) }
    return ByteArray(size - b.size) + b
}

/** JWS ECDSA signature (R || S) to the ASN.1 DER form Java expects. */
internal fun joseToDer(raw: ByteArray): ByteArray {
    requireUi(raw.isNotEmpty() && raw.size % 2 == 0) { uiText(R.string.jwt_error_signature_odd) }
    val n = raw.size / 2
    val out = ByteArrayOutputStream()
    for (half in listOf(raw.copyOfRange(0, n), raw.copyOfRange(n, raw.size))) {
        val i = BigInteger(1, half).toByteArray()
        out.write(0x02); out.write(i.size); out.write(i)
    }
    val body = out.toByteArray()
    val len = if (body.size < 128) byteArrayOf(body.size.toByte()) else byteArrayOf(0x81.toByte(), body.size.toByte())
    return byteArrayOf(0x30) + len + body
}

/** ASN.1 DER ECDSA signature to the JWS form (R || S, each [size] bytes). */
internal fun derToJose(der: ByteArray, size: Int): ByteArray {
    var p = 1
    if (der[p].toInt() and 0x80 != 0) p += der[p].toInt() and 0x7f
    p++
    fun int(): ByteArray {
        requireUi(der[p] == 0x02.toByte()) { uiText(R.string.jwt_error_signature_encoding) }
        val len = der[p + 1].toInt() and 0xff
        val v = BigInteger(1, der.copyOfRange(p + 2, p + 2 + len))
        p += 2 + len
        return unsigned(v, size)
    }
    return int() + int()
}
