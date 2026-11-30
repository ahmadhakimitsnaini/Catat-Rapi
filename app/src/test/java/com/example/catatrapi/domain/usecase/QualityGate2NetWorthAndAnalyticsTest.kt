package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AssetDistributionBucket
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.CashflowChartGranularity
import com.example.catatrapi.domain.model.NetWorthRange
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.system.measureTimeMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Quality Gate 2 (Rumus 2.2.4, DB-01, DB-02, DB-03, DB-04, NFR-P4):
 * - Verifikasi identitas matematis Total Net Worth:
 *   W + sum(Q_a * P_mkt,a) == (Spendable + B_min) + G + sum(Q_a * P_mkt,a)
 * - Verifikasi Distribusi Aset 6 kelas berjumlah tepat 100.00%
 * - Verifikasi Analytics (perbandingan bulanan, grafik batang mingguan/harian, kategori,
 *   Savings Rate 6 bulan, filter tren Net Worth 1B/3B/1T/Semua, kinerja per kelas aset).
 */
class QualityGate2NetWorthAndAnalyticsTest {

    private val zoneId: ZoneId = ZoneId.of("Asia/Jakarta")

    @Test
    fun `Quality Gate 2 Net Worth Formula 1 and Formula 2 are strictly identical across normal and negative Spendable cases`() {
        val now = 1_760_200_000_000L
        val portfolios = listOf(
            Portfolio(
                id = 1L, assetType = AssetType.STOCK, symbol = "BBCA", name = "BCA", unit = "lot",
                quantity = BigDecimal("10"), avgBuyPrice = BigDecimal("900000"),
                lastPrice = BigDecimal("980000"), lastPriceAt = now - 1_000L, priceSource = PriceSource.API,
            ),
            Portfolio(
                id = 2L, assetType = AssetType.CRYPTO, symbol = "BTC", name = "Bitcoin", unit = "koin",
                quantity = BigDecimal("0.015"), avgBuyPrice = BigDecimal("1000000000"),
                lastPrice = BigDecimal("1200000000"), lastPriceAt = now - (30L * 3_600_000L), priceSource = PriceSource.MANUAL,
            ),
            Portfolio(
                id = 3L, assetType = AssetType.GOLD, symbol = "ANTM", name = "Antam", unit = "gram",
                quantity = BigDecimal("2.5"), avgBuyPrice = BigDecimal("1200000"),
                lastPrice = null, lastPriceAt = null, priceSource = PriceSource.MANUAL,
            ),
        )
        val valuation = CalculatePortfolioValuationUseCase.calculateSummary(portfolios, now = now)
        // Investment = 9.800.000 + 18.000.000 + 3.000.000 = 30.800.000

        // Kasus 1: Normal (W = 20jt, G = 7jt, B_min = 2jt -> Spendable = 11jt)
        val normalSpendable = CalculateSpendableBalanceUseCase.calculate(
            totalWalletBalance = BigDecimal("20000000"),
            allocatedGoalsAmount = BigDecimal("7000000"),
            minimumBuffer = BigDecimal("2000000"),
        )
        val prevSnapshot = NetWorthSnapshot(
            dateEpochDay = LocalDate.of(2026, 10, 1).toEpochDay(),
            cash = BigDecimal("15000000"),
            investment = BigDecimal("25000000"),
            netWorth = BigDecimal("40000000"),
        )
        val nwNormal = CalculateNetWorthUseCase.calculate(normalSpendable, valuation, prevSnapshot)
        assertTrue(nwNormal.isIdentityConsistent)
        // Net Worth = 20.000.000 + 30.800.000 = 50.800.000 (dana target 7jt TIDAK dihitung dua kali)
        assertEquals(0, BigDecimal("50800000").compareTo(nwNormal.netWorth))
        assertEquals(0, BigDecimal("50800000").compareTo(nwNormal.netWorthConsistencyCheck))
        // Perubahan vs bulan lalu: +10.800.000 (+27.00%)
        assertEquals(0, BigDecimal("10800000").compareTo(nwNormal.changeAmountVsLastMonth))
        assertEquals(0, BigDecimal("27.00").compareTo(nwNormal.changePercentVsLastMonth))
        // Deteksi harga tertunda (> 24 jam) & estimasi
        assertTrue(nwNormal.hasStalePrice)
        assertTrue(nwNormal.hasEstimatedPrice)
        assertEquals(now - (30L * 3_600_000L), nwNormal.oldestPriceTimestamp)

        // Kasus 2: Alokasi target bertambah dari 7jt ke 12jt (W tetap 20jt) -> Net Worth HARUS TETAP 50.800.000!
        val afterGoalDeposit = CalculateSpendableBalanceUseCase.calculate(
            totalWalletBalance = BigDecimal("20000000"),
            allocatedGoalsAmount = BigDecimal("12000000"),
            minimumBuffer = BigDecimal("2000000"),
        )
        val nwAfterGoalDeposit = CalculateNetWorthUseCase.calculate(afterGoalDeposit, valuation)
        assertTrue(nwAfterGoalDeposit.isIdentityConsistent)
        assertEquals(0, nwNormal.netWorth.compareTo(nwAfterGoalDeposit.netWorth))

        // Kasus 3: Spendable negatif (over-allocated: W = 5jt, G = 8jt, B_min = 1jt -> Spendable = -4jt)
        val negativeSpendable = CalculateSpendableBalanceUseCase.calculate(
            totalWalletBalance = BigDecimal("5000000"),
            allocatedGoalsAmount = BigDecimal("8000000"),
            minimumBuffer = BigDecimal("1000000"),
        )
        val nwNegative = CalculateNetWorthUseCase.calculate(negativeSpendable, valuation)
        assertTrue(nwNegative.isIdentityConsistent)
        assertEquals(0, BigDecimal("35800000").compareTo(nwNegative.netWorth))
        assertEquals(0, BigDecimal("35800000").compareTo(nwNegative.netWorthConsistencyCheck))
    }

