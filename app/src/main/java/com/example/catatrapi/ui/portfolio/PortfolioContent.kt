package com.example.catatrapi.ui.portfolio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.AssetValuation
import com.example.catatrapi.domain.model.EffectivePriceSource
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.ui.components.CatatRapiOutlinedButton
import com.example.catatrapi.ui.components.CatatRapiStatusChip
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.components.StickyActionDock
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal

/**
 * Segmen Portofolio pada tab Target & Aset sesuai Figma (3:37613):
 * - Kartu Hero #B2F45B (Nilai pasar investasi + Laba belum direalisasi + Modal/timestamp)
 * - Section heading "N asetmu" + tombol Sync Harga Pasar + Rincian posisi
 * - Daftar kartu Asset Position (#1C1C1F, radius 20dp)
 * - Sticky Action Dock ("Beli aset" / "Tambah aset")
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val colors = MaterialTheme.catatColors
    var showAddSheet by remember { mutableStateOf(false) }
    var showBuyPickerSheet by remember { mutableStateOf(false) }
    var editingPricePortfolio by remember { mutableStateOf<Portfolio?>(null) }
    var tradeTarget by remember { mutableStateOf<Pair<Portfolio, InvestmentTradeMode>?>(null) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    val latestPriceTimestamp = remember(uiState.valuations) {
        uiState.valuations.mapNotNull { it.portfolio.lastPriceAt }.maxOrNull()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when {
            uiState.isLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(color = colors.lime) }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (uiState.valuations.isEmpty()) {
                    item(key = "empty_portfolio") {
                        EmptyPortfolioCard()
                    }
                } else {
                    item(key = "portfolio_summary") {
                        PortfolioHeroCard(
                            totalMarketValue = uiState.totalMarketValue,
                            totalCostBasis = uiState.totalCostBasis,
                            totalFloatingPl = uiState.totalFloatingPl,
                            totalRoiPercent = uiState.totalRoiPercent,
                            latestPriceTimestamp = latestPriceTimestamp,
                            hasEstimatedPrice = uiState.hasEstimatedPrice,
                            hasStalePrice = uiState.hasStalePrice,
                        )
                    }

                    item(key = "portfolio_heading") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${uiState.valuations.size} asetmu",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = onSyncMarketPrices,
                                enabled = !uiState.isSyncingPrices,
                                modifier = Modifier.size(40.dp),
                            ) {
                                if (uiState.isSyncingPrices) {
                                    CircularProgressIndicator(
                                        color = colors.lime,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_lucide_refresh_cw),
                                        contentDescription = "Sinkronkan harga pasar",
                                        tint = colors.muted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = "+ Tambah aset",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.lime,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showAddSheet = true }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                            )
                        }
                    }

                    items(uiState.valuations, key = { it.portfolio.id }) { valuation ->
                        PortfolioPositionCard(
                            valuation = valuation,
                            onClick = { onOpenAssetDetail(valuation.portfolio.id) },
                        )
                    }
                }
            }
        }

        StickyActionDock(
            buttonText = if (uiState.valuations.isEmpty()) "Tambah aset" else "Beli aset",
            onClick = {
                if (uiState.valuations.isEmpty()) {
                    showAddSheet = true
                } else {
                    showBuyPickerSheet = true
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showBuyPickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBuyPickerSheet = false },
            sheetState = sheetState,
            containerColor = colors.card,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Pilih aset untuk dibeli",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
                uiState.valuations.forEachIndexed { idx, valItem ->
                    val asset = valItem.portfolio
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = uiState.wallets.isNotEmpty()) {
                                showBuyPickerSheet = false
                                tradeTarget = asset to InvestmentTradeMode.BUY
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = asset.name.ifBlank { asset.symbol },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${asset.symbol} · ${formatAssetQuantity(asset.quantity)} ${asset.unit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                            )
                        }
                        Text(
                            text = CurrencyFormatter.format(valItem.marketValue),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.lime,
                        )
                    }
                    if (idx < uiState.valuations.lastIndex) {
                        HorizontalDivider(color = colors.outline)
                    }
                }
                CatatRapiOutlinedButton(
                    text = "Tambah aset baru",
                    onClick = {
                        showBuyPickerSheet = false
                        showAddSheet = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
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
private fun PortfolioHeroCard(
    totalMarketValue: BigDecimal,
    totalCostBasis: BigDecimal,
    totalFloatingPl: BigDecimal,
    totalRoiPercent: BigDecimal?,
    latestPriceTimestamp: Long?,
    hasEstimatedPrice: Boolean,
    hasStalePrice: Boolean,
) {
    val colors = MaterialTheme.catatColors
    val isProfit = totalFloatingPl.signum() >= 0
    val plColor = if (isProfit) colors.successOnAccent else colors.errorOnAccent
    val plLabel = if (isProfit) "Laba belum direalisasi" else "Rugi belum direalisasi"

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.lime,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Nilai pasar investasi",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onAccent,
            )
            Text(
                text = CurrencyFormatter.format(totalMarketValue),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$plLabel ${formatSignedCurrency(totalFloatingPl)} · ${formatSignedPercent(totalRoiPercent)}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = plColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val footerParts = buildList {
                add("Modal ${CurrencyFormatter.format(totalCostBasis)}")
                latestPriceTimestamp?.let { add("Harga per ${DateFormatterId.shortDateTime(it)}") }
                if (hasStalePrice) add("Ada harga tertunda")
                else if (hasEstimatedPrice) add("Sebagian estimasi")
            }
            Text(
                text = footerParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.onAccent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PortfolioPositionCard(
    valuation: AssetValuation,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val portfolio = valuation.portfolio
    val isProfit = valuation.floatingPl.signum() >= 0
    val plColor = if (isProfit) colors.success else colors.error

    val primaryTitle = when {
        portfolio.name.isBlank() || portfolio.name.equals(portfolio.symbol, ignoreCase = true) -> portfolio.symbol
        else -> portfolio.name
    }
    val quantityText = "${formatAssetQuantity(portfolio.quantity)} ${portfolio.unit}"

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = primaryTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = quantityText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = CurrencyFormatter.format(valuation.marketValue),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                        color = colors.text,
                        maxLines = 1,
                    )
                    Text(
                        text = "${formatSignedCurrency(valuation.floatingPl)} · ${formatSignedPercent(valuation.roiPercent)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = plColor,
                        maxLines = 1,
                    )
                }
            }

            if (valuation.isPriceStale || valuation.effectivePriceSource == EffectivePriceSource.ESTIMATE) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (valuation.isPriceStale) {
                        CatatRapiStatusChip(
                            label = "Harga tertunda",
                            containerColor = colors.warningBg,
                            contentColor = colors.warning,
                        )
                    }
                    if (valuation.effectivePriceSource == EffectivePriceSource.ESTIMATE) {
                        CatatRapiStatusChip(
                            label = "Perkiraan",
                            containerColor = colors.outline,
                            contentColor = colors.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EffectivePriceSourceBadge(
    source: EffectivePriceSource,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    val (bg, fg, label) = when (source) {
        EffectivePriceSource.LIVE_API, EffectivePriceSource.CACHED_API ->
            Triple(colors.successBg, colors.success, effectivePriceSourceBadgeLabel(source))
        EffectivePriceSource.MANUAL ->
            Triple(colors.outline, colors.muted, effectivePriceSourceBadgeLabel(source))
        EffectivePriceSource.ESTIMATE ->
            Triple(colors.warningBg, colors.warning, effectivePriceSourceBadgeLabel(source))
    }
    CatatRapiStatusChip(
        label = label,
        containerColor = bg,
        contentColor = fg,
        modifier = modifier,
    )
}

@Composable
private fun EmptyPortfolioCard() {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_chart_column_increasing),
                contentDescription = null,
                tint = colors.lime,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Belum ada aset investasi",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )
            Text(
                text = "Catat saham, reksadana, emas, atau kripto untuk memantau nilai pasar serta laba/rugi portofoliomu.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}
