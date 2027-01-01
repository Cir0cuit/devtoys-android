package com.cir0cuit.devtoys.tools.data

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.uiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.cir0cuit.devtoys.core.ui.R as UiR

/** Typing debounce that skips the first run, so a tool opened with saved input shows its result at once. */
internal class Debounce {
    private var started = false
    suspend fun await(millis: Long) {
        if (started) delay(millis) else started = true
    }
}

@Composable
internal fun rememberDebounce(): Debounce = remember { Debounce() }

@Composable
internal fun ErrorText(message: UiText) {
    Text(message.asString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

/** Something the user should know about a result that is otherwise fine. */
@Composable
internal fun NoticeText(message: UiText) {
    Text(message.asString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Result slab, or the [error] in its place. */
@Composable
internal fun ResultPanel(output: String, error: UiText?, label: String = stringResource(UiR.string.common_output)) {
    if (error != null) ErrorText(error) else OutputPanel(output, label = label)
}

/** Converted [text], or an [error] to show instead; a [notice] goes next to a valid result. */
internal class Converted(val text: String, val error: UiText? = null, val notice: UiText? = null)

internal val TOO_DEEP: UiText = uiText(R.string.data_error_too_deep)

/** Runs [block] and turns every failure into an error text. Deep nesting and huge expansions end in an Error, not an Exception. */
internal inline fun converting(describe: (Exception) -> UiText, block: () -> Converted): Converted = try {
    block()
} catch (e: Exception) {
    Converted("", describe(e))
} catch (e: StackOverflowError) {
    Converted("", TOO_DEEP)
} catch (e: OutOfMemoryError) {
    Converted("", uiText(R.string.data_error_out_of_memory))
}

/** A [result] with the input and direction it belongs to. */
internal class Conversion(val input: String, val reversed: Boolean, val result: Converted)

/**
 * New input for the side the user switches to, or null to keep the one it has. A valid [result] is carried over unless the
 * user typed something else there, or [source] itself came from the other side. A document that cannot be converted moves
 * over as it is, so its error stays in view instead of the result of an older version.
 */
internal fun carriedInput(source: String, sourceTyped: Boolean, result: Converted, target: String, targetTyped: Boolean): String? = when {
    target.isNotBlank() && (targetTyped || !sourceTyped) -> null
    result.error == null && result.text.isNotEmpty() -> result.text
    source.isNotBlank() -> source
    else -> null
}

/** The two inputs of a converter that works in both directions, and which of them is in use. */
internal class TwoWayInput(
    forward: MutableState<String>, backward: MutableState<String>,
    forwardTyped: MutableState<Boolean>, backwardTyped: MutableState<Boolean>,
    reversed: MutableState<Boolean>, private val scope: CoroutineScope
) {
    private var forward by forward
    private var backward by backward
    private var forwardTyped by forwardTyped
    private var backwardTyped by backwardTyped
    var reversed by reversed
        private set
    private var switching: Job? = null

    val current: String get() = if (reversed) backward else forward

    private fun set(side: Boolean, text: String, typed: Boolean) {
        if (side) { backward = text; backwardTyped = typed } else { forward = text; forwardTyped = typed }
    }

    fun type(text: String) = set(reversed, text, typed = true)

    /** Replaces the input of one direction and switches to it. */
    fun open(text: String, reversed: Boolean) {
        switching?.cancel()
        set(reversed, text, typed = true)
        this.reversed = reversed
    }

    /** Switches with [result] as the new input, whatever the other side holds. */
    fun useResult(result: String) {
        switching?.cancel()
        set(!reversed, result, typed = false)
        reversed = !reversed
    }

    /** Switches the direction and carries the document over. [latest] is converted again when the input has changed since. */
    fun select(reversed: Boolean, latest: Conversion, convert: (input: String, reversed: Boolean) -> Converted) {
        switching?.cancel()
        if (reversed == this.reversed) return
        switching = scope.launch {
            var done = latest
            while (done.input != current || done.reversed == reversed) {
                val input = current
                done = Conversion(input, !reversed, withContext(Dispatchers.Default) { convert(input, !reversed) })
            }
            val sourceTyped = if (reversed) forwardTyped else backwardTyped
            val target = if (reversed) backward else forward
            val targetTyped = if (reversed) backwardTyped else forwardTyped
            carriedInput(current, sourceTyped, done.result, target, targetTyped)?.let { set(reversed, it, typed = false) }
            this@TwoWayInput.reversed = reversed
        }
    }
}

@Composable
internal fun rememberTwoWayInput(sample: String): TwoWayInput {
    val forward = rememberText(sample)
    val backward = rememberText()
    val forwardTyped = rememberSaveable { mutableStateOf(false) }
    val backwardTyped = rememberSaveable { mutableStateOf(false) }
    val reversed = rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    return remember { TwoWayInput(forward, backward, forwardTyped, backwardTyped, reversed, scope) }
}
