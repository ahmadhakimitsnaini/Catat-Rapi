package com.example.catatrapi.domain.usecase

import com.example.catatrapi.data.remote.api.MarketPriceFetchRequest
import com.example.catatrapi.data.remote.api.MarketPriceFetchResult
import com.example.catatrapi.data.remote.api.MarketPriceRemoteDataSource
import com.example.catatrapi.domain.model.AssetPriceSyncOutcome
import com.example.catatrapi.domain.model.AssetSyncStatus
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.EffectivePriceSource
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.MarketPriceSyncSummary
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Uji Unit Sprint 8 (IV-07 & Bagian 2.5 Offline-First):
 * - Harga API disimpan ke Room dengan `lastPrice`, `lastPriceAt`, `priceSource = PriceSource.API`
 * - UI/Observer membaca perubahan secara reaktif dari repository/Room Flow
 * - Kegagalan jaringan tidak pernah menghapus atau menolkan harga terakhir (API cache maupun MANUAL)
 * - Hierarki fallback harga Bagian 2.5 tetap konsisten saat offline
 */
class SyncPortfolioMarketPricesUseCaseTest {

    private class FakeSyncablePortfolioRepository(
        initialAssets: List<Portfolio>,
        private val remoteDataSource: MarketPriceRemoteDataSource,
    ) : PortfolioRepository {

        private val assetsFlow = MutableStateFlow(initialAssets)
        val capturedRequests = mutableListOf<MarketPriceFetchRequest>()

        override fun observePortfolios(): Flow<List<Portfolio>> = assetsFlow
        override suspend fun getPortfolios(): List<Portfolio> = assetsFlow.value
        override fun observePortfolioById(id: Long): Flow<Portfolio?> =
            assetsFlow.map { list -> list.firstOrNull { it.id == id } }
        override suspend fun getPortfolioById(id: Long): Portfolio? =
            assetsFlow.value.firstOrNull { it.id == id }
        override suspend fun getPortfolioByAssetTypeAndSymbol(assetType: AssetType, symbol: String): Portfolio? =
            assetsFlow.value.firstOrNull { it.assetType == assetType && it.symbol == symbol }

        override suspend fun syncMarketPrices(now: Long): MarketPriceSyncSummary {
            val current = assetsFlow.value
            if (current.isEmpty()) return MarketPriceSyncSummary(syncedAtMillis = now)

            val requests = current.map {
                MarketPriceFetchRequest(
                    portfolioId = it.id,
                    assetType = it.assetType,
                    symbol = it.symbol,
                    unit = it.unit,
                )
            }
            capturedRequests.addAll(requests)

            val fetchResults = runCatching {
                remoteDataSource.fetchPrices(requests, now)
            }.getOrElse { err ->
                val failed = current.map {
                    AssetPriceSyncOutcome(
                        portfolioId = it.id,
                        symbol = it.symbol,
                        status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                        message = err.message,
                    )
                }
                return MarketPriceSyncSummary(
                    totalRequested = current.size,
                    failedCount = failed.size,
                    outcomes = failed,
                    syncedAtMillis = now,
                )
            }

            return applyResults(current, fetchResults, now)
        }

        override suspend fun syncAssetMarketPrice(portfolioId: Long, now: Long): AssetPriceSyncOutcome {
            val target = getPortfolioById(portfolioId)
                ?: throw DomainException.PortfolioAssetNotFoundException()
            val req = MarketPriceFetchRequest(target.id, target.assetType, target.symbol, target.unit)
            capturedRequests.add(req)

            val fetchResults = runCatching {
                remoteDataSource.fetchPrices(listOf(req), now)
            }.getOrElse { err ->
                return AssetPriceSyncOutcome(
                    portfolioId = target.id,
                    symbol = target.symbol,
                    status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                    message = err.message,
                )
            }

            return applyResults(listOf(target), fetchResults, now).outcomes.first()
        }

        private fun applyResults(
            targets: List<Portfolio>,
            fetchResults: Map<Long, MarketPriceFetchResult>,
            now: Long,
        ): MarketPriceSyncSummary {
            val updatesById = mutableMapOf<Long, MarketPriceFetchResult.Success>()
            val outcomes = targets.map { asset ->
                when (val result = fetchResults[asset.id]) {
                    is MarketPriceFetchResult.Success -> {
                        if (result.priceIdr.signum() > 0) {
                            updatesById[asset.id] = result
                            AssetPriceSyncOutcome(
                                portfolioId = asset.id,
                                symbol = asset.symbol,
                                status = AssetSyncStatus.UPDATED,
                                updatedPrice = result.priceIdr,
                                updatedAt = result.fetchedAtMillis,
                                providerName = result.providerName,
                            )
                        } else {
                            AssetPriceSyncOutcome(
                                portfolioId = asset.id,
                                symbol = asset.symbol,
                                status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                                message = "Invalid non-positive price",
                            )
                        }
                    }
                    is MarketPriceFetchResult.Unsupported -> AssetPriceSyncOutcome(
                        portfolioId = asset.id,
                        symbol = asset.symbol,
                        status = AssetSyncStatus.SKIPPED_UNSUPPORTED,
                        message = result.reason,
                    )
                    is MarketPriceFetchResult.Failure -> AssetPriceSyncOutcome(
                        portfolioId = asset.id,
                        symbol = asset.symbol,
                        status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                        message = result.reason,
                    )
                    null -> AssetPriceSyncOutcome(
                        portfolioId = asset.id,
                        symbol = asset.symbol,
                        status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                        message = "No response",
                    )
                }
            }

            if (updatesById.isNotEmpty()) {
                assetsFlow.value = assetsFlow.value.map { asset ->
                    val success = updatesById[asset.id]
                    if (success != null) {
                        asset.copy(
                            lastPrice = success.priceIdr,
                            lastPriceAt = success.fetchedAtMillis,
                            priceSource = PriceSource.API,
                        )
                    } else {
                        asset
                    }
                }
            }

            return MarketPriceSyncSummary(
                totalRequested = targets.size,
                updatedCount = outcomes.count { it.status == AssetSyncStatus.UPDATED },
                skippedCount = outcomes.count { it.status == AssetSyncStatus.SKIPPED_UNSUPPORTED },
                failedCount = outcomes.count { it.status == AssetSyncStatus.FAILED_PRESERVED_CACHE },
                outcomes = outcomes,
                syncedAtMillis = now,
            )
        }

        override suspend fun addPortfolioAssetAtomically(portfolio: Portfolio): Long =
            throw UnsupportedOperationException()
        override suspend fun updateManualAssetPriceAtomically(portfolioId: Long, newPrice: BigDecimal, updatedAt: Long): Portfolio =
            throw UnsupportedOperationException()
        override suspend fun buyAssetAtomically(request: BuyInvestmentAssetRequest): BuyAssetResult =
            throw UnsupportedOperationException()
        override suspend fun sellAssetAtomically(request: SellInvestmentAssetRequest): SellAssetResult =
            throw UnsupportedOperationException()
        override fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>> = MutableStateFlow(emptyList())
        override suspend fun getInvestmentLogs(portfolioId: Long): List<InvestmentLog> = emptyList()
    }

