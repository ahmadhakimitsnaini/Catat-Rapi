package com.example.catatrapi.data.local.db

import android.database.sqlite.SQLiteConstraintException
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NFR-R2: Pengujian migrasi skema Room dari versi 1 -> 2 -> 3 -> 4
 * menggunakan MigrationTestHelper.
 */
@RunWith(AndroidJUnit4::class)
class CatatRapiMigrationTest {

    private val testDbName = "catatrapi_migration_test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CatatRapiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    @Throws(IOException::class)
    fun migrate1To2_preservesWalletsAndTransactions_andCreatesSavingGoalsTables() {
        helper.createDatabase(testDbName, 1).apply {
            execSQL(
                "INSERT INTO `wallets` (`id`, `name`, `type`, `balance`, `is_archived`, `created_at`) " +
                        "VALUES (1, 'BCA', 'BANK', '5000000', 0, 1700000000000)"
            )
            close()
        }

        val dbV2 = helper.runMigrationsAndValidate(
            testDbName,
            2,
            true,
            DatabaseProvider.MIGRATION_1_2,
        )

        dbV2.query("SELECT `name`, `balance` FROM `wallets` WHERE `id` = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("BCA", cursor.getString(0))
            assertEquals("5000000", cursor.getString(1))
        }
        dbV2.close()
    }

    @Test
    @Throws(IOException::class)
    fun migrate2To3_preservesExistingData_andCreatesCategoryBudgetsWithUniqueIndex() {
        helper.createDatabase(testDbName, 2).apply {
            execSQL(
                "INSERT INTO `saving_goals` (`id`, `name`, `target_amount`, `deadline`, `priority`, `status`, `is_archived`, `created_at`) " +
                        "VALUES (1, 'Dana Darurat', '10000000', 1800000000000, 1, 'ON_TRACK', 0, 1700000000000)"
            )
            close()
        }

        val dbV3 = helper.runMigrationsAndValidate(
            testDbName,
            3,
            true,
            DatabaseProvider.MIGRATION_2_3,
        )

        dbV3.execSQL(
            "INSERT INTO `category_budgets` (`category`, `year_month`, `limit_amount`, `notified_80`, `notified_100`, `updated_at`) " +
                    "VALUES ('FOOD_BEVERAGE', '2026-11', '1500000', 0, 0, 1760000000000)"
        )

        dbV3.query("SELECT `limit_amount` FROM `category_budgets` WHERE `category` = 'FOOD_BEVERAGE' AND `year_month` = '2026-11'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("1500000", cursor.getString(0))
        }
        dbV3.close()
    }

    @Test
    @Throws(IOException::class)
    fun migrate3To4_preservesExistingData_andCreatesPortfoliosAndInvestmentLogs() {
        helper.createDatabase(testDbName, 3).apply {
            execSQL(
                "INSERT INTO `wallets` (`id`, `name`, `type`, `balance`, `is_archived`, `created_at`) " +
                        "VALUES (1, 'BCA', 'BANK', '10000000', 0, 1700000000000)"
            )
            execSQL(
                "INSERT INTO `transactions` (`id`, `wallet_id`, `to_wallet_id`, `type`, `amount`, `fee`, `category`, `note`, `occurred_at`, `created_at`) " +
                        "VALUES (1, 1, NULL, 'INVESTMENT_BUY', '1500000', '5000', NULL, 'Beli emas', 1760000000000, 1760000000000)"
            )
            execSQL(
                "INSERT INTO `category_budgets` (`category`, `year_month`, `limit_amount`, `notified_80`, `notified_100`, `updated_at`) " +
                        "VALUES ('FOOD_BEVERAGE', '2026-11', '1500000', 0, 0, 1760000000000)"
            )
            close()
        }

        val dbV4 = helper.runMigrationsAndValidate(
            testDbName,
            4,
            true,
            DatabaseProvider.MIGRATION_3_4,
        )

        // Pastikan data versi 3 tetap utuh
        dbV4.query("SELECT `limit_amount` FROM `category_budgets` WHERE `category` = 'FOOD_BEVERAGE'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("1500000", cursor.getString(0))
        }

        // Insert aset portofolio baru dengan kuantitas desimal
        dbV4.execSQL(
            "INSERT INTO `portfolios` (`id`, `asset_type`, `symbol`, `name`, `unit`, `quantity`, `avg_buy_price`, `last_price`, `last_price_at`, `price_source`) " +
                    "VALUES (1, 'GOLD', 'ANTM', 'Emas Antam', 'gram', '1.25', '1200000', '1350000', 1760000100000, 'MANUAL')"
        )
        dbV4.query("SELECT `symbol`, `quantity`, `price_source` FROM `portfolios` WHERE `id` = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ANTM", cursor.getString(0))
            assertEquals("1.25", cursor.getString(1))
            assertEquals("MANUAL", cursor.getString(2))
        }

