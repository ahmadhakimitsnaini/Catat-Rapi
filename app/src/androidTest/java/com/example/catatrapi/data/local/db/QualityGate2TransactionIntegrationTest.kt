package com.example.catatrapi.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.catatrapi.data.local.dao.PortfolioDao
import com.example.catatrapi.data.local.entity.GoalContributionEntity
import com.example.catatrapi.data.local.entity.InvestmentLogEntity
import com.example.catatrapi.data.local.entity.SavingGoalEntity
import com.example.catatrapi.data.local.entity.WalletEntity
import com.example.catatrapi.data.repository.PortfolioRepositoryImpl
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetTarget
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.ContributionType
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.GoalStatus
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.FinancialAllocationProvider
import com.example.catatrapi.domain.usecase.CalculateNetWorthUseCase
import com.example.catatrapi.domain.usecase.CalculatePortfolioValuationUseCase
import com.example.catatrapi.domain.usecase.CalculateSpendableBalanceUseCase
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Quality Gate 2 (NFR-R1 & Rumus 2.2.4):
 * Integration test `@Transaction` / `withTransaction` Room pada operasi beli & jual aset investasi,
 * termasuk simulasi kegagalan di tengah operasi untuk memastikan rollback 100% tanpa perubahan parsial.
 */
@RunWith(AndroidJUnit4::class)
class QualityGate2TransactionIntegrationTest {

    private lateinit var db: CatatRapiDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            CatatRapiDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun fakeAllocationProvider(
        allocatedGoalsProvider: suspend () -> BigDecimal,
        minimumBuffer: BigDecimal = BigDecimal.ZERO,
    ): FinancialAllocationProvider = object : FinancialAllocationProvider {
        override fun observeTotalAllocatedGoals(): Flow<BigDecimal> = MutableStateFlow(BigDecimal.ZERO)
        override suspend fun getTotalAllocatedGoals(): BigDecimal = allocatedGoalsProvider()
        override fun observeMinimumBuffer(): Flow<BigDecimal> = MutableStateFlow(minimumBuffer)
        override suspend fun pauseRecurringTransactionsForWallet(walletId: Long) = Unit
    }

    @Test
    fun buyAsset_whenMidOperationFailsAtInsertLog_rollsBackWalletTransactionAndPortfolioCompletely() = runTest {
        val walletId = db.walletDao().insert(
            WalletEntity(
                name = "Bank BCA",
                type = WalletType.BANK,
                balance = BigDecimal("10000000"),
                isArchived = false,
                createdAt = 1_760_000_000_000L,
            )
        )
        val realPortfolioDao = db.portfolioDao()
        val failingPortfolioDao = object : PortfolioDao by realPortfolioDao {
            override suspend fun insertInvestmentLog(log: InvestmentLogEntity): Long {
                throw IllegalStateException("Simulasi kegagalan disk di tengah transaksi beli aset")
            }
        }
        val repo = PortfolioRepositoryImpl(
            database = db,
            portfolioDao = failingPortfolioDao,
            walletDao = db.walletDao(),
            transactionDao = db.transactionDao(),
            allocationProvider = fakeAllocationProvider(allocatedGoalsProvider = { BigDecimal.ZERO }),
        )

        val portfolioId = repo.addPortfolioAssetAtomically(
            Portfolio(
                assetType = AssetType.STOCK,
                symbol = "BBCA",
                name = "Bank BCA",
                unit = "lot",
                quantity = BigDecimal("2"),
                avgBuyPrice = BigDecimal("900000"),
            )
        )

        try {
            repo.buyAssetAtomically(
                BuyInvestmentAssetRequest(
                    target = BuyAssetTarget.Existing(portfolioId),
                    walletId = walletId,
                    quantity = BigDecimal("3"),
                    price = BigDecimal("1000000"),
                    fee = BigDecimal("15000"),
                    now = 1_760_000_100_000L,
                )
            )
            fail("Seharusnya melempar IllegalStateException saat insertInvestmentLog gagal.")
        } catch (_: IllegalStateException) {
            // diharapkan
        }

        // Pastikan ROLLBACK SEMPURNA (NFR-R1):
        // 1. Saldo dompet tetap Rp10.000.000
        val walletAfter = db.walletDao().getById(walletId)!!
        assertEquals(0, BigDecimal("10000000").compareTo(walletAfter.balance))

        // 2. Tidak ada baris transaksi INVESTMENT_BUY yang tertinggal
        val txsAfter = db.transactionDao().getInRange(0L, Long.MAX_VALUE)
        assertTrue(txsAfter.isEmpty())

        // 3. Posisi portofolio tetap quantity = 2 dan avg_buy_price = 900.000
        val portfolioAfter = realPortfolioDao.getPortfolioById(portfolioId)!!
        assertEquals(0, BigDecimal("2").compareTo(portfolioAfter.quantity))
        assertEquals(0, BigDecimal("900000").compareTo(portfolioAfter.avgBuyPrice))

        // 4. Tidak ada InvestmentLog yang tertinggal
        assertTrue(realPortfolioDao.getLogsByPortfolioId(portfolioId).isEmpty())
    }