    @Test
    fun `IV-07 successful API sync writes PriceSource API to Room and updates reactive valuation`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val now = 1_760_000_500_000L
        val bbca = Portfolio(
            id = 1L,
            assetType = AssetType.STOCK,
            symbol = "BBCA",
            name = "Bank BCA",
            unit = "lot",
            quantity = BigDecimal("5"),
            avgBuyPrice = BigDecimal("900000"),
            lastPrice = BigDecimal("920000"),
            lastPriceAt = 1_759_000_000_000L,
            priceSource = PriceSource.MANUAL,
        )

        val remote = object : MarketPriceRemoteDataSource {
            override suspend fun fetchPrices(
                requests: List<MarketPriceFetchRequest>,
                nowMillis: Long,
            ): Map<Long, MarketPriceFetchResult> = mapOf(
                1L to MarketPriceFetchResult.Success(
                    portfolioId = 1L,
                    priceIdr = BigDecimal("1000000"),
                    fetchedAtMillis = nowMillis,
                    providerName = "Yahoo Finance (IDX)",
                )
            )
        }

        val repo = FakeSyncablePortfolioRepository(listOf(bbca), remote)
        val syncUseCase = SyncPortfolioMarketPricesUseCase(repo, dispatcher)
        val valuationUseCase = CalculatePortfolioValuationUseCase(repo)

        val summary = syncUseCase(now = now)
        assertTrue(summary.isAllSucceeded)
        assertEquals(1, summary.updatedCount)

