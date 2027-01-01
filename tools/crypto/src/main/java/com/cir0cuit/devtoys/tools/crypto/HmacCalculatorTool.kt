package com.cir0cuit.devtoys.tools.crypto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.MonoTextField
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
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val HMAC_ALGORITHMS = listOf("HmacMD5", "HmacSHA1", "HmacSHA224", "HmacSHA256", "HmacSHA384", "HmacSHA512")

/** HMAC of [data] keyed with [key]; throws when the algorithm is unavailable or [key] is empty. */
internal fun computeHmac(algo: String, key: ByteArray, data: ByteArray): ByteArray =
    Mac.getInstance(algo).run {
        init(SecretKeySpec(key, algo))
        doFinal(data)
    }

/** Hex, Base64 and Base64url forms of a MAC, as labeled rows. */
internal fun hmacRows(mac: ByteArray): List<Pair<String, String>> = listOf(
    "Hex" to mac.toLowerHex(),
    "Base64" to Base64.getEncoder().encodeToString(mac),
    "Base64url" to Base64.getUrlEncoder().withoutPadding().encodeToString(mac),
)

private val SIGNATURE_PREFIX = Regex("^(sha(1|224|256|384|512)|md5|v0|v1)=", RegexOption.IGNORE_CASE)

/**
 * Constant-time check of a webhook-style signature against [mac]. Accepts hex or Base64(url),
 * with a "sha256=" (GitHub), "v1=" (Stripe) or "v0=" (Slack) prefix.
 */
internal fun signatureMatches(expected: String, mac: ByteArray): Boolean {
    val s = expected.trim().replace(SIGNATURE_PREFIX, "")
    if (s.isEmpty()) return false
    return listOfNotNull(runCatching { parseHex(s) }.getOrNull(), runCatching { parseBase64(s) }.getOrNull())
        .any { MessageDigest.isEqual(it, mac) }
}

class HmacCalculatorTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "hmac",
        title = R.string.hmac_title,
        description = R.string.hmac_description,
        icon = Icons.Default.EnhancedEncryption,
        category = ToolCategory.CRYPTOGRAPHY,
        keywords = R.string.hmac_keywords
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(modifier: Modifier) {
        val clipboard = LocalClipboardManager.current
        var input by rememberText()
        var inputEncoding by rememberSaveable { mutableStateOf(0) }
        var secret by rememberSecret()
        var keyEncoding by rememberSaveable { mutableStateOf(0) }
        var algo by rememberSaveable { mutableStateOf("HmacSHA256") }
        var expected by rememberText()

        // null: no key yet. Failure: message for the user.
        val result: Result<ByteArray>? = remember(input, inputEncoding, secret, keyEncoding, algo) {
            if (secret.isEmpty()) null else try {
                val key = decodeInput(secret, keyEncoding, DecodedText.KEY)
                requireUi(key.isNotEmpty()) { uiText(R.string.hmac_error_empty_key) }
                Result.success(computeHmac(algo, key, decodeInput(input, inputEncoding, DecodedText.MESSAGE)))
            } catch (e: IllegalArgumentException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(UiException(R.string.hmac_error_failed, algo))
            }
        }
        val mac = result?.getOrNull()

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(input, { input = it }, stringResource(R.string.hmac_message_label), minLines = 4)
            Spacer(Modifier.height(8.dp))
            SecretField(secret, { secret = it }, stringResource(R.string.hmac_key_label))
            Spacer(Modifier.height(16.dp))
            ChoiceRow(stringResource(R.string.hmac_message_encoding), inputEncodings(), inputEncoding, { inputEncoding = it })
            Spacer(Modifier.height(8.dp))
            ChoiceRow(stringResource(R.string.hmac_key_encoding), inputEncodings(), keyEncoding, { keyEncoding = it })
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HMAC_ALGORITHMS.forEach {
                    FilterChip(selected = algo == it, onClick = { algo = it }, label = { Text(it.removePrefix("Hmac").replace("SHA", "SHA-")) })
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = expected,
                onValueChange = { expected = it },
                label = { Text(stringResource(R.string.hmac_expected_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = CodeTextStyle,
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                trailingIcon = {
                    IconButton(onClick = { clipboard.getText()?.text?.let { expected = it.trim() } }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = stringResource(R.string.hmac_expected_paste))
                    }
                },
                supportingText = if (expected.isBlank() || mac == null) null else {
                    {
                        if (signatureMatches(expected, mac)) Text(stringResource(R.string.hmac_signature_valid), color = MaterialTheme.colorScheme.primary)
                        else Text(stringResource(R.string.hmac_signature_invalid), color = MaterialTheme.colorScheme.error)
                    }
                }
            )
            Spacer(Modifier.height(16.dp))
            val error = result?.exceptionOrNull()
            if (error != null) Text(error.uiText()?.asString().orEmpty(), color = MaterialTheme.colorScheme.error)
            else ResultSlab(if (mac == null) listOf("Hex" to "", "Base64" to "", "Base64url" to "") else hmacRows(mac))
        }
    }
}
