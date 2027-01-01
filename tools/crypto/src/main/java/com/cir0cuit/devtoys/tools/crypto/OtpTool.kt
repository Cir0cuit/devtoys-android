package com.cir0cuit.devtoys.tools.crypto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberSecret
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
internal val OTP_ALGORITHMS = listOf("SHA1", "SHA256", "SHA512")

/** RFC 4648 Base32 decode; ignores case, spaces, dashes and padding. */
internal fun base32Decode(input: String): ByteArray {
    val out = ByteArrayOutputStream()
    var buffer = 0
    var bits = 0
    for (c in input.filterNot { it.isWhitespace() || it == '-' }.trimEnd('=').uppercase()) {
        val v = BASE32_ALPHABET.indexOf(c)
        requireUi(v >= 0) { uiText(R.string.otp_error_base32, c.toString()) }
        buffer = (buffer shl 5) or v
        bits += 5
        if (bits >= 8) {
            bits -= 8
            out.write((buffer shr bits) and 0xff)
        }
    }
    return out.toByteArray()
}

/** RFC 4648 Base32 encode without padding, as authenticator apps expect. */
internal fun base32Encode(data: ByteArray): String {
    val sb = StringBuilder()
    var buffer = 0
    var bits = 0
    for (b in data) {
        buffer = (buffer shl 8) or (b.toInt() and 0xff)
        bits += 8
        while (bits >= 5) {
            bits -= 5
            sb.append(BASE32_ALPHABET[(buffer shr bits) and 31])
        }
    }
    if (bits > 0) sb.append(BASE32_ALPHABET[(buffer shl (5 - bits)) and 31])
    return sb.toString()
}

/** RFC 4226 HOTP value for [counter]; [algorithm] is SHA1, SHA256 or SHA512 (RFC 6238). */
internal fun hotp(key: ByteArray, counter: Long, algorithm: String = "SHA1", digits: Int = 6): String {
    val mac = Mac.getInstance("Hmac$algorithm")
    mac.init(SecretKeySpec(key, "Hmac$algorithm"))
    val h = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
    val o = h.last().toInt() and 0x0f
    val bin = ((h[o].toInt() and 0x7f) shl 24) or ((h[o + 1].toInt() and 0xff) shl 16) or
        ((h[o + 2].toInt() and 0xff) shl 8) or (h[o + 3].toInt() and 0xff)
    var mod = 1L
    repeat(digits) { mod *= 10 }
    return (bin % mod).toString().padStart(digits, '0')
}

/** RFC 6238 time step for [epochSeconds]. */
internal fun totpCounter(epochSeconds: Long, period: Int): Long = Math.floorDiv(epochSeconds, period.toLong())

/** Step offset (0, -1 or +1) at which [code] matches around [counter], or null when it does not. */
internal fun otpMatchOffset(code: String, key: ByteArray, counter: Long, algorithm: String, digits: Int): Int? =
    listOf(0, -1, 1).firstOrNull { counter + it >= 0 && hotp(key, counter + it, algorithm, digits) == code.filterNot { c -> c.isWhitespace() } }

