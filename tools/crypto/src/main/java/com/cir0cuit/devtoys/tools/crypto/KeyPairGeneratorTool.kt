package com.cir0cuit.devtoys.tools.crypto

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.OutputPanel
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberFileSaver
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

internal enum class KeyType(val label: String, val algorithm: String, val size: Int, val curve: String? = null) {
    RSA_2048("RSA 2048", "RSA", 2048),
    RSA_3072("RSA 3072", "RSA", 3072),
    RSA_4096("RSA 4096", "RSA", 4096),
    EC_P256("EC P-256", "EC", 256, "secp256r1"),
    EC_P384("EC P-384", "EC", 384, "secp384r1"),
    EC_P521("EC P-521", "EC", 521, "secp521r1"),
}

internal fun generateKeyPair(type: KeyType): KeyPair = KeyPairGenerator.getInstance(type.algorithm).run {
    if (type.curve == null) initialize(type.size) else initialize(ECGenParameterSpec(type.curve))
    generateKeyPair()
}

internal fun toPem(label: String, der: ByteArray): String =
    "-----BEGIN $label-----\n" + Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(der) + "\n-----END $label-----\n"

/** Big-endian magnitude without the sign byte, left-padded to [length] when given. */
private fun BigInteger.unsigned(length: Int = 0): ByteArray {
    val b = toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
    return if (b.size >= length) b else ByteArray(length - b.size) + b
}

private val ECPublicKey.bits get() = params.curve.field.fieldSize
private fun coordinateLength(bits: Int) = (bits + 7) / 8

/** SSH wire-format public key blob (RFC 4253 ssh-rsa, RFC 5656 ecdsa-sha2-nistp*). */
internal fun sshPublicKeyBlob(key: PublicKey): ByteArray {
    val bytes = ByteArrayOutputStream()
    val out = DataOutputStream(bytes)
    fun string(b: ByteArray) = out.run { writeInt(b.size); write(b) }
    when (key) {
        is RSAPublicKey -> {
            string("ssh-rsa".toByteArray())
            string(key.publicExponent.toByteArray()) // two's complement == SSH mpint
            string(key.modulus.toByteArray())
        }
        is ECPublicKey -> {
            val curve = "nistp${key.bits}"
            val len = coordinateLength(key.bits)
            string("ecdsa-sha2-$curve".toByteArray())
            string(curve.toByteArray())
            string(byteArrayOf(4) + key.w.affineX.unsigned(len) + key.w.affineY.unsigned(len))
        }
        else -> throw IllegalArgumentException("Unsupported key type ${key.algorithm}")
    }
    return bytes.toByteArray()
}

internal fun sshPublicKeyLine(key: PublicKey, comment: String): String {
    val blob = sshPublicKeyBlob(key)
    val type = String(blob, 4, ((blob[2].toInt() and 0xff) shl 8) or (blob[3].toInt() and 0xff))
    return "$type ${Base64.getEncoder().encodeToString(blob)}" + if (comment.isBlank()) "" else " ${comment.trim()}"
}

internal fun sshFingerprint(key: PublicKey): String =
    "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(sshPublicKeyBlob(key)))

