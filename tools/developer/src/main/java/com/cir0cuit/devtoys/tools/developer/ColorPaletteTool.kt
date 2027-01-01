package com.cir0cuit.devtoys.tools.developer

import android.graphics.Color
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.PlexMono
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.tools.base.*

class ColorPaletteTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "color-palette",
        title = R.string.color_palette_title,
        description = R.string.color_palette_description,
        icon = Icons.Default.Palette,
        category = ToolCategory.GRAPHICS,
        keywords = R.string.color_palette_keywords
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(modifier: Modifier) {
        var red by rememberSaveable { mutableStateOf(52f) }
        var green by rememberSaveable { mutableStateOf(152f) }
        var blue by rememberSaveable { mutableStateOf(219f) }
        var hexInput by rememberText("#3498DB")
        var exportFormat by rememberSaveable { mutableStateOf(ScaleFormat.CSS) }

        fun syncHex() { hexInput = formatHex(argb(255, red.toInt(), green.toInt(), blue.toInt())) }

        val baseColorInt = Color.rgb(red.toInt(), green.toInt(), blue.toInt())
        val copy = rememberCopy()
        val context = LocalContext.current
        val image = rememberPickedImage()
        val imageSwatches = rememberImageSwatches(image.bitmap)
        val scale = remember(baseColorInt) { tintScale(baseColorInt) }
        val exportText = remember(scale, exportFormat) { exportScale(scale, exportFormat) }
        val useAsBase = { c: Int ->
            red = Color.red(c).toFloat(); green = Color.green(c).toFloat(); blue = Color.blue(c).toFloat(); syncHex()
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            ColorHeader(ComposeColor(baseColorInt), hexInput, { hexInput = it }, onColor = { c ->
                red = redOf(c).toFloat(); green = greenOf(c).toFloat(); blue = blueOf(c).toFloat()
            })
            Spacer(modifier = Modifier.height(8.dp))
            ColorChannelSlider(stringResource(R.string.color_red), red) { red = it; syncHex() }
            ColorChannelSlider(stringResource(R.string.color_green), green) { green = it; syncHex() }
            ColorChannelSlider(stringResource(R.string.color_blue), blue) { blue = it; syncHex() }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = image.pick, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.color_palette_pick_image), maxLines = 1)
                }
                if (image.bitmap != null) {
                    IconButton(onClick = image.clear) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.color_image_remove)) }
                }
            }
            // Right under the button, so the result is in view on short screens too.
            if (imageSwatches.isNotEmpty()) {
                PaletteRow(stringResource(R.string.color_palette_from_image), imageSwatches.map { it.second }, copy, useAsBase)
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.color_palette_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            val hsv = FloatArray(3)
            Color.colorToHSV(baseColorInt, hsv)

            val compHsv = hsv.clone()
            if (hsv[1] == 0f) {
                compHsv[2] = 1f - hsv[2]
            } else {
                compHsv[0] = (hsv[0] + 180f) % 360f
            }

            val ana1Hsv = hsv.clone()
            val ana2Hsv = hsv.clone()
            if (hsv[1] == 0f) {
                ana1Hsv[2] = (if (hsv[2] + 0.15f > 1f) hsv[2] - 0.3f else hsv[2] + 0.15f).coerceIn(0f, 1f)
                ana2Hsv[2] = (if (hsv[2] - 0.15f < 0f) hsv[2] + 0.3f else hsv[2] - 0.15f).coerceIn(0f, 1f)
            } else {
                ana1Hsv[0] = (hsv[0] + 30f) % 360f
                ana2Hsv[0] = (hsv[0] + 330f) % 360f
            }

            val tri1Hsv = hsv.clone()
            val tri2Hsv = hsv.clone()
            if (hsv[1] == 0f) {
                tri1Hsv[2] = (hsv[2] + 0.33f) % 1.0f
                tri2Hsv[2] = (hsv[2] + 0.66f) % 1.0f
            } else {
                tri1Hsv[0] = (hsv[0] + 120f) % 360f
                tri2Hsv[0] = (hsv[0] + 240f) % 360f
            }

            val mono = monochromatic(hsv).map { if (it === hsv) baseColorInt else Color.HSVToColor(it) }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PaletteRow(stringResource(R.string.color_palette_complementary), listOf(baseColorInt, Color.HSVToColor(compHsv)), copy, useAsBase)
                PaletteRow(stringResource(R.string.color_palette_analogous), listOf(Color.HSVToColor(ana2Hsv), baseColorInt, Color.HSVToColor(ana1Hsv)), copy, useAsBase)
                PaletteRow(stringResource(R.string.color_palette_triadic), listOf(baseColorInt, Color.HSVToColor(tri1Hsv), Color.HSVToColor(tri2Hsv)), copy, useAsBase)
                PaletteRow(stringResource(R.string.color_palette_monochromatic), mono, copy, useAsBase)
                PaletteRow(stringResource(R.string.color_palette_tints_and_shades), scale.map { it.second }, copy, useAsBase, captions = scale.map { it.first.toString() })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    SelectField(stringResource(R.string.color_palette_export_as), exportFormat, ScaleFormat.entries, { exportFormat = it }, Modifier.weight(1f)) { stringResource(it.label) }
                    IconButton(onClick = { shareText(context, exportText) }, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.color_palette_share_scale))
                    }
                }
                OutputPanel(exportText, label = stringResource(R.string.color_palette_scale), isCopyable = true)
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun PaletteRow(
        title: String,
        colors: List<Int>,
        onCopy: (String) -> Unit,
        onUseAsBase: (Int) -> Unit,
        captions: List<String>? = null // shown instead of the hex code when swatches are too narrow for it
    ) {
        val haptics = LocalHapticFeedback.current
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Row(modifier = Modifier.fillMaxWidth().height(44.dp).clip(MaterialTheme.shapes.medium)) {
                colors.forEachIndexed { index, colorInt ->
                    val hex = "#%06X".format(0xFFFFFF and colorInt)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(ComposeColor(colorInt))
                            .combinedClickable(
                                onClickLabel = stringResource(UiR.string.common_copy_named, hex),
                                onLongClickLabel = stringResource(R.string.color_palette_use_as_base, hex),
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onUseAsBase(colorInt)
                                },
                                onClick = { onCopy(hex) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // 0.179 is the luminance at which black and white text have the same contrast.
                        val onSwatch = if (Color.luminance(colorInt) > 0.179) ComposeColor.Black else ComposeColor.White
                        FitText(
                            captions?.getOrNull(index) ?: hex,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = PlexMono, color = onSwatch)
                        )
                    }
                }
            }
        }
    }
}
