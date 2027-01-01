package com.cir0cuit.devtoys.tools.encoders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor

/** Names from HTML 4 for characters that have several. Without lang and rang, which HTML 4 gave to other characters. */
private const val HTML4_NAMES =
    "macr plusmn acute frac12 Aring Omega sigmaf thetasym piv lsquo rsquo ldquo rdquo bdquo Dagger bull hellip image weierp real " +
    "alefsym larr uarr rarr darr harr hArr empty isin notin ni radic prop ang and or there4 sim cong asymp le ge sub sup sube supe " +
    "perp loz spades clubs hearts"

internal object HtmlEntityCodec {
    private val namedEntities: Map<Int, String> by lazy {
        HtmlEntityData.categoriesMap.values.flatten()
            .filter { (s, _) -> s.isNotEmpty() && s.codePointCount(0, s.length) == 1 }
            .associate { (s, entity) -> s.codePointAt(0) to entity } +
            HTML4_NAMES.split(' ').map { "&$it;" }.associateBy { reverseEntities.getValue(it).codePointAt(0) }
    }
    private val reverseEntities: Map<String, String> by lazy {
        HtmlEntityData.categoriesMap.values.flatten().associate { (symbol, entity) -> entity to symbol }
    }
    private val entityRegex = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[A-Za-z][A-Za-z0-9]*);")
    private val windows1252 = charset("windows-1252")

    fun encode(input: String): String = buildString {
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            when {
                cp == '\''.code -> append("&#39;")
                cp > 127 || cp == '"'.code || cp == '&'.code || cp == '<'.code || cp == '>'.code -> append(namedEntities[cp] ?: "&#$cp;")
                else -> append(cp.toChar())
            }
            i += Character.charCount(cp)
        }
    }

    fun decode(input: String): String =
        entityRegex.replace(input) { m ->
            val body = m.groupValues[1]
            if (!body.startsWith("#")) return@replace reverseEntities[m.value] ?: m.value
            // Regex guarantees valid digits, so null here means overflow -> out of range.
            val cp = (if (body[1] == 'x' || body[1] == 'X') body.substring(2).toIntOrNull(16) else body.substring(1).toIntOrNull()) ?: -1
            // WHATWG numeric character reference end state
            when {
                cp <= 0 || cp > 0x10FFFF || cp in 0xD800..0xDFFF -> "�"
                cp in 0x80..0x9F -> String(byteArrayOf(cp.toByte()), windows1252).takeIf { it != "�" } ?: cp.toChar().toString()
                else -> String(Character.toChars(cp))
            }
        }
}

class HtmlEntityTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "html-entity",
        title = R.string.html_entity_title,
        description = R.string.html_entity_description,
        icon = Icons.Default.Html,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = R.string.html_entity_keywords,
        accepts = setOf(ShareKind.TEXT)
    )

    @Composable
    override fun Content(modifier: Modifier) {
        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            EncodeDecodePane(HtmlEntityCodec::encode, HtmlEntityCodec::decode, extraMode = stringResource(R.string.html_entity_mode_symbols)) { EntityList() }
        }
    }

    @OptIn(ExperimentalLayoutApi::class) // FlowRow
    @Composable
    private fun EntityList() {
        var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }
        var query by rememberText()
        val clipboardManager = LocalClipboardManager.current
        val matches = remember(query) {
            val q = query.trim()
            if (q.isEmpty()) emptyList()
            else HtmlEntityData.categoriesMap.values.flatten().filter { (symbol, code) -> symbol == q || code.contains(q, ignoreCase = true) }
        }

        @Composable
        fun EntityRow(symbol: String, code: String) {
            // The buttons move to their own line when a long name or a large font leaves no room for them.
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                    Text(symbol, style = MaterialTheme.typography.titleLarge, modifier = Modifier.widthIn(min = 40.dp))
                    Text(code, style = CodeTextStyle)
                }
                Row {
                    TextButton(onClick = { clipboardManager.setText(AnnotatedString(symbol)) }) { Text(stringResource(R.string.html_entity_copy_symbol)) }
                    TextButton(onClick = { clipboardManager.setText(AnnotatedString(code)) }) { Text(stringResource(R.string.html_entity_copy_code)) }
                }
            }
        }

        MonoTextField(query, { query = it }, stringResource(R.string.html_entity_search), minLines = 1, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (query.isNotBlank()) {
                if (matches.isEmpty()) item { Text(stringResource(R.string.html_entity_no_match, query.trim()), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(matches) { (symbol, code) -> EntityRow(symbol, code) }
            } else {
                HtmlEntityData.categoriesMap.forEach { (category, entities) ->
                    val isExpanded = category in expanded
                    item(key = category) {
                        val name = HtmlEntityData.emojiGroupLabels[category]?.let { stringResource(it) } ?: stringResource(R.string.html_entity_category_letter, category)
                        ListItem(
                            headlineContent = { Text(name, style = MaterialTheme.typography.titleSmall) },
                            supportingContent = { Text(pluralStringResource(R.plurals.html_entity_count, entities.size, entities.size)) },
                            trailingContent = { Icon(if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { expanded = if (isExpanded) expanded - category else expanded + category }
                        )
                    }
                    if (isExpanded) items(entities) { (symbol, code) -> EntityRow(symbol, code) }
                }
            }
        }
    }
}
