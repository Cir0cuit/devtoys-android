package com.cir0cuit.devtoys.tools.developer

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.cir0cuit.devtoys.core.ui.MonoTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Single-line MonoTextField; [isError] marks the field whose value caused the error shown below it. */
@Composable
internal fun MonoInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    maxLines: Int = 1
) = MonoTextField(value, onValueChange, label, modifier, minLines, maxLines, isError)

@Composable
internal fun NetError(message: String, modifier: Modifier = Modifier) {
    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
}

/** Keys up to this many characters get their first result at once. */
private const val INSTANT_CHARS = 10_000

/**
 * Runs [compute] on Dispatchers.Default after a short debounce whenever [keys] change; a newer
 * key cancels the previous run. The first result is there at once, so the page keeps its height and scroll
 * position on rotation; only for long input it is null until it arrives.
 */
@Composable
internal fun <T> rememberNetResult(vararg keys: Any?, compute: () -> T): Result<T>? {
    val first = remember { if (keys.sumOf { it.toString().length } <= INSTANT_CHARS) runCatching(compute) else null }
    val state by produceState(first, *keys) {
        delay(200)
        value = withContext(Dispatchers.Default) { runCatching(compute) }
    }
    return state
}