internal fun randomBase32Secret(bytes: Int = 20): String = base32Encode(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

internal data class OtpParams(
    val type: String = "totp",
    val secret: String = "",
    val issuer: String = "",
    val account: String = "",
    val algorithm: String = "SHA1",
    val digits: Int = 6,
    val period: Int = 30,
    val counter: Long = 0,
)

/** Parses an `otpauth://totp|hotp/Issuer:account?secret=...` URI (Key Uri Format). */
internal fun parseOtpAuthUri(text: String): OtpParams {
    val uri = try {
        URI(text.trim())
    } catch (e: URISyntaxException) {
        throw UiException(R.string.otp_error_uri_malformed)
    }
    requireUi(uri.scheme.equals("otpauth", ignoreCase = true)) { uiText(R.string.otp_error_uri_scheme) }
    val type = uri.host?.lowercase()?.takeIf { it == "totp" || it == "hotp" } ?: throw UiException(R.string.otp_error_uri_type)
    val query = uri.rawQuery.orEmpty().split('&').filter { '=' in it }.associate {
        val (k, v) = it.split('=', limit = 2)
        k.lowercase() to URLDecoder.decode(v, "UTF-8")
    }
    val label = uri.path.orEmpty().removePrefix("/")
    val labelIssuer = label.substringBefore(':', "").trim()
    val account = label.substringAfter(':').trim()
    val secret = query["secret"]?.filterNot { it.isWhitespace() }?.uppercase()?.trimEnd('=')?.takeIf { it.isNotEmpty() }
        ?: throw UiException(R.string.otp_error_uri_no_secret)
    base32Decode(secret)
    val algorithm = query["algorithm"]?.uppercase()?.replace("-", "") ?: "SHA1"
    requireUi(algorithm in OTP_ALGORITHMS) { uiText(R.string.otp_error_algorithm, algorithm) }
    val digits = query["digits"]?.toIntOrNull() ?: 6
    requireUi(digits in 6..8) { uiText(R.string.otp_error_digits) }
    val period = query["period"]?.toIntOrNull() ?: 30
    requireUi(period > 0) { uiText(R.string.otp_error_uri_period) }
    val counter = query["counter"]?.toLongOrNull() ?: 0L
    return OtpParams(type, secret, query["issuer"] ?: labelIssuer, account, algorithm, digits, period, counter)
}

internal fun isOtpAuthUri(text: String) = text.trim().startsWith("otpauth://", ignoreCase = true)

/** The Base32 secret in the secret field: the field itself, or the secret of an otpauth URI ("" until it parses). */
internal fun otpSecretOf(field: String): String =
    if (isOtpAuthUri(field)) runCatching { parseOtpAuthUri(field).secret }.getOrDefault("") else field

internal fun buildOtpAuthUri(p: OtpParams): String {
    fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8").replace("+", "%20")
    val label = if (p.issuer.isBlank()) enc(p.account) else "${enc(p.issuer)}:${enc(p.account)}"
    val params = buildList {
        add("secret=${p.secret.filterNot { it.isWhitespace() || it == '-' }.uppercase().trimEnd('=')}")
        if (p.issuer.isNotBlank()) add("issuer=${enc(p.issuer)}")
        add("algorithm=${p.algorithm}")
        add("digits=${p.digits}")
        add(if (p.type == "hotp") "counter=${p.counter}" else "period=${p.period}")
    }
    return "otpauth://${p.type}/$label?${params.joinToString("&")}"
}

/** An otpauth URI with its secret replaced by dots, for showing on screen. */
internal fun maskOtpSecret(uri: String): String = uri.replace(Regex("([?&]secret=)[^&]*"), "$1••••••••")

class OtpTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "otp",
        title = R.string.otp_title,
        description = R.string.otp_description,
        icon = Icons.Default.Pin,
        category = ToolCategory.CRYPTOGRAPHY,
        keywords = R.string.otp_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var secret by rememberSecret()
        val secretRevealed = remember { mutableStateOf(false) }
        var issuer by rememberText()
        var account by rememberText()
        var isHotp by rememberSaveable { mutableStateOf(false) }
        var algorithm by rememberSaveable { mutableStateOf("SHA1") }
        var digits by rememberSaveable { mutableStateOf(6) }
        var periodText by rememberSaveable { mutableStateOf("30") }
        var counterText by rememberSaveable { mutableStateOf("0") }
        var check by rememberText()

        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000 - now % 1000)
            }
        }

        val base32 = remember(secret) { otpSecretOf(secret) }
        val key = remember(base32) { runCatching { base32Decode(base32) } }
        val period = periodText.toIntOrNull()?.takeIf { it in 1..86_400 }
        val counter = counterText.toLongOrNull()?.takeIf { it >= 0 }
        val keyBytes = key.getOrNull()?.takeIf { it.isNotEmpty() }
        val secretError = remember(secret) {
            val uriError = if (isOtpAuthUri(secret)) runCatching { parseOtpAuthUri(secret) }.exceptionOrNull()?.uiText() else null
            when {
                secret.isBlank() -> null
                uriError != null -> uriError
                key.isFailure -> key.exceptionOrNull()?.uiText()
                keyBytes == null -> uiText(R.string.otp_error_secret_short)
                else -> null
            }
        }
        val step = if (isHotp) counter else period?.let { totpCounter(now / 1000, it) }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SecretField(
                value = secret,
                // The field keeps what the user typed; rewriting it to the bare secret as soon as a
                // partial URI parsed made the following keystrokes land in the secret.
                onValueChange = { text ->
                    secret = text
                    if (isOtpAuthUri(text)) {
                        runCatching { parseOtpAuthUri(text) }.onSuccess { p ->
                            issuer = p.issuer; account = p.account
                            isHotp = p.type == "hotp"; algorithm = p.algorithm; digits = p.digits
                            periodText = p.period.toString(); counterText = p.counter.toString()
                        }
                    }
                },
                label = stringResource(R.string.otp_secret),
                isError = secretError != null,
                supportingText = secretError?.asString(),
                revealed = secretRevealed,
                extraAction = {
                    IconButton(onClick = { secret = randomBase32Secret() }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.otp_generate_secret))
                    }
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(issuer, { issuer = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.otp_issuer), maxLines = 1) }, singleLine = true, shape = MaterialTheme.shapes.medium)
                OutlinedTextField(account, { account = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.otp_account), maxLines = 1) }, singleLine = true, shape = MaterialTheme.shapes.medium)
            }
            Spacer(Modifier.height(16.dp))
            SegmentedRow(listOf(false, true), isHotp, { isHotp = it }) { stringResource(if (it) R.string.otp_type_hotp else R.string.otp_type_totp) }
            Spacer(Modifier.height(8.dp))
            SegmentedRow(OTP_ALGORITHMS, algorithm, { algorithm = it }) { it.replace("SHA", "SHA-") }
            Spacer(Modifier.height(8.dp))
            SegmentedRow(listOf(6, 7, 8), digits, { digits = it }) { pluralStringResource(R.plurals.otp_digits, it, it) }
            Spacer(Modifier.height(8.dp))
            if (isHotp) {
                OutlinedTextField(
                    counterText, { counterText = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.otp_counter)) }, singleLine = true, shape = MaterialTheme.shapes.medium,
                    isError = counter == null,
                    supportingText = if (counter == null) { { Text(stringResource(R.string.otp_counter_invalid)) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            } else {
                OutlinedTextField(
                    periodText, { periodText = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.otp_period)) }, singleLine = true, shape = MaterialTheme.shapes.medium,
                    isError = period == null,
                    supportingText = if (period == null) { { Text(stringResource(R.string.otp_period_invalid)) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
            Spacer(Modifier.height(16.dp))

            if (keyBytes == null || step == null) {
                if (secret.isBlank()) Text(
                    stringResource(R.string.otp_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                fun code(c: Long) = if (c < 0) "" else hotp(keyBytes, c, algorithm, digits)
                if (!isHotp && period != null) {
                    val left = period - (now / 1000 % period).toInt()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(progress = { left / period.toFloat() }, modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.size(12.dp))
                        Text(stringResource(R.string.otp_next_in, left), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val uri = buildOtpAuthUri(
                    OtpParams(if (isHotp) "hotp" else "totp", base32, issuer, account, algorithm, digits, period ?: 30, counter ?: 0L)
                )
                val uriLabel = stringResource(R.string.otp_uri)
                val rows = if (isHotp) listOf(
                    stringResource(R.string.otp_code_counter, step) to code(step),
                    stringResource(R.string.otp_code_counter_next, step + 1) to code(step + 1),
                    uriLabel to uri
                ) else listOf(
                    stringResource(R.string.otp_code_current) to code(step),
                    stringResource(R.string.otp_code_previous) to code(step - 1),
                    stringResource(R.string.otp_code_next) to code(step + 1),
                    uriLabel to uri
                )
                ResultSlab(
                    rows,
                    sensitive = rows.mapTo(mutableSetOf()) { it.first },
                    shownAs = if (secretRevealed.value) emptyMap() else mapOf(uriLabel to maskOtpSecret(uri))
                )
                Spacer(Modifier.height(16.dp))
                val offset = if (check.isBlank()) null else otpMatchOffset(check, keyBytes, step, algorithm, digits)
                OutlinedTextField(
                    check, { check = it.filter(Char::isDigit).take(8) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.otp_check)) }, singleLine = true, textStyle = CodeTextStyle, shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = check.isNotBlank() && offset == null,
                    supportingText = if (check.isBlank()) null else {
                        {
                            when (offset) {
                                0 -> Text(stringResource(R.string.otp_check_current), color = MaterialTheme.colorScheme.primary)
                                -1 -> Text(stringResource(R.string.otp_check_previous), color = MaterialTheme.colorScheme.primary)
                                1 -> Text(stringResource(R.string.otp_check_next), color = MaterialTheme.colorScheme.primary)
                                else -> Text(stringResource(R.string.otp_check_invalid))
                            }
                        }
                    }
                )
            }
        }
    }
}
