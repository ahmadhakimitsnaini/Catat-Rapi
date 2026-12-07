package com.example.catatrapi.data.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Penjadwal terpusat WorkManager CatatRapi (Sprint 9).
 * Menggunakan [ExistingPeriodicWorkPolicy.KEEP] agar jadwal tidak ter-reset setiap cold start.
 */
object WorkManagerScheduler {

    const val MARKET_PRICE_SYNC_WORK_NAME = "catatrapi_market_price_sync"
    const val DAILY_FINANCIAL_EVALUATION_WORK_NAME = "catatrapi_daily_financial_evaluation"

    const val TAG_MARKET_PRICE_SYNC = "market_price_sync"
    const val TAG_DAILY_FINANCIAL_EVALUATION = "daily_financial_evaluation"

    const val MARKET_PRICE_SYNC_INTERVAL_HOURS = 6L
    const val MARKET_PRICE_SYNC_BACKOFF_MINUTES = 15L

    const val DAILY_EVALUATION_INTERVAL_HOURS = 24L
    const val DAILY_EVALUATION_BACKOFF_MINUTES = 30L

    fun buildMarketPriceSyncRequest(): PeriodicWorkRequest {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        return PeriodicWorkRequestBuilder<MarketPriceSyncWorker>(
            MARKET_PRICE_SYNC_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                MARKET_PRICE_SYNC_BACKOFF_MINUTES,
                TimeUnit.MINUTES,
            )
            .addTag(TAG_MARKET_PRICE_SYNC)
            .build()
    }

    fun buildDailyFinancialEvaluationRequest(): PeriodicWorkRequest {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()

        return PeriodicWorkRequestBuilder<DailyFinancialEvaluationWorker>(
            DAILY_EVALUATION_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                DAILY_EVALUATION_BACKOFF_MINUTES,
                TimeUnit.MINUTES,
            )
            .addTag(TAG_DAILY_FINANCIAL_EVALUATION)
            .build()
    }

    fun schedulePeriodicWork(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        workManager.enqueueUniquePeriodicWork(
            MARKET_PRICE_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            buildMarketPriceSyncRequest(),
        )
        workManager.enqueueUniquePeriodicWork(
            DAILY_FINANCIAL_EVALUATION_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            buildDailyFinancialEvaluationRequest(),
        )
    }
}
