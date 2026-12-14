package com.hitarashi.multibox.data.backup.format

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Streaming JVM/Android adapter over the `EC01` archive encryption format defined in
 * [BackupMultiplatformCrypto].
 */
object BackupCrypto {
    val ENC_MARKER = BackupMultiplatformCrypto.ENC_MARKER

    private const val SALT_BYTES = BackupMultiplatformCrypto.SALT_BYTES
    private const val IV_BYTES = BackupMultiplatformCrypto.IV_BYTES
    private const val KEY_BITS = BackupMultiplatformCrypto.KEY_BYTES * 8
    private const val GCM_TAG_BITS = BackupMultiplatformCrypto.GCM_TAG_BITS
    private const val PBKDF2_ITERATIONS = BackupMultiplatformCrypto.PBKDF2_ITERATIONS
    private const val MAX_HEADER_ITERATIONS = BackupMultiplatformCrypto.MAX_HEADER_ITERATIONS

    const val HEADER_BYTES_AFTER_MAGIC = BackupMultiplatformCrypto.HEADER_BYTES_AFTER_MAGIC

    private val secureRandom = SecureRandom()

    /**
     * Writes the encryption header to [raw] (which must already be positioned
     * right after the PXPL magic) and returns a stream that encrypts
     * everything written to it.
     */
    fun encryptingStream(raw: OutputStream, passphrase: String): OutputStream {
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)

        raw.write(ENC_MARKER)
        raw.write(salt)
        raw.write(iv)
        raw.write(ByteBuffer.allocate(4).putInt(PBKDF2_ITERATIONS).array())

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt, PBKDF2_ITERATIONS), GCMParameterSpec(GCM_TAG_BITS, iv))
        return CipherOutputStream(raw, cipher)
    }

    /**
     * Reads the encryption header from [raw] (which must already be positioned
     * right after the PXPL magic) and returns a stream that decrypts the rest.
     * GCM authentication failures surface when the stream is fully consumed.
     */
    fun decryptingStream(raw: InputStream, passphrase: String): InputStream {
        val marker = readFully(raw, ENC_MARKER.size)
        require(marker.contentEquals(ENC_MARKER)) { "Not an encrypted Multibox backup." }
        val salt = readFully(raw, SALT_BYTES)
        val iv = readFully(raw, IV_BYTES)
        val iterations = ByteBuffer.wrap(readFully(raw, 4)).int
        require(iterations in 1..MAX_HEADER_ITERATIONS) { "Corrupted encryption header." }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt, iterations), GCMParameterSpec(GCM_TAG_BITS, iv))
        return CipherInputStream(raw, cipher)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val key = factory.generateSecret(spec)
        spec.clearPassword()
        return SecretKeySpec(key.encoded, "AES")
    }

    private fun readFully(input: InputStream, count: Int): ByteArray {
        val buffer = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(buffer, offset, count - offset)
            if (read == -1) throw IllegalArgumentException("Encrypted backup header is truncated.")
            offset += read
        }
        return buffer
    }
}
