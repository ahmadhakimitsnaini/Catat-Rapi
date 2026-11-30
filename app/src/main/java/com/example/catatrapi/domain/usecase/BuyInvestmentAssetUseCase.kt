package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.BuyAssetCalculation
import com.example.catatrapi.domain.model.BuyAssetResult
import com.example.catatrapi.domain.model.BuyAssetTarget
import com.example.catatrapi.domain.model.BuyInvestmentAssetRequest
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

/**
 * IV-02 & IV-03 (Rumus 2.2.4 — Beli Aset & Dollar Cost Averaging):
 * - Kas keluar = Q_beli * P_beli + F
 * - Validasi di dalam transaksi Room: Kas keluar <= Spendable
 * - Average Buy Price baru:
 *   P_avg_baru = (Q_lama * P_avg_lama + Q_beli * P_beli + F) / (Q_lama + Q_beli)
 *   menggunakan RoundingMode.HALF_UP dengan skala minimal 8 digit desimal.
 * - Eksekusi atomik: Insert Transactions(INVESTMENT_BUY) -> kurangi Wallets.balance
 *   -> upsert Portfolios -> insert InvestmentLogs.
 */
class BuyInvestmentAssetUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
) {

    suspend operator fun invoke(
        portfolioId: Long,
        walletId: Long,
        quantity: BigDecimal,
        price: BigDecimal,
        fee: BigDecimal = BigDecimal.ZERO,
        now: Long = System.currentTimeMillis(),
    ): BuyAssetResult {
        val request = BuyInvestmentAssetRequest(
            target = BuyAssetTarget.Existing(portfolioId),
            walletId = walletId,
            quantity = quantity,
            price = price,
            fee = fee,
            now = now,
        )
        validateRequest(request)
        return portfolioRepository.buyAssetAtomically(request)
    }

    suspend operator fun invoke(
        assetType: AssetType,
        symbol: String,
        name: String,
        unit: String? = null,
        walletId: Long,
        quantity: BigDecimal,
        price: BigDecimal,
        fee: BigDecimal = BigDecimal.ZERO,
        now: Long = System.currentTimeMillis(),
    ): BuyAssetResult {
        val request = BuyInvestmentAssetRequest(
            target = BuyAssetTarget.Upsert(
                assetType = assetType,
                symbol = symbol,
                name = name,
                unit = unit,
            ),
            walletId = walletId,
            quantity = quantity,
            price = price,
            fee = fee,
            now = now,
        )
        validateRequest(request)
        return portfolioRepository.buyAssetAtomically(request)
    }

    companion object {
        const val AVG_PRICE_SCALE = 8

        fun validateRequest(request: BuyInvestmentAssetRequest) {
            if (request.walletId <= 0L) {
                throw DomainException.InvalidInvestmentTransactionException("Dompet sumber wajib dipilih.")
            }
            when (val target = request.target) {
                is BuyAssetTarget.Existing -> {
                    if (target.portfolioId <= 0L) {
                        throw DomainException.PortfolioAssetNotFoundException()
                    }
                }
                is BuyAssetTarget.Upsert -> {
                    AddPortfolioAssetUseCase.validateAndBuild(
                        assetType = target.assetType,
                        symbol = target.symbol,
                        name = target.name,
                        unit = target.unit,
                    )
                }
            }
            validateTradeInputs(
                quantity = request.quantity,
                price = request.price,
                fee = request.fee,
            )
        }

        fun validateTradeInputs(
            quantity: BigDecimal,
            price: BigDecimal,
            fee: BigDecimal,
        ) {
            if (quantity.signum() <= 0) {
                throw DomainException.InvalidInvestmentTransactionException("Kuantitas pembelian harus lebih besar dari nol.")
            }
            if (price.signum() <= 0) {
                throw DomainException.InvalidInvestmentTransactionException("Harga beli per satuan harus lebih besar dari nol.")
            }
            if (fee.signum() < 0) {
                throw DomainException.InvalidInvestmentTransactionException("Biaya transaksi tidak boleh negatif.")
            }
        }

        /**
         * Menghitung Kas keluar dan Average Buy Price (DCA) baru berdasarkan posisi saat ini.
         */
        fun calculate(
            existingQuantity: BigDecimal,
            existingAvgBuyPrice: BigDecimal,
            buyQuantity: BigDecimal,
            buyPrice: BigDecimal,
            fee: BigDecimal = BigDecimal.ZERO,
        ): BuyAssetCalculation {
            validateTradeInputs(quantity = buyQuantity, price = buyPrice, fee = fee)
            if (existingQuantity.signum() < 0) {
                throw DomainException.InvalidInvestmentTransactionException("Kuantitas posisi saat ini tidak boleh negatif.")
            }
            if (existingAvgBuyPrice.signum() < 0) {
                throw DomainException.InvalidInvestmentTransactionException("Harga beli rata-rata saat ini tidak boleh negatif.")
            }

            val grossCost = buyQuantity.multiply(buyPrice)
            val totalCashOutflow = grossCost.add(fee)
            val newQuantity = existingQuantity.add(buyQuantity)
            val oldTotalCost = existingQuantity.multiply(existingAvgBuyPrice)
            val newTotalCost = oldTotalCost.add(totalCashOutflow)
            val newAvgBuyPrice = newTotalCost.divide(
                newQuantity,
                AVG_PRICE_SCALE,
                RoundingMode.HALF_UP,
            )

            return BuyAssetCalculation(
                quantity = buyQuantity,
                price = buyPrice,
                fee = fee,
                grossCost = grossCost,
                totalCashOutflow = totalCashOutflow,
                newQuantity = newQuantity,
                newAvgBuyPrice = newAvgBuyPrice,
            )
        }
    }
}
