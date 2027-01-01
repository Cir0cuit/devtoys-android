package com.cir0cuit.devtoys.tools.crypto

import com.cir0cuit.devtoys.tools.base.OnSharedFile
import com.cir0cuit.devtoys.tools.base.OnSharedText
import com.cir0cuit.devtoys.tools.base.ShareKind
import android.os.Build
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.findActivity
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.rememberTextFileOpener
import com.cir0cuit.devtoys.core.ui.shareText
import com.cir0cuit.devtoys.core.ui.uiPlural
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.Adler32
import java.util.zip.CRC32
import java.util.zip.CRC32C
import java.util.zip.Checksum
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext

internal val HASH_ALGORITHMS = listOfNotNull(
    "MD5", "SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512", "CRC32",
    "CRC32C".takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE }, "Adler-32"
)
internal val DEFAULT_HASH_ALGORITHMS = listOf("MD5", "SHA-1", "SHA-256", "SHA-512")

/** Incremental hash over a MessageDigest or a java.util.zip checksum (result: 4 big-endian bytes). */
internal class Hasher(algorithm: String) {
    private val checksum: Checksum? = when (algorithm) {
        "CRC32" -> CRC32()
        "CRC32C" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) CRC32C() else error("CRC32C needs Android 14 or later")
        "Adler-32" -> Adler32()
        else -> null
    }
    private val digest = if (checksum == null) MessageDigest.getInstance(algorithm) else null

    fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size) {
        if (checksum != null) checksum.update(bytes, offset, length) else digest!!.update(bytes, offset, length)
    }

    fun result(): ByteArray =
        if (checksum != null) checksum.value.let { v -> ByteArray(4) { (v shr (24 - 8 * it)).toByte() } } else digest!!.digest()
}

internal fun hashBytes(bytes: ByteArray, algorithms: List<String>): Map<String, ByteArray> =
    algorithms.associateWith { Hasher(it).apply { update(bytes) }.result() }

internal data class FileHashes(val name: String, val digests: Map<String, ByteArray>)

/** [old] with the digests of [added] merged in; both list the same files in the same order, or [old] is empty. */
internal fun mergeHashes(old: List<FileHashes>, added: List<FileHashes>): List<FileHashes> =
    if (old.isEmpty()) added else old.zip(added) { a, b -> a.copy(digests = a.digests + b.digests) }

private val CHECKSUM_PREFIX = Regex("^(sha(1|256|384|512)-|(md5|sha-?\\d+|crc32c?|adler-?32)[:=])", RegexOption.IGNORE_CASE)
private val NEXT_SRI_HASH = Regex("\\s+(?=sha\\d+-)", RegexOption.IGNORE_CASE)

/**
 * True when a pasted checksum equals [digest]: hex with optional colons/spaces or Base64, with an optional
 * "sha256:" prefix, any hash of an SRI value ("sha256-... sha512-...?option"), or any line of a checksum file.
 */
internal fun checksumMatches(pasted: String, digest: ByteArray): Boolean {
    if (parseChecksumFile(pasted).any { it.hex == digest.toLowerHex() }) return true
    return pasted.trim().split(NEXT_SRI_HASH).any { hash ->
        val clean = hash.substringBefore('?').replace(CHECKSUM_PREFIX, "").filterNot { it.isWhitespace() || it == ':' }
        clean.equals(digest.toLowerHex(), ignoreCase = true) || runCatching { parseBase64(clean) }.getOrNull()?.contentEquals(digest) == true
    }
}

/** [guessedName]: the checksum file held only the hash, so [name] comes from the checksum file's own name. */
internal data class SumEntry(val algorithm: String, val name: String, val hex: String, val guessedName: Boolean = false)

internal enum class VerifyStatus(@StringRes val label: Int) {
    OK(R.string.hash_status_ok), FAILED(R.string.hash_status_failed), PENDING(R.string.hash_status_pending), MISSING(R.string.hash_status_missing)
}

private val GNU_LINE = Regex("^([0-9a-fA-F]+) [ *](.+)$")
private val BSD_LINE = Regex("^([A-Za-z0-9-]+) ?\\((.+)\\) ?= ?([0-9a-fA-F]+)$")
private val ALGORITHM_BY_HEX_LENGTH = mapOf(32 to "MD5", 40 to "SHA-1", 56 to "SHA-224", 64 to "SHA-256", 96 to "SHA-384", 128 to "SHA-512")

private fun bsdTag(algorithm: String) = algorithm.replace("-", "").uppercase()

