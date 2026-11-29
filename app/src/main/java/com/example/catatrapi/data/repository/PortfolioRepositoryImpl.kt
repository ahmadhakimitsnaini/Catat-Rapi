package com.example.catatrapi.data.repository

import androidx.room.withTransaction
import com.example.catatrapi.data.local.dao.PortfolioDao
import com.example.catatrapi.data.local.db.CatatRapiDatabase
import com.example.catatrapi.data.mapper.toDomain
import com.example.catatrapi.data.mapper.toEntity
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.repository.PortfolioRepository
import com.example.catatrapi.domain.usecase.AddPortfolioAssetUseCase
import com.example.catatrapi.domain.usecase.UpdateManualAssetPriceUseCase
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class PortfolioRepositoryImpl @Inject constructor(
    private val database: CatatRapiDatabase,
    private val portfolioDao: PortfolioDao,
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

    override fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>> =
        portfolioDao.observeLogsByPortfolioId(portfolioId).map { list -> list.map { it.toDomain() } }
}
