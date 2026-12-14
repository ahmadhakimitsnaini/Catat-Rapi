package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.CategoryExpenseRankItem
import com.example.catatrapi.domain.model.MonthlyComparisonSummary
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyReportCsvFormatterTest {

    private val zoneId: ZoneId = ZoneId.of("Asia/Jakarta")

    @Test
    fun `format produces valid CSV with UTF-8 BOM, summary, categories, and escaped transactions`() {
        val month = YearMonth.of(2026, 12)
        val occurredAt = LocalDateTime.of(2026, 12, 10, 9, 30)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val report = AnalyticsReport(
            selectedMonth = month,
            monthlyComparison = MonthlyComparisonSummary(
                currentMonth = month,
                currentIncome = BigDecimal("10000000"),
                currentExpense = BigDecimal("2500000"),
                currentSavingsRatePercent = BigDecimal("75.00"),
                previousIncome = BigDecimal.ZERO,
                previousExpense = BigDecimal.ZERO,
                previousSavingsRatePercent = null,
            ),
            categoryExpenseBreakdown = listOf(
                CategoryExpenseRankItem(
                    rank = 1,
                    category = TransactionCategory.FOOD_BEVERAGE,
                    amount = BigDecimal("2500000"),
                    percentage = BigDecimal("100.00"),
                ),
            ),
            totalCategoryExpense = BigDecimal("2500000"),
            totalInvestmentMarketValue = BigDecimal("15000000"),
            totalInvestmentFloatingPl = BigDecimal("1250000"),
        )

        val tx = Transaction(
            id = 1L,
            walletId = 10L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("150000"),
            fee = BigDecimal.ZERO,
            category = TransactionCategory.FOOD_BEVERAGE,
            note = "Makan siang, \"tim\" & kopi",
            occurredAt = occurredAt,
            createdAt = occurredAt,
        )

        val csv = MonthlyReportCsvFormatter.format(
            data = MonthlyReportExportData(
                selectedMonth = month,
                report = report,
                transactions = listOf(tx),
                walletNamesById = mapOf(10L to "BCA Utama"),
            ),
            zoneId = zoneId,
        )

        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("Periode,2026-12"))
        assertTrue(csv.contains("Total Pemasukan (IDR),10000000"))
        assertTrue(csv.contains("Total Pengeluaran (IDR),2500000"))
        assertTrue(csv.contains("Arus Kas Bersih (IDR),7500000"))
        assertTrue(csv.contains("Tingkat Tabungan (Savings Rate),75.00%"))
        assertTrue(csv.contains("1,${TransactionCategory.FOOD_BEVERAGE.labelId},2500000,100.00"))
        assertTrue(
            csv.contains(
                "2026-12-10 09:30,Pengeluaran,BCA Utama,,${TransactionCategory.FOOD_BEVERAGE.labelId},150000,0,\"Makan siang, \"\"tim\"\" & kopi\"",
            ),
        )
    }

    @Test
    fun `format handles empty month without division or missing section errors`() {
        val month = YearMonth.of(2026, 1)
        val csv = MonthlyReportCsvFormatter.format(
            data = MonthlyReportExportData(
                selectedMonth = month,
                report = AnalyticsReport(selectedMonth = month),
                transactions = emptyList(),
                walletNamesById = emptyMap(),
            ),
            zoneId = zoneId,
        )

        assertTrue(csv.contains("Periode,2026-01"))
        assertTrue(csv.contains("Tingkat Tabungan (Savings Rate),N/A"))
        assertTrue(csv.contains("-,Belum ada pengeluaran kategori,0,0.00"))
    }

    @Test
    fun `suggestedFileName formats year month and extension consistently`() {
        assertEquals(
            "CatatRapi_Laporan_2026-12.csv",
            MonthlyReportCsvFormatter.suggestedFileName(YearMonth.of(2026, 12), "csv"),
        )
        assertEquals(
            "CatatRapi_Laporan_2026-12.pdf",
            MonthlyReportCsvFormatter.suggestedFileName(YearMonth.of(2026, 12), "pdf"),
        )
    }
}
