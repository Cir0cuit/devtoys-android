package com.cir0cuit.devtoys.tools.encoders

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.net.URLDecoder
import java.net.URLEncoder

internal enum class UrlMode(@StringRes val label: Int) { COMPONENT(R.string.url_mode_component), FULL(R.string.url_mode_full), FORM(R.string.url_mode_form) }

/** Percent-encodes UTF-8 bytes, leaving ASCII letters, digits and [keep] as they are. */
private fun percentEncode(input: String, keep: String): String = buildString {
    for (b in input.toByteArray(Charsets.UTF_8)) {
        val c = b.toInt().toChar()
        if (b >= 0 && (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in keep)) append(c) else append("%%%02X".format(b))
    }
}

/**
 * Component: RFC 3986 unreserved characters only (stricter than encodeURIComponent).
 * Full URL: like JavaScript encodeURI, keeps the URL's structure characters.
 * Form: application/x-www-form-urlencoded, space as '+'.
 */
internal fun urlEncode(input: String, mode: UrlMode = UrlMode.COMPONENT): String = when (mode) {
    UrlMode.COMPONENT -> percentEncode(input, "-_.~")
    UrlMode.FULL -> percentEncode(input, "-_.~!*'();/?:@&=+$,#")
    UrlMode.FORM -> URLEncoder.encode(input, "UTF-8")
}

// Escape lone '%' so URLDecoder does not reject the whole string.
internal fun urlDecode(input: String): String = URLDecoder.decode(input.replace(LONE_PERCENT, "%25"), "UTF-8")

/** Decodes a path or fragment, where '+' is a plus sign and not a space. */
internal fun urlDecodeLiteralPlus(input: String): String = urlDecode(input.replace("+", "%2B"))

private val LONE_PERCENT = Regex("%(?![0-9A-Fa-f]{2})")

/** A note when [input] has a '%' without two hex digits or escapes that are not valid UTF-8, else null. */
internal fun urlDecodeWarning(input: String): UiText? {
    if (LONE_PERCENT.containsMatchIn(input)) return uiText(R.string.url_warning_lone_percent)
    val bytes = java.io.ByteArrayOutputStream()
    var i = 0
    while (i < input.length) {
        if (input[i] == '%') { bytes.write(input.substring(i + 1, i + 3).toInt(16)); i += 3 }
        else { bytes.write(input.substring(i, i + 1).toByteArray()); i++ }
    }
    val valid = runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())) }.isSuccess
    return if (valid) null else uiText(R.string.url_warning_invalid_utf8)
}

/** Decodes until the text stops changing, for double-encoded input like `%2520`. */
internal fun urlDecodeRepeatedly(input: String): String {
    var current = input
    repeat(10) {
        val next = urlDecode(current)
        if (next == current) return current
        current = next
    }
    return current
}

internal data class UrlParts(
    val scheme: String?,
    val userInfo: String?,
    val host: String?,
    val port: String?,
    val path: String,
    val query: String?,
    val fragment: String?
) {
    val params: List<Pair<String, String>>
        get() = query.orEmpty().split('&').filter { it.isNotEmpty() }.map {
            urlDecode(it.substringBefore('=')) to urlDecode(it.substringAfter('=', ""))
        }
}

// RFC 3986 appendix B.
private val URL_REGEX = Regex("""^(([^:/?#]+):)?(//([^/?#]*))?([^?#]*)(\?([^#]*))?(#(.*))?""")

internal fun parseUrl(url: String): UrlParts? {
    val m = URL_REGEX.find(url.trim()) ?: return null
    val g = m.groupValues
    val authority = m.groups[4]?.value
    val hostPort = authority?.substringAfterLast('@')
    // A bracketed IPv6 host keeps its colons; the port follows the closing bracket.
    val portSep = hostPort?.let { if (it.startsWith("[")) it.indexOf("]:").let { i -> if (i < 0) -1 else i + 1 } else it.lastIndexOf(':') } ?: -1
    return UrlParts(
        scheme = m.groups[2]?.value,
        userInfo = authority?.takeIf { '@' in it }?.substringBeforeLast('@'),
        host = if (portSep >= 0) hostPort!!.substring(0, portSep) else hostPort,
        port = if (portSep >= 0) hostPort!!.substring(portSep + 1) else null,
        path = g[5],
        query = m.groups[7]?.value,
        fragment = m.groups[9]?.value
    )
}

