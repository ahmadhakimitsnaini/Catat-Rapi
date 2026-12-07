package com.example.catatrapi.ui.goals

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.ui.components.CatatRapiSectionHeading
import com.example.catatrapi.ui.components.CatatRapiSegmentedControl
import com.example.catatrapi.ui.components.CatatRapiTopAppBar
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.StickyActionDock
import com.example.catatrapi.ui.portfolio.PortfolioContent
import com.example.catatrapi.ui.portfolio.PortfolioUiState
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal

/**
 * Tab 3 Target & Aset sesuai Figma (3:36668 & 3:37613):
 * - Header seragam + Protection Strip
 * - Pill Segmented Control ("Target" / "Portofolio")
 * - Segmen Target: Ringkasan alokasi + Prioritasmu (+ mode Urutkan) + GoalCard + Sticky Action Dock ("Buat target")
 * - Segmen Portofolio: didelegasikan ke PortfolioContent
 */
@Composable
fun GoalsScreen(
    uiState: GoalsUiState,
    snackbarHostState: SnackbarHostState,
    selectedSegment: Int = 0,
    onSelectSegment: (Int) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onCreateGoal: (name: String, targetAmount: BigDecimal, deadline: Long) -> Unit,
    onOpenGoal: (goalId: Long) -> Unit,
    onConsumeMessage: () -> Unit,
    onMoveGoalPriority: (goalId: Long, moveUp: Boolean) -> Unit = { _, _ -> },
    portfolioUiState: PortfolioUiState = PortfolioUiState(isLoading = false),
    onAddPortfolioAsset: (
        assetType: AssetType,
        symbol: String,
        name: String,
        unit: String?,
        quantity: BigDecimal,
        avgBuyPrice: BigDecimal,
        initialManualPrice: BigDecimal?,
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateManualAssetPrice: (portfolioId: Long, newPrice: BigDecimal) -> Unit = { _, _ -> },
    onBuyPortfolioAsset: (portfolioId: Long, walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit =
        { _, _, _, _, _ -> },
    onSellPortfolioAsset: (portfolioId: Long, walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit =
        { _, _, _, _, _ -> },
    onOpenPortfolioAsset: (portfolioId: Long) -> Unit = {},
    onSyncPortfolioMarketPrices: () -> Unit = {},
    onConsumePortfolioMessage: () -> Unit = {},
) {
    val colors = MaterialTheme.catatColors
    var showForm by remember { mutableStateOf(false) }
    var isReorderMode by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    val totalAllocated = remember(uiState.items) {
        uiState.items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.savedAmount) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        CatatRapiTopAppBar(
            title = "Target & aset",
            trailingIconRes = R.drawable.ic_lucide_settings,
            trailingContentDescription = "Pengaturan",
            onTrailingClick = onOpenSettings,
            showProtectionStrip = true,
        )

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            CatatRapiSegmentedControl(
                options = listOf("Target", "Portofolio"),
                selectedIndex = selectedSegment,
                onSelect = onSelectSegment,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        if (selectedSegment == 1) {
            PortfolioContent(
                uiState = portfolioUiState,
                snackbarHostState = snackbarHostState,
                onAddAsset = onAddPortfolioAsset,
                onUpdateManualPrice = onUpdateManualAssetPrice,
                onBuyAsset = onBuyPortfolioAsset,
                onSellAsset = onSellPortfolioAsset,
                onOpenAssetDetail = onOpenPortfolioAsset,
                onSyncMarketPrices = onSyncPortfolioMarketPrices,
                onConsumeMessage = onConsumePortfolioMessage,
                modifier = Modifier.weight(1f),
            )
            return@Column
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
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
                    // Ringkasan total dialokasikan (Figma 3:36685)
                    item(key = "goal_summary") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Dialokasikan ke ${uiState.items.size} target",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                                Text(
                                    text = CurrencyFormatter.format(totalAllocated),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_piggy_bank),
                                contentDescription = null,
                                tint = colors.lime,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }

                    // Heading Prioritasmu + aksi Urutkan (Figma 3:36690)
                    item(key = "goal_heading") {
                        CatatRapiSectionHeading(
                            title = "Prioritasmu",
                            actionLabel = if (uiState.items.size > 1) {
                                if (isReorderMode) "Selesai" else "Urutkan"
                            } else {
                                null
                            },
                            onActionClick = { isReorderMode = !isReorderMode },
                        )
                    }

                    if (uiState.items.isEmpty()) {
                        item(key = "empty_goals") {
                            EmptyGoalsCard()
                        }
                    } else {
                        val totalCount = uiState.items.size
                        itemsIndexed(uiState.items, key = { _, item -> item.goal.id }) { index, item ->
                            GoalCard(
                                item = item,
                                onClick = { onOpenGoal(item.goal.id) },
                                showReorderControls = isReorderMode,
                                onMoveUp = if (totalCount > 1 && index > 0) {
                                    { onMoveGoalPriority(item.goal.id, true) }
                                } else {
                                    null
                                },
                                onMoveDown = if (totalCount > 1 && index < totalCount - 1) {
                                    { onMoveGoalPriority(item.goal.id, false) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }

            // Sticky Action Dock (Figma 3:36716)
            StickyActionDock(
                buttonText = "Buat target",
                onClick = { showForm = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (showForm) {
        GoalFormSheet(
            onDismiss = { showForm = false },
            onSave = { name, amount, deadline ->
                showForm = false
                onCreateGoal(name, amount, deadline)
            },
        )
    }
}

@Composable
private fun EmptyGoalsCard() {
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
                painter = painterResource(id = R.drawable.ic_lucide_piggy_bank),
                contentDescription = null,
                tint = colors.lime,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Target pertamamu dimulai di sini",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )
            Text(
                text = "Sisihkan sedikit demi sedikit untuk hal yang berarti. Ketuk \"Buat target\" di bawah untuk memulai.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}
