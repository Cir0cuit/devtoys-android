package com.cir0cuit.devtoys.tools.crypto

import com.cir0cuit.devtoys.tools.base.OnSharedFile
import android.net.Uri
import com.cir0cuit.devtoys.tools.base.ShareKind
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.decodeText
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.shareText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.Date
import java.util.concurrent.TimeUnit

private const val MAX_CERT_FILE_BYTES = 1024 * 1024

private val KEY_USAGES = listOf(
    "digitalSignature", "nonRepudiation", "keyEncipherment", "dataEncipherment", "keyAgreement",
    "keyCertSign", "cRLSign", "encipherOnly", "decipherOnly"
)

private val EXTENDED_KEY_USAGES = mapOf(
    "1.3.6.1.5.5.7.3.1" to "serverAuth",
    "1.3.6.1.5.5.7.3.2" to "clientAuth",
    "1.3.6.1.5.5.7.3.3" to "codeSigning",
    "1.3.6.1.5.5.7.3.4" to "emailProtection",
    "1.3.6.1.5.5.7.3.8" to "timeStamping",
    "1.3.6.1.5.5.7.3.9" to "OCSPSigning",
    "2.5.29.37.0" to "anyExtendedKeyUsage",
)

private val SAN_PREFIXES = mapOf(0 to "other", 1 to "email", 2 to "DNS", 3 to "X400", 4 to "DirName", 5 to "EDI", 6 to "URI", 7 to "IP", 8 to "RID")

private fun colonHex(bytes: ByteArray) = bytes.joinToString(":") { "%02X".format(it) }

/** Uppercase hex padded to whole bytes, as `openssl x509 -serial` prints it. */
internal fun serialHex(serial: BigInteger): String =
    serial.toString(16).uppercase().let { if (it.length % 2 == 1) "0$it" else it }

private fun sha(algorithm: String, bytes: ByteArray) = MessageDigest.getInstance(algorithm).digest(bytes)

private class Der(val tag: Int, val content: ByteArray, val end: Int)

/** The DER element starting at [at] (single-byte tags only). */
private fun readDer(b: ByteArray, at: Int): Der {
    val tag = b[at].toInt() and 0xff
    var i = at + 1
    var length = b[i++].toInt() and 0xff
    if (length >= 0x80) {
        val n = length and 0x7f
        length = 0
        repeat(n) { length = (length shl 8) or (b[i++].toInt() and 0xff) }
    }
    return Der(tag, b.copyOfRange(i, i + length), i + length)
}

/** Subject (2.5.29.14) or authority (2.5.29.35) key identifier, or null when absent. */
private fun X509Certificate.keyIdentifier(oid: String): ByteArray? {
    val extension = getExtensionValue(oid) ?: return null
    return try {
        val value = readDer(readDer(extension, 0).content, 0)
        if (oid == "2.5.29.14") return value.content
        // AuthorityKeyIdentifier ::= SEQUENCE { keyIdentifier [0] IMPLICIT OCTET STRING OPTIONAL, ... }
        var at = 0
        while (at < value.content.size) {
            val e = readDer(value.content, at)
            if (e.tag == 0x80) return e.content
            at = e.end
        }
        null
    } catch (e: RuntimeException) {
        null
    }
}

private fun X509Certificate.publicKeyDescription(strings: Strings): String = when (val key = publicKey) {
    is RSAPublicKey -> key.modulus.bitLength().let { strings.plural(R.plurals.x509_key_bits, it, "RSA", it) }
    is ECPublicKey -> key.params.curve.field.fieldSize.let { strings.plural(R.plurals.x509_key_bits, it, "EC", it) }
    else -> key.algorithm
}

