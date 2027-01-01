package com.cir0cuit.devtoys.tools.encoders

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.findActivity
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.strings
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.OnSharedFile
import com.cir0cuit.devtoys.tools.base.ShareKind
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Largest input file and largest decompressed output, guarding against decompression bombs. */
internal const val MAX_ZIP_BYTES = 16 * 1024 * 1024

internal enum class ZipFormat(val label: String, val extension: String) {
    GZIP("GZip", "gz"), ZLIB("Zlib", "zz"), DEFLATE("Deflate", "deflate")
}

internal fun compress(data: ByteArray, format: ZipFormat): ByteArray {
    val out = ByteArrayOutputStream()
    when (format) {
        ZipFormat.GZIP -> GZIPOutputStream(out).use { it.write(data) }
        ZipFormat.ZLIB -> DeflaterOutputStream(out, Deflater(Deflater.DEFAULT_COMPRESSION, false)).use { it.write(data) }
        ZipFormat.DEFLATE -> DeflaterOutputStream(out, Deflater(Deflater.DEFAULT_COMPRESSION, true)).use { it.write(data) }
    }
    return out.toByteArray()
}

/** GZip by its 1F 8B magic, zlib by its header checksum, raw deflate otherwise. */
internal fun detectZipFormat(data: ByteArray): ZipFormat {
    if (data.size >= 2) {
        val b0 = data[0].toInt() and 0xFF
        val b1 = data[1].toInt() and 0xFF
        if (b0 == 0x1F && b1 == 0x8B) return ZipFormat.GZIP
        if ((b0 and 0x0F) == 8 && ((b0 shl 8) or b1) % 31 == 0) return ZipFormat.ZLIB
    }
    return ZipFormat.DEFLATE
}

/** Decompresses [data] in its detected format. Throws a UiException. */
internal fun decompress(data: ByteArray, maxBytes: Int = MAX_ZIP_BYTES): Pair<ZipFormat, ByteArray> {
    val format = detectZipFormat(data)
    return try {
        val stream: InputStream = when (format) {
            ZipFormat.GZIP -> GZIPInputStream(ByteArrayInputStream(data))
            ZipFormat.ZLIB -> InflaterInputStream(ByteArrayInputStream(data), Inflater(false))
            // nowrap inflation may need one extra input byte past the end.
            ZipFormat.DEFLATE -> InflaterInputStream(ByteArrayInputStream(data + byteArrayOf(0)), Inflater(true))
        }
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                requireUi(out.size() <= maxBytes) { uiText(R.string.gzip_error_output_too_large, "${maxBytes / 1024 / 1024} MB") }
            }
            format to out.toByteArray()
        }
    } catch (e: IOException) {
        throw UiException(R.string.gzip_error_invalid, format.label)
    }
}

/** Hex when the text is only hex digits, separators and byte prefixes, Base64 otherwise. A '-' is left to URL-safe Base64. */
internal fun parseBinaryText(text: String): ByteArray {
    val digits = text.replace(Regex("""0[xX]|\\x|[\s:,{}]"""), "")
    val marked = text.any { it in ":,\\" } || text.trimStart().startsWith("0x", ignoreCase = true)
    return if ((marked || digits.length % 2 == 0) && digits.all(::isHexDigit)) hexDecodeBytes(text)
    else base64DecodeBytes(text)
}

/** Name for the content of the opened file [packed]: app.log.gz becomes app.log and x.tgz becomes x.tar. [fallback] when it has no such ending. */
internal fun unpackedName(packed: String?, fallback: String): String {
    val base = packed?.substringBeforeLast('.').orEmpty()
    return when (packed?.substringAfterLast('.', "")?.lowercase()) {
        "gz", "gzip", "z", "zz", "deflate" -> base.ifEmpty { fallback }
        "tgz" -> "${base.ifEmpty { "archive" }}.tar"
        else -> fallback
    }
}

class GzipViewModel : ViewModel() {
    /** The opened file as (name, bytes); kept out of saved state because it can be large. */
    var file by mutableStateOf<Pair<String, ByteArray>?>(null)
        private set
    private var loading: Job? = null

    /** Opens [uri] in place of the current file; a load that is still running is dropped. */
    fun load(context: Context, uri: Uri) {
        val app = context.applicationContext
        // The application context does not know a language chosen in the app before Android 13.
        val strings = context.strings()
        loading?.cancel()
        loading = viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { read(app, uri) } }
                .onSuccess { file = it }
                .onFailure { Toast.makeText(app, (it.uiText() ?: uiText(UiR.string.common_file_open_failed)).get(strings), Toast.LENGTH_LONG).show() }
        }
    }

    fun close() {
        loading?.cancel()
        file = null
    }

    private fun read(context: Context, uri: Uri): Pair<String, ByteArray> {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
        val bytes = resolver.openInputStream(uri)?.use { s ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                requireUi(out.size() <= MAX_ZIP_BYTES) { uiText(R.string.gzip_error_file_too_large, "16 MB") }
            }
            out.toByteArray()
        } ?: throw UiException(R.string.gzip_error_file_open)
        return name to bytes
    }
}

/** [text] is the compressed data as Base64 or hex, or the decompressed text; null when it is too large or binary. */
private class ZipResult(val key: Pair<String, Any?>?, val error: UiText? = null, val inSize: Int = 0, val output: ByteArray? = null, val format: ZipFormat? = null, val text: String? = null)

/** Longest Base64 or hex text made from compressed data; more does not fit on the clipboard anyway. */
private const val MAX_ENCODED_CHARS = 1_000_000