    @Test
    fun sellAsset_whenMidOperationFailsAtInsertLog_rollsBackWalletTransactionAndPortfolioCompletely() = runTest {
        val walletId = db.walletDao().insert(
            WalletEntity(
                name = "Bank Mandiri",
                type = WalletType.BANK,
                balance = BigDecimal("2000000"),
                isArchived = false,
                createdAt = 1_760_000_000_000L,
            )
        )
        val realPortfolioDao = db.portfolioDao()
        val failingPortfolioDao = object : PortfolioDao by realPortfolioDao {
            override suspend fun insertInvestmentLog(log: InvestmentLogEntity): Long {
                throw IllegalStateException("Simulasi kegagalan di tengah transaksi jual aset")
            }
        }
        val repo = PortfolioRepositoryImpl(
            database = db,
            portfolioDao = failingPortfolioDao,
            walletDao = db.walletDao(),
            transactionDao = db.transactionDao(),
            allocationProvider = fakeAllocationProvider(allocatedGoalsProvider = { BigDecimal.ZERO }),
        )

        val portfolioId = repo.addPortfolioAssetAtomically(
            Portfolio(
                assetType = AssetType.GOLD,
                symbol = "ANTM",
                name = "Emas Antam",
                unit = "gram",
                quantity = BigDecimal("5"),
                avgBuyPrice = BigDecimal("1200000"),
            )
        )

        try {
            repo.sellAssetAtomically(
                SellInvestmentAssetRequest(
                    portfolioId = portfolioId,
                    walletId = walletId,
                    quantity = BigDecimal("5"),
                    price = BigDecimal("1400000"),
                    fee = BigDecimal("10000"),
                    now = 1_760_000_200_000L,
                )
            )
            fail("Seharusnya melempar IllegalStateException saat insertInvestmentLog gagal.")
        } catch (_: IllegalStateException) {
            // diharapkan
        }

        // Pastikan ROLLBACK SEMPURNA:
        assertEquals(0, BigDecimal("2000000").compareTo(db.walletDao().getById(walletId)!!.balance))
        assertTrue(db.transactionDao().getInRange(0L, Long.MAX_VALUE).isEmpty())
        val portfolioAfter = realPortfolioDao.getPortfolioById(portfolioId)!!
        assertEquals(0, BigDecimal("5").compareTo(portfolioAfter.quantity))
        assertEquals(0, BigDecimal("1200000").compareTo(portfolioAfter.avgBuyPrice))
        assertTrue(realPortfolioDao.getLogsByPortfolioId(portfolioId).isEmpty())
    }

