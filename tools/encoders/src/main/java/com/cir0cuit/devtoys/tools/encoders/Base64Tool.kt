package com.cir0cuit.devtoys.tools.encoders

import com.cir0cuit.devtoys.tools.base.OnSharedText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.util.Base64

/**
 * Encode / decode modes, each with its own saved input and a live output slab.
 * [options] renders between input and output; [optionsKey] must change whenever an option the
 * codecs read changes. With [decodeBytes] the decoded result is shown as text when it is UTF-8 and
 * as a hex dump otherwise. All codecs signal bad input by throwing a UiException.
 * [extraMode] adds a third segment rendering [extraContent]; the host scaffold must then be
 * non-scrollable, so the encode/decode body scrolls itself.
 * With [encodedIsDump] the encoded text is shown unwrapped and scrolls sideways.
 * [decodeWarning] returns a note shown above a successful decode result, or null.
 */
@Composable
internal fun EncodeDecodePane(
    encode: (String) -> String,
    decode: (String) -> String = { "" },
    decodeBytes: ((String) -> ByteArray)? = null,
    optionsKey: Any? = null,
    encodedIsDump: Boolean = false,
    decodeWarning: (String) -> UiText? = { null },
    options: @Composable (isEncode: Boolean) -> Unit = {},
    extraMode: String? = null,
    extraContent: @Composable () -> Unit = {}
) {
    var encodeInput by rememberText()
    var decodeInput by rememberText()
    var mode by rememberSaveable { mutableStateOf(0) }
    val extraState = rememberSaveableStateHolder()
    OnSharedText { text ->
        // Shared text that decodes to something different is treated as encoded; anything else is encoded.
        val isEncoded = runCatching { if (decodeBytes != null) isMeaningful(decodeBytes(text)) else decode(text) != text }.getOrDefault(false)
        if (isEncoded) {
            decodeInput = text; mode = 1
        } else {
            encodeInput = text; mode = 0
        }
    }

    val modes = listOfNotNull(stringResource(UiR.string.common_encode), stringResource(UiR.string.common_decode), extraMode)
    SegmentedRow(modes.indices.toList(), mode, { new ->
        // Carry text pasted under the wrong direction over, so it does not look lost.
        if (mode == 0 && new == 1 && decodeInput.isEmpty()) decodeInput = encodeInput
        if (mode == 1 && new == 0 && encodeInput.isEmpty()) encodeInput = decodeInput
        mode = new
    }) { modes[it] }
    Spacer(Modifier.height(16.dp))
    if (mode == 2) {
        extraState.SaveableStateProvider("extra") { extraContent() }
    } else {
        val isEncode = mode == 0
        val input = if (isEncode) encodeInput else decodeInput
        val current = rememberConversion(input, listOf(isEncode, optionsKey)) { text ->
            when {
                isEncode -> Conversion(encode(text))
                decodeBytes != null -> conversionOf(decodeBytes(text))
                else -> Conversion(decode(text), warning = decodeWarning(text))
            }
        }
        Column(if (extraMode != null) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
            MonoTextField(
                input,
                { if (isEncode) encodeInput = it else decodeInput = it },
                stringResource(if (isEncode) R.string.encoders_input_encode else R.string.encoders_input_decode),
                minLines = 5,
                isError = current?.error != null
            )
            Spacer(Modifier.height(16.dp))
            options(isEncode)
            val bytes = current?.bytes
            when {
                current?.error != null -> ErrorText(current.error)
                bytes != null -> BinaryOutput(bytes)
                else -> {
                    val text = current?.text.orEmpty()
                    current?.warning?.let { ErrorText(it); Spacer(Modifier.height(8.dp)) }
                    if (isEncode && encodedIsDump) NoWrapOutputPanel(text, label = stringResource(R.string.encoders_output_encoded))
                    else OutputPanel(text, label = stringResource(if (isEncode) R.string.encoders_output_encoded else R.string.encoders_output_decoded))
                    if (text.isNotEmpty()) {
                        // Round-trip: hand the result to the other mode.
                        TextButton(
                            onClick = {
                                if (isEncode) decodeInput = text else encodeInput = text
                                mode = 1 - mode
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (isEncode) R.string.encoders_decode_result else R.string.encoders_encode_result))
                        }
                    }
                }
            }
        }
    }
}

internal fun base64Encode(input: String, urlSafe: Boolean = false, padding: Boolean = true, wrap: Boolean = false): String {
    if (input.isEmpty()) return ""
    val encoder = (if (urlSafe) Base64.getUrlEncoder() else Base64.getEncoder()).let { if (padding) it else it.withoutPadding() }
    val out = encoder.encodeToString(input.toByteArray())
    return if (wrap) out.chunked(76).joinToString("\n") else out
}

/**
 * Lenient Base64 decoding: accepts the standard and URL-safe alphabets, missing padding,
 * line breaks and a data URI prefix.
 */
internal fun base64DecodeBytes(input: String): ByteArray {
    val cleaned = input.trim().let { if (it.startsWith("data:")) it.substringAfter(",") else it }
        .filterNot { it.isWhitespace() }
        .replace('-', '+').replace('_', '/')
        .trimEnd('=')
    try {
        return Base64.getDecoder().decode(cleaned)
    } catch (e: IllegalArgumentException) {
        throw UiException(
            if (cleaned.length % 4 == 1 && cleaned.all { it.isLetterOrDigit() && it.code < 128 || it == '+' || it == '/' })
                R.string.base64_error_length
            else R.string.base64_error_invalid
        )
    }
}

class Base64Tool : Tool {
    override val descriptor = ToolDescriptor(
        id = "base64",
        title = R.string.base64_title,
        description = R.string.base64_description,
        icon = Icons.Default.TextFormat,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = R.string.base64_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class) // FilterChip, FlowRow
    @Composable
    override fun Content(modifier: Modifier) {
        var urlSafe by rememberSaveable { mutableStateOf(false) }
        var padding by rememberSaveable { mutableStateOf(true) }
        var wrap by rememberSaveable { mutableStateOf(false) }
        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            EncodeDecodePane(
                encode = { base64Encode(it, urlSafe, padding, wrap) },
                decodeBytes = ::base64DecodeBytes,
                optionsKey = Triple(urlSafe, padding, wrap),
                options = { isEncode ->
                    // Decoding accepts every variant, so the options only apply to encoding.
                    if (isEncode) {
                        SegmentedRow(listOf(false, true), urlSafe, { urlSafe = it }) { stringResource(if (it) R.string.base64_alphabet_url_safe else R.string.base64_alphabet_standard) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = padding, onClick = { padding = !padding }, label = { Text(stringResource(R.string.base64_option_padding)) })
                            FilterChip(selected = wrap, onClick = { wrap = !wrap }, label = { Text(stringResource(R.string.base64_option_wrap)) })
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            )
        }
    }
}
