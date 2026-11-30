package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * DB-02: Enam kelas komposisi kekayaan pada Grafik Donat Distribusi Aset.
 */
enum class AssetDistributionBucket(val label: String) {
    FREE_CASH("Kas Bebas"),
    ALLOCATED_GOALS("Dana Target"),
    STOCK("Saham"),
    MUTUAL_FUND("Reksadana"),
    GOLD("Emas"),
    CRYPTO("Kripto"),
}

data class AssetDistributionSlice(
    val bucket: AssetDistributionBucket,
    val amount: BigDecimal,
    val percentage: BigDecimal,
)

data class AssetDistribution(
    val slices: List<AssetDistributionSlice> = emptyList(),
    val totalWealth: BigDecimal = BigDecimal.ZERO,
) {
    val totalPercentage: BigDecimal
        get() = slices.fold(BigDecimal.ZERO) { acc, s -> acc + s.percentage }

    val isEmpty: Boolean
        get() = slices.isEmpty() || totalWealth.signum() <= 0
}
