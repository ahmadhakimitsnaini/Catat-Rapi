package com.example.catatrapi.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.AssetDistribution
import com.example.catatrapi.domain.model.AssetDistributionBucket
import com.example.catatrapi.domain.model.NetWorthSummary
import com.example.catatrapi.ui.components.CatatRapiSectionHeading
import com.example.catatrapi.ui.components.CatatRapiStatusChip
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.components.DonutChartWithLegend
import com.example.catatrapi.ui.components.DonutSliceUi
import com.example.catatrapi.ui.portfolio.formatSignedCurrency
import com.example.catatrapi.ui.portfolio.formatSignedPercent
import com.example.catatrapi.ui.theme.CatatChartGold
import com.example.catatrapi.ui.theme.CatatChartViolet
import com.example.catatrapi.ui.theme.CatatLavender
import com.example.catatrapi.ui.theme.CatatLime
import com.example.catatrapi.ui.theme.CatatNeutral
import com.example.catatrapi.ui.theme.CatatOutline
import com.example.catatrapi.ui.theme.catatColors

/**
 * DB-01: Kartu Kekayaan Bersih di Dashboard sesuai Figma (3:34784):
 * Latar #1C1C1F, radius 20dp, toggle privasi ikon mata, perubahan vs bulan lalu, dan timestamp harga.
 */
@Composable
fun DashboardNetWorthCard(
    summary: NetWorthSummary,
    isBalanceHidden: Boolean,
    onToggleBalanceHidden: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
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
                    text = "Kekayaan bersih",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onToggleBalanceHidden,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (isBalanceHidden) R.drawable.ic_lucide_eye_off else R.drawable.ic_lucide_eye,
                        ),
                        contentDescription = if (isBalanceHidden) "Tampilkan nominal" else "Sembunyikan nominal",
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Text(
                text = if (isBalanceHidden) "Rp••••••••" else CurrencyFormatter.format(summary.netWorth),
                style = MaterialTheme.typography.displaySmall,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val changeAmt = summary.changeAmountVsLastMonth
            val changePct = summary.changePercentVsLastMonth
            if (changeAmt != null) {
                val changeColor = if (changeAmt.signum() >= 0) colors.success else colors.error
                val pctSuffix = changePct?.let { " · ${formatSignedPercent(it)}" } ?: ""
                Text(
                    text = if (isBalanceHidden) {
                        "•••• dari bulan lalu"
                    } else {
                        "${formatSignedCurrency(changeAmt)}$pctSuffix dari bulan lalu"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = changeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "Snapshot harian tercatat · perbandingan bulan lalu otomatis",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 2,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val timestampLabel = summary.oldestPriceTimestamp?.let {
                    "Harga per ${DateFormatterId.shortDateTime(it)}"
                } ?: "Kas ${CurrencyFormatter.format(summary.totalWalletBalance)} · Investasi ${CurrencyFormatter.format(summary.totalInvestmentValue)}"

                Text(
                    text = if (isBalanceHidden) "Data lokal terenkripsi" else timestampLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (summary.hasStalePrice) {
                    CatatRapiStatusChip(
                        label = "Harga tertunda",
                        containerColor = colors.warningBg,
                        contentColor = colors.warning,
                    )
                } else if (summary.hasEstimatedPrice) {
                    CatatRapiStatusChip(
                        label = "Sebagian estimasi",
                        containerColor = colors.outline,
                        contentColor = colors.muted,
                    )
                }
            }
        }
    }
}

/**
 * DB-02: Grafik Donat Distribusi Aset memakai palet 6 warna resmi Figma (3:34453).
 */
@Composable
fun AssetDistributionCard(
    distribution: AssetDistribution,
    onOpenAnalytics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    var selectedSliceId by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CatatRapiSectionHeading(
                title = "Komposisi kekayaan",
                actionLabel = "Analitik",
                onActionClick = onOpenAnalytics,
            )

            if (distribution.isEmpty) {
                Text(
                    text = "Belum ada aset atau saldo tercatat untuk menampilkan komposisi kekayaan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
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
                    centerTitle = "Total",
                    centerValue = "100%",
                    selectedSliceId = selectedSliceId,
                    onSliceSelect = { selectedSliceId = it },
                    chartSize = 140.dp,
                    strokeWidth = 22.dp,
                )
            }
        }
    }
}

internal fun colorForAssetBucket(bucket: AssetDistributionBucket): Color = when (bucket) {
    AssetDistributionBucket.FREE_CASH -> CatatLime        // #B2F45B — Kas Bebas
    AssetDistributionBucket.ALLOCATED_GOALS -> CatatLavender // #B3A3FF — Dana Target
    AssetDistributionBucket.STOCK -> CatatChartViolet     // #8673D5 — Saham
    AssetDistributionBucket.MUTUAL_FUND -> CatatChartGold // #D6BD79 — Reksadana
    AssetDistributionBucket.GOLD -> CatatNeutral          // #85858F — Emas
    AssetDistributionBucket.CRYPTO -> CatatOutline        // #39393F — Kripto
}
