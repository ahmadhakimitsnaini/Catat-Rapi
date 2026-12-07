package com.example.catatrapi.ui.cashflow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.MonthlyCashflowSummary
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionFilter
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.AlertNotificationSink
import com.example.catatrapi.domain.repository.CategoryBudgetRepository
import com.example.catatrapi.domain.repository.TransactionRepository
import com.example.catatrapi.domain.usecase.ArchiveWalletUseCase
import com.example.catatrapi.domain.usecase.CalculateMonthlyCashflowSummaryUseCase
import com.example.catatrapi.domain.usecase.CalculateSpendableBalanceUseCase
import com.example.catatrapi.domain.usecase.CreateWalletUseCase
import com.example.catatrapi.domain.usecase.DeleteTransactionUseCase
import com.example.catatrapi.domain.usecase.EditTransactionUseCase
import com.example.catatrapi.domain.usecase.EvaluateCategoryBudgetUseCase
import com.example.catatrapi.domain.usecase.EvaluatePostTransactionAlertsUseCase
import com.example.catatrapi.domain.usecase.ExecuteDueRecurringTransactionsUseCase
import com.example.catatrapi.domain.usecase.GetActiveWalletsUseCase
import com.example.catatrapi.domain.usecase.ManageRecurringTransactionUseCase
import com.example.catatrapi.domain.usecase.PostTransactionAlertSummary
import com.example.catatrapi.domain.usecase.RecordTransactionUseCase
import com.example.catatrapi.domain.usecase.TransferBetweenWalletsUseCase
import com.example.catatrapi.domain.usecase.UpdateWalletUseCase
import com.example.catatrapi.ui.components.DateFormatterId
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CashflowListItem {
    data class DateHeader(
        val epochDay: Long,
        val formattedDate: String,
    ) : CashflowListItem

    data class TransactionRow(
        val transaction: Transaction,
    ) : CashflowListItem
}

