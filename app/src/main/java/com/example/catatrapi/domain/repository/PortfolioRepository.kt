package com.example.catatrapi.domain.repository

import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.Portfolio
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow

interface PortfolioRepository {
    fun observePortfolios(): Flow<List<Portfolio>>
    suspend fun getPortfolios(): List<Portfolio>
    fun observePortfolioById(id: Long): Flow<Portfolio?>
    suspend fun getPortfolioById(id: Long): Portfolio?
    suspend fun getPortfolioByAssetTypeAndSymbol(assetType: AssetType, symbol: String): Portfolio?

    /**
     * IV-01: Menambahkan posisi aset portofolio baru secara atomik dengan validasi keunikan
     * `(asset_type, symbol)` dan dukungan kuantitas desimal `BigDecimal`.
     */
    suspend fun addPortfolioAssetAtomically(portfolio: Portfolio): Long

    /**
     * IV-06: Memperbarui harga pasar aset secara manual (`last_price`, `last_price_at`,
     * dan `price_source = PriceSource.MANUAL`) secara atomik.
     */
    suspend fun updateManualAssetPriceAtomically(
        portfolioId: Long,
        newPrice: BigDecimal,
        updatedAt: Long,
    ): Portfolio

    fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>>
}
