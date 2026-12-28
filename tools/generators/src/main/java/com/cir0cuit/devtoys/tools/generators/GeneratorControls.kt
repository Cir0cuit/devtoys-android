package com.cir0cuit.devtoys.tools.generators

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import kotlin.math.roundToInt

/**
 * The generated secret held in [store] (from `rememberSecret`), or a new one when [inputs] changed since it was made.
 * So a rotation or a tab switch does not replace a password that is already in use somewhere.
 */
internal fun keptSecret(store: MutableState<String>, inputs: List<Any?>, generate: () -> String): String = Snapshot.withoutReadObservation {
    val key = "$inputs\u0000"
    if (!store.value.startsWith(key)) store.value = key + generate()
    store.value.removePrefix(key)
}

/** Header row with the current value at the end, then a slider over [range]. */
@Composable
internal fun SliderSetting(label: String, value: Int, range: IntRange, onValueChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(value.toString(), style = CodeTextStyle)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = value.toString()
        }
    )
}

@Composable
internal fun RegenerateButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text)
    }
}
