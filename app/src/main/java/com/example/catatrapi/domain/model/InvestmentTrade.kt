package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * Target pembelian aset investasi: membeli posisi yang sudah ada (`Existing`)
 * atau upsert aset baru/existing berdasarkan kombinasi `(assetType, symbol)`.
 */
sealed class BuyAssetTarget {
    data class Existing(val portfolioId: Long) : BuyAssetTarget()
    data class Upsert(
        val assetType: AssetType,
        val symbol: String,
        val name: String,
        val unit: String? = null,
    ) : BuyAssetTarget()
}

/**
 * Permintaan pembelian aset (Asset Conversion, IV-02 & IV-03).
 */
data class BuyInvestmentAssetRequest(
    val target: BuyAssetTarget,
    val walletId: Long,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal = BigDecimal.ZERO,
    val now: Long = System.currentTimeMillis(),
)

/**
 * Hasil kalkulasi murni pembelian aset & DCA (Rumus 2.2.4) untuk eksekusi maupun pratinjau UI.
 */
data class BuyAssetCalculation(
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal,
    val grossCost: BigDecimal,
    val totalCashOutflow: BigDecimal,
    val newQuantity: BigDecimal,
    val newAvgBuyPrice: BigDecimal,
)

/**
 * Hasil eksekusi atomik pembelian aset di database.
 */
data class BuyAssetResult(
    val portfolio: Portfolio,
    val transactionId: Long,
    val investmentLogId: Long,
    val totalCashOutflow: BigDecimal,
    val newAvgBuyPrice: BigDecimal,
)

/**
 * Permintaan penjualan aset investasi (IV-04).
 */
data class SellInvestmentAssetRequest(
    val portfolioId: Long,
    val walletId: Long,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal = BigDecimal.ZERO,
    val now: Long = System.currentTimeMillis(),
)

/**
 * Hasil kalkulasi murni penjualan aset & Realized P/L (Rumus 2.2.4).
 */
data class SellAssetCalculation(
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal,
    val grossProceeds: BigDecimal,
    val netCashInflow: BigDecimal,
    val realizedPl: BigDecimal,
    val remainingQuantity: BigDecimal,
    val newAvgBuyPrice: BigDecimal,
)

/**
 * Hasil eksekusi atomik penjualan aset di database.
 */
data class SellAssetResult(
    val portfolio: Portfolio,
    val transactionId: Long,
    val investmentLogId: Long,
    val netCashInflow: BigDecimal,
    val realizedPl: BigDecimal,
)
