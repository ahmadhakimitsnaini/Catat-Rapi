package com.example.catatrapi.domain.usecase

import androidx.paging.PagingData
import com.example.catatrapi.domain.model.AutoSweepExecutionResult
import com.example.catatrapi.domain.model.ContributionType
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.FinancialSettings
import com.example.catatrapi.domain.model.GoalContribution
import com.example.catatrapi.domain.model.GoalStatus
import com.example.catatrapi.domain.model.SavingGoal
import com.example.catatrapi.domain.model.SavingGoalProgress
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionFilter
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.FinancialAllocationProvider
import com.example.catatrapi.domain.repository.FinancialPreferencesRepository
import com.example.catatrapi.domain.repository.SavingGoalRepository
import com.example.catatrapi.domain.repository.TransactionRepository
import com.example.catatrapi.domain.repository.WalletRepository
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingGoalUseCasesTest {

    private val now = 1_760_000_000_000L
    private val futureDeadline = now + 60L * 86_400_000L

    @Test
    fun `CreateSavingGoalUseCase membuat target dengan prioritas berurutan dan menolak input tidak valid`() = runTest {
        val harness = GoalTestHarness()
        val createGoal = CreateSavingGoalUseCase(harness.goalRepo)

        val id1 = createGoal("Dana Darurat", BigDecimal("5000000"), futureDeadline, now = now)
        val id2 = createGoal("Laptop Baru", BigDecimal("10000000"), futureDeadline, now = now)

        assertEquals(1L, id1)
        assertEquals(2L, id2)
        val goals = harness.goalRepo.getActiveGoalsWithProgress()
        assertEquals(listOf(1, 2), goals.map { it.goal.priority })

        val blankErr = runCatching {
            createGoal("   ", BigDecimal("1000000"), futureDeadline, now = now)
        }.exceptionOrNull()
        assertTrue(blankErr is DomainException.InvalidSavingGoalException)

        val zeroTargetErr = runCatching {
            createGoal("Motor", BigDecimal.ZERO, futureDeadline, now = now)
        }.exceptionOrNull()
        assertTrue(zeroTargetErr is DomainException.InvalidSavingGoalException)

        val pastDeadlineErr = runCatching {
            createGoal("Motor", BigDecimal("5000000"), now, now = now)
        }.exceptionOrNull()
        assertTrue(pastDeadlineErr is DomainException.InvalidSavingGoalException)
    }

    @Test
    fun `ContributeToGoalUseCase mengurangi Spendable tanpa mengubah Total Saldo W dan menolak bila melebihi Spendable`() = runTest {
        val harness = GoalTestHarness(initialWalletBalance = BigDecimal("2000000"))
        val createGoal = CreateSavingGoalUseCase(harness.goalRepo)
        val contribute = ContributeToGoalUseCase(harness.goalRepo)
        val spendableUseCase = harness.spendableUseCase

        val goalId = createGoal("Dana Darurat", BigDecimal("1500000"), futureDeadline, now = now)

        // Setor 1.200.000 <= Spendable 2.000.000 -> sukses
        contribute(goalId = goalId, walletId = 1L, amount = BigDecimal("1200000"), now = now)

        val spendableAfterDeposit = spendableUseCase().first()
        assertEquals(0, BigDecimal("2000000").compareTo(spendableAfterDeposit.totalWalletBalance))
        assertEquals(0, BigDecimal("1200000").compareTo(spendableAfterDeposit.allocatedGoalsAmount))
        assertEquals(0, BigDecimal("800000").compareTo(spendableAfterDeposit.spendableAmount))

        // Setor 900.000 > Spendable 800.000 -> wajib ditolak!
        val exceedErr = runCatching {
            contribute(goalId = goalId, walletId = 1L, amount = BigDecimal("900000"), now = now)
        }.exceptionOrNull()
        assertTrue(exceedErr is DomainException.GoalContributionExceedsSpendableException)

        // Setor sisa 300.000 -> mencapai target (1.500.000) -> status ACHIEVED
        contribute(goalId = goalId, walletId = 1L, amount = BigDecimal("300000"), now = now)
        assertEquals(GoalStatus.ACHIEVED, harness.goalRepo.getGoalById(goalId)?.status)
    }

    @Test
    fun `WithdrawFromGoalUseCase mengembalikan dana ke Spendable dan menolak penarikan melebihi saldo terkumpul`() = runTest {
        val harness = GoalTestHarness(initialWalletBalance = BigDecimal("3000000"))
        val createGoal = CreateSavingGoalUseCase(harness.goalRepo)
        val contribute = ContributeToGoalUseCase(harness.goalRepo)
        val withdraw = WithdrawFromGoalUseCase(harness.goalRepo)

        val goalId = createGoal("Liburan", BigDecimal("2000000"), futureDeadline, now = now)
        contribute(goalId = goalId, walletId = 1L, amount = BigDecimal("1000000"), now = now)

        // Tarik 1.200.000 > S (1.000.000) -> ditolak
        val exceedErr = runCatching {
            withdraw(goalId = goalId, walletId = 1L, amount = BigDecimal("1200000"), now = now)
        }.exceptionOrNull()
        assertTrue(exceedErr is DomainException.GoalWithdrawExceedsSavedAmountException)

        // Tarik 400.000 -> sisa S = 600.000, Spendable kembali menjadi 2.400.000
        withdraw(goalId = goalId, walletId = 1L, amount = BigDecimal("400000"), now = now)
        assertEquals(0, BigDecimal("600000").compareTo(harness.goalRepo.getSavedAmount(goalId)))
        assertEquals(0, BigDecimal("2400000").compareTo(harness.spendableUseCase().first().spendableAmount))
    }

    @Test
    fun `ReorderSavingGoalsUseCase dan AutoSweepSurplusUseCase execute serta undo berjalan atomik`() = runTest {
        val harness = GoalTestHarness(initialWalletBalance = BigDecimal("2000000"))
        val createGoal = CreateSavingGoalUseCase(harness.goalRepo)
        val reorder = ReorderSavingGoalsUseCase(harness.goalRepo)
        val autoSweep = harness.autoSweepUseCase

        val g1 = createGoal("Target A", BigDecimal("1000000"), futureDeadline, now = now)
        val g2 = createGoal("Target B", BigDecimal("1000000"), futureDeadline, now = now)

        // Tukar urutan prioritas sehingga Target B menjadi prioritas #1
        reorder(listOf(g2, g1))
        val reordered = harness.goalRepo.getActiveGoalsWithProgress()
        assertEquals(listOf(g2, g1), reordered.map { it.goal.id })
        assertEquals(listOf(1, 2), reordered.map { it.goal.priority })

        // Spendable = 2.000.000, B_sweep override = 500.000 -> surplus = 1.500.000
        // Target B (#1) terima 1.000.000 (ACHIEVED), Target A (#2) terima 500.000
        harness.prefsRepo.updateSweepBufferOverride(BigDecimal("500000"))
        val execResult = autoSweep.execute(now = now)

        assertEquals(2, execResult.contributionIds.size)
        assertEquals(0, BigDecimal("1500000").compareTo(execResult.totalAllocatedAmount))
        assertEquals(0, BigDecimal("1000000").compareTo(harness.goalRepo.getSavedAmount(g2)))
        assertEquals(0, BigDecimal("500000").compareTo(harness.goalRepo.getSavedAmount(g1)))
        assertEquals(GoalStatus.ACHIEVED, harness.goalRepo.getGoalById(g2)?.status)

        // Undo dalam 10 detik mengembalikan seluruh kontribusi Auto-Sweep ke Spendable
        autoSweep.undo(execResult.contributionIds, now = now)
        assertEquals(0, BigDecimal.ZERO.compareTo(harness.goalRepo.getSavedAmount(g2)))
        assertEquals(0, BigDecimal.ZERO.compareTo(harness.goalRepo.getSavedAmount(g1)))
        assertEquals(0, BigDecimal("2000000").compareTo(harness.spendableUseCase().first().spendableAmount))
    }

    private class GoalTestHarness(
        initialWalletBalance: BigDecimal = BigDecimal("5000000"),
    ) {
        private val walletsFlow = MutableStateFlow(
            listOf(
                Wallet(
                    id = 1L,
                    name = "BCA",
                    type = WalletType.BANK,
                    balance = initialWalletBalance,
                )
            )
        )
        private val goalsFlow = MutableStateFlow<List<SavingGoal>>(emptyList())
        private val contributionsFlow = MutableStateFlow<List<GoalContribution>>(emptyList())
        private val settingsFlow = MutableStateFlow(FinancialSettings())

        val walletRepo = object : WalletRepository {
            override fun observeActiveWallets(): Flow<List<Wallet>> = walletsFlow
            override fun observeWalletById(id: Long): Flow<Wallet?> = walletsFlow.map { it.firstOrNull { w -> w.id == id } }
            override fun observeHasAnyWallet(): Flow<Boolean> = walletsFlow.map { it.isNotEmpty() }
            override suspend fun getActiveWallets(): List<Wallet> = walletsFlow.value
            override suspend fun getWalletById(id: Long): Wallet? = walletsFlow.value.firstOrNull { it.id == id }
            override suspend fun createWallet(wallet: Wallet): Long = 1L
            override suspend fun updateWallet(wallet: Wallet) = Unit
            override suspend fun archiveWalletAtomically(walletId: Long) = Unit
        }

        val prefsRepo = object : FinancialPreferencesRepository {
            override fun observeSettings(): Flow<FinancialSettings> = settingsFlow
            override suspend fun getSettings(): FinancialSettings = settingsFlow.value
            override suspend fun updateMinimumBuffer(amount: BigDecimal) {
                settingsFlow.value = settingsFlow.value.copy(minimumBuffer = amount)
            }
            override suspend fun updateSweepBufferOverride(amount: BigDecimal?) {
                settingsFlow.value = settingsFlow.value.copy(sweepBufferOverride = amount)
            }
            override suspend fun updateDailyExpenseLimitOverride(amount: BigDecimal?) {
                settingsFlow.value = settingsFlow.value.copy(dailyExpenseLimitOverride = amount)
            }
            override suspend fun updateBiometricLock(enabled: Boolean, timeoutSeconds: Long) {
                settingsFlow.value = settingsFlow.value.copy(
                    biometricLockEnabled = enabled,
                    lockTimeoutSeconds = timeoutSeconds,
                )
            }
        }

        val allocationProvider = object : FinancialAllocationProvider {
            override fun observeTotalAllocatedGoals(): Flow<BigDecimal> =
                contributionsFlow.map { list -> list.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount } }
            override suspend fun getTotalAllocatedGoals(): BigDecimal =
                contributionsFlow.value.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount }
            override fun observeMinimumBuffer(): Flow<BigDecimal> =
                settingsFlow.map { it.minimumBuffer }
            override suspend fun pauseRecurringTransactionsForWallet(walletId: Long) = Unit
        }

        val spendableUseCase = CalculateSpendableBalanceUseCase(
            getTotalWalletBalanceUseCase = GetTotalWalletBalanceUseCase(walletRepo),
            allocationProvider = allocationProvider,
        )

        val goalRepo = object : SavingGoalRepository {
            override fun observeActiveGoalsWithProgress(): Flow<List<SavingGoalProgress>> =
                goalsFlow.map { getActiveGoalsWithProgress() }
            override fun observeActiveGoalContributions(): Flow<List<GoalContribution>> = contributionsFlow
            override suspend fun getActiveGoalsWithProgress(): List<SavingGoalProgress> {
                val savedByGoal = contributionsFlow.value.groupBy { it.goalId }
                    .mapValues { (_, list) -> list.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount } }
                return goalsFlow.value
                    .filter { !it.isArchived }
                    .sortedWith(compareBy({ it.priority }, { it.deadline }, { it.id }))
                    .map { g -> SavingGoalProgress(g, savedByGoal[g.id] ?: BigDecimal.ZERO) }
            }
            override suspend fun getActiveGoalContributions(): List<GoalContribution> = contributionsFlow.value
            override fun observeGoalById(id: Long): Flow<SavingGoal?> =
                goalsFlow.map { list -> list.firstOrNull { it.id == id } }
            override fun observeContributions(goalId: Long): Flow<List<GoalContribution>> =
                contributionsFlow.map { list -> list.filter { it.goalId == goalId } }
            override fun observeSavedAmount(goalId: Long): Flow<BigDecimal> =
                observeContributions(goalId).map { list -> list.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount } }
            override suspend fun getGoalById(id: Long): SavingGoal? =
                goalsFlow.value.firstOrNull { it.id == id }
            override suspend fun getSavedAmount(goalId: Long): BigDecimal =
                contributionsFlow.value.filter { it.goalId == goalId }.fold(BigDecimal.ZERO) { acc, c -> acc + c.amount }

            override suspend fun createGoalAtomically(goal: SavingGoal): Long {
                val name = goal.name.trim()
                if (name.isEmpty()) throw DomainException.InvalidSavingGoalException("Nama kosong")
                if (goal.targetAmount.signum() <= 0) throw DomainException.InvalidSavingGoalException("Target <= 0")
                if (goal.deadline <= goal.createdAt) throw DomainException.InvalidSavingGoalException("Tenggat lewat")
                val nextId = (goalsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
                val priority = if (goal.priority > 0) goal.priority else (goalsFlow.value.maxOfOrNull { it.priority } ?: 0) + 1
                goalsFlow.value = goalsFlow.value + goal.copy(id = nextId, name = name, priority = priority)
                return nextId
            }

            override suspend fun contributeToGoalAtomically(goalId: Long, walletId: Long, amount: BigDecimal, now: Long): Long {
                if (amount.signum() <= 0) throw DomainException.InvalidGoalContributionException("Nominal <= 0")
                val goal = getGoalById(goalId) ?: throw DomainException.SavingGoalNotFoundException()
                val spendable = spendableUseCase().first().spendableAmount
                if (amount > spendable) throw DomainException.GoalContributionExceedsSpendableException()
                val nextId = (contributionsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
                contributionsFlow.value = contributionsFlow.value + GoalContribution(
                    id = nextId,
                    goalId = goalId,
                    walletId = walletId,
                    amount = amount,
                    type = ContributionType.DEPOSIT,
                    createdAt = now,
                )
                refreshStatus(goal.id, now)
                return nextId
            }

            override suspend fun withdrawFromGoalAtomically(goalId: Long, walletId: Long?, amount: BigDecimal, now: Long): Long {
                if (amount.signum() <= 0) throw DomainException.InvalidGoalContributionException("Nominal <= 0")
                val goal = getGoalById(goalId) ?: throw DomainException.SavingGoalNotFoundException()
                val saved = getSavedAmount(goalId)
                if (amount > saved) throw DomainException.GoalWithdrawExceedsSavedAmountException()
                val nextId = (contributionsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
                contributionsFlow.value = contributionsFlow.value + GoalContribution(
                    id = nextId,
                    goalId = goalId,
                    walletId = walletId,
                    amount = amount.negate(),
                    type = ContributionType.WITHDRAW,
                    createdAt = now,
                )
                refreshStatus(goal.id, now)
                return nextId
            }

            override suspend fun reorderActiveGoalsAtomically(orderedGoalIds: List<Long>) {
                val activeById = goalsFlow.value.associateBy { it.id }
                val ordered = orderedGoalIds.mapNotNull { activeById[it] }
                goalsFlow.value = ordered.mapIndexed { idx, g -> g.copy(priority = idx + 1) }
            }

            override suspend fun autoSweepSurplusAtomically(sweepBuffer: BigDecimal, now: Long): AutoSweepExecutionResult {
                val spendable = spendableUseCase().first().spendableAmount
                val plan = AutoSweepSurplusUseCase.planAllocations(
                    spendableBalance = spendable,
                    sweepBuffer = sweepBuffer,
                    activeGoals = getActiveGoalsWithProgress(),
                )
                if (!plan.canExecute) throw DomainException.NoAutoSweepSurplusException()
                val ids = mutableListOf<Long>()
                for (alloc in plan.allocations) {
                    val nextId = (contributionsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
                    contributionsFlow.value = contributionsFlow.value + GoalContribution(
                        id = nextId,
                        goalId = alloc.goalId,
                        walletId = null,
                        amount = alloc.allocatedAmount,
                        type = ContributionType.AUTO_SWEEP,
                        createdAt = now,
                    )
                    ids.add(nextId)
                    refreshStatus(alloc.goalId, now)
                }
                return AutoSweepExecutionResult(ids, plan.totalAllocatedAmount, plan.allocations)
            }

            override suspend fun undoAutoSweepAtomically(contributionIds: List<Long>, now: Long) {
                contributionsFlow.value = contributionsFlow.value.filterNot { it.id in contributionIds }
                goalsFlow.value.forEach { refreshStatus(it.id, now) }
            }

            private suspend fun refreshStatus(goalId: Long, now: Long) {
                val g = getGoalById(goalId) ?: return
                val contribs = contributionsFlow.value.filter { it.goalId == goalId }
                val eval = EvaluateGoalStatusUseCase.evaluate(g, contribs, now)
                goalsFlow.value = goalsFlow.value.map { if (it.id == goalId) it.copy(status = eval.status) else it }
            }
        }

        val txRepo = object : TransactionRepository {
            override fun observePagedTransactions(filter: TransactionFilter): Flow<PagingData<Transaction>> = emptyFlow()
            override fun observeTransactionsInRange(from: Long, to: Long): Flow<List<Transaction>> = MutableStateFlow(emptyList())
            override suspend fun getTransactionsInRange(from: Long, to: Long): List<Transaction> = emptyList()
            override fun observeEarliestTransactionTimestamp(): Flow<Long?> = MutableStateFlow(null)
            override suspend fun getEarliestTransactionTimestamp(): Long? = null
            override fun observeRecentTransactions(limit: Int): Flow<List<Transaction>> = MutableStateFlow(emptyList())
            override suspend fun getTransactionById(id: Long): Transaction? = null
            override suspend fun recordTransactionAtomically(transaction: Transaction): Long = 1L
            override suspend fun transferBetweenWalletsAtomically(transfer: Transaction): Long = 1L
            override suspend fun editTransactionAtomically(updatedTransaction: Transaction) = Unit
            override suspend fun deleteTransactionAtomically(transactionId: Long) = Unit
        }

        val autoSweepUseCase = AutoSweepSurplusUseCase(
            calculateSpendableBalanceUseCase = spendableUseCase,
            savingGoalRepository = goalRepo,
            transactionRepository = txRepo,
            financialPreferencesRepository = prefsRepo,
        )
    }
}
