package com.example.catatrapi.ui.notifications

import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.ExecutedRecurringTransaction
import com.example.catatrapi.domain.model.GoalImpactWarning
import com.example.catatrapi.domain.model.SkippedRecurringTransaction
import com.example.catatrapi.domain.repository.AlertNotificationSink
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter kompatibilitas yang mendelegasikan seluruh notifikasi lokal ke [NotificationHelper].
 */
@Singleton
class LocalAlertNotifier @Inject constructor(
    private val notificationHelper: NotificationHelper,
) : AlertNotificationSink {

    override fun notifyBudgetThreshold(evaluation: CategoryBudgetEvaluation) {
        notificationHelper.notifyBudgetThreshold(evaluation)
    }

    override fun notifyHighPriorityImpactWarning(warning: GoalImpactWarning) {
        notificationHelper.notifyHighPriorityImpactWarning(warning)
    }

    override fun notifyRecurringTransactionExecuted(item: ExecutedRecurringTransaction) {
        notificationHelper.notifyRecurringTransactionExecuted(item)
    }

    override fun notifyRecurringTransactionSkipped(item: SkippedRecurringTransaction) {
        notificationHelper.notifyRecurringTransactionSkipped(item)
    }

    companion object {
        const val CHANNEL_BUDGET_ALERTS = NotificationHelper.CHANNEL_BUDGET_ALERTS
        const val CHANNEL_IMPACT_WARNINGS = NotificationHelper.CHANNEL_IMPACT_WARNINGS
        const val CHANNEL_RECURRING_TRANSACTIONS = NotificationHelper.CHANNEL_RECURRING_TRANSACTIONS
    }
}
