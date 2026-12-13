package com.example.catatrapi.data.local.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedBackupEnvelopeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeAndExtractEnvelope_roundTripsPayloadAndSchemaVersion() {
        val originalPayload = ByteArray(4096) { idx -> ((idx * 37) and 0xFF).toByte() }
        val payloadIn = tempFolder.newFile("payload_in.db").apply { writeBytes(originalPayload) }
        val payloadOut = File(tempFolder.root, "payload_out.db")

        val salt = EncryptedBackupEnvelope.generateSalt()
        val keys = EncryptedBackupEnvelope.deriveKeys("frasa-sandi-kuat-123", salt)
        assertEquals(64, keys.sqlCipherHexKeyBytes.size)
        assertEquals(32, keys.hmacKeyBytes.size)

        val envelopeOut = ByteArrayOutputStream()
        val written = EncryptedBackupEnvelope.writeEnvelope(
            schemaVersion = 6,
            salt = salt,
            hmacKeyBytes = keys.hmacKeyBytes,
            encryptedPayloadFile = payloadIn,
            destination = envelopeOut,
        )
        assertEquals((8 + 1 + 4 + 16 + 32 + originalPayload.size).toLong(), written)

        val (header, extractedKeys) = EncryptedBackupEnvelope.extractAndVerifyEnvelope(
            source = ByteArrayInputStream(envelopeOut.toByteArray()),
            passphrase = "frasa-sandi-kuat-123",
            maxSupportedSchemaVersion = 6,
            payloadOutputFile = payloadOut,
        )

        assertEquals(EncryptedBackupEnvelope.FORMAT_VERSION, header.formatVersion)
        assertEquals(6, header.schemaVersion)
        assertArrayEquals(keys.sqlCipherHexKeyBytes, extractedKeys.sqlCipherHexKeyBytes)
        assertArrayEquals(originalPayload, payloadOut.readBytes())
    }

    @Test
    fun extractEnvelope_rejectsWrongPassphraseAndDeletesTempPayload() {
        val payloadIn = tempFolder.newFile("payload_wrong_pw.db").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
        val payloadOut = File(tempFolder.root, "out_wrong_pw.db")

        val salt = EncryptedBackupEnvelope.generateSalt()
        val keys = EncryptedBackupEnvelope.deriveKeys("sandi-benar-99", salt)
        val envelopeBytes = ByteArrayOutputStream().also { out ->
            EncryptedBackupEnvelope.writeEnvelope(6, salt, keys.hmacKeyBytes, payloadIn, out)
        }.toByteArray()

        try {
            EncryptedBackupEnvelope.extractAndVerifyEnvelope(
                source = ByteArrayInputStream(envelopeBytes),
                passphrase = "sandi-salah-00",
                maxSupportedSchemaVersion = 6,
                payloadOutputFile = payloadOut,
            )
            fail("Seharusnya menolak frasa sandi yang salah.")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Frasa sandi salah", ignoreCase = true))
        }
        assertFalse("Payload sementara harus dihapus saat verifikasi gagal.", payloadOut.exists())
    }

    @Test
    fun extractEnvelope_rejectsTamperedPayload() {
        val payloadIn = tempFolder.newFile("payload_tamper.db").apply { writeBytes(ByteArray(256) { it.toByte() }) }
        val payloadOut = File(tempFolder.root, "out_tamper.db")

        val salt = EncryptedBackupEnvelope.generateSalt()
        val keys = EncryptedBackupEnvelope.deriveKeys("sandi-aman-77", salt)
        val envelopeBytes = ByteArrayOutputStream().also { out ->
            EncryptedBackupEnvelope.writeEnvelope(6, salt, keys.hmacKeyBytes, payloadIn, out)
        }.toByteArray()

        // Ubah 1 bit pada payload
        envelopeBytes[envelopeBytes.lastIndex] = (envelopeBytes.last().toInt() xor 0xFF).toByte()

        try {
            EncryptedBackupEnvelope.extractAndVerifyEnvelope(
                source = ByteArrayInputStream(envelopeBytes),
                passphrase = "sandi-aman-77",
                maxSupportedSchemaVersion = 6,
                payloadOutputFile = payloadOut,
            )
            fail("Seharusnya menolak berkas yang dimodifikasi.")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("rusak", ignoreCase = true))
        }
        assertFalse(payloadOut.exists())
    }

    @Test
    fun extractEnvelope_rejectsInvalidMagicAndUnsupportedSchemaVersion() {
        val payloadOut = File(tempFolder.root, "out_invalid.db")

        try {
            EncryptedBackupEnvelope.extractAndVerifyEnvelope(
                source = ByteArrayInputStream("NOT_A_BACKUP_FILE".toByteArray()),
                passphrase = "sandi-aman-77",
                maxSupportedSchemaVersion = 6,
                payloadOutputFile = payloadOut,
            )
            fail("Seharusnya menolak berkas non-CatatRapi.")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("bukan cadangan", ignoreCase = true))
        }

        val payloadIn = tempFolder.newFile("payload_future.db").apply { writeBytes(byteArrayOf(9, 8, 7)) }
        val salt = EncryptedBackupEnvelope.generateSalt()
        val keys = EncryptedBackupEnvelope.deriveKeys("sandi-aman-77", salt)
        val futureEnvelope = ByteArrayOutputStream().also { out ->
            EncryptedBackupEnvelope.writeEnvelope(99, salt, keys.hmacKeyBytes, payloadIn, out)
        }.toByteArray()

        try {
            EncryptedBackupEnvelope.extractAndVerifyEnvelope(
                source = ByteArrayInputStream(futureEnvelope),
                passphrase = "sandi-aman-77",
                maxSupportedSchemaVersion = 6,
                payloadOutputFile = payloadOut,
            )
            fail("Seharusnya menolak versi skema lebih baru dari aplikasi.")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("v99"))
        }
    }

    @Test
    fun validatePassphrase_rejectsTooShortPassphrase() {
        try {
            EncryptedBackupEnvelope.validatePassphrase("12345")
            fail("Frasa sandi kurang dari 6 karakter harus ditolak.")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("6"))
        }
    }
}
