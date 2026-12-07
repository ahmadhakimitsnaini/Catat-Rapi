package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.IoDispatcher
import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.RecurringExecutionSummary
import com.example.catatrapi.domain.repository.AlertNotificationSink
import com.example.catatrapi.domain.repository.SavingGoalRepository
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Laporan ringkas eksekusi evaluasi keuangan harian di latar belakang (Sprint 9).
 */
data class DailyFinancialEvaluationReport(
    val recurringSummary: RecurringExecutionSummary = RecurringExecutionSummary(),
    val triggeredBudgetAlerts: List<CategoryBudgetEvaluation> = emptyList(),
    val netWorthSnapshotRecorded: Boolean = false,
    val goalsReevaluatedCount: Int = 0,
    val stepErrors: List<String> = emptyList(),
) {
    val hasErrors: Boolean get() = stepErrors.isNotEmpty()
}

/**
 * Orkestrator evaluasi keuangan harian untuk [com.example.catatrapi.data.worker.DailyFinancialEvaluationWorker]:
 * 1. Eksekusi jadwal `RecurringTransactions` yang sudah jatuh tempo (`FT-07`).
 * 2. Evaluasi batas anggaran kategori 80% & 100% bulan berjalan + kirim notifikasi (`FT-05`).
 * 3. Rekam snapshot harian ke `NetWorthSnapshots` (`DB-04`).
 * 4. Evaluasi ulang status seluruh `SavingGoals` aktif saat pergantian hari (`GS-03`).
 *
 * Setiap tahap diisolasi agar kegagalan pada satu tahap tidak membatalkan tahap lainnya.
 */
class RunDailyFinancialEvaluationUseCase @Inject constructor(
    private val executeDueRecurringTransactionsUseCase: ExecuteDueRecurringTransactionsUseCase,
    private val evaluateCategoryBudgetUseCase: EvaluateCategoryBudgetUseCase,
    private val calculateNetWorthUseCase: CalculateNetWorthUseCase,
    private val savingGoalRepository: SavingGoalRepository,
    private val alertNotificationSink: AlertNotificationSink,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DailyFinancialEvaluationReport = withContext(ioDispatcher) {
        val errors = mutableListOf<String>()

        // 1. FT-07: Eksekusi transaksi berulang jatuh tempo terlebih dahulu agar saldo & transaksi terbaru masuk evaluasi
        val recurringSummary = runCatching {
            executeDueRecurringTransactionsUseCase(now = now, zoneId = zoneId)
        }.getOrElse { err ->
            errors.add("recurring:${err.javaClass.simpleName}")
            RecurringExecutionSummary()
        }

        // 2. FT-05: Evaluasi batas anggaran kategori bulan berjalan (80% & 100%)
        val triggeredBudgets = runCatching {
            val currentMonth = YearMonth.from(Instant.ofEpochMilli(now).atZone(zoneId))
            val evaluations = evaluateCategoryBudgetUseCase.evaluateAndPersistFlagsForMonth(
                yearMonth = currentMonth,
                now = now,
                zoneId = zoneId,
            )
            evaluations
                .filter { it.shouldTrigger80Alert || it.shouldTrigger100Alert }
                .onEach { eval -> alertNotificationSink.notifyBudgetThreshold(eval) }
        }.getOrElse { err ->
            errors.add("budget:${err.javaClass.simpleName}")
            emptyList()
        }

        // 3. DB-04: Rekam snapshot harian Net Worth
        val snapshotRecorded = runCatching {
            val summary = calculateNetWorthUseCase(
                nowProvider = { now },
                zoneId = zoneId,
            ).first()
            calculateNetWorthUseCase.recordSnapshot(
                summary = summary,
                now = now,
                zoneId = zoneId,
            )
            true
        }.getOrElse { err ->
            errors.add("net_worth_snapshot:${err.javaClass.simpleName}")
            false
        }

        // 4. GS-03: Evaluasi ulang status seluruh SavingGoals aktif saat pergantian hari
        val goalsCount = runCatching {
            savingGoalRepository.recalculateAllActiveGoalStatuses(now = now)
        }.getOrElse { err ->
            errors.add("saving_goals:${err.javaClass.simpleName}")
            0
        }

        DailyFinancialEvaluationReport(
            recurringSummary = recurringSummary,
            triggeredBudgetAlerts = triggeredBudgets,
            netWorthSnapshotRecorded = snapshotRecorded,
            goalsReevaluatedCount = goalsCount,
            stepErrors = errors,
        )
    }
}
