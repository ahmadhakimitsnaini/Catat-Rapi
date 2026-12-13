package com.example.catatrapi.ui.analytics

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.AssetClassPerformance
import com.example.catatrapi.domain.model.CashflowBarBucket
import com.example.catatrapi.domain.model.CashflowChartGranularity
import com.example.catatrapi.domain.model.CategoryExpenseRankItem
import com.example.catatrapi.domain.model.ExportFormat
import com.example.catatrapi.domain.model.MonthlyComparisonSummary
import com.example.catatrapi.domain.model.MonthlySavingsRatePoint
import com.example.catatrapi.domain.model.NetWorthRange
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.usecase.PrepareMonthlyExportReportUseCase
import com.example.catatrapi.ui.components.CatatRapiFilledButton
import com.example.catatrapi.ui.components.CatatRapiMonthSelector
import com.example.catatrapi.ui.components.CatatRapiOutlinedButton
import com.example.catatrapi.ui.components.CatatRapiTopAppBar
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DonutChartWithLegend
import com.example.catatrapi.ui.components.DonutSliceUi
import com.example.catatrapi.ui.portfolio.formatSignedCurrency
import com.example.catatrapi.ui.portfolio.formatSignedPercent
import com.example.catatrapi.ui.theme.CatatChartGold
import com.example.catatrapi.ui.theme.CatatChartViolet
import com.example.catatrapi.ui.theme.CatatError
import com.example.catatrapi.ui.theme.CatatLavender
import com.example.catatrapi.ui.theme.CatatLime
import com.example.catatrapi.ui.theme.CatatNeutral
import com.example.catatrapi.ui.theme.CatatOutline
import com.example.catatrapi.ui.theme.CatatSuccess
import com.example.catatrapi.ui.theme.CatatWarning
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
private val SHORT_MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yy", ID_LOCALE)
private val SNAPSHOT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", ID_LOCALE)

/**
 * Tab 4 Analitik sesuai Figma (3:38610 & 3:34453) dengan seluruh fitur analitik eksisting tetap aktif:
 * 1. Month Selector bersih
 * 2. Kartu Pemasukan & Pengeluaran + perbandingan bulan sebelumnya
 * 3. Kartu "Masuk vs keluar" dengan Vico Bar Chart (#B2F45B & #B3A3FF)
 * 4. Kartu Hero "Tingkat tabungan" (#B2F45B) + disclaimer
 * 5. Kartu lanjutan: Pengeluaran per Kategori, Tren 6 Bulan Savings Rate, Tren Net Worth, Kinerja Investasi
 */