        val valuation = valuationUseCase.observeAssetValuation(1L, nowProvider = { now }).first()!!
        assertEquals(PriceSource.API, valuation.portfolio.priceSource)
        assertEquals(EffectivePriceSource.CACHED_API, valuation.effectivePriceSource)
        assertEquals(0, BigDecimal("1000000").compareTo(valuation.marketPrice))
        assertEquals(now, valuation.priceAt)
        assertEquals(0, BigDecimal("500000").compareTo(valuation.floatingPl))
    }

    @Test
    fun `offline network failure never deletes or zeroes cached API, manual, or estimate prices`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val now = 1_760_500_000_000L
        val cachedApiAsset = Portfolio(
            id = 1L,
            assetType = AssetType.STOCK,
            symbol = "BBCA",
            name = "Bank BCA",
            unit = "lot",
            quantity = BigDecimal("2"),
            avgBuyPrice = BigDecimal("900000"),
            lastPrice = BigDecimal("980000"),
            lastPriceAt = now - (30L * 60L * 60L * 1000L), // >24 jam -> stale
            priceSource = PriceSource.API,
        )
        val manualAsset = Portfolio(
            id = 2L,
            assetType = AssetType.MUTUAL_FUND,
            symbol = "RDPU-SUCOR",
            name = "Sucorinvest Money Market",
            unit = "unit",
            quantity = BigDecimal("1000"),
            avgBuyPrice = BigDecimal("1500"),
            lastPrice = BigDecimal("1620"),
            lastPriceAt = now - (2L * 60L * 60L * 1000L),
            priceSource = PriceSource.MANUAL,
        )
        val noPriceAsset = Portfolio(
            id = 3L,
            assetType = AssetType.CRYPTO,
            symbol = "BTC",
            name = "Bitcoin",
            unit = "koin",
            quantity = BigDecimal("0.01"),
            avgBuyPrice = BigDecimal("1400000000"),
            lastPrice = null,
            lastPriceAt = null,
            priceSource = PriceSource.MANUAL,
        )

        val offlineRemote = object : MarketPriceRemoteDataSource {
            override suspend fun fetchPrices(
                requests: List<MarketPriceFetchRequest>,
                nowMillis: Long,
            ): Map<Long, MarketPriceFetchResult> {
                throw java.io.IOException("No internet connection")
            }
        }

        val repo = FakeSyncablePortfolioRepository(
            initialAssets = listOf(cachedApiAsset, manualAsset, noPriceAsset),
            remoteDataSource = offlineRemote,
        )
        val syncUseCase = SyncPortfolioMarketPricesUseCase(repo, dispatcher)
        val valuationUseCase = CalculatePortfolioValuationUseCase(repo)

        val summary = syncUseCase(now = now)
        assertEquals(3, summary.totalRequested)
        assertEquals(0, summary.updatedCount)
        assertEquals(3, summary.failedCount)

        // Pastikan harga tersimpan di Room tetap utuh dan hierarki fallback Bagian 2.5 bekerja
        val valuationSummary = valuationUseCase.observeSummary(nowProvider = { now }).first()
        val v1 = valuationSummary.assets.first { it.portfolio.id == 1L }
        val v2 = valuationSummary.assets.first { it.portfolio.id == 2L }
        val v3 = valuationSummary.assets.first { it.portfolio.id == 3L }

        assertEquals(EffectivePriceSource.CACHED_API, v1.effectivePriceSource)
        assertEquals(0, BigDecimal("980000").compareTo(v1.marketPrice))
        assertTrue(v1.isPriceStale)

        assertEquals(EffectivePriceSource.MANUAL, v2.effectivePriceSource)
        assertEquals(0, BigDecimal("1620").compareTo(v2.marketPrice))

        assertEquals(EffectivePriceSource.ESTIMATE, v3.effectivePriceSource)
        assertEquals(0, BigDecimal("1400000000").compareTo(v3.marketPrice))
        assertNull(v3.portfolio.lastPrice)
    }

    @Test
    fun `syncSingleAsset validates portfolioId and preserves cache on invalid zero price`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gold = Portfolio(
            id = 10L,
            assetType = AssetType.GOLD,
            symbol = "ANTM",
            name = "Emas Antam",
            unit = "gram",
            quantity = BigDecimal("5"),
            avgBuyPrice = BigDecimal("1300000"),
            lastPrice = BigDecimal("1350000"),
            lastPriceAt = 1_760_000_000_000L,
            priceSource = PriceSource.MANUAL,
        )

        val zeroPriceRemote = object : MarketPriceRemoteDataSource {
            override suspend fun fetchPrices(
                requests: List<MarketPriceFetchRequest>,
                nowMillis: Long,
            ): Map<Long, MarketPriceFetchResult> = mapOf(
                10L to MarketPriceFetchResult.Success(
                    portfolioId = 10L,
                    priceIdr = BigDecimal.ZERO,
                    fetchedAtMillis = nowMillis,
                    providerName = "Yahoo Finance Spot Gold",
                )
            )
        }

        val repo = FakeSyncablePortfolioRepository(listOf(gold), zeroPriceRemote)
        val syncUseCase = SyncPortfolioMarketPricesUseCase(repo, dispatcher)

        try {
            syncUseCase.syncSingleAsset(portfolioId = 0L)
            fail("Seharusnya menolak portfolioId <= 0.")
        } catch (_: DomainException.PortfolioAssetNotFoundException) {
            // expected
        }

        val outcome = syncUseCase.syncSingleAsset(portfolioId = 10L, now = 1_760_001_000_000L)
        assertEquals(AssetSyncStatus.FAILED_PRESERVED_CACHE, outcome.status)
        assertEquals(0, BigDecimal("1350000").compareTo(repo.getPortfolioById(10L)!!.lastPrice))
        assertEquals(PriceSource.MANUAL, repo.getPortfolioById(10L)!!.priceSource)
    }
}