data class CashflowUiState(
    val wallets: List<Wallet> = emptyList(),
    val spendableBalance: SpendableBalance = SpendableBalance(BigDecimal.ZERO),
    val selectedMonth: YearMonth = YearMonth.now(),
    val monthlySummary: MonthlyCashflowSummary = MonthlyCashflowSummary(),
    val categoryBudgets: List<CategoryBudgetEvaluation> = emptyList(),
    val recurringTransactions: List<RecurringTransaction> = emptyList(),
    val filter: TransactionFilter = TransactionFilter(),
    val userMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CashflowViewModel @Inject constructor(
    getActiveWalletsUseCase: GetActiveWalletsUseCase,
    calculateSpendableBalanceUseCase: CalculateSpendableBalanceUseCase,
    private val calculateMonthlyCashflowSummaryUseCase: CalculateMonthlyCashflowSummaryUseCase,
    private val evaluateCategoryBudgetUseCase: EvaluateCategoryBudgetUseCase,
    private val evaluatePostTransactionAlertsUseCase: EvaluatePostTransactionAlertsUseCase,
    private val alertNotificationSink: AlertNotificationSink,
    private val categoryBudgetRepository: CategoryBudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val createWalletUseCase: CreateWalletUseCase,
    private val updateWalletUseCase: UpdateWalletUseCase,
    private val archiveWalletUseCase: ArchiveWalletUseCase,
    private val recordTransactionUseCase: RecordTransactionUseCase,
    private val transferBetweenWalletsUseCase: TransferBetweenWalletsUseCase,
    private val editTransactionUseCase: EditTransactionUseCase,
    private val deleteTransactionUseCase: DeleteTransactionUseCase,
    private val manageRecurringTransactionUseCase: ManageRecurringTransactionUseCase,
    private val executeDueRecurringTransactionsUseCase: ExecuteDueRecurringTransactionsUseCase,
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())
    private val filterFlow = MutableStateFlow(TransactionFilter())
    private val userMessageFlow = MutableStateFlow<String?>(null)

    private val monthlySummaryFlow: Flow<MonthlyCashflowSummary> =
        selectedMonthFlow.flatMapLatest { ym ->
            val zone = ZoneId.systemDefault()
            val startMillis = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val endMillis = ym.atEndOfMonth().atTime(23, 59, 59, 999_000_000)
                .atZone(zone).toInstant().toEpochMilli()
            calculateMonthlyCashflowSummaryUseCase(startMillis, endMillis)
        }

    private val categoryBudgetsFlow: Flow<List<CategoryBudgetEvaluation>> =
        selectedMonthFlow.flatMapLatest { ym ->
            evaluateCategoryBudgetUseCase.observeForMonth(ym)
        }

    private data class CashflowAuxState(
        val filter: TransactionFilter,
        val message: String?,
        val budgets: List<CategoryBudgetEvaluation>,
        val recurring: List<RecurringTransaction>,
    )

    private val auxStateFlow = combine(
        filterFlow,
        userMessageFlow,
        categoryBudgetsFlow,
        manageRecurringTransactionUseCase.observeAll(),
    ) { filter, msg, budgets, recurring ->
        CashflowAuxState(filter, msg, budgets, recurring)
    }

    val uiState: StateFlow<CashflowUiState> = combine(
        getActiveWalletsUseCase(),
        calculateSpendableBalanceUseCase(),
        selectedMonthFlow,
        monthlySummaryFlow,
        auxStateFlow,
    ) { wallets, spendable, month, summary, aux ->
        CashflowUiState(
            wallets = wallets,
            spendableBalance = spendable,
            selectedMonth = month,
            monthlySummary = summary,
            categoryBudgets = aux.budgets,
            recurringTransactions = aux.recurring,
            filter = aux.filter,
            userMessage = aux.message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CashflowUiState(),
    )

    val pagedTransactions: Flow<PagingData<CashflowListItem>> = combine(
        filterFlow,
        selectedMonthFlow,
    ) { filter, ym ->
        val zone = ZoneId.systemDefault()
        val startMillis = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = ym.atEndOfMonth().atTime(23, 59, 59, 999_000_000)
            .atZone(zone).toInstant().toEpochMilli()
        filter.copy(
            startDateMillis = startMillis,
            endDateMillis = endMillis,
        )
    }.flatMapLatest { activeFilter ->
        transactionRepository.observePagedTransactions(activeFilter).map { pagingData ->
            pagingData
                .map { tx -> CashflowListItem.TransactionRow(tx) }
                .insertSeparators { before: CashflowListItem.TransactionRow?, after: CashflowListItem.TransactionRow? ->
                    if (after == null) return@insertSeparators null
                    val afterDay = after.transaction.occurredAt.toLocalEpochDay()
                    val beforeDay = before?.transaction?.occurredAt?.toLocalEpochDay()
                    if (beforeDay == null || beforeDay != afterDay) {
                        CashflowListItem.DateHeader(
                            epochDay = afterDay,
                            formattedDate = DateFormatterId.full(after.transaction.occurredAt),
                        )
                    } else {
                        null
                    }
                }
        }
    }.cachedIn(viewModelScope)

    fun onPreviousMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.minusMonths(1)
    }

    fun onNextMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.plusMonths(1)
    }

    fun onSearchQueryChange(query: String) {
        filterFlow.value = filterFlow.value.copy(searchQuery = query)
    }

    fun onSelectWalletFilter(walletId: Long?) {
        val current = filterFlow.value.walletId
        filterFlow.value = filterFlow.value.copy(
            walletId = if (current == walletId) null else walletId
        )
    }

    fun onSelectTypeFilter(type: TransactionType?) {
        val current = filterFlow.value.type
        val nextType = if (current == type) null else type
        filterFlow.value = filterFlow.value.copy(
            type = nextType,
            category = null,
        )
    }

    fun onSelectCategoryFilter(category: TransactionCategory?) {
        val current = filterFlow.value.category
        filterFlow.value = filterFlow.value.copy(
            category = if (current == category) null else category
        )
    }

    fun clearFilters() {
        filterFlow.value = TransactionFilter()
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }

    fun upsertCategoryBudget(category: TransactionCategory, limitAmount: BigDecimal) {
        val targetMonth = selectedMonthFlow.value
        viewModelScope.launch {
            runCatching {
                categoryBudgetRepository.upsertBudget(
                    category = category,
                    yearMonth = targetMonth.toString(),
                    limitAmount = limitAmount,
                )
                val evaluations = evaluateCategoryBudgetUseCase.evaluateAndPersistFlagsForMonth(targetMonth)
                val matched = evaluations.firstOrNull { it.budget.category == category }
                if (matched != null && (matched.shouldTrigger80Alert || matched.shouldTrigger100Alert)) {
                    alertNotificationSink.notifyBudgetThreshold(matched)
                }
                matched
            }.onSuccess { matched ->
                val alertSuffix = if (matched != null && (matched.shouldTrigger80Alert || matched.shouldTrigger100Alert)) {
                    " Peringatan: Anggaran ${category.labelId} telah mencapai ${matched.usagePercentage}%!"
                } else {
                    ""
                }
                userMessageFlow.value = "Anggaran ${category.labelId} berhasil disimpan.$alertSuffix"
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menyimpan anggaran kategori."
            }
        }
    }

    fun deleteCategoryBudget(budgetId: Long) {
        viewModelScope.launch {
            runCatching {
                categoryBudgetRepository.deleteBudget(budgetId)
            }.onSuccess {
                userMessageFlow.value = "Batas anggaran kategori dihapus."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menghapus anggaran kategori."
            }
        }
    }

    fun createWallet(name: String, type: WalletType, initialBalance: BigDecimal) {
        viewModelScope.launch {
            runCatching {
                createWalletUseCase(name = name, type = type, initialBalance = initialBalance)
            }.onSuccess {
                userMessageFlow.value = "Dompet \"$name\" berhasil ditambahkan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menambahkan dompet."
            }
        }
    }

    fun updateWallet(walletId: Long, name: String, type: WalletType) {
        viewModelScope.launch {
            runCatching {
                updateWalletUseCase(walletId = walletId, name = name, type = type)
            }.onSuccess {
                userMessageFlow.value = "Dompet berhasil diperbarui."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal memperbarui dompet."
            }
        }
    }

    fun archiveWallet(walletId: Long) {
        viewModelScope.launch {
            runCatching {
                archiveWalletUseCase(walletId)
            }.onSuccess {
                if (filterFlow.value.walletId == walletId) {
                    filterFlow.value = filterFlow.value.copy(walletId = null)
                }
                userMessageFlow.value = "Dompet berhasil diarsipkan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengarsipkan dompet."
            }
        }
    }

    fun recordIncomeOrExpense(
        walletId: Long,
        type: TransactionType,
        amount: BigDecimal,
        category: TransactionCategory,
        note: String?,
    ) {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            runCatching {
                recordTransactionUseCase(
                    walletId = walletId,
                    type = type,
                    amount = amount,
                    category = category,
                    note = note,
                    occurredAt = now,
                    createdAt = now,
                )
            }.onSuccess {
                val alertSummary = if (type == TransactionType.EXPENSE) {
                    runCatching { evaluatePostTransactionAlertsUseCase(occurredAtMillis = now, nowMillis = now) }
                        .getOrNull()
                } else {
                    null
                }
                userMessageFlow.value = buildTransactionSavedMessage(
                    baseMessage = "Transaksi berhasil disimpan.",
                    alertSummary = alertSummary,
                )
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menyimpan transaksi."
            }
        }
    }

    fun transferBetweenWallets(
        fromWalletId: Long,
        toWalletId: Long,
        amount: BigDecimal,
        fee: BigDecimal,
        note: String?,
    ) {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            runCatching {
                transferBetweenWalletsUseCase(
                    fromWalletId = fromWalletId,
                    toWalletId = toWalletId,
                    amount = amount,
                    fee = fee,
                    note = note,
                    occurredAt = now,
                    createdAt = now,
                )
            }.onSuccess {
                val alertSummary = if (fee.signum() > 0) {
                    runCatching { evaluatePostTransactionAlertsUseCase(occurredAtMillis = now, nowMillis = now) }
                        .getOrNull()
                } else {
                    null
                }
                userMessageFlow.value = buildTransactionSavedMessage(
                    baseMessage = "Transfer antar dompet berhasil.",
                    alertSummary = alertSummary,
                )
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal melakukan transfer."
            }
        }
    }

    fun editTransaction(updated: Transaction) {
        viewModelScope.launch {
            runCatching {
                editTransactionUseCase(updated)
            }.onSuccess {
                val alertSummary = if (updated.type == TransactionType.EXPENSE ||
                    (updated.type == TransactionType.TRANSFER && updated.fee.signum() > 0)
                ) {
                    runCatching { evaluatePostTransactionAlertsUseCase(occurredAtMillis = updated.occurredAt) }
                        .getOrNull()
                } else {
                    null
                }
                userMessageFlow.value = buildTransactionSavedMessage(
                    baseMessage = "Transaksi berhasil diperbarui.",
                    alertSummary = alertSummary,
                )
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal memperbarui transaksi."
            }
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            runCatching {
                deleteTransactionUseCase(transaction.id)
            }.onSuccess {
                userMessageFlow.value = "Transaksi berhasil dihapus dan saldo dompet telah disesuaikan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Transaksi tidak dapat dihapus."
            }
        }
    }

    fun createRecurringTransaction(
        walletId: Long,
        type: TransactionType,
        amount: BigDecimal,
        category: TransactionCategory,
        note: String?,
        frequency: RecurringFrequency,
        nextRunAt: Long,
    ) {
        viewModelScope.launch {
            runCatching {
                manageRecurringTransactionUseCase.create(
                    walletId = walletId,
                    type = type,
                    amount = amount,
                    category = category,
                    note = note,
                    frequency = frequency,
                    nextRunAt = nextRunAt,
                )
            }.onSuccess {
                userMessageFlow.value = "Jadwal transaksi berulang (${frequency.labelId}) berhasil ditambahkan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menambahkan jadwal transaksi berulang."
            }
        }
    }

    fun toggleRecurringTransaction(id: Long, active: Boolean) {
        viewModelScope.launch {
            runCatching {
                manageRecurringTransactionUseCase.setActive(id, active)
            }.onSuccess {
                userMessageFlow.value = if (active) {
                    "Jadwal transaksi berulang diaktifkan kembali."
                } else {
                    "Jadwal transaksi berulang dijeda."
                }
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengubah status jadwal transaksi berulang."
            }
        }
    }

    fun deleteRecurringTransaction(id: Long) {
        viewModelScope.launch {
            runCatching {
                manageRecurringTransactionUseCase.delete(id)
            }.onSuccess {
                userMessageFlow.value = "Jadwal transaksi berulang dihapus."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menghapus jadwal transaksi berulang."
            }
        }
    }

    fun runDueRecurringTransactionsNow() {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            runCatching {
                executeDueRecurringTransactionsUseCase(now = now)
            }.onSuccess { summary ->
                if (summary.hasExecutedExpense) {
                    runCatching { evaluatePostTransactionAlertsUseCase(occurredAtMillis = now, nowMillis = now) }
                }
                userMessageFlow.value = when {
                    summary.totalProcessed == 0 ->
                        "Tidak ada jadwal transaksi berulang yang jatuh tempo saat ini."
                    summary.skippedItems.isEmpty() ->
                        "${summary.executedItems.size} transaksi berulang berhasil dicatat otomatis."
                    else ->
                        "${summary.executedItems.size} tercatat, ${summary.skippedItems.size} dilewati (periksa saldo/status dompet)."
                }
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menjalankan transaksi berulang."
            }
        }
    }

    private fun buildTransactionSavedMessage(
        baseMessage: String,
        alertSummary: PostTransactionAlertSummary?,
    ): String {
        if (alertSummary == null) return baseMessage
        val budgetAlert = alertSummary.triggeredBudgets.firstOrNull()
        val impactAlert = alertSummary.highPriorityImpactWarnings.firstOrNull()
        return buildString {
            append(baseMessage)
            if (budgetAlert != null) {
                append(" Peringatan: Anggaran ${budgetAlert.budget.category.labelId} mencapai ${budgetAlert.usagePercentage}%!")
            }
            if (impactAlert != null) {
                append(" Target \"${impactAlert.goalName}\" mundur ${impactAlert.delayDays} hari (Tertunda)!")
            }
        }
    }

    private fun Long.toLocalEpochDay(): Long =
        Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
}
