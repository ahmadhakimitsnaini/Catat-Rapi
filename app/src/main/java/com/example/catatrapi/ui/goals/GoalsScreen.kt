package com.example.catatrapi.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.ui.portfolio.PortfolioContent
import com.example.catatrapi.ui.portfolio.PortfolioUiState
import java.math.BigDecimal

@Composable
fun GoalsScreen(
    uiState: GoalsUiState,
    snackbarHostState: SnackbarHostState,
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
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }
    var showForm by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val segments = listOf("Goals", "Portofolio")
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            segments.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedSegment == index,
                    onClick = { selectedSegment = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = segments.size),
                ) {
                    Text(label, maxLines = 1)
                }
            }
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
            )
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Target Tabungan",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            FilledTonalButton(onClick = { showForm = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Buat Target")
            }
        }

        when {
            uiState.isLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            uiState.items.isEmpty() -> EmptyGoalsPlaceholder(onCreateClick = { showForm = true })

            else -> LazyColumn(
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val totalCount = uiState.items.size
                itemsIndexed(uiState.items, key = { _, item -> item.goal.id }) { index, item ->
                    GoalCard(
                        item = item,
                        onClick = { onOpenGoal(item.goal.id) },
                        priorityRank = index + 1,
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
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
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
private fun EmptyGoalsPlaceholder(onCreateClick: () -> Unit) {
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
                text = "Belum ada target tabungan",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Buat target pertama Anda, misalnya dana darurat atau laptop baru, lalu setor secara bertahap.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onCreateClick) { Text("Buat Target") }
        }
    }
}