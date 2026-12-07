package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AssetPriceSyncOutcome
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.MarketPriceSyncSummary
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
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

class PortfolioUseCasesTest {

    private class FakePortfolioRepository : PortfolioRepository {
        private var nextId = 1L
        private val itemsFlow = MutableStateFlow<List<Portfolio>>(emptyList())

        override fun observePortfolios(): Flow<List<Portfolio>> = itemsFlow

        override suspend fun getPortfolios(): List<Portfolio> = itemsFlow.value

        override fun observePortfolioById(id: Long): Flow<Portfolio?> =
            itemsFlow.map { list -> list.firstOrNull { it.id == id } }

        override suspend fun getPortfolioById(id: Long): Portfolio? =
            itemsFlow.value.firstOrNull { it.id == id }

        override suspend fun getPortfolioByAssetTypeAndSymbol(
            assetType: AssetType,
            symbol: String,
        ): Portfolio? = itemsFlow.value.firstOrNull {
            it.assetType == assetType && it.symbol == symbol
        }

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
            val duplicate = getPortfolioByAssetTypeAndSymbol(validated.assetType, validated.symbol)
            if (duplicate != null) {
                throw DomainException.DuplicatePortfolioAssetException()
            }
            val id = nextId++
            val saved = validated.copy(id = id)
            itemsFlow.value = (itemsFlow.value + saved).sortedWith(compareBy({ it.assetType.name }, { it.symbol }, { it.id }))
            return id
        }

        override suspend fun updateManualAssetPriceAtomically(
            portfolioId: Long,
            newPrice: BigDecimal,
            updatedAt: Long,
        ): Portfolio {
            UpdateManualAssetPriceUseCase.validate(portfolioId, newPrice)
            val existing = getPortfolioById(portfolioId)
                ?: throw DomainException.PortfolioAssetNotFoundException()
            val updated = existing.copy(
                lastPrice = newPrice,
                lastPriceAt = updatedAt,
                priceSource = PriceSource.MANUAL,
            )
            itemsFlow.value = itemsFlow.value.map { if (it.id == portfolioId) updated else it }
            return updated
        }

        override suspend fun buyAssetAtomically(request: BuyInvestmentAssetRequest): BuyAssetResult =
            throw UnsupportedOperationException("Not used in Sprint 5 test")

        override suspend fun sellAssetAtomically(request: SellInvestmentAssetRequest): SellAssetResult =
            throw UnsupportedOperationException("Not used in Sprint 5 test")

        override suspend fun syncMarketPrices(now: Long): MarketPriceSyncSummary =
            MarketPriceSyncSummary(syncedAtMillis = now)

        override suspend fun syncAssetMarketPrice(portfolioId: Long, now: Long): AssetPriceSyncOutcome =
            throw UnsupportedOperationException("Not used in Sprint 5 test")

        override fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>> =
            MutableStateFlow(emptyList())

        override suspend fun getInvestmentLogs(portfolioId: Long): List<InvestmentLog> =
            emptyList()

