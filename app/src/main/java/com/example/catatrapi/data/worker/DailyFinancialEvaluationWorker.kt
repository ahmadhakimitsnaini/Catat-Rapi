package com.example.catatrapi.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.catatrapi.domain.usecase.RunDailyFinancialEvaluationUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Worker periodik harian (offline-first) untuk menjalankan evaluasi keuangan otomatis (Sprint 9):
 * - FT-07: Eksekusi jadwal `RecurringTransactions` jatuh tempo dalam `@Transaction`.
 * - FT-05: Evaluasi batas anggaran kategori 80% & 100% dan kirim notifikasi lokal.
 * - DB-04: Rekam snapshot harian ke `NetWorthSnapshots`.
 * - GS-03: Evaluasi ulang status seluruh `SavingGoals` aktif saat pergantian hari.
 */
@HiltWorker
class DailyFinancialEvaluationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val runDailyFinancialEvaluationUseCase: RunDailyFinancialEvaluationUseCase,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val report = runDailyFinancialEvaluationUseCase()
            if (report.hasErrors && !report.netWorthSnapshotRecorded && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.success()
            }
        }.getOrElse {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    companion object {
        const val MAX_RETRY_ATTEMPTS = 3
    }
}
