package com.example.catatrapi.ui.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.ExecutedRecurringTransaction
import com.example.catatrapi.domain.model.GoalImpactWarning
import com.example.catatrapi.domain.model.SkippedRecurringTransaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.AlertNotificationSink
import com.example.catatrapi.ui.components.CurrencyFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.RoundingMode
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengelola notifikasi lokal CatatRapi (Sprint 9) dengan 3 Notification Channel terpisah:
 * 1. [CHANNEL_BUDGET_ALERTS]: Peringatan batas anggaran kategori 80% dan 100% (FT-05).
 * 2. [CHANNEL_IMPACT_WARNINGS]: Impact Warning prioritas tinggi saat target jatuh ke Tertunda (GS-04).
 * 3. [CHANNEL_RECURRING_TRANSACTIONS]: Status eksekusi otomatis / dilewatinya Transaksi Berulang (FT-07).
 */
@Singleton
class NotificationHelper @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AlertNotificationSink {

    init {
        ensureChannelsCreated()
    }

    override fun notifyBudgetThreshold(evaluation: CategoryBudgetEvaluation) {
        if (!hasNotificationPermission()) return

        val categoryLabel = evaluation.budget.category.labelId
        val limitText = CurrencyFormatter.format(evaluation.budget.limitAmount)
        val spentText = CurrencyFormatter.format(evaluation.spentAmount)
        val is100 = evaluation.shouldTrigger100Alert

        val title = if (is100) {
            "Anggaran $categoryLabel Terlampaui (${evaluation.usagePercentage}%)"
        } else {
            "Peringatan Anggaran $categoryLabel (${evaluation.usagePercentage}%)"
        }
        val body = "Pengeluaran $categoryLabel bulan ini mencapai $spentText dari batas $limitText."

        val notification = NotificationCompat.Builder(context, CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (is100) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        notifySafely(NOTIFICATION_ID_BUDGET_BASE + evaluation.budget.category.ordinal, notification)
    }

    override fun notifyHighPriorityImpactWarning(warning: GoalImpactWarning) {
        if (!hasNotificationPermission()) return

        val excessFormatted = CurrencyFormatter.format(
            warning.excessAmount.setScale(0, RoundingMode.HALF_UP),
        )
        val title = "Target \"${warning.goalName}\" Berubah Menjadi Tertunda!"
        val body =
            "Belanja hari ini $excessFormatted di atas rata-rata; target ${warning.goalName} mundur ${warning.delayDays} hari melewati tenggat."

        val notification = NotificationCompat.Builder(context, CHANNEL_IMPACT_WARNINGS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        notifySafely(NOTIFICATION_ID_IMPACT_BASE + warning.goalId.toInt(), notification)
    }

    override fun notifyRecurringTransactionExecuted(item: ExecutedRecurringTransaction) {
        if (!hasNotificationPermission()) return

        val label = item.schedule.note?.takeIf { it.isNotBlank() } ?: item.schedule.category.labelId
        val typeLabel = if (item.schedule.type == TransactionType.INCOME) "Pemasukan" else "Pengeluaran"
        val amountText = CurrencyFormatter.format(item.schedule.amount)
        val title = "Transaksi Berulang Tercatat: $label"
        val body =
            "$typeLabel $amountText (${item.schedule.frequency.labelId}) pada dompet ${item.walletName} telah dicatat otomatis."

        val notification = NotificationCompat.Builder(context, CHANNEL_RECURRING_TRANSACTIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        notifySafely(NOTIFICATION_ID_RECURRING_EXECUTED_BASE + item.schedule.id.toInt(), notification)
    }

    override fun notifyRecurringTransactionSkipped(item: SkippedRecurringTransaction) {
        if (!hasNotificationPermission()) return

        val label = item.schedule.note?.takeIf { it.isNotBlank() } ?: item.schedule.category.labelId
        val title = "Transaksi Berulang Dilewati: $label"
        val body = item.reason

        val notification = NotificationCompat.Builder(context, CHANNEL_RECURRING_TRANSACTIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        notifySafely(NOTIFICATION_ID_RECURRING_SKIPPED_BASE + item.schedule.id.toInt(), notification)
    }

    fun ensureChannelsCreated() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val budgetChannel = NotificationChannel(
            CHANNEL_BUDGET_ALERTS,
            "Peringatan Anggaran Kategori",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifikasi saat pengeluaran kategori mencapai 80% atau 100% batas anggaran bulanan"
        }

        val impactChannel = NotificationChannel(
            CHANNEL_IMPACT_WARNINGS,
            "Impact Warning Target Tabungan",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifikasi prioritas tinggi saat pengeluaran harian membuat status Target Tabungan jatuh ke Tertunda"
        }

        val recurringChannel = NotificationChannel(
            CHANNEL_RECURRING_TRANSACTIONS,
            "Transaksi Berulang",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifikasi saat transaksi berulang (gaji/langganan) tercatat otomatis atau dilewati karena saldo kurang"
        }

        manager.createNotificationChannel(budgetChannel)
        manager.createNotificationChannel(impactChannel)
        manager.createNotificationChannel(recurringChannel)
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun notifySafely(notificationId: Int, notification: android.app.Notification) {
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    companion object {
        const val CHANNEL_BUDGET_ALERTS = "catatrapi_budget_alerts"
        const val CHANNEL_IMPACT_WARNINGS = "catatrapi_impact_warnings"
        const val CHANNEL_RECURRING_TRANSACTIONS = "catatrapi_recurring_transactions"

        val ALL_CHANNEL_IDS: Set<String> = setOf(
            CHANNEL_BUDGET_ALERTS,
            CHANNEL_IMPACT_WARNINGS,
            CHANNEL_RECURRING_TRANSACTIONS,
        )

        private const val NOTIFICATION_ID_BUDGET_BASE = 41_000
        private const val NOTIFICATION_ID_IMPACT_BASE = 42_000
        private const val NOTIFICATION_ID_RECURRING_EXECUTED_BASE = 43_000
        private const val NOTIFICATION_ID_RECURRING_SKIPPED_BASE = 44_000
    }
}
