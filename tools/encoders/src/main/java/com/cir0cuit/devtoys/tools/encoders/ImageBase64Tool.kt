package com.cir0cuit.devtoys.tools.encoders

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.findActivity
import com.cir0cuit.devtoys.core.ui.readTextFile
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.OnSharedImage
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ImageBase64ViewModel : ViewModel() {
    var encodeBytes by mutableStateOf<ByteArray?>(null)
    var encodeMime by mutableStateOf("image/png")
    var encodeBitmap by mutableStateOf<Bitmap?>(null)
    var encodeOutputBase64 by mutableStateOf("")
    var encodeErrorMessage by mutableStateOf("")
    var isLoading by mutableStateOf(false)
        private set
    private var loading: Job? = null

    var decodedBase64String: String? = null
    var decodeBitmap by mutableStateOf<Bitmap?>(null)
    var decodePreview by mutableStateOf<Bitmap?>(null)
    var decodeErrorMessage by mutableStateOf("")

    fun clear() {
        viewModelScope.coroutineContext.cancelChildren()
        encodeBytes = null
        encodeMime = "image/png"
        encodeBitmap = null
        encodeOutputBase64 = ""
        encodeErrorMessage = ""
        isLoading = false
        decodedBase64String = null
        decodeBitmap = null
        decodePreview = null
        decodeErrorMessage = ""
    }

    /** Loads [uri] in place of the current image; a load that is still running is dropped, so it cannot replace a newer one. */
    fun loadImage(context: Context, uri: Uri, addPrefix: Boolean) {
        val resolver = context.applicationContext.contentResolver
        loading?.cancel()
        isLoading = true
        loading = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = resolver.openInputStream(uri)?.use { s -> s.readBytes() } ?: error("the file could not be opened")
                    val bounds = decodeBounds(bytes)
                    val mime = resolver.getType(uri)?.takeIf { t -> t.startsWith("image/") } ?: bounds.outMimeType ?: "image/png"
                    LoadedImage(bytes, mime, decodePreviewBitmap(bytes, bounds), encodeBase64(bytes, mime, addPrefix))
                }
            }
            isLoading = false
            result.onSuccess {
                encodeBytes = it.bytes
                encodeMime = it.mime
                encodeBitmap = it.preview
                encodeOutputBase64 = it.base64
                encodeErrorMessage = if (it.preview == null) "This file could not be read as an image, so the output encodes its raw bytes." else ""
            }.onFailure {
                encodeErrorMessage = if (it is OutOfMemoryError) "This image is too large to load. Try a smaller one."
                else "Could not load the image: ${it.message}. Try another file."
            }
        }
    }
}

private class LoadedImage(val bytes: ByteArray, val mime: String, val preview: Bitmap?, val base64: String)

private const val PREVIEW_MAX_SIDE = 2048
private const val PREVIEW_MAX_CHARS = 500

/** Android passes the clipboard between apps in one transaction of at most 1 MB, with up to 2 bytes per character. */
private const val MAX_CLIPBOARD_CHARS = 400_000
private const val MAX_BASE64_FILE_BYTES = 32 * 1024 * 1024

private fun encodeBase64(bytes: ByteArray, mime: String, addPrefix: Boolean): String =
    (if (addPrefix) "data:$mime;base64," else "") + Base64.encodeToString(bytes, Base64.NO_WRAP)

private fun decodeBounds(bytes: ByteArray): BitmapFactory.Options =
    BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }

private fun decodePreviewBitmap(bytes: ByteArray, bounds: BitmapFactory.Options): Bitmap? {
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PREVIEW_MAX_SIDE) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?.let { upright(it, bytes, bounds.outMimeType) }
}

/** Clockwise rotation in degrees, then a left-right mirror, that turn an image with this EXIF orientation (1-8) upright. */
internal fun exifTransform(orientation: Int): Pair<Int, Boolean> = when (orientation) {
    2 -> 0 to true
    3 -> 180 to false
    4 -> 180 to true
    5 -> 90 to true
    6 -> 90 to false
    7 -> 270 to true
    8 -> 270 to false
    else -> 0 to false
}

