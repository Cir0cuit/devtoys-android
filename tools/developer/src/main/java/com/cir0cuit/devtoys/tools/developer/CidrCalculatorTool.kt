package com.cir0cuit.devtoys.tools.developer

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import java.math.BigInteger

private const val MAX_SUBNETS = 1024

class CidrCalculatorTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "cidr",
        title = R.string.cidr_title,
        description = R.string.cidr_description,
        icon = Icons.Default.Router,
        category = ToolCategory.NETWORK_SYSTEM,
        keywords = R.string.cidr_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        // All inputs live here so switching modes keeps them.
        var mode by rememberSaveable { mutableIntStateOf(0) }
        var input by rememberText("192.168.1.0/24")
        var tests by rememberText()
        var byHosts by rememberSaveable { mutableStateOf(false) }
        var newPrefix by rememberText("26")
        var hosts by rememberText("50, 20, 10")
        var rangeStart by rememberText("192.168.1.10")
        var rangeEnd by rememberText("192.168.1.100")
        var list by rememberText("10.0.0.0/24\n10.0.1.0/24\n10.0.2.0/23")
        var listTests by rememberText()

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(0, 1, 2, 3), mode, { mode = it }) {
                stringResource(listOf(R.string.cidr_mode_subnet, R.string.cidr_mode_split, R.string.cidr_mode_range, R.string.cidr_mode_merge)[it])
            }
            Spacer(Modifier.height(16.dp))
            when (mode) {
                0 -> SubnetMode(input, { input = it }, tests, { tests = it })
                1 -> SplitMode(input, { input = it }, byHosts, { byHosts = it }, newPrefix, { newPrefix = it }, hosts, { hosts = it })
                2 -> RangeMode(rangeStart, { rangeStart = it }, rangeEnd, { rangeEnd = it })
                else -> MergeMode(list, { list = it }, listTests, { listTests = it })
            }
        }
    }

    // Kept as members for existing callers and tests.
    internal fun parseIpv6(s: String): ByteArray? = parseIpv6Bytes(s)
    internal fun formatIpv6(hextets: List<Int>): String = formatIpv6Hextets(hextets)
}

@Composable
private fun SubnetMode(input: String, onInput: (String) -> Unit, tests: String, onTests: (String) -> Unit) {
    val strings = rememberStrings()
    val parsed = remember(input) { runCatching { parseCidr(input) } }
    val c = parsed.getOrNull()
    MonoInputField(input, onInput, stringResource(R.string.cidr_input), isError = c == null)
    Spacer(Modifier.height(16.dp))
    if (c == null) {
        NetError(parsed.exceptionOrNull()?.uiText()?.asString() ?: stringResource(R.string.cidr_error_invalid))
        return
    }
    LabeledValueSlab(subnetRows(c, strings))
    Spacer(Modifier.height(16.dp))
    MonoTextField(tests, onTests, stringResource(R.string.cidr_tests), minLines = 2, maxLines = 8)
    if (tests.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        val result = rememberNetResult(c, tests, strings) { membership(tests, listOf(c), strings) }
        OutputPanel(result?.getOrNull().orEmpty(), label = stringResource(R.string.cidr_membership))
    }
}

