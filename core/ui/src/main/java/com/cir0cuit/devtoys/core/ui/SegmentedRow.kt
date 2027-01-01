package com.cir0cuit.devtoys.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isSpecified

private const val MIN_SCALE = 0.55f

/** One line of text that shrinks to fit its width, so button labels stay readable at large font sizes. */
@Composable
fun FitText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    var ready by remember(text) { mutableFloatStateOf(0f) }
    Text(
        text,
        modifier = modifier.drawWithContent { if (ready == 1f) drawContent() },
        style = if (style.fontSize.isSpecified) style.copy(fontSize = style.fontSize * scale) else style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow && scale > MIN_SCALE) scale *= 0.92f else ready = 1f }
    )
}

/** Full-width single choice for two to four short options. Labels shrink instead of being cut. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SegmentedRow(options: List<T>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String = { it.toString() }) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {}
            ) { FitText(label(option)) }
        }
    }
}
