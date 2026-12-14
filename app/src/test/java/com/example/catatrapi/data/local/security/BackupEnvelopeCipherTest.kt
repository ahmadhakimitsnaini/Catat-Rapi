package com.example.catatrapi.data.local.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupEnvelopeCipherTest {

    @Test
    fun `encrypt and decrypt roundtrip preserves payload bytes`() {
        val payload = """{"schemaVersion":6,"tables":{"wallets":[{"id":1,"name":"BCA"}]}}"""
            .toByteArray(Charsets.UTF_8)
        val passphrase = "frasa-sandi-kuat-2026"

        val encrypted = BackupEnvelopeCipher.encrypt(payload, passphrase)
        assertFalse(encrypted.contentEquals(payload))

        val decrypted = BackupEnvelopeCipher.decrypt(encrypted, passphrase)
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `decrypt fails with wrong passphrase`() {
        val payload = "rahasia-keuangan".toByteArray(Charsets.UTF_8)
        val encrypted = BackupEnvelopeCipher.encrypt(payload, "sandi-benar-123")

        assertThrows(IllegalArgumentException::class.java) {
            BackupEnvelopeCipher.decrypt(encrypted, "sandi-salah-123")
        }
    }

    @Test
    fun `decrypt fails when ciphertext is tampered`() {
        val payload = "data-penting-catat-rapi".toByteArray(Charsets.UTF_8)
        val encrypted = BackupEnvelopeCipher.encrypt(payload, "sandi-benar-123")
        encrypted[encrypted.lastIndex] = (encrypted[encrypted.lastIndex].toInt() xor 0xFF).toByte()

        assertThrows(IllegalArgumentException::class.java) {
            BackupEnvelopeCipher.decrypt(encrypted, "sandi-benar-123")
        }
    }

    @Test
    fun `decrypt rejects non-catatrapi files`() {
        val invalidBytes = "NOT_A_BACKUP_FILE_WITH_RANDOM_BYTES_12345678901234567890".toByteArray()

        assertThrows(IllegalArgumentException::class.java) {
            BackupEnvelopeCipher.decrypt(invalidBytes, "sandi-benar-123")
        }
    }

    @Test
    fun `encrypt rejects passphrase shorter than minimum length`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupEnvelopeCipher.encrypt("abc".toByteArray(), "1234567")
        }
    }
}
