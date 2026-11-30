package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AssetValuation
import com.example.catatrapi.domain.model.EffectivePriceSource
import com.example.catatrapi.domain.model.MarketPriceQuote
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PortfolioSummaryValuation
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.ResolvedMarketPrice
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * IV-05 (Rumus 2.2.4 — Floating P/L & ROI) & Bagian 2.5 (Fallback Harga Bertingkat):
 * - Floating P/L = Q * (P_mkt - avg_buy_price)
 * - ROI = ((P_mkt - avg_buy_price) / avg_buy_price) * 100%
 * - Urutan fallback harga:
 *   1. Harga API terbaru (liveApiQuote)
 *   2. Harga API tersimpan di Room (cachedApiQuote / portfolio.priceSource == API)
 *   3. Harga manual terakhir (manualQuote / portfolio.priceSource == MANUAL)
 *   4. avg_buy_price (ditandai EffectivePriceSource.ESTIMATE)
 */
class CalculatePortfolioValuationUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
) {

    fun observeSummary(
        liveApiPricesByPortfolioId: Map<Long, MarketPriceQuote> = emptyMap(),
        nowProvider: () -> Long = { System.currentTimeMillis() },
    ): Flow<PortfolioSummaryValuation> =
        portfolioRepository.observePortfolios().map { portfolios ->
            calculateSummary(
                portfolios = portfolios,
                liveApiPricesByPortfolioId = liveApiPricesByPortfolioId,
                now = nowProvider(),
            )
        }

    fun observeAssetValuation(
        portfolioId: Long,
        liveApiQuote: MarketPriceQuote? = null,
        nowProvider: () -> Long = { System.currentTimeMillis() },
    ): Flow<AssetValuation?> =
        portfolioRepository.observePortfolioById(portfolioId).map { portfolio ->
            portfolio?.let {
                calculateAsset(
                    portfolio = it,
                    liveApiQuote = liveApiQuote,
                    now = nowProvider(),
                )
            }
        }

    companion object {
        const val ROI_SCALE = 4
        const val STALE_PRICE_THRESHOLD_MILLIS: Long = 24L * 60L * 60L * 1000L
        private val ONE_HUNDRED = BigDecimal("100")

        /**
         * Menerapkan hierarki fallback harga Bagian 2.5 PRD secara deterministik:
         * 1. Harga API terbaru ([liveApiQuote])
         * 2. Harga API tersimpan ([cachedApiQuote], atau `portfolio.lastPrice` bila `priceSource == API`)
         * 3. Harga manual terakhir ([lastManualQuote], atau `portfolio.lastPrice` bila `priceSource == MANUAL`)
         * 4. `portfolio.avgBuyPrice` (ditandai [EffectivePriceSource.ESTIMATE])
         */
        fun resolveMarketPrice(
            portfolio: Portfolio,
            liveApiQuote: MarketPriceQuote? = null,
            cachedApiQuote: MarketPriceQuote? = null,
            lastManualQuote: MarketPriceQuote? = null,
            now: Long = System.currentTimeMillis(),
        ): ResolvedMarketPrice {
            if (liveApiQuote != null && liveApiQuote.price.signum() > 0) {
                val ts = liveApiQuote.timestamp
                return ResolvedMarketPrice(
                    price = liveApiQuote.price,
                    timestamp = ts,
                    source = EffectivePriceSource.LIVE_API,
                    isStale = isStaleTimestamp(ts, now),
                )
            }

            val storedApiQuote = cachedApiQuote?.takeIf { it.price.signum() > 0 }
                ?: portfolio.lastPrice
                    ?.takeIf { portfolio.priceSource == PriceSource.API && it.signum() > 0 }
                    ?.let { MarketPriceQuote(price = it, timestamp = portfolio.lastPriceAt) }

            if (storedApiQuote != null) {
                return ResolvedMarketPrice(
                    price = storedApiQuote.price,
                    timestamp = storedApiQuote.timestamp,
                    source = EffectivePriceSource.CACHED_API,
                    isStale = isStaleTimestamp(storedApiQuote.timestamp, now),
                )
            }

            val storedManualQuote = lastManualQuote?.takeIf { it.price.signum() > 0 }
                ?: portfolio.lastPrice
                    ?.takeIf { portfolio.priceSource == PriceSource.MANUAL && it.signum() > 0 }
                    ?.let { MarketPriceQuote(price = it, timestamp = portfolio.lastPriceAt) }

            if (storedManualQuote != null) {
                return ResolvedMarketPrice(
                    price = storedManualQuote.price,
                    timestamp = storedManualQuote.timestamp,
                    source = EffectivePriceSource.MANUAL,
                    isStale = isStaleTimestamp(storedManualQuote.timestamp, now),
                )
            }

            return ResolvedMarketPrice(
                price = portfolio.avgBuyPrice,
                timestamp = null,
                source = EffectivePriceSource.ESTIMATE,
                isStale = false,
            )
        }

        fun calculateAsset(
            portfolio: Portfolio,
            liveApiQuote: MarketPriceQuote? = null,
            cachedApiQuote: MarketPriceQuote? = null,
            lastManualQuote: MarketPriceQuote? = null,
            now: Long = System.currentTimeMillis(),
        ): AssetValuation {
            val resolved = resolveMarketPrice(
                portfolio = portfolio,
                liveApiQuote = liveApiQuote,
                cachedApiQuote = cachedApiQuote,
                lastManualQuote = lastManualQuote,
                now = now,
            )

            val quantity = portfolio.quantity
            val avgBuyPrice = portfolio.avgBuyPrice
            val costBasis = quantity.multiply(avgBuyPrice)
            val marketValue = quantity.multiply(resolved.price)
            val floatingPl = quantity.multiply(resolved.price.subtract(avgBuyPrice))

            val roiPercent = if (quantity.signum() > 0 && avgBuyPrice.signum() > 0) {
                resolved.price
                    .subtract(avgBuyPrice)
                    .multiply(ONE_HUNDRED)
                    .divide(avgBuyPrice, ROI_SCALE, RoundingMode.HALF_UP)
            } else {
                null
            }

            return AssetValuation(
                portfolio = portfolio,
                marketPrice = resolved.price,
                priceAt = resolved.timestamp,
                effectivePriceSource = resolved.source,
                isPriceStale = resolved.isStale,
                costBasis = costBasis,
                marketValue = marketValue,
                floatingPl = floatingPl,
                roiPercent = roiPercent,
            )
        }

        fun calculateSummary(
            portfolios: List<Portfolio>,
            liveApiPricesByPortfolioId: Map<Long, MarketPriceQuote> = emptyMap(),
            now: Long = System.currentTimeMillis(),
        ): PortfolioSummaryValuation {
            val assetValuations = portfolios.map { portfolio ->
                calculateAsset(
                    portfolio = portfolio,
                    liveApiQuote = liveApiPricesByPortfolioId[portfolio.id],
                    now = now,
                )
            }

            val totalMarketValue = assetValuations.fold(BigDecimal.ZERO) { acc, item -> acc + item.marketValue }
            val totalCostBasis = assetValuations.fold(BigDecimal.ZERO) { acc, item -> acc + item.costBasis }
            val totalFloatingPl = assetValuations.fold(BigDecimal.ZERO) { acc, item -> acc + item.floatingPl }

            val totalRoiPercent = if (totalCostBasis.signum() > 0) {
                totalFloatingPl
                    .multiply(ONE_HUNDRED)
                    .divide(totalCostBasis, ROI_SCALE, RoundingMode.HALF_UP)
            } else {
                null
            }

            return PortfolioSummaryValuation(
                assets = assetValuations,
                totalMarketValue = totalMarketValue,
                totalCostBasis = totalCostBasis,
                totalFloatingPl = totalFloatingPl,
                totalRoiPercent = totalRoiPercent,
                hasEstimatedPrice = assetValuations.any { it.isEstimatedPrice },
                hasStalePrice = assetValuations.any { it.isPriceStale },
            )
        }

        private fun isStaleTimestamp(timestamp: Long?, now: Long): Boolean =
            timestamp != null && (now - timestamp) > STALE_PRICE_THRESHOLD_MILLIS
    }
}
