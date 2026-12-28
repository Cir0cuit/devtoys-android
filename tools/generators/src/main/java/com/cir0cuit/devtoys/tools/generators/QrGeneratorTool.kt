package com.cir0cuit.devtoys.tools.generators

import com.cir0cuit.devtoys.tools.base.OnSharedImage
import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberSecret
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import com.google.zxing.common.BitMatrix
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color as ComposeColor

/** Longest text the generator keeps. Above what any format holds (7089 digits in a QR code), so excess text gives an error and is not cut silently. */
private const val MAX_INPUT = 7100
private const val PREVIEW_PX = 720
private val EXPORT_SIZES = listOf(512, 1024, 2048)
private val BARCODE_COLORS = listOf("Black" to 0xFF000000.toInt(), "Navy" to 0xFF1A237E.toInt(), "Green" to 0xFF1B5E20.toInt(), "Maroon" to 0xFF7F1D1D.toInt())

private class Generated(val matrix: BitMatrix, val layout: BarcodeLayout, val text: String?, val preview: ImageBitmap)

class QrGeneratorTool : Tool {
    override val descriptor = ToolDescriptor(
        "qr-gen", "QR & Barcode Generator", "Make and scan QR codes and barcodes", Icons.Default.QrCode, ToolCategory.GENERATORS,
        listOf("qr", "barcode", "generator", "scanner", "scan", "ean", "upc", "datamatrix", "aztec", "pdf417", "code128", "wifi", "vcard"),
        accepts = setOf(ShareKind.TEXT, ShareKind.IMAGE)
    )

    @Composable override fun Content(modifier: Modifier) {
        var mode by rememberSaveable { mutableIntStateOf(0) }
        val wifiPassword = rememberSecret()
        // Scanned Wi-Fi codes contain a password, so they stay in memory.
        var savedHits by rememberText()
        var secretHits by rememberSecret()
        val hits = remember(savedHits, secretHits) { unpackHits(secretHits) + unpackHits(savedHits) }
        fun showHits(found: List<ScanHit>) {
            val (secret, plain) = found.partition { it.isSecret }
            secretHits = packHits(secret)
            savedHits = packHits(plain)
        }

        // The scan runs here and not in its pane, so it finishes while the other pane is shown.
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var message by rememberSaveable { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val job = remember { arrayOfNulls<Job>(1) }
        // Saved, so a rotation while a scan runs starts it again instead of dropping it.
        var scanning by rememberSaveable { mutableStateOf<Uri?>(null) }

        val scan: (Uri) -> Unit = { uri ->
            job[0]?.cancel()
            busy = true
            scanning = uri
            message = null
            showHits(emptyList())
            job[0] = scope.launch {
                try {
                    var found = emptyList<ScanHit>()
                    for (edge in SCAN_EDGES) {
                        val image = withContext(Dispatchers.IO) { loadScanPixels(context, uri, edge) }
                        found = withContext(Dispatchers.Default) { decodeBarcodes(image.pixels, image.width, image.height) { ensureActive() } }
                        if (found.isNotEmpty() || !image.reduced) break
                    }
                    showHits(found)
                    if (found.isEmpty()) message = "No code found. Use a sharp, well-lit photo where the code fills more of the frame, or crop the image to the code."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "Could not read the image (${e.message ?: e.javaClass.simpleName}). Try another image."
                } catch (e: OutOfMemoryError) {
                    message = "The image is too large to scan. Crop it to the code."
                } finally {
                    // A cancelled scan ends after the next one has started.
                    if (job[0] === coroutineContext[Job]) busy = false
                    if (isActive) scanning = null
                }
            }
        }
        LaunchedEffect(Unit) { scanning?.let(scan) }
        OnSharedText { mode = 0 }
        OnSharedImage {
            mode = 1
            scan(it)
        }

        // Keeps each pane's saved input while the other one is shown.
        val panes = rememberSaveableStateHolder()
        ToolScaffold(descriptor.title, modifier = modifier) {
            SegmentedRow(listOf(0, 1), mode, { mode = it }) { if (it == 0) "Generate" else "Scan" }
            Spacer(Modifier.height(16.dp))
            panes.SaveableStateProvider(mode) {
                if (mode == 0) GeneratePane(wifiPassword)
                else ScanPane(hits, busy, message, scan)
            }
        }
    }
}

@Composable
private fun OptionLabel(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text, style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(4.dp))
}

