package com.cir0cuit.devtoys.tools.encoders

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.previewOf
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlin.experimental.xor
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal fun rotN(input: String, s: Int): String =
    String(CharArray(input.length) { i ->
        when (val c = input[i]) {
            in 'a'..'z' -> 'a' + (c - 'a' + s) % 26
            in 'A'..'Z' -> 'A' + (c - 'A' + s) % 26
            else -> c
        }
    })

/** ROT47: rotates the 94 printable ASCII characters `!`..`~`. */
internal fun rot47(input: String): String =
    input.map { c -> if (c in '!'..'~') '!' + (c - '!' + 47) % 94 else c }.joinToString("")

/** ROT18: ROT13 on letters plus ROT5 on digits. */
internal fun rot18(input: String): String =
    rotN(input, 13).map { c -> if (c in '0'..'9') '0' + (c - '0' + 5) % 10 else c }.joinToString("")

internal fun atbash(input: String): String =
    input.map { c ->
        when (c) {
            in 'a'..'z' -> 'z' - (c - 'a')
            in 'A'..'Z' -> 'Z' - (c - 'A')
            else -> c
        }
    }.joinToString("")

/** Vigenère over ASCII letters; the key position advances only on letters. Null when [key] has no letters. */
internal fun vigenere(input: String, key: String, decrypt: Boolean): String? {
    val shifts = key.filter { it in 'a'..'z' || it in 'A'..'Z' }.map { it.lowercaseChar() - 'a' }
    if (shifts.isEmpty()) return null
    var i = 0
    return input.map { c ->
        if (c !in 'a'..'z' && c !in 'A'..'Z') return@map c
        val s = shifts[i++ % shifts.size].let { if (decrypt) 26 - it else it }
        rotN(c.toString(), s)[0]
    }.joinToString("")
}

/** Repeating-key XOR. */
internal fun xorBytes(data: ByteArray, key: ByteArray): ByteArray =
    ByteArray(data.size) { data[it] xor key[it % key.size] }

private val ENGLISH_FREQ = doubleArrayOf(
    8.2, 1.5, 2.8, 4.3, 12.7, 2.2, 2.0, 6.1, 7.0, 0.15, 0.77, 4.0, 2.4,
    6.7, 7.5, 1.9, 0.095, 6.0, 6.3, 9.1, 2.8, 0.98, 2.4, 0.15, 2.0, 0.074
)

private val COMMON_BIGRAMS = (
    "th he in er an re on at en nd ti es or te of ed is it al ar st to nt ng se ha as ou io " +
    "le ve co me de hi ri ro ic ne ea ra ce li ch ll be ma si om ur"
).split(' ').toSet()

private val COMMON_WORDS = (
    "the of and to in is you that it he was for on are as with his they at be this have from or " +
    "one had by but not what all were we when your can said there an each which she do how their " +
    "if will up other about out many then them these so some her would make like him into time has " +
    "look two more go see no way could people my than first been who its now day did get come made may i a am"
).split(' ').toSet()

/**
 * How English-like the text looks; higher is better. Sums the share of letters in common English
 * words (weighted double), the share of letter pairs that are common English bigrams, and a
 * chi-squared letter-frequency term. Chi-squared alone ranks gibberish first on short input.
 */
// ponytail: fixed word and bigram lists; switch to quadgram log-likelihood if ranking long texts matters.
internal fun englishScore(text: String): Double {
    val words = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    val letters = words.sumOf { it.length }
    if (letters == 0) return Double.NEGATIVE_INFINITY
    val counts = IntArray(26)
    words.forEach { w -> w.forEach { counts[it - 'a']++ } }
    val chi = counts.indices.sumOf { i -> val expected = letters * ENGLISH_FREQ[i] / 100; (counts[i] - expected).let { it * it } / expected }
    val pairs = words.sumOf { it.length - 1 }
    val bigramHits = words.sumOf { w -> (0 until w.length - 1).count { w.substring(it, it + 2) in COMMON_BIGRAMS } }
    val wordLetters = words.filter { it in COMMON_WORDS }.sumOf { it.length }
    return 2.0 * wordLetters / letters + (if (pairs > 0) bigramHits.toDouble() / pairs else 0.0) + 1 / (1 + chi / letters)
}

/** All 25 Caesar shifts as (shift, text), most English-like first. */
internal fun allShifts(input: String): List<Pair<Int, String>> =
    (1..25).map { it to rotN(input, it) }.sortedByDescending { englishScore(it.second) }

internal enum class Cipher(@StringRes val label: Int) {
    CAESAR(R.string.rot13_cipher_caesar), ROT47(R.string.rot13_cipher_rot47), ROT18(R.string.rot13_cipher_rot18),
    ATBASH(R.string.rot13_cipher_atbash), VIGENERE(R.string.rot13_cipher_vigenere), XOR(R.string.rot13_cipher_xor)
}

