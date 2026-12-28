package com.cir0cuit.devtoys.tools.developer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

class JwtDecoderTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "jwt",
        title = "JWT Decoder",
        description = "Decode, verify and sign JSON Web Tokens",
        icon = Icons.Default.VpnKey,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = listOf("jwt", "decode", "encode", "verify", "sign", "jws", "token", "bearer"),
        accepts = setOf(ShareKind.TEXT),
        fileTypes = setOf("jwt")
    )

    @Composable override fun Content(modifier: Modifier) {
        var encodeMode by rememberSaveable { mutableStateOf(false) }
        // The panes' state lives here, so switching between them loses nothing.
        val token = rememberText(SAMPLE_TOKEN, secret = true)
        val decodeKey = rememberSecret()
        val decodeBase64 = rememberSaveable { mutableStateOf(false) }
        val header = rememberText(SAMPLE_HEADER, secret = true)
        val payload = rememberText(SAMPLE_PAYLOAD, secret = true)
        val alg = rememberSaveable { mutableStateOf("HS256") }
        val encodeKey = rememberSecret()
        val encodeBase64 = rememberSaveable { mutableStateOf(false) }
        OnSharedText { token.value = it.trim(); encodeMode = false }
        ToolScaffold(descriptor.title, modifier = modifier) {
            SegmentedRow(listOf(false, true), encodeMode, { encodeMode = it }) { if (it) "Encode" else "Decode" }
            Spacer(Modifier.height(16.dp))
            if (encodeMode) EncodePane(header, payload, alg, encodeKey, encodeBase64) else DecodePane(token, decodeKey, decodeBase64)
        }
    }

    /** Everything shown for one input and key, so a verdict never stands next to another token. */
    private class Decoded(val total: Int, val tokens: List<Pair<Result<DecodedJwt>, JwtVerdict?>>)

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun ColumnScope.DecodePane(inputState: MutableState<String>, keyState: MutableState<String>, base64State: MutableState<Boolean>) {
        var input by inputState
        var key by keyState
        var base64Secret by base64State
        val clipboard = LocalClipboardManager.current
        var now by remember { mutableStateOf(Instant.now()) }
        LaunchedEffect(Unit) {
            while (true) { delay(1000); now = Instant.now() }
        }
        val decoded by produceState<Decoded?>(null, input, key, base64Secret) {
            if (value != null) delay(250)
            value = withContext(Dispatchers.Default) {
                val found = extractTokens(input)
                Decoded(found.size, found.take(MAX_TOKENS).map { token ->
                    val jwt = runCatching { decodeJwt(token) }
                    jwt to if (jwt.isSuccess && key.isNotBlank()) verifyJwt(token, key, base64Secret) else null
                })
            }
        }
        val tokens = decoded?.tokens.orEmpty()

        MonoTextField(input, { input = it }, "Token, header, URL or JSON", minLines = 4, pasteButton = false)
        TextButton(onClick = { clipboard.getText()?.text?.let { input = it } }, modifier = Modifier.align(Alignment.End)) {
            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("Paste")
        }
        // A public key is no secret and has several lines; anything else is hidden like other secrets.
        if (tokens.any { (jwt, _) -> usesPublicKey(jwt.getOrNull()?.alg.orEmpty()) }) {
            MonoTextField(key, { key = it }, "Public key, certificate or JWK (optional)", minLines = 1, maxLines = 6)
        } else {
            JwtSecretField(key, { key = it }, "Secret or public key (optional)")
        }
        Spacer(Modifier.height(8.dp))
        FilterChip(base64Secret, { base64Secret = !base64Secret }, label = { Text("Base64 secret") })
        Spacer(Modifier.height(16.dp))

        if (tokens.isEmpty()) OutputPanel("", label = "Payload")
        val zone = ZoneId.systemDefault()
        tokens.forEachIndexed { i, (result, verdict) ->
            if (tokens.size > 1) {
                Text("Token ${i + 1} of ${decoded?.total}", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
            }
            result.onFailure {
                Text(it.message ?: "Could not decode the token.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }.onSuccess { jwt ->
                verdict?.let {
                    Text(it.message, color = if (it.valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                }
                jwtWarning(jwt)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                }
                jwtNote(jwt)?.let {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(4.dp))
                LabeledValueSlab(jwtClaimRows(jwt, now, zone))
                Spacer(Modifier.height(16.dp))
                OutputPanel(remember(jwt) { jwt.payload?.let(::jwtPrettyJson) } ?: "This is an encrypted token (JWE), so the payload cannot be read.", label = "Payload")
                Spacer(Modifier.height(16.dp))
                OutputPanel(remember(jwt) { jwtPrettyJson(jwt.header) }, label = "Header")
            }
            Spacer(Modifier.height(24.dp))
        }
        decoded?.takeIf { it.total > it.tokens.size }?.let {
            Text("Only the first ${it.tokens.size} of ${it.total} tokens are shown.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
    @Composable private fun ColumnScope.EncodePane(
        headerState: MutableState<String>, payloadState: MutableState<String>, algState: MutableState<String>,
        keyState: MutableState<String>, base64State: MutableState<Boolean>
    ) {
        var header by headerState
        var payload by payloadState
        var alg by algState
        var key by keyState
        var base64Secret by base64State
        var claimError by remember { mutableStateOf<String?>(null) }
        var result by remember { mutableStateOf<Result<String>?>(null) }
        val context = LocalContext.current
        // The sample secret signs only the untouched sample, never the user's own payload.
        val isSample = key.isEmpty() && header == SAMPLE_HEADER && payload == SAMPLE_PAYLOAD && alg == "HS256" && !base64Secret
        val signKey = if (isSample) SAMPLE_SECRET else key
        LaunchedEffect(header, payload, alg, signKey, base64Secret) {
            delay(250)
            result = withContext(Dispatchers.Default) { runCatching { signJwt(header, payload, alg, signKey, base64Secret) } }
        }
        fun claim(name: String, offsetSeconds: Long) {
            runCatching { setClaim(payload, name, Instant.now().epochSecond + offsetSeconds) }
                .onSuccess { payload = it; claimError = null }
                .onFailure { claimError = it.message }
        }

        MonoTextField(header, { header = it }, "Header JSON (alg is set below)", minLines = 3)
        Spacer(Modifier.height(8.dp))
        MonoTextField(payload, { payload = it; claimError = null }, "Payload JSON", minLines = 5)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip({ claim("iat", 0) }, label = { Text("iat now") })
            AssistChip({ claim("exp", 3600) }, label = { Text("exp 1 h") })
            AssistChip({ claim("exp", 86400) }, label = { Text("exp 24 h") })
            AssistChip({ claim("nbf", 0) }, label = { Text("nbf now") })
        }
        claimError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(16.dp))
        SelectField("Algorithm", alg, JWT_SIGN_ALGS, { alg = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        val hmac = alg.startsWith("HS")
        if (!hmac) MonoTextField(key, { key = it }, "Private key (PEM, PKCS#8)", minLines = 4, maxLines = 8)
        else {
            // A copied line ends with a line break, which would be signed with and never seen here.
            JwtSecretField(key, { key = it.trimEnd('\r', '\n') }, "Secret", supportingText = if (isSample) "This sample is signed with $SAMPLE_SECRET" else null)
            Spacer(Modifier.height(8.dp))
            FilterChip(base64Secret, { base64Secret = !base64Secret }, label = { Text("Base64 secret") })
        }
        Spacer(Modifier.height(16.dp))
        val token = result?.getOrNull().orEmpty()
        result?.exceptionOrNull()?.let {
            Text(it.message ?: "Could not sign the token.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
        }
        OutputPanel(token, label = "Token", sensitive = true)
        if (token.isNotEmpty()) {
            TextButton(onClick = { shareText(context, token) }, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text("Share")
            }
        }
    }

    private companion object {
        const val SAMPLE_TOKEN = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c"
        const val SAMPLE_SECRET = "your-256-bit-secret"
        const val SAMPLE_HEADER = "{\n  \"typ\": \"JWT\"\n}"
        const val SAMPLE_PAYLOAD = "{\n  \"sub\": \"1234567890\",\n  \"name\": \"John Doe\",\n  \"iat\": 1516239022\n}"
    }
}

/** Longest list of tokens decoded and shown at once. */
private const val MAX_TOKENS = 20

/** One-line key field, hidden until the eye button is pressed. */
@Composable
private fun JwtSecretField(value: String, onValueChange: (String) -> Unit, label: String, supportingText: String? = null) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        textStyle = CodeTextStyle,
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        supportingText = supportingText?.let { { Text(it) } },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
        trailingIcon = {
            Row {
                if (value.isNotEmpty()) IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear $label")
                }
                IconButton(onClick = { show = !show }) {
                    Icon(
                        if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (show) "Hide $label" else "Show $label"
                    )
                }
            }
        }
    )
}
