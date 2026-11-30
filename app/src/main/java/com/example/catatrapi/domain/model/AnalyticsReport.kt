package com.example.catatrapi.domain.model

import java.math.BigDecimal
import java.time.YearMonth

enum class CashflowChartGranularity(val label: String) {
    WEEKLY("Mingguan"),
    DAILY("Harian"),
}

enum class NetWorthRange(val label: String, val lookbackDays: Long?) {
    ONE_MONTH("1B", 30L),
    THREE_MONTHS("3B", 90L),
    ONE_YEAR("1T", 365L),
    ALL("Semua", null),
}

data class CashflowBarBucket(
    val label: String,
    val income: BigDecimal,
    val expense: BigDecimal,
)

data class CategoryExpenseRankItem(
    val rank: Int,
    val category: TransactionCategory,
    val amount: BigDecimal,
    val percentage: BigDecimal,
)

data class MonthlySavingsRatePoint(
    val yearMonth: YearMonth,
    val income: BigDecimal,
    val expense: BigDecimal,
    /** (income - expense) / income * 100%, atau null bila income <= 0. */
    val savingsRatePercent: BigDecimal?,
)

data class AssetClassPerformance(
    val assetType: AssetType,
    val assetCount: Int,
    val costBasis: BigDecimal,
    val marketValue: BigDecimal,
    val floatingPl: BigDecimal,
    val roiPercent: BigDecimal?,
)

data class MonthlyComparisonSummary(
    val currentMonth: YearMonth,
    val currentIncome: BigDecimal,
    val currentExpense: BigDecimal,
    val currentSavingsRatePercent: BigDecimal?,
    val previousIncome: BigDecimal,
    val previousExpense: BigDecimal,
    val previousSavingsRatePercent: BigDecimal?,
) {
    val currentNetCashflow: BigDecimal
        get() = currentIncome.subtract(currentExpense)

    val incomeDelta: BigDecimal
        get() = currentIncome.subtract(previousIncome)

    val expenseDelta: BigDecimal
        get() = currentExpense.subtract(previousExpense)
}

data class AnalyticsReport(
    val selectedMonth: YearMonth = YearMonth.now(),
    val granularity: CashflowChartGranularity = CashflowChartGranularity.WEEKLY,
    val netWorthRange: NetWorthRange = NetWorthRange.ONE_MONTH,
    val monthlyComparison: MonthlyComparisonSummary = MonthlyComparisonSummary(
        currentMonth = YearMonth.now(),
        currentIncome = BigDecimal.ZERO,
        currentExpense = BigDecimal.ZERO,
        currentSavingsRatePercent = null,
        previousIncome = BigDecimal.ZERO,
        previousExpense = BigDecimal.ZERO,
        previousSavingsRatePercent = null,
    ),
    val cashflowSeries: List<CashflowBarBucket> = emptyList(),
    val categoryExpenseBreakdown: List<CategoryExpenseRankItem> = emptyList(),
    val totalCategoryExpense: BigDecimal = BigDecimal.ZERO,
    val savingsRateTrend6Months: List<MonthlySavingsRatePoint> = emptyList(),
    val netWorthTrend: List<NetWorthSnapshot> = emptyList(),
    val investmentPerformanceByClass: List<AssetClassPerformance> = emptyList(),
    val totalInvestmentMarketValue: BigDecimal = BigDecimal.ZERO,
    val totalInvestmentFloatingPl: BigDecimal = BigDecimal.ZERO,
    val totalInvestmentRoiPercent: BigDecimal? = null,
)
