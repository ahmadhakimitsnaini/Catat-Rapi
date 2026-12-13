package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.DefaultDispatcher
import com.example.catatrapi.domain.model.ExportFormat
import com.example.catatrapi.domain.model.MonthlyExportReport
import com.example.catatrapi.domain.model.MonthlyExportTransactionRow
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.TransactionRepository
import com.example.catatrapi.domain.repository.WalletRepository
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * DB-05: Menyiapkan snapshot laporan keuangan bulanan (ringkasan arus kas, rincian kategori,
 * dan daftar transaksi terurut) untuk diekspor ke CSV atau PDF melalui SAF.
 */
class PrepareMonthlyExportReportUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val walletRepository: WalletRepository,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {

    suspend operator fun invoke(
        yearMonth: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowProvider: () -> Long = { System.currentTimeMillis() },
    ): MonthlyExportReport = withContext(defaultDispatcher) {
        val monthStart = yearMonth.atDay(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
        val monthEnd = yearMonth.plusMonths(1).atDay(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli() - 1L

        val transactions = transactionRepository.getTransactionsInRange(monthStart, monthEnd)
        val walletNameById = walletRepository.getActiveWallets()
            .associateTo(linkedMapOf()) { it.id to it.name }

        // Selesaikan nama dompet arsip yang mungkin masih muncul pada transaksi historis
        val missingIds = buildSet {
            for (tx in transactions) {
                if (tx.walletId !in walletNameById) add(tx.walletId)
                tx.toWalletId?.let { toId ->
                    if (toId !in walletNameById) add(toId)
                }
            }
        }
        for (walletId in missingIds) {
            walletRepository.getWalletById(walletId)?.let { wallet ->
                walletNameById[wallet.id] = if (wallet.isArchived) "${wallet.name} (Arsip)" else wallet.name
            }
        }

        buildReport(
            yearMonth = yearMonth,
            transactions = transactions,
            walletNameById = walletNameById,
            generatedAtMillis = nowProvider(),
        )
    }

    companion object {
        fun suggestedFileName(yearMonth: YearMonth, format: ExportFormat): String =
            "CatatRapi_Laporan_${yearMonth}.${format.extension}"

        fun buildReport(
            yearMonth: YearMonth,
            transactions: List<Transaction>,
            walletNameById: Map<Long, String>,
            generatedAtMillis: Long,
        ): MonthlyExportReport {
            val sortedTxs = transactions.sortedWith(
                compareBy<Transaction> { it.occurredAt }.thenBy { it.id }
            )
            val summary = CalculateMonthlyCashflowSummaryUseCase.summarize(sortedTxs)
            val savingsRate = BuildAnalyticsReportUseCase.calculateSavingsRatePercent(
                income = summary.totalIncome,
                expense = summary.totalExpense,
            )
            val categoryBreakdown = BuildAnalyticsReportUseCase.buildCategoryExpenseBreakdown(sortedTxs)

            val rows = sortedTxs.map { tx ->
                val categoryLabel = when (tx.type) {
                    TransactionType.TRANSFER -> "Transfer"
                    TransactionType.INVESTMENT_BUY -> "Beli Aset"
                    TransactionType.INVESTMENT_SELL -> "Jual Aset"
                    TransactionType.INCOME, TransactionType.EXPENSE -> tx.category?.labelId ?: "-"
                }
                MonthlyExportTransactionRow(
                    occurredAt = tx.occurredAt,
                    type = tx.type,
                    categoryLabel = categoryLabel,
                    walletName = walletNameById[tx.walletId] ?: "Dompet #${tx.walletId}",
                    toWalletName = tx.toWalletId?.let { walletNameById[it] ?: "Dompet #$it" },
                    amount = tx.amount,
                    fee = tx.fee,
                    note = tx.note?.trim().orEmpty(),
                )
            }

            return MonthlyExportReport(
                yearMonth = yearMonth,
                generatedAtMillis = generatedAtMillis,
                totalIncome = summary.totalIncome,
                totalExpense = summary.totalExpense,
                netCashflow = summary.totalIncome.subtract(summary.totalExpense),
                savingsRatePercent = savingsRate,
                categoryBreakdown = categoryBreakdown,
                transactions = rows,
            )
        }
    }
}