/** Labeled fields of a certificate; extensions that are absent are left out. */
internal fun X509Certificate.fields(strings: Strings, now: Date = Date()): List<Pair<String, String>> {
    val status = when {
        now.after(notAfter) -> strings.get(R.string.x509_status_expired)
        now.before(notBefore) -> strings.get(R.string.x509_status_not_yet)
        else -> strings.plural(R.plurals.x509_status_valid, TimeUnit.MILLISECONDS.toDays(notAfter.time - now.time).toInt())
    }
    val san = subjectAlternativeNames?.joinToString(", ") { entry ->
        "${SAN_PREFIXES[entry[0] as Int] ?: "other"}:${entry[1] as? String ?: strings.get(R.string.x509_san_binary)}"
    }
    val keyUsageText = keyUsage?.let { bits -> KEY_USAGES.filterIndexed { i, _ -> bits.getOrElse(i) { false } }.joinToString(", ") }
    val extendedKeyUsageText = extendedKeyUsage?.joinToString(", ") { EXTENDED_KEY_USAGES[it] ?: it }
    val basicConstraintsText = if (getExtensionValue("2.5.29.19") == null) null else when (val path = basicConstraints) {
        -1 -> strings.get(R.string.x509_not_ca)
        Int.MAX_VALUE -> strings.get(R.string.x509_ca_unlimited)
        else -> strings.get(R.string.x509_ca_path_length, path)
    }
    return listOf(
        R.string.x509_field_subject to subjectX500Principal.toString(),
        R.string.x509_field_san to san,
        R.string.x509_field_issuer to issuerX500Principal.toString(),
        R.string.x509_field_status to status,
        R.string.x509_field_valid_from to notBefore.toInstant().toString(),
        R.string.x509_field_valid_to to notAfter.toInstant().toString(),
        R.string.x509_field_public_key to publicKeyDescription(strings),
        R.string.x509_field_key_usage to keyUsageText,
        R.string.x509_field_extended_key_usage to extendedKeyUsageText,
        R.string.x509_field_basic_constraints to basicConstraintsText,
        R.string.x509_field_serial to serialHex(serialNumber),
        R.string.x509_field_signature_algorithm to sigAlgName,
        R.string.x509_field_version to version.toString(),
        R.string.x509_field_sha256 to colonHex(sha("SHA-256", encoded)),
        R.string.x509_field_sha1 to colonHex(sha("SHA-1", encoded)),
        R.string.x509_field_pin to Base64.getEncoder().encodeToString(sha("SHA-256", publicKey.encoded)),
        R.string.x509_field_subject_key_id to keyIdentifier("2.5.29.14")?.let(::colonHex),
        R.string.x509_field_authority_key_id to keyIdentifier("2.5.29.35")?.let(::colonHex),
    ).mapNotNull { (label, value) -> value?.let { strings.get(label) to it } }
}

/** Uses toPem(label, der) from KeyPairGeneratorTool.kt. */
internal fun X509Certificate.toPem(): String = toPem("CERTIFICATE", encoded)

/** Certificates found in a text, and how many certificate blocks in it could not be read. */
internal class ParsedCertificates(val certificates: List<X509Certificate>, val unreadable: Int)

private val PEM_BEGIN = Regex("-----BEGIN ([A-Z0-9 ]+)-----")
private val CERTIFICATE_LABELS = setOf("CERTIFICATE", "X509 CERTIFICATE", "TRUSTED CERTIFICATE")
private val BUNDLE_LABELS = setOf("PKCS7", "CMS")

private fun certificateFactory() = CertificateFactory.getInstance("X.509")

/** Certificates in a DER certificate or a DER or PEM PKCS#7 bundle; empty when unreadable, for which Android and the JVM behave differently. */
internal fun readCertificates(data: ByteArray): List<X509Certificate> =
    runCatching { certificateFactory().generateCertificates(data.inputStream()).filterIsInstance<X509Certificate>() }.getOrDefault(emptyList())

