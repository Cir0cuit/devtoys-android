package com.cir0cuit.devtoys.tools.developer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val MAX_MAC_ROWS = 200
private const val OUI_URL = "https://standards-oui.ieee.org/oui/oui.txt"
private const val MIN_OUI_PREFIXES = 1000
// The IEEE file is about 6.4 MB; anything far larger is not it.
private const val MAX_OUI_BYTES = 32L * 1024 * 1024

class MacAddressTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "mac",
        title = R.string.mac_title,
        description = R.string.mac_description,
        icon = Icons.Default.SettingsEthernet,
        category = ToolCategory.NETWORK_SYSTEM,
        keywords = R.string.mac_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var input by rememberText("00:1A:2B:3C:4D:5E")
        val context = LocalContext.current
        val strings = rememberStrings()
        LaunchedEffect(Unit) { OuiIndex.load(context.applicationContext) }
        val vendors = OuiIndex.list?.vendors
        fun vendorOf(mac: String) = vendorName(mac, vendors, strings)

        val parsed = rememberNetResult(input) { macsFromInput(input) }?.getOrNull()

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoInputField(input, { input = it }, stringResource(R.string.mac_input), isError = input.isNotBlank() && parsed?.macs?.isEmpty() == true, maxLines = 8)
            Spacer(modifier = Modifier.height(16.dp))
            when {
                parsed == null -> {}
                parsed.macs.isEmpty() -> Text(
                    stringResource(R.string.mac_hint),
                    color = if (input.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                parsed.macs.size == 1 -> {
                    val mac = parsed.macs[0]
                    LabeledValueSlab(macRows(mac, vendorOf(mac), parsed.fromIpv6, strings))
                    if (isLocalMac(mac) && macKind(mac) == MacKind.UNICAST) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.mac_local_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    val macs = parsed.macs
                    Text(
                        if (macs.size > MAX_MAC_ROWS) strings.plural(R.plurals.mac_found_capped, macs.size, macs.size, MAX_MAC_ROWS) else strings.plural(R.plurals.mac_found, macs.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    LabeledValueSlab(macs.take(MAX_MAC_ROWS).map { "${vendorOf(it)} · ${strings.get(macKind(it).inList)}" to formatMac(it, ":") })
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            // The file is for other programs, so it is the same in every language.
                            val english = context.englishStrings()
                            val csv = "mac,vendor,type,administration\n" + macs.joinToString("\n") { m ->
                                listOf(formatMac(m, ":"), vendorName(m, vendors, english), macKind(m).id, if (isLocalMac(m)) "local" else "universal")
                                    .joinToString(",") { v -> if (v.contains(',') || v.contains('"')) "\"${v.replace("\"", "\"\"")}\"" else v }
                            }
                            shareText(context, csv, strings.get(R.string.mac_share_title))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.mac_share_csv))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            VendorListCard(OuiIndex.list)
        }
    }
}

/** Shows whether a vendor list is imported and lets the user download, import, replace or remove it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VendorListCard(list: OuiList?) {
    val context = LocalContext.current
    val strings = rememberStrings()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) OuiIndex.import(context.applicationContext, uri)
    }
    // An old error is of no use when the tool is opened again, but it stays when the phone is rotated.
    DisposableEffect(Unit) { onDispose { if (context.findActivity()?.isChangingConfigurations != true) OuiIndex.message = null } }
    val pick = {
        try {
            launcher.launch(arrayOf("text/plain", "text/*", "application/octet-stream"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, UiR.string.common_no_file_manager, Toast.LENGTH_LONG).show()
        }
    }
    val busy = OuiIndex.busy
    val imported = !list?.vendors.isNullOrEmpty()

    Surface(Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.mac_vendor_list), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                if (list == null) {
                    stringResource(R.string.mac_vendor_list_loading)
                } else if (imported) {
                    // Other languages have their own order of day, month and year.
                    val dateFormat = if (Locale.getDefault().language == "en") DateTimeFormatter.ofPattern("d MMM yyyy") else DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    val date = dateFormat.format(Instant.ofEpochMilli(list.importedAt).atZone(ZoneId.systemDefault()))
                    strings.plural(R.plurals.mac_vendor_list_imported, list.vendors.size, list.vendors.size, date)
                } else {
                    stringResource(R.string.mac_vendor_list_none)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (list != null) Spacer(Modifier.height(12.dp))
            if (list != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (imported) {
                    OutlinedButton(onClick = pick, enabled = !busy) { Text(stringResource(R.string.mac_replace)) }
                    OutlinedButton(onClick = { OuiIndex.remove(context.applicationContext) }, enabled = !busy) { Text(stringResource(R.string.mac_remove)) }
                } else {
                    OutlinedButton(onClick = { openUrl(context, OUI_URL) }) { Text(stringResource(R.string.mac_download)) }
                    FilledTonalButton(onClick = pick, enabled = !busy) { Text(stringResource(R.string.mac_import)) }
                }
            }
            if (busy) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            OuiIndex.message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it.asString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}

/** Organization names by 6-hex-digit prefix; empty when nothing is imported. */
private class OuiList(val vendors: Map<String, String>, val importedAt: Long)

