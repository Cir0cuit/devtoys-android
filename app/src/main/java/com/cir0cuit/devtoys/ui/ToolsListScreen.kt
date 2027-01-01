package com.cir0cuit.devtoys.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.R
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.englishStrings
import com.cir0cuit.devtoys.core.ui.strings
import com.cir0cuit.devtoys.data.SettingsRepository
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolRegistry
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The texts the search looks at, prepared with [foldForSearch]. */
internal class SearchTexts(title: String, description: String, keywords: String) {
    val title = foldForSearch(title)
    val rest = foldForSearch("$keywords\n$description")
}

private val Marks = Regex("\\p{Mn}+")

/** Lower case without accents, so "generator hasel" finds "Generator haseł". */
internal fun foldForSearch(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Marks, "")
    .replace('ı', 'i').replace('ł', 'l').replace('đ', 'd').replace('ø', 'o')

/**
 * Search rank of a tool for [query], lower is better, or null when it does not match.
 * Every word of the query must match somewhere. Per word: title prefix 0, start of a title word 1,
 * anywhere in the title 2, description or keywords 3; the word ranks are summed. [tool] holds the texts
 * in the app's language and in English, and the better of the two counts for each word.
 */
internal fun searchRank(tool: List<SearchTexts>, query: String): Int? {
    val words = foldForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    return words.sumOf { word ->
        val wordStart = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(word))
        tool.minOf { texts ->
            when {
                texts.title.startsWith(word) -> 0
                wordStart.containsMatchIn(texts.title) -> 1
                word in texts.title -> 2
                word in texts.rest -> 3
                else -> NO_MATCH
            }
        }.also { if (it == NO_MATCH) return null }
    }
}

private const val NO_MATCH = 4

/** The searchable texts of every tool, in the app's language and in English. */
private fun searchIndex(context: Context, tools: List<Tool>): List<Pair<Tool, List<SearchTexts>>> {
    val languages = listOf(context.strings(), context.englishStrings())
    return tools.map { tool -> tool to with(tool.descriptor) { languages.map { SearchTexts(it.get(title), it.get(description), it.get(keywords)) } } }
}

/** Tools matching [query], best match first; ties keep registry order. */
private fun searchTools(index: List<Pair<Tool, List<SearchTexts>>>, query: String): List<Tool> =
    index.mapNotNull { (tool, texts) -> searchRank(texts, query)?.let { tool to it } }
        .sortedBy { it.second }
        .map { it.first }

/** A screen so short (a phone in landscape) that the keyboard leaves room for little else. */
internal val isShortScreen: Boolean
    @Composable get() = LocalConfiguration.current.screenHeightDp < 480

@Composable
fun ToolsListScreen(
    toolRegistry: ToolRegistry,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onToolClick: (Tool) -> Unit
) {
    val allTools = toolRegistry.getAllTools()
    val favorites by settingsRepository.favoriteTools.collectAsState()
    val recentIds by settingsRepository.recentTools.collectAsState()
    val scope = rememberCoroutineScope()
    val query = searchQuery.trim()
    val context = LocalContext.current
    // Built off the main thread; null for a moment after the list appears.
    val searchIndex by produceState<List<Pair<Tool, List<SearchTexts>>>?>(null, context, allTools) {
        value = withContext(Dispatchers.Default) { searchIndex(context, allTools) }
    }

    @Composable
    fun ToolItem(tool: Tool) = ToolRow(
        descriptor = tool.descriptor,
        isFavorite = tool.descriptor.id in favorites,
        onClick = { onToolClick(tool) },
        onToggleFavorite = { scope.launch { settingsRepository.toggleFavorite(tool.descriptor.id) } }
    )

    // On a short screen the title gives way while searching, so results stay visible above the keyboard.
    var searchFocused by remember { mutableStateOf(false) }
    val shortScreen = isShortScreen
    val showTitle = !searchFocused || !shortScreen
    // The list stays anchored on the search field when the title comes back above it
    // (search unfocused, or back from a tool), which would leave the title off-screen.
    LaunchedEffect(showTitle) {
        if (showTitle && shortScreen && listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
    }

    LazyColumn(modifier = modifier.fillMaxSize(), state = listState) {
        if (showTitle) item(key = "title") { ScreenTitle("DevToys") }
        item(key = "search") {
            SearchField(searchQuery, onSearchQueryChange, toolCount = allTools.size, Modifier.onFocusChanged { searchFocused = it.isFocused })
        }

        if (query.isNotEmpty()) {
            val results = searchIndex?.let { searchTools(it, query) }.orEmpty()
            if (results.isEmpty() && searchIndex != null) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.tools_search_empty, query),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                    )
                }
            }
            items(results, key = { it.descriptor.id }) { ToolItem(it) }
        } else {
            val recents = recentIds.mapNotNull { toolRegistry.getToolById(it) }
            if (recents.isNotEmpty()) {
                item(key = "recent-header") { SectionHeader(stringResource(R.string.tools_recent)) }
                item(key = "recent-row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recents, key = { it.descriptor.id }) { tool ->
                            RecentTile(tool) { onToolClick(tool) }
                        }
                    }
                }
            }
            allTools.groupBy { it.descriptor.category }.toSortedMap().forEach { (category, tools) ->
                item(key = "header-${category.name}") {
                    SectionHeader(stringResource(category.label), count = tools.size)
                }
                items(tools, key = { it.descriptor.id }) { ToolItem(it) }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, toolCount: Int, modifier: Modifier = Modifier) {
    val slab = LocalSlabColor.current
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(stringResource(R.string.tools_search, toolCount), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.tools_search_clear))
                }
            }
        } else null,
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = slab,
            unfocusedContainerColor = slab,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        )
    )
}

@Composable
private fun RecentTile(tool: Tool, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            // Grows with the font size, otherwise long words break in the middle.
            .width(128.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Icon(
            tool.descriptor.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            stringResource(tool.descriptor.title),
            style = MaterialTheme.typography.labelLarge.copy(hyphens = Hyphens.Auto),
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
internal fun ScreenTitle(text: String) {
    FitText(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        style = MaterialTheme.typography.displaySmall
    )
}

@Composable
internal fun SectionHeader(text: String, count: Int? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (count != null) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
