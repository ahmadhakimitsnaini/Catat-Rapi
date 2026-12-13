package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.MonthlyExportReport
import com.example.catatrapi.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * DB-05: Pemformat laporan bulanan CatatRapi ke format CSV (RFC 4180) dengan perlindungan
 * terhadap CSV formula injection dan dukungan UTF-8 untuk Excel/Google Sheets.
 */
object MonthlyReportCsvFormatter {

    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val GENERATED_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    fun format(
        report: MonthlyExportReport,
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeUtf8Bom: Boolean = true,
    ): String {
        val sb = StringBuilder(4096)
        if (includeUtf8Bom) {
            sb.append('\uFEFF')
        }

        // Bagian 1: Ringkasan Bulanan
        sb.appendLine("RINGKASAN LAPORAN BULANAN CATATRAPI")
        sb.appendLine("Periode,${escapeText(report.yearMonth.toString())}")
        sb.appendLine("Dibuat Pada,${escapeText(formatTimestamp(report.generatedAtMillis, GENERATED_FMT, zoneId))}")
        sb.appendLine("Total Pemasukan (IDR),${formatPlainAmount(report.totalIncome)}")
        sb.appendLine("Total Pengeluaran (IDR),${formatPlainAmount(report.totalExpense)}")
        sb.appendLine("Arus Kas Bersih (IDR),${formatPlainAmount(report.netCashflow)}")
        sb.appendLine(
            "Savings Rate (%),${
                report.savingsRatePercent?.setScale(2, RoundingMode.HALF_UP)?.toPlainString() ?: "-"
            }"
        )
        sb.appendLine("Jumlah Transaksi,${report.transactions.size}")
        sb.appendLine()

        // Bagian 2: Pengeluaran per Kategori
        sb.appendLine("PENGELUARAN PER KATEGORI")
        sb.appendLine("Peringkat,Kategori,Nominal (IDR),Persentase (%)")
        if (report.categoryBreakdown.isEmpty()) {
            sb.appendLine("-,Belum ada pengeluaran pada periode ini,0,0.00")
        } else {
            for (item in report.categoryBreakdown) {
                sb.append(item.rank).append(',')
                    .append(escapeText(item.category.labelId)).append(',')
                    .append(formatPlainAmount(item.amount)).append(',')
                    .append(item.percentage.setScale(2, RoundingMode.HALF_UP).toPlainString())
                    .appendLine()
            }
        }
        sb.appendLine()

        // Bagian 3: Daftar Transaksi
        sb.appendLine("DAFTAR TRANSAKSI")
        sb.appendLine("Tanggal,Waktu,Tipe,Kategori,Dompet,Dompet Tujuan,Nominal (IDR),Biaya Admin (IDR),Catatan")
        for (row in report.transactions) {
            val zoned = Instant.ofEpochMilli(row.occurredAt).atZone(zoneId)
            sb.append(DATE_FMT.format(zoned)).append(',')
                .append(TIME_FMT.format(zoned)).append(',')
                .append(escapeText(row.type.toIndonesianLabel())).append(',')
                .append(escapeText(row.categoryLabel)).append(',')
                .append(escapeText(row.walletName)).append(',')
                .append(escapeText(row.toWalletName ?: "-")).append(',')
                .append(formatPlainAmount(row.amount)).append(',')
                .append(formatPlainAmount(row.fee)).append(',')
                .append(escapeText(row.note))
                .appendLine()
        }

        return sb.toString()
    }

    internal fun escapeText(value: String): String {
        val cleaned = value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        // Cegah formula injection saat dibuka di Excel/Sheets (=, +, -, @, tab)
        val formulaSafe = if (cleaned.isNotEmpty() && cleaned[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$cleaned"
        } else {
            cleaned
        }
        val needsQuotes = formulaSafe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${formulaSafe.replace("\"", "\"\"")}\""
        } else {
            formulaSafe
        }
    }

    private fun formatPlainAmount(value: BigDecimal): String =
        value.setScale(0, RoundingMode.HALF_UP).toPlainString()

    private fun formatTimestamp(epochMillis: Long, formatter: DateTimeFormatter, zoneId: ZoneId): String =
        formatter.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))

    private fun TransactionType.toIndonesianLabel(): String = when (this) {
        TransactionType.INCOME -> "Pemasukan"
        TransactionType.EXPENSE -> "Pengeluaran"
        TransactionType.TRANSFER -> "Transfer"
        TransactionType.INVESTMENT_BUY -> "Beli Investasi"
        TransactionType.INVESTMENT_SELL -> "Jual Investasi"
    }
}