/**
 * The oui.txt the user imported into app-private storage, indexed once per process. It is Compose state and works in
 * its own scope, so an import goes on across rotation and the new screen shows its progress and result.
 */
private object OuiIndex {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    /** Null until [load] has finished. */
    var list by mutableStateOf<OuiList?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<UiText?>(null)

    private fun file(context: Context) = File(context.filesDir, "oui.txt")

    fun load(context: Context) = enqueue {
        if (list == null) {
            val f = file(context)
            list = OuiList(runCatching { if (f.exists()) f.bufferedReader().useLines { parseOui(it) } else emptyMap() }.getOrDefault(emptyMap()), f.lastModified())
        }
    }

    fun import(context: Context, uri: Uri) {
        busy = true
        message = null
        enqueue {
            message = when (runCatching { replaceFile(context, uri) }.getOrNull()) {
                true -> null
                false -> uiText(R.string.mac_error_not_oui)
                null -> uiText(R.string.mac_error_read)
            }
            busy = false
        }
    }

    fun remove(context: Context) = enqueue {
        message = null
        file(context).delete()
        list = OuiList(emptyMap(), 0)
    }

    private fun enqueue(work: () -> Unit) {
        scope.launch { lock.withLock { work() } }
    }

    /**
     * Streams [uri] into a temporary file and moves it over oui.txt only if it parses as an IEEE
     * listing. Returns false when the file is rejected; throws when it cannot be read.
     */
    private fun replaceFile(context: Context, uri: Uri): Boolean {
        val tmp = File(context.filesDir, "oui.txt.tmp")
        try {
            val withinLimit = context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out -> copyAtMost(input, out, MAX_OUI_BYTES) }
            } ?: throw IOException("Could not open the file")
            if (!withinLimit) return false
            val parsed = tmp.bufferedReader().useLines { parseOui(it) }
            if (!isOuiListing(parsed)) return false
            if (!tmp.renameTo(file(context))) throw IOException("Could not save the file")
            list = OuiList(parsed, file(context).lastModified())
            return true
        } finally {
            tmp.delete()
        }
    }
}

/** Copies at most [limit] bytes; false if the input is longer. */
private fun copyAtMost(input: InputStream, out: OutputStream, limit: Long): Boolean {
    val buf = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buf)
        if (n < 0) return true
        total += n
        if (total > limit) return false
        out.write(buf, 0, n)
    }
}

/** True when a parsed file is plausibly the IEEE oui.txt rather than some other text file. */
internal fun isOuiListing(map: Map<String, String>) = map.size >= MIN_OUI_PREFIXES

/** Reads the "XXXXXX     (base 16)\t\tVendor" lines of the IEEE oui.txt. */
internal fun parseOui(lines: Sequence<String>): Map<String, String> {
    val map = HashMap<String, String>(65536)
    for (line in lines) {
        val i = line.indexOf("(base 16)")
        if (i < 6) continue
        val prefix = line.substring(0, 6)
        if (!prefix.all { it in '0'..'9' || it in 'A'..'F' }) continue
        val vendor = line.substring(i + 9).trim()
        if (vendor.isNotEmpty()) map.putIfAbsent(prefix, vendor)
    }
    return map
}

// macOS and BSD arp leave out leading zeros (0:1a:2b:3c:4d:5e), so only the colon form takes single digits.
private val MAC_REGEX = Regex(
    "(?i)(?<![0-9a-f:])(?:[0-9a-f]{1,2}(?::[0-9a-f]{1,2}){5}|[0-9a-f]{2}(?:-[0-9a-f]{2}){5}|[0-9a-f]{4}\\.[0-9a-f]{4}\\.[0-9a-f]{4}|[0-9a-f]{12})(?![0-9a-f:])"
)

internal data class MacInput(val macs: List<String>, val fromIpv6: Boolean = false)

