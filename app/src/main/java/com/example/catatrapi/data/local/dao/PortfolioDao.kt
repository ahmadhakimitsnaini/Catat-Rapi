package com.example.catatrapi.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.catatrapi.data.local.entity.InvestmentLogEntity
import com.example.catatrapi.data.local.entity.PortfolioEntity
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.PriceSource
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

@Dao
interface PortfolioDao {

    @Insert
    suspend fun insertPortfolio(portfolio: PortfolioEntity): Long

    @Update
    suspend fun updatePortfolio(portfolio: PortfolioEntity)

    @Query(
        """
        UPDATE portfolios
        SET quantity = :quantity,
            avg_buy_price = :avgBuyPrice
        WHERE id = :portfolioId
        """
    )
    suspend fun updatePosition(
        portfolioId: Long,
        quantity: BigDecimal,
        avgBuyPrice: BigDecimal,
    ): Int

    @Query(
        """
        UPDATE portfolios
        SET last_price = :lastPrice,
            last_price_at = :lastPriceAt,
            price_source = :priceSource
        WHERE id = :portfolioId
        """
    )
    suspend fun updatePrice(
        portfolioId: Long,
        lastPrice: BigDecimal,
        lastPriceAt: Long,
        priceSource: PriceSource,
    ): Int

    @Query("SELECT * FROM portfolios WHERE id = :id")
    suspend fun getPortfolioById(id: Long): PortfolioEntity?

    @Query("SELECT * FROM portfolios WHERE id = :id")
    fun observePortfolioById(id: Long): Flow<PortfolioEntity?>

    @Query("SELECT * FROM portfolios WHERE asset_type = :assetType AND symbol = :symbol LIMIT 1")
    suspend fun getPortfolioByAssetTypeAndSymbol(
        assetType: AssetType,
        symbol: String,
    ): PortfolioEntity?

    @Query("SELECT * FROM portfolios ORDER BY asset_type ASC, symbol ASC, id ASC")
    suspend fun getAllPortfolios(): List<PortfolioEntity>

    @Query("SELECT * FROM portfolios ORDER BY asset_type ASC, symbol ASC, id ASC")
    fun observeAllPortfolios(): Flow<List<PortfolioEntity>>

    @Insert
    suspend fun insertInvestmentLog(log: InvestmentLogEntity): Long

    @Query("SELECT * FROM investment_logs WHERE portfolio_id = :portfolioId ORDER BY created_at DESC, id DESC")
    suspend fun getLogsByPortfolioId(portfolioId: Long): List<InvestmentLogEntity>

    @Query("SELECT * FROM investment_logs WHERE portfolio_id = :portfolioId ORDER BY created_at DESC, id DESC")
    fun observeLogsByPortfolioId(portfolioId: Long): Flow<List<InvestmentLogEntity>>
}
