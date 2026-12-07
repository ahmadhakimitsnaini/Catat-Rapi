package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.IoDispatcher
import com.example.catatrapi.domain.model.AssetPriceSyncOutcome
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.MarketPriceSyncSummary
import com.example.catatrapi.domain.repository.PortfolioRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * IV-07: Orkestrasi sinkronisasi harga pasar portofolio dari API eksternal ke Room (Offline-First).
 *
 * - Dijalankan di [IoDispatcher] agar tidak memblokir main thread.
 * - UI tetap membaca harga secara reaktif dari Room (Single Source of Truth).
 * - Kegagalan jaringan tidak pernah menghapus atau menolkan harga terakhir yang tersimpan di Room.
 */
class SyncPortfolioMarketPricesUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    /**
     * Sinkronisasi harga seluruh aset portofolio.
     */
    suspend operator fun invoke(
        now: Long = System.currentTimeMillis(),
    ): MarketPriceSyncSummary = withContext(ioDispatcher) {
        portfolioRepository.syncMarketPrices(now = now)
    }

    /**
     * Sinkronisasi harga satu aset portofolio tertentu.
     */
    suspend fun syncSingleAsset(
        portfolioId: Long,
        now: Long = System.currentTimeMillis(),
    ): AssetPriceSyncOutcome {
        if (portfolioId <= 0L) {
            throw DomainException.PortfolioAssetNotFoundException("ID aset portofolio tidak valid.")
        }
        return withContext(ioDispatcher) {
            portfolioRepository.syncAssetMarketPrice(portfolioId = portfolioId, now = now)
        }
    }
}
