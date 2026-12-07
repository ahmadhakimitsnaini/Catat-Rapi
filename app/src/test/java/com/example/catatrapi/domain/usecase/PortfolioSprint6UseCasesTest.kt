package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AssetPriceSyncOutcome
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyAssetTarget
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.EffectivePriceSource
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.InvestmentLogType
import com.example.catatrapi.domain.model.MarketPriceQuote
import com.example.catatrapi.domain.model.MarketPriceSyncSummary
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioSprint6UseCasesTest {

    /**
     * In-memory fake repository yang mensimulasikan kontrak atomik beli/jual aset
     * (Wallets, Transactions, Portfolios, InvestmentLogs, serta validasi Spendable = W - G - B_min).
     */
    private class FakeInvestmentPortfolioRepository(
        initialWallets: List<Wallet> = emptyList(),
        var allocatedGoals: BigDecimal = BigDecimal.ZERO,
        var minimumBuffer: BigDecimal = BigDecimal.ZERO,
    ) : PortfolioRepository {
        private var nextPortfolioId = 1L
        private var nextTxId = 100L
        private var nextLogId = 1000L

        val wallets = initialWallets.associateBy { it.id }.toMutableMap()
        val transactions = mutableListOf<Transaction>()
        private val portfoliosFlow = MutableStateFlow<List<Portfolio>>(emptyList())
        private val logsFlow = MutableStateFlow<List<InvestmentLog>>(emptyList())

        fun seedPortfolio(portfolio: Portfolio): Long {
            val id = if (portfolio.id > 0L) portfolio.id else nextPortfolioId++
            val saved = portfolio.copy(id = id)
            portfoliosFlow.value = portfoliosFlow.value + saved
            return id
        }

        private fun computeSpendable(): BigDecimal {
            val w = wallets.values.filter { !it.isArchived }.fold(BigDecimal.ZERO) { acc, it -> acc + it.balance }
            return CalculateSpendableBalanceUseCase.calculate(w, allocatedGoals, minimumBuffer).spendableAmount
        }

        override fun observePortfolios(): Flow<List<Portfolio>> = portfoliosFlow
        override suspend fun getPortfolios(): List<Portfolio> = portfoliosFlow.value
        override fun observePortfolioById(id: Long): Flow<Portfolio?> =
            portfoliosFlow.map { list -> list.firstOrNull { it.id == id } }
        override suspend fun getPortfolioById(id: Long): Portfolio? =
            portfoliosFlow.value.firstOrNull { it.id == id }
        override suspend fun getPortfolioByAssetTypeAndSymbol(assetType: AssetType, symbol: String): Portfolio? =
            portfoliosFlow.value.firstOrNull { it.assetType == assetType && it.symbol == symbol }

        override suspend fun addPortfolioAssetAtomically(portfolio: Portfolio): Long {
            val validated = AddPortfolioAssetUseCase.validateAndBuild(
                assetType = portfolio.assetType,
                symbol = portfolio.symbol,
                name = portfolio.name,
                unit = portfolio.unit,
                quantity = portfolio.quantity,
                avgBuyPrice = portfolio.avgBuyPrice,
                initialManualPrice = portfolio.lastPrice,
                now = portfolio.lastPriceAt ?: 1_000L,
            )
            if (getPortfolioByAssetTypeAndSymbol(validated.assetType, validated.symbol) != null) {
                throw DomainException.DuplicatePortfolioAssetException()
            }
            return seedPortfolio(validated)
        }

        override suspend fun updateManualAssetPriceAtomically(
            portfolioId: Long,
            newPrice: BigDecimal,
            updatedAt: Long,
        ): Portfolio {
            val existing = getPortfolioById(portfolioId) ?: throw DomainException.PortfolioAssetNotFoundException()
            val updated = existing.copy(lastPrice = newPrice, lastPriceAt = updatedAt, priceSource = PriceSource.MANUAL)
            portfoliosFlow.value = portfoliosFlow.value.map { if (it.id == portfolioId) updated else it }
            return updated
        }

        override suspend fun buyAssetAtomically(request: BuyInvestmentAssetRequest): BuyAssetResult {
            BuyInvestmentAssetUseCase.validateRequest(request)
            val wallet = wallets[request.walletId]
                ?: throw DomainException.InvalidInvestmentTransactionException("Dompet sumber tidak ditemukan.")
            if (wallet.isArchived) {
                throw DomainException.InvalidInvestmentTransactionException("Dompet arsip tidak dapat dipakai.")
            }

            val existing: Portfolio?
            val candidateNew: Portfolio?
            when (val target = request.target) {
                is BuyAssetTarget.Existing -> {
                    existing = getPortfolioById(target.portfolioId)
                        ?: throw DomainException.PortfolioAssetNotFoundException()
                    candidateNew = null
                }
                is BuyAssetTarget.Upsert -> {
                    val built = AddPortfolioAssetUseCase.validateAndBuild(
                        assetType = target.assetType,
                        symbol = target.symbol,
                        name = target.name,
                        unit = target.unit,
                    )
                    existing = getPortfolioByAssetTypeAndSymbol(built.assetType, built.symbol)
                    candidateNew = built
                }
            }

            val calc = BuyInvestmentAssetUseCase.calculate(
                existingQuantity = existing?.quantity ?: BigDecimal.ZERO,
                existingAvgBuyPrice = existing?.avgBuyPrice ?: BigDecimal.ZERO,
                buyQuantity = request.quantity,
                buyPrice = request.price,
                fee = request.fee,
            )

            val spendable = computeSpendable()
            if (calc.totalCashOutflow > spendable) {
                throw DomainException.InvestmentExceedsSpendableException()
            }
            if (calc.totalCashOutflow > wallet.balance) {
                throw DomainException.InsufficientBalanceException()
            }

            val txId = nextTxId++
            transactions.add(
                Transaction(
                    id = txId,
                    walletId = wallet.id,
                    type = TransactionType.INVESTMENT_BUY,
                    amount = calc.totalCashOutflow,
                    fee = request.fee,
                    occurredAt = request.now,
                    createdAt = request.now,
                )
            )
            wallets[wallet.id] = wallet.copy(balance = wallet.balance - calc.totalCashOutflow)

            val updatedPortfolio = if (existing != null) {
                val updated = existing.copy(quantity = calc.newQuantity, avgBuyPrice = calc.newAvgBuyPrice)
                portfoliosFlow.value = portfoliosFlow.value.map { if (it.id == existing.id) updated else it }
                updated
            } else {
                val id = nextPortfolioId++
                val inserted = candidateNew!!.copy(id = id, quantity = calc.newQuantity, avgBuyPrice = calc.newAvgBuyPrice)
                portfoliosFlow.value = portfoliosFlow.value + inserted
                inserted
            }

            val logId = nextLogId++
            logsFlow.value = listOf(
                InvestmentLog(
                    id = logId,
                    portfolioId = updatedPortfolio.id,
                    walletId = wallet.id,
                    transactionId = txId,
                    type = InvestmentLogType.BUY,
                    quantity = request.quantity,
                    price = request.price,
                    fee = request.fee,
                    realizedPl = null,
                    createdAt = request.now,
                )
            ) + logsFlow.value

            return BuyAssetResult(
                portfolio = updatedPortfolio,
                transactionId = txId,
                investmentLogId = logId,
                totalCashOutflow = calc.totalCashOutflow,
                newAvgBuyPrice = calc.newAvgBuyPrice,
            )
        }

        override suspend fun sellAssetAtomically(request: SellInvestmentAssetRequest): SellAssetResult {
            SellInvestmentAssetUseCase.validateRequest(request)
            val existing = getPortfolioById(request.portfolioId)
                ?: throw DomainException.PortfolioAssetNotFoundException()
            val wallet = wallets[request.walletId]
                ?: throw DomainException.InvalidInvestmentTransactionException("Dompet tujuan tidak ditemukan.")
            if (wallet.isArchived) {
                throw DomainException.InvalidInvestmentTransactionException("Dompet arsip tidak dapat dipakai.")
            }

            val calc = SellInvestmentAssetUseCase.calculate(
                ownedQuantity = existing.quantity,
                avgBuyPrice = existing.avgBuyPrice,
                sellQuantity = request.quantity,
                sellPrice = request.price,
                fee = request.fee,
            )

            val txId = nextTxId++
            transactions.add(
                Transaction(
                    id = txId,
                    walletId = wallet.id,
                    type = TransactionType.INVESTMENT_SELL,
                    amount = calc.netCashInflow,
                    fee = request.fee,
                    occurredAt = request.now,
                    createdAt = request.now,
                )
            )
            wallets[wallet.id] = wallet.copy(balance = wallet.balance + calc.netCashInflow)

            val updated = existing.copy(quantity = calc.remainingQuantity, avgBuyPrice = calc.newAvgBuyPrice)
            portfoliosFlow.value = portfoliosFlow.value.map { if (it.id == existing.id) updated else it }

            val logId = nextLogId++
            logsFlow.value = listOf(
                InvestmentLog(
                    id = logId,
                    portfolioId = existing.id,
                    walletId = wallet.id,
                    transactionId = txId,
                    type = InvestmentLogType.SELL,
                    quantity = request.quantity,
                    price = request.price,
                    fee = request.fee,
                    realizedPl = calc.realizedPl,
                    createdAt = request.now,
                )
            ) + logsFlow.value

            return SellAssetResult(
                portfolio = updated,
                transactionId = txId,
                investmentLogId = logId,
                netCashInflow = calc.netCashInflow,
                realizedPl = calc.realizedPl,
            )
        }

        override fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>> =
            logsFlow.map { list -> list.filter { it.portfolioId == portfolioId } }

        override suspend fun getInvestmentLogs(portfolioId: Long): List<InvestmentLog> =
            logsFlow.value.filter { it.portfolioId == portfolioId }

        override suspend fun syncMarketPrices(now: Long): MarketPriceSyncSummary =
            MarketPriceSyncSummary(syncedAtMillis = now)

        override suspend fun syncAssetMarketPrice(portfolioId: Long, now: Long): AssetPriceSyncOutcome =
            throw UnsupportedOperationException("Not used in Sprint 6 test")
    }

    // -------------------------------------------------------------------------
    // IV-02 & IV-03: Buy Asset & DCA (Rumus 2.2.4)
    // -------------------------------------------------------------------------

    @Test
    fun `IV-02 IV-03 DCA calculation includes fee and uses HALF_UP with scale 8`() {
        // Non-terminating division: (0 + 3 * 1000 + 2) / 3 = 3002 / 3 = 1000.666666666... -> 1000.66666667
        val firstBuy = BuyInvestmentAssetUseCase.calculate(
            existingQuantity = BigDecimal.ZERO,
            existingAvgBuyPrice = BigDecimal.ZERO,
            buyQuantity = BigDecimal("3"),
            buyPrice = BigDecimal("1000"),
            fee = BigDecimal("2"),
        )
        assertEquals(0, BigDecimal("3002").compareTo(firstBuy.totalCashOutflow))
        assertEquals(0, BigDecimal("3").compareTo(firstBuy.newQuantity))
        assertEquals(8, firstBuy.newAvgBuyPrice.scale())
        assertEquals(BigDecimal("1000.66666667"), firstBuy.newAvgBuyPrice)

        // Second DCA buy: Q_old = 10, P_old = 900000, Q_buy = 5, P_buy = 1050000, F = 15000
        // Numerator = 9_000_000 + 5_250_000 + 15_000 = 14_265_000; Q_new = 15 -> 951000.00000000
        val dcaBuy = BuyInvestmentAssetUseCase.calculate(
            existingQuantity = BigDecimal("10"),
            existingAvgBuyPrice = BigDecimal("900000"),
            buyQuantity = BigDecimal("5"),
            buyPrice = BigDecimal("1050000"),
            fee = BigDecimal("15000"),
        )
        assertEquals(0, BigDecimal("5265000").compareTo(dcaBuy.totalCashOutflow))
        assertEquals(0, BigDecimal("15").compareTo(dcaBuy.newQuantity))
        assertEquals(BigDecimal("951000.00000000"), dcaBuy.newAvgBuyPrice)
    }

    @Test
    fun `IV-02 IV-03 buy existing and upsert asset updates wallet, transaction, portfolio, and log atomically`() = runTest {
        val wallet = Wallet(id = 1L, name = "Bank BCA", type = WalletType.BANK, balance = BigDecimal("20000000"))
        val repo = FakeInvestmentPortfolioRepository(
            initialWallets = listOf(wallet),
            allocatedGoals = BigDecimal("5000000"), // Spendable = 15.000.000
        )
        val buyUseCase = BuyInvestmentAssetUseCase(repo)

        // 1. Upsert pembelian pertama BTC (0.005 koin @ 1.000.000.000 + fee 10.000 = 5.010.000)
        val first = buyUseCase(
            assetType = AssetType.CRYPTO,
            symbol = "btc",
            name = "Bitcoin",
            walletId = 1L,
            quantity = BigDecimal("0.005"),
            price = BigDecimal("1000000000"),
            fee = BigDecimal("10000"),
            now = 1_760_000_000_000L,
        )
        assertEquals("BTC", first.portfolio.symbol)
        assertEquals(0, BigDecimal("5010000").compareTo(first.totalCashOutflow))
        assertEquals(0, BigDecimal("0.005").compareTo(first.portfolio.quantity))
        // avg = 5_010_000 / 0.005 = 1_002_000_000
        assertEquals(0, BigDecimal("1002000000").compareTo(first.newAvgBuyPrice))
        assertEquals(0, BigDecimal("14990000").compareTo(repo.wallets[1L]!!.balance))

        // 2. Pembelian kedua (DCA) pada posisi yang sama (0.005 koin @ 1.200.000.000 + fee 10.000 = 6.010.000)
        val second = buyUseCase(
            portfolioId = first.portfolio.id,
            walletId = 1L,
            quantity = BigDecimal("0.005"),
            price = BigDecimal("1200000000"),
            fee = BigDecimal("10000"),
            now = 1_760_086_400_000L,
        )
        assertEquals(0, BigDecimal("0.01").compareTo(second.portfolio.quantity))
        // avg = (5_010_000 + 6_010_000) / 0.01 = 1_102_000_000
        assertEquals(0, BigDecimal("1102000000").compareTo(second.newAvgBuyPrice))
        assertEquals(0, BigDecimal("8980000").compareTo(repo.wallets[1L]!!.balance))

        assertEquals(2, repo.transactions.size)
        assertTrue(repo.transactions.all { it.type == TransactionType.INVESTMENT_BUY })

        val logs = repo.getInvestmentLogs(first.portfolio.id)
        assertEquals(2, logs.size)
        assertEquals(second.transactionId, logs.first().transactionId)
        assertEquals(InvestmentLogType.BUY, logs.first().type)
        assertNull(logs.first().realizedPl)
    }

    @Test
    fun `IV-02 rejects buy when total cash outflow exceeds Spendable or inputs are invalid`() = runTest {
        val wallet = Wallet(id = 1L, name = "Bank", type = WalletType.BANK, balance = BigDecimal("10000000"))
        val repo = FakeInvestmentPortfolioRepository(
            initialWallets = listOf(wallet),
            allocatedGoals = BigDecimal("7000000"), // Spendable = 3.000.000
        )
        val assetId = repo.seedPortfolio(
            Portfolio(assetType = AssetType.STOCK, symbol = "BBCA", name = "BCA", unit = "lot")
        )
        val buyUseCase = BuyInvestmentAssetUseCase(repo)

        // Kas keluar = 3 * 1.000.000 + 5.000 = 3.005.000 > Spendable (3.000.000)
        val exceedsSpendable = runCatching {
            buyUseCase(
                portfolioId = assetId,
                walletId = 1L,
                quantity = BigDecimal("3"),
                price = BigDecimal("1000000"),
                fee = BigDecimal("5000"),
            )
        }
        assertTrue(exceedsSpendable.exceptionOrNull() is DomainException.InvestmentExceedsSpendableException)
        // Tidak boleh ada perubahan parsial
        assertEquals(0, BigDecimal("10000000").compareTo(repo.wallets[1L]!!.balance))
        assertTrue(repo.transactions.isEmpty())

        assertTrue(
            runCatching {
                buyUseCase(portfolioId = assetId, walletId = 1L, quantity = BigDecimal.ZERO, price = BigDecimal("1000"))
            }.exceptionOrNull() is DomainException.InvalidInvestmentTransactionException
        )
        assertTrue(
            runCatching {
                buyUseCase(portfolioId = assetId, walletId = 1L, quantity = BigDecimal("1"), price = BigDecimal("-10"))
            }.exceptionOrNull() is DomainException.InvalidInvestmentTransactionException
        )
        assertTrue(
            runCatching {
                buyUseCase(portfolioId = assetId, walletId = 1L, quantity = BigDecimal("1"), price = BigDecimal("1000"), fee = BigDecimal("-1"))
            }.exceptionOrNull() is DomainException.InvalidInvestmentTransactionException
        )
    }

    // -------------------------------------------------------------------------
    // IV-04: Sell Asset & Realized P/L (Rumus 2.2.4)
    // -------------------------------------------------------------------------

    @Test
    fun `IV-04 partial sell preserves avg_buy_price and records realized P L, full sell resets avg_buy_price to zero`() = runTest {
        val wallet = Wallet(id = 1L, name = "Bank BCA", type = WalletType.BANK, balance = BigDecimal("1000000"))
        val repo = FakeInvestmentPortfolioRepository(initialWallets = listOf(wallet))
        val portfolioId = repo.seedPortfolio(
            Portfolio(
                assetType = AssetType.GOLD,
                symbol = "ANTM",
                name = "Emas Antam",
                unit = "gram",
                quantity = BigDecimal("5.0"),
                avgBuyPrice = BigDecimal("1200000"),
                lastPrice = BigDecimal("1400000"),
                lastPriceAt = 1_760_000_000_000L,
                priceSource = PriceSource.MANUAL,
            )
        )
        val sellUseCase = SellInvestmentAssetUseCase(repo)

        // 1. Jual sebagian: 2.0 gram @ 1.400.000, fee 10.000
        // Net cash inflow = 2.800.000 - 10.000 = 2.790.000
        // Realized P/L = 2.0 * (1.400.000 - 1.200.000) - 10.000 = 390.000
        val partial = sellUseCase(
            portfolioId = portfolioId,
            walletId = 1L,
            quantity = BigDecimal("2.0"),
            price = BigDecimal("1400000"),
            fee = BigDecimal("10000"),
            now = 1_760_086_400_000L,
        )
        assertEquals(0, BigDecimal("2790000").compareTo(partial.netCashInflow))
        assertEquals(0, BigDecimal("390000").compareTo(partial.realizedPl))
        assertEquals(0, BigDecimal("3.0").compareTo(partial.portfolio.quantity))
        // avg_buy_price TETAP dipertahankan saat Q_baru > 0
        assertEquals(0, BigDecimal("1200000").compareTo(partial.portfolio.avgBuyPrice))
        assertEquals(0, BigDecimal("3790000").compareTo(repo.wallets[1L]!!.balance))

        // 2. Jual habis sisa 3.0 gram @ 1.100.000, fee 5.000 (rugi)
        // Net cash inflow = 3.300.000 - 5.000 = 3.295.000
        // Realized P/L = 3.0 * (1.100.000 - 1.200.000) - 5.000 = -305.000
        val full = sellUseCase(
            portfolioId = portfolioId,
            walletId = 1L,
            quantity = BigDecimal("3.0"),
            price = BigDecimal("1100000"),
            fee = BigDecimal("5000"),
            now = 1_760_172_800_000L,
        )
        assertEquals(0, BigDecimal("3295000").compareTo(full.netCashInflow))
        assertEquals(0, BigDecimal("-305000").compareTo(full.realizedPl))
        assertEquals(0, BigDecimal.ZERO.compareTo(full.portfolio.quantity))
        // avg_buy_price DI-RESET ke BigDecimal.ZERO saat posisi terjual habis
        assertEquals(BigDecimal.ZERO, full.portfolio.avgBuyPrice)
        assertEquals(0, BigDecimal("7085000").compareTo(repo.wallets[1L]!!.balance))

        val logs = repo.getInvestmentLogs(portfolioId)
        assertEquals(2, logs.size)
        assertEquals(InvestmentLogType.SELL, logs.first().type)
        assertEquals(0, BigDecimal("-305000").compareTo(logs.first().realizedPl))
        assertEquals(2, repo.transactions.count { it.type == TransactionType.INVESTMENT_SELL })
    }

    @Test
    fun `IV-04 rejects sell exceeding owned quantity or when fee makes net proceeds non-positive`() = runTest {
        val wallet = Wallet(id = 1L, name = "Bank", type = WalletType.BANK, balance = BigDecimal("1000000"))
        val repo = FakeInvestmentPortfolioRepository(initialWallets = listOf(wallet))
        val portfolioId = repo.seedPortfolio(
            Portfolio(
                assetType = AssetType.STOCK,
                symbol = "TLKM",
                name = "Telkom Indonesia",
                unit = "lot",
                quantity = BigDecimal("5"),
                avgBuyPrice = BigDecimal("300000"),
            )
        )
        val sellUseCase = SellInvestmentAssetUseCase(repo)

        assertTrue(
            runCatching {
                sellUseCase(
                    portfolioId = portfolioId,
                    walletId = 1L,
                    quantity = BigDecimal("5.0001"),
                    price = BigDecimal("350000"),
                )
            }.exceptionOrNull() is DomainException.InsufficientPortfolioQuantityException
        )

        assertTrue(
            runCatching {
                sellUseCase(
                    portfolioId = portfolioId,
                    walletId = 1L,
                    quantity = BigDecimal("1"),
                    price = BigDecimal("1000"),
                    fee = BigDecimal("1000"), // net proceeds = 0
                )
            }.exceptionOrNull() is DomainException.InvalidInvestmentTransactionException
        )
    }

    // -------------------------------------------------------------------------
    // IV-05: Floating P/L, ROI & 4-Tier Price Fallback (Rumus 2.2.4 & Bagian 2.5)
    // -------------------------------------------------------------------------

    @Test
    fun `IV-05 resolves market price following 4-tier fallback hierarchy and stale detection`() {
        val now = 1_760_200_000_000L
        val freshTs = now - 3_600_000L // 1 jam lalu
        val staleTs = now - (25L * 3_600_000L) // 25 jam lalu (> 24 jam)

        val baseAsset = Portfolio(
            id = 1L,
            assetType = AssetType.STOCK,
            symbol = "BBCA",
            name = "Bank BCA",
            unit = "lot",
            quantity = BigDecimal("10"),
            avgBuyPrice = BigDecimal("900000"),
            lastPrice = BigDecimal("950000"),
            lastPriceAt = staleTs,
            priceSource = PriceSource.MANUAL,
        )

        // Tier 1: Live API beats everything
        val tier1 = CalculatePortfolioValuationUseCase.resolveMarketPrice(
            portfolio = baseAsset,
            liveApiQuote = MarketPriceQuote(BigDecimal("1050000"), freshTs),
            cachedApiQuote = MarketPriceQuote(BigDecimal("1000000"), staleTs),
            lastManualQuote = MarketPriceQuote(BigDecimal("950000"), staleTs),
            now = now,
        )
        assertEquals(EffectivePriceSource.LIVE_API, tier1.source)
        assertEquals(0, BigDecimal("1050000").compareTo(tier1.price))
        assertFalse(tier1.isStale)

        // Tier 2: Cached API beats manual & estimate
        val apiStoredAsset = baseAsset.copy(
            lastPrice = BigDecimal("1000000"),
            lastPriceAt = staleTs,
            priceSource = PriceSource.API,
        )
        val tier2 = CalculatePortfolioValuationUseCase.resolveMarketPrice(
            portfolio = apiStoredAsset,
            liveApiQuote = null,
            lastManualQuote = MarketPriceQuote(BigDecimal("950000"), freshTs),
            now = now,
        )
        assertEquals(EffectivePriceSource.CACHED_API, tier2.source)
        assertEquals(0, BigDecimal("1000000").compareTo(tier2.price))
        assertTrue(tier2.isStale)

        // Tier 3: Manual price beats avg_buy_price estimate
        val tier3 = CalculatePortfolioValuationUseCase.resolveMarketPrice(
            portfolio = baseAsset,
            now = now,
        )
        assertEquals(EffectivePriceSource.MANUAL, tier3.source)
        assertEquals(0, BigDecimal("950000").compareTo(tier3.price))
        assertTrue(tier3.isStale)

        // Tier 4: Estimate fallback to avg_buy_price when no price exists
        val noPriceAsset = baseAsset.copy(lastPrice = null, lastPriceAt = null)
        val tier4 = CalculatePortfolioValuationUseCase.resolveMarketPrice(
            portfolio = noPriceAsset,
            now = now,
        )
        assertEquals(EffectivePriceSource.ESTIMATE, tier4.source)
        assertEquals(0, BigDecimal("900000").compareTo(tier4.price))
        assertFalse(tier4.isStale)
    }

    @Test
    fun `IV-05 calculates Floating P L, ROI, portfolio summary, and safely handles zero quantity or avg price`() = runTest {
        val now = 1_760_200_000_000L
        val profitAsset = Portfolio(
            id = 1L,
            assetType = AssetType.STOCK,
            symbol = "BBCA",
            name = "Bank BCA",
            unit = "lot",
            quantity = BigDecimal("10"),
            avgBuyPrice = BigDecimal("800000"), // cost = 8.000.000
            lastPrice = BigDecimal("1000000"), // mkt = 10.000.000 -> P/L = +2.000.000, ROI = +25%
            lastPriceAt = now - 1_000L,
            priceSource = PriceSource.API,
        )
        val lossAsset = Portfolio(
            id = 2L,
            assetType = AssetType.CRYPTO,
            symbol = "ETH",
            name = "Ethereum",
            unit = "koin",
            quantity = BigDecimal("0.5"),
            avgBuyPrice = BigDecimal("40000000"), // cost = 20.000.000
            lastPrice = BigDecimal("36000000"), // mkt = 18.000.000 -> P/L = -2.000.000, ROI = -10%
            lastPriceAt = now - 1_000L,
            priceSource = PriceSource.MANUAL,
        )
        val emptySoldAsset = Portfolio(
            id = 3L,
            assetType = AssetType.GOLD,
            symbol = "ANTM",
            name = "Emas Antam",
            unit = "gram",
            quantity = BigDecimal.ZERO,
            avgBuyPrice = BigDecimal.ZERO,
            lastPrice = null,
            lastPriceAt = null,
            priceSource = PriceSource.MANUAL,
        )

        val repo = FakeInvestmentPortfolioRepository()
        repo.seedPortfolio(profitAsset)
        repo.seedPortfolio(lossAsset)
        repo.seedPortfolio(emptySoldAsset)

        val valuationUseCase = CalculatePortfolioValuationUseCase(repo)
        val summary = valuationUseCase.observeSummary(nowProvider = { now }).first()

        assertEquals(3, summary.assets.size)
        val bbcaVal = summary.assets.first { it.portfolio.symbol == "BBCA" }
        assertEquals(0, BigDecimal("2000000").compareTo(bbcaVal.floatingPl))
        assertEquals(0, BigDecimal("25").compareTo(bbcaVal.roiPercent))

        val ethVal = summary.assets.first { it.portfolio.symbol == "ETH" }
        assertEquals(0, BigDecimal("-2000000").compareTo(ethVal.floatingPl))
        assertEquals(0, BigDecimal("-10").compareTo(ethVal.roiPercent))

        // Division by zero guarded when quantity == 0 & avgBuyPrice == 0
        val antmVal = summary.assets.first { it.portfolio.symbol == "ANTM" }
        assertEquals(0, BigDecimal.ZERO.compareTo(antmVal.floatingPl))
        assertNull(antmVal.roiPercent)
        assertTrue(antmVal.isEstimatedPrice)

        // Summary totals: market = 28.000.000, cost = 28.000.000, floating P/L = 0, ROI = 0%
        assertEquals(0, BigDecimal("28000000").compareTo(summary.totalMarketValue))
        assertEquals(0, BigDecimal("28000000").compareTo(summary.totalCostBasis))
        assertEquals(0, BigDecimal.ZERO.compareTo(summary.totalFloatingPl))
        assertEquals(0, BigDecimal.ZERO.compareTo(summary.totalRoiPercent))
        assertTrue(summary.hasEstimatedPrice)
        assertFalse(summary.hasStalePrice)
    }
}