    @Test
    fun `DB-01 Net Worth calculation for 1000 portfolio assets completes well under 1 second`() {
        val now = 1_760_200_000_000L
        val largePortfolios = (1..1000).map { i ->
            Portfolio(
                id = i.toLong(),
                assetType = AssetType.entries[i % AssetType.entries.size],
                symbol = "AST$i",
                name = "Asset $i",
                quantity = BigDecimal("1.25"),
                avgBuyPrice = BigDecimal("100000"),
                lastPrice = BigDecimal("112500"),
                lastPriceAt = now - 60_000L,
                priceSource = PriceSource.MANUAL,
            )
        }
        val spendable = CalculateSpendableBalanceUseCase.calculate(
            totalWalletBalance = BigDecimal("50000000"),
            allocatedGoalsAmount = BigDecimal("10000000"),
            minimumBuffer = BigDecimal("2000000"),
        )

        val elapsedMs = measureTimeMillis {
            val valSummary = CalculatePortfolioValuationUseCase.calculateSummary(largePortfolios, now = now)
            val nw = CalculateNetWorthUseCase.calculate(spendable, valSummary)
            assertTrue(nw.isIdentityConsistent)
        }
        assertTrue("Waktu hitung Net Worth ($elapsedMs ms) harus < 1000 ms", elapsedMs < 1_000L)
    }

    @Test
    fun `DB-02 Asset Distribution covers 6 buckets without double-counting goals and sums to exactly 100 percent`() {
        val now = 1_760_200_000_000L
        // 6 bucket bernilai sama persis (1.000.000 masing-masing) -> 16.6666...% x 6 harus tepat 100.00%!
        val equalSpendable = CalculateSpendableBalanceUseCase.calculate(
            totalWalletBalance = BigDecimal("2000000"), // Kas Bebas = 1jt, Dana Target = 1jt
            allocatedGoalsAmount = BigDecimal("1000000"),
        )
        val equalPortfolios = listOf(
            Portfolio(id = 1, assetType = AssetType.STOCK, symbol = "BBCA", name = "BCA", quantity = BigDecimal.ONE, avgBuyPrice = BigDecimal("1000000"), lastPrice = BigDecimal("1000000"), lastPriceAt = now),
            Portfolio(id = 2, assetType = AssetType.MUTUAL_FUND, symbol = "RDPU", name = "RDPU", quantity = BigDecimal.ONE, avgBuyPrice = BigDecimal("1000000"), lastPrice = BigDecimal("1000000"), lastPriceAt = now),
            Portfolio(id = 3, assetType = AssetType.GOLD, symbol = "ANTM", name = "Emas", quantity = BigDecimal.ONE, avgBuyPrice = BigDecimal("1000000"), lastPrice = BigDecimal("1000000"), lastPriceAt = now),
            Portfolio(id = 4, assetType = AssetType.CRYPTO, symbol = "BTC", name = "BTC", quantity = BigDecimal.ONE, avgBuyPrice = BigDecimal("1000000"), lastPrice = BigDecimal("1000000"), lastPriceAt = now),
        )
        val valuation = CalculatePortfolioValuationUseCase.calculateSummary(equalPortfolios, now = now)
        val dist = GetAssetDistributionUseCase.calculate(equalSpendable, valuation)

        assertEquals(6, dist.slices.size)
        assertEquals(0, BigDecimal("6000000").compareTo(dist.totalWealth))
        assertEquals(0, BigDecimal("100.00").compareTo(dist.totalPercentage))
        assertTrue(dist.slices.map { it.bucket }.containsAll(AssetDistributionBucket.entries))
        assertFalse(dist.isEmpty)
    }

