package com.cir0cuit.devtoys.tools.encoders

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Filter1
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.math.BigInteger

internal fun parseBig(s: String, radix: Int): BigInteger? {
    var t = s.filterNot { it.isWhitespace() || it == '_' }
    val negative = t.startsWith("-")
    t = t.removePrefix("-")
    when (radix) {
        16 -> t = t.removePrefix("0x").removePrefix("0X")
        2 -> t = t.removePrefix("0b").removePrefix("0B")
        8 -> t = t.removePrefix("0o").removePrefix("0O")
    }
    if (t.isEmpty() || t.length > 4096 || t.startsWith("-") || t.startsWith("+")) return null
    return runCatching { BigInteger(t, radix) }.getOrNull()?.let { if (negative) it.negate() else it }
}

/** The [bits]-wide two's complement bit pattern of [v], or null when [v] does not fit. */
internal fun toWidth(v: BigInteger, bits: Int): BigInteger? {
    val limit = BigInteger.ONE.shiftLeft(bits)
    if (v >= limit || v < BigInteger.ONE.shiftLeft(bits - 1).negate()) return null
    return v.and(limit - BigInteger.ONE)
}

/** Reads an unsigned [bits]-wide pattern as a signed two's complement number. */
internal fun signedOf(pattern: BigInteger, bits: Int): BigInteger =
    if (pattern.testBit(bits - 1)) pattern - BigInteger.ONE.shiftLeft(bits) else pattern

/** Formats [v] in [radix], zero-padded to [padTo] digits, optionally with `_` groups and a 0x / 0b / 0o prefix. */
internal fun formatRadix(v: BigInteger, radix: Int, group: Boolean = false, prefix: Boolean = false, padTo: Int = 0): String {
    var digits = v.abs().toString(radix).padStart(padTo, '0')
    if (radix == 16) digits = digits.uppercase()
    if (group) {
        val size = if (radix == 10 || radix == 8) 3 else 4
        digits = digits.reversed().chunked(size).joinToString("_").reversed()
    }
    val p = if (prefix) PREFIXES[radix].orEmpty() else ""
    return (if (v.signum() < 0) "-" else "") + p + digits
}

/** Hex bytes of a [bits]-wide pattern, big-endian or little-endian. */
internal fun byteOrder(pattern: BigInteger, bits: Int, littleEndian: Boolean): String =
    pattern.toString(16).uppercase().padStart(bits / 4, '0').chunked(2).let { if (littleEndian) it.reversed() else it }.joinToString(" ")

class NumberBaseConverterTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "base-converter",
        title = R.string.number_base_title,
        description = R.string.number_base_description,
        icon = Icons.Default.Filter1,
        category = ToolCategory.CONVERTERS,
        keywords = R.string.number_base_keywords
    )

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class) // FilterChip, FlowRow
    @Composable
    override fun Content(modifier: Modifier) {
        var input by rememberText("42")
        var radixIndex by rememberSaveable { mutableStateOf(0) }
        var width by rememberSaveable { mutableStateOf(0) } // 0 = any
        var otherBase by rememberSaveable { mutableStateOf("36") }
        var group by rememberSaveable { mutableStateOf(false) }
        var prefix by rememberSaveable { mutableStateOf(false) }
        val radix = BASES[radixIndex].radix
        val value = remember(input, radix) { parseBig(input, radix) }
        val pattern = remember(value, width) { if (width == 0) value else value?.let { toWidth(it, width) } }
        val other = otherBase.toIntOrNull()?.takeIf { it in 2..36 }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(input, { input = it }, stringResource(R.string.number_base_number), minLines = 1)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.number_base_input_base), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            SegmentedRow(BASES.indices.toList(), radixIndex, { i ->
                // Keep the same number, with its sign, when switching base, so the choice only changes how it is read.
                value?.let { input = formatRadix(it, BASES[i].radix) }
                radixIndex = i
            }) { stringResource(BASES[it].label) }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectField(stringResource(R.string.number_base_width), width, WIDTHS, { width = it }, Modifier.weight(1f), optionLabel = { if (it == 0) stringResource(R.string.number_base_width_any) else stringResource(R.string.number_base_width_bits, it) })
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    otherBase, { otherBase = it.filter(Char::isDigit).take(2) },
                    label = { Text(stringResource(R.string.number_base_other_base), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    isError = other == null,
                    textStyle = CodeTextStyle,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = group, onClick = { group = !group }, label = { Text(stringResource(R.string.number_base_group_digits)) })
                FilterChip(selected = prefix, onClick = { prefix = !prefix }, label = { Text(stringResource(R.string.number_base_prefix)) })
            }
            Spacer(Modifier.height(16.dp))
            when {
                input.isNotBlank() && value == null -> ErrorText(stringResource(BASES[radixIndex].invalid))
                value != null && pattern == null -> ErrorText(pluralStringResource(R.plurals.number_base_error_too_wide, width, width))
                else -> {
                    val rows = mutableListOf<Pair<String, String>>()
                    fun fmt(r: Int, padBits: Boolean) = pattern?.let {
                        formatRadix(it, r, group, prefix, if (padBits && width != 0) (width + bitsPerDigit(r) - 1) / bitsPerDigit(r) else 0)
                    } ?: ""
                    if (width == 0) {
                        rows += stringResource(R.string.number_base_decimal) to fmt(10, false)
                    } else {
                        rows += stringResource(R.string.number_base_unsigned) to fmt(10, false)
                        rows += stringResource(R.string.number_base_signed) to (pattern?.let { formatRadix(signedOf(it, width), 10, group) } ?: "")
                    }
                    rows += stringResource(R.string.number_base_hexadecimal) to fmt(16, true)
                    rows += stringResource(R.string.number_base_binary) to fmt(2, true)
                    rows += stringResource(R.string.number_base_octal) to fmt(8, false)
                    if (other != null) rows += stringResource(R.string.number_base_base_n, other) to fmt(other, false)
                    if (width >= 16) {
                        rows += stringResource(R.string.number_base_bytes_big_endian) to (pattern?.let { byteOrder(it, width, false) } ?: "")
                        rows += stringResource(R.string.number_base_bytes_little_endian) to (pattern?.let { byteOrder(it, width, true) } ?: "")
                    }
                    ValueSlab(rows)
                }
            }
        }
    }
}

// Only hex and binary are padded to the bit width.
private fun bitsPerDigit(radix: Int) = if (radix == 16) 4 else 1

/** A base the input can be in. [invalid] says that the input is not a number in this base. */
private class InputBase(val radix: Int, @StringRes val label: Int, @StringRes val invalid: Int)

private val BASES = listOf(
    InputBase(10, R.string.number_base_tab_dec, R.string.number_base_error_decimal),
    InputBase(16, R.string.number_base_tab_hex, R.string.number_base_error_hexadecimal),
    InputBase(2, R.string.number_base_tab_bin, R.string.number_base_error_binary),
    InputBase(8, R.string.number_base_tab_oct, R.string.number_base_error_octal)
)
private val WIDTHS = listOf(0, 8, 16, 32, 64)
private val PREFIXES = mapOf(16 to "0x", 2 to "0b", 8 to "0o")
