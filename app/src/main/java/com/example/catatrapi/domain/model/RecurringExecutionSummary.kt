package com.example.catatrapi.domain.model

/**
 * Detail satu jadwal transaksi berulang yang berhasil dieksekusi secara atomik.
 */
data class ExecutedRecurringTransaction(
    val schedule: RecurringTransaction,
    val createdTransactionId: Long,
    val walletName: String,
    val executedAt: Long,
    val nextRunAt: Long,
)

/**
 * Detail satu jadwal transaksi berulang yang dilewati (mis. saldo kurang atau dompet diarsipkan).
 */
data class SkippedRecurringTransaction(
    val schedule: RecurringTransaction,
    val walletName: String?,
    val reason: String,
)

/**
 * Ringkasan hasil eksekusi seluruh jadwal transaksi berulang yang sudah jatuh tempo.
 */
data class RecurringExecutionSummary(
    val executedItems: List<ExecutedRecurringTransaction> = emptyList(),
    val skippedItems: List<SkippedRecurringTransaction> = emptyList(),
) {
    val totalProcessed: Int get() = executedItems.size + skippedItems.size
    val hasExecutedExpense: Boolean
        get() = executedItems.any { it.schedule.type == TransactionType.EXPENSE }
}