private fun fileStem(kind: BarcodeKind) = "barcode-" + kind.label.lowercase().replace(Regex("[^a-z0-9]+"), "-")

private fun keyboardFor(kind: FieldKind) = when (kind) {
    FieldKind.URL -> KeyboardType.Uri
    FieldKind.EMAIL -> KeyboardType.Email
    FieldKind.PHONE -> KeyboardType.Phone
    // Number pads of some keyboards have no minus key.
    FieldKind.DECIMAL -> KeyboardType.Ascii
    FieldKind.PASSWORD -> KeyboardType.Password
    else -> KeyboardType.Text
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.GeneratePane(wifiPasswordState: MutableState<String>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(BarcodeKind.QR) }
    var type by rememberSaveable { mutableStateOf(PayloadType.TEXT) }
    var text by rememberText()
    OnSharedText {
        text = it.take(MAX_INPUT)
        type = PayloadType.TEXT
    }
    var savedFields by rememberSaveable { mutableStateOf<Map<String, String>>(emptyMap()) }
    var wifiPassword by wifiPasswordState
    var showPassword by remember { mutableStateOf(false) }
    val fields = if (wifiPassword.isEmpty()) savedFields else savedFields + ("password" to wifiPassword)
    var ec by rememberSaveable { mutableStateOf(EcLevel.M) }
    var dmShape by rememberSaveable { mutableStateOf(DmShape.AUTO) }
    var pdfCompact by rememberSaveable { mutableStateOf(false) }
    var gs1 by rememberSaveable { mutableStateOf(false) }
    var showText by rememberSaveable { mutableStateOf(true) }
    var transparent by rememberSaveable { mutableStateOf(false) }
    var inverted by rememberSaveable { mutableStateOf(false) }
    var quiet by rememberSaveable { mutableIntStateOf(BarcodeKind.QR.quiet) }
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var sizeIndex by rememberSaveable { mutableIntStateOf(1) }

    val usesTemplate = kind.is2D && type != PayloadType.TEXT
    val isWifi = usesTemplate && type == PayloadType.WIFI
    val payload = remember(usesTemplate, type, text, fields) {
        if (usesTemplate) runCatching { buildPayload(type, fields) } else Result.success(text)
    }
    val content = payload.getOrNull()
    val opts = BarcodeOptions(ec, dmShape, pdfCompact, gs1 && kind.supportsGs1)
    val ink = BARCODE_COLORS[colorIndex].second
    val fg = if (inverted) Color.WHITE else ink
    val bg = when {
        transparent -> Color.TRANSPARENT
        inverted -> ink
        else -> Color.WHITE
    }
    val withText = showText && !kind.is2D

    var generated by remember { mutableStateOf<Generated?>(null) }
    var encodeError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(content, kind, opts, quiet, fg, bg, withText) {
        if (content.isNullOrEmpty()) {
            generated = null
            encodeError = null
            return@LaunchedEffect
        }
        delay(150)
        val result = withContext(Dispatchers.Default) {
            runCatching {
                val m = encodeBarcode(content, kind, opts)
                val l = barcodeLayout(m, quiet, withText)
                val human = if (withText) withCheckDigit(content, kind) else null
                val s = maxOf(1, PREVIEW_PX / l.cols)
                Generated(m, l, human, renderBarcode(m, l, ExportSize(s, 0, 0, l.cols * s, l.rows * s), fg, bg, human).asImageBitmap())
            }
        }
        generated = result.getOrNull()
        encodeError = result.exceptionOrNull()?.let { it.message ?: "Could not create the code." }
    }

    val savePng = rememberFileSaver("image/png", secret = isWifi)
    val saveSvg = rememberFileSaver("image/svg+xml", secret = isWifi)
    val export = generated?.let { exportSize(it.layout, EXPORT_SIZES[sizeIndex]) }
    fun exportPng(then: suspend (ByteArray) -> Unit) {
        val g = generated ?: return
        val size = export ?: return
        scope.launch {
            val bytes = withContext(Dispatchers.Default) {
                val bmp = renderBarcode(g.matrix, g.layout, size, fg, bg, g.text)
                ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it); bmp.recycle() }.toByteArray()
            }
            then(bytes)
        }
    }

    // Input
    val formatField: @Composable (Modifier) -> Unit = { m ->
        SelectField("Format", kind, BarcodeKind.entries, { kind = it; quiet = it.quiet }, m) { it.label }
    }
    if (kind.is2D) FieldPair(formatField, { m -> SelectField("Content", type, PayloadType.entries, { type = it }, m) { it.label } })
    else formatField(Modifier)
    Spacer(Modifier.height(12.dp))
    val security = fields["security"].takeUnless { it.isNullOrEmpty() } ?: "WPA"
    if (usesTemplate) {
        if (isWifi) {
            SegmentedRow(WIFI_SECURITY.map { it.first }, security, { savedFields = savedFields + ("security" to it) }) { key ->
                WIFI_SECURITY.first { it.first == key }.second
            }
            FilterChip(selected = fields["hidden"] == "true", onClick = { savedFields = savedFields + ("hidden" to (fields["hidden"] != "true").toString()) }, label = { Text("Hidden network") })
        }
        type.fields.forEach { f ->
            if (isWifi && f.key == "password" && fields["security"] == "nopass") return@forEach
            val multiline = f.kind == FieldKind.MULTILINE
            val secret = f.kind == FieldKind.PASSWORD
            OutlinedTextField(
                value = fields[f.key].orEmpty(),
                onValueChange = {
                    if (secret) { wifiPassword = it.take(MAX_INPUT) } else { savedFields = savedFields + (f.key to it.take(MAX_INPUT)) }
                },
                label = { Text(f.label) },
                placeholder = if (f.placeholder != null) { { Text(f.placeholder) } } else null,
                singleLine = !multiline,
                minLines = if (multiline) 2 else 1,
                maxLines = if (multiline) 5 else 1,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardFor(f.kind),
                    // Correction helps in messages and titles, but changes a network name, link or address.
                    autoCorrect = f.kind == FieldKind.MULTILINE || f.kind == FieldKind.TEXT && f.key != "ssid"
                ),
                visualTransformation = if (secret && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = if (secret) {
                    {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    }
                } else null,
                isError = secret && wifiPassword.isNotEmpty() && wifiPasswordError(security, wifiPassword) != null,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
        }
    } else {
        if (kind.is2D) {
            MonoTextField(text, { text = it.take(MAX_INPUT) }, "Text or link", minLines = 2, maxLines = 6)
        } else {
            SingleLineField(text, { text = it.take(MAX_INPUT) }, "Content", isError = validateBarcodeInput(text, kind) != null, keyboardType = if (kind.digitsOnly) KeyboardType.Number else KeyboardType.Text)
        }
        val full = withCheckDigit(text, kind)
        if (full != text && validateBarcodeInput(text, kind) == null) {
            Text("Check digit ${full.last()} is added: $full", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }

    // Result
    Spacer(Modifier.height(16.dp))
    val g = generated
    val error = payload.exceptionOrNull()?.message ?: encodeError
    val untouched = usesTemplate && type.fields.all { fields[it.key].isNullOrBlank() }
    // A Wi-Fi password not typed yet is a prompt, not an error.
    val passwordPending = isWifi && wifiPassword.isEmpty() && error == wifiPasswordError(security, "")
    when {
        error != null && untouched -> Text("Fill in the fields above to create the code.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        error != null && passwordPending -> Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant)
        error != null -> Text(error, color = MaterialTheme.colorScheme.error)
        content.isNullOrEmpty() -> Text("Enter the content to encode" + (if (kind.example.isEmpty()) "." else ", for example ${kind.example}."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        g == null -> Unit
        else -> {
            val l = g.layout
            val wide = !kind.is2D || kind == BarcodeKind.PDF_417
            Image(
                bitmap = g.preview,
                contentDescription = "${kind.label} preview",
                filterQuality = FilterQuality.None,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .then(if (wide) Modifier else Modifier.widthIn(max = 280.dp))
                    .fillMaxWidth()
                    .aspectRatio(l.cols.toFloat() / l.rows)
                    .clip(MaterialTheme.shapes.medium)
                    .background(if (inverted) ComposeColor.Black else ComposeColor.White)
            )
            val m = g.matrix
            val modules = if (m.height == 1) "${m.width} modules wide" else "${m.width} × ${m.height} modules"
            val version = if (kind == BarcodeKind.QR) " · version ${(m.width - 17) / 4}" else ""
            Text(
                "$modules$version · PNG ${export?.width} × ${export?.height} px",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
            )
            Spacer(Modifier.height(12.dp))
            val padding = PaddingValues(horizontal = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { exportPng { savePng("${fileStem(kind)}.png", it) } }, Modifier.weight(1f), contentPadding = padding) { FitText("Save PNG") }
                FilledTonalButton(onClick = {
                    val hex = { c: Int -> "#" + (c and 0xFFFFFF).toString(16).padStart(6, '0').uppercase() }
                    val svg = barcodeSvg(m, l, hex(fg), if (transparent) null else hex(bg), g.text)
                    saveSvg("${fileStem(kind)}.svg", svg.toByteArray())
                }, Modifier.weight(1f), contentPadding = padding) { FitText("Save SVG") }
                OutlinedButton(onClick = { exportPng { shareFile(context, "${fileStem(kind)}.png", "image/png", it) } }, Modifier.weight(1f), contentPadding = padding) {
                    FitText("Share")
                }
            }
        }
    }
    if (usesTemplate && content != null) {
        Spacer(Modifier.height(16.dp))
        OutputPanel(content, label = "Encoded text", sensitive = isWifi)
    }
    // Options
    Spacer(Modifier.height(16.dp))
    Text("Options", style = MaterialTheme.typography.titleSmall)
    if (kind.hasErrorCorrection) {
        OptionLabel("Error correction")
        SegmentedRow(EcLevel.entries, ec, { ec = it }) { it.name }
        Text(ec.describe(kind), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
    if (kind == BarcodeKind.DATA_MATRIX) {
        OptionLabel("Shape")
        SegmentedRow(DmShape.entries, dmShape, { dmShape = it }) { it.label }
    }
    OptionLabel("Color")
    SegmentedRow(BARCODE_COLORS.indices.toList(), colorIndex, { colorIndex = it }) { BARCODE_COLORS[it].first }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        FilterChip(selected = inverted, onClick = { inverted = !inverted }, label = { Text("Inverted") })
        FilterChip(selected = transparent, onClick = { transparent = !transparent }, label = { Text("Transparent background") })
        if (!kind.is2D) FilterChip(selected = showText, onClick = { showText = !showText }, label = { Text("Show text") })
        if (kind.supportsGs1) FilterChip(selected = gs1, onClick = { gs1 = !gs1 }, label = { Text("GS1") })
        if (kind == BarcodeKind.PDF_417) FilterChip(selected = pdfCompact, onClick = { pdfCompact = !pdfCompact }, label = { Text("Compact") })
    }
    if (inverted) {
        Text("Light code on a dark background. Some older scanners can't read inverted codes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (gs1 && kind.supportsGs1) {
        Text("Starts the code with FNC1. Enter element strings without parentheses, for example 0109501101530003.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(4.dp))
    SliderSetting("Quiet zone (modules)", quiet, 0..12) { quiet = it }
    OptionLabel("PNG size")
    SegmentedRow(EXPORT_SIZES.indices.toList(), sizeIndex, { sizeIndex = it }) { "${EXPORT_SIZES[it]} px" }

}

@Composable
private fun ScanPane(hits: List<ScanHit>, busy: Boolean, message: String?, scan: (Uri) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(scan) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) scan(scanPhotoUri(context)) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            Modifier.weight(1f), contentPadding = ButtonDefaults.ButtonWithIconContentPadding
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            FitText("Pick image")
        }
        OutlinedButton(
            onClick = {
                try {
                    camera.launch(scanPhotoUri(context))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, "No camera app found. Pick an image instead.", Toast.LENGTH_LONG).show()
                }
            },
            Modifier.weight(1f), contentPadding = ButtonDefaults.ButtonWithIconContentPadding
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            FitText("Take photo")
        }
    }
    Text(
        "Reads QR, Data Matrix, Aztec, PDF417 and 1D barcodes. Images are decoded on this device.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
    Spacer(Modifier.height(16.dp))
    if (busy) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text("Looking for codes…")
        }
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (hits.size > 1) {
        Text("${hits.size} codes found", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp))
    }
    hits.forEach { hit ->
        ScanResultCard(hit)
        Spacer(Modifier.height(12.dp))
    }
}