internal fun subnetRows(c: Cidr, strings: Strings): List<Pair<String, String>> {
    val type = strings.get(if (c.prefix == 0) R.string.cidr_all_addresses else classifyIp(c.ip))
    val mask = IpAddr(prefixMask(c.ip.bits, c.prefix), c.ip.v6)
    return if (!c.ip.v6) {
        val m = mask.value.toLong()
        listOf(
            strings.get(R.string.cidr_network) to c.toString(),
            strings.get(R.string.cidr_netmask) to formatIp(mask),
            strings.get(R.string.cidr_wildcard) to formatIpv4(m xor 0xFFFFFFFFL),
            strings.get(R.string.cidr_netmask_hex) to "0x%08X".format(m),
            strings.get(R.string.cidr_netmask_binary) to java.lang.Long.toBinaryString(m or (1L shl 32)).drop(1).chunked(8).joinToString("."),
            strings.get(R.string.cidr_broadcast) to if (hasBroadcast(c)) formatIp(c.last) else strings.get(if (c.prefix == 31) R.string.cidr_no_broadcast_link else R.string.cidr_no_broadcast_host),
            strings.get(R.string.cidr_first_host) to formatIp(firstHost(c)),
            strings.get(R.string.cidr_last_host) to formatIp(lastHost(c)),
            strings.get(R.string.cidr_usable_hosts) to usableHosts(c).toString(),
            strings.get(R.string.ip_label_class) to ipv4Class(c.ip.value.toLong(), strings),
            strings.get(R.string.ip_label_type) to type,
            strings.get(R.string.cidr_reverse_zone) to reverseZone(c)
        )
    } else {
        listOfNotNull(
            strings.get(R.string.cidr_network) to c.toString(),
            strings.get(R.string.cidr_netmask) to formatIp(mask),
            strings.get(R.string.cidr_first_address) to formatIp(c.first),
            strings.get(R.string.cidr_last_address) to formatIp(c.last),
            strings.get(R.string.cidr_total_addresses) to c.size.toString(),
            if (c.prefix <= 64) strings.get(R.string.cidr_subnets_64) to BigInteger.ONE.shiftLeft(64 - c.prefix).toString() else null,
            strings.get(R.string.ip_label_type) to type,
            strings.get(R.string.cidr_reverse_zone) to reverseZone(c)
        )
    }
}

@Composable
private fun SplitMode(
    input: String, onInput: (String) -> Unit,
    byHosts: Boolean, onByHosts: (Boolean) -> Unit,
    newPrefix: String, onNewPrefix: (String) -> Unit,
    hosts: String, onHosts: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = rememberStrings()
    val network = remember(input) { runCatching { parseCidr(input) } }
    // Computed in composition like Subnet, so the first frame already shows the subnets; capped at MAX_SUBNETS.
    val result = remember(network, byHosts, newPrefix, hosts) {
        network.mapCatching { c ->
            if (byHosts) {
                val needs = hosts.split(',', ' ', ';', '\n').filter { it.isNotBlank() }.map {
                    it.trim().toIntOrNull()?.takeIf { n -> n > 0 } ?: throw UiException(R.string.cidr_error_host_count, it.trim())
                }
                requireUi(needs.size <= MAX_SUBNETS) { uiPlural(R.plurals.cidr_error_too_many_counts, MAX_SUBNETS) }
                splitByHosts(c, needs).let { it to BigInteger.valueOf(it.size.toLong()) }
            } else {
                val p = newPrefix.trim().removePrefix("/").toIntOrNull() ?: throw UiException(R.string.cidr_error_new_prefix)
                splitByPrefix(c, p, MAX_SUBNETS)
            }
        }
    }
    MonoInputField(input, onInput, stringResource(R.string.cidr_split_input), isError = network.isFailure)
    Spacer(Modifier.height(16.dp))
    SegmentedRow(listOf(false, true), byHosts, onByHosts) { stringResource(if (it) R.string.cidr_split_by_hosts else R.string.cidr_split_by_prefix) }
    Spacer(Modifier.height(8.dp))
    val splitError = network.isSuccess && result.isFailure
    if (byHosts) MonoInputField(hosts, onHosts, stringResource(R.string.cidr_split_hosts), isError = splitError)
    else MonoInputField(newPrefix, onNewPrefix, stringResource(R.string.cidr_split_prefix), isError = splitError)
    Spacer(Modifier.height(16.dp))

    val (subnets, total) = result.getOrElse { NetError(it.uiText()?.asString() ?: stringResource(R.string.cidr_error_split)); return }

    Text(
        if (total > BigInteger.valueOf(subnets.size.toLong())) strings.plural(R.plurals.cidr_subnets_shown, pluralCount(total), subnets.size, total)
        else strings.plural(R.plurals.cidr_subnets, subnets.size),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    val text = remember(subnets, strings) {
        subnets.joinToString("\n") { s ->
            val usable = usableHosts(s.cidr)
            val note = if (s.needed != null) strings.get(R.string.cidr_subnet_needs_usable, s.needed, usable) else strings.get(R.string.cidr_subnet_usable, usable)
            "${s.cidr}  ($note)\n  ${firstHost(s.cidr)} - ${lastHost(s.cidr)}"
        }
    }
    OutputPanel(text, label = stringResource(R.string.cidr_subnets_label))
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { shareText(context, subnetsCsv(subnets), strings.get(R.string.cidr_subnets_label)) }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.cidr_share_csv))
    }
}

