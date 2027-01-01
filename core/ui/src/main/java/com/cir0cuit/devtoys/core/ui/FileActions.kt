package com.cir0cuit.devtoys.core.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Largest text file a tool loads into memory. */
const val MAX_TEXT_FILE_BYTES = 2 * 1024 * 1024

/**
 * Returns a function that opens the system file picker and delivers the chosen file's name and
 * text on the main thread. Files over [maxBytes] are rejected with a toast.
 */
@Composable
fun rememberTextFileOpener(
    mimeTypes: Array<String> = arrayOf("text/*", "application/json", "application/xml", "application/octet-stream"),
    maxBytes: Int = MAX_TEXT_FILE_BYTES,
    onLoaded: (name: String, text: String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val deliver by rememberUpdatedState(onLoaded)
    // Saved, so a rotation while a slow file loads starts the load again instead of dropping it.
    var loading by rememberSaveable { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) loading = uri }
    LaunchedEffect(loading) {
        loading?.let { uri ->
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val data = input.readNBytesCompat(maxBytes + 1)
                        requireUi(data.size <= maxBytes) { tooLarge(maxBytes) }
                        data
                    } ?: throw UiException(R.string.common_file_open_failed)
                    displayName(context, uri) to decodeText(bytes)
                }
            }
            loading = null
            result.onSuccess { (name, text) -> deliver(name, text) }
                .onFailure { Toast.makeText(context, (it.uiText() ?: uiText(R.string.common_file_open_failed)).get(context.strings()), Toast.LENGTH_LONG).show() }
        }
    }
    return {
        try {
            launcher.launch(mimeTypes)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.common_no_file_manager, Toast.LENGTH_LONG).show()
        }
    }
}

private fun tooLarge(maxBytes: Int) =
    uiText(R.string.common_file_too_large, if (maxBytes >= 1024 * 1024) "${maxBytes / 1024 / 1024} MB" else "${maxBytes / 1024} KB")

/** Text of a file: UTF-16 when it starts with a UTF-16 byte order mark, otherwise UTF-8. The mark itself is dropped. */
fun decodeText(bytes: ByteArray): String {
    fun at(i: Int) = bytes.getOrNull(i)?.toInt()?.and(0xFF)
    val charset = when {
        at(0) == 0xFF && at(1) == 0xFE -> Charsets.UTF_16LE
        at(0) == 0xFE && at(1) == 0xFF -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }
    return bytes.toString(charset).removePrefix("\uFEFF")
}

/** Replaces the content of [uri] with [bytes] and reports whether that worked. Call off the main thread. */
fun writeUri(context: Context, uri: Uri, bytes: ByteArray): Boolean = runCatching {
    // Plain "w" does not cut off the rest of a longer existing file since Android 10; some providers reject "wt".
    val out = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
    out?.use { it.write(bytes) } != null
}.getOrDefault(false)

/** Holds content while the user picks where to save it. */
internal fun pendingSaveDir(context: Context) = File(context.cacheDir, "saves")

private var pendingSecret: ByteArray? = null

/**
 * Returns a function that asks where to save a file and writes the given bytes there.
 * Call it with the suggested file name and the content to write. [secret] content is kept in memory only
 * while the picker is open; other content waits in a cache file, so it survives the activity being recreated.
 */
@Composable
fun rememberFileSaver(mimeType: String, secret: Boolean = false): (fileName: String, content: ByteArray) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    // A second tap while the picker opens would start another picker for the same content.
    val picking = remember { booleanArrayOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        picking[0] = false
        val file = pendingPath?.let(::File)
        val inMemory = pendingSecret
        pendingPath = null
        pendingSecret = null
        if (uri == null) {
            file?.delete()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val bytes = if (secret) inMemory else runCatching { file?.readBytes() }.getOrNull()
                file?.delete()
                bytes != null && writeUri(context, uri, bytes)
            }
            Toast.makeText(context, if (ok) R.string.common_saved else R.string.common_file_save_failed, Toast.LENGTH_SHORT).show()
        }
    }
    return remember(launcher, secret) {
        { fileName, content ->
            if (!picking[0]) scope.launch {
                picking[0] = true
                val ready = if (secret) {
                    pendingSecret = content
                    true
                } else withContext(Dispatchers.IO) {
                    runCatching {
                        File.createTempFile("save", null, pendingSaveDir(context).also { it.mkdirs() }).also { it.writeBytes(content) }.path
                    }.getOrNull()
                }?.also { pendingPath = it } != null
                if (!ready) {
                    picking[0] = false
                    Toast.makeText(context, R.string.common_file_save_failed, Toast.LENGTH_SHORT).show()
                } else try {
                    launcher.launch(fileName)
                } catch (e: ActivityNotFoundException) {
                    picking[0] = false
                    pendingSecret = null
                    pendingPath = null
                    Toast.makeText(context, R.string.common_no_file_manager, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

/** Reads a content URI as text (see [decodeText]), failing with a readable message when it is larger than [maxBytes]. Call off the main thread. */
fun readTextFile(context: Context, uri: Uri, maxBytes: Int = MAX_TEXT_FILE_BYTES): Result<String> = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(maxBytes + 1) } ?: throw UiException(R.string.common_file_open_failed)
    requireUi(bytes.size <= maxBytes) { tooLarge(maxBytes) }
    decodeText(bytes)
}

// The share intent carries the text twice, and the Binder limit is about 500 KB.
private const val MAX_SHARED_CHARS = 100_000

/** Opens the share sheet for plain text. */
fun shareText(context: Context, text: String, subject: String? = null) {
    if (text.length > MAX_SHARED_CHARS) {
        Toast.makeText(context, R.string.common_share_too_large, Toast.LENGTH_LONG).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        if (subject != null) putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.common_no_share_target, Toast.LENGTH_SHORT).show()
    } catch (e: RuntimeException) {
        // TransactionTooLargeException arrives wrapped in a RuntimeException.
        Toast.makeText(context, R.string.common_share_too_large, Toast.LENGTH_LONG).show()
    }
}

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment ?: "file"

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