/** Applies the EXIF orientation, which BitmapFactory ignores. Only for JPEG: other decoders may have rotated the image already. */
private fun upright(bitmap: Bitmap, bytes: ByteArray, mime: String?): Bitmap {
    if (mime != "image/jpeg") return bitmap
    val orientation = try {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (e: IOException) {
        return bitmap
    }
    val (degrees, mirror) = exifTransform(orientation)
    if (degrees == 0 && !mirror) return bitmap
    val matrix = Matrix().apply {
        setRotate(degrees.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/** The Base64 after an optional data URI prefix, in the standard alphabet. The Android decoder skips anything else without an error. */
internal fun imageBase64Body(text: String): String = text.substringAfter(",").replace('-', '+').replace('_', '/')

/** Writes the bitmap to [file] as a PNG. It is never held in memory, because a large photo can exceed the heap. Call off the main thread. */
private fun writePng(bitmap: Bitmap, file: File) {
    if (!file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }) {
        file.delete()
        throw IOException("The PNG could not be written")
    }
}

/** Copies [file] to a document the user picked. Call off the main thread. */
private fun copyToUri(context: Context, file: File, uri: Uri) {
    val resolver = context.contentResolver
    // Plain "w" does not cut off the rest of a longer existing file since Android 10; some providers reject "wt".
    val out = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull() ?: resolver.openOutputStream(uri) ?: throw IOException()
    out.use { target -> file.inputStream().use { it.copyTo(target) } }
}

private fun scaledPreview(src: Bitmap): Bitmap {
    val longest = maxOf(src.width, src.height)
    if (longest <= PREVIEW_MAX_SIDE) return src
    val scale = PREVIEW_MAX_SIDE.toFloat() / longest
    return Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true)
}

@Composable
private fun IconTextButton(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        FitText(text)
    }
}

/** Recessed slab showing at most [PREVIEW_MAX_CHARS] of a Base64 string, with icon actions in its header. */
@Composable
private fun Base64Preview(label: String, base64: String, actions: @Composable () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                actions()
            }
            val isShortened = base64.length > PREVIEW_MAX_CHARS
            Text(
                if (isShortened) base64.take(PREVIEW_MAX_CHARS) + "…" else base64,
                style = CodeTextStyle,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = if (isShortened) 4.dp else 16.dp)
            )
            if (isShortened) {
                Text(
                    "Showing the first $PREVIEW_MAX_CHARS of ${"%,d".format(base64.length)} characters.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                )
            }
        }
    }
}

class ImageBase64Tool : Tool {
    override val descriptor = ToolDescriptor(
        id = "image-base64",
        title = "Image ↔ Base64",
        description = "Turn images into Base64 and back",
        icon = Icons.Default.Image,
        category = ToolCategory.GRAPHICS,
        keywords = listOf("image", "base64", "encode", "decode", "picture"),
        accepts = setOf(ShareKind.IMAGE)
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var isEncodeMode by rememberSaveable { mutableStateOf(true) }
        val vm: ImageBase64ViewModel = viewModel()
        var decodeInput by rememberText()

        var addPrefix by rememberSaveable { mutableStateOf(true) }
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current

        DisposableEffect(vm) {
            onDispose {
                if (context.findActivity()?.isChangingConfigurations != true) vm.clear()
            }
        }

        val scope = rememberCoroutineScope()
        val loadImage: (Uri) -> Unit = { vm.loadImage(context, it, addPrefix) }
        OnSharedImage { isEncodeMode = true; loadImage(it) }
        // System photo picker; falls back to the document picker where it is unavailable.
        val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> uri?.let(loadImage) }
        // The camera app writes into our FileProvider cache path, so no CAMERA permission is needed.
        val cameraUri = remember(context) {
            val file = File(File(context.cacheDir, "images").apply { mkdirs() }, "camera_photo.jpg")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved -> if (saved) loadImage(cameraUri) }