    @Test
    fun `DB-03 DB-04 Analytics report computes monthly comparison, bar series, category ranking, 6-month savings rate, net worth filter, and investment class performance`() {
        val selectedMonth = YearMonth.of(2026, 11)
        val oct10 = LocalDate.of(2026, 10, 10).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nov2 = LocalDate.of(2026, 11, 2).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nov15 = LocalDate.of(2026, 11, 15).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val today = LocalDate.of(2026, 11, 30)

        val txs = listOf(
            // Bulan lalu (Oktober): income 8jt, expense 4jt -> Savings Rate = 50%
            Transaction(id = 1, walletId = 1, type = TransactionType.INCOME, amount = BigDecimal("8000000"), category = TransactionCategory.SALARY, occurredAt = oct10, createdAt = oct10),
            Transaction(id = 2, walletId = 1, type = TransactionType.EXPENSE, amount = BigDecimal("4000000"), category = TransactionCategory.FOOD_BEVERAGE, occurredAt = oct10, createdAt = oct10),
            // Bulan ini (November): income 10jt, expense 3jt (2jt makan, 995rb transport, 5rb admin transfer) -> Savings Rate = 70%
            Transaction(id = 3, walletId = 1, type = TransactionType.INCOME, amount = BigDecimal("10000000"), category = TransactionCategory.SALARY, occurredAt = nov2, createdAt = nov2),
            Transaction(id = 4, walletId = 1, type = TransactionType.EXPENSE, amount = BigDecimal("2000000"), category = TransactionCategory.FOOD_BEVERAGE, occurredAt = nov2, createdAt = nov2),
            Transaction(id = 5, walletId = 1, type = TransactionType.EXPENSE, amount = BigDecimal("995000"), category = TransactionCategory.TRANSPORTATION, occurredAt = nov15, createdAt = nov15),
            Transaction(id = 6, walletId = 1, toWalletId = 2, type = TransactionType.TRANSFER, amount = BigDecimal("1000000"), fee = BigDecimal("5000"), occurredAt = nov15, createdAt = nov15),
            // Konversi aset tidak boleh masuk pengeluaran/pemasukan bulanan
            Transaction(id = 7, walletId = 1, type = TransactionType.INVESTMENT_BUY, amount = BigDecimal("5000000"), occurredAt = nov15, createdAt = nov15),
        )

        val snapshots = listOf(
            NetWorthSnapshot(today.minusDays(400).toEpochDay(), BigDecimal("10000000"), BigDecimal.ZERO, BigDecimal("10000000")),
            NetWorthSnapshot(today.minusDays(120).toEpochDay(), BigDecimal("15000000"), BigDecimal("5000000"), BigDecimal("20000000")),
            NetWorthSnapshot(today.minusDays(45).toEpochDay(), BigDecimal("18000000"), BigDecimal("7000000"), BigDecimal("25000000")),
            NetWorthSnapshot(today.minusDays(10).toEpochDay(), BigDecimal("20000000"), BigDecimal("10000000"), BigDecimal("30000000")),
            NetWorthSnapshot(today.toEpochDay(), BigDecimal("22000000"), BigDecimal("11000000"), BigDecimal("33000000")),
        )

        val portfolios = listOf(
            Portfolio(id = 1, assetType = AssetType.STOCK, symbol = "BBCA", name = "BCA", quantity = BigDecimal("10"), avgBuyPrice = BigDecimal("800000"), lastPrice = BigDecimal("1000000"), lastPriceAt = nov15),
            Portfolio(id = 2, assetType = AssetType.GOLD, symbol = "ANTM", name = "Emas", quantity = BigDecimal("2"), avgBuyPrice = BigDecimal("1000000"), lastPrice = BigDecimal("900000"), lastPriceAt = nov15),
        )
        val valuation = CalculatePortfolioValuationUseCase.calculateSummary(portfolios, now = nov15)

        val report = BuildAnalyticsReportUseCase.buildReport(
            selectedMonth = selectedMonth,
            granularity = CashflowChartGranularity.WEEKLY,
            netWorthRange = NetWorthRange.ONE_MONTH,
            transactions = txs,
            allSnapshots = snapshots,
            portfolioValuation = valuation,
            today = today,
            zoneId = zoneId,
        )

        // 1. Perbandingan bulanan
        assertEquals(0, BigDecimal("10000000").compareTo(report.monthlyComparison.currentIncome))
        assertEquals(0, BigDecimal("3000000").compareTo(report.monthlyComparison.currentExpense))
        assertEquals(0, BigDecimal("70.00").compareTo(report.monthlyComparison.currentSavingsRatePercent))
        assertEquals(0, BigDecimal("50.00").compareTo(report.monthlyComparison.previousSavingsRatePercent))
        assertEquals(0, BigDecimal("2000000").compareTo(report.monthlyComparison.incomeDelta))
        assertEquals(0, BigDecimal("-1000000").compareTo(report.monthlyComparison.expenseDelta))

        // 2. Grafik mingguan (November = 30 hari -> 5 minggu: M1..M5)
        assertEquals(5, report.cashflowSeries.size)
        assertEquals(0, BigDecimal("10000000").compareTo(report.cashflowSeries[0].income)) // 2 Nov -> M1
        assertEquals(0, BigDecimal("2000000").compareTo(report.cashflowSeries[0].expense))
        assertEquals(0, BigDecimal("1000000").compareTo(report.cashflowSeries[2].expense)) // 15 Nov -> M3 (995rb + 5rb admin)

        // 3. Peringkat pengeluaran per kategori (total 100.00%)
        assertEquals(3, report.categoryExpenseBreakdown.size)
        assertEquals(TransactionCategory.FOOD_BEVERAGE, report.categoryExpenseBreakdown[0].category)
        assertEquals(1, report.categoryExpenseBreakdown[0].rank)
        assertEquals(TransactionCategory.TRANSPORTATION, report.categoryExpenseBreakdown[1].category)
        assertEquals(TransactionCategory.ADMIN_FEE, report.categoryExpenseBreakdown[2].category)
        val totalCatPct = report.categoryExpenseBreakdown.fold(BigDecimal.ZERO) { acc, it -> acc + it.percentage }
        assertEquals(0, BigDecimal("100.00").compareTo(totalCatPct))

        // 4. Tren 6 bulan Savings Rate (Jun..Nov)
        assertEquals(6, report.savingsRateTrend6Months.size)
        assertEquals(YearMonth.of(2026, 6), report.savingsRateTrend6Months.first().yearMonth)
        assertNull(report.savingsRateTrend6Months.first().savingsRatePercent) // income 0 -> null
        assertEquals(0, BigDecimal("70.00").compareTo(report.savingsRateTrend6Months.last().savingsRatePercent))

        // 5. Filter rentang Net Worth: 1B (2 titik), 3B (3 titik), 1T (4 titik), Semua (5 titik)
        assertEquals(2, report.netWorthTrend.size)
        assertEquals(3, BuildAnalyticsReportUseCase.filterNetWorthSnapshots(snapshots, NetWorthRange.THREE_MONTHS, today).size)
        assertEquals(4, BuildAnalyticsReportUseCase.filterNetWorthSnapshots(snapshots, NetWorthRange.ONE_YEAR, today).size)
        assertEquals(5, BuildAnalyticsReportUseCase.filterNetWorthSnapshots(snapshots, NetWorthRange.ALL, today).size)

        // 6. Kinerja investasi per kelas aset
        assertEquals(2, report.investmentPerformanceByClass.size)
        val stockPerf = report.investmentPerformanceByClass.first { it.assetType == AssetType.STOCK }
        assertEquals(0, BigDecimal("2000000").compareTo(stockPerf.floatingPl))
        assertEquals(0, BigDecimal("25").compareTo(stockPerf.roiPercent))
        val goldPerf = report.investmentPerformanceByClass.first { it.assetType == AssetType.GOLD }
        assertEquals(0, BigDecimal("-200000").compareTo(goldPerf.floatingPl))
        assertEquals(0, BigDecimal("-10").compareTo(goldPerf.roiPercent))
    }
}
