package com.example.catatrapi.domain.model

import java.math.BigDecimal
import java.time.YearMonth

enum class ExportFormat(
    val mimeType: String,
    val extension: String,
    val label: String,
) {
    CSV(mimeType = "text/csv", extension = "csv", label = "CSV"),
    PDF(mimeType = "application/pdf", extension = "pdf", label = "PDF"),
}

data class MonthlyExportTransactionRow(
    val occurredAt: Long,
    val type: TransactionType,
    val categoryLabel: String,
    val walletName: String,
    val toWalletName: String?,
    val amount: BigDecimal,
    val fee: BigDecimal,
    val note: String,
)

data class MonthlyExportReport(
    val yearMonth: YearMonth,
    val generatedAtMillis: Long,
    val totalIncome: BigDecimal,
    val totalExpense: BigDecimal,
    val netCashflow: BigDecimal,
    val savingsRatePercent: BigDecimal?,
    val categoryBreakdown: List<CategoryExpenseRankItem>,
    val transactions: List<MonthlyExportTransactionRow>,
)
