package com.cir0cuit.devtoys.tools.reference

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Http
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor

internal class HttpStatus(val code: Int, val name: String, val meaning: String)

/** Status codes by group; the first value is the string resource of the group's heading. */
internal fun httpStatuses(strings: Strings): List<Pair<Int, List<HttpStatus>>> = listOf(
    R.string.http_group_1xx to listOf(
        HttpStatus(100, "Continue", strings.get(R.string.http_status_100)),
        HttpStatus(101, "Switching Protocols", strings.get(R.string.http_status_101)),
        HttpStatus(102, "Processing", strings.get(R.string.http_status_102)),
        HttpStatus(103, "Early Hints", strings.get(R.string.http_status_103))
    ),
    R.string.http_group_2xx to listOf(
        HttpStatus(200, "OK", strings.get(R.string.http_status_200)),
        HttpStatus(201, "Created", strings.get(R.string.http_status_201)),
        HttpStatus(202, "Accepted", strings.get(R.string.http_status_202)),
        HttpStatus(203, "Non-Authoritative Information", strings.get(R.string.http_status_203)),
        HttpStatus(204, "No Content", strings.get(R.string.http_status_204)),
        HttpStatus(205, "Reset Content", strings.get(R.string.http_status_205)),
        HttpStatus(206, "Partial Content", strings.get(R.string.http_status_206)),
        HttpStatus(207, "Multi-Status", strings.get(R.string.http_status_207)),
        HttpStatus(208, "Already Reported", strings.get(R.string.http_status_208)),
        HttpStatus(226, "IM Used", strings.get(R.string.http_status_226))
    ),
    R.string.http_group_3xx to listOf(
        HttpStatus(300, "Multiple Choices", strings.get(R.string.http_status_300)),
        HttpStatus(301, "Moved Permanently", strings.get(R.string.http_status_301)),
        HttpStatus(302, "Found", strings.get(R.string.http_status_302)),
        HttpStatus(303, "See Other", strings.get(R.string.http_status_303)),
        HttpStatus(304, "Not Modified", strings.get(R.string.http_status_304)),
        HttpStatus(305, "Use Proxy", strings.get(R.string.http_status_305)),
        HttpStatus(307, "Temporary Redirect", strings.get(R.string.http_status_307)),
        HttpStatus(308, "Permanent Redirect", strings.get(R.string.http_status_308))
    ),
    R.string.http_group_4xx to listOf(
        HttpStatus(400, "Bad Request", strings.get(R.string.http_status_400)),
        HttpStatus(401, "Unauthorized", strings.get(R.string.http_status_401)),
        HttpStatus(402, "Payment Required", strings.get(R.string.http_status_402)),
        HttpStatus(403, "Forbidden", strings.get(R.string.http_status_403)),
        HttpStatus(404, "Not Found", strings.get(R.string.http_status_404)),
        HttpStatus(405, "Method Not Allowed", strings.get(R.string.http_status_405)),
        HttpStatus(406, "Not Acceptable", strings.get(R.string.http_status_406)),
        HttpStatus(407, "Proxy Authentication Required", strings.get(R.string.http_status_407)),
        HttpStatus(408, "Request Timeout", strings.get(R.string.http_status_408)),
        HttpStatus(409, "Conflict", strings.get(R.string.http_status_409)),
        HttpStatus(410, "Gone", strings.get(R.string.http_status_410)),
        HttpStatus(411, "Length Required", strings.get(R.string.http_status_411)),
        HttpStatus(412, "Precondition Failed", strings.get(R.string.http_status_412)),
        HttpStatus(413, "Content Too Large", strings.get(R.string.http_status_413)),
        HttpStatus(414, "URI Too Long", strings.get(R.string.http_status_414)),
        HttpStatus(415, "Unsupported Media Type", strings.get(R.string.http_status_415)),
        HttpStatus(416, "Range Not Satisfiable", strings.get(R.string.http_status_416)),
        HttpStatus(417, "Expectation Failed", strings.get(R.string.http_status_417)),
        HttpStatus(418, "I'm a teapot", strings.get(R.string.http_status_418)),
        HttpStatus(421, "Misdirected Request", strings.get(R.string.http_status_421)),
        HttpStatus(422, "Unprocessable Content", strings.get(R.string.http_status_422)),
        HttpStatus(423, "Locked", strings.get(R.string.http_status_423)),
        HttpStatus(424, "Failed Dependency", strings.get(R.string.http_status_424)),
        HttpStatus(425, "Too Early", strings.get(R.string.http_status_425)),
        HttpStatus(426, "Upgrade Required", strings.get(R.string.http_status_426)),
        HttpStatus(428, "Precondition Required", strings.get(R.string.http_status_428)),
        HttpStatus(429, "Too Many Requests", strings.get(R.string.http_status_429)),
        HttpStatus(431, "Request Header Fields Too Large", strings.get(R.string.http_status_431)),
        HttpStatus(451, "Unavailable For Legal Reasons", strings.get(R.string.http_status_451))
    ),
    R.string.http_group_5xx to listOf(
        HttpStatus(500, "Internal Server Error", strings.get(R.string.http_status_500)),
        HttpStatus(501, "Not Implemented", strings.get(R.string.http_status_501)),
        HttpStatus(502, "Bad Gateway", strings.get(R.string.http_status_502)),
        HttpStatus(503, "Service Unavailable", strings.get(R.string.http_status_503)),
        HttpStatus(504, "Gateway Timeout", strings.get(R.string.http_status_504)),
        HttpStatus(505, "HTTP Version Not Supported", strings.get(R.string.http_status_505)),
        HttpStatus(506, "Variant Also Negotiates", strings.get(R.string.http_status_506)),
        HttpStatus(507, "Insufficient Storage", strings.get(R.string.http_status_507)),
        HttpStatus(508, "Loop Detected", strings.get(R.string.http_status_508)),
        HttpStatus(510, "Not Extended", strings.get(R.string.http_status_510)),
        HttpStatus(511, "Network Authentication Required", strings.get(R.string.http_status_511))
    )
)

