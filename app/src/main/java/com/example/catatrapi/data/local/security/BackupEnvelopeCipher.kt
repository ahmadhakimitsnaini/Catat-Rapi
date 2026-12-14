package com.example.catatrapi.data.local.security

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * NFR-S5: Enkripsi amplop (envelope encryption) portabel untuk cadangan database lokal CatatRapi.
 *
 * Format biner berkas `.crbak`:
 * - 8 byte  : Magic header `"CRBK0001"`
 * - 16 byte : Salt acak (PBKDF2WithHmacSHA256, 120.000 iterasi -> kunci 256-bit)
 * - 12 byte : IV acak untuk AES-256-GCM
 * - N byte  : Ciphertext + 128-bit GCM authentication tag
 */
object BackupEnvelopeCipher {

    private val MAGIC_HEADER: ByteArray = "CRBK0001".toByteArray(Charsets.US_ASCII)
    private const val SALT_SIZE_BYTES = 16
    private const val IV_SIZE_BYTES = 12
    private const val KEY_SIZE_BITS = 256
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    const val MIN_PASSPHRASE_LENGTH = 8

    fun encrypt(plainBytes: ByteArray, passphrase: String): ByteArray {
        validatePassphrase(passphrase)
        val secureRandom = SecureRandom()
        val salt = ByteArray(SALT_SIZE_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_SIZE_BYTES).also(secureRandom::nextBytes)

        val secretKey = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        return ByteBuffer.allocate(MAGIC_HEADER.size + salt.size + iv.size + cipherBytes.size)
            .put(MAGIC_HEADER)
            .put(salt)
            .put(iv)
            .put(cipherBytes)
            .array()
    }

    fun decrypt(envelopeBytes: ByteArray, passphrase: String): ByteArray {
        if (passphrase.isEmpty()) {
            throw IllegalArgumentException("Frasa sandi wajib diisi untuk membuka cadangan.")
        }
        val minSize = MAGIC_HEADER.size + SALT_SIZE_BYTES + IV_SIZE_BYTES + (GCM_TAG_LENGTH_BITS / 8)
        if (envelopeBytes.size < minSize) {
            throw IllegalArgumentException("Format berkas cadangan tidak valid atau terpotong.")
        }

        val buffer = ByteBuffer.wrap(envelopeBytes)
        val header = ByteArray(MAGIC_HEADER.size).also(buffer::get)
        if (!header.contentEquals(MAGIC_HEADER)) {
            throw IllegalArgumentException("Berkas yang dipilih bukan cadangan terenkripsi CatatRapi.")
        }

        val salt = ByteArray(SALT_SIZE_BYTES).also(buffer::get)
        val iv = ByteArray(IV_SIZE_BYTES).also(buffer::get)
        val cipherBytes = ByteArray(buffer.remaining()).also(buffer::get)

        val secretKey = deriveKey(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.doFinal(cipherBytes)
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("Frasa sandi salah atau berkas cadangan rusak.", e)
        }
    }

    fun validatePassphrase(passphrase: String) {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Frasa sandi minimal $MIN_PASSPHRASE_LENGTH karakter."
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_SIZE_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