/** Certificates in one DER certificate or PKCS#7 bundle. Android 8 to 10 recognise a bundle over 64 KB only in PEM form. */
private fun derCertificates(der: ByteArray): List<X509Certificate> =
    readCertificates(der).ifEmpty { readCertificates(toPem("PKCS7", der).toByteArray()) }
        .also { require(it.isNotEmpty()) { "No certificate found" } }

/**
 * Certificates in PEM text (one or more certificate or PKCS#7 blocks) or a bare Base64 DER body.
 * Blocks are cut out here because Android's parser stops at the first text between two blocks.
 */
internal fun parseCertificates(text: String): ParsedCertificates {
    if ("-----BEGIN" !in text) return ParsedCertificates(derCertificates(parseBase64(text.trim().removePrefix("\uFEFF"))), 0)
    var unreadable = 0
    val markers = PEM_BEGIN.findAll(text).toList()
    val certificates = markers.flatMapIndexed { i, begin ->
        val label = begin.groupValues[1]
        if (label !in CERTIFICATE_LABELS && label !in BUNDLE_LABELS) return@flatMapIndexed emptyList()
        val body = text.substring(begin.range.last + 1, markers.getOrNull(i + 1)?.range?.first ?: text.length)
        runCatching {
            require("-----END $label-----" in body) { "The block has no end" }
            val der = parseBase64(body.substringBefore("-----END $label-----"))
            // A single certificate may be followed by trust settings, which only this call ignores.
            if (label in BUNDLE_LABELS) derCertificates(der) else listOf(certificateFactory().generateCertificate(der.inputStream()) as X509Certificate)
        }.getOrElse { unreadable++; emptyList() }
    }
    require(certificates.isNotEmpty()) { "No certificate found" }
    return ParsedCertificates(certificates, unreadable)
}

/** A certificate file's content as text: PEM files as is, binary DER or PKCS#7 converted to PEM blocks. */
internal fun certificateFileToText(bytes: ByteArray): String {
    val text = decodeText(bytes)
    return if (bytes.firstOrNull() == 0x30.toByte() && "-----BEGIN" !in text) derCertificates(bytes).joinToString("") { it.toPem() } else text
}

/** Certificates laid out at first; a CA bundle holds well over a hundred. */
private const val CERTS_PER_PAGE = 10

private class Decoded(val certs: List<DecodedCert>, val unreadable: Int)

private class DecodedCert(val cert: X509Certificate, val fields: List<Pair<String, String>>, strings: Strings) {
    val text = fields.joinToString("\n") { (label, value) -> strings.get(R.string.x509_copied_field, label, value) }
    val fileName = (Regex("CN=([^,]+)").find(cert.subjectX500Principal.name)?.groupValues?.get(1) ?: "certificate")
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
}

