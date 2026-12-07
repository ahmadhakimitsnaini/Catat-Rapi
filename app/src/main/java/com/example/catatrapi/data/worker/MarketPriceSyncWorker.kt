package com.example.catatrapi.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.catatrapi.domain.usecase.SyncPortfolioMarketPricesUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Worker periodik sinkronisasi harga pasar portofolio (IV-07 & Bagian 2.5 PRD).
 * Dijadwalkan dengan constraint [androidx.work.NetworkType.CONNECTED] dan backoff eksponensial.
 * Kegagalan jaringan tidak pernah menghapus harga terakhir di Room.
 */
@HiltWorker
class MarketPriceSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val syncPortfolioMarketPricesUseCase: SyncPortfolioMarketPricesUseCase,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val summary = syncPortfolioMarketPricesUseCase()
            val allFailed = summary.totalRequested > 0 &&
                summary.updatedCount == 0 &&
                summary.failedCount > 0

            if (allFailed && runAttemptCount < MAX_RETRY_ATTEMPTS) {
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
