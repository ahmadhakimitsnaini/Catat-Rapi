package com.example.catatrapi

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.catatrapi.data.local.db.DatabaseEncryptionMigrator
import com.example.catatrapi.data.local.security.DatabasePassphraseManager
import com.example.catatrapi.data.local.security.KeystoreCryptoManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NFR-S2: Pengujian instrumentasi migrasi database SQLite plaintext menjadi SQLCipher terenkripsi.
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {

    @Test
    fun migrateIfPlaintext_encryptsDatabaseAndPreservesDataWithSqlCipher() {
        System.loadLibrary("sqlcipher")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "catatrapi_sqlcipher_encrypt_test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        try {
            // 1. Buat database SQLite plaintext dengan data dompet
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { plainDb ->
                plainDb.version = 3
                plainDb.execSQL(
                    "CREATE TABLE wallets (" +
                            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "name TEXT NOT NULL, " +
                            "balance TEXT NOT NULL)"
                )
                plainDb.execSQL("INSERT INTO wallets (name, balance) VALUES ('BCA Terenkripsi', '7500000')")
            }

            assertTrue(DatabaseEncryptionMigrator.isPlaintextSqliteFile(dbFile))

            // 2. Migrasikan ke SQLCipher menggunakan passphrase 64-byte ASCII Hex
            val passphraseManager = DatabasePassphraseManager(KeystoreCryptoManager())
            val passphrase = passphraseManager.getOrCreatePassphrase(context)
            DatabaseEncryptionMigrator.migrateIfPlaintext(context, dbName, passphrase)

            assertFalse(DatabaseEncryptionMigrator.isPlaintextSqliteFile(dbFile))

            // 3. Buka berkas hasil migrasi menggunakan SQLCipher dengan byte[] passphrase yang sama
            net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                passphrase,
                null,
                net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY,
                null,
            ).use { encryptedDb ->
                assertEquals(3, encryptedDb.version)
                encryptedDb.rawQuery("SELECT name, balance FROM wallets", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("BCA Terenkripsi", cursor.getString(0))
                    assertEquals("7500000", cursor.getString(1))
                }
            }
        } finally {
            dbFile.delete()
        }
    }
}