class X509DecoderTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "x509",
        title = R.string.x509_title,
        description = R.string.x509_description,
        icon = Icons.Default.VerifiedUser,
        category = ToolCategory.CRYPTOGRAPHY,
        keywords = R.string.x509_keywords,
        accepts = setOf(ShareKind.FILE),
        fileTypes = setOf("pem", "crt", "cer", "der", "cert", "p7b", "p7c")
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(modifier: Modifier) {
        var input by rememberText()
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        val scope = rememberCoroutineScope()
        val strings = rememberStrings()
        val savePem = rememberFileSaver("application/x-pem-file")
        // Android appends .cer to a .crt name when the type is application/pkix-cert.
        val saveDer = rememberFileSaver("application/x-x509-ca-cert")

        // null while the input is blank; failure when it is not a certificate.
        var decoded by remember { mutableStateOf<Result<Decoded>?>(null) }
        LaunchedEffect(input, strings) {
            if (input.isBlank()) {
                decoded = null
                return@LaunchedEffect
            }
            delay(150)
            decoded = withContext(Dispatchers.Default) {
                runCatching {
                    val parsed = parseCertificates(input)
                    val certs = parsed.certificates.mapNotNull { cert -> runCatching { DecodedCert(cert, cert.fields(strings), strings) }.getOrNull() }
                    require(certs.isNotEmpty()) { "No certificate found" }
                    Decoded(certs, parsed.unreadable + parsed.certificates.size - certs.size)
                }
            }
        }

        val loadFile: (Uri) -> Unit = { uri ->
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                            val out = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val n = stream.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                require(out.size() <= MAX_CERT_FILE_BYTES) { "File is larger than 1 MB" }
                            }
                            out.toByteArray()
                        } ?: error("Could not open the file")
                        certificateFileToText(bytes)
                    }
                }
                text.onSuccess { input = it }
                    .onFailure { Toast.makeText(context, context.getString(R.string.x509_error_file), Toast.LENGTH_LONG).show() }
            }
        }
        val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> uri?.let(loadFile) }
        OnSharedFile { loadFile(it.uri) }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            MonoTextField(input, { input = it }, stringResource(R.string.x509_input), minLines = 5, maxLines = 10, pasteButton = false)
            FlowRow {
                TextButton(
                    onClick = { clipboard.getText()?.text?.let { input = it } },
                    contentPadding = ButtonDefaults.TextButtonWithIconContentPadding
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(UiR.string.common_paste))
                }
                TextButton(
                    onClick = {
                        launchPicker(context) {
                            openFile.launch(
                                arrayOf(
                                    "application/x-x509-ca-cert", "application/pkix-cert", "application/x-pem-file",
                                    "application/pkcs7-mime", "application/x-pkcs7-certificates", "*/*"
                                )
                            )
                        }
                    },
                    contentPadding = ButtonDefaults.TextButtonWithIconContentPadding
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(UiR.string.common_open_file))
                }
            }
            Spacer(Modifier.height(8.dp))
            val result = decoded?.getOrNull()
            when {
                input.isBlank() -> Text(
                    stringResource(R.string.x509_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                decoded == null -> Unit
                result == null -> Text(
                    stringResource(R.string.x509_error_input),
                    color = MaterialTheme.colorScheme.error
                )
                else -> CertificateList(result, savePem, saveDer)
            }
        }
    }
}

@Composable
private fun CertificateList(
    decoded: Decoded,
    savePem: (fileName: String, content: ByteArray) -> Unit,
    saveDer: (fileName: String, content: ByteArray) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val certs = decoded.certs
    var shown by remember(decoded) { mutableIntStateOf(CERTS_PER_PAGE) }
    if (decoded.unreadable > 0) {
        Text(
            pluralStringResource(R.plurals.x509_unreadable, decoded.unreadable, decoded.unreadable),
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(8.dp))
    }
    certs.take(shown).forEachIndexed { i, c ->
        var menuOpen by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (certs.size == 1) stringResource(R.string.x509_certificate) else stringResource(R.string.x509_certificate_of, i + 1, certs.size),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall
            )
            IconButton(onClick = { clipboard.setText(AnnotatedString(c.text)) }) {
                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.x509_copy_fields))
            }
            IconButton(onClick = { shareText(context, c.text) }) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.x509_share_fields))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.x509_more_actions))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.x509_copy_base64)) }, onClick = {
                        menuOpen = false
                        clipboard.setText(AnnotatedString(Base64.getEncoder().encodeToString(c.cert.encoded)))
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.x509_save_pem)) }, onClick = {
                        menuOpen = false
                        savePem("${c.fileName}.pem", c.cert.toPem().toByteArray())
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.x509_save_der)) }, onClick = {
                        menuOpen = false
                        saveDer("${c.fileName}.crt", c.cert.encoded)
                    })
                }
            }
        }
        ResultSlab(c.fields)
        Spacer(Modifier.height(16.dp))
    }
    if (shown < certs.size) {
        OutlinedButton(onClick = { shown += CERTS_PER_PAGE }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.x509_show_more, certs.size - shown)) }
    }
}
