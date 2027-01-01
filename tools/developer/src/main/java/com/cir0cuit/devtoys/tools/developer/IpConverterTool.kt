package com.cir0cuit.devtoys.tools.developer

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import java.security.SecureRandom

class IpConverterTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "ip-converter",
        title = R.string.ip_converter_title,
        description = R.string.ip_converter_description,
        icon = Icons.Default.Lan,
        category = ToolCategory.NETWORK_SYSTEM,
        keywords = R.string.ip_converter_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var input by rememberText("192.168.1.1")
        var ula by rememberSaveable { mutableStateOf("") }
        val strings = rememberStrings()
        val addr = remember(input) { parseIpFlexible(input) }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoInputField(input, { input = it }, stringResource(R.string.ip_converter_input), isError = addr == null)
            Spacer(Modifier.height(16.dp))
            if (addr == null) {
                NetError(stringResource(R.string.ip_converter_error))
            } else {
                LabeledValueSlab(ipRows(addr, strings))
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { ula = ulaPrefix(SecureRandom().nextLong() and 0xFF_FFFF_FFFFL) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.ip_converter_generate_ula)) }
            if (ula.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LabeledValueSlab(listOf(stringResource(R.string.ip_converter_ula) to ula))
            }
        }
    }
}

internal fun ipRows(a: IpAddr, strings: Strings): List<Pair<String, String>> {
    val v = a.value
    return if (!a.v6) {
        val n = v.toLong()
        listOf(
            strings.get(R.string.ip_converter_dotted) to formatIp(a),
            strings.get(R.string.ip_converter_decimal) to n.toString(),
            strings.get(R.string.ip_converter_hex) to "0x%08X".format(n),
            strings.get(R.string.ip_converter_octal) to "0" + java.lang.Long.toOctalString(n),
            strings.get(R.string.ip_converter_binary) to java.lang.Long.toBinaryString(n or (1L shl 32)).drop(1).chunked(8).joinToString("."),
            strings.get(R.string.ip_converter_mapped) to "::ffff:${formatIp(a)}",
            strings.get(R.string.ip_converter_6to4) to "2002:%x:%x::/48".format(n shr 16, n and 0xFFFF),
            strings.get(R.string.ip_converter_ptr) to ptrName(a),
            strings.get(R.string.ip_label_class) to ipv4Class(n, strings),
            strings.get(R.string.ip_label_type) to strings.get(classifyIp(a))
        )
    } else {
        val type = classifyIp(a)
        val embedded = when (type) {
            R.string.ip_type_ipv4_mapped, R.string.ip_type_nat64 -> formatIpv4(v.toLong() and 0xFFFFFFFFL)
            R.string.ip_type_6to4 -> formatIpv4(v.shiftRight(80).toLong() and 0xFFFFFFFFL)
            else -> null
        }
        val compressed = formatIp(a)
        listOfNotNull(
            strings.get(R.string.ip_converter_compressed) to compressed,
            strings.get(R.string.ip_converter_expanded) to expandIpv6(v),
            strings.get(R.string.ip_converter_decimal) to v.toString(),
            strings.get(R.string.ip_converter_hex) to "0x" + v.toString(16).padStart(32, '0').uppercase(),
            strings.get(R.string.ip_converter_binary) to v.toString(2).padStart(128, '0').chunked(16).joinToString(":"),
            embedded?.let { strings.get(R.string.ip_converter_embedded) to it },
            strings.get(R.string.ip_converter_ptr) to ptrName(a),
            strings.get(R.string.ip_converter_url) to "http://[$compressed]:8080/",
            strings.get(R.string.ip_label_type) to strings.get(type)
        )
    }
}
