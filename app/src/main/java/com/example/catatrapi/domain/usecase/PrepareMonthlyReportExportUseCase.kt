package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.IoDispatcher
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.TransactionRepository
import com.example.catatrapi.domain.repository.WalletRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Paket data lengkap untuk ekspor laporan bulanan (CSV/PDF) pada fitur DB-05.
 */
data class MonthlyReportExportData(
    val selectedMonth: YearMonth,
    val report: AnalyticsReport,
    val transactions: List<Transaction>,
    val walletNamesById: Map<Long, String>,
    val generatedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Mengumpulkan daftar transaksi bulan terpilih dan peta nama dompet (termasuk dompet terarsip)
 * untuk keperluan ekspor laporan bulanan (DB-05).
 */
class PrepareMonthlyReportExportUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val walletRepository: WalletRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(
        report: AnalyticsReport,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): MonthlyReportExportData = withContext(ioDispatcher) {
        val month = report.selectedMonth
        val startMillis = month.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = month.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

        val transactions = transactionRepository.getTransactionsInRange(startMillis, endMillis)
            .sortedBy { it.occurredAt }

        val walletNames = walletRepository.getActiveWallets()
            .associate { it.id to it.name }
            .toMutableMap()

        val referencedWalletIds = buildSet {
            for (tx in transactions) {
                add(tx.walletId)
                tx.toWalletId?.let(::add)
            }
        }
        for (walletId in referencedWalletIds) {
            if (walletId !in walletNames) {
                walletRepository.getWalletById(walletId)?.let { wallet ->
                    walletNames[walletId] = wallet.name
                }
            }
        }

        MonthlyReportExportData(
            selectedMonth = month,
            report = report,
            transactions = transactions,
            walletNamesById = walletNames,
            generatedAtMillis = nowMillis,
        )
    }
}

/**
 * Formatter CSV murni Kotlin (RFC 4180 + UTF-8 BOM) untuk laporan bulanan CatatRapi (DB-05).
 */
object MonthlyReportCsvFormatter {

    private const val UTF8_BOM = "\uFEFF"
    private val DATE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun suggestedFileName(month: YearMonth, extension: String): String =
        "CatatRapi_Laporan_${month}.$extension"

    fun format(
        data: MonthlyReportExportData,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)

        val comparison = data.report.monthlyComparison
        val netCashflow = comparison.currentIncome.subtract(comparison.currentExpense)
        val savingsRateText = comparison.currentSavingsRatePercent
            ?.setScale(2, RoundingMode.HALF_UP)
            ?.toPlainString()
            ?.let { "$it%" }
            ?: "N/A"

        // Bagian 1: Ringkasan Bulanan
        sb.appendLine(row("BAGIAN", "RINGKASAN BULANAN"))
        sb.appendLine(row("Periode", data.selectedMonth.toString()))
        sb.appendLine(row("Total Pemasukan (IDR)", formatNumber(comparison.currentIncome)))
        sb.appendLine(row("Total Pengeluaran (IDR)", formatNumber(comparison.currentExpense)))
        sb.appendLine(row("Arus Kas Bersih (IDR)", formatNumber(netCashflow)))
        sb.appendLine(row("Tingkat Tabungan (Savings Rate)", savingsRateText))
        sb.appendLine(row("Total Nilai Pasar Investasi (IDR)", formatNumber(data.report.totalInvestmentMarketValue)))
        sb.appendLine(row("Floating P/L Investasi (IDR)", formatNumber(data.report.totalInvestmentFloatingPl)))
        sb.appendLine()

        // Bagian 2: Pengeluaran per Kategori
        sb.appendLine(row("BAGIAN", "PENGELUARAN PER KATEGORI"))
        sb.appendLine(row("Peringkat", "Kategori", "Nominal (IDR)", "Persentase (%)"))
        if (data.report.categoryExpenseBreakdown.isEmpty()) {
            sb.appendLine(row("-", "Belum ada pengeluaran kategori", "0", "0.00"))
        } else {
            for (item in data.report.categoryExpenseBreakdown) {
                sb.appendLine(
                    row(
                        item.rank.toString(),
                        item.category.labelId,
                        formatNumber(item.amount),
                        item.percentage.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    ),
                )
            }
        }
        sb.appendLine()

        // Bagian 3: Rincian Transaksi
        sb.appendLine(row("BAGIAN", "RINCIAN TRANSAKSI BULAN INI"))
        sb.appendLine(
            row(
                "Tanggal & Waktu",
                "Tipe",
                "Dompet",
                "Dompet Tujuan",
                "Kategori",
                "Nominal (IDR)",
                "Biaya Admin (IDR)",
                "Catatan",
            ),
        )
        for (tx in data.transactions) {
            val timestamp = Instant.ofEpochMilli(tx.occurredAt)
                .atZone(zoneId)
                .format(DATE_TIME_FMT)
            val walletName = data.walletNamesById[tx.walletId] ?: "Dompet #${tx.walletId}"
            val targetWalletName = tx.toWalletId?.let { id ->
                data.walletNamesById[id] ?: "Dompet #$id"
            }.orEmpty()
            val categoryLabel = tx.category?.labelId ?: "-"
            sb.appendLine(
                row(
                    timestamp,
                    formatTransactionType(tx.type),
                    walletName,
                    targetWalletName,
                    categoryLabel,
                    formatNumber(tx.amount),
                    formatNumber(tx.fee),
                    tx.note.orEmpty(),
                ),
            )
        }

        return sb.toString()
    }

    internal fun escapeCsvField(raw: String): String {
        val needsQuoting = raw.any { ch -> ch == ',' || ch == '"' || ch == '\n' || ch == '\r' }
        if (!needsQuoting) return raw
        return "\"${raw.replace("\"", "\"\"")}\""
    }

    private fun row(vararg fields: String): String =
        fields.joinToString(",") { escapeCsvField(it) }

    private fun formatNumber(value: BigDecimal): String =
        value.setScale(0, RoundingMode.HALF_UP).toPlainString()

    private fun formatTransactionType(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> "Pemasukan"
        TransactionType.EXPENSE -> "Pengeluaran"
        TransactionType.TRANSFER -> "Transfer"
        TransactionType.INVESTMENT_BUY -> "Beli Investasi"
        TransactionType.INVESTMENT_SELL -> "Jual Investasi"
    }
}