private const val SHIFTS_PREVIEW_CHARS = 2_000

class Rot13Tool : Tool {
    override val descriptor = ToolDescriptor(
        id = "rot13",
        title = R.string.rot13_title,
        description = R.string.rot13_description,
        icon = Icons.AutoMirrored.Filled.RotateRight,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = R.string.rot13_keywords
    )

    @OptIn(ExperimentalMaterial3Api::class) // FilterChip
    @Composable
    override fun Content(modifier: Modifier) {
        var input by rememberText()
        var cipher by rememberSaveable { mutableStateOf(Cipher.CAESAR) }
        var shift by rememberSaveable { mutableStateOf(13f) }
        var showAll by rememberSaveable { mutableStateOf(false) }
        var key by rememberText()
        var decrypt by rememberSaveable { mutableStateOf(false) }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(
                input, { input = it },
                stringResource(if (cipher == Cipher.XOR && decrypt) R.string.rot13_input_hex else R.string.rot13_input_text),
                minLines = 4
            )
            Spacer(Modifier.height(16.dp))
            SelectField(stringResource(R.string.rot13_cipher), cipher, Cipher.entries, { cipher = it }, optionLabel = { stringResource(it.label) })
            Spacer(Modifier.height(16.dp))
            when (cipher) {
                Cipher.CAESAR -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.rot13_shift), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(shift.toInt().toString(), style = CodeTextStyle)
                        // ROT13 is the common case; offer a way back after sliding away from it.
                        TextButton(onClick = { shift = 13f }, enabled = shift.toInt() != 13) { Text("ROT13") }
                    }
                    // The slider reports values just below a step, such as 5.9999995.
                    Slider(value = shift, onValueChange = { shift = it.roundToInt().toFloat() }, valueRange = 1f..25f, steps = 23)
                    FilterChip(selected = showAll, onClick = { showAll = !showAll }, label = { Text(stringResource(R.string.rot13_show_all_shifts)) })
                    Spacer(Modifier.height(8.dp))
                }
                Cipher.VIGENERE, Cipher.XOR -> {
                    MonoTextField(key, { key = it }, stringResource(R.string.rot13_key), minLines = 1, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    SegmentedRow(listOf(false, true), decrypt, { decrypt = it }) { stringResource(if (it) R.string.rot13_decrypt else R.string.rot13_encrypt) }
                    Spacer(Modifier.height(16.dp))
                }
                else -> Unit
            }

            val result = rememberConversion(input, listOf(cipher, decrypt), live = shift to key) { text ->
                when (cipher) {
                    Cipher.CAESAR -> Conversion(rotN(text, shift.toInt()))
                    Cipher.ROT47 -> Conversion(rot47(text))
                    Cipher.ROT18 -> Conversion(rot18(text))
                    Cipher.ATBASH -> Conversion(atbash(text))
                    Cipher.VIGENERE -> Conversion(vigenere(text, key, decrypt) ?: throw UiException(R.string.rot13_error_key_letters))
                    Cipher.XOR -> {
                        requireUi(key.isNotEmpty()) { uiText(R.string.rot13_error_key_empty) }
                        if (decrypt) conversionOf(xorBytes(hexDecodeBytes(text), key.toByteArray()))
                        else Conversion(xorBytes(text.toByteArray(), key.toByteArray()).toHex())
                    }
                }
            }
            val bytes = result?.bytes
            when {
                result?.error != null -> ErrorText(result.error)
                bytes != null -> BinaryOutput(bytes)
                else -> OutputPanel(
                    result?.text.orEmpty(),
                    label = stringResource(when {
                        cipher == Cipher.XOR && !decrypt -> R.string.rot13_output_encrypted_hex
                        (cipher == Cipher.XOR || cipher == Cipher.VIGENERE) && decrypt -> R.string.rot13_output_decrypted
                        else -> R.string.rot13_output_result
                    })
                )
            }

            if (cipher == Cipher.CAESAR && showAll && input.isNotEmpty()) {
                val shifts by produceState(emptyList<Pair<Int, String>>(), input) {
                    if (value.isNotEmpty()) delay(150)
                    value = withContext(Dispatchers.Default) { allShifts(previewOf(input, SHIFTS_PREVIEW_CHARS)) }
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.rot13_all_shifts), style = MaterialTheme.typography.titleSmall)
                if (input.length > SHIFTS_PREVIEW_CHARS) {
                    Text(
                        stringResource(R.string.rot13_shifts_shortened, SHIFTS_PREVIEW_CHARS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                ValueSlab(shifts.map { (s, text) -> "ROT$s" to text }, copyText = { rotN(input, shifts[it].first) })
            }
        }
    }
}
