package com.cir0cuit.devtoys.tools.reference

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Serializable

internal class MimeType(val type: String, val extensions: List<String>)

private fun m(type: String, extensions: String = "") =
    MimeType(type, extensions.split(' ').filter { it.isNotEmpty() })

/** Common types; Android's MimeTypeMap returns one extension per type, so the reverse lookup uses this list. */
internal val MIME_TYPES = listOf(
    m("text/plain", "txt text log conf ini"),
    m("text/html", "html htm"),
    m("text/css", "css"),
    m("text/javascript", "js mjs cjs"),
    m("text/csv", "csv"),
    m("text/tab-separated-values", "tsv"),
    m("text/markdown", "md markdown"),
    m("text/calendar", "ics"),
    m("text/vcard", "vcf"),
    m("text/vtt", "vtt"),
    m("text/x-python", "py"),
    m("text/x-java-source", "java"),
    m("text/x-kotlin", "kt kts"),
    m("text/x-c", "c h"),
    m("text/x-c++", "cpp cc cxx hpp"),
    m("application/x-ruby", "rb"),
    m("text/x-diff", "diff patch"),
    m("text/event-stream"),
    m("application/json", "json"),
    m("application/ld+json", "jsonld"),
    m("application/geo+json", "geojson"),
    m("application/manifest+json", "webmanifest"),
    m("application/x-ndjson", "ndjson jsonl"),
    m("application/x-ipynb+json", "ipynb"),
    m("application/xml", "xml xsd xsl"),
    m("application/xhtml+xml", "xhtml"),
    m("application/atom+xml", "atom"),
    m("application/rss+xml", "rss"),
    m("application/yaml", "yaml yml"),
    m("application/toml", "toml"),
    m("application/sql", "sql"),
    m("application/x-www-form-urlencoded"),
    m("multipart/form-data"),
    m("multipart/byteranges"),
    m("application/octet-stream", "bin"),
    m("application/pdf", "pdf"),
    m("application/rtf", "rtf"),
    m("application/epub+zip", "epub"),
    m("application/postscript", "ps eps ai"),
    m("application/x-tex", "tex"),
    m("application/x-latex", "latex"),
    m("application/msword", "doc"),
    m("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    m("application/vnd.ms-excel", "xls"),
    m("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    m("application/vnd.ms-powerpoint", "ppt"),
    m("application/vnd.openxmlformats-officedocument.presentationml.presentation", "pptx"),
    m("application/vnd.oasis.opendocument.text", "odt"),
    m("application/vnd.oasis.opendocument.spreadsheet", "ods"),
    m("application/vnd.oasis.opendocument.presentation", "odp"),
    m("application/vnd.oasis.opendocument.graphics", "odg"),
    m("application/vnd.visio", "vsd"),
    m("application/vnd.ms-outlook", "msg"),
    m("message/rfc822", "eml mht"),
    m("application/mbox", "mbox"),
    m("application/zip", "zip"),
    m("application/gzip", "gz tgz"),
    m("application/x-tar", "tar"),
    m("application/x-bzip2", "bz2"),
    m("application/x-xz", "xz"),
    m("application/zstd", "zst"),
    m("application/x-lz4", "lz4"),
    m("application/x-7z-compressed", "7z"),
    m("application/vnd.rar", "rar"),
    m("application/vnd.ms-cab-compressed", "cab"),
    m("application/x-iso9660-image", "iso"),
    m("application/x-apple-diskimage", "dmg"),
    m("application/java-archive", "jar war ear"),
    m("application/java-vm", "class"),
    m("application/x-java-keystore", "jks"),
    m("application/vnd.android.package-archive", "apk"),
    m("application/vnd.apple.pkpass", "pkpass"),
    m("application/vnd.microsoft.portable-executable", "exe dll"),
    m("application/x-msi", "msi"),
    m("application/x-debian-package", "deb"),
    m("application/x-rpm", "rpm"),
    m("application/x-sh", "sh bash"),
    m("application/x-perl", "pl pm"),
    m("application/x-sharedlib", "so"),
    m("application/wasm", "wasm"),
    m("application/vnd.sqlite3", "sqlite sqlite3 db"),
    m("application/x-bittorrent", "torrent"),
    m("application/vnd.apple.mpegurl", "m3u8"),
    m("application/dash+xml", "mpd"),
    m("application/vnd.google-earth.kml+xml", "kml"),
    m("application/vnd.google-earth.kmz", "kmz"),
    m("application/gpx+xml", "gpx"),
    m("application/ogg", "ogx"),
    m("application/pkix-cert", "cer"),
    m("application/x-x509-ca-cert", "crt der"),
    m("application/x-pem-file", "pem"),
    m("application/x-pkcs12", "p12 pfx"),
    m("application/pkcs10", "csr p10"),
    m("application/pkcs8", "p8"),
    m("application/x-pkcs7-certificates", "p7b"),
    m("application/pkix-crl", "crl"),
    m("application/pgp-signature", "sig"),
    m("application/pgp-encrypted", "pgp gpg"),
    m("application/vnd.ms-fontobject", "eot"),
    m("font/woff", "woff"),
    m("font/woff2", "woff2"),
    m("font/ttf", "ttf"),
    m("font/otf", "otf"),
    m("font/collection", "ttc"),
    m("image/png", "png"),
    m("image/apng", "apng"),
    m("image/jpeg", "jpg jpeg jpe jfif"),
    m("image/gif", "gif"),
    m("image/webp", "webp"),
    m("image/avif", "avif"),
    m("image/heic", "heic"),
    m("image/heif", "heif"),
    m("image/jxl", "jxl"),
    m("image/svg+xml", "svg svgz"),
    m("image/bmp", "bmp"),
    m("image/vnd.microsoft.icon", "ico"),
    m("image/tiff", "tif tiff"),
    m("image/x-adobe-dng", "dng"),
    m("image/vnd.adobe.photoshop", "psd"),
    m("audio/mpeg", "mp3"),
    m("audio/aac", "aac"),
    m("audio/mp4", "m4a"),
    m("audio/ogg", "ogg oga"),
    m("audio/opus", "opus"),
    m("audio/wav", "wav"),
    m("audio/flac", "flac"),
    m("audio/webm", "weba"),
    m("audio/midi", "mid midi"),
    m("audio/amr", "amr"),
    m("audio/x-matroska", "mka"),
    m("video/mp4", "mp4 m4v"),
    m("video/webm", "webm"),
    m("video/ogg", "ogv"),
    m("video/quicktime", "mov"),
    m("video/x-matroska", "mkv"),
    m("video/x-msvideo", "avi"),
    m("video/mpeg", "mpeg mpg"),
    m("video/mp2t", "ts m2ts"),
    m("video/3gpp", "3gp"),
    m("video/x-flv", "flv"),
    m("video/x-ms-wmv", "wmv"),
    m("model/gltf+json", "gltf"),
    m("model/gltf-binary", "glb"),
    m("model/stl", "stl"),
    m("model/obj", "obj")
)

/** The part of [query] to look for: no header name, parameters or wildcard. */
internal fun mimeQuery(query: String): String =
    query.trim().lowercase().removePrefix("content-type:").substringBefore(';').trim().removePrefix("*").removeSuffix("*")

/**
 * Matches a MIME type fragment, a Content-Type header, an extension (with or without the dot) or a file name.
 * Exact extension matches come first.
 */
internal fun lookupMime(query: String): List<MimeType> {
    val q = mimeQuery(query)
    if (q.isEmpty()) return MIME_TYPES
    val ext = if ('/' in q) "" else q.substringAfterLast('.')
    return MIME_TYPES
        .filter { t -> t.type.contains(q) || (ext.isNotEmpty() && t.extensions.any { it.startsWith(ext) }) }
        .sortedByDescending { ext in it.extensions }
}

private class Signature(val label: UiText, val parts: List<Pair<Int, ByteArray>>)

private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
private fun ascii(s: String) = s.toByteArray(Charsets.ISO_8859_1)
private fun sig(@StringRes label: Int, vararg parts: Pair<Int, ByteArray>) = Signature(uiText(label), parts.toList())
private fun sig(name: String, vararg parts: Pair<Int, ByteArray>) = Signature(UiText.Plain(name), parts.toList())

/** First match wins, so specific signatures come before short or generic ones. */
private val SIGNATURES = listOf(
    sig(R.string.mime_format_png, 0 to hex("89504E470D0A1A0A")),
    sig(R.string.mime_format_jpeg, 0 to hex("FFD8FF")),
    sig(R.string.mime_format_gif, 0 to ascii("GIF8")),
    sig(R.string.mime_format_webp, 0 to ascii("RIFF"), 8 to ascii("WEBP")),
    sig(R.string.mime_format_wav, 0 to ascii("RIFF"), 8 to ascii("WAVE")),
    sig(R.string.mime_format_avi, 0 to ascii("RIFF"), 8 to ascii("AVI ")),
    sig(R.string.mime_format_avif, 4 to ascii("ftypavif")),
    sig(R.string.mime_format_avif_animated, 4 to ascii("ftypavis")),
    sig(R.string.mime_format_heic, 4 to ascii("ftypheic")),
    sig(R.string.mime_format_heic, 4 to ascii("ftypheix")),
    sig(R.string.mime_format_heic_sequence, 4 to ascii("ftyphevc")),
    sig(R.string.mime_format_heic_sequence, 4 to ascii("ftyphevx")),
    sig(R.string.mime_format_heif, 4 to ascii("ftypmif1")),
    sig(R.string.mime_format_heif_sequence, 4 to ascii("ftypmsf1")),
    sig(R.string.mime_format_quicktime, 4 to ascii("ftypqt  ")),
    sig(R.string.mime_format_m4a, 4 to ascii("ftypM4A ")),
    sig(R.string.mime_format_mp4, 4 to ascii("ftyp")),
    sig(R.string.mime_format_jxl, 0 to hex("FF0A")),
    sig(R.string.mime_format_jxl, 0 to hex("0000000C4A584C20")),
    sig(R.string.mime_format_pdf, 0 to ascii("%PDF-")),
    sig(R.string.mime_format_sqlite, 0 to ascii("SQLite format 3")),
    sig(R.string.mime_format_zip, 0 to hex("504B0304")),
    sig(R.string.mime_format_zip_empty, 0 to hex("504B0506")),
    sig(R.string.mime_format_office_legacy, 0 to hex("D0CF11E0A1B11AE1")),
    sig("gzip (application/gzip)", 0 to hex("1F8B")),
    sig("bzip2 (application/x-bzip2)", 0 to ascii("BZh")),
    sig("xz (application/x-xz)", 0 to hex("FD377A585A00")),
    sig("Zstandard (application/zstd)", 0 to hex("28B52FFD")),
    sig("LZ4 (application/x-lz4)", 0 to hex("04224D18")),
    sig(R.string.mime_format_7z, 0 to hex("377ABCAF271C")),
    sig(R.string.mime_format_rar, 0 to ascii("Rar!")),
    sig(R.string.mime_format_cab, 0 to ascii("MSCF")),
    sig(R.string.mime_format_ar, 0 to ascii("!<arch>")),
    sig(R.string.mime_format_rpm, 0 to hex("EDABEEDB")),
    sig(R.string.mime_format_elf, 0 to hex("7F454C46")),
    sig(R.string.mime_format_macho, 0 to hex("CFFAEDFE")),
    sig(R.string.mime_format_java_class, 0 to hex("CAFEBABE")),
    sig(R.string.mime_format_dex, 0 to ascii("dex\n")),
    sig("Java KeyStore (JKS)", 0 to hex("FEEDFEED")),
    sig(R.string.mime_format_wasm, 0 to hex("0061736D")),
    sig(R.string.mime_format_ogg, 0 to ascii("OggS")),
    sig(R.string.mime_format_flac, 0 to ascii("fLaC")),
    sig(R.string.mime_format_mp3_id3, 0 to ascii("ID3")),
    // MPEG-1, 2 and 2.5 Layer III frames, with and without a checksum.
    sig(R.string.mime_format_mp3, 0 to hex("FFFB")),
    sig(R.string.mime_format_mp3, 0 to hex("FFFA")),
    sig(R.string.mime_format_mp3, 0 to hex("FFF3")),
    sig(R.string.mime_format_mp3, 0 to hex("FFF2")),
    sig(R.string.mime_format_mp3, 0 to hex("FFE3")),
    sig(R.string.mime_format_mp3, 0 to hex("FFE2")),
    sig(R.string.mime_format_midi, 0 to ascii("MThd")),
    sig("Matroska / WebM (video/x-matroska)", 0 to hex("1A45DFA3")),
    sig(R.string.mime_format_photoshop, 0 to ascii("8BPS")),
    sig(R.string.mime_format_tiff_little_endian, 0 to hex("49492A00")),
    sig(R.string.mime_format_tiff_big_endian, 0 to hex("4D4D002A")),
    sig(R.string.mime_format_ico, 0 to hex("00000100")),
    sig(R.string.mime_format_woff, 0 to ascii("wOFF")),
    sig(R.string.mime_format_woff2, 0 to ascii("wOF2")),
    sig(R.string.mime_format_otf, 0 to ascii("OTTO")),
    sig(R.string.mime_format_ttf, 0 to hex("0001000000")),
    sig(R.string.mime_format_pcap, 0 to hex("D4C3B2A1")),
    sig(R.string.mime_format_pcap, 0 to hex("A1B2C3D4")),
    sig(R.string.mime_format_pcapng, 0 to hex("0A0D0D0A")),
    sig(R.string.mime_format_pem, 0 to ascii("-----BEGIN")),
    sig(R.string.mime_format_xml, 0 to ascii("<?xml")),
    sig(R.string.mime_format_utf8, 0 to hex("EFBBBF")),
    sig(R.string.mime_format_utf16_little_endian, 0 to hex("FFFE")),
    sig(R.string.mime_format_utf16_big_endian, 0 to hex("FEFF")),
    sig(R.string.mime_format_script, 0 to ascii("#!")),
    sig(R.string.mime_format_exe, 0 to ascii("MZ")),
    sig(R.string.mime_format_bmp, 0 to ascii("BM"))
)

/** Names the file format from its first bytes, or null when no known signature matches. */
internal fun detectFileType(header: ByteArray): UiText? =
    SIGNATURES.firstOrNull { s ->
        s.parts.all { (offset, magic) ->
            header.size >= offset + magic.size && magic.indices.all { header[offset + it] == magic[it] }
        }
    }?.label

internal fun toHex(bytes: ByteArray): String = bytes.joinToString(" ") { (it.toInt() and 0xFF).toString(16).padStart(2, '0').uppercase() }

private const val HEADER_BYTES = 16

/** What a file looks like. It is saved with the screen, so it holds no text in the language of the app. */
private class FileReport(val name: String?, val reportedType: String?, val header: ByteArray) : Serializable

/** Reads only the first bytes, so any file size is fine. Null when the file cannot be read. Runs on the IO dispatcher. */
private fun inspectFile(context: Context, uri: Uri): FileReport? = runCatching {
    val resolver = context.contentResolver
    val header = resolver.openInputStream(uri)?.use { input ->
        val buf = ByteArray(HEADER_BYTES)
        var n = 0
        while (n < HEADER_BYTES) {
            val r = input.read(buf, n, HEADER_BYTES - n)
            if (r < 0) break
            n += r
        }
        buf.copyOf(n)
    } ?: error("no stream")
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment
    FileReport(name, resolver.getType(uri), header)
}.getOrNull()

private fun fileRows(report: FileReport?, strings: Strings): List<Pair<String, String>> {
    if (report == null) return listOf(strings.get(R.string.mime_error) to strings.get(R.string.mime_error_read))
    val detected = detectFileType(report.header) ?: uiText(if (report.header.isEmpty()) R.string.mime_empty_file else R.string.mime_unknown_signature)
    return listOf(
        strings.get(R.string.mime_file) to (report.name ?: strings.get(R.string.mime_file_unnamed)),
        strings.get(R.string.mime_reported) to (report.reportedType ?: strings.get(R.string.mime_not_reported)),
        strings.get(R.string.mime_detected) to detected.get(strings),
        strings.get(R.string.mime_first_bytes) to toHex(report.header)
    )
}

/** What Android's own table says for an extension or a MIME type. */
private fun platformLookup(query: String): String? {
    val q = mimeQuery(query)
    if (q.isEmpty()) return null
    val map = MimeTypeMap.getSingleton()
    return if ('/' in q) {
        map.getExtensionFromMimeType(q)?.let { "$q → .$it" }
    } else {
        val ext = q.substringAfterLast('.')
        map.getMimeTypeFromExtension(ext)?.let { ".$ext → $it" }
    }
}

class MimeTypeTool : Tool {
    override val descriptor = ToolDescriptor(
        "mime-types",
        R.string.mime_title,
        R.string.mime_description,
        Icons.Default.Description,
        ToolCategory.NETWORK_SYSTEM,
        R.string.mime_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var query by rememberSaveable { mutableStateOf("") }
        var fileReport by rememberSaveable { mutableStateOf<FileReport?>(null) }
        var inspected by rememberSaveable { mutableIntStateOf(0) } // counts results, so each one scrolls into view
        val context = LocalContext.current
        val strings = rememberStrings()
        val clipboardManager = LocalClipboardManager.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                fileReport = withContext(Dispatchers.IO) { inspectFile(context, uri) }
                inspected++
            }
        }

        val results = remember(query) { lookupMime(query) }
        val platform = remember(query) { platformLookup(query) }
        val listState = rememberTopListState("$inspected/${query.trim()}")

        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            SearchField(query, { query = it }, stringResource(R.string.mime_search_hint))
            OutlinedButton(onClick = { launcher.launch(arrayOf("*/*")) }, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.mime_inspect))
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (inspected > 0) {
                    item(key = "file") { LabeledValueSlab(fileRows(fileReport, strings), Modifier.padding(top = 8.dp)) }
                }
                if (platform != null) {
                    item(key = "platform") { LabeledValueSlab(listOf(stringResource(R.string.mime_android_system) to platform), Modifier.padding(top = 8.dp)) }
                }
                if (results.isEmpty()) {
                    item { EmptyHint(stringResource(R.string.mime_no_match, query.trim())) }
                }
                items(results, key = { it.type }) { type ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = stringResource(R.string.mime_copy)) { clipboardManager.setText(AnnotatedString(type.type)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(type.type, style = CodeTextStyle, color = MaterialTheme.colorScheme.primary)
                            Text(
                                if (type.extensions.isEmpty()) stringResource(R.string.mime_no_extension) else type.extensions.joinToString("  ") { ".$it" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CopyIcon()
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