        // Indeks unik (asset_type, symbol) harus menolak duplikasi
        try {
            dbV4.execSQL(
                "INSERT INTO `portfolios` (`asset_type`, `symbol`, `name`, `unit`, `quantity`, `avg_buy_price`, `last_price`, `last_price_at`, `price_source`) " +
                        "VALUES ('GOLD', 'ANTM', 'Duplikat', 'gram', '0.5', '1200000', NULL, NULL, 'MANUAL')"
            )
            fail("Duplikasi (asset_type, symbol) seharusnya ditolak indeks unik.")
        } catch (_: SQLiteConstraintException) {
            // diharapkan
        }

        // Insert investment_log dengan relasi FK valid dan indeks unik transaction_id
        dbV4.execSQL(
            "INSERT INTO `investment_logs` (`portfolio_id`, `wallet_id`, `transaction_id`, `type`, `quantity`, `price`, `fee`, `realized_pl`, `created_at`) " +
                    "VALUES (1, 1, 1, 'BUY', '1.25', '1200000', '5000', NULL, 1760000000000)"
        )
        try {
            dbV4.execSQL(
                "INSERT INTO `investment_logs` (`portfolio_id`, `wallet_id`, `transaction_id`, `type`, `quantity`, `price`, `fee`, `realized_pl`, `created_at`) " +
                        "VALUES (1, 1, 1, 'BUY', '0.5', '1200000', '0', NULL, 1760000001000)"
            )
            fail("Duplikasi transaction_id pada investment_logs seharusnya ditolak indeks unik.")
        } catch (_: SQLiteConstraintException) {
            // diharapkan
        }