private val TRACKING_PARAMS = setOf("fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "igshid", "mc_cid", "mc_eid", "_ga", "_gl")

internal fun isTrackingParam(name: String) = name.startsWith("utm_") || name in TRACKING_PARAMS

/** The URL with tracking parameters (utm_*, fbclid, gclid, ...) removed; other parameters keep their encoding. */
internal fun stripTracking(url: String): String {
    val trimmed = url.trim()
    val beforeFragment = trimmed.substringBefore('#')
    val fragment = trimmed.substringAfter('#', "").let { if ('#' in trimmed) "#$it" else "" }
    if ('?' !in beforeFragment) return trimmed
    val kept = beforeFragment.substringAfter('?').split('&').filter { it.isNotEmpty() && !isTrackingParam(urlDecode(it.substringBefore('='))) }
    return beforeFragment.substringBefore('?') + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + fragment
}

@Composable
private fun UrlParser() {
    var input by rememberText()
    val parts = remember(input) { if (input.isBlank()) null else parseUrl(input) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        MonoTextField(input, { input = it }, stringResource(R.string.url_parse_input), minLines = 3)
        Spacer(Modifier.height(16.dp))
        if (parts != null) {
            ValueSlab(
                listOfNotNull(
                    stringResource(R.string.url_part_scheme) to parts.scheme.orEmpty(),
                    parts.userInfo?.let { stringResource(R.string.url_part_user_info) to it },
                    stringResource(R.string.url_part_host) to parts.host.orEmpty(),
                    parts.port?.let { stringResource(R.string.url_part_port) to it },
                    stringResource(R.string.url_part_path) to urlDecodeLiteralPlus(parts.path),
                    stringResource(R.string.url_part_fragment) to parts.fragment?.let(::urlDecodeLiteralPlus).orEmpty()
                )
            )
            val params = remember(parts) { parts.params }
            if (params.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.url_query_parameters), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                ValueSlab(params)
                if (params.any { isTrackingParam(it.first) }) {
                    Spacer(Modifier.height(16.dp))
                    OutputPanel(remember(input) { stripTracking(input) }, label = stringResource(R.string.url_without_tracking))
                }
            }
        }
    }
}

class UrlEncoderTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "url",
        title = R.string.url_title,
        description = R.string.url_description,
        icon = Icons.Default.Link,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = R.string.url_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @OptIn(ExperimentalMaterial3Api::class) // FilterChip
    @Composable
    override fun Content(modifier: Modifier) {
        var mode by rememberSaveable { mutableStateOf(UrlMode.COMPONENT) }
        var repeatDecode by rememberSaveable { mutableStateOf(false) }
        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            EncodeDecodePane(
                encode = { urlEncode(it, mode) },
                decode = { if (repeatDecode) urlDecodeRepeatedly(it) else urlDecode(it) },
                optionsKey = mode to repeatDecode,
                decodeWarning = ::urlDecodeWarning,
                options = { isEncode ->
                    if (isEncode) {
                        SegmentedRow(UrlMode.entries, mode, { mode = it }) { stringResource(it.label) }
                    } else {
                        FilterChip(selected = repeatDecode, onClick = { repeatDecode = !repeatDecode }, label = { Text(stringResource(R.string.url_decode_repeatedly)) })
                    }
                    Spacer(Modifier.height(8.dp))
                },
                extraMode = stringResource(R.string.url_mode_parse),
                extraContent = { UrlParser() }
            )
        }
    }
}
