package com.cir0cuit.devtoys.tools.crypto

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiText
import java.util.Base64

internal fun ByteArray.toLowerHex(): String = joinToString("") { "%02x".format(it) }

/** Labels of [decodeInput] encodings, by index. */
@Composable
internal fun inputEncodings(): List<String> = listOf(stringResource(R.string.crypto_encoding_text), "Hex", "Base64")

/** Labels of [formatBytes] formats, by index. */
internal val OUTPUT_FORMATS = listOf("hex", "HEX", "Base64")

/** The text a decoding error is about. */
internal enum class DecodedText(@StringRes val hexError: Int, @StringRes val base64Error: Int) {
    INPUT(R.string.crypto_error_input_hex, R.string.crypto_error_input_base64),
    KEY(R.string.crypto_error_key_hex, R.string.crypto_error_key_base64),
    MESSAGE(R.string.crypto_error_message_hex, R.string.crypto_error_message_base64)
}

/** [text] as UTF-8 (0), hex (1) or Base64 (2) bytes; throws UiException naming [what] when it does not decode. */
internal fun decodeInput(text: String, encoding: Int, what: DecodedText = DecodedText.INPUT): ByteArray = when (encoding) {
    1 -> parseHex(text, what)
    2 -> parseBase64(text, what)
    else -> text.toByteArray()
}

/** Hex bytes; whitespace, colons and a 0x prefix are ignored. */
internal fun parseHex(text: String, what: DecodedText = DecodedText.INPUT): ByteArray {
    val clean = text.filterNot { it.isWhitespace() || it == ':' }.removePrefix("0x")
    requireUi(clean.length % 2 == 0 && clean.all { it.digitToIntOrNull(16) != null }) {
        uiText(what.hexError)
    }
    return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

/** Standard or URL-safe Base64, padding optional, whitespace ignored. */
internal fun parseBase64(text: String, what: DecodedText = DecodedText.INPUT): ByteArray {
    val clean = text.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/').trimEnd('=')
    return try {
        Base64.getDecoder().decode(clean.padEnd((clean.length + 3) / 4 * 4, '='))
    } catch (e: IllegalArgumentException) {
        throw UiException(what.base64Error)
    }
}

/** [bytes] as lowercase hex (0), uppercase hex (1) or Base64 (2). */
internal fun formatBytes(bytes: ByteArray, format: Int): String = when (format) {
    1 -> bytes.toLowerHex().uppercase()
    2 -> Base64.getEncoder().encodeToString(bytes)
    else -> bytes.toLowerHex()
}

/** Runs [launch] for an activity launcher and says so when no app can handle it. */
internal fun launchPicker(context: Context, launch: () -> Unit) {
    try {
        launch()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, UiR.string.common_no_file_manager, Toast.LENGTH_LONG).show()
    }
}

/** A short label with a single-choice segmented row: beside it, or above it when large text needs the width. */
@Composable
internal fun ChoiceRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val choices = @Composable { m: Modifier -> SegmentedRow(options.indices.toList(), selected, onSelect, m) { options[it] } }
    val title = @Composable { m: Modifier ->
        Text(label, m, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (LocalDensity.current.fontScale > 1.15f) {
        Column(modifier.fillMaxWidth()) {
            title(Modifier)
            choices(Modifier)
        }
    } else {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            title(Modifier.width(72.dp))
            choices(Modifier.weight(1f))
        }
    }
}