/** Every MAC in the text as 12 uppercase hex digits, or, when there is none, the MACs inside EUI-64 IPv6 addresses. */
internal fun macsFromInput(text: String): MacInput {
    val t = text.trim()
    val found = MAC_REGEX.findAll(t).map { m ->
        m.value.split(':').joinToString("") { it.padStart(2, '0') }.filter { it.isLetterOrDigit() }.uppercase()
    }.distinct().toList()
    if (found.isNotEmpty()) return MacInput(found)
    val fromIpv6 = t.split(Regex("[\\s,]+")).filter { ':' in it }
        .mapNotNull { token -> parseIpv6Bytes(token.substringBefore('/'))?.let(::eui64ToMac) }.distinct()
    if (fromIpv6.isNotEmpty()) return MacInput(fromIpv6, fromIpv6 = true)
    val hex = t.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.uppercase()
    return MacInput(if (hex.length == 12) listOf(hex) else emptyList())
}

/** Vendor of [mac], or why there is none; [vendors] is null while the list loads. */
internal fun vendorName(mac: String, vendors: Map<String, String>?, strings: Strings): String = when {
    macKind(mac) == MacKind.BROADCAST -> strings.get(R.string.mac_vendor_broadcast)
    isLocalMac(mac) -> strings.get(if (macKind(mac) == MacKind.MULTICAST) R.string.mac_vendor_multicast else R.string.mac_vendor_local)
    vendors == null -> strings.get(R.string.mac_vendor_loading)
    vendors.isEmpty() -> strings.get(R.string.mac_vendor_no_list)
    else -> vendors[mac.take(6)] ?: strings.get(R.string.mac_vendor_unknown)
}

internal fun formatMac(mac: String, sep: String) = mac.chunked(2).joinToString(sep)

private fun firstOctet(mac: String) = mac.take(2).toInt(16)

internal fun isLocalMac(mac: String) = firstOctet(mac) and 2 != 0

/** [id] is the name in exported files, [label] stands alone and [inList] follows the vendor. */
internal enum class MacKind(val id: String, @StringRes val label: Int, @StringRes val inList: Int) {
    BROADCAST("broadcast", R.string.mac_type_broadcast, R.string.mac_type_broadcast_in_list),
    MULTICAST("multicast", R.string.mac_type_multicast, R.string.mac_type_multicast_in_list),
    UNICAST("unicast", R.string.mac_type_unicast, R.string.mac_type_unicast_in_list)
}

internal fun macKind(mac: String) = when {
    mac == "FFFFFFFFFFFF" -> MacKind.BROADCAST
    firstOctet(mac) and 1 != 0 -> MacKind.MULTICAST
    else -> MacKind.UNICAST
}

/** Modified EUI-64 interface ID (RFC 4291 appendix A) as four hextets. */
internal fun macToEui64(mac: String): List<Int> {
    val b = mac.chunked(2).map { it.toInt(16) }.toMutableList()
    b[0] = b[0] xor 2
    val e = b.take(3) + listOf(0xFF, 0xFE) + b.drop(3)
    return e.chunked(2).map { (hi, lo) -> (hi shl 8) or lo }
}

/** MAC inside an EUI-64 interface ID (ff:fe in the middle), or null. */
internal fun eui64ToMac(addr: ByteArray): String? {
    if (addr[11] != 0xFF.toByte() || addr[12] != 0xFE.toByte()) return null
    val b = listOf(8, 9, 10, 13, 14, 15).map { addr[it].toInt() and 0xFF }.toMutableList()
    b[0] = b[0] xor 2
    return b.joinToString("") { "%02X".format(it) }
}

private fun macRows(mac: String, vendor: String, fromIpv6: Boolean, strings: Strings): List<Pair<String, String>> {
    val eui = macToEui64(mac)
    return listOfNotNull(
        if (fromIpv6) strings.get(R.string.mac_address) to formatMac(mac, ":") else null,
        strings.get(R.string.mac_vendor) to vendor,
        strings.get(R.string.mac_type) to strings.get(macKind(mac).label),
        strings.get(R.string.mac_administration) to strings.get(if (isLocalMac(mac)) R.string.mac_administration_local else R.string.mac_administration_universal),
        strings.get(R.string.mac_format_colon) to formatMac(mac, ":"),
        strings.get(R.string.mac_format_hyphen) to formatMac(mac, "-"),
        strings.get(R.string.mac_format_cisco) to mac.chunked(4).joinToString(".").lowercase(),
        strings.get(R.string.mac_eui64) to eui.joinToString(":") { "%x".format(it) },
        strings.get(R.string.mac_link_local) to formatIpv6Hextets(listOf(0xFE80, 0, 0, 0) + eui)
    )
}
