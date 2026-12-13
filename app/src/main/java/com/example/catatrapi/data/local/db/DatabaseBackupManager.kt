package com.example.catatrapi.data.local.db

import android.content.Context
import android.net.Uri
import com.example.catatrapi.data.local.security.DatabasePassphraseManager
import com.example.catatrapi.data.local.security.EncryptedBackupEnvelope
import com.example.catatrapi.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SQLiteDatabase

data class EncryptedBackupOutcome(
    val writtenBytes: Long,
    val schemaVersion: Int,
)

data class EncryptedRestoreOutcome(
    val schemaVersion: Int,
    val requiresAppRestart: Boolean = true,
)

/**
 * NFR-S5: Mengelola ekspor dan impor cadangan database terenkripsi SQLCipher atas tindakan
 * eksplisit pengguna melalui Storage Access Framework (SAF).
 *
 * Seluruh proses ekspor maupun impor tidak pernah menulis berkas SQLite plaintext ke disk:
 * database dire-enkripsi langsung menggunakan `sqlcipher_export` dengan kunci turunan
 * PBKDF2-HMAC-SHA256 dari frasa sandi pengguna dan dilindungi amplop HMAC-SHA256.
 */
@Singleton
class DatabaseBackupManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: CatatRapiDatabase,
    private val passphraseManager: DatabasePassphraseManager,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun exportEncryptedBackup(
        destinationUri: Uri,
        userPassphrase: String,
    ): EncryptedBackupOutcome = withContext(ioDispatcher) {
        EncryptedBackupEnvelope.validatePassphrase(userPassphrase)
        System.loadLibrary("sqlcipher")

        val dbFile = context.getDatabasePath(CatatRapiDatabase.NAME)
        if (!dbFile.exists()) {
            throw IOException("Database lokal belum tersedia untuk dicadangkan.")
        }

        // 1. Pastikan seluruh transaksi WAL telah dibilas ke berkas database utama
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
            cursor.moveToFirst()
        }

        val salt = EncryptedBackupEnvelope.generateSalt()
        val backupKeys = EncryptedBackupEnvelope.deriveKeys(userPassphrase, salt)
        val devicePassphrase = passphraseManager.getOrCreatePassphrase(context)

        val workDir = File(context.cacheDir, "backup_work").apply { mkdirs() }
        val tempSourceCopy = File(workDir, "source_snapshot_${System.nanoTime()}.db")
        val tempReencrypted = File(workDir, "backup_payload_${System.nanoTime()}.db")

        try {
            // Salin berkas database terenkripsi agar koneksi aktif Room tidak terganggu saat ATTACH
            dbFile.copyTo(tempSourceCopy, overwrite = true)
            if (tempReencrypted.exists()) tempReencrypted.delete()
            tempReencrypted.createNewFile()

            val schemaVersion = reencryptDatabase(
                sourceFile = tempSourceCopy,
                sourcePassphrase = devicePassphrase,
                targetFile = tempReencrypted,
                targetPassphrase = backupKeys.sqlCipherHexKeyBytes,
            )

            val outputStream = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IOException("Tidak dapat membuka berkas tujuan cadangan.")

            val totalBytes = outputStream.use { out ->
                EncryptedBackupEnvelope.writeEnvelope(
                    schemaVersion = schemaVersion,
                    salt = salt,
                    hmacKeyBytes = backupKeys.hmacKeyBytes,
                    encryptedPayloadFile = tempReencrypted,
                    destination = out,
                )
            }

            EncryptedBackupOutcome(
                writtenBytes = totalBytes,
                schemaVersion = schemaVersion,
            )
        } finally {
            backupKeys.sqlCipherHexKeyBytes.fill(0)
            backupKeys.hmacKeyBytes.fill(0)
            deleteQuietly(tempSourceCopy)
            deleteQuietly(tempReencrypted)
        }
    }

    suspend fun importEncryptedBackup(
        sourceUri: Uri,
        userPassphrase: String,
    ): EncryptedRestoreOutcome = withContext(ioDispatcher) {
        EncryptedBackupEnvelope.validatePassphrase(userPassphrase)
        System.loadLibrary("sqlcipher")

        val workDir = File(context.cacheDir, "restore_work").apply { mkdirs() }
        val tempImportPayload = File(workDir, "import_payload_${System.nanoTime()}.db")
        val tempDeviceEncrypted = File(workDir, "device_restored_${System.nanoTime()}.db")

        var backupKeyBytes: ByteArray? = null
        var hmacKeyBytes: ByteArray? = null

        try {
            val inputStream = context.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Tidak dapat membaca berkas cadangan yang dipilih.")

            val (header, keys) = inputStream.use { input ->
                EncryptedBackupEnvelope.extractAndVerifyEnvelope(
                    source = input,
                    passphrase = userPassphrase,
                    maxSupportedSchemaVersion = CatatRapiDatabase.VERSION,
                    payloadOutputFile = tempImportPayload,
                )
            }
            backupKeyBytes = keys.sqlCipherHexKeyBytes
            hmacKeyBytes = keys.hmacKeyBytes

            // 1. Validasi integritas SQLCipher & keberadaan tabel inti CatatRapi sebelum menyentuh DB aktif
            verifyBackupSqliteIntegrity(
                backupFile = tempImportPayload,
                backupPassphrase = keys.sqlCipherHexKeyBytes,
            )

            // 2. Re-enkripsi cadangan memakai kunci SQLCipher perangkat ini (Android Keystore)
            val devicePassphrase = passphraseManager.getOrCreatePassphrase(context)
            if (tempDeviceEncrypted.exists()) tempDeviceEncrypted.delete()
            tempDeviceEncrypted.createNewFile()

            val restoredSchemaVersion = reencryptDatabase(
                sourceFile = tempImportPayload,
                sourcePassphrase = keys.sqlCipherHexKeyBytes,
                targetFile = tempDeviceEncrypted,
                targetPassphrase = devicePassphrase,
            )

            // 3. Tutup Room dan tukar berkas database secara atomik dengan mekanisme rollback
            val liveDbFile = context.getDatabasePath(CatatRapiDatabase.NAME)
            val dbParentDir = liveDbFile.parentFile ?: context.filesDir
            val rollbackBackupFile = File(dbParentDir, "${CatatRapiDatabase.NAME}.restore.bak")

            DatabaseProvider.closeAndReset()

            File(dbParentDir, "${CatatRapiDatabase.NAME}-wal").delete()
            File(dbParentDir, "${CatatRapiDatabase.NAME}-shm").delete()
            File(dbParentDir, "${CatatRapiDatabase.NAME}-journal").delete()
            if (rollbackBackupFile.exists()) rollbackBackupFile.delete()

            val hadExistingDb = liveDbFile.exists()
            if (hadExistingDb) {
                check(liveDbFile.renameTo(rollbackBackupFile)) {
                    "Gagal menyiapkan cadangan rollback database lokal."
                }
            }

            val movedSuccessfully = try {
                tempDeviceEncrypted.copyTo(liveDbFile, overwrite = true)
                true
            } catch (e: Exception) {
                if (hadExistingDb && rollbackBackupFile.exists()) {
                    liveDbFile.delete()
                    rollbackBackupFile.renameTo(liveDbFile)
                }
                throw IOException("Gagal menulis database hasil pemulihan.", e)
            }

            if (movedSuccessfully && rollbackBackupFile.exists()) {
                rollbackBackupFile.delete()
            }

            EncryptedRestoreOutcome(
                schemaVersion = minOf(header.schemaVersion, restoredSchemaVersion).coerceAtLeast(1),
                requiresAppRestart = true,
            )
        } finally {
            backupKeyBytes?.fill(0)
            hmacKeyBytes?.fill(0)
            deleteQuietly(tempImportPayload)
            deleteQuietly(tempDeviceEncrypted)
        }
    }

    private fun reencryptDatabase(
        sourceFile: File,
        sourcePassphrase: ByteArray,
        targetFile: File,
        targetPassphrase: ByteArray,
    ): Int {
        val sourceDb = SQLiteDatabase.openDatabase(
            sourceFile.absolutePath,
            sourcePassphrase,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
            null,
        )
        return try {
            sourceDb.disableWriteAheadLogging()
            val userVersion = sourceDb.version
            val targetKeyString = DatabasePassphraseManager.passphraseToSqlKeyString(targetPassphrase)
            val escapedPath = targetFile.absolutePath.replace("'", "''")
            val escapedKey = targetKeyString.replace("'", "''")
            sourceDb.execSQL("ATTACH DATABASE '$escapedPath' AS target_db KEY '$escapedKey'")
            sourceDb.rawQuery("SELECT sqlcipher_export('target_db')", null).use { cursor ->
                cursor.moveToFirst()
            }
            sourceDb.execSQL("PRAGMA target_db.user_version = $userVersion")
            sourceDb.execSQL("DETACH DATABASE target_db")
            userVersion
        } finally {
            sourceDb.close()
        }
    }

    private fun verifyBackupSqliteIntegrity(
        backupFile: File,
        backupPassphrase: ByteArray,
    ) {
        val db = SQLiteDatabase.openDatabase(
            backupFile.absolutePath,
            backupPassphrase,
            null,
            SQLiteDatabase.OPEN_READONLY,
            null,
        )
        try {
            val integrityOk = db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
            }
            if (!integrityOk) {
                throw IllegalArgumentException("Integritas database cadangan tidak valid.")
            }
            val hasWalletsTable = db.rawQuery(
                "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'wallets'",
                null,
            ).use { cursor ->
                cursor.moveToFirst() && cursor.getInt(0) == 1
            }
            if (!hasWalletsTable) {
                throw IllegalArgumentException("Struktur tabel CatatRapi tidak ditemukan pada berkas cadangan.")
            }
        } finally {
            db.close()
        }
    }

    private fun deleteQuietly(file: File) {
        runCatching {
            if (file.exists()) file.delete()
            File("${file.absolutePath}-wal").delete()
            File("${file.absolutePath}-shm").delete()
            File("${file.absolutePath}-journal").delete()
        }
    }

    companion object {
        const val BACKUP_MIME_TYPE = "application/octet-stream"
        private val FILE_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.ROOT)

        fun suggestedBackupFileName(
            nowMillis: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): String {
            val stamp = FILE_TIME_FMT.format(Instant.ofEpochMilli(nowMillis).atZone(zoneId))
            return "CatatRapi_Backup_${stamp}.catatrapi"
        }
    }
}
