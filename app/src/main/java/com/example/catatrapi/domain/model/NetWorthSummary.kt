package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * DB-01 (Rumus 2.2.4 — Total Net Worth):
 * - Rumus 1: Net Worth = W + sum(Q_a * P_mkt,a)
 * - Rumus 2 (Uji Konsistensi): Net Worth = (Spendable + B_min) + G + sum(Q_a * P_mkt,a)
 * Dana target (G) tidak dihitung dua kali karena sudah merupakan bagian dari W.
 */
data class NetWorthSummary(
    val totalWalletBalance: BigDecimal = BigDecimal.ZERO,
    val spendableAmount: BigDecimal = BigDecimal.ZERO,
    val minimumBuffer: BigDecimal = BigDecimal.ZERO,
    val freeCashAmount: BigDecimal = BigDecimal.ZERO,
    val allocatedGoalsAmount: BigDecimal = BigDecimal.ZERO,
    val totalInvestmentValue: BigDecimal = BigDecimal.ZERO,
    val netWorth: BigDecimal = BigDecimal.ZERO,
    val netWorthConsistencyCheck: BigDecimal = BigDecimal.ZERO,
    val previousMonthNetWorth: BigDecimal? = null,
    val changeAmountVsLastMonth: BigDecimal? = null,
    val changePercentVsLastMonth: BigDecimal? = null,
    val hasStalePrice: Boolean = false,
    val oldestPriceTimestamp: Long? = null,
    val hasEstimatedPrice: Boolean = false,
) {
    /** True bila Rumus 1 dan Rumus 2 menghasilkan angka yang identik. */
    val isIdentityConsistent: Boolean
        get() = netWorth.compareTo(netWorthConsistencyCheck) == 0
}
