package com.example.catatrapi.ui.analytics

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.AssetClassPerformance
import com.example.catatrapi.domain.model.CashflowBarBucket
import com.example.catatrapi.domain.model.CashflowChartGranularity
import com.example.catatrapi.domain.model.CategoryExpenseRankItem
import com.example.catatrapi.domain.model.MonthlyComparisonSummary
import com.example.catatrapi.domain.model.MonthlySavingsRatePoint
import com.example.catatrapi.domain.model.NetWorthRange
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DonutChartWithLegend
import com.example.catatrapi.ui.components.DonutSliceUi
import com.example.catatrapi.ui.portfolio.formatSignedCurrency
import com.example.catatrapi.ui.portfolio.formatSignedPercent
import com.example.catatrapi.ui.theme.finance
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
private val SHORT_MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yy", ID_LOCALE)
private val SNAPSHOT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", ID_LOCALE)

/**
 * Sprint 7 (DB-03 & DB-04): Tab 4 Analytics
 * - Selektor bulan & perbandingan bulan sebelumnya
 * - Grafik batang Pemasukan vs Pengeluaran mingguan/harian (Vico Chart)
 * - Grafik donat & peringkat Pengeluaran per Kategori
 * - Kalkulasi & tren 6 bulan Savings Rate
 * - Grafik garis Tren Net Worth (1B / 3B / 1T / Semua)
 * - Ringkasan kinerja investasi (Floating P/L & ROI per kelas aset)
 */
@Composable
fun AnalyticsScreen(
    uiState: AnalyticsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectGranularity: (CashflowChartGranularity) -> Unit,
    onSelectNetWorthRange: (NetWorthRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isLoading) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val report: AnalyticsReport = uiState.report

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Analytics & Net Worth",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Evaluasi arus kas bulanan, tingkat tabungan, dan pertumbuhan kekayaan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 1. Selektor Bulan & Perbandingan Bulan Sebelumnya (DB-03)
        item {
            MonthSelectorAndComparisonCard(
                selectedMonth = report.selectedMonth,
                comparison = report.monthlyComparison,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
            )
        }

        // 2. Grafik Batang Pemasukan vs Pengeluaran (Vico Chart)
        item {
            CashflowBarChartCard(
                granularity = report.granularity,
                buckets = report.cashflowSeries,
                onSelectGranularity = onSelectGranularity,
            )
        }

        // 3. Grafik Donat & Peringkat Pengeluaran per Kategori
        item {
            CategoryExpenseBreakdownCard(
                items = report.categoryExpenseBreakdown,
                totalExpense = report.totalCategoryExpense,
            )
        }

        // 4. Kalkulasi & Tren 6 Bulan Savings Rate
        item {
            SavingsRateTrendCard(
                currentRate = report.monthlyComparison.currentSavingsRatePercent,
                previousRate = report.monthlyComparison.previousSavingsRatePercent,
                points = report.savingsRateTrend6Months,
            )
        }

        // 5. Grafik Garis Tren Net Worth (DB-04: 1B, 3B, 1T, Semua)
        item {
            NetWorthTrendCard(
                selectedRange = report.netWorthRange,
                snapshots = report.netWorthTrend,
                onSelectRange = onSelectNetWorthRange,
            )
        }

        // 6. Ringkasan Kinerja Investasi per Kelas Aset
        item {
            InvestmentPerformanceCard(
                totalMarketValue = report.totalInvestmentMarketValue,
                totalFloatingPl = report.totalInvestmentFloatingPl,
                totalRoiPercent = report.totalInvestmentRoiPercent,
                classes = report.investmentPerformanceByClass,
            )
        }
    }
}

