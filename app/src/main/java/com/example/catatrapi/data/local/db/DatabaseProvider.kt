package com.example.catatrapi.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.catatrapi.data.local.security.DatabasePassphraseManager
import com.example.catatrapi.data.local.security.KeystoreCryptoManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

object DatabaseProvider {
    @Volatile private var INSTANCE: CatatRapiDatabase? = null

    /** Menambah tabel saving_goals dan goal_contributions. Data versi 1 tidak disentuh. */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `saving_goals` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`target_amount` TEXT NOT NULL, " +
                        "`deadline` INTEGER NOT NULL, " +
                        "`priority` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`is_archived` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `goal_contributions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`goal_id` INTEGER NOT NULL, " +
                        "`wallet_id` INTEGER, " +
                        "`amount` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`goal_id`) REFERENCES `saving_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`wallet_id`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_contributions_goal_id` ON `goal_contributions` (`goal_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_contributions_wallet_id` ON `goal_contributions` (`wallet_id`)")
        }
    }

    /** Sprint 4 (FT-05): Menambah tabel category_budgets dengan indeks unik (category, year_month). */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `category_budgets` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`year_month` TEXT NOT NULL, " +
                        "`limit_amount` TEXT NOT NULL, " +
                        "`notified_80` INTEGER NOT NULL, " +
                        "`notified_100` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_category_budgets_category_year_month` " +
                        "ON `category_budgets` (`category`, `year_month`)"
            )
        }
    }

    /** Sprint 5 (Modul 3): Menambah tabel portfolios dan investment_logs beserta indeks dan foreign key. */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `portfolios` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`asset_type` TEXT NOT NULL, " +
                        "`symbol` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`unit` TEXT NOT NULL, " +
                        "`quantity` TEXT NOT NULL, " +
                        "`avg_buy_price` TEXT NOT NULL, " +
                        "`last_price` TEXT, " +
                        "`last_price_at` INTEGER, " +
                        "`price_source` TEXT NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_portfolios_asset_type_symbol` " +
                        "ON `portfolios` (`asset_type`, `symbol`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `investment_logs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`portfolio_id` INTEGER NOT NULL, " +
                        "`wallet_id` INTEGER NOT NULL, " +
                        "`transaction_id` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`quantity` TEXT NOT NULL, " +
                        "`price` TEXT NOT NULL, " +
                        "`fee` TEXT NOT NULL, " +
                        "`realized_pl` TEXT, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`portfolio_id`) REFERENCES `portfolios`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                        "FOREIGN KEY(`wallet_id`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                        "FOREIGN KEY(`transaction_id`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_investment_logs_portfolio_id` " +
                        "ON `investment_logs` (`portfolio_id`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_investment_logs_wallet_id` " +
                        "ON `investment_logs` (`wallet_id`)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_investment_logs_transaction_id` " +
                        "ON `investment_logs` (`transaction_id`)"
            )
        }
    }

    /** Sprint 7 (Modul 4 — DB-04): Menambah tabel net_worth_snapshots (date PK epoch day). */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `net_worth_snapshots` (" +
                        "`date` INTEGER NOT NULL, " +
                        "`cash` TEXT NOT NULL, " +
                        "`investment` TEXT NOT NULL, " +
                        "`net_worth` TEXT NOT NULL, " +
                        "PRIMARY KEY(`date`))"
            )
        }
    }

    /** Sprint 9 (FT-07): Menambah tabel recurring_transactions dengan FK RESTRICT ke wallets dan indeks next_run_at. */
    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_transactions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`wallet_id` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`amount` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`note` TEXT, " +
                        "`frequency` TEXT NOT NULL, " +
                        "`next_run_at` INTEGER NOT NULL, " +
                        "`last_run_at` INTEGER, " +
                        "`is_active` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`wallet_id`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recurring_transactions_wallet_id` " +
                        "ON `recurring_transactions` (`wallet_id`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recurring_transactions_next_run_at` " +
                        "ON `recurring_transactions` (`next_run_at`)"
            )
        }
    }

    fun getDatabase(
        context: Context,
        passphraseManager: DatabasePassphraseManager = DatabasePassphraseManager(KeystoreCryptoManager()),
    ): CatatRapiDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: buildEncryptedDatabase(
                appContext = context.applicationContext,
                passphraseManager = passphraseManager,
            ).also { INSTANCE = it }
        }
    }

    /**
     * Menutup instance database aktif secara aman (mis. sebelum penggantian berkas database saat pemulihan cadangan).
     */
    fun closeAndReset() {
        synchronized(this) {
            INSTANCE?.close()
            INSTANCE = null
        }
    }

    private fun buildEncryptedDatabase(
        appContext: Context,
        passphraseManager: DatabasePassphraseManager,
    ): CatatRapiDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = passphraseManager.getOrCreatePassphrase(appContext)
        DatabaseEncryptionMigrator.migrateIfPlaintext(
            context = appContext,
            dbName = CatatRapiDatabase.NAME,
            passphrase = passphrase,
        )
        // SupportOpenHelperFactory menyalin/memegang referensi byte passphrase untuk membuka koneksi SQLCipher
        val factory = SupportOpenHelperFactory(passphrase)
        return Room.databaseBuilder(
            appContext,
            CatatRapiDatabase::class.java,
            CatatRapiDatabase.NAME,
        )
            .openHelperFactory(factory)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
    }
}
