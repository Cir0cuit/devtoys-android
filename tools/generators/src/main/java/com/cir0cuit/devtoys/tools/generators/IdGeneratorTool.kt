package com.cir0cuit.devtoys.tools.generators

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.copySensitive
import com.cir0cuit.devtoys.core.ui.rememberSecret
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.security.SecureRandom
import java.util.Random
import kotlin.math.roundToInt

internal enum class IdKind(val label: UiText) {
    ULID(UiText.Plain("ULID")),
    NANOID(UiText.Plain("NanoID")),
    SNOWFLAKE(UiText.Plain("Snowflake")),
    KSUID(UiText.Plain("KSUID")),
    TOKEN(uiText(R.string.idgen_kind_token)),
}

internal enum class NanoAlphabet(@StringRes val label: Int, val chars: String) {
    URL(R.string.idgen_alphabet_url, NANOID_URL),
    ALNUM(R.string.idgen_alphabet_alphanumeric, BASE62),
    HEX(R.string.idgen_hex, "0123456789abcdef"),
    DIGITS(R.string.idgen_alphabet_numbers, "0123456789"),
    NO_LOOKALIKES(R.string.generators_no_lookalikes, NANOID_NO_LOOKALIKES),
    CUSTOM(R.string.idgen_alphabet_custom, ""),
}

private val ID_COUNTS = listOf(1, 5, 10, 25)
private val TOKEN_BYTES = listOf(16, 20, 32, 64)

internal data class IdOptions(
    val nanoSize: Int = 21,
    val alphabet: String = NANOID_URL,
    val snowflakeEpoch: Long = DISCORD_EPOCH,
    val machine: Int = 0,
    val tokenBytes: Int = 32,
    val encoding: TokenEncoding = TokenEncoding.BASE64URL,
    val prefix: String = "",
)

/** [count] IDs of [kind]; time-ordered kinds are sorted so a batch is monotonic. */
internal fun generateIds(kind: IdKind, count: Int, o: IdOptions, nowMs: Long, rng: Random): List<String> = when (kind) {
    // ponytail: sorting the batch gives in-batch monotonicity; no cross-call counter.
    IdKind.ULID -> List(count) { ulid(nowMs, rng) }.sorted()
    IdKind.NANOID -> List(count) { nanoId(o.nanoSize, o.alphabet, rng) }
    IdKind.SNOWFLAKE -> List(count) { snowflake(nowMs, o.snowflakeEpoch, o.machine, it).toString() }
    IdKind.KSUID -> List(count) { ksuid(nowMs / 1000, rng) }.sorted()
    IdKind.TOKEN -> List(count) { o.prefix + encodeToken(ByteArray(o.tokenBytes).also(rng::nextBytes), o.encoding) }
}

/** Human-readable count such as "2.3 billion" for the collision hint. */
internal fun roughCount(n: Double, strings: Strings): String = when {
    n >= 1e15 -> "%.1e".format(n).split('e').let { (mantissa, exp) -> "$mantissa × 10^${exp.toInt()}" }
    n >= 1e12 -> strings.get(R.string.idgen_trillion, n / 1e12)
    n >= 1e9 -> strings.get(R.string.idgen_billion, n / 1e9)
    n >= 1e6 -> strings.get(R.string.idgen_million, n / 1e6)
    else -> "%,d".format(n.toLong())
}

class IdGeneratorTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "id-gen",
        title = R.string.idgen_title,
        description = R.string.idgen_description,
        icon = Icons.Default.Tag,
        category = ToolCategory.GENERATORS,
        keywords = R.string.idgen_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var tab by rememberSaveable { mutableStateOf(0) }
        val panes = rememberSaveableStateHolder()
        val secrets = rememberSecret()
        ToolScaffold(title = stringResource(descriptor.title), modifier = modifier) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { FitText(stringResource(R.string.generators_generate)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { FitText(stringResource(R.string.idgen_tab_inspect)) })
            }
            Spacer(Modifier.height(16.dp))
            panes.SaveableStateProvider(tab) {
                if (tab == 0) GeneratePane(secrets) else InspectPane(stringResource(R.string.idgen_field_id))
            }
        }
    }

    /** [secrets] keeps the last tokens and NanoIDs in memory. */
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun GeneratePane(secrets: MutableState<String>) {
        var kind by rememberSaveable { mutableStateOf(IdKind.ULID) }
        var count by rememberSaveable { mutableStateOf(1) }
        var nanoSize by rememberSaveable { mutableStateOf(21) }
        var alphabetChoice by rememberSaveable { mutableStateOf(NanoAlphabet.URL) }
        var customAlphabet by rememberText()
        var discordEpoch by rememberSaveable { mutableStateOf(true) }
        var machineText by rememberSaveable { mutableStateOf("0") }
        var tokenBytes by rememberSaveable { mutableStateOf(32) }
        var encoding by rememberSaveable { mutableStateOf(TokenEncoding.BASE64URL) }
        var prefix by rememberText()
        var nonce by rememberSaveable { mutableStateOf(0) }
        val context = LocalContext.current

        val alphabet = if (alphabetChoice == NanoAlphabet.CUSTOM) nanoAlphabet(customAlphabet) else alphabetChoice.chars
        val machine = machineText.toIntOrNull()?.takeIf { it in 0..1023 }
        val error = when {
            kind == IdKind.NANOID && alphabet.length < 2 -> R.string.idgen_error_alphabet
            kind == IdKind.SNOWFLAKE && machine == null -> R.string.idgen_error_machine
            else -> null
        }
        val options = IdOptions(nanoSize, alphabet, if (discordEpoch) DISCORD_EPOCH else TWITTER_EPOCH, machine ?: 0, tokenBytes, encoding, prefix.take(32))
        val generate = { generateIds(kind, count, options, System.currentTimeMillis(), SecureRandom()).joinToString("\n") }
        val output = when {
            error != null -> ""
            // Tokens, and NanoIDs used as such, are secrets and must not reach saved instance state.
            kind == IdKind.TOKEN || kind == IdKind.NANOID -> keptSecret(secrets, listOf(kind, count, options, nonce), generate)
            else -> rememberSaveable(kind, count, options, nonce) { generate() }
        }

        SelectField(stringResource(R.string.idgen_type), kind, IdKind.entries.toList(), { kind = it }, optionLabel = { it.label.asString() })
        when (kind) {
            IdKind.NANOID -> {
                Spacer(Modifier.height(8.dp))
                SelectField(stringResource(R.string.idgen_alphabet), alphabetChoice, NanoAlphabet.entries.toList(), { alphabetChoice = it }, optionLabel = { stringResource(it.label) })
                if (alphabetChoice == NanoAlphabet.CUSTOM) {
                    Spacer(Modifier.height(8.dp))
                    SingleLineField(customAlphabet, { customAlphabet = it.take(256) }, stringResource(R.string.idgen_custom_alphabet), isError = error != null)
                }
                Spacer(Modifier.height(8.dp))
                SliderSetting(stringResource(R.string.idgen_size), nanoSize, 4..64) { nanoSize = it }
            }
            IdKind.SNOWFLAKE -> {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.idgen_epoch), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                SegmentedRow(listOf(true, false), discordEpoch, { discordEpoch = it }) { if (it) "Discord" else "Twitter" }
                Spacer(Modifier.height(8.dp))
                SingleLineField(machineText, { machineText = it.filter(Char::isDigit).take(4) }, stringResource(R.string.idgen_machine_id), isError = machine == null, keyboardType = KeyboardType.Number)
            }
            IdKind.TOKEN -> {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.idgen_bytes), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                SegmentedRow(TOKEN_BYTES, tokenBytes, { tokenBytes = it })
                Spacer(Modifier.height(8.dp))
                SelectField(stringResource(R.string.idgen_encoding), encoding, TokenEncoding.entries.toList(), { encoding = it }, optionLabel = { it.label.asString() })
                Spacer(Modifier.height(8.dp))
                SingleLineField(prefix, { prefix = it.take(32) }, stringResource(R.string.idgen_prefix))
            }
            else -> Unit
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.generators_how_many), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        SegmentedRow(ID_COUNTS, count, { count = it })
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RegenerateButton(stringResource(R.string.generators_generate), enabled = error == null) { nonce++ }
            if (kind == IdKind.TOKEN) SensitiveCopyButton(enabled = output.isNotEmpty()) { copySensitive(context, output) }
        }
        Spacer(Modifier.height(16.dp))
        if (error != null) {
            Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        } else {
            if (kind == IdKind.NANOID || kind == IdKind.TOKEN) {
                val bits = if (kind == IdKind.NANOID) idEntropyBits(nanoSize, alphabet.length) else tokenBytes * 8.0
                val bitCount = bits.roundToInt()
                val ids = idsForOnePercentCollision(bits)
                // Every count from a million up takes the plural form of a million.
                val idForm = ids.coerceAtMost(1e6).toInt()
                Text(
                    pluralStringResource(R.plurals.idgen_entropy, bitCount, bitCount) + " " +
                        pluralStringResource(R.plurals.idgen_collision, idForm, roughCount(ids, rememberStrings())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
            }
            // Long tokens wrap, so a batch gets a blank line between items; Copy still gives one per line.
            val label = kind.label.asString()
            OutputPanel(content = if (kind == IdKind.TOKEN) output.replace("\n", "\n\n") else output, isCopyable = kind != IdKind.TOKEN, label = if (count == 1) label else stringResource(R.string.generators_batch, count, label))
        }
    }
}
