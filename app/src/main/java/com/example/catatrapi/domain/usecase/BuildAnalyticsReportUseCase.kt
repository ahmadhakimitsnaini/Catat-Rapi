package com.example.catatrapi.domain.usecase

import com.example.catatrapi.di.DefaultDispatcher
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.AssetClassPerformance
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.CashflowBarBucket
import com.example.catatrapi.domain.model.CashflowChartGranularity
import com.example.catatrapi.domain.model.CategoryExpenseRankItem
import com.example.catatrapi.domain.model.MonthlyComparisonSummary
import com.example.catatrapi.domain.model.MonthlySavingsRatePoint
import com.example.catatrapi.domain.model.NetWorthRange
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.model.PortfolioSummaryValuation
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.NetWorthSnapshotRepository
import com.example.catatrapi.domain.repository.TransactionRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/**
 * DB-03 & DB-04: Orkestrasi kalkulasi analitik bulanan, tren Savings Rate 6 bulan,
 * distribusi pengeluaran per kategori, tren Net Worth historis, dan kinerja investasi per kelas aset.
 */
class BuildAnalyticsReportUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val netWorthSnapshotRepository: NetWorthSnapshotRepository,
    private val calculatePortfolioValuationUseCase: CalculatePortfolioValuationUseCase,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {

    fun observe(
        selectedMonth: YearMonth,
        granularity: CashflowChartGranularity,
        netWorthRange: NetWorthRange,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowProvider: () -> Long = { System.currentTimeMillis() },
    ): Flow<AnalyticsReport> {
        val sixMonthsStart = selectedMonth.minusMonths(5).atDay(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
        val selectedMonthEnd = selectedMonth.plusMonths(1).atDay(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli() - 1L

        return combine(
            transactionRepository.observeTransactionsInRange(sixMonthsStart, selectedMonthEnd),
            netWorthSnapshotRepository.observeAllSnapshots(),
            calculatePortfolioValuationUseCase.observeSummary(nowProvider = nowProvider),
        ) { transactions6Months, allSnapshots, portfolioValuation ->
            val today = Instant.ofEpochMilli(nowProvider()).atZone(zoneId).toLocalDate()
            buildReport(
                selectedMonth = selectedMonth,
                granularity = granularity,
                netWorthRange = netWorthRange,
                transactions = transactions6Months,
                allSnapshots = allSnapshots,
                portfolioValuation = portfolioValuation,
                today = today,
                zoneId = zoneId,
            )
        }.flowOn(defaultDispatcher)
    }

    companion object {
        private val ONE_HUNDRED = BigDecimal("100")
        private const val PERCENT_SCALE = 2
        private const val HUNDRED_PERCENT_BASIS_POINTS = 10_000

        /**
         * Menghitung Savings Rate = ((pemasukan - pengeluaran) / pemasukan) * 100%.
         * Mengembalikan null bila pemasukan <= 0 agar tidak terjadi pembagian nol.
         */
        fun calculateSavingsRatePercent(
            income: BigDecimal,
            expense: BigDecimal,
        ): BigDecimal? {
            if (income.signum() <= 0) return null
            return income
                .subtract(expense)
                .multiply(ONE_HUNDRED)
                .divide(income, PERCENT_SCALE, RoundingMode.HALF_UP)
        }

        fun buildReport(
            selectedMonth: YearMonth,
            granularity: CashflowChartGranularity,
            netWorthRange: NetWorthRange,
            transactions: List<Transaction>,
            allSnapshots: List<NetWorthSnapshot>,
            portfolioValuation: PortfolioSummaryValuation,
            today: LocalDate = LocalDate.now(),
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): AnalyticsReport {
            val txByMonth: Map<YearMonth, List<Transaction>> = transactions.groupBy { tx ->
                YearMonth.from(Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId))
            }

            val currentMonthTxs = txByMonth[selectedMonth].orEmpty()
            val prevMonth = selectedMonth.minusMonths(1)
            val prevMonthTxs = txByMonth[prevMonth].orEmpty()

            val currentSummary = CalculateMonthlyCashflowSummaryUseCase.summarize(currentMonthTxs)
            val prevSummary = CalculateMonthlyCashflowSummaryUseCase.summarize(prevMonthTxs)

            val monthlyComparison = MonthlyComparisonSummary(
                currentMonth = selectedMonth,
                currentIncome = currentSummary.totalIncome,
                currentExpense = currentSummary.totalExpense,
                currentSavingsRatePercent = calculateSavingsRatePercent(
                    income = currentSummary.totalIncome,
                    expense = currentSummary.totalExpense,
                ),
                previousIncome = prevSummary.totalIncome,
                previousExpense = prevSummary.totalExpense,
                previousSavingsRatePercent = calculateSavingsRatePercent(
                    income = prevSummary.totalIncome,
                    expense = prevSummary.totalExpense,
                ),
            )

            val cashflowSeries = buildCashflowSeries(
                month = selectedMonth,
                monthTransactions = currentMonthTxs,
                granularity = granularity,
                zoneId = zoneId,
            )

            val categoryBreakdown = buildCategoryExpenseBreakdown(currentMonthTxs)
            val totalCatExpense = categoryBreakdown.fold(BigDecimal.ZERO) { acc, item -> acc + item.amount }

            val savingsRate6Months = (5L downTo 0L).map { offset ->
                val ym = selectedMonth.minusMonths(offset)
                val summary = CalculateMonthlyCashflowSummaryUseCase.summarize(txByMonth[ym].orEmpty())
                MonthlySavingsRatePoint(
                    yearMonth = ym,
                    income = summary.totalIncome,
                    expense = summary.totalExpense,
                    savingsRatePercent = calculateSavingsRatePercent(
                        income = summary.totalIncome,
                        expense = summary.totalExpense,
                    ),
                )
            }

            val filteredNetWorthTrend = filterNetWorthSnapshots(
                snapshots = allSnapshots,
                range = netWorthRange,
                today = today,
            )

            val performanceByClass = buildInvestmentPerformanceByClass(portfolioValuation)

            return AnalyticsReport(
                selectedMonth = selectedMonth,
                granularity = granularity,
                netWorthRange = netWorthRange,
                monthlyComparison = monthlyComparison,
                cashflowSeries = cashflowSeries,
                categoryExpenseBreakdown = categoryBreakdown,
                totalCategoryExpense = totalCatExpense,
                savingsRateTrend6Months = savingsRate6Months,
                netWorthTrend = filteredNetWorthTrend,
                investmentPerformanceByClass = performanceByClass,
                totalInvestmentMarketValue = portfolioValuation.totalMarketValue,
                totalInvestmentFloatingPl = portfolioValuation.totalFloatingPl,
                totalInvestmentRoiPercent = portfolioValuation.totalRoiPercent,
            )
        }

        fun buildCashflowSeries(
            month: YearMonth,
            monthTransactions: List<Transaction>,
            granularity: CashflowChartGranularity,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): List<CashflowBarBucket> {
            val daysInMonth = month.lengthOfMonth()
            return when (granularity) {
                CashflowChartGranularity.WEEKLY -> {
                    val weekCount = ((daysInMonth - 1) / 7) + 1
                    val incomePerWeek = Array(weekCount) { BigDecimal.ZERO }
                    val expensePerWeek = Array(weekCount) { BigDecimal.ZERO }
                    for (tx in monthTransactions) {
                        val dayOfMonth = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).dayOfMonth
                        val weekIndex = ((dayOfMonth - 1) / 7).coerceIn(0, weekCount - 1)
                        accumulateTx(tx, incomePerWeek, expensePerWeek, weekIndex)
                    }
                    (0 until weekCount).map { idx ->
                        CashflowBarBucket(
                            label = "M${idx + 1}",
                            income = incomePerWeek[idx],
                            expense = expensePerWeek[idx],
                        )
                    }
                }
                CashflowChartGranularity.DAILY -> {
                    val incomePerDay = Array(daysInMonth) { BigDecimal.ZERO }
                    val expensePerDay = Array(daysInMonth) { BigDecimal.ZERO }
                    for (tx in monthTransactions) {
                        val dayOfMonth = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).dayOfMonth
                        val dayIndex = (dayOfMonth - 1).coerceIn(0, daysInMonth - 1)
                        accumulateTx(tx, incomePerDay, expensePerDay, dayIndex)
                    }
                    (0 until daysInMonth).map { idx ->
                        CashflowBarBucket(
                            label = "${idx + 1}",
                            income = incomePerDay[idx],
                            expense = expensePerDay[idx],
                        )
                    }
                }
            }
        }

        fun buildCategoryExpenseBreakdown(
            monthTransactions: List<Transaction>,
        ): List<CategoryExpenseRankItem> {
            val amountByCategory = linkedMapOf<TransactionCategory, BigDecimal>()
            for (tx in monthTransactions) {
                when (tx.type) {
                    TransactionType.EXPENSE -> {
                        val cat = tx.category ?: TransactionCategory.OTHER_EXPENSE
                        amountByCategory[cat] = (amountByCategory[cat] ?: BigDecimal.ZERO).add(tx.amount)
                    }
                    TransactionType.TRANSFER -> {
                        if (tx.fee.signum() > 0) {
                            val cat = TransactionCategory.ADMIN_FEE
                            amountByCategory[cat] = (amountByCategory[cat] ?: BigDecimal.ZERO).add(tx.fee)
                        }
                    }
                    TransactionType.INCOME,
                    TransactionType.INVESTMENT_BUY,
                    TransactionType.INVESTMENT_SELL,
                    -> Unit
                }
            }

            val sorted = amountByCategory.entries
                .filter { it.value.signum() > 0 }
                .sortedWith(compareByDescending<Map.Entry<TransactionCategory, BigDecimal>> { it.value }.thenBy { it.key.ordinal })

            if (sorted.isEmpty()) return emptyList()

            val total = sorted.fold(BigDecimal.ZERO) { acc, entry -> acc + entry.value }
            val exactBp = sorted.map { entry ->
                val exact = entry.value
                    .multiply(BigDecimal.valueOf(HUNDRED_PERCENT_BASIS_POINTS.toLong()))
                    .divide(total, 8, RoundingMode.DOWN)
                val floored = exact.toInt()
                val remainder = exact.subtract(BigDecimal.valueOf(floored.toLong()))
                Triple(entry.key, entry.value, floored to remainder)
            }
            val finalBp = IntArray(exactBp.size) { exactBp[it].third.first }
            var remaining = HUNDRED_PERCENT_BASIS_POINTS - finalBp.sum()
            val byRemainder = exactBp.indices.sortedWith(
                compareByDescending<Int> { exactBp[it].third.second }.thenByDescending { exactBp[it].second }
            )
            var i = 0
            while (remaining > 0 && byRemainder.isNotEmpty()) {
                finalBp[byRemainder[i % byRemainder.size]] += 1
                remaining--
                i++
            }

            return exactBp.mapIndexed { idx, (category, amount, _) ->
                val pct = BigDecimal.valueOf(finalBp[idx].toLong())
                    .divide(ONE_HUNDRED, 2, RoundingMode.UNNECESSARY)
                CategoryExpenseRankItem(
                    rank = idx + 1,
                    category = category,
                    amount = amount,
                    percentage = pct,
                )
            }
        }

        fun filterNetWorthSnapshots(
            snapshots: List<NetWorthSnapshot>,
            range: NetWorthRange,
            today: LocalDate = LocalDate.now(),
        ): List<NetWorthSnapshot> {
            val sorted = snapshots.sortedBy { it.dateEpochDay }
            val lookback = range.lookbackDays ?: return sorted
            val fromEpochDay = today.minusDays(lookback).toEpochDay()
            return sorted.filter { it.dateEpochDay >= fromEpochDay }
        }

        fun buildInvestmentPerformanceByClass(
            portfolioValuation: PortfolioSummaryValuation,
        ): List<AssetClassPerformance> {
            val byType = portfolioValuation.assets.groupBy { it.portfolio.assetType }
            return AssetType.entries.mapNotNull { type ->
                val items = byType[type].orEmpty()
                if (items.isEmpty()) return@mapNotNull null
                val costBasis = items.fold(BigDecimal.ZERO) { acc, it -> acc + it.costBasis }
                val marketValue = items.fold(BigDecimal.ZERO) { acc, it -> acc + it.marketValue }
                val floatingPl = items.fold(BigDecimal.ZERO) { acc, it -> acc + it.floatingPl }
                val roi = if (costBasis.signum() > 0) {
                    floatingPl.multiply(ONE_HUNDRED)
                        .divide(costBasis, CalculatePortfolioValuationUseCase.ROI_SCALE, RoundingMode.HALF_UP)
                } else {
                    null
                }
                AssetClassPerformance(
                    assetType = type,
                    assetCount = items.size,
                    costBasis = costBasis,
                    marketValue = marketValue,
                    floatingPl = floatingPl,
                    roiPercent = roi,
                )
            }
        }

        private fun accumulateTx(
            tx: Transaction,
            incomeArr: Array<BigDecimal>,
            expenseArr: Array<BigDecimal>,
            index: Int,
        ) {
            when (tx.type) {
                TransactionType.INCOME -> incomeArr[index] = incomeArr[index].add(tx.amount)
                TransactionType.EXPENSE -> expenseArr[index] = expenseArr[index].add(tx.amount)
                TransactionType.TRANSFER -> {
                    if (tx.fee.signum() > 0) {
                        expenseArr[index] = expenseArr[index].add(tx.fee)
                    }
                }
                TransactionType.INVESTMENT_BUY,
                TransactionType.INVESTMENT_SELL,
                -> Unit
            }
        }
    }
}
