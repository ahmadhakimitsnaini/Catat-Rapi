package com.example.catatrapi.ui.analytics

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.CashflowBarBucket
import com.example.catatrapi.domain.model.MonthlySavingsRatePoint
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.ui.theme.catatColors
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import com.patrykandpatrick.vico.core.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.core.cartesian.axis.Axis
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val SHORT_DAY_MONTH_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", ID_LOCALE)
private val SHORT_MONTH_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", ID_LOCALE)

/**
 * DB-03: Grafik batang Pemasukan (#B2F45B) vs Pengeluaran (#B3A3FF) sesuai Figma (3:38638 & 3:34453).
 */
@Composable
fun CashflowVicoBarChart(
    buckets: List<CashflowBarBucket>,
    modifier: Modifier = Modifier,
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val colors = MaterialTheme.catatColors
    val incomeColor = colors.lime
    val expenseColor = colors.lavender

    LaunchedEffect(buckets) {
        if (buckets.isNotEmpty()) {
            modelProducer.runTransaction {
                columnSeries {
                    series(buckets.map { it.income.toDouble() })
                    series(buckets.map { it.expense.toDouble() })
                }
            }
        }
    }

    val xFormatter = remember(buckets) {
        object : CartesianValueFormatter {
            override fun format(
                context: CartesianMeasuringContext,
                value: Double,
                verticalAxisPosition: Axis.Position.Vertical?,
            ): CharSequence {
                val index = value.roundToInt()
                return buckets.getOrNull(index)?.label ?: ""
            }
        }
    }
    val yFormatter = remember {
        object : CartesianValueFormatter {
            override fun format(
                context: CartesianMeasuringContext,
                value: Double,
                verticalAxisPosition: Axis.Position.Vertical?,
            ): CharSequence = formatCompactRupiah(value)
        }
    }

    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                        rememberLineComponent(
                            fill = fill(incomeColor),
                            thickness = 14.dp,
                            shape = CorneredShape.rounded(allPercent = 25),
                        ),
                        rememberLineComponent(
                            fill = fill(expenseColor),
                            thickness = 14.dp,
                            shape = CorneredShape.rounded(allPercent = 25),
                        ),
                    ),
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = yFormatter),
                bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = xFormatter),
            ),
            modelProducer = modelProducer,
            modifier = modifier
                .fillMaxWidth()
                .height(190.dp),
        )
    }
}

/**
 * DB-03: Grafik garis tren Savings Rate 6 bulan terakhir (#B2F45B) menggunakan Vico Chart.
 */
@Composable
fun SavingsRateTrendVicoChart(
    points: List<MonthlySavingsRatePoint>,
    modifier: Modifier = Modifier,
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val lineColor = MaterialTheme.catatColors.lime

    LaunchedEffect(points) {
        if (points.isNotEmpty()) {
            modelProducer.runTransaction {
                lineSeries {
                    series(points.map { (it.savingsRatePercent ?: BigDecimal.ZERO).toDouble() })
                }
            }
        }
    }

    val xFormatter = remember(points) {
        object : CartesianValueFormatter {
            override fun format(
                context: CartesianMeasuringContext,
                value: Double,
                verticalAxisPosition: Axis.Position.Vertical?,
            ): CharSequence {
                val idx = value.roundToInt()
                val ym = points.getOrNull(idx)?.yearMonth ?: return ""
                return ym.format(SHORT_MONTH_FMT)
            }
        }
    }
    val yFormatter = remember {
        object : CartesianValueFormatter {
            override fun format(
                context: CartesianMeasuringContext,
                value: Double,
                verticalAxisPosition: Axis.Position.Vertical?,
            ): CharSequence = "${value.roundToInt()}%"
        }
    }

    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(fill(lineColor)),
                        ),
                    ),
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = yFormatter),
                bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = xFormatter),
            ),
            modelProducer = modelProducer,
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp),
        )
    }
}

/**
 * DB-04: Grafik garis Tren Net Worth (#B2F45B) dari tabel NetWorthSnapshots menggunakan Vico Chart.
 */
@Composable
fun NetWorthTrendVicoChart(
    snapshots: List<NetWorthSnapshot>,
    lineColor: Color = MaterialTheme.catatColors.lime,
    modifier: Modifier = Modifier,
) {
    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(snapshots) {
        if (snapshots.isNotEmpty()) {
            modelProducer.runTransaction {
                lineSeries {
                    series(snapshots.map { it.netWorth.toDouble() })
                }
            }
        }
    }

    val xFormatter = remember(snapshots) {
        object : CartesianValueFormatter {
            override fun format(
                context: CartesianMeasuringContext,
                value: Double,
                verticalAxisPosition: Axis.Position.Vertical?,
            ): CharSequence {
                val idx = value.roundToInt()
                val snap = snapshots.getOrNull(idx) ?: return ""
                return LocalDate.ofEpochDay(snap.dateEpochDay).format(SHORT_DAY_MONTH_FMT)
            }
        }
    }
    val yFormatter = remember {
        object : CartesianValueFormatter {
            override fun format(
                context: CartesianMeasuringContext,
                value: Double,
                verticalAxisPosition: Axis.Position.Vertical?,
            ): CharSequence = formatCompactRupiah(value)
        }
    }

    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(fill(lineColor)),
                        ),
                    ),
                ),
                startAxis = VerticalAxis.rememberStart(valueFormatter = yFormatter),
                bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = xFormatter),
            ),
            modelProducer = modelProducer,
            modifier = modifier
                .fillMaxWidth()
                .height(190.dp),
        )
    }
}

internal fun formatCompactRupiah(value: Double): String {
    val sign = if (value < 0) "-" else ""
    val absVal = abs(value)
    return when {
        absVal >= 1_000_000_000.0 -> "${sign}${String.format(ID_LOCALE, "%.1f", absVal / 1_000_000_000.0)}M"
        absVal >= 1_000_000.0 -> "${sign}${String.format(ID_LOCALE, "%.1f", absVal / 1_000_000.0)}jt"
        absVal >= 1_000.0 -> "${sign}${(absVal / 1_000.0).roundToInt()}rb"
        else -> "${sign}${absVal.roundToInt()}"
    }
}