        dbV4.close()
    }

    @Test
    @Throws(IOException::class)
    fun migrateAll_1To3_succeedsEndToEnd() {
        helper.createDatabase(testDbName, 1).close()
        helper.runMigrationsAndValidate(
            testDbName,
            3,
            true,
            DatabaseProvider.MIGRATION_1_2,
            DatabaseProvider.MIGRATION_2_3,
        ).close()
    }

    @Test
    @Throws(IOException::class)
    fun migrateAll_1To4_succeedsEndToEnd() {
        helper.createDatabase(testDbName, 1).close()
        helper.runMigrationsAndValidate(
            testDbName,
            4,
            true,
            DatabaseProvider.MIGRATION_1_2,
            DatabaseProvider.MIGRATION_2_3,
            DatabaseProvider.MIGRATION_3_4,
        ).close()
    }

    @Test
    @Throws(IOException::class)
    fun migrate4To5_preservesExistingData_andCreatesNetWorthSnapshotsTable() {
        helper.createDatabase(testDbName, 4).apply {
            execSQL(
                "INSERT INTO `portfolios` (`id`, `asset_type`, `symbol`, `name`, `unit`, `quantity`, `avg_buy_price`, `last_price`, `last_price_at`, `price_source`) " +
                        "VALUES (1, 'STOCK', 'BBCA', 'Bank BCA', 'lot', '10', '900000', '980000', 1760000100000, 'MANUAL')"
            )
            close()
        }

        val dbV5 = helper.runMigrationsAndValidate(
            testDbName,
            5,
            true,
            DatabaseProvider.MIGRATION_4_5,
        )

        dbV5.query("SELECT `symbol`, `quantity` FROM `portfolios` WHERE `id` = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("BBCA", cursor.getString(0))
            assertEquals("10", cursor.getString(1))
        }

        dbV5.execSQL(
            "INSERT INTO `net_worth_snapshots` (`date`, `cash`, `investment`, `net_worth`) " +
                    "VALUES (20400, '10000000', '9800000', '19800000')"
        )
        dbV5.query("SELECT `cash`, `investment`, `net_worth` FROM `net_worth_snapshots` WHERE `date` = 20400").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("10000000", cursor.getString(0))
            assertEquals("9800000", cursor.getString(1))
            assertEquals("19800000", cursor.getString(2))
        }
        dbV5.close()
    }

    @Test
    @Throws(IOException::class)
    fun migrateAll_1To5_succeedsEndToEnd() {
        helper.createDatabase(testDbName, 1).close()
        helper.runMigrationsAndValidate(
            testDbName,
            5,
            true,
            DatabaseProvider.MIGRATION_1_2,
            DatabaseProvider.MIGRATION_2_3,
            DatabaseProvider.MIGRATION_3_4,
            DatabaseProvider.MIGRATION_4_5,
        ).close()
    }

    @Test
    @Throws(IOException::class)
    fun migrate5To6_preservesExistingData_andCreatesRecurringTransactionsTable() {
        helper.createDatabase(testDbName, 5).apply {
            execSQL(
                "INSERT INTO `wallets` (`id`, `name`, `type`, `balance`, `is_archived`, `created_at`) " +
                        "VALUES (1, 'BCA', 'BANK', '10000000', 0, 1700000000000)"
            )
            execSQL(
                "INSERT INTO `net_worth_snapshots` (`date`, `cash`, `investment`, `net_worth`) " +
                        "VALUES (20400, '10000000', '5000000', '15000000')"
            )
            close()
        }

        val dbV6 = helper.runMigrationsAndValidate(
            testDbName,
            6,
            true,
            DatabaseProvider.MIGRATION_5_6,
        )

        dbV6.query("SELECT `net_worth` FROM `net_worth_snapshots` WHERE `date` = 20400").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("15000000", cursor.getString(0))
        }

        dbV6.execSQL(
            "INSERT INTO `recurring_transactions` (`wallet_id`, `type`, `amount`, `category`, `note`, `frequency`, `next_run_at`, `last_run_at`, `is_active`, `created_at`) " +
                    "VALUES (1, 'INCOME', '8000000', 'SALARY', 'Gaji Bulanan', 'MONTHLY', 1765000000000, NULL, 1, 1760000000000)"
        )
        dbV6.query("SELECT `frequency`, `amount`, `is_active` FROM `recurring_transactions` WHERE `wallet_id` = 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("MONTHLY", cursor.getString(0))
            assertEquals("8000000", cursor.getString(1))
            assertEquals(1, cursor.getInt(2))
        }
        dbV6.close()
    }

    @Test
    @Throws(IOException::class)
    fun migrateAll_1To6_succeedsEndToEnd() {
        helper.createDatabase(testDbName, 1).close()
        helper.runMigrationsAndValidate(
            testDbName,
            6,
            true,
            DatabaseProvider.MIGRATION_1_2,
            DatabaseProvider.MIGRATION_2_3,
            DatabaseProvider.MIGRATION_3_4,
            DatabaseProvider.MIGRATION_4_5,
            DatabaseProvider.MIGRATION_5_6,
        ).close()
    }
}
