package com.example.catatrapi.data.local.security

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class DerivedBackupKeys(
    val sqlCipherHexKeyBytes: ByteArray,
    val hmacKeyBytes: ByteArray,
)

data class ParsedBackupHeader(
    val formatVersion: Int,
    val schemaVersion: Int,
    val salt: ByteArray,
    val expectedHmac: ByteArray,
)

/**
 * NFR-S5: Format amplop biner terautentikasi untuk berkas cadangan database terenkripsi CatatRapi.
 *
 * Struktur berkas:
 * - [0..7]   Magic bytes ASCII: "CRBK0001"
 * - [8]      Format version (1 byte = 1)
 * - [9..12]  Room schemaVersion (4-byte big-endian Int)
 * - [13..28] PBKDF2 random salt (16 bytes)
 * - [29..60] HMAC-SHA256 atas (header[0..28] || payload SQLCipher) (32 bytes)
 * - [61..]   Payload berkas database SQLCipher yang dienkripsi dengan kunci turunan frasa sandi
 */
object EncryptedBackupEnvelope {

    private val MAGIC_BYTES: ByteArray = "CRBK0001".toByteArray(Charsets.US_ASCII)
    const val FORMAT_VERSION: Int = 1
    const val SALT_LENGTH: Int = 16
    const val HMAC_LENGTH: Int = 32
    const val MIN_PASSPHRASE_LENGTH: Int = 6
    const val PBKDF2_ITERATIONS: Int = 120_000
    private const val DERIVED_KEY_BITS: Int = 512 // 32B SQLCipher seed + 32B HMAC key
    private const val IO_BUFFER_SIZE: Int = 16 * 1024
    private val HEX_CHARS = "0123456789abcdef".toByteArray(Charsets.US_ASCII)