/** RFC 7517/7518 JWK; includes the private members when [includePrivate]. */
internal fun toJwk(pair: KeyPair, includePrivate: Boolean): String {
    fun b64u(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    val f = linkedMapOf<String, String>()
    when (val pub = pair.public) {
        is RSAPublicKey -> {
            f["kty"] = "RSA"
            f["n"] = b64u(pub.modulus.unsigned())
            f["e"] = b64u(pub.publicExponent.unsigned())
            if (includePrivate) when (val p = pair.private) {
                is RSAPrivateCrtKey -> {
                    f["d"] = b64u(p.privateExponent.unsigned())
                    f["p"] = b64u(p.primeP.unsigned())
                    f["q"] = b64u(p.primeQ.unsigned())
                    f["dp"] = b64u(p.primeExponentP.unsigned())
                    f["dq"] = b64u(p.primeExponentQ.unsigned())
                    f["qi"] = b64u(p.crtCoefficient.unsigned())
                }
                is RSAPrivateKey -> f["d"] = b64u(p.privateExponent.unsigned())
            }
        }
        is ECPublicKey -> {
            val len = coordinateLength(pub.bits)
            f["kty"] = "EC"
            f["crv"] = "P-${pub.bits}"
            f["x"] = b64u(pub.w.affineX.unsigned(len))
            f["y"] = b64u(pub.w.affineY.unsigned(len))
            if (includePrivate) (pair.private as? ECPrivateKey)?.let { f["d"] = b64u(it.s.unsigned(len)) }
        }
    }
    return f.entries.joinToString(",\n", "{\n", "\n}") { (k, v) -> "  \"$k\": \"$v\"" }
}

private class KeyOutput(val pair: KeyPair, val privatePem: String, val publicPem: String, val publicJwk: String, val privateJwk: String)

class KeyPairGeneratorTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "keypair",
        title = R.string.keypair_title,
        description = R.string.keypair_description,
        icon = Icons.Default.Key,
        category = ToolCategory.CRYPTOGRAPHY,
        keywords = R.string.keypair_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var type by rememberSaveable { mutableStateOf(KeyType.EC_P256) }
        var comment by rememberText()
        // Keys stay in memory only; they are not written to saved instance state.
        val job = rememberRetainedJob<KeyOutput>("keypair")
        val running = job.isRunning(type)
        val result = job.result(type)
        val savePublic = rememberFileSaver("application/x-pem-file")
        val savePrivate = rememberFileSaver("application/x-pem-file", secret = true)

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SelectField(
                label = stringResource(R.string.keypair_type),
                selected = type,
                options = KeyType.entries,
                // A key of the old type would sit under the new type's label.
                onSelect = { if (it != type) { type = it; job.clear() } },
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
                optionLabel = { it.label }
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                comment, { comment = it }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.keypair_ssh_comment)) }, placeholder = { Text("user@host") },
                singleLine = true, shape = MaterialTheme.shapes.medium
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val t = type
                    job.start(t) {
                        val pair = generateKeyPair(t)
                        KeyOutput(
                            pair,
                            toPem("PRIVATE KEY", pair.private.encoded),
                            toPem("PUBLIC KEY", pair.public.encoded),
                            toJwk(pair, includePrivate = false),
                            toJwk(pair, includePrivate = true)
                        )
                    }
                },
                enabled = !running,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.keypair_generate)) }
            Spacer(Modifier.height(16.dp))
            if (running) {
                Text(stringResource(R.string.keypair_generating), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            result?.onFailure {
                Text(stringResource(R.string.keypair_error, it.message.toString()), color = MaterialTheme.colorScheme.error)
            }?.onSuccess { r ->
                ResultSlab(
                    listOf(
                        stringResource(R.string.keypair_ssh_public) to sshPublicKeyLine(r.pair.public, comment),
                        stringResource(R.string.keypair_ssh_fingerprint) to sshFingerprint(r.pair.public)
                    )
                )
                Spacer(Modifier.height(16.dp))
                OutputPanel(r.publicPem, label = stringResource(R.string.keypair_public_pem))
                OutlinedButton(onClick = { savePublic("public_key.pem", r.publicPem.toByteArray()) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.keypair_save_public))
                }
                Spacer(Modifier.height(16.dp))
                OutputPanel(r.privatePem, label = stringResource(R.string.keypair_private_pem), sensitive = true)
                OutlinedButton(onClick = { savePrivate("private_key.pem", r.privatePem.toByteArray()) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.keypair_save_private))
                }
                Spacer(Modifier.height(16.dp))
                OutputPanel(r.publicJwk, label = stringResource(R.string.keypair_public_jwk))
                Spacer(Modifier.height(16.dp))
                OutputPanel(r.privateJwk, label = stringResource(R.string.keypair_private_jwk), sensitive = true)
            }
        }
    }
}
