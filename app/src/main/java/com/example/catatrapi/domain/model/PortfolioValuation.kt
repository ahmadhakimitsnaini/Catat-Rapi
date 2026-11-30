package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * Urutan sumber harga efektif sesuai fallback bertingkat Bagian 2.5 PRD:
 * API terbaru -> harga API tersimpan -> harga manual terakhir -> avg_buy_price (`ESTIMATE`).
 */
enum class EffectivePriceSource {
    LIVE_API,
    CACHED_API,
    MANUAL,
    ESTIMATE,
}

/**
 * Kutipan harga pasar opsional (misal dari respon API terbaru atau cadangan lokal).
 */
data class MarketPriceQuote(
    val price: BigDecimal,
    val timestamp: Long? = null,
)

/**
 * Hasil resolusi harga pasar efektif setelah melewati hierarki fallback.
 */
data class ResolvedMarketPrice(
    val price: BigDecimal,
    val timestamp: Long?,
    val source: EffectivePriceSource,
    val isStale: Boolean,
)

/**
 * Hasil valuasi satu aset portofolio (IV-05, Rumus 2.2.4):
 * Floating P/L = Q * (P_mkt - avg_buy_price)
 * ROI = ((P_mkt - avg_buy_price) / avg_buy_price) * 100%
 */
data class AssetValuation(
    val portfolio: Portfolio,
    val marketPrice: BigDecimal,
    val priceAt: Long?,
    val effectivePriceSource: EffectivePriceSource,
    val isPriceStale: Boolean,
    val costBasis: BigDecimal,
    val marketValue: BigDecimal,
    val floatingPl: BigDecimal,
    val roiPercent: BigDecimal?,
) {
    val isEstimatedPrice: Boolean
        get() = effectivePriceSource == EffectivePriceSource.ESTIMATE
}

/**
 * Ringkasan valuasi seluruh portofolio investasi.
 */
data class PortfolioSummaryValuation(
    val assets: List<AssetValuation> = emptyList(),
    val totalMarketValue: BigDecimal = BigDecimal.ZERO,
    val totalCostBasis: BigDecimal = BigDecimal.ZERO,
    val totalFloatingPl: BigDecimal = BigDecimal.ZERO,
    val totalRoiPercent: BigDecimal? = null,
    val hasEstimatedPrice: Boolean = false,
    val hasStalePrice: Boolean = false,
)