    @Test
    fun buyAndSellEndToEnd_preservesNetWorthFormulaIdentityAndRejectsSpendableViolation() = runTest {
        val walletId = db.walletDao().insert(
            WalletEntity(
                name = "Bank Utama",
                type = WalletType.BANK,
                balance = BigDecimal("15000000"),
                isArchived = false,
                createdAt = 1_760_000_000_000L,
            )
        )
        val goalId = db.savingGoalDao().insertGoal(
            SavingGoalEntity(
                name = "Dana Darurat",
                targetAmount = BigDecimal("10000000"),
                deadline = 1_800_000_000_000L,
                priority = 1,
                status = GoalStatus.ON_TRACK,
                isArchived = false,
                createdAt = 1_760_000_000_000L,
            )
        )
        db.savingGoalDao().insertContribution(
            GoalContributionEntity(
                goalId = goalId,
                walletId = walletId,
                amount = BigDecimal("6000000"), // G = 6.000.000
                type = ContributionType.DEPOSIT,
                createdAt = 1_760_000_010_000L,
            )
        )
        val bMin = BigDecimal("1000000") // Spendable = 15jt - 6jt - 1jt = 8.000.000

        val repo = PortfolioRepositoryImpl(
            database = db,
            portfolioDao = db.portfolioDao(),
            walletDao = db.walletDao(),
            transactionDao = db.transactionDao(),
            allocationProvider = fakeAllocationProvider(
                allocatedGoalsProvider = {
                    db.savingGoalDao().getActiveGoalContributions()
                        .fold(BigDecimal.ZERO) { acc, c -> acc + c.amount }
                },
                minimumBuffer = bMin,
            ),
        )

        // Pembelian melebihi Spendable (8.500.000 > 8.000.000) harus ditolak di dalam transaksi
        try {
            repo.buyAssetAtomically(
                BuyInvestmentAssetRequest(
                    target = BuyAssetTarget.Upsert(AssetType.STOCK, "BBCA", "Bank BCA", "lot"),
                    walletId = walletId,
                    quantity = BigDecimal("8.5"),
                    price = BigDecimal("1000000"),
                    fee = BigDecimal.ZERO,
                    now = 1_760_000_020_000L,
                )
            )
            fail("Pembelian melebihi Spendable seharusnya ditolak.")
        } catch (_: DomainException.InvestmentExceedsSpendableException) {
            // diharapkan
        }
        assertEquals(0, BigDecimal("15000000").compareTo(db.walletDao().getById(walletId)!!.balance))

        // Pembelian valid 5 lot @ 1.000.000 + fee 10.000 = 5.010.000 <= 8.000.000
        val buyResult = repo.buyAssetAtomically(
            BuyInvestmentAssetRequest(
                target = BuyAssetTarget.Upsert(AssetType.STOCK, "BBCA", "Bank BCA", "lot"),
                walletId = walletId,
                quantity = BigDecimal("5"),
                price = BigDecimal("1000000"),
                fee = BigDecimal("10000"),
                now = 1_760_000_030_000L,
            )
        )
        repo.updateManualAssetPriceAtomically(
            portfolioId = buyResult.portfolio.id,
            newPrice = BigDecimal("1100000"),
            updatedAt = 1_760_000_040_000L,
        )

        // Verifikasi Identitas Net Worth (Rumus 2.2.4):
        // W = 15.000.000 - 5.010.000 = 9.990.000; G = 6.000.000; B_min = 1.000.000 -> Spendable = 2.990.000
        // Investasi = 5 * 1.100.000 = 5.500.000
        // Net Worth = 9.990.000 + 5.500.000 = 15.490.000 == (2.990.000 + 1.000.000) + 6.000.000 + 5.500.000
        val wAfterBuy = db.walletDao().getActiveWallets().fold(BigDecimal.ZERO) { acc, w -> acc + w.balance }
        val gAfterBuy = db.savingGoalDao().getActiveGoalContributions().fold(BigDecimal.ZERO) { acc, c -> acc + c.amount }
        val spendableAfterBuy = CalculateSpendableBalanceUseCase.calculate(wAfterBuy, gAfterBuy, bMin)
        val valuationAfterBuy = CalculatePortfolioValuationUseCase.calculateSummary(
            portfolios = repo.getPortfolios(),
            now = 1_760_000_050_000L,
        )
        val netWorthAfterBuy = CalculateNetWorthUseCase.calculate(spendableAfterBuy, valuationAfterBuy)
        assertTrue(netWorthAfterBuy.isIdentityConsistent)
        assertEquals(0, BigDecimal("15490000").compareTo(netWorthAfterBuy.netWorth))
        assertEquals(0, BigDecimal("15490000").compareTo(netWorthAfterBuy.netWorthConsistencyCheck))
    }
}
