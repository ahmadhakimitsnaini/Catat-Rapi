package com.example.catatrapi.data.local.security

import android.content.Context
import java.io.File
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NFR-S2: Mengelola kunci (passphrase) 32-byte untuk SQLCipher yang dienkripsi menggunakan Android Keystore ([CryptoCipher])
 * dan disimpan di `noBackupFilesDir` agar tidak pernah ikut tercadangkan ke cloud.
 */
@Singleton
class DatabasePassphraseManager @Inject constructor(
    private val cryptoCipher: CryptoCipher,
) {

    fun getOrCreatePassphrase(context: Context): ByteArray =
        getOrCreatePassphraseInDir(context.noBackupFilesDir)

    @Synchronized
    internal fun getOrCreatePassphraseInDir(directory: File): ByteArray {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val keyFile = File(directory, KEY_FILE_NAME)
        if (keyFile.exists()) {
            val encoded = runCatching { keyFile.readText(Charsets.UTF_8).trim() }.getOrNull()
            val decrypted = encoded?.let { cryptoCipher.decryptBytesOrNull(it) }
            if (decrypted != null && isValidPassphraseBytes(decrypted)) {
                return decrypted
            }
        }

        val randomSeed = ByteArray(RANDOM_SEED_BYTES).also { bytes ->
            SecureRandom().nextBytes(bytes)
        }
        // Gunakan 64-byte ASCII Hex (256-bit entropy) agar bebas byte 0x00 dan identik antara ATTACH KEY & SupportOpenHelperFactory
        val generated = randomSeed.toLowerHexAsciiBytes()
        val encrypted = cryptoCipher.encryptBytes(generated)
        keyFile.writeText(encrypted, Charsets.UTF_8)
        return generated
    }

    private fun isValidPassphraseBytes(bytes: ByteArray): Boolean =
        bytes.size == PASSPHRASE_LENGTH_BYTES || bytes.size == LEGACY_RAW_PASSPHRASE_LENGTH_BYTES

    companion object {
        const val KEY_FILE_NAME = "catatrapi_sqlcipher_key.enc"
        const val RANDOM_SEED_BYTES = 32
        const val PASSPHRASE_LENGTH_BYTES = 64
        const val LEGACY_RAW_PASSPHRASE_LENGTH_BYTES = 32
        private val HEX_CHARS = "0123456789abcdef".toByteArray(Charsets.US_ASCII)

        fun passphraseToSqlKeyString(passphrase: ByteArray): String =
            String(passphrase, Charsets.UTF_8)

        private fun ByteArray.toLowerHexAsciiBytes(): ByteArray {
            val out = ByteArray(size * 2)
            for (i in indices) {
                val v = this[i].toInt() and 0xFF
                out[i * 2] = HEX_CHARS[v ushr 4]
                out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return out
        }
    }
}
