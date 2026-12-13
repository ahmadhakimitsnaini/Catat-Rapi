package com.example.catatrapi

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.catatrapi.data.local.db.CatatRapiDatabase
import com.example.catatrapi.data.local.entity.TransactionEntity
import com.example.catatrapi.data.local.entity.WalletEntity
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.WalletType
import java.math.BigDecimal
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sprint 10 Hardening & Quality Gate 1:
 * Verifikasi NFR-P2 (muat layar <= 500 ms untuk 10.000 transaksi),
 * NFR-P3 (penyimpanan transaksi atomik < 200 ms),
 * NFR-P4 (kalkulasi off-main-thread pada Dispatchers.Default),
 * NFR-P5 (Paging 3 halaman pertama cepat untuk scrolling 60 fps), dan
 * NFR-P6 (query agregat memakai indeks SQLite pada seluruh tabel utama).
 */
@RunWith(AndroidJUnit4::class)
class PerformanceBenchmarkTest {

    private lateinit var database: CatatRapiDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, CatatRapiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun nfrP2_nfrP3_nfrP4_nfrP5_benchmarkWith10000Transactions() = runBlocking {
        val walletDao = database.walletDao()
        val txDao = database.transactionDao()
        val goalDao = database.savingGoalDao()
        val now = 1_760_000_000_000L

        val walletId = walletDao.insert(
            WalletEntity(
                name = "BCA Utama",
                type = WalletType.BANK,
                balance = BigDecimal("500000000"),
                createdAt = now,
            )
        )

        // NFR-P3: Uji penyimpanan 1 transaksi atomik lintas tabel (< 200 ms) pada DB awal
        val singleAtomicWriteMs = measureTimeMillis {
            database.withTransaction {
                val w = walletDao.getById(walletId)!!
                txDao.insert(
                    TransactionEntity(
                        walletId = walletId,
                        type = TransactionType.EXPENSE,
                        amount = BigDecimal("25000"),
                        category = "FOOD_BEVERAGE",
                        occurredAt = now,
                        createdAt = now,
                    )
                )
                walletDao.updateBalance(walletId, w.balance - BigDecimal("25000"))
            }
        }
        assertTrue(
            "NFR-P3 gagal: penyimpanan atomik memakan ${singleAtomicWriteMs} ms (target < 200 ms)",
            singleAtomicWriteMs < 200L,
        )

        // Seed hingga 10.000 transaksi tersebar realistis (~10 transaksi/hari selama ~2,8 tahun)
        // agar query rentang 30 hari benar-benar menguji efisiensi indeks occurred_at pada 10.000 baris.
        database.withTransaction {
            for (i in 2..10_000) {
                val ts = now - i * 9_000_000L
                txDao.insert(
                    TransactionEntity(
                        walletId = walletId,
                        type = TransactionType.EXPENSE,
                        amount = BigDecimal("10000"),
                        category = "FOOD_BEVERAGE",
                        occurredAt = ts,
                        createdAt = ts,
                    )
                )
            }
        }

        // NFR-P3 (beban 10.000 baris): Simpan transaksi atomik tetap < 200 ms
        val atomicWriteAtScaleMs = measureTimeMillis {
            database.withTransaction {
                val w = walletDao.getById(walletId)!!
                txDao.insert(
                    TransactionEntity(
                        walletId = walletId,
                        type = TransactionType.EXPENSE,
                        amount = BigDecimal("15000"),
                        category = "TRANSPORTATION",
                        occurredAt = now + 1_000L,
                        createdAt = now + 1_000L,
                    )
                )
                walletDao.updateBalance(walletId, w.balance - BigDecimal("15000"))
            }
        }
        assertTrue(
            "NFR-P3 gagal pada 10.000 baris: memakan ${atomicWriteAtScaleMs} ms (target < 200 ms)",
            atomicWriteAtScaleMs < 200L,
        )

        // NFR-P2: Uji muat data Dashboard (5 transaksi terbaru + dompet aktif + total alokasi target) <= 500 ms
        val dashboardLoadMs = measureTimeMillis {
            val activeWallets = walletDao.observeActive().first()
            val recent5 = txDao.observeRecent(5).first()
            val allocated = goalDao.observeActiveGoalContributions().first()
                .fold(BigDecimal.ZERO) { acc, item -> acc + item.amount }
            assertEquals(1, activeWallets.size)
            assertEquals(5, recent5.size)
            assertEquals(0, allocated.compareTo(BigDecimal.ZERO))
        }
        assertTrue(
            "NFR-P2 gagal: muat Dashboard dari 10.000 transaksi memakan ${dashboardLoadMs} ms (target <= 500 ms)",
            dashboardLoadMs <= 500L,
        )

        // NFR-P5: Uji muat halaman pertama Paging 3 (30 item) dari 10.000 transaksi <= 500 ms
        val pagingLoadMs = measureTimeMillis {
            val pagingSource = txDao.pagingAll()
            val loadResult = pagingSource.load(
                PagingSource.LoadParams.Refresh(
                    key = null,
                    loadSize = 30,
                    placeholdersEnabled = false,
                )
            )
            assertTrue(loadResult is PagingSource.LoadResult.Page)
            val page = loadResult as PagingSource.LoadResult.Page
            assertEquals(30, page.data.size)
        }
        assertTrue(
            "NFR-P5 gagal: Paging 3 halaman pertama memakan ${pagingLoadMs} ms (target <= 500 ms)",
            pagingLoadMs <= 500L,
        )

        // NFR-P4: Verifikasi query rentang & agregasi berjalan di Dispatchers.Default <= 500 ms
        val rangeAggregateMs = measureTimeMillis {
            val total = withContext(Dispatchers.Default) {
                val monthRange = txDao.getInRange(now - 30L * 86_400_000L, now + 2_000L)
                monthRange.fold(BigDecimal.ZERO) { acc, item -> acc + item.amount }
            }
            assertTrue(total > BigDecimal.ZERO)
        }
        assertTrue(
            "NFR-P4/NFR-P2 gagal: agregasi rentang 30 hari memakan ${rangeAggregateMs} ms (target <= 500 ms)",
            rangeAggregateMs <= 500L,
        )
    }

