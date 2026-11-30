package com.example.catatrapi.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.AssetDistribution
import com.example.catatrapi.domain.model.AssetDistributionBucket
import com.example.catatrapi.domain.model.NetWorthSummary
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.components.DonutChartWithLegend
import com.example.catatrapi.ui.components.DonutSliceUi
import com.example.catatrapi.ui.portfolio.formatSignedCurrency
import com.example.catatrapi.ui.portfolio.formatSignedPercent
import com.example.catatrapi.ui.theme.finance

/**
 * DB-01: Kartu Total Net Worth di Dashboard dengan perubahan vs bulan lalu (nominal & %)
 * serta label peringatan "Harga tertunda" bila usia last_price_at > 24 jam.
 */
@Composable
fun DashboardNetWorthCard(
    summary: NetWorthSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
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
                Text(
                    text = "Total Net Worth",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )

                if (summary.hasStalePrice) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.finance.warning.copy(alpha = 0.22f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.finance.warning,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Harga tertunda",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.finance.warning,
                            )
                        }
                    }
                } else if (summary.hasEstimatedPrice) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    ) {
                        Text(
                            text = "Sebagian estimasi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Text(
                text = CurrencyFormatter.format(summary.netWorth),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )

            // Perubahan vs bulan lalu (nominal & %)
            val changeAmt = summary.changeAmountVsLastMonth
            val changePct = summary.changePercentVsLastMonth
            if (changeAmt != null) {
                val changeColor = if (changeAmt.signum() >= 0) {
                    MaterialTheme.finance.income
                } else {
                    MaterialTheme.finance.expense
                }
                val pctSuffix = changePct?.let { " (${formatSignedPercent(it)})" } ?: ""
                Text(
                    text = "${formatSignedCurrency(changeAmt)}$pctSuffix vs bulan lalu",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = changeColor,
                )
            } else {
                Text(
                    text = "Snapshot harian tercatat • Perbandingan bulan lalu akan muncul otomatis",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }

            if (summary.hasStalePrice && summary.oldestPriceTimestamp != null) {
                Text(
                    text = "Berdasarkan harga per ${DateFormatterId.shortDateTime(summary.oldestPriceTimestamp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.finance.warning,
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.15f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Total Kas (termasuk Target)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        text = CurrencyFormatter.format(summary.totalWalletBalance),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Portofolio Investasi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        text = CurrencyFormatter.format(summary.totalInvestmentValue),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

/**
 * DB-02: Grafik Donat Distribusi Aset (Kas Bebas, Dana Target, Saham, Reksadana, Emas, Kripto; total = 100%).
 */
@Composable
fun AssetDistributionCard(
    distribution: AssetDistribution,
    onOpenAnalytics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSliceId by remember { mutableStateOf<String?>(null) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Distribusi Aset",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Komposisi kas bebas, dana target, dan kelas investasi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onOpenAnalytics) {
                    Text("Analytics")
                }
            }

            if (distribution.isEmpty) {
                Text(
                    text = "Belum ada aset atau saldo tercatat untuk menampilkan komposisi kekayaan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val donutSlices = remember(distribution.slices) {
                    distribution.slices.map { slice ->
                        DonutSliceUi(
                            id = slice.bucket.name,
                            label = slice.bucket.label,
                            amount = slice.amount,
                            percentage = slice.percentage,
                            color = colorForAssetBucket(slice.bucket),
                        )
                    }
                }
                DonutChartWithLegend(
                    slices = donutSlices,
                    centerTitle = "Total Kekayaan",
                    centerValue = CurrencyFormatter.format(distribution.totalWealth),
                    selectedSliceId = selectedSliceId,
                    onSliceSelect = { selectedSliceId = it },
                )
            }
        }
    }
}

internal fun colorForAssetBucket(bucket: AssetDistributionBucket): Color = when (bucket) {
    AssetDistributionBucket.FREE_CASH -> Color(0xFF2E7D32)      // Hijau tua — Kas Bebas
    AssetDistributionBucket.ALLOCATED_GOALS -> Color(0xFF00897B) // Teal — Dana Target
    AssetDistributionBucket.STOCK -> Color(0xFF1565C0)           // Biru — Saham
    AssetDistributionBucket.MUTUAL_FUND -> Color(0xFF6A1B9A)     // Ungu — Reksadana
    AssetDistributionBucket.GOLD -> Color(0xFFF9A825)            // Emas — Emas
    AssetDistributionBucket.CRYPTO -> Color(0xFFE65100)          // Oranye — Kripto
}
