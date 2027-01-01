package com.cir0cuit.devtoys.core.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private val MinPaneScreenHeight = 520.dp

/** System bars plus the camera cutout, which the Material defaults leave out. */
val ScreenInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolScaffold(
    title: String,
    onInfoClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val chrome = LocalToolChrome.current
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = ScreenInsets,
        topBar = {
            TopAppBar(
                windowInsets = ScreenInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                title = { FitText(title) },
                navigationIcon = {
                    if (chrome != null) {
                        IconButton(onClick = chrome.onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                        }
                    }
                },
                actions = {
                    if (onInfoClick != null) {
                        IconButton(onClick = onInfoClick) {
                            Icon(Icons.Default.Info, contentDescription = stringResource(R.string.common_about_tool))
                        }
                    }
                    if (chrome != null) {
                        IconButton(onClick = chrome.onToggleFavorite) {
                            Icon(
                                if (chrome.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = stringResource(if (chrome.isFavorite) R.string.common_favorite_remove else R.string.common_favorite_add),
                                tint = if (chrome.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        val colModifier = Modifier
            .padding(padding)
            .consumeWindowInsets(padding)
            .fillMaxSize()
            .imePadding()

        if (scrollable) {
            Column(colModifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = content)
        } else {
            // Panes sized with weight() need a bounded height. When the window is shorter than
            // MinPaneScreenHeight (landscape, keyboard open), keep that height and scroll instead
            // of squeezing the panes to nothing.
            BoxWithConstraints(colModifier) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .height(maxOf(maxHeight, MinPaneScreenHeight))
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    content = content
                )
            }
        }
    }
}
