package com.example.catatrapi.domain.usecase

import androidx.paging.PagingData
import com.example.catatrapi.domain.model.ExportFormat
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionFilter
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.TransactionRepository
import com.example.catatrapi.domain.repository.WalletRepository
import java.math.BigDecimal
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyReportExportUseCaseTest {

    @Test
    fun suggestedFileName_generatesExpectedCsvAndPdfNames() {
        val month = YearMonth.of(2026, 12)
        assertEquals(
            "CatatRapi_Laporan_2026-12.csv",
            PrepareMonthlyExportReportUseCase.suggestedFileName(month, ExportFormat.CSV),
        )
        assertEquals(
            "CatatRapi_Laporan_2026-12.pdf",
            PrepareMonthlyExportReportUseCase.suggestedFileName(month, ExportFormat.PDF),
        )
    }

    @Test
    fun prepareMonthlyReport_computesTotalsResolvesArchivedWalletsAndSortsChronologically() = runTest {
        val month = YearMonth.of(2026, 12)
        val day1 = month.atDay(1).atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val day5 = month.atDay(5).atTime(12, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val day8 = month.atDay(8).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val day10 = month.atDay(10).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val activeWallet = Wallet(id = 1L, name = "BCA", type = WalletType.BANK, balance = BigDecimal("10000000"))
        val archivedWallet = Wallet(
            id = 2L,
            name = "OVO Lama",
            type = WalletType.EWALLET,
            balance = BigDecimal.ZERO,
            isArchived = true,
        )

        val txs = listOf(
            // Sengaja tidak urut untuk menguji pengurutan kronologis
            Transaction(
                id = 3L,
                walletId = 1L,
                toWalletId = 2L,
                type = TransactionType.TRANSFER,
                amount = BigDecimal("500000"),
                fee = BigDecimal("2500"),
                note = "Top up e-wallet",
                occurredAt = day8,
            ),
            Transaction(
                id = 1L,
                walletId = 1L,
                type = TransactionType.INCOME,
                amount = BigDecimal("10000000"),
                category = TransactionCategory.SALARY,
                note = "Gaji Desember",
                occurredAt = day1,
            ),
            Transaction(
                id = 2L,
                walletId = 2L,
                type = TransactionType.EXPENSE,
                amount = BigDecimal("1997500"),
                category = TransactionCategory.FOOD_BEVERAGE,
                note = "Makan bulanan",
                occurredAt = day5,
            ),
            Transaction(
                id = 4L,
                walletId = 1L,
                type = TransactionType.INVESTMENT_BUY,
                amount = BigDecimal("1000000"),
                note = "Beli BBCA",
                occurredAt = day10,
            ),
        )

        val useCase = PrepareMonthlyExportReportUseCase(
            transactionRepository = FakeExportTransactionRepository(txs),
            walletRepository = FakeExportWalletRepository(listOf(activeWallet, archivedWallet)),
            defaultDispatcher = Dispatchers.Unconfined,
        )

        val report = useCase(
            yearMonth = month,
            zoneId = ZoneOffset.UTC,
            nowProvider = { day10 },
        )

        // Pemasukan = 10.000.000, Pengeluaran = 1.997.500 + biaya admin 2.500 = 2.000.000
        assertEquals(0, report.totalIncome.compareTo(BigDecimal("10000000")))
        assertEquals(0, report.totalExpense.compareTo(BigDecimal("2000000")))
        assertEquals(0, report.netCashflow.compareTo(BigDecimal("8000000")))
        assertEquals(0, report.savingsRatePercent!!.compareTo(BigDecimal("80.00")))

        assertEquals(4, report.transactions.size)
        assertEquals(day1, report.transactions[0].occurredAt)
        assertEquals(day5, report.transactions[1].occurredAt)
        assertEquals("OVO Lama (Arsip)", report.transactions[1].walletName)
        assertEquals("OVO Lama (Arsip)", report.transactions[2].toWalletName)
        assertEquals("Beli Aset", report.transactions[3].categoryLabel)

        val pctSum = report.categoryBreakdown.fold(BigDecimal.ZERO) { acc, item -> acc + item.percentage }
        assertEquals(0, pctSum.compareTo(BigDecimal("100.00")))
    }

    @Test
    fun prepareMonthlyReport_handlesZeroIncomeWithoutDivideByZero() {
        val report = PrepareMonthlyExportReportUseCase.buildReport(
            yearMonth = YearMonth.of(2026, 12),
            transactions = emptyList(),
            walletNameById = emptyMap(),
            generatedAtMillis = 1_765_000_000_000L,
        )
        assertEquals(0, report.totalIncome.compareTo(BigDecimal.ZERO))
        assertEquals(0, report.totalExpense.compareTo(BigDecimal.ZERO))
        assertNull(report.savingsRatePercent)
        assertTrue(report.transactions.isEmpty())
    }

    @Test
    fun csvFormatter_escapesCommasQuotesNewlinesAndGuardsFormulaInjection() {
        val month = YearMonth.of(2026, 12)
        val ts = month.atDay(2).atTime(14, 15).toInstant(ZoneOffset.UTC).toEpochMilli()

        val report = PrepareMonthlyExportReportUseCase.buildReport(
            yearMonth = month,
            transactions = listOf(
                Transaction(
                    id = 1L,
                    walletId = 1L,
                    type = TransactionType.EXPENSE,
                    amount = BigDecimal("45000"),
                    category = TransactionCategory.FOOD_BEVERAGE,
                    note = "=SUM(A1:A2), \"Kopi\"\nSore",
                    occurredAt = ts,
                )
            ),
            walletNameById = mapOf(1L to "Dompet, Utama"),
            generatedAtMillis = ts,
        )

        val csv = MonthlyReportCsvFormatter.format(report, zoneId = ZoneOffset.UTC, includeUtf8Bom = true)

        assertTrue("CSV harus diawali UTF-8 BOM", csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("RINGKASAN LAPORAN BULANAN CATATRAPI"))
        assertTrue(csv.contains("Periode,2026-12"))
        assertTrue(csv.contains("\"Dompet, Utama\""))
        assertTrue(
            "Formula injection (=SUM) harus dinetralkan dengan tanda petik tunggal dan escaping RFC4180",
            csv.contains("\"'=SUM(A1:A2), \"\"Kopi\"\" Sore\""),
        )
    }

    private class FakeExportTransactionRepository(
        private val items: List<Transaction>,
    ) : TransactionRepository {
        override fun observePagedTransactions(filter: TransactionFilter): Flow<PagingData<Transaction>> =
            flowOf(PagingData.empty())
        override fun observeTransactionsInRange(from: Long, to: Long): Flow<List<Transaction>> = flowOf(items)
        override suspend fun getTransactionsInRange(from: Long, to: Long): List<Transaction> =
            items.filter { it.occurredAt in from..to }
        override fun observeEarliestTransactionTimestamp(): Flow<Long?> = flowOf(items.minOfOrNull { it.occurredAt })
        override suspend fun getEarliestTransactionTimestamp(): Long? = items.minOfOrNull { it.occurredAt }
        override fun observeRecentTransactions(limit: Int): Flow<List<Transaction>> = flowOf(items.take(limit))
        override suspend fun getTransactionById(id: Long): Transaction? = items.firstOrNull { it.id == id }
        override suspend fun recordTransactionAtomically(transaction: Transaction): Long = 1L
        override suspend fun transferBetweenWalletsAtomically(transfer: Transaction): Long = 1L
        override suspend fun editTransactionAtomically(updatedTransaction: Transaction) = Unit
        override suspend fun deleteTransactionAtomically(transactionId: Long) = Unit
    }

    private class FakeExportWalletRepository(
        private val wallets: List<Wallet>,
    ) : WalletRepository {
        override fun observeActiveWallets(): Flow<List<Wallet>> = flowOf(wallets.filterNot { it.isArchived })
        override fun observeWalletById(id: Long): Flow<Wallet?> = flowOf(wallets.firstOrNull { it.id == id })
        override fun observeHasAnyWallet(): Flow<Boolean> = flowOf(wallets.isNotEmpty())
        override suspend fun getActiveWallets(): List<Wallet> = wallets.filterNot { it.isArchived }
        override suspend fun getWalletById(id: Long): Wallet? = wallets.firstOrNull { it.id == id }
        override suspend fun createWallet(wallet: Wallet): Long = wallet.id
        override suspend fun updateWallet(wallet: Wallet) = Unit
        override suspend fun archiveWalletAtomically(walletId: Long) = Unit
    }
}
