package com.example.catatrapi.ui.dashboard

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.GoalImpactWarning
import com.example.catatrapi.domain.model.ImpactWarningReport
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.ui.components.AlertBannerTone
import com.example.catatrapi.ui.components.CatatRapiAlertBanner
import com.example.catatrapi.ui.components.CatatRapiFilledButton
import com.example.catatrapi.ui.components.CatatRapiProgressBar
import com.example.catatrapi.ui.components.CatatRapiSectionHeading
import com.example.catatrapi.ui.components.CatatRapiTopAppBar
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

/**
 * Tab 1 Beranda sesuai Figma (3:34772) sekaligus mempertahankan fitur bisnis eksisting:
 * 1. AppBar + Protection Strip
 * 2. Kartu Kekayaan Bersih (#1C1C1F) dengan toggle privasi mata
 * 3. Kartu Bebas Pakai (#B2F45B) berdampingan dengan Total Saldo
 * 4. Quick Actions 3-kolom seragam (Auto-Sweep Surplus, Beli Aset, Transfer)
 * 5. Target Terdekat + Lihat Semua
 * 6. Banner Impact Warning (kondisional), Komposisi Kekayaan (Donut), & 5 Transaksi Terbaru
 */
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    snackbarHostState: SnackbarHostState,
    onOpenGoalDetail: (goalId: Long) -> Unit,
    onOpenGoalsTab: () -> Unit,
    onOpenPortfolioTab: () -> Unit = {},
    onOpenCashflowTab: () -> Unit,
    onOpenAnalyticsTab: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onQuickTransferClick: () -> Unit,
    onEditTransactionClick: (Transaction) -> Unit,
    onExecuteAutoSweep: () -> Unit,
    onDismissImpactBanner: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onSaveFinancialSettings: (
        minimumBuffer: BigDecimal,
        sweepBufferOverride: BigDecimal?,
        dailyExpenseLimitOverride: BigDecimal?,
        biometricLockEnabled: Boolean,
        lockTimeoutSeconds: Long,
    ) -> Unit = { _, _, _, _, _ -> },
    onConsumeMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    val coroutineScope = rememberCoroutineScope()
    var showAutoSweepDialog by remember { mutableStateOf(false) }
    var isBalanceHidden by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    val walletNameById = remember(uiState.wallets) {
        uiState.wallets.associate { it.id to it.name }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        CatatRapiTopAppBar(
            title = uiState.userFirstName?.let { "Halo, $it" } ?: "Beranda",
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
        } else {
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1. Kartu Kekayaan Bersih
                    item {
                        DashboardNetWorthCard(
                            summary = uiState.netWorthSummary,
                            isBalanceHidden = isBalanceHidden,
                            onToggleBalanceHidden = { isBalanceHidden = !isBalanceHidden },
                            onClick = onOpenAnalyticsTab,
                        )
                    }

                    // 2. Kartu Bebas Pakai (#B2F45B)
                    item {
                        DashboardBalanceCard(
                            spendableBalance = uiState.spendableBalance,
                            isBalanceHidden = isBalanceHidden,
                            onClick = onOpenGoalsTab,
                        )
                    }

                    // Banner Impact Warning (GS-04) bila aktif
                    if (uiState.impactWarningReport.hasWarnings && !uiState.isImpactBannerDismissed) {
                        item {
                            ImpactWarningBanner(
                                report = uiState.impactWarningReport,
                                onClickGoal = onOpenGoalDetail,
                                onDismiss = onDismissImpactBanner,
                            )
                        }
                    }

                    // 3. Quick Actions 3-kolom seragam (Auto-Sweep Surplus, Beli Aset, Transfer)
                    item {
                        QuickActionsSection(
                            canAutoSweep = uiState.autoSweepPlan.canExecute,
                            canTransfer = uiState.wallets.size >= 2,
                            onAutoSweepClick = {
                                if (uiState.autoSweepPlan.canExecute) {
                                    showAutoSweepDialog = true
                                } else {
                                    val hint = if (uiState.topGoals.isEmpty()) {
                                        "Buat target tabungan aktif terlebih dahulu untuk menggunakan Auto-Sweep."
                                    } else {
                                        "Belum ada surplus di atas buffer Auto-Sweep untuk dialokasikan ke target."
                                    }
                                    coroutineScope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(hint)
                                    }
                                }
                            },
                            onBuyAssetClick = onOpenPortfolioTab,
                            onTransferClick = {
                                if (uiState.wallets.size >= 2) {
                                    onQuickTransferClick()
                                } else {
                                    coroutineScope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(
                                            "Tambahkan minimal 2 dompet di tab Arus Kas atau Pengaturan untuk transfer antar dompet.",
                                        )
                                    }
                                }
                            },
                        )
                    }

                    // 4. Target terdekat + Lihat semua
                    item {
                        TopGoalsSection(
                            topGoals = uiState.topGoals,
                            isBalanceHidden = isBalanceHidden,
                            onOpenGoalDetail = onOpenGoalDetail,
                            onOpenGoalsTab = onOpenGoalsTab,
                        )
                    }

                    // 5. Komposisi Kekayaan (Donut Chart DB-02)
                    item {
                        AssetDistributionCard(
                            distribution = uiState.assetDistribution,
                            onOpenAnalytics = onOpenAnalyticsTab,
                        )
                    }

                    // 6. Transaksi Terbaru
                    item {
                        CatatRapiSectionHeading(
                            title = "Transaksi terbaru",
                            actionLabel = "Lihat semua",
                            onActionClick = onOpenCashflowTab,
                        )
                    }

                    if (uiState.recentTransactions.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = colors.card,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Belum ada transaksi tercatat. Ketuk \"+ Transaksi\" untuk mencatat pemasukan atau pengeluaran pertamamu.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    } else {
                        items(uiState.recentTransactions, key = { it.id }) { tx ->
                            RecentTransactionRow(
                                transaction = tx,
                                walletName = walletNameById[tx.walletId] ?: "Dompet #${tx.walletId}",
                                toWalletName = tx.toWalletId?.let { walletNameById[it] ?: "Dompet #$it" },
                                isBalanceHidden = isBalanceHidden,
                                onClick = { onEditTransactionClick(tx) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAutoSweepDialog) {
        AutoSweepConfirmDialog(
            plan = uiState.autoSweepPlan,
            onDismiss = { showAutoSweepDialog = false },
            onConfirm = {
                showAutoSweepDialog = false
                onExecuteAutoSweep()
            },
        )
    }
}

@Composable
private fun DashboardBalanceCard(
    spendableBalance: SpendableBalance,
    isBalanceHidden: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.lime,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1.35f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Bebas pakai",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onAccent,
                    )
                    Text(
                        text = if (isBalanceHidden) {
                            "Rp••••••"
                        } else {
                            CurrencyFormatter.format(spendableBalance.spendableAmount)
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 23.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (spendableBalance.isOverAllocated) colors.errorOnAccent else colors.onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Total Saldo",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onAccent,
                    )
                    Text(
                        text = if (isBalanceHidden) {
                            "Rp••••••"
                        } else {
                            CurrencyFormatter.format(spendableBalance.totalWalletBalance)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = if (isBalanceHidden) {
                    "Dialokasikan ke target · tetap di dompet"
                } else {
                    "${CurrencyFormatter.format(spendableBalance.allocatedGoalsAmount)} dialokasikan · tetap di dompet"
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (spendableBalance.isOverAllocated) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.errorBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Alokasi melebihi saldo! Kurangi alokasi target atau tambah saldo dompet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImpactWarningBanner(
    report: ImpactWarningReport,
    onClickGoal: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val primary: GoalImpactWarning = report.primaryWarning ?: return
    val excessFormatted = CurrencyFormatter.format(
        primary.excessAmount.setScale(0, RoundingMode.HALF_UP),
    )
    val suffix = if (report.warnings.size > 1) " (+${report.warnings.size - 1} target lain)" else ""
    val message = "Belanja hari ini $excessFormatted di atas rata-rata. Target ${primary.goalName} mundur ${primary.delayDays} hari$suffix."

    CatatRapiAlertBanner(
        message = message,
        tone = if (report.hasHighPriorityWarning) AlertBannerTone.HIGH_PRIORITY else AlertBannerTone.WARNING,
        onClick = { onClickGoal(primary.goalId) },
        onDismiss = onDismiss,
    )
}

@Composable
private fun QuickActionsSection(
    canAutoSweep: Boolean,
    canTransfer: Boolean,
    onAutoSweepClick: () -> Unit,
    onBuyAssetClick: () -> Unit,
    onTransferClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuickActionTile(
            iconRes = R.drawable.ic_lucide_sparkles,
            label = "Auto-Sweep\nSurplus",
            enabled = canAutoSweep,
            onClick = onAutoSweepClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        QuickActionTile(
            iconRes = R.drawable.ic_lucide_chart_column_increasing,
            label = "Beli Aset",
            enabled = true,
            onClick = onBuyAssetClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        QuickActionTile(
            iconRes = R.drawable.ic_lucide_arrow_left_right,
            label = "Transfer",
            enabled = canTransfer,
            onClick = onTransferClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun QuickActionTile(
    @DrawableRes iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .alpha(if (enabled) 1f else 0.55f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.text,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TopGoalsSection(
    topGoals: List<DashboardGoalSummary>,
    isBalanceHidden: Boolean,
    onOpenGoalDetail: (Long) -> Unit,
    onOpenGoalsTab: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CatatRapiSectionHeading(
            title = "Target terdekat",
            actionLabel = "Lihat semua",
            onActionClick = onOpenGoalsTab,
        )

        if (topGoals.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Target pertamamu dimulai di sini",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text,
                    )
                    Text(
                        text = "Sisihkan sedikit demi sedikit untuk hal yang berarti agar saldo bebas pakai tetap aman.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    CatatRapiFilledButton(
                        text = "Buat target",
                        onClick = onOpenGoalsTab,
                    )
                }
            }
        } else {
            topGoals.forEach { summary ->
                val pct = (summary.progress * 100f).roundToInt()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenGoalDetail(summary.goal.id) },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(id = iconForGoalName(summary.goal.name)),
                                contentDescription = null,
                                tint = colors.lime,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "${summary.goal.name} · $pct%",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (isBalanceHidden) {
                                        "Rp•••••• dari Rp••••••"
                                    } else {
                                        "${CurrencyFormatter.format(summary.savedAmount)} dari ${CurrencyFormatter.format(summary.goal.targetAmount)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_chevron_right),
                                contentDescription = "Lihat detail target",
                                tint = colors.muted,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        CatatRapiProgressBar(progress = summary.progress)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentTransactionRow(
    transaction: Transaction,
    walletName: String,
    toWalletName: String?,
    isBalanceHidden: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val (iconRes, amountColor, amountPrefix) = when (transaction.type) {
        TransactionType.INCOME -> Triple(R.drawable.ic_lucide_arrow_up_down, colors.success, "+")
        TransactionType.EXPENSE -> Triple(R.drawable.ic_lucide_utensils, colors.text, "−")
        TransactionType.TRANSFER -> Triple(R.drawable.ic_lucide_arrow_left_right, colors.lavender, "")
        TransactionType.INVESTMENT_BUY -> Triple(R.drawable.ic_lucide_chart_column_increasing, colors.text, "−")
        TransactionType.INVESTMENT_SELL -> Triple(R.drawable.ic_lucide_chart_column_increasing, colors.success, "+")
    }

    val title = when (transaction.type) {
        TransactionType.TRANSFER -> "Transfer: $walletName → ${toWalletName ?: "-"}"
        TransactionType.INVESTMENT_BUY -> "Beli aset investasi"
        TransactionType.INVESTMENT_SELL -> "Jual aset investasi"
        else -> transaction.note?.takeIf { it.isNotBlank() } ?: transaction.category?.labelId ?: "Transaksi"
    }

    val subtitle = buildString {
        transaction.category?.labelId?.let {
            append(it)
            append(" · ")
        }
        append(walletName)
        append(" · ")
        append(DateFormatterId.short(transaction.occurredAt))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = if (transaction.type == TransactionType.INCOME) colors.success else colors.muted,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = if (isBalanceHidden) {
                    "Rp••••"
                } else {
                    "$amountPrefix${CurrencyFormatter.format(transaction.amount)}"
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = amountColor,
                maxLines = 1,
            )
        }
    }
}

@DrawableRes
internal fun iconForGoalName(name: String): Int {
    val lower = name.lowercase()
    return when {
        listOf("motor", "sepeda", "mobil", "kendaraan", "vespa").any { it in lower } ->
            R.drawable.ic_lucide_bike
        listOf("darurat", "kesehatan", "asuransi", "dana aman", "proteksi").any { it in lower } ->
            R.drawable.ic_lucide_shield_plus
        else -> R.drawable.ic_lucide_piggy_bank
    }
}
