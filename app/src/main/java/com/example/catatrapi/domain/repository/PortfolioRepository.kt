package com.example.catatrapi.domain.repository

import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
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

    /**
     * IV-02 & IV-03: Membeli aset investasi (Asset Conversion + DCA) secara atomik dalam satu transaksi Room.
     */
    suspend fun buyAssetAtomically(request: BuyInvestmentAssetRequest): BuyAssetResult

    /**
     * IV-04: Menjual aset investasi beserta pencatatan Realized P/L secara atomik dalam satu transaksi Room.
     */
    suspend fun sellAssetAtomically(request: SellInvestmentAssetRequest): SellAssetResult

    fun observeInvestmentLogs(portfolioId: Long): Flow<List<InvestmentLog>>
    suspend fun getInvestmentLogs(portfolioId: Long): List<InvestmentLog>
}