/** Entries of a GNU ("<hex>  name", "<hex> *name") or BSD ("SHA256 (name) = <hex>") checksum file; other lines are skipped. */
internal fun parseChecksumFile(text: String): List<SumEntry> = text.lineSequence().mapNotNull { raw ->
    val line = raw.trim()
    BSD_LINE.matchEntire(line)?.let { m ->
        HASH_ALGORITHMS.firstOrNull { bsdTag(it) == bsdTag(m.groupValues[1]) }
            ?.let { SumEntry(it, m.groupValues[2], m.groupValues[3].lowercase()) }
    } ?: GNU_LINE.matchEntire(line)?.let { m ->
        ALGORITHM_BY_HEX_LENGTH[m.groupValues[1].length]?.let { SumEntry(it, m.groupValues[2], m.groupValues[1].lowercase()) }
    }
}.toList()

/** Entries of the checksum file [fileName], which may also hold nothing but one hash ("app.zip.sha256"). */
internal fun checksumEntries(text: String, fileName: String): List<SumEntry> = parseChecksumFile(text).ifEmpty {
    val hex = text.trim().lowercase()
    val algorithm = ALGORITHM_BY_HEX_LENGTH[hex.length]?.takeIf { hex.all { c -> c in '0'..'9' || c in 'a'..'f' } }
    listOfNotNull(algorithm?.let { SumEntry(it, fileName.substringBeforeLast('.'), hex, guessedName = true) })
}

/**
 * Each entry's status; files are matched by display name against the entry's last path segment. A hash without
 * a name belongs to the only chosen file. [hashing]: the names and digests of the chosen files are not known yet.
 */
internal fun verifyChecksums(entries: List<SumEntry>, files: List<FileHashes>, hashing: Boolean = false): List<Pair<String, VerifyStatus>> = entries.map { e ->
    val file = files.singleOrNull()?.takeIf { e.guessedName } ?: files.firstOrNull { it.name == e.name.substringAfterLast('/') }
    val name = if (e.guessedName && file != null) file.name else e.name
    name to when {
        file == null -> if (hashing) VerifyStatus.PENDING else VerifyStatus.MISSING
        e.algorithm !in file.digests -> VerifyStatus.PENDING
        file.digests[e.algorithm]?.toLowerHex() == e.hex -> VerifyStatus.OK
        else -> VerifyStatus.FAILED
    }
}

/** sha256sum-style list for one algorithm, BSD tagged lines ("SHA256 (name) = hex") for several. */
internal fun checksumList(files: List<FileHashes>, algorithms: List<String>): String = files.flatMap { f ->
    algorithms.mapNotNull { a ->
        val hex = f.digests[a]?.toLowerHex() ?: return@mapNotNull null
        if (algorithms.size == 1) "$hex  ${f.name}" else "${bsdTag(a)} (${f.name}) = $hex"
    }
}.joinToString("\n", postfix = "\n")

private suspend fun hashFiles(context: Context, uris: List<Uri>, algorithms: List<String>, onProgress: (Float) -> Unit): List<FileHashes> {
    val resolver = context.contentResolver
    val meta = uris.map { uri ->
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) (c.getString(0) ?: "file") to (if (c.isNull(1)) 0L else c.getLong(1)) else null
        } ?: ((uri.lastPathSegment ?: "file") to 0L)
    }
    val total = meta.sumOf { it.second }
    var done = 0L
    val buffer = ByteArray(64 * 1024)
    return uris.mapIndexed { index, uri ->
        val hashers = algorithms.map { Hasher(it) }
        (resolver.openInputStream(uri) ?: throw IOException("could not open ${meta[index].first}")).use { input ->
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                hashers.forEach { it.update(buffer, 0, read) }
                done += read
                if (total > 0) onProgress((done.toFloat() / total).coerceAtMost(1f))
            }
        }
        if (total == 0L) onProgress((index + 1f) / uris.size)
        FileHashes(meta[index].first, algorithms.zip(hashers).associate { (a, h) -> a to h.result() })
    }
}

/** Finished file hashes. Kept across rotation, because hashing large files again takes minutes. */
internal class FileHashViewModel : ViewModel() {
    var results by mutableStateOf<List<FileHashes>>(emptyList())
}

class HashCalculatorTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "hash",
        title = R.string.hash_title,
        description = R.string.hash_description,
        icon = Icons.Default.Lock,
        category = ToolCategory.CRYPTOGRAPHY,
        keywords = R.string.hash_keywords,
        accepts = setOf(ShareKind.TEXT, ShareKind.FILE),
        fileTypes = setOf("*")
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(modifier: Modifier) {
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current

        val fileHashes: FileHashViewModel = viewModel()

        var textInput by rememberText()
        var inputEncoding by rememberSaveable { mutableStateOf(0) }
        var outputFormat by rememberSaveable { mutableStateOf(0) }
        var selected by rememberSaveable { mutableStateOf(DEFAULT_HASH_ALGORITHMS.joinToString(",")) }
        // Newline-separated content URIs.
        var fileUris by rememberSaveable { mutableStateOf("") }
        var isFileMode by rememberSaveable { mutableStateOf(false) }
        var compareHash by rememberText()
        var openedSums by rememberSaveable { mutableStateOf<String?>(null) }
        var sumsText by rememberText()
        // The text can be gone after the process was killed; then no checksum file is open.
        val sumsName = openedSums?.takeIf { sumsText.isNotEmpty() }

        var textResults by remember { mutableStateOf<List<FileHashes>>(emptyList()) }
        var errorMessage by remember { mutableStateOf<UiText?>(null) }
        var hashing by remember { mutableStateOf(false) }
        var progress by remember { mutableFloatStateOf(0f) }
        // Counts choices, so choosing the same file again after it changed hashes it again.
        var choice by remember { mutableIntStateOf(0) }

        fun chooseFiles(uris: List<Uri>) {
            fileUris = uris.joinToString("\n")
            fileHashes.results = emptyList()
            choice++
        }
        OnSharedText { textInput = it; inputEncoding = 0; isFileMode = false }
        OnSharedFile { chooseFiles(listOf(it.uri)); isFileMode = true }
        DisposableEffect(fileHashes) {
            onDispose { if (context.findActivity()?.isChangingConfigurations != true) fileHashes.results = emptyList() }
        }

        val results = if (isFileMode) fileHashes.results else textResults
        val selectedSet = selected.split(',').toSet()
        val algorithms = remember(selected) { HASH_ALGORITHMS.filter { it in selectedSet } }
        val sumEntries = remember(sumsText, openedSums) { checksumEntries(sumsText, openedSums.orEmpty()) }
        val needed = (algorithms + if (isFileMode) sumEntries.map { it.algorithm } else emptyList()).distinct()

        val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) chooseFiles(uris)
        }
        val openSums = rememberTextFileOpener(mimeTypes = arrayOf("*/*"), maxBytes = 256 * 1024) { name, text ->
            openedSums = name
            sumsText = text.ifEmpty { "\n" } // an empty file still counts as opened
        }

        LaunchedEffect(isFileMode, textInput, inputEncoding, fileUris, choice, needed) {
            errorMessage = null
            hashing = false
            if (!isFileMode) {
                if (textInput.isEmpty()) {
                    textResults = emptyList()
                    return@LaunchedEffect
                }
                delay(200)
                textResults = try {
                    withContext(Dispatchers.Default) { listOf(FileHashes("", hashBytes(decodeInput(textInput, inputEncoding), needed))) }
                } catch (e: IllegalArgumentException) {
                    errorMessage = e.uiText()
                    emptyList()
                }
                return@LaunchedEffect
            }
            val uris = fileUris.lines().filter { it.isNotEmpty() }.map(Uri::parse)
            // Digests that are already known are kept, so changing the algorithms does not read the files again for them.
            val known = fileHashes.results
            val missing = needed.filter { a -> known.isEmpty() || known.any { a !in it.digests } }
            if (uris.isEmpty() || missing.isEmpty()) return@LaunchedEffect
            progress = 0f
            hashing = true
            val run = choice
            val updated = try {
                mergeHashes(known, withContext(Dispatchers.IO) { hashFiles(context, uris, missing) { progress = it } })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = uiText(R.string.hash_files_read_failed)
                emptyList()
            }
            // Other files may have been chosen just now, before this effect is cancelled for them.
            if (choice != run) return@LaunchedEffect
            fileHashes.results = updated
            hashing = false
        }

        // One labeled row per (file, algorithm) pair.
        val rows: List<Pair<String, ByteArray?>> = remember(results, algorithms) {
            if (results.isEmpty()) algorithms.map { it to null } else results.flatMap { f ->
                algorithms.map { a ->
                    val label = when {
                        results.size == 1 -> a
                        algorithms.size == 1 -> f.name
                        else -> "${f.name} · $a"
                    }
                    label to f.digests[a]
                }
            }
        }
        val match = remember(rows, compareHash) { rows.firstOrNull { (_, v) -> v != null && checksumMatches(compareHash, v) }?.first }
        // While a digest is still being computed, a missing match means nothing yet.
        val noMatch = compareHash.isNotBlank() && match == null && results.isNotEmpty() && rows.all { it.second != null }
        val allText = if (isFileMode) checksumList(results, algorithms)
        else rows.joinToString("\n") { (label, v) -> "$label: ${v?.let { formatBytes(it, outputFormat) }.orEmpty()}" }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(false, true), isFileMode, { isFileMode = it }) { stringResource(if (it) R.string.hash_mode_files else R.string.hash_mode_text) }
            Spacer(Modifier.height(16.dp))

            if (isFileMode) {
                val count = fileUris.lines().count { it.isNotEmpty() }
                OutlinedButton(onClick = { launchPicker(context) { filePicker.launch(arrayOf("*/*")) } }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    val label = when {
                        count == 0 -> stringResource(R.string.hash_choose_files)
                        results.size == 1 -> results[0].name
                        else -> pluralStringResource(R.plurals.hash_file_count, count, count)
                    }
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (sumsName == null) {
                    TextButton(onClick = openSums) { Text(stringResource(R.string.hash_verify_open)) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.hash_verify_against, sumsName),
                            Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        IconButton(onClick = { openedSums = null; sumsText = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.hash_verify_stop))
                        }
                    }
                }
            } else {
                MonoTextField(textInput, { textInput = it }, stringResource(R.string.hash_text_label), minLines = 3)
                Spacer(Modifier.height(8.dp))
                ChoiceRow(stringResource(R.string.hash_input_encoding), inputEncodings(), inputEncoding, { inputEncoding = it })
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HASH_ALGORITHMS.forEach { a ->
                    FilterChip(
                        selected = a in selectedSet,
                        onClick = {
                            val next = if (a in selectedSet) selectedSet - a else selectedSet + a
                            if (next.any { it in HASH_ALGORITHMS }) selected = next.joinToString(",")
                        },
                        label = { Text(a) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ChoiceRow(stringResource(R.string.hash_output_format), OUTPUT_FORMATS, outputFormat, { outputFormat = it })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = compareHash,
                onValueChange = { compareHash = it },
                label = { Text(stringResource(R.string.hash_compare_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = CodeTextStyle,
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                trailingIcon = {
                    IconButton(onClick = { clipboard.getText()?.text?.let { compareHash = it.trim() } }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = stringResource(R.string.hash_compare_paste))
                    }
                },
                isError = noMatch,
                supportingText = when {
                    match != null -> { { Text(stringResource(R.string.hash_compare_match, match), color = MaterialTheme.colorScheme.primary) } }
                    noMatch -> { { Text(stringResource(R.string.hash_compare_no_match), color = MaterialTheme.colorScheme.error) } }
                    else -> null
                }
            )
            Spacer(Modifier.height(16.dp))

            errorMessage?.let {
                Text(it.asString(), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
            }
            if (hashing) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            if (isFileMode && sumEntries.isNotEmpty()) {
                VerifySlab(remember(sumEntries, results, hashing) { verifyChecksums(sumEntries, results, hashing && results.isEmpty()) })
                Spacer(Modifier.height(16.dp))
            } else if (isFileMode && sumsName != null) {
                Text(stringResource(R.string.hash_verify_no_lines, sumsName), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
            }
            ResultSlab(rows.map { (label, v) -> label to (v?.let { formatBytes(it, outputFormat) } ?: "") }, marked = match)
            if (results.isNotEmpty()) {
                FlowRow {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(allText)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.hash_copy_all))
                    }
                    TextButton(onClick = { shareText(context, allText) }) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(UiR.string.common_share))
                    }
                }
            }
        }
    }
}