/** An Int that takes the same plural form as [n]: the forms depend on the last digits. */
private fun pluralCount(n: BigInteger): Int {
    val million = BigInteger.valueOf(1_000_000)
    return if (n < million) n.toInt() else n.mod(million).add(million).toInt()
}

internal fun subnetsCsv(subnets: List<Subnet>): String =
    "network,prefix,first_host,last_host,broadcast,usable_hosts,needed\n" + subnets.joinToString("\n") { s ->
        val c = s.cidr
        listOf(c.first, c.prefix, firstHost(c), lastHost(c), if (hasBroadcast(c)) c.last else "", usableHosts(c), s.needed ?: "").joinToString(",")
    }

@Composable
private fun RangeMode(start: String, onStart: (String) -> Unit, end: String, onEnd: (String) -> Unit) {
    val result = rememberNetResult(start, end) {
        val a = parseIp(start) ?: throw UiException(R.string.cidr_error_start)
        val b = parseIp(end) ?: throw UiException(R.string.cidr_error_end)
        rangeToCidrs(a, b).joinToString("\n")
    }
    // A bad address marks its own field; a family mismatch or reversed range marks both.
    val failed = result?.isFailure == true
    val startBad = failed && parseIp(start) == null
    val endBad = failed && parseIp(end) == null
    MonoInputField(start, onStart, stringResource(R.string.cidr_range_start), isError = startBad || (failed && !endBad))
    Spacer(Modifier.height(8.dp))
    MonoInputField(end, onEnd, stringResource(R.string.cidr_range_end), isError = endBad || (failed && !startBad))
    Spacer(Modifier.height(16.dp))
    if (result == null) return
    result.fold({ OutputPanel(it, label = stringResource(R.string.cidr_range_result)) }, { NetError(it.uiText()?.asString() ?: stringResource(R.string.cidr_error_convert)) })
}

@Composable
private fun MergeMode(list: String, onList: (String) -> Unit, tests: String, onTests: (String) -> Unit) {
    val strings = rememberStrings()
    val parsed = rememberNetResult(list) {
        val blocks = parseCidrList(list)
        val merged = mergeCidrs(blocks)
        Triple(blocks, merged.joinToString("\n"), merged.size)
    }
    MonoInputField(list, onList, stringResource(R.string.cidr_merge_input), isError = parsed?.isFailure == true, minLines = 4, maxLines = 12)
    Spacer(Modifier.height(16.dp))
    if (parsed == null) return
    val (blocks, merged, mergedCount) = parsed.getOrElse { NetError(it.uiText()?.asString() ?: stringResource(R.string.cidr_error_list)); return }
    OutputPanel(merged, label = stringResource(R.string.cidr_merge_result, blocks.size, mergedCount))
    Spacer(Modifier.height(16.dp))
    MonoTextField(tests, onTests, stringResource(R.string.cidr_tests), minLines = 2, maxLines = 8)
    if (tests.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        val result = rememberNetResult(blocks, tests, strings) { membership(tests, blocks, strings) }
        OutputPanel(result?.getOrNull().orEmpty(), label = stringResource(R.string.cidr_membership))
    }
}
