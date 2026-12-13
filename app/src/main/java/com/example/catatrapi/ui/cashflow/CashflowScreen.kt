package com.example.catatrapi.ui.cashflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.paging.compose.LazyPagingItems
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.BudgetAlertLevel
import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.MonthlyCashflowSummary
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionFilter
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.ui.components.AlertBannerTone
import com.example.catatrapi.ui.components.CatatRapiAlertBanner
import com.example.catatrapi.ui.components.CatatRapiMonthSelector
import com.example.catatrapi.ui.components.CatatRapiSectionHeading
import com.example.catatrapi.ui.components.CatatRapiTopAppBar
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.onboarding.toReadableLabel
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Tab 2 Arus Kas sesuai Figma (3:35614) dengan seluruh fitur eksisting tetap aktif:
 * - Total Saldo + Carousel Dompet warna bergantian (#B2F45B, #B3A3FF, #1C1C1F) + CRUD Dompet
 * - Kartu Month Selector + Pemasukan / Pengeluaran / Selisih + akses Anggaran & Transaksi Berulang
 * - Amber Banner peringatan anggaran >= 80%
 * - Section Riwayat dengan toggle Search & Filter + Paging 3 swipe-to-edit/delete
 */
@Composable
fun CashflowScreen(
    uiState: CashflowUiState,
    pagedItems: LazyPagingItems<CashflowListItem>,
    snackbarHostState: SnackbarHostState,
    onOpenSettings: () -> Unit = {},
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectWalletFilter: (Long?) -> Unit,
    onSelectTypeFilter: (TransactionType?) -> Unit,
    onSelectCategoryFilter: (TransactionCategory?) -> Unit,
    onClearFilters: () -> Unit,
    onCreateWallet: (String, WalletType, BigDecimal) -> Unit,
    onUpdateWallet: (Long, String, WalletType) -> Unit,
    onArchiveWallet: (Long) -> Unit,
    onEditTransactionRequest: (Transaction) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onUpsertCategoryBudget: (TransactionCategory, BigDecimal) -> Unit = { _, _ -> },
    onDeleteCategoryBudget: (Long) -> Unit = {},
    onCreateRecurringTransaction: (
        walletId: Long,
        type: TransactionType,
        amount: BigDecimal,
        category: TransactionCategory,
        note: String?,
        frequency: RecurringFrequency,
        nextRunAt: Long,
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onToggleRecurringTransaction: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteRecurringTransaction: (Long) -> Unit = {},
    onRunDueRecurringNow: () -> Unit = {},
    onConsumeMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    var showWalletDialog by remember { mutableStateOf(false) }
    var showBudgetSheet by remember { mutableStateOf(false) }
    var showRecurringSheet by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<Wallet?>(null) }
    var archivingWallet by remember { mutableStateOf<Wallet?>(null) }
    var deletingTransaction by remember { mutableStateOf<Transaction?>(null) }

    val hasActiveFilter = uiState.filter != TransactionFilter()

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    val walletMap = remember(uiState.wallets) {
        uiState.wallets.associateBy { it.id }
    }

    val highlightedBudgetAlert = remember(uiState.categoryBudgets) {
        uiState.categoryBudgets
            .filter { it.alertLevel != BudgetAlertLevel.NORMAL }
            .maxByOrNull { it.usagePercentage }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        CatatRapiTopAppBar(
            title = "Arus kas",
            trailingIconRes = R.drawable.ic_lucide_settings,
            trailingContentDescription = "Pengaturan",
            onTrailingClick = onOpenSettings,
            showProtectionStrip = true,
        )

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
                contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Total Saldo & Carousel Dompet
                item {
                    WalletCarouselSection(
                        wallets = uiState.wallets,
                        spendableBalance = uiState.spendableBalance,
                        selectedWalletId = uiState.filter.walletId,
                        onSelectWallet = onSelectWalletFilter,
                        onAddWalletClick = {
                            editingWallet = null
                            showWalletDialog = true
                        },
                        onEditWalletClick = { wallet ->
                            editingWallet = wallet
                            showWalletDialog = true
                        },
                        onArchiveWalletClick = { wallet ->
                            archivingWallet = wallet
                        },
                    )
                }

                // 2. Kartu Ringkasan Bulanan & Month Selector
                item {
                    MonthlyCashflowCard(
                        selectedMonth = uiState.selectedMonth,
                        summary = uiState.monthlySummary,
                        categoryBudgetCount = uiState.categoryBudgets.size,
                        activeRecurringCount = uiState.recurringTransactions.count { it.isActive },
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth,
                        onManageBudgetsClick = { showBudgetSheet = true },
                        onManageRecurringClick = { showRecurringSheet = true },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                // 3. Banner Amber Peringatan Anggaran >= 80% (Figma 3:35651)
                if (highlightedBudgetAlert != null) {
                    item {
                        val isExceeded = highlightedBudgetAlert.alertLevel == BudgetAlertLevel.EXCEEDED_100
                        val msg = "${highlightedBudgetAlert.budget.category.labelId} sudah ${highlightedBudgetAlert.usagePercentage}% dari anggaran ${CurrencyFormatter.format(highlightedBudgetAlert.budget.limitAmount)}."
                        CatatRapiAlertBanner(
                            message = msg,
                            tone = if (isExceeded) AlertBannerTone.HIGH_PRIORITY else AlertBannerTone.WARNING,
                            onClick = { showBudgetSheet = true },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                // 4. Section Heading Riwayat & Toggle Filter
                item {
                    CatatRapiSectionHeading(
                        title = "Riwayat transaksi",
                        actionLabel = if (showFilters || hasActiveFilter) "Tutup filter" else "Filter",
                        onActionClick = {
                            if (showFilters && hasActiveFilter) {
                                onClearFilters()
                                showFilters = false
                            } else {
                                showFilters = !showFilters
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                if (showFilters || hasActiveFilter) {
                    item {
                        TransactionSearchAndFilterSection(
                            filter = uiState.filter,
                            onSearchQueryChange = onSearchQueryChange,
                            onSelectTypeFilter = onSelectTypeFilter,
                            onSelectCategoryFilter = onSelectCategoryFilter,
                            onClearFilters = onClearFilters,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                // 5. Daftar Transaksi Paging 3
                if (pagedItems.itemCount == 0) {
                    item {
                        EmptyTransactionPlaceholder(
                            hasActiveFilter = hasActiveFilter,
                            onClearFilters = onClearFilters,
                        )
                    }
                } else {
                    items(
                        count = pagedItems.itemCount,
                        key = { index ->
                            when (val item = pagedItems.peek(index)) {
                                is CashflowListItem.DateHeader -> "header_${item.epochDay}"
                                is CashflowListItem.TransactionRow -> "tx_${item.transaction.id}"
                                null -> "placeholder_$index"
                            }
                        },
                    ) { index ->
                        when (val item = pagedItems[index]) {
                            is CashflowListItem.DateHeader -> {
                                DateGroupHeader(
                                    dateText = item.formattedDate,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                                )
                            }
                            is CashflowListItem.TransactionRow -> {
                                SwipeableTransactionItem(
                                    transaction = item.transaction,
                                    walletName = walletMap[item.transaction.walletId]?.name
                                        ?: "Dompet #${item.transaction.walletId}",
                                    toWalletName = item.transaction.toWalletId?.let { id ->
                                        walletMap[id]?.name ?: "Dompet #$id"
                                    },
                                    onEdit = { onEditTransactionRequest(item.transaction) },
                                    onDelete = {
                                        if (item.transaction.isInvestmentTransaction) {
                                            onDeleteTransaction(item.transaction)
                                        } else {
                                            deletingTransaction = item.transaction
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            null -> Unit
                        }
                    }
                }
            }
        }
    }

    if (showWalletDialog) {
        WalletFormDialog(
            editingWallet = editingWallet,
            onDismiss = { showWalletDialog = false },
            onConfirmCreate = { name, type, balance ->
                showWalletDialog = false
                onCreateWallet(name, type, balance)
            },
            onConfirmUpdate = { id, name, type ->
                showWalletDialog = false
                onUpdateWallet(id, name, type)
            },
        )
    }

    archivingWallet?.let { wallet ->
        AlertDialog(
            onDismissRequest = { archivingWallet = null },
            containerColor = colors.card,
            title = { Text("Arsipkan Dompet \"${wallet.name}\"?") },
            text = {
                Text(
                    "Dompet yang diarsipkan tidak akan dihitung ke dalam Total Saldo (W) dan jadwal transaksi berulang terkait akan dijeda, namun seluruh riwayat transaksinya tetap tersimpan.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetId = wallet.id
                        archivingWallet = null
                        onArchiveWallet(targetId)
                    },
                ) {
                    Text("Arsipkan", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { archivingWallet = null }) {
                    Text("Batal", color = colors.muted)
                }
            },
        )
    }

    deletingTransaction?.let { tx ->
        AlertDialog(
            onDismissRequest = { deletingTransaction = null },
            containerColor = colors.card,
            title = { Text("Hapus Transaksi?") },
            text = {
                Text(
                    "Transaksi sebesar ${CurrencyFormatter.format(tx.amount)} akan dihapus dan saldo dompet terkait akan dihitung ulang secara atomik.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = tx
                        deletingTransaction = null
                        onDeleteTransaction(target)
                    },
                ) {
                    Text("Hapus", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTransaction = null }) {
                    Text("Batal", color = colors.muted)
                }
            },
        )
    }

    if (showBudgetSheet) {
        CategoryBudgetSheet(
            selectedMonth = uiState.selectedMonth,
            existingEvaluations = uiState.categoryBudgets,
            onDismiss = { showBudgetSheet = false },
            onSaveBudget = { category, limit ->
                onUpsertCategoryBudget(category, limit)
            },
            onDeleteBudget = { budgetId ->
                onDeleteCategoryBudget(budgetId)
            },
        )
    }

    if (showRecurringSheet) {
        RecurringTransactionSheet(
            wallets = uiState.wallets,
            schedules = uiState.recurringTransactions,
            onDismiss = { showRecurringSheet = false },
            onCreateSchedule = onCreateRecurringTransaction,
            onToggleScheduleActive = onToggleRecurringTransaction,
            onDeleteSchedule = onDeleteRecurringTransaction,
            onRunDueNow = onRunDueRecurringNow,
        )
    }
}

@Composable
private fun WalletCarouselSection(
    wallets: List<Wallet>,
    spendableBalance: SpendableBalance,
    selectedWalletId: Long?,
    onSelectWallet: (Long?) -> Unit,
    onAddWalletClick: () -> Unit,
    onEditWalletClick: (Wallet) -> Unit,
    onArchiveWalletClick: (Wallet) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Total Saldo · ${wallets.size} dompet aktif",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Text(
                text = CurrencyFormatter.format(spendableBalance.totalWalletBalance),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (spendableBalance.isOverAllocated) {
            CatatRapiAlertBanner(
                message = "Alokasi target melebihi saldo dompet aktif.",
                tone = AlertBannerTone.HIGH_PRIORITY,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(wallets, key = { _, w -> w.id }) { index, wallet ->
                val isSelected = selectedWalletId == wallet.id
                var menuExpanded by remember { mutableStateOf(false) }

                val (bgColor, fgColor, mutedColor) = when (index % 3) {
                    0 -> Triple(colors.lime, colors.onAccent, colors.onAccent.copy(alpha = 0.78f))
                    1 -> Triple(colors.lavender, colors.onAccent, colors.onAccent.copy(alpha = 0.78f))
                    else -> Triple(colors.card, colors.text, colors.muted)
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = bgColor,
                    border = if (isSelected) BorderStroke(2.dp, colors.text) else null,
                    modifier = Modifier
                        .width(164.dp)
                        .heightIn(min = 106.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            onSelectWallet(if (isSelected) null else wallet.id)
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${wallet.name} · ${wallet.type.toReadableLabel()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = fgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_ellipsis_vertical),
                                    contentDescription = "Opsi dompet",
                                    tint = fgColor,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { menuExpanded = true },
                                )
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Edit dompet") },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onEditWalletClick(wallet)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Arsipkan dompet") },
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_lucide_archive),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onArchiveWalletClick(wallet)
                                        },
                                    )
                                }
                            }
                        }

                        Text(
                            text = CurrencyFormatter.format(wallet.balance),
                            style = MaterialTheme.typography.titleLarge,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text = if (isSelected) "Filter aktif" else "Saldo aktif",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = mutedColor,
                        )
                    }
                }
            }

            item(key = "add_wallet_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier
                        .width(124.dp)
                        .height(106.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onAddWalletClick),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_plus),
                            contentDescription = "Tambah dompet",
                            tint = colors.lime,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Tambah dompet",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.lime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val hintText = when {
                selectedWalletId != null -> "Menampilkan transaksi dompet terpilih"
                wallets.size > 2 -> {
                    val third = wallets[2]
                    "${third.name} ${CurrencyFormatter.format(third.balance)} · geser untuk dompet lain"
                }
                else -> "Ketuk dompet untuk filter · geser untuk tambah dompet"
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selectedWalletId != null) {
                Text(
                    text = "Semua",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.lime,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clickable { onSelectWallet(null) },
                )
            }
        }
    }
}

@Composable
private fun MonthlyCashflowCard(
    selectedMonth: YearMonth,
    summary: MonthlyCashflowSummary,
    categoryBudgetCount: Int,
    activeRecurringCount: Int,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onManageBudgetsClick: () -> Unit,
    onManageRecurringClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    val monthEpochMillis = remember(selectedMonth) {
        selectedMonth.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val savingsRateText = remember(summary) {
        if (summary.totalIncome.signum() > 0) {
            val pct = summary.netCashflow
                .multiply(BigDecimal(100))
                .divide(summary.totalIncome, 0, RoundingMode.HALF_UP)
                .toInt()
            " · tabungan $pct%"
        } else {
            ""
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CatatRapiMonthSelector(
                monthLabel = DateFormatterId.month(monthEpochMillis),
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Pemasukan",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    Text(
                        text = CurrencyFormatter.format(summary.totalIncome),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.success,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Pengeluaran",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    Text(
                        text = CurrencyFormatter.format(summary.totalExpense),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = "Selisih ${CurrencyFormatter.format(summary.netCashflow)}$savingsRateText",
                style = MaterialTheme.typography.bodySmall,
                color = if (summary.netCashflow >= BigDecimal.ZERO) colors.lime else colors.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            HorizontalDivider(color = colors.outline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.elevated,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onManageBudgetsClick),
                ) {
                    Text(
                        text = "Anggaran ($categoryBudgetCount)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.elevated,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onManageRecurringClick),
                ) {
                    Text(
                        text = "Berulang ($activeRecurringCount)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionSearchAndFilterSection(
    filter: TransactionFilter,
    onSearchQueryChange: (String) -> Unit,
    onSelectTypeFilter: (TransactionType?) -> Unit,
    onSelectCategoryFilter: (TransactionCategory?) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = filter.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Cari catatan atau kategori...") },
            leadingIcon = {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_search),
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                if (filter.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Bersihkan pencarian")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val filterableTypes = listOf(
                TransactionType.EXPENSE to "Pengeluaran",
                TransactionType.INCOME to "Pemasukan",
                TransactionType.TRANSFER to "Transfer",
                TransactionType.INVESTMENT_BUY to "Beli Aset",
                TransactionType.INVESTMENT_SELL to "Jual Aset",
            )
            items(filterableTypes) { (type, label) ->
                FilterChip(
                    selected = filter.type == type,
                    onClick = { onSelectTypeFilter(type) },
                    label = { Text(label) },
                )
            }

            val categories = if (filter.type == TransactionType.INCOME || filter.type == TransactionType.EXPENSE) {
                TransactionCategory.forType(filter.type)
            } else {
                TransactionCategory.entries
            }

            items(categories) { category ->
                FilterChip(
                    selected = filter.category == category,
                    onClick = { onSelectCategoryFilter(category) },
                    label = { Text(category.labelId) },
                )
            }
        }

        if (filter != TransactionFilter()) {
            TextButton(onClick = onClearFilters) {
                Text("Reset filter", color = colors.lime)
            }
        }
    }
}

@Composable
private fun DateGroupHeader(
    dateText: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = dateText,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.catatColors.text,
        modifier = modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTransactionItem(
    transaction: Transaction,
    walletName: String,
    toWalletName: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                onEdit()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.EndToStart -> {
                onDelete()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val alignment = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            val bgColor = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> colors.elevated
                SwipeToDismissBoxValue.EndToStart -> colors.errorBg
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment,
            ) {
                if (dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Transaksi",
                        tint = colors.lime,
                    )
                } else if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Hapus Transaksi",
                        tint = colors.error,
                    )
                }
            }
        },
    ) {
        TransactionInformationRow(
            transaction = transaction,
            walletName = walletName,
            toWalletName = toWalletName,
            onClick = onEdit,
        )
    }
}

@Composable
private fun TransactionInformationRow(
    transaction: Transaction,
    walletName: String,
    toWalletName: String?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val (amountPrefix, amountColor, iconRes) = when (transaction.type) {
        TransactionType.INCOME -> Triple("+", colors.success, R.drawable.ic_lucide_arrow_up_down)
        TransactionType.INVESTMENT_SELL -> Triple("+", colors.success, R.drawable.ic_lucide_chart_column_increasing)
        TransactionType.EXPENSE -> Triple("−", colors.text, R.drawable.ic_lucide_utensils)
        TransactionType.INVESTMENT_BUY -> Triple("−", colors.text, R.drawable.ic_lucide_chart_column_increasing)
        TransactionType.TRANSFER -> Triple("", colors.lavender, R.drawable.ic_lucide_arrow_left_right)
    }

    val title = when (transaction.type) {
        TransactionType.TRANSFER -> "Transfer antar dompet"
        TransactionType.INVESTMENT_BUY -> "Beli aset investasi"
        TransactionType.INVESTMENT_SELL -> "Jual aset investasi"
        else -> transaction.note?.takeIf { it.isNotBlank() } ?: transaction.category?.labelId ?: "Transaksi"
    }

    val walletDescription = if (transaction.type == TransactionType.TRANSFER && toWalletName != null) {
        "$walletName → $toWalletName"
    } else {
        walletName
    }

    val subtitle = buildString {
        transaction.category?.labelId?.let {
            append(it)
            append(" · ")
        }
        append(walletDescription)
        if (transaction.isInvestmentTransaction) {
            append(" · Konversi aset")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = if (transaction.type == TransactionType.INCOME) colors.success else colors.muted,
            modifier = Modifier.size(22.dp),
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

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "$amountPrefix${CurrencyFormatter.format(transaction.amount)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = amountColor,
                maxLines = 1,
            )
            if (transaction.type == TransactionType.TRANSFER && transaction.fee > BigDecimal.ZERO) {
                Text(
                    text = "+ Admin ${CurrencyFormatter.format(transaction.fee)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = colors.error,
                )
            }
        }
    }
}

@Composable
private fun EmptyTransactionPlaceholder(
    hasActiveFilter: Boolean,
    onClearFilters: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (hasActiveFilter) {
                    "Tidak ada transaksi yang cocok dengan filter."
                } else {
                    "Belum ada transaksi pada bulan ini."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            if (hasActiveFilter) {
                TextButton(onClick = onClearFilters) {
                    Text("Reset Filter", color = colors.lime)
                }
            }
        }
    }
}