@Composable
private fun MonthSelectorAndComparisonCard(
    selectedMonth: YearMonth,
    comparison: MonthlyComparisonSummary,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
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
                IconButton(onClick = onPreviousMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Bulan Sebelumnya",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = selectedMonth.format(MONTH_YEAR_FMT)
                        .replaceFirstChar { it.titlecase(ID_LOCALE) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                IconButton(onClick = onNextMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Bulan Berikutnya",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonthlyMetricTile(
                    title = "Pemasukan",
                    value = CurrencyFormatter.format(comparison.currentIncome),
                    deltaText = "${formatSignedCurrency(comparison.incomeDelta)} vs bln lalu",
                    valueColor = MaterialTheme.finance.income,
                    modifier = Modifier.weight(1f),
                )
                MonthlyMetricTile(
                    title = "Pengeluaran",
                    value = CurrencyFormatter.format(comparison.currentExpense),
                    deltaText = "${formatSignedCurrency(comparison.expenseDelta)} vs bln lalu",
                    valueColor = MaterialTheme.finance.expense,
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Selisih Bersih Bulan Ini",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatSignedCurrency(comparison.currentNetCashflow),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (comparison.currentNetCashflow.signum() >= 0) {
                                MaterialTheme.finance.income
                            } else {
                                MaterialTheme.finance.expense
                            },
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Savings Rate",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatSignedPercent(comparison.currentSavingsRatePercent),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                comparison.currentSavingsRatePercent == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                comparison.currentSavingsRatePercent.signum() >= 0 -> MaterialTheme.finance.income
                                else -> MaterialTheme.finance.expense
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyMetricTile(
    title: String,
    value: String,
    deltaText: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
            )
            Text(
                text = deltaText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val hasData = buckets.any { it.income.signum() > 0 || it.expense.signum() > 0 }

    Card(modifier = Modifier.fillMaxWidth()) {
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
                    text = "Pemasukan vs Pengeluaran",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CashflowChartGranularity.entries.forEach { option ->
                        FilterChip(
                            selected = granularity == option,
                            onClick = { onSelectGranularity(option) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ChartLegendDot(label = "Pemasukan", color = MaterialTheme.finance.income)
                ChartLegendDot(label = "Pengeluaran", color = MaterialTheme.finance.expense)
            }

            if (!hasData) {
                Text(
                    text = "Belum ada pemasukan atau pengeluaran pada bulan ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                CashflowVicoBarChart(buckets = buckets)
            }
        }
    }
}

@Composable
private fun CategoryExpenseBreakdownCard(
    items: List<CategoryExpenseRankItem>,
    totalExpense: BigDecimal,
) {
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Pengeluaran per Kategori",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            if (items.isEmpty()) {
                Text(
                    text = "Belum ada pengeluaran tercatat pada bulan ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    centerTitle = "Total Keluar",
                    centerValue = CurrencyFormatter.format(totalExpense),
                    selectedSliceId = selectedCategoryId,
                    onSliceSelect = { selectedCategoryId = it },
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
    val hasAnyIncome = points.any { it.savingsRatePercent != null }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Tren Savings Rate (6 Bulan)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Rumus: (Pemasukan − Pengeluaran) / Pemasukan",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatSignedPercent(currentRate),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            currentRate == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            currentRate.signum() >= 0 -> MaterialTheme.finance.income
                            else -> MaterialTheme.finance.expense
                        },
                    )
                    previousRate?.let { prev ->
                        Text(
                            text = "Bln lalu: ${formatSignedPercent(prev)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!hasAnyIncome) {
                Text(
                    text = "Catat pemasukan bulanan untuk melihat tren Savings Rate 6 bulan terakhir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SavingsRateTrendVicoChart(points = points)

                HorizontalDivider()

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
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = formatSignedPercent(pt.savingsRatePercent),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                pt.savingsRatePercent == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                pt.savingsRatePercent.signum() >= 0 -> MaterialTheme.finance.income
                                else -> MaterialTheme.finance.expense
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
    val firstSnap = snapshots.firstOrNull()
    val lastSnap = snapshots.lastOrNull()
    val rangeDelta = if (firstSnap != null && lastSnap != null && snapshots.size >= 2) {
        lastSnap.netWorth.subtract(firstSnap.netWorth)
    } else {
        null
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Tren Net Worth",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NetWorthRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(range.label) },
                    )
                }
            }

            if (snapshots.isEmpty()) {
                Text(
                    text = "Belum ada snapshot Net Worth pada rentang ${selectedRange.label}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Net Worth Terakhir",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = CurrencyFormatter.format(lastSnap!!.netWorth),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (rangeDelta != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Perubahan (${selectedRange.label})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formatSignedCurrency(rangeDelta),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (rangeDelta.signum() >= 0) {
                                    MaterialTheme.finance.income
                                } else {
                                    MaterialTheme.finance.expense
                                },
                            )
                        }
                    }
                }

                if (snapshots.size >= 2) {
                    NetWorthTrendVicoChart(snapshots = snapshots)
                } else {
                    val onlyDate = LocalDate.ofEpochDay(lastSnap!!.dateEpochDay).format(SNAPSHOT_DATE_FMT)
                    Text(
                        text = "Snapshot tercatat pada $onlyDate. Grafik garis tren akan muncul setelah minimal 2 hari snapshot terkumpul.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val totalColor = if (totalFloatingPl.signum() >= 0) {
        MaterialTheme.finance.income
    } else {
        MaterialTheme.finance.expense
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Kinerja Investasi per Kelas Aset",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            if (classes.isEmpty()) {
                Text(
                    text = "Belum ada aset investasi di portofolio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Total Nilai Pasar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = CurrencyFormatter.format(totalMarketValue),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Total Floating P/L & ROI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${formatSignedCurrency(totalFloatingPl)} (${formatSignedPercent(totalRoiPercent)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = totalColor,
                        )
                    }
                }

                HorizontalDivider()

                classes.forEach { item ->
                    val plColor = if (item.floatingPl.signum() >= 0) {
                        MaterialTheme.finance.income
                    } else {
                        MaterialTheme.finance.expense
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.assetType.label} (${item.assetCount} aset)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Nilai: ${CurrencyFormatter.format(item.marketValue)} • Modal: ${CurrencyFormatter.format(item.costBasis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatSignedCurrency(item.floatingPl),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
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
private fun ChartLegendDot(
    label: String,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun colorForExpenseCategory(category: TransactionCategory): Color = when (category) {
    TransactionCategory.FOOD_BEVERAGE -> Color(0xFFE53935)
    TransactionCategory.TRANSPORTATION -> Color(0xFF1E88E5)
    TransactionCategory.BILLS_UTILITIES -> Color(0xFFFB8C00)
    TransactionCategory.SHOPPING -> Color(0xFF8E24AA)
    TransactionCategory.ENTERTAINMENT -> Color(0xFF00ACC1)
    TransactionCategory.HEALTH -> Color(0xFF43A047)
    TransactionCategory.EDUCATION -> Color(0xFF3949AB)
    TransactionCategory.SUBSCRIPTION -> Color(0xFFD81B60)
    TransactionCategory.ADMIN_FEE -> Color(0xFF6D4C41)
    else -> Color(0xFF546E7A)
}
