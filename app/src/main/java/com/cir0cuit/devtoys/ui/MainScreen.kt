package com.cir0cuit.devtoys.ui

import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.cir0cuit.devtoys.R
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.readTextFile
import com.cir0cuit.devtoys.core.ui.strings
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.extension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.LocalToolChrome
import com.cir0cuit.devtoys.core.ui.ScreenInsets
import com.cir0cuit.devtoys.core.ui.ToolChrome
import com.cir0cuit.devtoys.data.SettingsRepository
import com.cir0cuit.devtoys.tools.base.LocalSharedContent
import com.cir0cuit.devtoys.tools.base.SharedContent
import com.cir0cuit.devtoys.tools.base.SharedDelivery
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.kind
import com.cir0cuit.devtoys.tools.base.ToolRegistry
import kotlinx.coroutines.launch

private data class Tab(@StringRes val label: Int, val selectedIcon: ImageVector, val icon: ImageVector)

private val tabs = listOf(
    Tab(R.string.tab_tools, Icons.Filled.Build, Icons.Outlined.Build),
    Tab(R.string.tab_favorites, Icons.Filled.Star, Icons.Filled.StarBorder),
    Tab(R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

/** Hosts the tabs and the open tool. [onShareDone] is called once [shared] was handed to a tool or dismissed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    toolRegistry: ToolRegistry,
    settingsRepository: SettingsRepository,
    initialToolId: String? = null,
    shared: SharedContent? = null,
    onShareDone: () -> Unit = {},
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var activeToolId by rememberSaveable { mutableStateOf(initialToolId?.takeIf { toolRegistry.getToolById(it) != null }) }
    val activeTool = activeToolId?.let { toolRegistry.getToolById(it) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val favoritesListState = rememberLazyListState()
    val settingsScrollState = rememberScrollState()
    val saveableStateHolder = rememberSaveableStateHolder()
    val favorites by settingsRepository.favoriteTools.collectAsState()
    val scope = rememberCoroutineScope()

    // What the open tool received from another app, until it is closed.
    var delivered by remember { mutableStateOf<SharedDelivery?>(null) }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // A focused field that leaves composition keeps the keyboard up, so drop focus before switching screens.
    val dropFocus: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }

    // Compose's hide() is ignored by some IMEs (Samsung) once the search field has left composition,
    // so also close the keyboard at the window level whenever the open tool changes.
    val view = LocalView.current
    LaunchedEffect(activeToolId) {
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    val openTool: (Tool) -> Unit = { tool ->
        dropFocus()
        activeToolId = tool.descriptor.id
        scope.launch { settingsRepository.addRecent(tool.descriptor.id) }
    }
    val toggleFavorite: (String) -> Unit = { id -> scope.launch { settingsRepository.toggleFavorite(id) } }

    Surface(color = MaterialTheme.colorScheme.background) {
        if (activeTool != null) {
            val id = activeTool.descriptor.id
            val close = {
                dropFocus()
                activeToolId = null
                delivered = null
            }
            val chrome = ToolChrome(
                onBack = close,
                isFavorite = id in favorites,
                onToggleFavorite = { toggleFavorite(id) }
            )
            CompositionLocalProvider(
                LocalToolChrome provides chrome,
                LocalSharedContent provides delivered
            ) {
                saveableStateHolder.SaveableStateProvider(id) {
                    activeTool.Content(modifier = Modifier)
                }
            }
            BackHandler(onBack = close)
        } else {
            BackHandler(enabled = selectedTab != 0 || searchQuery.isNotEmpty()) {
                if (selectedTab != 0) selectedTab = 0 else searchQuery = ""
            }
            // With the keyboard open in landscape the bar would take most of the room left for search results.
            val showBar = !(isShortScreen && WindowInsets.isImeVisible)
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = ScreenInsets,
                bottomBar = {
                    if (showBar) NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp,
                        windowInsets = ScreenInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            val selected = selectedTab == index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { dropFocus(); selectedTab = index },
                                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                                label = { FitText(stringResource(tab.label)) }
                            )
                        }
                    }
                }
            ) { paddingValues ->
                val modifier = Modifier.padding(paddingValues).consumeWindowInsets(paddingValues).imePadding()
                when (selectedTab) {
                    0 -> ToolsListScreen(
                        toolRegistry = toolRegistry,
                        settingsRepository = settingsRepository,
                        modifier = modifier,
                        listState = listState,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it.take(200) },
                        onToolClick = openTool
                    )
                    1 -> FavoritesScreen(
                        toolRegistry = toolRegistry,
                        settingsRepository = settingsRepository,
                        modifier = modifier,
                        listState = favoritesListState,
                        onToolClick = openTool
                    )
                    2 -> SettingsScreen(
                        settingsRepository = settingsRepository,
                        modifier = modifier,
                        scrollState = settingsScrollState
                    )
                }
            }
        }
        if (shared != null) {
            val candidates = remember(shared) { shareCandidates(toolRegistry.getAllTools(), shared) }
            // A file whose type only one tool handles (for example .md) opens straight in that tool.
            val onlyTool = candidates.singleOrNull()?.takeIf { shared is SharedContent.File }
            var picked by remember(shared) { mutableStateOf(onlyTool) }
            LaunchedEffect(shared, picked) {
                if (candidates.isEmpty()) {
                    Toast.makeText(context, R.string.share_no_tool, Toast.LENGTH_SHORT).show()
                    onShareDone()
                }
                val tool = picked ?: return@LaunchedEffect
                contentFor(context, tool, shared)
                    .onSuccess {
                        delivered = SharedDelivery(it)
                        openTool(tool)
                        onShareDone()
                    }
                    .onFailure {
                        Toast.makeText(context, it.uiText()?.let { reason -> context.getString(R.string.share_open_failed, reason.get(context.strings())) } ?: context.getString(UiR.string.common_file_open_failed), Toast.LENGTH_LONG).show()
                        // Another tool in the list may still take it.
                        if (onlyTool == null) picked = null else onShareDone()
                    }
            }
            if (candidates.isNotEmpty() && onlyTool == null) {
                ShareSheet(candidates, shared, favorites, onPick = { picked = it }, onToggleFavorite = toggleFavorite, onDismiss = onShareDone)
            }
        }
    }
}

/** What [tool] receives for [shared]: a file is read as text for a tool that takes text but no files, and an SVG goes to an image tool as an image. */
private suspend fun contentFor(context: Context, tool: Tool, shared: SharedContent): Result<SharedContent> {
    val accepts = tool.descriptor.accepts
    return when {
        shared !is SharedContent.File || ShareKind.FILE in accepts -> Result.success(shared)
        ShareKind.TEXT in accepts -> withContext(Dispatchers.IO) { readTextFile(context, shared.uri) }.map { SharedContent.Text(it) }
        else -> Result.success(SharedContent.Image(shared.uri))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(
    tools: List<Tool>,
    shared: SharedContent,
    favorites: Set<String>,
    onPick: (Tool) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
        Text(
            when (shared) {
                is SharedContent.Image -> stringResource(R.string.share_open_image)
                is SharedContent.File -> stringResource(R.string.share_open_file, shared.name)
                is SharedContent.Text -> stringResource(R.string.share_open_text)
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(tools, key = { it.descriptor.id }) { tool ->
                val id = tool.descriptor.id
                ToolRow(tool.descriptor, id in favorites, onClick = { onPick(tool) }, onToggleFavorite = { onToggleFavorite(id) })
            }
        }
    }
}

internal const val SVG_TYPE = "image/svg+xml"

private val textLikeTypes = setOf(
    "application/json", "application/xml", "application/x-yaml", "application/yaml", "application/sql",
    "application/octet-stream" // what file managers send when they do not know the extension
)

/** Tools offered for [shared]: files by name and type, other content by kind. */
internal fun shareCandidates(tools: List<Tool>, shared: SharedContent): List<Tool> = when (shared) {
    is SharedContent.File -> fileCandidates(tools, shared.extension, shared.type)
    else -> tools.filter { shared.kind in it.descriptor.accepts }
}

/** Tools for a file: those that list its extension, otherwise tools for any file plus, unless the type rules out text, all text tools. */
internal fun fileCandidates(tools: List<Tool>, extension: String, type: String?): List<Tool> {
    // An SVG is both markup and an image. The QR scanner, which takes images and text, cannot decode one.
    if (type == SVG_TYPE) return tools.filter { "svg" in it.descriptor.fileTypes || it.descriptor.accepts == setOf(ShareKind.IMAGE) }
    val maybeText = type == null || type.startsWith("text/") || type in textLikeTypes
    return tools.filter { extension in it.descriptor.fileTypes }
        .ifEmpty { tools.filter { "*" in it.descriptor.fileTypes || (maybeText && ShareKind.TEXT in it.descriptor.accepts) } }
}