@Composable
fun AnalyticsScreen(
    uiState: AnalyticsUiState,
    snackbarHostState: SnackbarHostState? = null,
    onOpenSettings: () -> Unit = {},
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectGranularity: (CashflowChartGranularity) -> Unit,
    onSelectNetWorthRange: (NetWorthRange) -> Unit,
    onExportReport: (ExportFormat, Uri) -> Unit = { _, _ -> },
    onConsumeMessage: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState?.showSnackbar(message)
        onConsumeMessage()
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.CSV.mimeType),
        onResult = { uri ->
            if (uri != null) {
                onExportReport(ExportFormat.CSV, uri)
            }
        },
    )

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.PDF.mimeType),
        onResult = { uri ->
            if (uri != null) {
                onExportReport(ExportFormat.PDF, uri)
            }
        },
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        CatatRapiTopAppBar(
            title = "Analitik",
            trailingIconRes = R.drawable.ic_lucide_settings,
            trailingContentDescription = "Pengaturan",
            onTrailingClick = onOpenSettings,
            showProtectionStrip = true,
        )

        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = colors.lime)
            }
            return@Column
        }

        val report: AnalyticsReport = uiState.report
        val monthLabel = remember(report.selectedMonth) {
            report.selectedMonth.format(MONTH_YEAR_FMT).replaceFirstChar { it.titlecase(ID_LOCALE) }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Month Selector bersih (Figma 3:38622)
                item {
                    CatatRapiMonthSelector(
                        monthLabel = monthLabel,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth,
                    )
                }

                // 2. Kartu Ringkasan Pemasukan & Pengeluaran (Figma 3:38626)
                item {
                    MonthlyTotalsCard(
                        selectedMonth = report.selectedMonth,
                        comparison = report.monthlyComparison,
                    )
                }

                // 3. Kartu "Masuk vs keluar" Bar Chart (Figma 3:38635)
                item {
                    CashflowBarChartCard(
                        granularity = report.granularity,
                        buckets = report.cashflowSeries,
                        onSelectGranularity = onSelectGranularity,
                    )
                }

                // 4. Kartu Hero "Tingkat tabungan" #B2F45B (Figma 3:38661)
                item {
                    SavingsRateHeroCard(comparison = report.monthlyComparison)
                }

                // 5. Catatan Disclaimer (Figma 3:38667)
                item {
                    Text(
                        text = "Tidak termasuk transfer, setoran target, dan konversi aset.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.muted,
                    )
                }

                // 6. Grafik Donat & Peringkat Pengeluaran per Kategori
                item {
                    CategoryExpenseBreakdownCard(
                        items = report.categoryExpenseBreakdown,
                        totalExpense = report.totalCategoryExpense,
                    )
                }

                // 7. Tren 6 Bulan Savings Rate
                item {
                    SavingsRateTrendCard(
                        currentRate = report.monthlyComparison.currentSavingsRatePercent,
                        previousRate = report.monthlyComparison.previousSavingsRatePercent,
                        points = report.savingsRateTrend6Months,
                    )
                }

                // 8. Grafik Garis Tren Net Worth (1B / 3B / 1T / Semua)
                item {
                    NetWorthTrendCard(
                        selectedRange = report.netWorthRange,
                        snapshots = report.netWorthTrend,
                        onSelectRange = onSelectNetWorthRange,
                    )
                }

                // 9. Ringkasan Kinerja Investasi per Kelas Aset
                item {
                    InvestmentPerformanceCard(
                        totalMarketValue = report.totalInvestmentMarketValue,
                        totalFloatingPl = report.totalInvestmentFloatingPl,
                        totalRoiPercent = report.totalInvestmentRoiPercent,
                        classes = report.investmentPerformanceByClass,
                    )
                }

                // 10. Ekspor Laporan Bulanan (DB-05: CSV & PDF via SAF)
                item {
                    MonthlyReportExportCard(
                        monthLabel = monthLabel,
                        isExporting = uiState.isExporting,
                        onExportCsv = {
                            createCsvLauncher.launch(
                                PrepareMonthlyExportReportUseCase.suggestedFileName(
                                    yearMonth = report.selectedMonth,
                                    format = ExportFormat.CSV,
                                )
                            )
                        },
                        onExportPdf = {
                            createPdfLauncher.launch(
                                PrepareMonthlyExportReportUseCase.suggestedFileName(
                                    yearMonth = report.selectedMonth,
                                    format = ExportFormat.PDF,
                                )
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyTotalsCard(
    selectedMonth: YearMonth,
    comparison: MonthlyComparisonSummary,
) {
    val colors = MaterialTheme.catatColors
    val prevMonthName = remember(selectedMonth) {
        selectedMonth.minusMonths(1)
            .format(DateTimeFormatter.ofPattern("MMMM", ID_LOCALE))
            .replaceFirstChar { it.titlecase(ID_LOCALE) }
    }
    val expenseDiffLine = remember(comparison, prevMonthName) {
        if (comparison.previousExpense.signum() > 0) {
            val pct = comparison.expenseDelta
                .multiply(BigDecimal(100))
                .divide(comparison.previousExpense, 1, RoundingMode.HALF_UP)
            "Pengeluaran ${formatSignedPercent(pct)} dari $prevMonthName ${CurrencyFormatter.format(comparison.previousExpense)}"
        } else {
            "Perubahan pengeluaran ${formatSignedCurrency(comparison.expenseDelta)} dari $prevMonthName"
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Pemasukan",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    Text(
                        text = CurrencyFormatter.format(comparison.currentIncome),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                        color = colors.success,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Pengeluaran",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    Text(
                        text = CurrencyFormatter.format(comparison.currentExpense),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = expenseDiffLine,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun CashflowBarChartCard(
    granularity: CashflowChartGranularity,
    buckets: List<CashflowBarBucket>,
    onSelectGranularity: (CashflowChartGranularity) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val hasData = buckets.any { it.income.signum() > 0 || it.expense.signum() > 0 }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Masuk vs keluar",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CashflowChartGranularity.entries.forEach { option ->
                        FilterChip(
                            selected = granularity == option,
                            onClick = { onSelectGranularity(option) },
                            label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            if (!hasData) {
                Text(
                    text = "Belum ada pemasukan atau pengeluaran pada bulan ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                CashflowVicoBarChart(buckets = buckets)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ChartLegendDot(label = "Pemasukan", color = colors.lime)
                ChartLegendDot(label = "Pengeluaran", color = colors.lavender)
            }
        }
    }
}

@Composable
private fun SavingsRateHeroCard(
    comparison: MonthlyComparisonSummary,
) {
    val colors = MaterialTheme.catatColors
    val rateDisplay = comparison.currentSavingsRatePercent?.let {
        "${it.setScale(0, RoundingMode.HALF_UP).toPlainString()}%"
    } ?: "—"

    val deltaPointsSuffix = remember(comparison) {
        val cur = comparison.currentSavingsRatePercent
        val prev = comparison.previousSavingsRatePercent
        if (cur != null && prev != null) {
            val diff = cur.subtract(prev).setScale(0, RoundingMode.HALF_UP).toInt()
            when {
                diff > 0 -> " · naik $diff poin"
                diff < 0 -> " · turun ${-diff} poin"
                else -> " · stabil"
            }
        } else {
            ""
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.lime,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Tingkat tabungan",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onAccent,
                )
                Text(
                    text = "Selisih ${CurrencyFormatter.format(comparison.currentNetCashflow)}$deltaPointsSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onAccent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = rateDisplay,
                style = MaterialTheme.typography.displaySmall,
                color = colors.onAccent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CategoryExpenseBreakdownCard(
    items: List<CategoryExpenseRankItem>,
    totalExpense: BigDecimal,
) {
    val colors = MaterialTheme.catatColors
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Pengeluaran per kategori",
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
            )

            if (items.isEmpty()) {
                Text(
                    text = "Belum ada pengeluaran tercatat pada bulan ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                val slices = remember(items) {
                    items.map { item ->
                        DonutSliceUi(
                            id = item.category.name,
                            label = "#${item.rank} ${item.category.labelId}",
                            amount = item.amount,
                            percentage = item.percentage,
                            color = colorForExpenseCategory(item.category),
                        )
                    }
                }
                DonutChartWithLegend(
                    slices = slices,
                    centerTitle = "Total keluar",
                    centerValue = CurrencyFormatter.format(totalExpense),
                    selectedSliceId = selectedCategoryId,
                    onSliceSelect = { selectedCategoryId = it },
                    chartSize = 148.dp,
                    strokeWidth = 22.dp,
                )
            }
        }
    }
}

@Composable
private fun SavingsRateTrendCard(
    currentRate: BigDecimal?,
    previousRate: BigDecimal?,
    points: List<MonthlySavingsRatePoint>,
) {
    val colors = MaterialTheme.catatColors
    val hasAnyIncome = points.any { it.savingsRatePercent != null }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tren tingkat tabungan (6 bulan)",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "(Pemasukan − Pengeluaran) / Pemasukan",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatSignedPercent(currentRate),
                        style = MaterialTheme.typography.titleSmall,
                        color = when {
                            currentRate == null -> colors.muted
                            currentRate.signum() >= 0 -> colors.success
                            else -> colors.error
                        },
                    )
                    previousRate?.let { prev ->
                        Text(
                            text = "Bln lalu: ${formatSignedPercent(prev)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = colors.muted,
                        )
                    }
                }
            }

            if (!hasAnyIncome) {
                Text(
                    text = "Catat pemasukan bulanan untuk melihat tren 6 bulan terakhir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                SavingsRateTrendVicoChart(points = points)

                HorizontalDivider(color = colors.outline)

                points.forEach { pt ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pt.yearMonth.format(SHORT_MONTH_YEAR_FMT)
                                .replaceFirstChar { it.titlecase(ID_LOCALE) },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                        Text(
                            text = formatSignedPercent(pt.savingsRatePercent),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = when {
                                pt.savingsRatePercent == null -> colors.muted
                                pt.savingsRatePercent.signum() >= 0 -> colors.success
                                else -> colors.error
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetWorthTrendCard(
    selectedRange: NetWorthRange,
    snapshots: List<NetWorthSnapshot>,
    onSelectRange: (NetWorthRange) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val firstSnap = snapshots.firstOrNull()
    val lastSnap = snapshots.lastOrNull()
    val rangeDelta = if (firstSnap != null && lastSnap != null && snapshots.size >= 2) {
        lastSnap.netWorth.subtract(firstSnap.netWorth)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Tren kekayaan",
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NetWorthRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(range.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            if (snapshots.isEmpty()) {
                Text(
                    text = "Belum ada snapshot kekayaan pada rentang ${selectedRange.label}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Kekayaan terakhir",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                        Text(
                            text = CurrencyFormatter.format(lastSnap!!.netWorth),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                    }
                    if (rangeDelta != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Perubahan (${selectedRange.label})",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                            )
                            Text(
                                text = formatSignedCurrency(rangeDelta),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (rangeDelta.signum() >= 0) colors.success else colors.error,
                            )
                        }
                    }
                }

                if (snapshots.size >= 2) {
                    NetWorthTrendVicoChart(snapshots = snapshots)
                } else {
                    val onlyDate = LocalDate.ofEpochDay(lastSnap!!.dateEpochDay).format(SNAPSHOT_DATE_FMT)
                    Text(
                        text = "Snapshot tercatat pada $onlyDate. Grafik garis akan muncul setelah minimal 2 hari snapshot terkumpul.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun InvestmentPerformanceCard(
    totalMarketValue: BigDecimal,
    totalFloatingPl: BigDecimal,
    totalRoiPercent: BigDecimal?,
    classes: List<AssetClassPerformance>,
) {
    val colors = MaterialTheme.catatColors
    val totalColor = if (totalFloatingPl.signum() >= 0) colors.success else colors.error

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Kinerja investasi per kelas aset",
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
            )

            if (classes.isEmpty()) {
                Text(
                    text = "Belum ada aset investasi di portofolio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Total nilai pasar",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                        Text(
                            text = CurrencyFormatter.format(totalMarketValue),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Floating P/L & ROI",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                        Text(
                            text = "${formatSignedCurrency(totalFloatingPl)} (${formatSignedPercent(totalRoiPercent)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = totalColor,
                        )
                    }
                }

                HorizontalDivider(color = colors.outline)

                classes.forEach { item ->
                    val plColor = if (item.floatingPl.signum() >= 0) colors.success else colors.error
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.assetType.label} (${item.assetCount} aset)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                            )
                            Text(
                                text = "Nilai ${CurrencyFormatter.format(item.marketValue)} · Modal ${CurrencyFormatter.format(item.costBasis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatSignedCurrency(item.floatingPl),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = plColor,
                            )
                            Text(
                                text = formatSignedPercent(item.roiPercent),
                                style = MaterialTheme.typography.labelSmall,
                                color = plColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyReportExportCard(
    monthLabel: String,
    isExporting: Boolean,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Ekspor laporan bulanan",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
                Text(
                    text = "Simpan arsip pemasukan, pengeluaran per kategori, dan daftar transaksi $monthLabel ke perangkat melalui Storage Access Framework.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }

            if (isExporting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.lime,
                    )
                    Text(
                        text = "Menyusun berkas laporan…",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CatatRapiOutlinedButton(
                    text = "Ekspor CSV",
                    onClick = onExportCsv,
                    enabled = !isExporting,
                    modifier = Modifier.weight(1f),
                )
                CatatRapiFilledButton(
                    text = "Ekspor PDF",
                    onClick = onExportPdf,
                    enabled = !isExporting,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ChartLegendDot(
    label: String,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

private fun colorForExpenseCategory(category: TransactionCategory): Color = when (category) {
    TransactionCategory.FOOD_BEVERAGE -> CatatLime
    TransactionCategory.TRANSPORTATION -> CatatLavender
    TransactionCategory.BILLS_UTILITIES -> CatatChartViolet
    TransactionCategory.SHOPPING -> CatatChartGold
    TransactionCategory.ENTERTAINMENT -> CatatSuccess
    TransactionCategory.HEALTH -> CatatWarning
    TransactionCategory.EDUCATION -> CatatError
    TransactionCategory.SUBSCRIPTION -> CatatNeutral
    TransactionCategory.ADMIN_FEE -> CatatOutline
    else -> CatatNeutral
}
