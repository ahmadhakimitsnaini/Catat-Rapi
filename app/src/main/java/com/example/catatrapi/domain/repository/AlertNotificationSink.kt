package com.example.catatrapi.domain.repository

import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.ExecutedRecurringTransaction
import com.example.catatrapi.domain.model.GoalImpactWarning
import com.example.catatrapi.domain.model.SkippedRecurringTransaction

/**
 * Kontrak pengiriman notifikasi lokal untuk:
 * - Peringatan Anggaran Kategori 80%/100% (FT-05)
 * - Impact Warning Target Tabungan prioritas tinggi (GS-04)
 * - Eksekusi & kegagalan Transaksi Berulang (FT-07)
 *
 * Memisahkan Domain layer dari API NotificationManager Android.
 */
interface AlertNotificationSink {
    fun notifyBudgetThreshold(evaluation: CategoryBudgetEvaluation)
    fun notifyHighPriorityImpactWarning(warning: GoalImpactWarning)
    fun notifyRecurringTransactionExecuted(item: ExecutedRecurringTransaction) {}
    fun notifyRecurringTransactionSkipped(item: SkippedRecurringTransaction) {}
}
