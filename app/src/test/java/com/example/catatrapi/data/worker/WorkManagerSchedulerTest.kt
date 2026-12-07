package com.example.catatrapi.data.worker

import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import com.example.catatrapi.ui.notifications.NotificationHelper
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkManagerSchedulerTest {

    @Test
    fun `MarketPriceSyncWorker request enforces NetworkType CONNECTED and exponential backoff`() {
        val request = WorkManagerScheduler.buildMarketPriceSyncRequest()
        val spec = request.workSpec

        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(
            TimeUnit.MINUTES.toMillis(WorkManagerScheduler.MARKET_PRICE_SYNC_BACKOFF_MINUTES),
            spec.backoffDelayDuration,
        )
        assertEquals(
            TimeUnit.HOURS.toMillis(WorkManagerScheduler.MARKET_PRICE_SYNC_INTERVAL_HOURS),
            spec.intervalDuration,
        )
        assertTrue(request.tags.contains(WorkManagerScheduler.TAG_MARKET_PRICE_SYNC))
    }

    @Test
    fun `DailyFinancialEvaluationWorker request runs offline-first with 24h interval`() {
        val request = WorkManagerScheduler.buildDailyFinancialEvaluationRequest()
        val spec = request.workSpec

        assertEquals(NetworkType.NOT_REQUIRED, spec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(
            TimeUnit.HOURS.toMillis(WorkManagerScheduler.DAILY_EVALUATION_INTERVAL_HOURS),
            spec.intervalDuration,
        )
        assertTrue(request.tags.contains(WorkManagerScheduler.TAG_DAILY_FINANCIAL_EVALUATION))
    }

    @Test
    fun `NotificationHelper defines 3 distinct notification channels`() {
        assertEquals(3, NotificationHelper.ALL_CHANNEL_IDS.size)
        assertTrue(NotificationHelper.CHANNEL_BUDGET_ALERTS in NotificationHelper.ALL_CHANNEL_IDS)
        assertTrue(NotificationHelper.CHANNEL_IMPACT_WARNINGS in NotificationHelper.ALL_CHANNEL_IDS)
        assertTrue(NotificationHelper.CHANNEL_RECURRING_TRANSACTIONS in NotificationHelper.ALL_CHANNEL_IDS)
    }
}