/** Missing entries listed one by one; more of them are summed up in one line. */
private const val MAX_OPEN_ENTRIES = 10

/**
 * Entries of chosen files first, then the missing ones unless there are more than [MAX_OPEN_ENTRIES], with a line that
 * sums up what is left out. Without missing entries, for example while the file names are not known yet, the same
 * goes for the unfinished ones.
 */
internal fun verifyRows(entries: List<Pair<String, VerifyStatus>>): Pair<List<Pair<String, VerifyStatus>>, UiText?> {
    val openStatus = if (entries.any { it.second == VerifyStatus.MISSING }) VerifyStatus.MISSING else VerifyStatus.PENDING
    val (open, listed) = entries.partition { it.second == openStatus }
    if (open.size <= MAX_OPEN_ENTRIES) return listed + open to null
    return listed to uiPlural(if (openStatus == VerifyStatus.PENDING) R.plurals.hash_verify_rest_pending else R.plurals.hash_verify_rest_missing, open.size)
}

@Composable
private fun VerifySlab(entries: List<Pair<String, VerifyStatus>>) {
    val (rows, summary) = remember(entries) { verifyRows(entries) }
    Surface(Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { (name, status) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = CodeTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(status.label),
                        style = MaterialTheme.typography.labelLarge,
                        color = when (status) {
                            VerifyStatus.OK -> MaterialTheme.colorScheme.primary
                            VerifyStatus.FAILED -> MaterialTheme.colorScheme.error
                            VerifyStatus.PENDING, VerifyStatus.MISSING -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            if (summary != null) Text(summary.asString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
