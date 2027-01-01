package com.cir0cuit.devtoys.tools.reference

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.MonoTextField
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
import java.util.Base64
import com.cir0cuit.devtoys.core.ui.R as UiR

/** RFC 7617 token: base64(UTF-8 "user:password"). */
internal fun basicAuthToken(user: String, password: String): String {
    requireUi(':' !in user) { uiText(R.string.basic_auth_error_user_colon) }
    return Base64.getEncoder().encodeToString("$user:$password".toByteArray(Charsets.UTF_8))
}

/** Accepts "Authorization: Basic x", "Basic x" or the bare token; returns user to password. */
internal fun parseBasicAuth(input: String): Pair<String, String> {
    val token = input.trim()
        .replaceFirst(Regex("^authorization\\s*:\\s*", RegexOption.IGNORE_CASE), "")
        .replaceFirst(Regex("^basic\\s+", RegexOption.IGNORE_CASE), "")
        .trim()
    val bytes = try {
        Base64.getDecoder().decode(token)
    } catch (e: IllegalArgumentException) {
        throw UiException(R.string.basic_auth_error_not_base64)
    }
    val text = String(bytes, Charsets.UTF_8)
    val colon = text.indexOf(':')
    requireUi(colon >= 0) { uiText(R.string.basic_auth_error_no_colon) }
    return text.substring(0, colon) to text.substring(colon + 1)
}

class BasicAuthTool : Tool {
    override val descriptor = ToolDescriptor(
        "basic-auth",
        R.string.basic_auth_title,
        R.string.basic_auth_description,
        Icons.Default.Badge,
        ToolCategory.ENCODERS_DECODERS,
        R.string.basic_auth_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var decodeMode by rememberSaveable { mutableStateOf(false) }
        var user by rememberText()
        // Credentials stay out of saved instance state.
        var password by rememberSecret()
        var header by rememberSecret()
        var showPassword by remember { mutableStateOf(false) }

        val decoded = remember(header) { if (header.isBlank()) null else runCatching { parseBasicAuth(header) } }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            // Above the fields so it does not move when the field count changes.
            SegmentedRow(listOf(false, true), decodeMode, { decodeMode = it }) { stringResource(if (it) UiR.string.common_decode else UiR.string.common_encode) }
            Spacer(Modifier.height(16.dp))
            if (decodeMode) {
                MonoTextField(header, { header = it }, stringResource(R.string.basic_auth_input), minLines = 3, isError = decoded?.isFailure == true)
            } else {
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(stringResource(R.string.basic_auth_username)) },
                    singleLine = true,
                    isError = ':' in user,
                    textStyle = CodeTextStyle,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(autoCorrect = false),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.basic_auth_password)) },
                    singleLine = true,
                    textStyle = CodeTextStyle,
                    shape = MaterialTheme.shapes.medium,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(if (showPassword) R.string.basic_auth_password_hide else R.string.basic_auth_password_show)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(16.dp))
            if (decodeMode) {
                decoded?.onSuccess { (u, p) -> LabeledValueSlab(listOf(stringResource(R.string.basic_auth_username) to u, stringResource(R.string.basic_auth_password) to p), sensitive = true) }
                    ?.onFailure { ErrorText(it.uiText()?.asString().orEmpty()) }
            } else if (user.isNotEmpty() || password.isNotEmpty()) {
                runCatching { basicAuthToken(user, password) }
                    .onSuccess { token ->
                        LabeledValueSlab(
                            listOf(
                                stringResource(R.string.basic_auth_header) to "Authorization: Basic $token",
                                stringResource(R.string.basic_auth_value) to "Basic $token",
                                "curl" to "curl -H \"Authorization: Basic $token\""
                            ),
                            sensitive = true
                        )
                    }
                    .onFailure { ErrorText(it.uiText()?.asString().orEmpty()) }
            }
        }
    }
}
