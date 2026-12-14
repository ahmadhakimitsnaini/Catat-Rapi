package com.example.catatrapi.data.local.export

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.catatrapi.data.local.db.CatatRapiDatabase
import com.example.catatrapi.data.local.security.BackupEnvelopeCipher
import com.example.catatrapi.di.IoDispatcher
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.LocalDate
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Ringkasan hasil ekspor/impor cadangan database terenkripsi (NFR-S5).
 */
data class BackupTransferSummary(
    val totalRows: Int,
    val tableCount: Int,
    val schemaVersion: Int,
)

/**
 * NFR-S5: Mengelola ekspor dan impor cadangan database lokal terenkripsi atas tindakan eksplisit pengguna.
 *
 * Seluruh 9 tabel Room diserialisasi ke payload JSON terstruktur lalu dienkripsi menggunakan
 * [BackupEnvelopeCipher] (PBKDF2-HMAC-SHA256 + AES-256-GCM) dengan frasa sandi pilihan pengguna.
 * Proses impor dijalankan secara atomik dalam satu transaksi Room (`runInTransaction`)
 * sehingga data lama tetap aman apabila terjadi kegagalan di tengah proses.
 */
@Singleton
class EncryptedDatabaseBackupManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: CatatRapiDatabase,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val gson = Gson()

    suspend fun exportEncryptedBackup(
        uri: Uri,
        passphrase: String,
    ): BackupTransferSummary = withContext(ioDispatcher) {
        BackupEnvelopeCipher.validatePassphrase(passphrase)

        val db = database.openHelper.readableDatabase
        val tablesJson = JsonObject()
        var totalRows = 0

        for (tableName in INSERT_ORDER_TABLES) {
            val rowsArray = readTableRows(db, tableName)
            totalRows += rowsArray.size()
            tablesJson.add(tableName, rowsArray)
        }

        val root = JsonObject().apply {
            addProperty(KEY_FORMAT_VERSION, FORMAT_VERSION)
            addProperty(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
            addProperty(KEY_EXPORTED_AT, System.currentTimeMillis())
            add(KEY_TABLES, tablesJson)
        }

        val plainBytes = gson.toJson(root).toByteArray(Charsets.UTF_8)
        val encryptedBytes = BackupEnvelopeCipher.encrypt(plainBytes, passphrase)

        val outputStream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Tidak dapat membuka lokasi tujuan untuk menyimpan cadangan.")
        outputStream.use { out ->
            out.write(encryptedBytes)
            out.flush()
        }

        BackupTransferSummary(
            totalRows = totalRows,
            tableCount = INSERT_ORDER_TABLES.size,
            schemaVersion = CURRENT_SCHEMA_VERSION,
        )
    }

    suspend fun importEncryptedBackup(
        uri: Uri,
        passphrase: String,
    ): BackupTransferSummary = withContext(ioDispatcher) {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Tidak dapat membaca berkas cadangan yang dipilih.")
        val encryptedBytes = inputStream.use { it.readBytes() }

        val plainBytes = BackupEnvelopeCipher.decrypt(encryptedBytes, passphrase)
        val jsonText = plainBytes.toString(Charsets.UTF_8)

        val root = runCatching { JsonParser.parseString(jsonText).asJsonObject }
            .getOrElse { throw IllegalArgumentException("Isi berkas cadangan tidak valid.", it) }

        val schemaVersion = root.get(KEY_SCHEMA_VERSION)?.asInt
            ?: throw IllegalArgumentException("Metadata versi skema cadangan tidak ditemukan.")
        if (schemaVersion > CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException(
                "Cadangan dibuat oleh versi CatatRapi lebih baru (skema v$schemaVersion). Perbarui aplikasi terlebih dahulu.",
            )
        }

        val tablesJson = root.getAsJsonObject(KEY_TABLES)
            ?: throw IllegalArgumentException("Struktur tabel cadangan tidak ditemukan.")

        var totalRows = 0
        database.runInTransaction {
            val writableDb = database.openHelper.writableDatabase
            // 1. Kosongkan tabel anak terlebih dahulu agar constraint Foreign Key tetap terjaga
            for (tableName in DELETE_ORDER_TABLES) {
                writableDb.execSQL("DELETE FROM `$tableName`")
            }
            // 2. Masukkan kembali data sesuai urutan dependensi Foreign Key
            for (tableName in INSERT_ORDER_TABLES) {
                val rows = tablesJson.getAsJsonArray(tableName) ?: continue
                for (element in rows) {
                    val rowObj = element.asJsonObject
                    val values = jsonObjectToContentValues(rowObj)
                    writableDb.insert(tableName, SQLiteDatabase.CONFLICT_REPLACE, values)
                    totalRows++
                }
            }
        }
        database.invalidationTracker.refreshVersionsAsync()

        BackupTransferSummary(
            totalRows = totalRows,
            tableCount = INSERT_ORDER_TABLES.size,
            schemaVersion = schemaVersion,
        )
    }

    private fun readTableRows(db: SupportSQLiteDatabase, tableName: String): JsonArray {
        val array = JsonArray()
        db.query("SELECT * FROM `$tableName`").use { cursor ->
            val columnCount = cursor.columnCount
            val columnNames = Array(columnCount) { cursor.getColumnName(it) }
            while (cursor.moveToNext()) {
                val rowObj = JsonObject()
                for (i in 0 until columnCount) {
                    val colName = columnNames[i]
                    when (cursor.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> rowObj.add(colName, JsonNull.INSTANCE)
                        Cursor.FIELD_TYPE_INTEGER -> rowObj.addProperty(colName, cursor.getLong(i))
                        Cursor.FIELD_TYPE_FLOAT -> rowObj.addProperty(colName, cursor.getDouble(i))
                        Cursor.FIELD_TYPE_STRING -> rowObj.addProperty(colName, cursor.getString(i))
                        Cursor.FIELD_TYPE_BLOB -> {
                            val b64 = Base64.getEncoder().encodeToString(cursor.getBlob(i))
                            rowObj.addProperty(colName, "$BLOB_PREFIX$b64")
                        }
                    }
                }
                array.add(rowObj)
            }
        }
        return array
    }

    private fun jsonObjectToContentValues(rowObj: JsonObject): ContentValues {
        val values = ContentValues(rowObj.size())
        for ((key, value) in rowObj.entrySet()) {
            when {
                value.isJsonNull -> values.putNull(key)
                value.isJsonPrimitive -> {
                    val prim = value.asJsonPrimitive
                    when {
                        prim.isBoolean -> values.put(key, if (prim.asBoolean) 1 else 0)
                        prim.isNumber -> {
                            val raw = prim.asString
                            if (raw.contains('.') || raw.contains('e', ignoreCase = true)) {
                                values.put(key, prim.asDouble)
                            } else {
                                values.put(key, prim.asLong)
                            }
                        }
                        prim.isString -> {
                            val str = prim.asString
                            if (str.startsWith(BLOB_PREFIX)) {
                                val decoded = Base64.getDecoder().decode(str.removePrefix(BLOB_PREFIX))
                                values.put(key, decoded)
                            } else {
                                values.put(key, str)
                            }
                        }
                    }
                }
            }
        }
        return values
    }

    companion object {
        private const val FORMAT_VERSION = 1
        private const val CURRENT_SCHEMA_VERSION = 6
        private const val KEY_FORMAT_VERSION = "formatVersion"
        private const val KEY_SCHEMA_VERSION = "schemaVersion"
        private const val KEY_EXPORTED_AT = "exportedAt"
        private const val KEY_TABLES = "tables"
        private const val BLOB_PREFIX = "__cr_blob_b64__:"

        fun suggestedBackupFileName(date: LocalDate = LocalDate.now()): String =
            "CatatRapi_Backup_${date}.crbak"

        /** Urutan insert dari tabel induk ke tabel anak sesuai Foreign Key di skema Room v6. */
        internal val INSERT_ORDER_TABLES: List<String> = listOf(
            "wallets",
            "saving_goals",
            "portfolios",
            "category_budgets",
            "net_worth_snapshots",
            "transactions",
            "recurring_transactions",
            "goal_contributions",
            "investment_logs",
        )

        /** Urutan hapus dari tabel anak ke tabel induk agar bebas pelanggaran Foreign Key RESTRICT. */
        internal val DELETE_ORDER_TABLES: List<String> = INSERT_ORDER_TABLES.asReversed()
    }
}
