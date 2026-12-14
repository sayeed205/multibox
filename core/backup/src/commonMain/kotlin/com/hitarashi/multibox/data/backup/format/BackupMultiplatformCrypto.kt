package com.hitarashi.multibox.data.backup.format

import dev.whyoleg.cryptography.BinarySize.Companion.bits
import dev.whyoleg.cryptography.BinarySize.Companion.bytes
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.random.CryptographyRandom

/** Thrown when an encrypted backup is opened without providing a passphrase. */
class BackupEncryptedException :
    Exception("This backup is encrypted and requires a password.")

/** Thrown when decryption fails, which almost always means a wrong passphrase. */
class BackupWrongPassphraseException :
    Exception("Incorrect password, or the backup file is corrupted.")

/**
 * Passphrase-based encryption for `.pxpl` archives (`EC01` layout):
 * `PXPL` magic, then [ENC_MARKER] (`EC01`), a 16-byte random salt, a 12-byte random GCM IV,
 * a 4-byte big-endian PBKDF2 iteration count, and finally the AES-256-GCM ciphertext of the
 * v3 ZIP archive body.
 *
 * Implemented using `cryptography-kotlin` so every KMP target shares the exact same container
 * format and key derivation (`PBKDF2-HMAC-SHA256` + `AES-256-GCM` with 128-bit tag).
 */
@OptIn(DelicateCryptographyApi::class)
object BackupMultiplatformCrypto {
    val ENC_MARKER = byteArrayOf('E'.code.toByte(), 'C'.code.toByte(), '0'.code.toByte(), '1'.code.toByte())

    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val KEY_BYTES = 32
    const val GCM_TAG_BITS = 128
    const val PBKDF2_ITERATIONS = 210_000
    const val MAX_HEADER_ITERATIONS = 5_000_000

    const val HEADER_BYTES_AFTER_MAGIC = 4 + SALT_BYTES + IV_BYTES + 4

    fun encryptBody(plaintextZip: ByteArray, passphrase: String): ByteArray {
        val salt = CryptographyRandom.nextBytes(SALT_BYTES)
        val iv = CryptographyRandom.nextBytes(IV_BYTES)
        val keyBytes = deriveRawKey(passphrase, salt, PBKDF2_ITERATIONS)

        val provider = CryptographyProvider.Default
        val aesGcm = provider.get(AES.GCM)
        val key = aesGcm.keyDecoder().decodeFromByteArrayBlocking(AES.Key.Format.RAW, keyBytes)
        val cipher = key.cipher(tagSize = GCM_TAG_BITS.bits)
        val ciphertext = cipher.encryptWithIvBlocking(iv, plaintextZip)

        val header = ByteArray(HEADER_BYTES_AFTER_MAGIC + ciphertext.size)
        ENC_MARKER.copyInto(header, 0)
        salt.copyInto(header, 4)
        iv.copyInto(header, 4 + SALT_BYTES)
        writeIntBigEndian(PBKDF2_ITERATIONS, header, 4 + SALT_BYTES + IV_BYTES)
        ciphertext.copyInto(header, HEADER_BYTES_AFTER_MAGIC)
        return header
    }

    fun decryptBody(bodyAfterMagic: ByteArray, passphrase: String): ByteArray {
        require(bodyAfterMagic.size >= HEADER_BYTES_AFTER_MAGIC) { "Corrupted encryption header." }
        val marker = bodyAfterMagic.copyOfRange(0, ENC_MARKER.size)
        require(marker.contentEquals(ENC_MARKER)) { "Not an encrypted Multibox backup." }
        val salt = bodyAfterMagic.copyOfRange(4, 4 + SALT_BYTES)
        val iv = bodyAfterMagic.copyOfRange(4 + SALT_BYTES, 4 + SALT_BYTES + IV_BYTES)
        val iterations = readIntBigEndian(bodyAfterMagic, 4 + SALT_BYTES + IV_BYTES)
        require(iterations in 1..MAX_HEADER_ITERATIONS) { "Corrupted encryption header." }

        val ciphertext = bodyAfterMagic.copyOfRange(HEADER_BYTES_AFTER_MAGIC, bodyAfterMagic.size)
        val keyBytes = deriveRawKey(passphrase, salt, iterations)

        val provider = CryptographyProvider.Default
        val aesGcm = provider.get(AES.GCM)
        val key = aesGcm.keyDecoder().decodeFromByteArrayBlocking(AES.Key.Format.RAW, keyBytes)
        val cipher = key.cipher(tagSize = GCM_TAG_BITS.bits)
        return try {
            cipher.decryptWithIvBlocking(iv, ciphertext)
        } catch (t: Throwable) {
            throw BackupWrongPassphraseException()
        }
    }

    private fun deriveRawKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val pbkdf2 = CryptographyProvider.Default.get(PBKDF2)
        val derivation = pbkdf2.secretDerivation(
            digest = SHA256,
            iterations = iterations,
            outputSize = KEY_BYTES.bytes,
            salt = salt
        )
        return derivation.deriveSecretToByteArrayBlocking(passphrase.encodeToByteArray())
    }

    private fun writeIntBigEndian(value: Int, dst: ByteArray, offset: Int) {
        dst[offset] = ((value ushr 24) and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 3] = (value and 0xFF).toByte()
    }

    private fun readIntBigEndian(src: ByteArray, offset: Int): Int =
        ((src[offset].toInt() and 0xFF) shl 24) or
            ((src[offset + 1].toInt() and 0xFF) shl 16) or
            ((src[offset + 2].toInt() and 0xFF) shl 8) or
            (src[offset + 3].toInt() and 0xFF)
}
