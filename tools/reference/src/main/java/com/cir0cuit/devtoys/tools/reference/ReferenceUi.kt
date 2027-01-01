package com.cir0cuit.devtoys.tools.reference

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle

@Composable
internal fun SearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = query,
        onValueChange = { onQueryChange(it.take(MAX_QUERY_CHARS)) },
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.reference_search_clear))
                }
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Collapsible section header: titleSmall with a trailing chevron, no fill. */
@Composable
internal fun SectionHeader(title: String, expanded: Boolean, onToggle: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (onToggle != null) {
            Icon(
                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(if (expanded) R.string.reference_collapse else R.string.reference_expand, title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Marks a row that copies its text when tapped. */
@Composable
internal fun CopyIcon(modifier: Modifier = Modifier) {
    Icon(
        Icons.Default.ContentCopy,
        contentDescription = null, // the row's click label says it
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(8.dp).size(18.dp)
    )
}

/** Width of [chars] characters in [CodeTextStyle] at the current font scale, plus a gap to the next column. */
@Composable
internal fun codeColumnWidth(chars: Int): Dp = with(LocalDensity.current) { CodeTextStyle.fontSize.toDp() * 0.6f * chars } + 16.dp

/**
 * List state that returns to the first row when [key] changes, such as for a new query. A keyed list would otherwise
 * stay at the row it showed before and hide better matches above it. Rotation keeps the scroll position.
 */
@Composable
internal fun rememberTopListState(key: String): LazyListState {
    val state = rememberLazyListState()
    var shownKey by rememberSaveable { mutableStateOf(key) }
    LaunchedEffect(key) {
        if (key != shownKey) {
            shownKey = key
            state.scrollToItem(0)
        }
    }
    return state
}

private const val MAX_QUERY_CHARS = 200