    @Test
    fun nfrP6_explainQueryPlanUsesRequiredIndexes() {
        val sqliteDb = database.openHelper.readableDatabase

        fun explainPlan(sql: String): String {
            val lines = mutableListOf<String>()
            sqliteDb.query("EXPLAIN QUERY PLAN $sql").use { cursor ->
                while (cursor.moveToNext()) {
                    val detailIdx = cursor.getColumnIndex("detail").takeIf { it >= 0 } ?: (cursor.columnCount - 1)
                    lines.add(cursor.getString(detailIdx))
                }
            }
            return lines.joinToString(" | ")
        }

        val txOccurredPlan = explainPlan(
            "SELECT * FROM transactions WHERE occurred_at BETWEEN 1000 AND 2000 ORDER BY occurred_at DESC"
        )
        assertTrue("Query occurred_at harus memakai indeks: $txOccurredPlan", txOccurredPlan.contains("INDEX", ignoreCase = true))

        val txWalletPlan = explainPlan(
            "SELECT * FROM transactions WHERE wallet_id = 1"
        )
        assertTrue("Query wallet_id harus memakai indeks: $txWalletPlan", txWalletPlan.contains("INDEX", ignoreCase = true))

        val goalContribPlan = explainPlan(
            "SELECT SUM(amount) FROM goal_contributions WHERE goal_id = 1"
        )
        assertTrue("Query goal_contributions.goal_id harus memakai indeks: $goalContribPlan", goalContribPlan.contains("INDEX", ignoreCase = true))

        val invLogPlan = explainPlan(
            "SELECT * FROM investment_logs WHERE portfolio_id = 1"
        )
        assertTrue("Query investment_logs.portfolio_id harus memakai indeks: $invLogPlan", invLogPlan.contains("INDEX", ignoreCase = true))

        val budgetPlan = explainPlan(
            "SELECT * FROM category_budgets WHERE category = 'FOOD_BEVERAGE' AND year_month = '2026-12'"
        )
        assertTrue("Query category_budgets(category, year_month) harus memakai indeks: $budgetPlan", budgetPlan.contains("INDEX", ignoreCase = true))

        val recurringPlan = explainPlan(
            "SELECT * FROM recurring_transactions WHERE next_run_at <= 1765000000000"
        )
        assertTrue("Query recurring_transactions.next_run_at harus memakai indeks: $recurringPlan", recurringPlan.contains("INDEX", ignoreCase = true))
    }
}
