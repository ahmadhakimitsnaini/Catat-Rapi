package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.RecurringExecutionSummary
import com.example.catatrapi.domain.repository.AlertNotificationSink
import com.example.catatrapi.domain.repository.RecurringTransactionRepository
import java.time.ZoneId
import javax.inject.Inject

/**
 * FT-07: Menjalankan seluruh jadwal transaksi berulang yang jatuh tempo (`next_run_at <= now`)
 * dalam transaksi Room atomik per jadwal, lalu mengirim notifikasi lokal atas hasilnya.
 */
class ExecuteDueRecurringTransactionsUseCase @Inject constructor(
    private val recurringTransactionRepository: RecurringTransactionRepository,
    private val alertNotificationSink: AlertNotificationSink,
) {
    suspend operator fun invoke(
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): RecurringExecutionSummary {
        val summary = recurringTransactionRepository.executeDueSchedulesAtomically(
            now = now,
            zoneId = zoneId,
        )
        summary.executedItems.forEach { executed ->
            alertNotificationSink.notifyRecurringTransactionExecuted(executed)
        }
        summary.skippedItems.forEach { skipped ->
            alertNotificationSink.notifyRecurringTransactionSkipped(skipped)
        }
        return summary
    }
}