    fun generateSalt(): ByteArray = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }

    fun validatePassphrase(passphrase: String) {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Frasa sandi minimal $MIN_PASSPHRASE_LENGTH karakter."
        }
    }

    fun deriveKeys(passphrase: String, salt: ByteArray): DerivedBackupKeys {
        validatePassphrase(passphrase)
        require(salt.size == SALT_LENGTH) { "Salt cadangan tidak valid." }

        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, DERIVED_KEY_BITS)
        val derived = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }

        val sqlSeed = derived.copyOfRange(0, 32)
        val hmacKey = derived.copyOfRange(32, 64)
        val sqlHexBytes = toLowerHexAsciiBytes(sqlSeed)
        sqlSeed.fill(0)
        derived.fill(0)

        return DerivedBackupKeys(
            sqlCipherHexKeyBytes = sqlHexBytes,
            hmacKeyBytes = hmacKey,
        )
    }

    fun writeEnvelope(
        schemaVersion: Int,
        salt: ByteArray,
        hmacKeyBytes: ByteArray,
        encryptedPayloadFile: File,
        destination: OutputStream,
    ): Long {
        require(schemaVersion > 0) { "Versi skema database tidak valid." }
        require(salt.size == SALT_LENGTH) { "Panjang salt tidak valid." }
        require(encryptedPayloadFile.exists() && encryptedPayloadFile.length() > 0L) {
            "Payload cadangan database kosong."
        }

        val headerPrefix = buildHeaderPrefix(schemaVersion, salt)
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
            update(headerPrefix)
        }
        val buffer = ByteArray(IO_BUFFER_SIZE)
        FileInputStream(encryptedPayloadFile).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                mac.update(buffer, 0, read)
            }
        }
        val hmac = mac.doFinal()

        val bufferedOut = BufferedOutputStream(destination, IO_BUFFER_SIZE)
        bufferedOut.write(headerPrefix)
        bufferedOut.write(hmac)

        var payloadBytes = 0L
        FileInputStream(encryptedPayloadFile).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                bufferedOut.write(buffer, 0, read)
                payloadBytes += read
            }
        }
        bufferedOut.flush()
        return headerPrefix.size + hmac.size + payloadBytes
    }

    /**
     * Membaca berkas cadangan dari [source], memverifikasi header, versi skema, dan HMAC-SHA256
     * menggunakan [passphrase], lalu menulis payload SQLCipher terenkripsi ke [payloadOutputFile].
     */
    fun extractAndVerifyEnvelope(
        source: InputStream,
        passphrase: String,
        maxSupportedSchemaVersion: Int,
        payloadOutputFile: File,
    ): Pair<ParsedBackupHeader, DerivedBackupKeys> {
        validatePassphrase(passphrase)

        val dataIn = DataInputStream(BufferedInputStream(source, IO_BUFFER_SIZE))
        val magic = ByteArray(MAGIC_BYTES.size)
        try {
            dataIn.readFully(magic)
        } catch (_: EOFException) {
            throw IllegalArgumentException("Berkas cadangan kosong atau bukan format CatatRapi.")
        }
        if (!magic.contentEquals(MAGIC_BYTES)) {
            throw IllegalArgumentException("Berkas yang dipilih bukan cadangan terenkripsi CatatRapi.")
        }

        val formatVersion = dataIn.readUnsignedByte()
        if (formatVersion != FORMAT_VERSION) {
            throw IllegalArgumentException("Versi format cadangan ($formatVersion) tidak didukung.")
        }

        val schemaVersion = dataIn.readInt()
        if (schemaVersion <= 0 || schemaVersion > maxSupportedSchemaVersion) {
            throw IllegalArgumentException(
                "Versi skema cadangan (v$schemaVersion) tidak kompatibel dengan aplikasi ini (maksimal v$maxSupportedSchemaVersion)."
            )
        }

        val salt = ByteArray(SALT_LENGTH)
        val expectedHmac = ByteArray(HMAC_LENGTH)
        try {
            dataIn.readFully(salt)
            dataIn.readFully(expectedHmac)
        } catch (_: EOFException) {
            throw IllegalArgumentException("Header berkas cadangan tidak lengkap atau rusak.")
        }

        val keys = deriveKeys(passphrase, salt)
        val headerPrefix = buildHeaderPrefix(schemaVersion, salt)
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(keys.hmacKeyBytes, "HmacSHA256"))
            update(headerPrefix)
        }

        var payloadBytes = 0L
        val buffer = ByteArray(IO_BUFFER_SIZE)
        FileOutputStream(payloadOutputFile).use { out ->
            while (true) {
                val read = dataIn.read(buffer)
                if (read <= 0) break
                mac.update(buffer, 0, read)
                out.write(buffer, 0, read)
                payloadBytes += read
            }
            out.flush()
        }

        if (payloadBytes <= 0L) {
            payloadOutputFile.delete()
            throw IllegalArgumentException("Payload berkas cadangan kosong.")
        }

        val actualHmac = mac.doFinal()
        if (!MessageDigest.isEqual(expectedHmac, actualHmac)) {
            payloadOutputFile.delete()
            throw IllegalArgumentException("Frasa sandi salah atau berkas cadangan telah rusak.")
        }

        val header = ParsedBackupHeader(
            formatVersion = formatVersion,
            schemaVersion = schemaVersion,
            salt = salt,
            expectedHmac = expectedHmac,
        )
        return header to keys
    }

    private fun buildHeaderPrefix(schemaVersion: Int, salt: ByteArray): ByteArray {
        val out = ByteArray(MAGIC_BYTES.size + 1 + 4 + SALT_LENGTH)
        System.arraycopy(MAGIC_BYTES, 0, out, 0, MAGIC_BYTES.size)
        out[8] = FORMAT_VERSION.toByte()
        out[9] = (schemaVersion ushr 24).toByte()
        out[10] = (schemaVersion ushr 16).toByte()
        out[11] = (schemaVersion ushr 8).toByte()
        out[12] = schemaVersion.toByte()
        System.arraycopy(salt, 0, out, 13, SALT_LENGTH)
        return out
    }

    private fun toLowerHexAsciiBytes(input: ByteArray): ByteArray {
        val out = ByteArray(input.size * 2)
        for (i in input.indices) {
            val v = input[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return out
    }
}
