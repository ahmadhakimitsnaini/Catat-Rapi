package com.example.catatrapi.domain.usecase

import androidx.paging.PagingData
import com.example.catatrapi.domain.model.AssetPriceSyncOutcome
import com.example.catatrapi.domain.model.AssetSyncStatus
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.AutoSweepExecutionResult
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.CategoryBudget
import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.ExecutedRecurringTransaction
import com.example.catatrapi.domain.model.GoalContribution
import com.example.catatrapi.domain.model.GoalImpactWarning
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.MarketPriceSyncSummary
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.RecurringExecutionSummary
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.SavingGoal
import com.example.catatrapi.domain.model.SavingGoalProgress
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
import com.example.catatrapi.domain.model.SkippedRecurringTransaction
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionFilter
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.AlertNotificationSink
import com.example.catatrapi.domain.repository.CategoryBudgetRepository
import com.example.catatrapi.domain.repository.FinancialAllocationProvider
import com.example.catatrapi.domain.repository.NetWorthSnapshotRepository
import com.example.catatrapi.domain.repository.PortfolioRepository
import com.example.catatrapi.domain.repository.RecurringTransactionRepository
import com.example.catatrapi.domain.repository.SavingGoalRepository
import com.example.catatrapi.domain.repository.TransactionRepository
import com.example.catatrapi.domain.repository.WalletRepository
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RunDailyFinancialEvaluationUseCaseTest {

    @Test
    fun `runs all 4 daily financial tasks cleanly and sends budget & recurring notifications`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val zone = ZoneOffset.UTC
        val now = LocalDate.of(2026, 12, 7).atTime(7, 0).atZone(zone).toInstant().toEpochMilli()

        val budgetNotifications = mutableListOf<CategoryBudgetEvaluation>()
        val recurringNotifications = mutableListOf<ExecutedRecurringTransaction>()
        val sink = object : AlertNotificationSink {
            override fun notifyBudgetThreshold(evaluation: CategoryBudgetEvaluation) {
                budgetNotifications.add(evaluation)
            }
            override fun notifyHighPriorityImpactWarning(warning: GoalImpactWarning) = Unit
            override fun notifyRecurringTransactionExecuted(item: ExecutedRecurringTransaction) {
                recurringNotifications.add(item)
            }
            override fun notifyRecurringTransactionSkipped(item: SkippedRecurringTransaction) = Unit
        }

        val dueSchedule = RecurringTransaction(
            id = 1L,
            walletId = 1L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("200000"),
            category = TransactionCategory.FOOD_BEVERAGE,
            note = "Katering Harian",
            frequency = RecurringFrequency.DAILY,
            nextRunAt = now - 60_000L,
        )
        val recurringRepo = FakeRecurringRepo(
            summary = RecurringExecutionSummary(
                executedItems = listOf(
                    ExecutedRecurringTransaction(
                        schedule = dueSchedule,
                        createdTransactionId = 55L,
                        walletName = "BCA",
                        executedAt = now,
                        nextRunAt = now + 86_400_000L,
                    ),
                ),
            ),
        )

        val budgetRepo = FakeBudgetRepo(
            listOf(
                CategoryBudget(
                    id = 1L,
                    category = TransactionCategory.FOOD_BEVERAGE,
                    yearMonth = "2026-12",
                    limitAmount = BigDecimal("1000000"),
                ),
            ),
        )
        val txRepo = FakeTxRepo(
            listOf(
                Transaction(
                    id = 55L,
                    walletId = 1L,
                    type = TransactionType.EXPENSE,
                    amount = BigDecimal("850000"), // 85% -> triggers 80% alert
                    category = TransactionCategory.FOOD_BEVERAGE,
                    occurredAt = now,
                    createdAt = now,
                ),
            ),
        )

        val walletRepo = FakeWalletRepo(
            listOf(Wallet(id = 1L, name = "BCA", type = WalletType.BANK, balance = BigDecimal("10000000"))),
        )
        val allocationProvider = FakeAllocationProvider(
            goals = BigDecimal("2000000"),
            minBuffer = BigDecimal("500000"),
        )
        val portfolioRepo = FakePortfolioRepo(
            listOf(
                Portfolio(
                    id = 1L,
                    assetType = AssetType.GOLD,
                    symbol = "ANTM",
                    name = "Antam",
                    unit = "gram",
                    quantity = BigDecimal("2"),
                    avgBuyPrice = BigDecimal("1200000"),
                    lastPrice = BigDecimal("1500000"),
                    lastPriceAt = now,
                    priceSource = PriceSource.API,
                ),
            ),
        )
        val snapshotRepo = FakeSnapshotRepo()
        val goalRepo = FakeGoalRepo(activeGoalsCount = 3)

        val useCase = RunDailyFinancialEvaluationUseCase(
            executeDueRecurringTransactionsUseCase = ExecuteDueRecurringTransactionsUseCase(recurringRepo, sink),
            evaluateCategoryBudgetUseCase = EvaluateCategoryBudgetUseCase(budgetRepo, txRepo),
            calculateNetWorthUseCase = CalculateNetWorthUseCase(
                calculateSpendableBalanceUseCase = CalculateSpendableBalanceUseCase(
                    getTotalWalletBalanceUseCase = GetTotalWalletBalanceUseCase(walletRepo),
                    allocationProvider = allocationProvider,
                ),
                calculatePortfolioValuationUseCase = CalculatePortfolioValuationUseCase(portfolioRepo),
                netWorthSnapshotRepository = snapshotRepo,
                defaultDispatcher = dispatcher,
            ),
            savingGoalRepository = goalRepo,
            alertNotificationSink = sink,
            ioDispatcher = dispatcher,
        )

        val report = useCase(now = now, zoneId = zone)

        assertFalse(report.hasErrors)
        assertEquals(1, report.recurringSummary.executedItems.size)
        assertEquals(1, recurringNotifications.size)
        assertEquals(1, report.triggeredBudgetAlerts.size)
        assertEquals(1, budgetNotifications.size)
        assertTrue(report.netWorthSnapshotRecorded)
        assertEquals(1, snapshotRepo.savedSnapshots.size)
        assertEquals(0, BigDecimal("13000000").compareTo(snapshotRepo.savedSnapshots.first().netWorth))
        assertEquals(3, report.goalsReevaluatedCount)
        assertEquals(now, goalRepo.lastRecalculatedAt)
    }

    @Test
    fun `isolates error in recurring step so budget, snapshot, and goal re-evaluation still succeed`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val zone = ZoneOffset.UTC
        val now = LocalDate.of(2026, 12, 7).atTime(7, 0).atZone(zone).toInstant().toEpochMilli()

        val sink = object : AlertNotificationSink {
            override fun notifyBudgetThreshold(evaluation: CategoryBudgetEvaluation) = Unit
            override fun notifyHighPriorityImpactWarning(warning: GoalImpactWarning) = Unit
        }
        val failingRecurringRepo = FakeRecurringRepo(throwOnExecute = true)
        val snapshotRepo = FakeSnapshotRepo()
        val goalRepo = FakeGoalRepo(activeGoalsCount = 2)

        val useCase = RunDailyFinancialEvaluationUseCase(
            executeDueRecurringTransactionsUseCase = ExecuteDueRecurringTransactionsUseCase(failingRecurringRepo, sink),
            evaluateCategoryBudgetUseCase = EvaluateCategoryBudgetUseCase(FakeBudgetRepo(emptyList()), FakeTxRepo(emptyList())),
            calculateNetWorthUseCase = CalculateNetWorthUseCase(
                calculateSpendableBalanceUseCase = CalculateSpendableBalanceUseCase(
                    getTotalWalletBalanceUseCase = GetTotalWalletBalanceUseCase(
                        FakeWalletRepo(listOf(Wallet(id = 1L, name = "Kas", type = WalletType.CASH, balance = BigDecimal("1000000")))),
                    ),
                    allocationProvider = FakeAllocationProvider(BigDecimal.ZERO, BigDecimal.ZERO),
                ),
                calculatePortfolioValuationUseCase = CalculatePortfolioValuationUseCase(FakePortfolioRepo(emptyList())),
                netWorthSnapshotRepository = snapshotRepo,
                defaultDispatcher = dispatcher,
            ),
            savingGoalRepository = goalRepo,
            alertNotificationSink = sink,
            ioDispatcher = dispatcher,
        )

        val report = useCase(now = now, zoneId = zone)

        assertTrue(report.hasErrors)
        assertEquals(1, report.stepErrors.size)
        assertTrue(report.netWorthSnapshotRecorded)
        assertEquals(2, report.goalsReevaluatedCount)
    }

    private class FakeRecurringRepo(
        private val summary: RecurringExecutionSummary = RecurringExecutionSummary(),
        private val throwOnExecute: Boolean = false,
    ) : RecurringTransactionRepository {
        override fun observeAll(): Flow<List<RecurringTransaction>> = flowOf(emptyList())
        override fun observeActive(): Flow<List<RecurringTransaction>> = flowOf(emptyList())
        override suspend fun getById(id: Long): RecurringTransaction? = null
        override suspend fun createAtomically(schedule: RecurringTransaction): Long = 1L
        override suspend fun setActiveAtomically(id: Long, active: Boolean) = Unit
        override suspend fun deleteById(id: Long) = Unit
        override suspend fun executeDueSchedulesAtomically(
            now: Long,
            zoneId: java.time.ZoneId,
        ): RecurringExecutionSummary {
            if (throwOnExecute) error("Simulated DB error")
            return summary
        }
    }

    private class FakeBudgetRepo(initial: List<CategoryBudget>) : CategoryBudgetRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeBudgetsByMonth(yearMonth: String): Flow<List<CategoryBudget>> = flow
        override suspend fun getBudgetsByMonth(yearMonth: String): List<CategoryBudget> =
            flow.value.filter { it.yearMonth == yearMonth }
        override suspend fun getBudget(category: TransactionCategory, yearMonth: String): CategoryBudget? =
            flow.value.firstOrNull { it.category == category && it.yearMonth == yearMonth }
        override suspend fun upsertBudget(
            category: TransactionCategory,
            yearMonth: String,
            limitAmount: BigDecimal,
            now: Long,
        ): Long = 1L
        override suspend fun markNotificationSent(
            budgetId: Long,
            notified80: Boolean,
            notified100: Boolean,
            now: Long,
        ) {
            flow.value = flow.value.map {
                if (it.id == budgetId) it.copy(notified80 = notified80, notified100 = notified100) else it
            }
        }
        override suspend fun deleteBudget(budgetId: Long) = Unit
    }

    private class FakeTxRepo(private val txs: List<Transaction>) : TransactionRepository {
        override fun observePagedTransactions(filter: TransactionFilter): Flow<PagingData<Transaction>> = emptyFlow()
        override fun observeTransactionsInRange(from: Long, to: Long): Flow<List<Transaction>> = flowOf(txs)
        override suspend fun getTransactionsInRange(from: Long, to: Long): List<Transaction> = txs
        override fun observeEarliestTransactionTimestamp(): Flow<Long?> = flowOf(txs.minOfOrNull { it.occurredAt })
        override suspend fun getEarliestTransactionTimestamp(): Long? = txs.minOfOrNull { it.occurredAt }
        override fun observeRecentTransactions(limit: Int): Flow<List<Transaction>> = flowOf(txs.take(limit))
        override suspend fun getTransactionById(id: Long): Transaction? = txs.firstOrNull { it.id == id }
        override suspend fun recordTransactionAtomically(transaction: Transaction): Long = 1L
        override suspend fun transferBetweenWalletsAtomically(transfer: Transaction): Long = 1L
        override suspend fun editTransactionAtomically(updatedTransaction: Transaction) = Unit
        override suspend fun deleteTransactionAtomically(transactionId: Long) = Unit
    }

    private class FakeWalletRepo(private val wallets: List<Wallet>) : WalletRepository {
        override fun observeActiveWallets(): Flow<List<Wallet>> = flowOf(wallets)
        override fun observeWalletById(id: Long): Flow<Wallet?> = flowOf(wallets.firstOrNull { it.id == id })
        override fun observeHasAnyWallet(): Flow<Boolean> = flowOf(wallets.isNotEmpty())
        override suspend fun getActiveWallets(): List<Wallet> = wallets
        override suspend fun getWalletById(id: Long): Wallet? = wallets.firstOrNull { it.id == id }
        override suspend fun createWallet(wallet: Wallet): Long = 1L
        override suspend fun updateWallet(wallet: Wallet) = Unit
        override suspend fun archiveWalletAtomically(walletId: Long) = Unit
    }

    private class FakeAllocationProvider(
        private val goals: BigDecimal,
        private val minBuffer: BigDecimal,
    ) : FinancialAllocationProvider {
        override fun observeTotalAllocatedGoals(): Flow<BigDecimal> = flowOf(goals)
        override suspend fun getTotalAllocatedGoals(): BigDecimal = goals
        override fun observeMinimumBuffer(): Flow<BigDecimal> = flowOf(minBuffer)
        override suspend fun pauseRecurringTransactionsForWallet(walletId: Long) = Unit
    }

    private class FakePortfolioRepo(private val items: List<Portfolio>) : PortfolioRepository {
        override fun observePortfolios(): Flow<List<Portfolio>> = flowOf(items)
        override suspend fun getPortfolios(): List<Portfolio> = items
        override fun observePortfolioById(id: Long): Flow<Portfolio?> = flowOf(items.firstOrNull { it.id == id })
        override suspend fun getPortfolioById(id: Long): Portfolio? = items.firstOrNull { it.id == id }
        override suspend fun getPortfolioByAssetTypeAndSymbol(assetType: AssetType, symbol: String): Portfolio? =
            items.firstOrNull { it.assetType == assetType && it.symbol == symbol }
        override suspend fun addPortfolioAssetAtomically(portfolio: Portfolio): Long = 1L
        override suspend fun updateManualAssetPriceAtomically(portfolioId: Long, newPrice: BigDecimal, updatedAt: Long): Portfolio = items.first()
        override suspend fun buyAssetAtomically(request: BuyInvestmentAssetRequest): BuyAssetResult = error("unused")
        override suspend fun sellAssetAtomically(request: SellInvestmentAssetRequest): SellAssetResult = error("unused")
        override suspend fun syncMarketPrices(now: Long): MarketPriceSyncSummary = MarketPriceSyncSummary(syncedAtMillis = now)
        override suspend fun syncAssetMarketPrice(portfolioId: Long, now: Long): AssetPriceSyncOutcome =
            AssetPriceSyncOutcome(portfolioId = portfolioId, symbol = "", status = AssetSyncStatus.SKIPPED_UNSUPPORTED)
        override fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>> = flowOf(emptyList())
        override suspend fun getInvestmentLogs(portfolioId: Long): List<InvestmentLog> = emptyList()
    }

    private class FakeSnapshotRepo : NetWorthSnapshotRepository {
        val savedSnapshots = mutableListOf<NetWorthSnapshot>()
        override fun observeAllSnapshots(): Flow<List<NetWorthSnapshot>> = flowOf(savedSnapshots)
        override fun observeSnapshotsFrom(fromEpochDay: Long): Flow<List<NetWorthSnapshot>> = flowOf(savedSnapshots)
        override fun observeLatestSnapshotOnOrBefore(targetEpochDay: Long): Flow<NetWorthSnapshot?> = flowOf(null)
        override suspend fun getAllSnapshots(): List<NetWorthSnapshot> = savedSnapshots
        override suspend fun getLatestSnapshotOnOrBefore(targetEpochDay: Long): NetWorthSnapshot? = null
        override suspend fun upsertSnapshot(snapshot: NetWorthSnapshot) {
            savedSnapshots.add(snapshot)
        }
    }

    private class FakeGoalRepo(private val activeGoalsCount: Int) : SavingGoalRepository {
        var lastRecalculatedAt: Long? = null
        override fun observeActiveGoalsWithProgress(): Flow<List<SavingGoalProgress>> = flowOf(emptyList())
        override fun observeActiveGoalContributions(): Flow<List<GoalContribution>> = flowOf(emptyList())
        override suspend fun getActiveGoalsWithProgress(): List<SavingGoalProgress> = emptyList()
        override suspend fun getActiveGoalContributions(): List<GoalContribution> = emptyList()
        override fun observeGoalById(id: Long): Flow<SavingGoal?> = flowOf(null)
        override fun observeContributions(goalId: Long): Flow<List<GoalContribution>> = flowOf(emptyList())
        override fun observeSavedAmount(goalId: Long): Flow<BigDecimal> = flowOf(BigDecimal.ZERO)
        override suspend fun getGoalById(id: Long): SavingGoal? = null
        override suspend fun getSavedAmount(goalId: Long): BigDecimal = BigDecimal.ZERO
        override suspend fun createGoalAtomically(goal: SavingGoal): Long = 1L
        override suspend fun contributeToGoalAtomically(goalId: Long, walletId: Long, amount: BigDecimal, now: Long): Long = 1L
        override suspend fun withdrawFromGoalAtomically(goalId: Long, walletId: Long?, amount: BigDecimal, now: Long): Long = 1L
        override suspend fun reorderActiveGoalsAtomically(orderedGoalIds: List<Long>) = Unit
        override suspend fun autoSweepSurplusAtomically(sweepBuffer: BigDecimal, now: Long): AutoSweepExecutionResult = error("unused")
        override suspend fun undoAutoSweepAtomically(contributionIds: List<Long>, now: Long) = Unit
        override suspend fun recalculateAllActiveGoalStatuses(now: Long): Int {
            lastRecalculatedAt = now
            return activeGoalsCount
        }
    }
}
