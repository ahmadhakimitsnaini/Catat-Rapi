package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.DefaultDispatcher
import com.example.catatrapi.domain.model.AssetDistribution
import com.example.catatrapi.domain.model.AssetDistributionBucket
import com.example.catatrapi.domain.model.AssetDistributionSlice
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.PortfolioSummaryValuation
import com.example.catatrapi.domain.model.SpendableBalance
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/**
 * DB-02: Menghitung komposisi distribusi aset (Kas Bebas, Dana Target, Saham, Reksadana, Emas, Kripto)
 * dengan pembulatan Largest Remainder Method sehingga total persentase selalu tepat 100,00%.
 */
class GetAssetDistributionUseCase @Inject constructor(
    private val calculateSpendableBalanceUseCase: CalculateSpendableBalanceUseCase,
    private val calculatePortfolioValuationUseCase: CalculatePortfolioValuationUseCase,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {

    operator fun invoke(
        nowProvider: () -> Long = { System.currentTimeMillis() },
    ): Flow<AssetDistribution> = combine(
        calculateSpendableBalanceUseCase(),
        calculatePortfolioValuationUseCase.observeSummary(nowProvider = nowProvider),
    ) { spendable, portfolioValuation ->
        calculate(
            spendableBalance = spendable,
            portfolioValuation = portfolioValuation,
        )
    }.flowOn(defaultDispatcher)

    companion object {
        private val HUNDRED_PERCENT_BASIS_POINTS = 10_000 // 100.00% * 100
        private val ONE_HUNDRED = BigDecimal("100")

        fun calculate(
            spendableBalance: SpendableBalance,
            portfolioValuation: PortfolioSummaryValuation,
        ): AssetDistribution {
            val w = spendableBalance.totalWalletBalance.max(BigDecimal.ZERO)
            val g = spendableBalance.allocatedGoalsAmount.max(BigDecimal.ZERO)

            // Kas Bebas = max(0, W - G), Dana Target = min(G, W) agar W tidak pernah dihitung ganda
            val freeCash = w.subtract(g).max(BigDecimal.ZERO)
            val allocatedGoals = g.min(w)

            val investmentByType = portfolioValuation.assets
                .groupBy { it.portfolio.assetType }
                .mapValues { (_, list) ->
                    list.fold(BigDecimal.ZERO) { acc, item -> acc + item.marketValue.max(BigDecimal.ZERO) }
                }

            val rawEntries = listOf(
                AssetDistributionBucket.FREE_CASH to freeCash,
                AssetDistributionBucket.ALLOCATED_GOALS to allocatedGoals,
                AssetDistributionBucket.STOCK to (investmentByType[AssetType.STOCK] ?: BigDecimal.ZERO),
                AssetDistributionBucket.MUTUAL_FUND to (investmentByType[AssetType.MUTUAL_FUND] ?: BigDecimal.ZERO),
                AssetDistributionBucket.GOLD to (investmentByType[AssetType.GOLD] ?: BigDecimal.ZERO),
                AssetDistributionBucket.CRYPTO to (investmentByType[AssetType.CRYPTO] ?: BigDecimal.ZERO),
            ).filter { (_, amount) -> amount.signum() > 0 }

            if (rawEntries.isEmpty()) {
                return AssetDistribution(slices = emptyList(), totalWealth = BigDecimal.ZERO)
            }

            val totalWealth = rawEntries.fold(BigDecimal.ZERO) { acc, (_, amount) -> acc + amount }
            val exactBasisPoints = rawEntries.map { (bucket, amount) ->
                val exact = amount
                    .multiply(BigDecimal.valueOf(HUNDRED_PERCENT_BASIS_POINTS.toLong()))
                    .divide(totalWealth, 8, RoundingMode.DOWN)
                val floored = exact.toInt()
                val remainder = exact.subtract(BigDecimal.valueOf(floored.toLong()))
                Triple(bucket, amount, floored to remainder)
            }

            val allocatedBp = exactBasisPoints.sumOf { it.third.first }
            var remainingBp = HUNDRED_PERCENT_BASIS_POINTS - allocatedBp

            val sortedIndicesByRemainder = exactBasisPoints.indices.sortedWith(
                compareByDescending<Int> { exactBasisPoints[it].third.second }
                    .thenByDescending { exactBasisPoints[it].second }
            )

            val finalBp = IntArray(exactBasisPoints.size) { exactBasisPoints[it].third.first }
            var idx = 0
            while (remainingBp > 0 && sortedIndicesByRemainder.isNotEmpty()) {
                finalBp[sortedIndicesByRemainder[idx % sortedIndicesByRemainder.size]] += 1
                remainingBp--
                idx++
            }

            val slices = exactBasisPoints.mapIndexed { i, (bucket, amount, _) ->
                val pct = BigDecimal.valueOf(finalBp[i].toLong())
                    .divide(ONE_HUNDRED, 2, RoundingMode.UNNECESSARY)
                AssetDistributionSlice(
                    bucket = bucket,
                    amount = amount,
                    percentage = pct,
                )
            }

            return AssetDistribution(
                slices = slices,
                totalWealth = totalWealth,
            )
        }
    }
}
