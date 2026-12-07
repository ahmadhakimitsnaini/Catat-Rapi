package com.example.catatrapi.data.repository

import androidx.room.withTransaction
import com.example.catatrapi.data.local.dao.PortfolioDao
import com.example.catatrapi.data.local.dao.TransactionDao
import com.example.catatrapi.data.local.dao.WalletDao
import com.example.catatrapi.data.local.db.CatatRapiDatabase
import com.example.catatrapi.data.local.entity.InvestmentLogEntity
import com.example.catatrapi.data.local.entity.PortfolioEntity
import com.example.catatrapi.data.local.entity.TransactionEntity
import com.example.catatrapi.data.mapper.toDomain
import com.example.catatrapi.data.mapper.toEntity
import com.example.catatrapi.data.remote.api.MarketPriceFetchRequest
import com.example.catatrapi.data.remote.api.MarketPriceFetchResult
import com.example.catatrapi.data.remote.api.MarketPriceRemoteDataSource
import com.example.catatrapi.data.remote.api.NoOpMarketPriceRemoteDataSource
import com.example.catatrapi.domain.model.AssetPriceSyncOutcome
import com.example.catatrapi.domain.model.AssetSyncStatus
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyAssetTarget
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.InvestmentLogType
import com.example.catatrapi.domain.model.MarketPriceSyncSummary
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.FinancialAllocationProvider
import com.example.catatrapi.domain.repository.PortfolioRepository
import com.example.catatrapi.domain.usecase.AddPortfolioAssetUseCase
import com.example.catatrapi.domain.usecase.BuyInvestmentAssetUseCase
import com.example.catatrapi.domain.usecase.CalculateSpendableBalanceUseCase
import com.example.catatrapi.domain.usecase.SellInvestmentAssetUseCase
import com.example.catatrapi.domain.usecase.UpdateManualAssetPriceUseCase
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class PortfolioRepositoryImpl @Inject constructor(
    private val database: CatatRapiDatabase,
    private val portfolioDao: PortfolioDao,
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
    private val allocationProvider: FinancialAllocationProvider,
    private val marketPriceRemoteDataSource: MarketPriceRemoteDataSource = NoOpMarketPriceRemoteDataSource,
) : PortfolioRepository {

    override fun observePortfolios(): Flow<List<Portfolio>> =
        portfolioDao.observeAllPortfolios().map { list -> list.map { it.toDomain() } }

    override suspend fun getPortfolios(): List<Portfolio> =
        portfolioDao.getAllPortfolios().map { it.toDomain() }

    override fun observePortfolioById(id: Long): Flow<Portfolio?> =
        portfolioDao.observePortfolioById(id).map { it?.toDomain() }

    override suspend fun getPortfolioById(id: Long): Portfolio? =
        portfolioDao.getPortfolioById(id)?.toDomain()

    override suspend fun getPortfolioByAssetTypeAndSymbol(
        assetType: AssetType,
        symbol: String,
    ): Portfolio? = portfolioDao.getPortfolioByAssetTypeAndSymbol(assetType, symbol)?.toDomain()

    override suspend fun addPortfolioAssetAtomically(portfolio: Portfolio): Long {
        return database.withTransaction {
            val validated = AddPortfolioAssetUseCase.validateAndBuild(
                assetType = portfolio.assetType,
                symbol = portfolio.symbol,
                name = portfolio.name,
                unit = portfolio.unit,
                quantity = portfolio.quantity,
                avgBuyPrice = portfolio.avgBuyPrice,
                initialManualPrice = portfolio.lastPrice,
                now = portfolio.lastPriceAt ?: System.currentTimeMillis(),
            )
            val existing = portfolioDao.getPortfolioByAssetTypeAndSymbol(
                assetType = validated.assetType,
                symbol = validated.symbol,
            )
            if (existing != null) {
                throw DomainException.DuplicatePortfolioAssetException(
                    "Aset ${validated.symbol} (${validated.assetType.label}) sudah terdaftar di portofolio."
                )
            }
            portfolioDao.insertPortfolio(validated.toEntity())
        }
    }

    override suspend fun updateManualAssetPriceAtomically(
        portfolioId: Long,
        newPrice: BigDecimal,
        updatedAt: Long,
    ): Portfolio {
        return database.withTransaction {
            UpdateManualAssetPriceUseCase.validate(portfolioId = portfolioId, newPrice = newPrice)
            val existing = portfolioDao.getPortfolioById(portfolioId)
                ?: throw DomainException.PortfolioAssetNotFoundException()

            val updatedRows = portfolioDao.updatePrice(
                portfolioId = portfolioId,
                lastPrice = newPrice,
                lastPriceAt = updatedAt,
                priceSource = PriceSource.MANUAL,
            )
            if (updatedRows == 0) {
                throw DomainException.PortfolioAssetNotFoundException()
            }

            existing.copy(
                lastPrice = newPrice,
                lastPriceAt = updatedAt,
                priceSource = PriceSource.MANUAL,
            ).toDomain()
        }
    }

    override suspend fun buyAssetAtomically(request: BuyInvestmentAssetRequest): BuyAssetResult {
        return database.withTransaction {
            BuyInvestmentAssetUseCase.validateRequest(request)

            val wallet = walletDao.getById(request.walletId)
                ?: throw DomainException.InvalidInvestmentTransactionException("Dompet sumber tidak ditemukan.")
            if (wallet.isArchived) {
                throw DomainException.InvalidInvestmentTransactionException(
                    "Dompet yang diarsipkan tidak dapat digunakan untuk membeli aset."
                )
            }

            val existingEntity: PortfolioEntity?
            val normalizedNewPortfolio: Portfolio?
            when (val target = request.target) {
                is BuyAssetTarget.Existing -> {
                    existingEntity = portfolioDao.getPortfolioById(target.portfolioId)
                        ?: throw DomainException.PortfolioAssetNotFoundException()
                    normalizedNewPortfolio = null
                }
                is BuyAssetTarget.Upsert -> {
                    val candidate = AddPortfolioAssetUseCase.validateAndBuild(
                        assetType = target.assetType,
                        symbol = target.symbol,
                        name = target.name,
                        unit = target.unit,
                    )
                    existingEntity = portfolioDao.getPortfolioByAssetTypeAndSymbol(
                        assetType = candidate.assetType,
                        symbol = candidate.symbol,
                    )
                    normalizedNewPortfolio = candidate
                }
            }

            val calc = BuyInvestmentAssetUseCase.calculate(
                existingQuantity = existingEntity?.quantity ?: BigDecimal.ZERO,
                existingAvgBuyPrice = existingEntity?.avgBuyPrice ?: BigDecimal.ZERO,
                buyQuantity = request.quantity,
                buyPrice = request.price,
                fee = request.fee,
            )

            // Validasi Spendable = W - G - B_min di dalam transaksi agar konsisten terhadap operasi paralel.
            val spendable = computeCurrentSpendableInTransaction()
            if (calc.totalCashOutflow > spendable) {
                throw DomainException.InvestmentExceedsSpendableException()
            }
            if (calc.totalCashOutflow > wallet.balance) {
                throw DomainException.InsufficientBalanceException(
                    "Saldo dompet sumber tidak mencukupi untuk pembelian aset ini."
                )
            }

            val symbol = existingEntity?.symbol ?: normalizedNewPortfolio!!.symbol
            val unit = existingEntity?.unit ?: normalizedNewPortfolio!!.unit
            val txNote = buildTradeNote(
                action = "Beli",
                symbol = symbol,
                quantity = request.quantity,
                unit = unit,
            )

            // 1. Insert Transactions (INVESTMENT_BUY)
            val txId = transactionDao.insert(
                TransactionEntity(
                    walletId = wallet.id,
                    toWalletId = null,
                    type = TransactionType.INVESTMENT_BUY,
                    amount = calc.totalCashOutflow,
                    fee = request.fee,
                    category = null,
                    note = txNote,
                    occurredAt = request.now,
                    createdAt = request.now,
                )
            )

            // 2. Kurangi Wallets.balance sebesar Kas keluar
            walletDao.updateBalance(wallet.id, wallet.balance.subtract(calc.totalCashOutflow))

            // 3. Upsert Portfolios dengan quantity & avg_buy_price (DCA) baru
            val updatedPortfolio: Portfolio = if (existingEntity != null) {
                val updatedRows = portfolioDao.updatePosition(
                    portfolioId = existingEntity.id,
                    quantity = calc.newQuantity,
                    avgBuyPrice = calc.newAvgBuyPrice,
                )
                if (updatedRows == 0) {
                    throw DomainException.PortfolioAssetNotFoundException()
                }
                existingEntity.copy(
                    quantity = calc.newQuantity,
                    avgBuyPrice = calc.newAvgBuyPrice,
                ).toDomain()
            } else {
                val newAsset = normalizedNewPortfolio!!.copy(
                    quantity = calc.newQuantity,
                    avgBuyPrice = calc.newAvgBuyPrice,
                )
                val insertedPortfolioId = portfolioDao.insertPortfolio(newAsset.toEntity())
                newAsset.copy(id = insertedPortfolioId)
            }

            // 4. Insert InvestmentLogs (BUY) terhubung 1:1 dengan Transactions.id
            val logId = portfolioDao.insertInvestmentLog(
                InvestmentLogEntity(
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
            )

            BuyAssetResult(
                portfolio = updatedPortfolio,
                transactionId = txId,
                investmentLogId = logId,
                totalCashOutflow = calc.totalCashOutflow,
                newAvgBuyPrice = calc.newAvgBuyPrice,
            )
        }
    }

    override suspend fun sellAssetAtomically(request: SellInvestmentAssetRequest): SellAssetResult {
        return database.withTransaction {
            SellInvestmentAssetUseCase.validateRequest(request)

            val existingEntity = portfolioDao.getPortfolioById(request.portfolioId)
                ?: throw DomainException.PortfolioAssetNotFoundException()

            val wallet = walletDao.getById(request.walletId)
                ?: throw DomainException.InvalidInvestmentTransactionException("Dompet tujuan kas tidak ditemukan.")
            if (wallet.isArchived) {
                throw DomainException.InvalidInvestmentTransactionException(
                    "Dompet yang diarsipkan tidak dapat menerima hasil penjualan aset."
                )
            }

            val calc = SellInvestmentAssetUseCase.calculate(
                ownedQuantity = existingEntity.quantity,
                avgBuyPrice = existingEntity.avgBuyPrice,
                sellQuantity = request.quantity,
                sellPrice = request.price,
                fee = request.fee,
            )

            val txNote = buildTradeNote(
                action = "Jual",
                symbol = existingEntity.symbol,
                quantity = request.quantity,
                unit = existingEntity.unit,
            )

            // 1. Insert Transactions (INVESTMENT_SELL) sebesar hasil bersih ke dompet
            val txId = transactionDao.insert(
                TransactionEntity(
                    walletId = wallet.id,
                    toWalletId = null,
                    type = TransactionType.INVESTMENT_SELL,
                    amount = calc.netCashInflow,
                    fee = request.fee,
                    category = null,
                    note = txNote,
                    occurredAt = request.now,
                    createdAt = request.now,
                )
            )

            // 2. Tambah Wallets.balance sebesar hasil bersih
            walletDao.updateBalance(wallet.id, wallet.balance.add(calc.netCashInflow))

            // 3. Kurangi Portfolios.quantity (pertahankan avg_buy_price bila Q_baru > 0, reset ke 0 bila habis)
            val updatedRows = portfolioDao.updatePosition(
                portfolioId = existingEntity.id,
                quantity = calc.remainingQuantity,
                avgBuyPrice = calc.newAvgBuyPrice,
            )
            if (updatedRows == 0) {
                throw DomainException.PortfolioAssetNotFoundException()
            }

            // 4. Insert InvestmentLogs (SELL) beserta realized_pl
            val logId = portfolioDao.insertInvestmentLog(
                InvestmentLogEntity(
                    portfolioId = existingEntity.id,
                    walletId = wallet.id,
                    transactionId = txId,
                    type = InvestmentLogType.SELL,
                    quantity = request.quantity,
                    price = request.price,
                    fee = request.fee,
                    realizedPl = calc.realizedPl,
                    createdAt = request.now,
                )
            )

            SellAssetResult(
                portfolio = existingEntity.copy(
                    quantity = calc.remainingQuantity,
                    avgBuyPrice = calc.newAvgBuyPrice,
                ).toDomain(),
                transactionId = txId,
                investmentLogId = logId,
                netCashInflow = calc.netCashInflow,
                realizedPl = calc.realizedPl,
            )
        }
    }

    override suspend fun syncMarketPrices(now: Long): MarketPriceSyncSummary {
        val entities = portfolioDao.getAllPortfolios()
        if (entities.isEmpty()) {
            return MarketPriceSyncSummary(syncedAtMillis = now)
        }

        // NFR-S6 & NFR-S7: Hanya kirim tipe aset, simbol, dan satuan — tanpa data keuangan pribadi.
        val requests = entities.map { entity ->
            MarketPriceFetchRequest(
                portfolioId = entity.id,
                assetType = entity.assetType,
                symbol = entity.symbol,
                unit = entity.unit,
            )
        }

        val fetchResults = runCatching {
            marketPriceRemoteDataSource.fetchPrices(requests = requests, nowMillis = now)
        }.getOrElse { err ->
            val reason = err.message ?: "Koneksi gagal saat menyinkronkan harga pasar."
            val failedOutcomes = entities.map { entity ->
                AssetPriceSyncOutcome(
                    portfolioId = entity.id,
                    symbol = entity.symbol,
                    status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                    message = reason,
                )
            }
            return MarketPriceSyncSummary(
                totalRequested = entities.size,
                updatedCount = 0,
                skippedCount = 0,
                failedCount = failedOutcomes.size,
                outcomes = failedOutcomes,
                syncedAtMillis = now,
            )
        }

        val outcomes = persistSuccessfulApiPrices(
            entities = entities,
            fetchResults = fetchResults,
        )

        return MarketPriceSyncSummary(
            totalRequested = entities.size,
            updatedCount = outcomes.count { it.status == AssetSyncStatus.UPDATED },
            skippedCount = outcomes.count { it.status == AssetSyncStatus.SKIPPED_UNSUPPORTED },
            failedCount = outcomes.count { it.status == AssetSyncStatus.FAILED_PRESERVED_CACHE },
            outcomes = outcomes,
            syncedAtMillis = now,
        )
    }

    override suspend fun syncAssetMarketPrice(
        portfolioId: Long,
        now: Long,
    ): AssetPriceSyncOutcome {
        val entity = portfolioDao.getPortfolioById(portfolioId)
            ?: throw DomainException.PortfolioAssetNotFoundException()

        val request = MarketPriceFetchRequest(
            portfolioId = entity.id,
            assetType = entity.assetType,
            symbol = entity.symbol,
            unit = entity.unit,
        )

        val fetchResults = runCatching {
            marketPriceRemoteDataSource.fetchPrices(requests = listOf(request), nowMillis = now)
        }.getOrElse { err ->
            return AssetPriceSyncOutcome(
                portfolioId = entity.id,
                symbol = entity.symbol,
                status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                message = err.message ?: "Koneksi gagal saat menyinkronkan harga ${entity.symbol}.",
            )
        }

        return persistSuccessfulApiPrices(
            entities = listOf(entity),
            fetchResults = fetchResults,
        ).first()
    }

    /**
     * Menyimpan hanya harga API valid (`price > 0`) ke Room dalam satu transaksi.
     * Aset yang gagal/tidak didukung sengaja TIDAK disentuh agar harga terakhir di Room tetap utuh (Bagian 2.5 PRD).
     */
    private suspend fun persistSuccessfulApiPrices(
        entities: List<PortfolioEntity>,
        fetchResults: Map<Long, MarketPriceFetchResult>,
    ): List<AssetPriceSyncOutcome> {
        val validSuccesses = LinkedHashMap<Long, MarketPriceFetchResult.Success>()
        val outcomes = ArrayList<AssetPriceSyncOutcome>(entities.size)

        for (entity in entities) {
            when (val result = fetchResults[entity.id]) {
                is MarketPriceFetchResult.Success -> {
                    if (result.priceIdr.signum() > 0) {
                        validSuccesses[entity.id] = result
                        outcomes.add(
                            AssetPriceSyncOutcome(
                                portfolioId = entity.id,
                                symbol = entity.symbol,
                                status = AssetSyncStatus.UPDATED,
                                updatedPrice = result.priceIdr,
                                updatedAt = result.fetchedAtMillis,
                                providerName = result.providerName,
                            )
                        )
                    } else {
                        outcomes.add(
                            AssetPriceSyncOutcome(
                                portfolioId = entity.id,
                                symbol = entity.symbol,
                                status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                                message = "Harga API tidak valid (<= 0); harga tersimpan dipertahankan.",
                            )
                        )
                    }
                }
                is MarketPriceFetchResult.Unsupported -> {
                    outcomes.add(
                        AssetPriceSyncOutcome(
                            portfolioId = entity.id,
                            symbol = entity.symbol,
                            status = AssetSyncStatus.SKIPPED_UNSUPPORTED,
                            message = result.reason,
                        )
                    )
                }
                is MarketPriceFetchResult.Failure -> {
                    outcomes.add(
                        AssetPriceSyncOutcome(
                            portfolioId = entity.id,
                            symbol = entity.symbol,
                            status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                            message = result.reason,
                        )
                    )
                }
                null -> {
                    outcomes.add(
                        AssetPriceSyncOutcome(
                            portfolioId = entity.id,
                            symbol = entity.symbol,
                            status = AssetSyncStatus.FAILED_PRESERVED_CACHE,
                            message = "Tidak ada respons harga untuk ${entity.symbol}; harga tersimpan dipertahankan.",
                        )
                    )
                }
            }
        }

        if (validSuccesses.isNotEmpty()) {
            database.withTransaction {
                for ((portfolioId, success) in validSuccesses) {
                    portfolioDao.updatePrice(
                        portfolioId = portfolioId,
                        lastPrice = success.priceIdr,
                        lastPriceAt = success.fetchedAtMillis,
                        priceSource = PriceSource.API,
                    )
                }
            }
        }

        return outcomes
    }

    override fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>> =
        portfolioDao.observeLogsByPortfolioId(portfolioId).map { list -> list.map { it.toDomain() } }

    override suspend fun getInvestmentLogs(portfolioId: Long): List<InvestmentLog> =
        portfolioDao.getLogsByPortfolioId(portfolioId).map { it.toDomain() }

    private suspend fun computeCurrentSpendableInTransaction(): BigDecimal {
        val totalWalletBalance = walletDao.getActiveWallets()
            .fold(BigDecimal.ZERO) { acc, w -> acc + w.balance }
        val allocatedGoals = allocationProvider.getTotalAllocatedGoals()
        val minimumBuffer = allocationProvider.observeMinimumBuffer().first()
        return CalculateSpendableBalanceUseCase
            .calculate(totalWalletBalance, allocatedGoals, minimumBuffer)
            .spendableAmount
    }

    private fun buildTradeNote(
        action: String,
        symbol: String,
        quantity: BigDecimal,
        unit: String,
    ): String {
        val normalizedQty = if (quantity.signum() == 0) "0" else quantity.stripTrailingZeros().toPlainString()
        return "$action $normalizedQty $unit $symbol"
    }
}
