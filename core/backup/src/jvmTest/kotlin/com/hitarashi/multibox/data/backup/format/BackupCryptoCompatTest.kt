package com.hitarashi.multibox.data.backup.format

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class BackupCryptoCompatTest {

    @Test
    fun `cryptography-kotlin encrypt and decrypt roundtrip and interoperate with JVM Cipher streams`() {
        val sample = "Hello Multibox Backup Archive Payload!".repeat(50).encodeToByteArray()
        val passphrase = "correct-horse-battery-staple"

        // KMP -> KMP
        val encryptedKmp = BackupMultiplatformCrypto.encryptBody(sample, passphrase)
        assertArrayEquals(sample, BackupMultiplatformCrypto.decryptBody(encryptedKmp, passphrase))

        // KMP -> JVM stream decrypt
        val streamDecrypted = BackupCrypto.decryptingStream(ByteArrayInputStream(encryptedKmp), passphrase).use {
            it.readBytes()
        }
        assertArrayEquals(sample, streamDecrypted)

        // JVM stream encrypt -> KMP decrypt
        val jvmOut = ByteArrayOutputStream()
        BackupCrypto.encryptingStream(jvmOut, passphrase).use { it.write(sample) }
        val decryptedFromJvm = BackupMultiplatformCrypto.decryptBody(jvmOut.toByteArray(), passphrase)
        assertArrayEquals(sample, decryptedFromJvm)

        // Wrong passphrase throws BackupWrongPassphraseException
        assertThrows(BackupWrongPassphraseException::class.java) {
            BackupMultiplatformCrypto.decryptBody(encryptedKmp, "wrong-password")
        }
    }
}
