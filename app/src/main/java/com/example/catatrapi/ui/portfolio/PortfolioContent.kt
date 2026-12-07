package com.example.catatrapi.ui.portfolio

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.AssetValuation
import com.example.catatrapi.domain.model.EffectivePriceSource
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.theme.finance
import java.math.BigDecimal

@Composable
fun PortfolioContent(
    uiState: PortfolioUiState,
    snackbarHostState: SnackbarHostState,
    onAddAsset: (
        assetType: AssetType,
        symbol: String,
        name: String,
        unit: String?,
        quantity: BigDecimal,
        avgBuyPrice: BigDecimal,
        initialManualPrice: BigDecimal?,
    ) -> Unit,
    onUpdateManualPrice: (portfolioId: Long, newPrice: BigDecimal) -> Unit,
    onBuyAsset: (portfolioId: Long, walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit =
        { _, _, _, _, _ -> },
    onSellAsset: (portfolioId: Long, walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit =
        { _, _, _, _, _ -> },
    onOpenAssetDetail: (portfolioId: Long) -> Unit = {},
    onSyncMarketPrices: () -> Unit = {},
    onConsumeMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var editingPricePortfolio by remember { mutableStateOf<Portfolio?>(null) }
    var tradeTarget by remember { mutableStateOf<Pair<Portfolio, InvestmentTradeMode>?>(null) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Portofolio Investasi",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (uiState.valuations.isNotEmpty()) {
                IconButton(
                    onClick = onSyncMarketPrices,
                    enabled = !uiState.isSyncingPrices,
                ) {
                    if (uiState.isSyncingPrices) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Sinkronkan Harga Pasar",
                        )
                    }
                }
            }
            FilledTonalButton(onClick = { showAddSheet = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Tambah Aset")
            }
        }

        when {
            uiState.isLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            uiState.valuations.isEmpty() -> EmptyPortfolioPlaceholder(onAddClick = { showAddSheet = true })

            else -> LazyColumn(
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "portfolio_summary") {
                    PortfolioSummaryCard(
                        totalMarketValue = uiState.totalMarketValue,
                        totalCostBasis = uiState.totalCostBasis,
                        totalFloatingPl = uiState.totalFloatingPl,
                        totalRoiPercent = uiState.totalRoiPercent,
                        assetCount = uiState.valuations.size,
                        hasEstimatedPrice = uiState.hasEstimatedPrice,
                        hasStalePrice = uiState.hasStalePrice,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                items(uiState.valuations, key = { it.portfolio.id }) { valuation ->
                    PortfolioAssetCard(
                        valuation = valuation,
                        canTrade = uiState.wallets.isNotEmpty(),
                        onClick = { onOpenAssetDetail(valuation.portfolio.id) },
                        onBuyClick = { tradeTarget = valuation.portfolio to InvestmentTradeMode.BUY },
                        onSellClick = { tradeTarget = valuation.portfolio to InvestmentTradeMode.SELL },
                        onUpdatePriceClick = { editingPricePortfolio = valuation.portfolio },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddPortfolioAssetSheet(
            onDismiss = { showAddSheet = false },
            onSave = { type, symbol, name, unit, qty, avgPrice, manualPrice ->
                showAddSheet = false
                onAddAsset(type, symbol, name, unit, qty, avgPrice, manualPrice)
            },
        )
    }

    editingPricePortfolio?.let { target ->
        UpdateManualPriceSheet(
            portfolio = target,
            onDismiss = { editingPricePortfolio = null },
            onConfirm = { id, newPrice ->
                editingPricePortfolio = null
                onUpdateManualPrice(id, newPrice)
            },
        )
    }

    tradeTarget?.let { (target, mode) ->
        InvestmentTradeSheet(
            mode = mode,
            portfolio = target,
            wallets = uiState.wallets,
            spendable = uiState.spendable,
            onDismiss = { tradeTarget = null },
            onConfirm = { walletId, quantity, price, fee ->
                tradeTarget = null
                when (mode) {
                    InvestmentTradeMode.BUY -> onBuyAsset(target.id, walletId, quantity, price, fee)
                    InvestmentTradeMode.SELL -> onSellAsset(target.id, walletId, quantity, price, fee)
                }
            },
        )
    }
}

@Composable
private fun PortfolioSummaryCard(
    totalMarketValue: BigDecimal,
    totalCostBasis: BigDecimal,
    totalFloatingPl: BigDecimal,
    totalRoiPercent: BigDecimal?,
    assetCount: Int,
    hasEstimatedPrice: Boolean,
    hasStalePrice: Boolean,
    modifier: Modifier = Modifier,
) {
    val plColor = if (totalFloatingPl.signum() >= 0) {
        MaterialTheme.finance.income
    } else {
        MaterialTheme.finance.expense
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Total Nilai Pasar Portofolio",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = CurrencyFormatter.format(totalMarketValue),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )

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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Total Floating P/L",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${formatSignedCurrency(totalFloatingPl)} (${formatSignedPercent(totalRoiPercent)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = plColor,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Total Modal",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = CurrencyFormatter.format(totalCostBasis),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            val notes = buildList {
                add("$assetCount aset tercatat")
                if (hasEstimatedPrice) add("Sebagian memakai harga estimasi")
                if (hasStalePrice) add("Ada harga tertunda (>24 jam)")
            }
            Text(
                text = notes.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun PortfolioAssetCard(
    valuation: AssetValuation,
    canTrade: Boolean,
    onClick: () -> Unit,
    onBuyClick: () -> Unit,
    onSellClick: () -> Unit,
    onUpdatePriceClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val portfolio = valuation.portfolio
    val plColor = if (valuation.floatingPl.signum() >= 0) {
        MaterialTheme.finance.income
    } else {
        MaterialTheme.finance.expense
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = portfolio.symbol,
                        style = MaterialTheme.typography.titleMedium,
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
                Spacer(modifier = Modifier.width(8.dp))
                EffectivePriceSourceBadge(source = valuation.effectivePriceSource)
            }

            Text(
                text = portfolio.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Posisi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${formatAssetQuantity(portfolio.quantity)} ${portfolio.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Nilai Pasar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(valuation.marketValue),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Harga Beli Rata-rata",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(portfolio.avgBuyPrice),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Harga Pasar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(valuation.marketPrice),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Floating P/L",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${formatSignedCurrency(valuation.floatingPl)} (${formatSignedPercent(valuation.roiPercent)})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = plColor,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = buildString {
                        append(
                            valuation.priceAt?.let { "Diperbarui ${DateFormatterId.shortDateTime(it)}" }
                                ?: "Belum ada pembaruan harga"
                        )
                        if (valuation.isPriceStale) {
                            append(" • Harga tertunda")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (valuation.isPriceStale) {
                        MaterialTheme.finance.warning
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onBuyClick,
                    enabled = canTrade,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Beli", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onSellClick,
                    enabled = canTrade && portfolio.quantity.signum() > 0,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Jual", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onUpdatePriceClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Harga", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun EffectivePriceSourceBadge(source: EffectivePriceSource) {
    val label = effectivePriceSourceBadgeLabel(source)
    val containerColor = when (source) {
        EffectivePriceSource.ESTIMATE -> MaterialTheme.finance.warning.copy(alpha = 0.18f)
        EffectivePriceSource.LIVE_API, EffectivePriceSource.CACHED_API ->
            MaterialTheme.finance.income.copy(alpha = 0.18f)
        EffectivePriceSource.MANUAL -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = when (source) {
        EffectivePriceSource.ESTIMATE -> MaterialTheme.finance.warning
        EffectivePriceSource.LIVE_API, EffectivePriceSource.CACHED_API -> MaterialTheme.finance.income
        EffectivePriceSource.MANUAL -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyPortfolioPlaceholder(onAddClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Belum ada aset portofolio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Tambahkan saham, reksadana, emas, atau kripto untuk memantau posisi, melakukan beli/jual aset, serta melihat Floating P/L.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onAddClick) { Text("Tambah Aset Pertama") }
        }
    }
}
