package dev.clydevibe.term

import java.io.InputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Authenticated passphrase-protected task metadata for user-selected document providers. */
internal object EncryptedTaskMetadata {
    private const val PREFIX = "CV_TASK_METADATA_1."
    private const val ITERATIONS = 600_000
    const val MAX_ENVELOPE = 360_000

    private fun key(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try { SecretKeySpec(bytes, "AES") } finally { bytes.fill(0) }
        } finally { spec.clearPassword() }
    }

    fun seal(payload: String, password: CharArray): String? = runCatching {
        require(password.size in 16..256 && PortableTaskMetadata.decode(payload) != null)
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(PREFIX.toByteArray(Charsets.US_ASCII))
        val plain = payload.toByteArray(Charsets.UTF_8)
        val encrypted = try { cipher.doFinal(plain) } finally { plain.fill(0) }
        (PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(salt + iv + encrypted))
            .also { require(it.length <= MAX_ENVELOPE) }
    }.getOrNull()

    fun open(envelope: String, password: CharArray): List<PortableTaskMetadata.Row>? = runCatching {
        require(password.size in 16..256 && envelope.length <= MAX_ENVELOPE && envelope.startsWith(PREFIX))
        val encoded = envelope.removePrefix(PREFIX)
        require(encoded.matches(Regex("[A-Za-z0-9_-]+")))
        val bytes = Base64.getUrlDecoder().decode(encoded)
        require(bytes.size in 45..PortableTaskMetadata.MAX_BYTES + 44)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, bytes.copyOfRange(0, 16)), GCMParameterSpec(128, bytes.copyOfRange(16, 28)))
        cipher.updateAAD(PREFIX.toByteArray(Charsets.US_ASCII))
        val plain = cipher.doFinal(bytes.copyOfRange(28, bytes.size))
        try { PortableTaskMetadata.read(plain.inputStream()) ?: error("Invalid task metadata") }
        finally { plain.fill(0) }
    }.getOrNull()

    fun readEnvelope(source: InputStream): String? = runCatching {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            require(count > 0 && output.size() + count <= MAX_ENVELOPE)
            output.write(buffer, 0, count)
        }
        val bytes = output.toByteArray()
        require(bytes.all { it.toInt() in 32..126 })
        String(bytes, Charsets.US_ASCII).takeIf { it.startsWith(PREFIX) } ?: error("Format")
    }.getOrNull()
}
