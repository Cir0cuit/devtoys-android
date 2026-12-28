package com.cir0cuit.devtoys.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.designsystem.PlexMono

/**
 * Line-numbered mono editor. [label] names the field for screen readers. Text over [MAX_EDITABLE_CHARS] is
 * shown as a summary with a clear button, or cut to its beginning when [readOnly].
 */
@Composable
fun NumberedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    label: String = ""
) {
    if (!rememberEditable(value) && !readOnly) {
        Box(modifier) { LongTextSummary(value, label, onClear = { onValueChange("") }) }
        return
    }
    val shown = remember(value, readOnly) { if (readOnly) previewOf(value) else value }
    val lineNumbers = remember(shown) { (1..shown.count { it == '\n' } + 1).joinToString("\n") }
    val focusRequester = remember { FocusRequester() }
    val divider = MaterialTheme.colorScheme.outlineVariant
    var gutterWidth by remember { mutableIntStateOf(0) }

    Box(modifier = modifier
        .background(LocalSlabColor.current, MaterialTheme.shapes.medium)
        // Not clickable(): that would announce an unnamed button around the field.
        .pointerInput(Unit) { detectTapGestures { focusRequester.requestFocus() } }
        .verticalScroll(rememberScrollState())
    ) {
        val sharedTextStyle = TextStyle(
            fontFamily = PlexMono,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None),
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
        Column {
            // The divider is drawn, not laid out: a fixed height of a few thousand lines exceeds what layout can measure.
            Row(Modifier.padding(8.dp).fillMaxWidth().defaultMinSize(minHeight = 100.dp).drawBehind {
                drawLine(divider, Offset(gutterWidth.toFloat(), 0f), Offset(gutterWidth.toFloat(), size.height), 1.dp.toPx())
            }) {
                Text(
                    text = lineNumbers,
                    style = sharedTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .onSizeChanged { gutterWidth = it.width }
                        .padding(end = 8.dp)
                        .padding(vertical = 4.dp)
                        .clearAndSetSemantics {}
                )
                BasicTextField(
                    value = shown,
                    onValueChange = onValueChange,
                    readOnly = readOnly,
                    textStyle = sharedTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(autoCorrect = false),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                        .padding(vertical = 4.dp)
                        .horizontalScroll(rememberScrollState())
                        .focusRequester(focusRequester)
                        .semantics { if (label.isNotEmpty()) contentDescription = label },
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                )
            }
            if (shown.length < value.length) LongTextNote(shown.length, value.length)
        }
    }
}
