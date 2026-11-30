package com.example.catatrapi

import com.example.catatrapi.domain.model.AutoSweepExecutionResult
import com.example.catatrapi.domain.model.GoalContribution
import com.example.catatrapi.domain.model.SavingGoal
import com.example.catatrapi.domain.model.SavingGoalProgress
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.SavingGoalRepository
import com.example.catatrapi.domain.repository.WalletRepository
import com.example.catatrapi.domain.usecase.CreateSavingGoalUseCase
import com.example.catatrapi.domain.usecase.CreateWalletUseCase
import com.example.catatrapi.ui.onboarding.OnboardingStep
import com.example.catatrapi.ui.onboarding.OnboardingViewModel
import java.math.BigDecimal
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExampleUnitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `OnboardingViewModel membuat dompet pertama lalu menyimpan target opsional di Step 2`() = runTest {
        val createdWallets = mutableListOf<Wallet>()
        val createdGoals = mutableListOf<SavingGoal>()

        val walletRepo = object : WalletRepository {
            override fun observeActiveWallets(): Flow<List<Wallet>> = MutableStateFlow(createdWallets)
            override fun observeWalletById(id: Long): Flow<Wallet?> = MutableStateFlow(null)
            override fun observeHasAnyWallet(): Flow<Boolean> = MutableStateFlow(createdWallets.isNotEmpty())
            override suspend fun getActiveWallets(): List<Wallet> = createdWallets
            override suspend fun getWalletById(id: Long): Wallet? = null
            override suspend fun createWallet(wallet: Wallet): Long {
                createdWallets.add(wallet.copy(id = 1L))
                return 1L
            }
            override suspend fun updateWallet(wallet: Wallet) = Unit
            override suspend fun archiveWalletAtomically(walletId: Long) = Unit
        }

        val goalRepo = object : SavingGoalRepository {
            override fun observeActiveGoalsWithProgress(): Flow<List<SavingGoalProgress>> = MutableStateFlow(emptyList())
            override fun observeActiveGoalContributions(): Flow<List<GoalContribution>> = MutableStateFlow(emptyList())
            override suspend fun getActiveGoalsWithProgress(): List<SavingGoalProgress> = emptyList()
            override suspend fun getActiveGoalContributions(): List<GoalContribution> = emptyList()
            override fun observeGoalById(id: Long): Flow<SavingGoal?> = MutableStateFlow(null)
            override fun observeContributions(goalId: Long): Flow<List<GoalContribution>> = MutableStateFlow(emptyList())
            override fun observeSavedAmount(goalId: Long): Flow<BigDecimal> = MutableStateFlow(BigDecimal.ZERO)
            override suspend fun getGoalById(id: Long): SavingGoal? = null
            override suspend fun getSavedAmount(goalId: Long): BigDecimal = BigDecimal.ZERO
            override suspend fun createGoalAtomically(goal: SavingGoal): Long {
                createdGoals.add(goal.copy(id = 1L))
                return 1L
            }
            override suspend fun contributeToGoalAtomically(goalId: Long, walletId: Long, amount: BigDecimal, now: Long): Long = 1L
            override suspend fun withdrawFromGoalAtomically(goalId: Long, walletId: Long?, amount: BigDecimal, now: Long): Long = 1L
            override suspend fun reorderActiveGoalsAtomically(orderedGoalIds: List<Long>) = Unit
            override suspend fun autoSweepSurplusAtomically(sweepBuffer: BigDecimal, now: Long): AutoSweepExecutionResult =
                throw UnsupportedOperationException()
            override suspend fun undoAutoSweepAtomically(contributionIds: List<Long>, now: Long) = Unit
        }

        val vm = OnboardingViewModel(
            createWalletUseCase = CreateWalletUseCase(walletRepo),
            createSavingGoalUseCase = CreateSavingGoalUseCase(goalRepo),
        )

        // Step 1: Buat dompet pertama
        vm.onWalletNameChange("BCA Utama")
        vm.onWalletTypeChange(WalletType.BANK)
        vm.onInitialBalanceChange("5000000")
        vm.submitFirstWallet()

        assertEquals(1, createdWallets.size)
        assertEquals("BCA Utama", createdWallets.single().name)
        assertEquals(OnboardingStep.OPTIONAL_FIRST_GOAL, vm.uiState.value.step)
        assertFalse(vm.uiState.value.isCompleted)

        // Step 2: Validasi gagal bila nama target diisi tetapi nominal kosong
        vm.onGoalNameChange("Dana Darurat")
        vm.submitOptionalGoalAndFinish(nowMillis = 1_760_000_000_000L, zoneId = ZoneOffset.UTC)
        assertNotNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isCompleted)

        // Step 2: Isi nominal & durasi 12 bulan -> simpan target & selesai onboarding
        vm.onGoalTargetChange("15000000")
        vm.onGoalDurationMonthsChange(12)
        vm.submitOptionalGoalAndFinish(nowMillis = 1_760_000_000_000L, zoneId = ZoneOffset.UTC)

        assertTrue(vm.uiState.value.isCompleted)
        assertEquals(1, createdGoals.size)
        assertEquals("Dana Darurat", createdGoals.single().name)
        assertEquals(0, BigDecimal("15000000").compareTo(createdGoals.single().targetAmount))
        assertTrue(createdGoals.single().deadline > 1_760_000_000_000L)
    }
}