        // Re-encode when the prefix setting no longer matches the output, also after it changed during a load.
        LaunchedEffect(addPrefix, vm.encodeBytes) {
            val bytes = vm.encodeBytes ?: return@LaunchedEffect
            if (vm.encodeOutputBase64.startsWith("data:") == addPrefix) return@LaunchedEffect
            val mime = vm.encodeMime
            vm.encodeOutputBase64 = withContext(Dispatchers.Default) { encodeBase64(bytes, mime, addPrefix) }
        }

        val saveText = rememberFileSaver("text/plain")

        val loadTextLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {
                scope.launch {
                    withContext(Dispatchers.IO) { readTextFile(context, it, MAX_BASE64_FILE_BYTES) }
                        .onSuccess { text -> decodeInput = text }
                        .onFailure { e -> vm.decodeErrorMessage = "Could not read the text file: ${e.message}" }
                }
            }
        }

        // Writing a large PNG takes seconds, so the buttons show that it is under way.
        var isExporting by remember { mutableStateOf(false) }
        fun export(failure: String, action: suspend () -> Unit) {
            isExporting = true
            scope.launch {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, failure, Toast.LENGTH_LONG).show()
                } finally {
                    isExporting = false
                }
            }
        }
        // The PNG waits in the folder of rememberFileSaver, which is emptied when the app starts afresh.
        var pendingPng by rememberSaveable { mutableStateOf<String?>(null) }
        val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri: Uri? ->
            val file = pendingPng?.let(::File)
            pendingPng = null
            if (uri == null) file?.delete()
            else export("Could not save the file") {
                withContext(Dispatchers.IO) {
                    try {
                        copyToUri(context, file ?: throw IOException(), uri)
                    } finally {
                        file?.delete()
                    }
                }
                Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
            }
        }
        fun saveBitmap(bitmap: Bitmap) = export("Could not save the file") {
            pendingPng = withContext(Dispatchers.IO) {
                File.createTempFile("save", null, File(context.cacheDir, "saves").apply { mkdirs() }).also { writePng(bitmap, it) }.path
            }
            launchPicker(context) { pngLauncher.launch("decoded_image.png") }
        }
        fun shareBitmap(bitmap: Bitmap) = export("Could not share the image") {
            val contentUri = withContext(Dispatchers.IO) {
                val file = File(File(context.cacheDir, "images").apply { mkdirs() }, "shared_image.png")
                writePng(bitmap, file)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share image"))
        }

        LaunchedEffect(decodeInput) {
            if (vm.decodedBase64String == decodeInput) return@LaunchedEffect
            val result: Triple<Bitmap?, Bitmap?, String> = if (decodeInput.isEmpty()) {
                Triple(null, null, "")
            } else {
                // Debounce typing, but not the first decode after opening; the next keystroke restarts this effect.
                if (vm.decodedBase64String != null) delay(250)
                withContext(Dispatchers.Default) {
                    try {
                        val decodedBytes = Base64.decode(imageBase64Body(decodeInput), Base64.DEFAULT)
                        val options = BitmapFactory.Options()
                        val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, options)?.let { upright(it, decodedBytes, options.outMimeType) }
                        if (bitmap != null) Triple(bitmap, scaledPreview(bitmap), "")
                        else Triple(null, null, "This Base64 is not an image this device can read. Check that it is complete.")
                    } catch (e: Exception) {
                        Triple(null, null, "Could not decode this Base64. Check that it is complete.")
                    } catch (e: OutOfMemoryError) {
                        Triple(null, null, "This image is too large for this device. Try a smaller one.")
                    }
                }
            }
            vm.decodeBitmap = result.first
            vm.decodePreview = result.second
            vm.decodeErrorMessage = result.third
            vm.decodedBase64String = decodeInput
        }

        ToolScaffold(descriptor.title, modifier = modifier) {
            SegmentedRow(listOf(true, false), isEncodeMode, { isEncodeMode = it }) { if (it) "To Base64" else "To image" }
            Spacer(Modifier.height(16.dp))

            if (isEncodeMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    IconTextButton(Icons.Default.Upload, "Pick image", {
                        launchPicker(context) { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    }, Modifier.weight(1f))
                    IconTextButton(Icons.Default.PhotoCamera, "Take photo", {
                        try {
                            takePicture.launch(cameraUri)
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, "No camera app is available", Toast.LENGTH_SHORT).show()
                        }
                    }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Add data URI prefix", style = MaterialTheme.typography.bodyLarge)
                        Text("data:image/…;base64,", style = CodeTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = addPrefix, onCheckedChange = { addPrefix = it })
                }
                Spacer(Modifier.height(16.dp))
                if (vm.isLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                }
                if (vm.encodeErrorMessage.isNotEmpty()) {
                    ErrorText(vm.encodeErrorMessage)
                    Spacer(Modifier.height(16.dp))
                }
                val encodeBytes = vm.encodeBytes
                if (encodeBytes != null) {
                    vm.encodeBitmap?.let {
                        Image(bitmap = it.asImageBitmap(), contentDescription = "Selected image", modifier = Modifier.fillMaxWidth().height(200.dp))
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        "${vm.encodeMime} · ${formatSize(encodeBytes.size)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    val encodeOutputBase64 = vm.encodeOutputBase64
                    Base64Preview("Base64", encodeOutputBase64) {
                        IconButton(onClick = { saveText("image_base64.txt", encodeOutputBase64.toByteArray()) }) {
                            Icon(Icons.Default.Save, contentDescription = "Save as .txt", modifier = Modifier.size(20.dp))
                        }
                        // Looks disabled but stays tappable, so it can say why.
                        val tooLong = encodeOutputBase64.length > MAX_CLIPBOARD_CHARS
                        IconButton(onClick = {
                            if (tooLong) Toast.makeText(context, "Too long for Android's clipboard. Save it as a text file.", Toast.LENGTH_LONG).show()
                            else clipboard.setText(AnnotatedString(encodeOutputBase64))
                        }) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = if (tooLong) "Copy all, not available: too long for the clipboard" else "Copy all",
                                tint = LocalContentColor.current.copy(alpha = if (tooLong) 0.38f else 1f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    IconTextButton(Icons.Default.ContentPaste, "Paste", {
                        try {
                            val clipText = clipboard.getText()?.text
                            if (!clipText.isNullOrEmpty()) {
                                decodeInput = clipText
                            } else {
                                vm.decodeErrorMessage = "The clipboard has no text. Copy the Base64 first."
                            }
                        } catch (e: Exception) {
                            vm.decodeErrorMessage = "Could not read the clipboard. Try loading a .txt file instead."
                        }
                    }, Modifier.weight(1f))
                    IconTextButton(Icons.Default.Upload, "Load .txt", { launchPicker(context) { loadTextLauncher.launch("text/plain") } }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))

                MonoTextField(decodeInput, { decodeInput = it }, "Base64 or data URI", minLines = 4, maxLines = 10, pasteButton = false)
                Spacer(Modifier.height(16.dp))

                if (vm.decodeErrorMessage.isNotEmpty()) {
                    ErrorText(vm.decodeErrorMessage)
                    Spacer(Modifier.height(16.dp))
                }
                val decodeBitmap = vm.decodeBitmap
                val decodePreview = vm.decodePreview
                if (decodeBitmap != null && decodePreview != null) {
                    Text("Preview · ${decodeBitmap.width} × ${decodeBitmap.height}", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Image(bitmap = decodePreview.asImageBitmap(), contentDescription = "Decoded image", modifier = Modifier.fillMaxWidth().height(200.dp))
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        IconTextButton(Icons.Default.Save, "Save PNG", { saveBitmap(decodeBitmap) }, Modifier.weight(1f), enabled = !isExporting)
                        IconTextButton(Icons.Default.Share, "Share", { shareBitmap(decodeBitmap) }, Modifier.weight(1f), enabled = !isExporting)
                    }
                    if (isExporting) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
}