internal fun filterStatuses(query: String, all: List<Pair<Int, List<HttpStatus>>>): List<Pair<Int, List<HttpStatus>>> {
    val q = query.trim()
    if (q.isEmpty()) return all
    return all.mapNotNull { (group, statuses) ->
        statuses.filter {
            it.code.toString().startsWith(q) || it.name.contains(q, ignoreCase = true) || it.meaning.contains(q, ignoreCase = true)
        }.takeIf { it.isNotEmpty() }?.let { group to it }
    }
}

internal fun filterHeaders(query: String, all: List<Pair<Int, List<HttpHeader>>>): List<Pair<Int, List<HttpHeader>>> {
    val q = query.trim()
    if (q.isEmpty()) return all
    return all.mapNotNull { (group, headers) ->
        headers.filter { it.name.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true) }
            .takeIf { it.isNotEmpty() }?.let { group to it }
    }
}

private val TABS = listOf(R.string.http_tab_status, R.string.http_tab_methods, R.string.http_tab_headers)

class HttpStatusTool : Tool {
    override val descriptor = ToolDescriptor(
        "http-status",
        R.string.http_title,
        R.string.http_description,
        Icons.Default.Http,
        ToolCategory.NETWORK_SYSTEM,
        R.string.http_keywords
    )

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content(modifier: Modifier) {
        val strings = rememberStrings()
        val allStatuses = remember(strings) { httpStatuses(strings) }
        val allMethods = remember(strings) { httpMethods(strings) }
        val allHeaders = remember(strings) { httpHeaders(strings) }
        var tab by rememberSaveable { mutableIntStateOf(0) }
        // One query per tab: a status code searched on Status would leave Methods and Headers empty.
        var queries by rememberSaveable { mutableStateOf(List(TABS.size) { "" }) }
        val query = queries[tab]
        var collapsed by rememberSaveable { mutableStateOf(listOf<Int>()) }
        var detailCode by rememberSaveable { mutableStateOf<Int?>(null) }
        val clipboardManager = LocalClipboardManager.current
        val focusManager = LocalFocusManager.current
        val copy: (String) -> Unit = { clipboardManager.setText(AnnotatedString(it)) }
        val listStates = queries.map { rememberTopListState(it.trim()) } // each tab keeps its own position
        val q = query.trim()

        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            SegmentedRow(TABS.indices.toList(), tab, { tab = it }) { stringResource(TABS[it]) }
            Spacer(Modifier.height(8.dp))
            SearchField(
                query,
                { value -> queries = queries.mapIndexed { i, old -> if (i == tab) value else old } },
                when (tab) { 0 -> stringResource(R.string.http_search_status); 1 -> stringResource(R.string.http_search_methods); else -> stringResource(R.string.http_search_headers) }
            )
            key(tab) {
                LazyColumn(state = listStates[tab], modifier = Modifier.fillMaxSize()) {
                    when (tab) {
                        0 -> {
                            val groups = filterStatuses(q, allStatuses)
                            if (groups.isEmpty()) item { EmptyHint(stringResource(R.string.http_empty_status, q)) }
                            groups.forEach { (group, statuses) ->
                                // While searching every match is shown, so collapsing is disabled.
                                val isExpanded = q.isNotEmpty() || group !in collapsed
                                item(key = group) {
                                    SectionHeader(stringResource(group), isExpanded, onToggle = if (q.isNotEmpty()) null else {
                                        { collapsed = if (isExpanded) collapsed + group else collapsed - group }
                                    })
                                }
                                if (isExpanded) {
                                    items(statuses, key = { it.code }) { status ->
                                        StatusRow(
                                            status,
                                            // Drops the keyboard, which would otherwise cover the bottom of the sheet.
                                            onOpen = { focusManager.clearFocus(); detailCode = status.code },
                                            onCopy = { copy("${status.code} ${status.name}") }
                                        )
                                    }
                                }
                            }
                        }
                        1 -> {
                            val methods = allMethods.filter { q.isEmpty() || it.name.contains(q, true) || it.description.contains(q, true) }
                            if (methods.isEmpty()) item { EmptyHint(stringResource(R.string.http_empty_methods, q)) }
                            items(methods, key = { it.name }) { MethodRow(it) { copy(it.name) } }
                        }
                        else -> {
                            val groups = filterHeaders(q, allHeaders)
                            if (groups.isEmpty()) item { EmptyHint(stringResource(R.string.http_empty_headers, q)) }
                            groups.forEach { (group, headers) ->
                                item(key = "h/$group") { SectionHeader(stringResource(group), true, onToggle = null) }
                                items(headers, key = { "h/${it.name}" }) { header ->
                                    HeaderRow(header) { copy("${header.name}: ${header.example}") }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }

        val detail = detailCode?.let { code -> allStatuses.flatMap { it.second }.find { it.code == code } }
        if (detail != null) {
            ModalBottomSheet(onDismissRequest = { detailCode = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                StatusDetail(detail) { copy("${detail.code} ${detail.name}") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatusRow(status: HttpStatus, onOpen: () -> Unit, onCopy: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClickLabel = stringResource(R.string.http_show_details), onLongClickLabel = stringResource(R.string.http_copy_status_line), onLongClick = onCopy, onClick = onOpen)
            .padding(vertical = 8.dp)
    ) {
        Text(
            status.code.toString(),
            style = CodeTextStyle,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(codeColumnWidth(3))
        )
        Column(Modifier.weight(1f)) {
            Text(status.name, style = MaterialTheme.typography.bodyLarge)
            Text(status.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusDetail(status: HttpStatus, onCopy: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        Text("${status.code} ${status.name}", style = MaterialTheme.typography.titleLarge)
        Text(status.meaning, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        HTTP_STATUS_TIPS[status.code]?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        LabeledSlab(
            listOfNotNull(
                stringResource(R.string.http_defined_in) to httpSpec(status.code, rememberStrings()),
                HTTP_STATUS_HEADERS[status.code]?.let { stringResource(R.string.http_related_headers) to it },
                stringResource(R.string.http_has_body) to yesNo(httpHasBody(status.code)),
                stringResource(R.string.http_cacheable_by_default) to yesNo(status.code in CACHEABLE_BY_DEFAULT),
                stringResource(R.string.http_worth_retrying) to stringResource(if (status.code in WORTH_RETRYING) R.string.http_yes_after_delay else R.string.http_no)
            ),
            Modifier.padding(top = 16.dp)
        )
        TextButton(onClick = onCopy, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.http_copy_status_line)) }
    }
}

@Composable
private fun MethodRow(method: HttpMethod, onCopy: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.http_copy_method), onClick = onCopy)
            .padding(vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(method.name, style = CodeTextStyle, color = MaterialTheme.colorScheme.primary)
                Text(method.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CopyIcon()
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Flag(stringResource(R.string.http_flag_safe), yesNo(method.safe), Modifier.weight(1f))
            Flag(stringResource(R.string.http_flag_idempotent), yesNo(method.idempotent), Modifier.weight(1f))
            Flag(stringResource(R.string.http_flag_cacheable), method.cacheable, Modifier.weight(1f))
            Flag(stringResource(R.string.http_flag_body), method.requestBody, Modifier.weight(1f))
        }
    }
}

@Composable
private fun yesNo(value: Boolean): String = stringResource(if (value) R.string.http_yes else R.string.http_no)

@Composable
private fun Flag(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        FitText(label, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        FitText(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HeaderRow(header: HttpHeader, onCopy: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(header.name, style = CodeTextStyle, color = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.http_header_note, header.kind, header.description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
        )
        Surface(
            color = LocalSlabColor.current,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.http_copy_header), onClick = onCopy)
        ) {
            Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${header.name}: ${header.example}",
                    style = CodeTextStyle,
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                )
                CopyIcon()
            }
        }
    }
}