/** Small enough that even the most compressed input unpacks within a frame or two. */
private const val SYNC_INPUT_CHARS = 2 * 1024

class GzipTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "gzip",
        title = R.string.gzip_title,
        description = R.string.gzip_description,
        icon = Icons.Default.Compress,
        category = ToolCategory.ENCODERS_DECODERS,
        keywords = R.string.gzip_keywords,
        accepts = setOf(ShareKind.FILE),
        fileTypes = setOf("gz", "gzip", "tgz", "z")
    )

    @Composable
    override fun Content(modifier: Modifier) {
        val vm: GzipViewModel = viewModel()
        val context = LocalContext.current
        var decompressMode by rememberSaveable { mutableStateOf(false) }
        var compressInput by rememberText()
        var decompressInput by rememberText()
        var format by rememberSaveable { mutableStateOf(ZipFormat.GZIP) }
        var asHex by rememberSaveable { mutableStateOf(false) }
        val file = vm.file
        val save = rememberFileSaver("application/octet-stream")

        DisposableEffect(vm) {
            onDispose { if (context.findActivity()?.isChangingConfigurations != true) vm.close() }
        }

        val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> uri?.let { vm.load(context, it) } }
        // Every file type this tool is registered for is compressed.
        OnSharedFile { decompressMode = true; vm.load(context, it.uri) }

        val input = if (decompressMode) decompressInput else compressInput
        val settings = listOf(decompressMode, file, format, asHex)
        val key = input to settings
        fun compute(): ZipResult = try {
            if (decompressMode) {
                val data = file?.second ?: parseBinaryText(input)
                val (detected, out) = decompress(data)
                ZipResult(key, inSize = data.size, output = out, format = detected, text = utf8OrNull(out))
            } else {
                val data = file?.second ?: input.toByteArray()
                val out = compress(data, format)
                val text = if (out.size * 2 > MAX_ENCODED_CHARS) null else if (asHex) out.toHex() else java.util.Base64.getEncoder().encodeToString(out)
                ZipResult(key, inSize = data.size, output = out, format = format, text = text)
            }
        } catch (e: IllegalArgumentException) {
            ZipResult(key, error = e.uiText())
        }
        // Small saved text is computed in the first frame on reopening, so the output is not blank for a moment.
        val initial = remember { if (file == null && input.length < SYNC_INPUT_CHARS) (if (input.isEmpty()) ZipResult(key) else compute()) else ZipResult(null) }
        val result by produceState(initial, key) {
            if (value.key == key) return@produceState
            if (file == null && input.isEmpty()) {
                value = ZipResult(key)
                return@produceState
            }
            if (value.key != null) delay(250) // debounce typing, not the first run after opening; a newer key cancels this run
            value = withContext(Dispatchers.Default) { compute() }
        }
        // The previous result stays up while only the text changes.
        val current = result.takeIf { it.key?.second == settings && (file != null || input.isNotEmpty()) }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(false, true), decompressMode, { new ->
                // Carry text pasted under the wrong direction over, so it does not look lost.
                if (new && decompressInput.isEmpty()) decompressInput = compressInput
                if (!new && compressInput.isEmpty()) compressInput = decompressInput
                decompressMode = new
            }) { stringResource(if (it) R.string.gzip_mode_decompress else R.string.gzip_mode_compress) }
            Spacer(Modifier.height(16.dp))
            if (file != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(file.first, style = CodeTextStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(formatSize(file.second.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.close() }) { Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.gzip_close_file)) }
                }
            } else {
                MonoTextField(
                    input,
                    { if (decompressMode) decompressInput = it else compressInput = it },
                    stringResource(if (decompressMode) R.string.gzip_input_decompress else R.string.gzip_input_compress),
                    minLines = 5
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { launchPicker(context) { openFile.launch(arrayOf("*/*")) } }) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(UiR.string.common_open_file))
                }
            }
            Spacer(Modifier.height(16.dp))
            if (!decompressMode) {
                SegmentedRow(ZipFormat.entries, format, { format = it }) { it.label }
                Spacer(Modifier.height(8.dp))
                SegmentedRow(listOf(false, true), asHex, { asHex = it }) { if (it) stringResource(R.string.gzip_encoding_hex) else "Base64" }
                Spacer(Modifier.height(16.dp))
            }

            when {
                current == null -> Unit
                current.error != null -> ErrorText(current.error)
                current.output != null -> {
                    val output = current.output
                    val formatName = current.format?.label.orEmpty()
                    val inSize = formatSize(current.inSize)
                    val outSize = formatSize(output.size)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (current.inSize == 0) stringResource(R.string.gzip_summary, formatName, inSize, outSize)
                            else stringResource(R.string.gzip_summary_ratio, formatName, inSize, outSize, output.size * 100L / current.inSize),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        // Binary content has its own button, next to its detected type.
                        if (!decompressMode) SaveButton { save("compressed.${format.extension}", output) }
                        else if (current.text != null) SaveButton { save(unpackedName(file?.first, "decompressed.txt"), output) }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (current.text != null) {
                        OutputPanel(current.text, label = stringResource(if (decompressMode) R.string.gzip_output_decompressed else if (asHex) R.string.gzip_output_hex else R.string.gzip_output_base64))
                    } else if (decompressMode) {
                        BinaryOutput(output, fileName = file?.first?.let { name -> unpackedName(name, "").ifEmpty { null } }, save = save)
                    } else {
                        Text(stringResource(R.string.gzip_too_large_to_show), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