        fun seedApiPricedAsset(asset: Portfolio): Long {
            val id = nextId++
            itemsFlow.value = itemsFlow.value + asset.copy(id = id)
            return id
        }
    }

    @Test
    fun `IV-01 add asset supports decimal BigDecimal quantity and default unit per asset type`() = runTest {
        val repo = FakePortfolioRepository()
        val addUseCase = AddPortfolioAssetUseCase(repo)
        val observeUseCase = ObservePortfolioAssetsUseCase(repo)

        val btcId = addUseCase(
            assetType = AssetType.CRYPTO,
            symbol = " btc ",
            name = " Bitcoin ",
            quantity = BigDecimal("0.00254321"),
            avgBuyPrice = BigDecimal("1400000000"),
            initialManualPrice = BigDecimal("1500000000"),
            now = 1_760_000_000_000L,
        )
        val goldId = addUseCase(
            assetType = AssetType.GOLD,
            symbol = "antm",
            name = "Emas Antam",
            quantity = BigDecimal("1.5"),
            avgBuyPrice = BigDecimal("1350000"),
            now = 1_760_000_000_000L,
        )

        val list = observeUseCase().first()
        assertEquals(2, list.size)

        val btc = repo.getPortfolioById(btcId)!!
        assertEquals("BTC", btc.symbol)
        assertEquals("Bitcoin", btc.name)
        assertEquals("koin", btc.unit)
        assertEquals(BigDecimal("0.00254321"), btc.quantity)
        assertEquals(BigDecimal("1500000000"), btc.lastPrice)
        assertEquals(1_760_000_000_000L, btc.lastPriceAt)
        assertEquals(PriceSource.MANUAL, btc.priceSource)
        assertFalse(btc.isEstimatedPrice)

        val gold = repo.getPortfolioById(goldId)!!
        assertEquals("ANTM", gold.symbol)
        assertEquals("gram", gold.unit)
        assertEquals(BigDecimal("1.5"), gold.quantity)
        assertNull(gold.lastPrice)
        assertNull(gold.lastPriceAt)
        assertTrue(gold.isEstimatedPrice)
        assertEquals(0, BigDecimal("2025000").compareTo(gold.marketValue))
    }

    @Test
    fun `IV-01 allows same symbol across different asset types but rejects duplicate same asset type and symbol`() = runTest {
        val repo = FakePortfolioRepository()
        val addUseCase = AddPortfolioAssetUseCase(repo)

        addUseCase(assetType = AssetType.STOCK, symbol = "ANTM", name = "Aneka Tambang Tbk")
        addUseCase(assetType = AssetType.GOLD, symbol = "ANTM", name = "Emas Batangan Antam")

        assertEquals(2, repo.getPortfolios().size)

        val result = runCatching {
            addUseCase(assetType = AssetType.STOCK, symbol = "antm", name = "Duplikat Saham Antam")
        }
        assertTrue(result.exceptionOrNull() is DomainException.DuplicatePortfolioAssetException)
    }

    @Test
    fun `IV-01 validates blank symbol, blank name, negative quantity, negative avg price, and non-positive manual price`() = runTest {
        val repo = FakePortfolioRepository()
        val addUseCase = AddPortfolioAssetUseCase(repo)

        assertTrue(
            runCatching {
                addUseCase(assetType = AssetType.STOCK, symbol = "   ", name = "Bank BCA")
            }.exceptionOrNull() is DomainException.InvalidPortfolioAssetException
        )
        assertTrue(
            runCatching {
                addUseCase(assetType = AssetType.STOCK, symbol = "BBCA", name = "   ")
            }.exceptionOrNull() is DomainException.InvalidPortfolioAssetException
        )
        assertTrue(
            runCatching {
                addUseCase(
                    assetType = AssetType.MUTUAL_FUND,
                    symbol = "RDPU",
                    name = "Reksadana Pasar Uang",
                    quantity = BigDecimal("-0.1"),
                )
            }.exceptionOrNull() is DomainException.InvalidPortfolioAssetException
        )
        assertTrue(
            runCatching {
                addUseCase(
                    assetType = AssetType.MUTUAL_FUND,
                    symbol = "RDPU",
                    name = "Reksadana Pasar Uang",
                    avgBuyPrice = BigDecimal("-100"),
                )
            }.exceptionOrNull() is DomainException.InvalidPortfolioAssetException
        )
        assertTrue(
            runCatching {
                addUseCase(
                    assetType = AssetType.STOCK,
                    symbol = "BBCA",
                    name = "Bank BCA",
                    initialManualPrice = BigDecimal.ZERO,
                )
            }.exceptionOrNull() is DomainException.InvalidAssetPriceException
        )
    }

    @Test
    fun `IV-06 update manual asset price sets last_price, last_price_at, and marks price_source as MANUAL`() = runTest {
        val repo = FakePortfolioRepository()
        val updatePriceUseCase = UpdateManualAssetPriceUseCase(repo)

        val apiAssetId = repo.seedApiPricedAsset(
            Portfolio(
                assetType = AssetType.STOCK,
                symbol = "BBCA",
                name = "Bank Central Asia Tbk",
                unit = "lot",
                quantity = BigDecimal("10"),
                avgBuyPrice = BigDecimal("950000"),
                lastPrice = BigDecimal("980000"),
                lastPriceAt = 1_760_000_000_000L,
                priceSource = PriceSource.API,
            )
        )

        val updatedAt = 1_760_086_400_000L
        val updated = updatePriceUseCase(
            portfolioId = apiAssetId,
            newPrice = BigDecimal("1025000.50"),
            now = updatedAt,
        )

        assertEquals(BigDecimal("1025000.50"), updated.lastPrice)
        assertEquals(updatedAt, updated.lastPriceAt)
        assertEquals(PriceSource.MANUAL, updated.priceSource)

        val stored = repo.getPortfolioById(apiAssetId)!!
        assertEquals(BigDecimal("1025000.50"), stored.lastPrice)
        assertEquals(updatedAt, stored.lastPriceAt)
        assertEquals(PriceSource.MANUAL, stored.priceSource)
    }

    @Test
    fun `IV-06 rejects non-positive price and unknown portfolio id`() = runTest {
        val repo = FakePortfolioRepository()
        val updatePriceUseCase = UpdateManualAssetPriceUseCase(repo)

        assertTrue(
            runCatching {
                updatePriceUseCase(portfolioId = 1L, newPrice = BigDecimal.ZERO)
            }.exceptionOrNull() is DomainException.InvalidAssetPriceException
        )
        assertTrue(
            runCatching {
                updatePriceUseCase(portfolioId = 1L, newPrice = BigDecimal("-500"))
            }.exceptionOrNull() is DomainException.InvalidAssetPriceException
        )
        assertTrue(
            runCatching {
                updatePriceUseCase(portfolioId = 0L, newPrice = BigDecimal("10000"))
            }.exceptionOrNull() is DomainException.PortfolioAssetNotFoundException
        )
        assertTrue(
            runCatching {
                updatePriceUseCase(portfolioId = 999L, newPrice = BigDecimal("10000"))
            }.exceptionOrNull() is DomainException.PortfolioAssetNotFoundException
        )
    }
}
