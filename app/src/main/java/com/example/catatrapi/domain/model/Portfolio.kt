package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * Model domain posisi aset portofolio investasi (Modul 3 — IV-01 & IV-06).
 * Kuantitas dan harga memakai [BigDecimal] untuk menjaga presisi desimal bebas galat floating point.
 */
data class Portfolio(
    val id: Long = 0,
    val assetType: AssetType,
    val symbol: String,
    val name: String,
    val unit: String = assetType.defaultUnit,
    val quantity: BigDecimal = BigDecimal.ZERO,
    val avgBuyPrice: BigDecimal = BigDecimal.ZERO,
    val lastPrice: BigDecimal? = null,
    val lastPriceAt: Long? = null,
    val priceSource: PriceSource = PriceSource.MANUAL,
) {
    /** Harga pasar efektif dengan fallback sementara ke avgBuyPrice bila harga pasar belum ada. */
    val effectiveUnitPrice: BigDecimal
        get() = lastPrice ?: avgBuyPrice

    /** True bila valuasi masih menggunakan avgBuyPrice karena belum ada harga manual/API. */
    val isEstimatedPrice: Boolean
        get() = lastPrice == null

    /** Nilai posisi saat ini berdasarkan kuantitas × harga efektif. */
    val marketValue: BigDecimal
        get() = quantity.multiply(effectiveUnitPrice)
}
