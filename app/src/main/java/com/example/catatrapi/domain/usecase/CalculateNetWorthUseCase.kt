package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.DefaultDispatcher
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.model.NetWorthSummary
import com.example.catatrapi.domain.model.PortfolioSummaryValuation
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.repository.NetWorthSnapshotRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/**
 * DB-01 (Rumus 2.2.4 — Total Net Worth) yang dieksekusi pada [Dispatchers.Default] (NFR-P4).
 *
 * Rumus 1: Net Worth = W + sum(Q_a * P_mkt,a)
 * Rumus 2 (Identitas Konsistensi): Net Worth = (Spendable + B_min) + G + sum(Q_a * P_mkt,a)
 */
class CalculateNetWorthUseCase @Inject constructor(
    private val calculateSpendableBalanceUseCase: CalculateSpendableBalanceUseCase,
    private val calculatePortfolioValuationUseCase: CalculatePortfolioValuationUseCase,
    private val netWorthSnapshotRepository: NetWorthSnapshotRepository,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {

    operator fun invoke(
        nowProvider: () -> Long = { System.currentTimeMillis() },
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Flow<NetWorthSummary> {
        val lastMonthEpochDay = Instant.ofEpochMilli(nowProvider())
            .atZone(zoneId)
            .toLocalDate()
            .minusMonths(1)
            .toEpochDay()

        return combine(
            calculateSpendableBalanceUseCase(),
            calculatePortfolioValuationUseCase.observeSummary(nowProvider = nowProvider),
            netWorthSnapshotRepository.observeLatestSnapshotOnOrBefore(lastMonthEpochDay),
        ) { spendable, portfolioValuation, previousMonthSnapshot ->
            calculate(
                spendableBalance = spendable,
                portfolioValuation = portfolioValuation,
                previousMonthSnapshot = previousMonthSnapshot,
            )
        }.flowOn(defaultDispatcher)
    }

    /**
     * Mencatat/memperbarui snapshot Net Worth untuk hari ini di tabel `net_worth_snapshots`.
     */
    suspend fun recordSnapshot(
        summary: NetWorthSummary,
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) {
        val todayEpochDay = Instant.ofEpochMilli(now)
            .atZone(zoneId)
            .toLocalDate()
            .toEpochDay()
        netWorthSnapshotRepository.upsertSnapshot(
            NetWorthSnapshot(
                dateEpochDay = todayEpochDay,
                cash = summary.totalWalletBalance,
                investment = summary.totalInvestmentValue,
                netWorth = summary.netWorth,
            )
        )
    }

    companion object {
        private val ONE_HUNDRED = BigDecimal("100")
        const val CHANGE_PERCENT_SCALE = 2

        fun calculate(
            spendableBalance: SpendableBalance,
            portfolioValuation: PortfolioSummaryValuation,
            previousMonthSnapshot: NetWorthSnapshot? = null,
        ): NetWorthSummary {
            val w = spendableBalance.totalWalletBalance
            val g = spendableBalance.allocatedGoalsAmount
            val bMin = spendableBalance.minimumBuffer
            val spendable = spendableBalance.spendableAmount
            val freeCash = spendable.add(bMin) // = W - G
            val investment = portfolioValuation.totalMarketValue

            // Rumus 1: Net Worth = W + sum(Q_a * P_mkt,a)
            val netWorthFormula1 = w.add(investment)
            // Rumus 2: Net Worth = (Spendable + B_min) + G + sum(Q_a * P_mkt,a)
            val netWorthFormula2 = freeCash.add(g).add(investment)

            val prevNetWorth = previousMonthSnapshot?.netWorth
            val changeAmount = prevNetWorth?.let { netWorthFormula1.subtract(it) }
            val changePercent = if (prevNetWorth != null && prevNetWorth.signum() != 0 && changeAmount != null) {
                changeAmount
                    .multiply(ONE_HUNDRED)
                    .divide(prevNetWorth.abs(), CHANGE_PERCENT_SCALE, RoundingMode.HALF_UP)
            } else {
                null
            }

            val oldestPriceAt = portfolioValuation.assets
                .filter { it.portfolio.quantity.signum() > 0 }
                .mapNotNull { it.priceAt }
                .minOrNull()

            return NetWorthSummary(
                totalWalletBalance = w,
                spendableAmount = spendable,
                minimumBuffer = bMin,
                freeCashAmount = freeCash,
                allocatedGoalsAmount = g,
                totalInvestmentValue = investment,
                netWorth = netWorthFormula1,
                netWorthConsistencyCheck = netWorthFormula2,
                previousMonthNetWorth = prevNetWorth,
                changeAmountVsLastMonth = changeAmount,
                changePercentVsLastMonth = changePercent,
                hasStalePrice = portfolioValuation.hasStalePrice,
                oldestPriceTimestamp = oldestPriceAt,
                hasEstimatedPrice = portfolioValuation.hasEstimatedPrice,
            )
        }
    }
}
