package com.example.catatrapi.ui.portfolio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.InvestmentLogType
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.theme.finance
import java.math.BigDecimal

@Composable
fun PortfolioDetailScreen(
    uiState: PortfolioDetailUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onBuy: (walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit,
    onSell: (walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit,
    onUpdateManualPrice: (newPrice: BigDecimal) -> Unit,
    onSyncMarketPrice: () -> Unit = {},
    onConsumeMessage: () -> Unit,
) {
    var tradeMode by remember { mutableStateOf<InvestmentTradeMode?>(null) }
    var showPriceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    val walletNameById = remember(uiState.wallets) {
        uiState.wallets.associate { it.id to it.name }
    }

    val valuation = uiState.valuation
    when {
        uiState.isLoading -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator() }

        valuation == null -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Aset portofolio tidak ditemukan.", style = MaterialTheme.typography.titleMedium)
            Button(onClick = onBack) { Text("Kembali") }
        }

        else -> {
            val portfolio = valuation.portfolio
            val side = Modifier.padding(horizontal = 16.dp)
            val floatingPlColor = if (valuation.floatingPl.signum() >= 0) {
                MaterialTheme.finance.income
            } else {
                MaterialTheme.finance.expense
            }
            val realizedPlColor = if (uiState.totalRealizedPl.signum() >= 0) {
                MaterialTheme.finance.income
            } else {
                MaterialTheme.finance.expense
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = portfolio.symbol,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        text = portfolio.assetType.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = portfolio.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = onSyncMarketPrice,
                            enabled = !uiState.isSyncingPrice,
                        ) {
                            if (uiState.isSyncingPrice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_refresh_cw),
                                    contentDescription = "Sinkronkan Harga Pasar",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        EffectivePriceSourceBadge(source = valuation.effectivePriceSource)
                    }
                }

                item {
                    Card(modifier = side.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Nilai Pasar Posisi",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = CurrencyFormatter.format(valuation.marketValue),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Floating P/L: ${formatSignedCurrency(valuation.floatingPl)} (${formatSignedPercent(valuation.roiPercent)})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = floatingPlColor,
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            DetailMetricRow(
                                label = "Kuantitas Dimiliki",
                                value = "${formatAssetQuantity(portfolio.quantity)} ${portfolio.unit}",
                            )
                            DetailMetricRow(
                                label = "Average Buy Price",
                                value = CurrencyFormatter.format(portfolio.avgBuyPrice),
                            )
                            DetailMetricRow(
                                label = "Harga Pasar Efektif",
                                value = CurrencyFormatter.format(valuation.marketPrice),
                            )
                            DetailMetricRow(
                                label = "Total Modal (Cost Basis)",
                                value = CurrencyFormatter.format(valuation.costBasis),
                            )
                            DetailMetricRow(
                                label = "Total Realized P/L",
                                value = formatSignedCurrency(uiState.totalRealizedPl),
                                valueColor = realizedPlColor,
                            )
                            DetailMetricRow(
                                label = "Pembaruan Harga",
                                value = valuation.priceAt?.let {
                                    DateFormatterId.shortDateTime(it) +
                                        if (valuation.isPriceStale) " (Tertunda)" else ""
                                } ?: "Estimasi dari harga beli",
                                valueColor = if (valuation.isPriceStale) {
                                    MaterialTheme.finance.warning
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = side.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { tradeMode = InvestmentTradeMode.BUY },
                            enabled = uiState.wallets.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { Text("Beli") }
                        OutlinedButton(
                            onClick = { tradeMode = InvestmentTradeMode.SELL },
                            enabled = uiState.wallets.isNotEmpty() && portfolio.quantity.signum() > 0,
                            modifier = Modifier.weight(1f),
                        ) { Text("Jual") }
                        FilledTonalButton(
                            onClick = { showPriceSheet = true },
                            modifier = Modifier.weight(1.2f),
                        ) { Text("Perbarui Harga") }
                    }
                }

                item {
                    Text(
                        text = "Riwayat Transaksi Aset (${uiState.logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = side.padding(top = 4.dp),
                    )
                }

                if (uiState.logs.isEmpty()) {
                    item {
                        Card(modifier = side.fillMaxWidth()) {
                            Text(
                                text = "Belum ada riwayat pembelian atau penjualan untuk aset ini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(uiState.logs, key = { it.id }) { log ->
                        InvestmentLogItemCard(
                            log = log,
                            unit = portfolio.unit,
                            walletName = walletNameById[log.walletId] ?: "Dompet #${log.walletId}",
                            modifier = side,
                        )
                    }
                }
            }

            tradeMode?.let { mode ->
                InvestmentTradeSheet(
                    mode = mode,
                    portfolio = portfolio,
                    wallets = uiState.wallets,
                    spendable = uiState.spendable,
                    onDismiss = { tradeMode = null },
                    onConfirm = { walletId, quantity, price, fee ->
                        tradeMode = null
                        when (mode) {
                            InvestmentTradeMode.BUY -> onBuy(walletId, quantity, price, fee)
                            InvestmentTradeMode.SELL -> onSell(walletId, quantity, price, fee)
                        }
                    },
                )
            }

            if (showPriceSheet) {
                UpdateManualPriceSheet(
                    portfolio = portfolio,
                    onDismiss = { showPriceSheet = false },
                    onConfirm = { _, newPrice ->
                        showPriceSheet = false
                        onUpdateManualPrice(newPrice)
                    },
                )
            }
        }
    }
}

@Composable
private fun InvestmentLogItemCard(
    log: InvestmentLog,
    unit: String,
    walletName: String,
    modifier: Modifier = Modifier,
) {
    val isBuy = log.type == InvestmentLogType.BUY
    val gross = log.quantity.multiply(log.price)
    val cashImpact = if (isBuy) gross.add(log.fee) else gross.subtract(log.fee)
    val badgeBg = if (isBuy) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val badgeFg = if (isBuy) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg,
                    ) {
                        Text(
                            text = if (isBuy) "BELI" else "JUAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = DateFormatterId.shortDateTime(log.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = if (isBuy) {
                        "-${CurrencyFormatter.format(cashImpact)}"
                    } else {
                        "+${CurrencyFormatter.format(cashImpact)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isBuy) MaterialTheme.finance.expense else MaterialTheme.finance.income,
                )
            }

            Text(
                text = "${formatAssetQuantity(log.quantity)} $unit @ ${CurrencyFormatter.format(log.price)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = buildString {
                        append(walletName)
                        if (log.fee.signum() > 0) {
                            append(" • Biaya ${CurrencyFormatter.format(log.fee)}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!isBuy && log.realizedPl != null) {
                    val plColor = if (log.realizedPl.signum() >= 0) {
                        MaterialTheme.finance.income
                    } else {
                        MaterialTheme.finance.expense
                    }
                    Text(
                        text = "P/L: ${formatSignedCurrency(log.realizedPl)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = plColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}
