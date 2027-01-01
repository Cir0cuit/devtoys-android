package com.cir0cuit.devtoys.tools.developer

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.*

class ContrastCheckerTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "contrast-checker",
        title = R.string.contrast_title,
        description = R.string.contrast_description,
        icon = Icons.Default.Contrast,
        category = ToolCategory.GRAPHICS,
        keywords = R.string.contrast_keywords
    )

    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class) // FlowRow
    @Composable override fun Content(modifier: Modifier) {
        var fg by rememberSaveable { mutableStateOf(0xFF6B7280.toInt()) }
        var bg by rememberSaveable { mutableStateOf(0xFFFFFFFF.toInt()) }
        var fgText by rememberText("#6B7280")
        var bgText by rememberText("#FFFFFF")
        val context = LocalContext.current

        val ratio = contrastRatio(fg, bg)
        val opaqueBg = compositeOver(bg, 0xFFFFFFFF.toInt()) // a translucent background sits on white
        fun suggest(target: Double, name: String) {
            val fixed = suggestReadable(fg, bg, target)
            if (fixed == null) {
                Toast.makeText(context, context.getString(R.string.contrast_fix_impossible, name), Toast.LENGTH_LONG).show()
            } else {
                fg = fixed; fgText = formatHex(fixed)
            }
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            ColorHeader(Color(fg), fgText, { fgText = it }, { fg = it }, label = stringResource(R.string.contrast_text_color))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                IconButton(onClick = { fg = bg.also { bg = fg }; fgText = bgText.also { bgText = fgText } }) {
                    Icon(Icons.Default.SwapVert, contentDescription = stringResource(R.string.contrast_swap))
                }
            }
            ColorHeader(Color(bg), bgText, { bgText = it }, { bg = it }, label = stringResource(R.string.contrast_background))
            Spacer(Modifier.height(12.dp))
            // Side by side, large fonts would cut off the AA or AAA at the end of a label.
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.3f) 1 else 3
            ) {
                OutlinedButton(onClick = { suggest(4.5, "4.5:1") }, enabled = ratio < 4.5, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    FitText(stringResource(R.string.contrast_fix_aa))
                }
                OutlinedButton(onClick = { suggest(7.0, "7:1") }, enabled = ratio < 7.0, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    FitText(stringResource(R.string.contrast_fix_aaa))
                }
                OutlinedButton(
                    onClick = { softenForeground(fg, bg, COMFORT_MAX_CONTRAST).let { fg = it; fgText = formatHex(it) } },
                    enabled = ratio > COMFORT_MAX_CONTRAST,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    FitText(stringResource(R.string.contrast_soften))
                }
            }
            Spacer(Modifier.height(16.dp))

            // Live sample
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(opaqueBg), MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .padding(16.dp)
            ) {
                Text(ratioText(ratio), color = Color(fg), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.contrast_sample_large), color = Color(fg), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.contrast_sample_normal), color = Color(fg), fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))

            val checks = listOf(
                R.string.contrast_check_aa_normal to 4.5, R.string.contrast_check_aa_large to 3.0, R.string.contrast_check_aaa_normal to 7.0,
                R.string.contrast_check_aaa_large to 4.5, R.string.contrast_check_ui to 3.0
            )
            Surface(color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    checks.forEach { (label, need) ->
                        val pass = ratio >= need
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.contrast_needs, "${num(need, 1)}:1"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                stringResource(if (pass) R.string.contrast_pass else R.string.contrast_fail),
                                style = CodeTextStyle,
                                fontWeight = FontWeight.Bold,
                                color = if (pass) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    val comfortable = ratio <= COMFORT_MAX_CONTRAST
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.contrast_check_comfort), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (comfortable) stringResource(R.string.contrast_comfort_limit, "${num(COMFORT_MAX_CONTRAST, 0)}:1")
                                else stringResource(R.string.contrast_comfort_glare),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            stringResource(if (comfortable) R.string.contrast_pass else R.string.contrast_too_high),
                            style = CodeTextStyle,
                            fontWeight = FontWeight.Bold,
                            color = if (comfortable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            Text(stringResource(R.string.contrast_vision_simulation), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorVision.entries.forEach { vision ->
                    val simBg = vision.simulate(opaqueBg)
                    val simFg = vision.simulate(compositeOver(fg, opaqueBg))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .background(Color(simBg), MaterialTheme.shapes.small)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Aa", color = Color(simFg), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                        FitText(stringResource(vision.label), style = MaterialTheme.typography.labelSmall)
                        FitText(ratioText(contrastRatio(simFg, simBg)), style = CodeTextStyle.copy(fontSize = 12.sp))
                    }
                }
            }
        }
    }
}
