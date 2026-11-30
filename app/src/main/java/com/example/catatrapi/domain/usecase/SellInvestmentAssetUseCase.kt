package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.SellAssetCalculation
import com.example.catatrapi.domain.model.SellAssetResult
import com.example.catatrapi.domain.model.SellInvestmentAssetRequest
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import javax.inject.Inject

/**
 * IV-04 (Rumus 2.2.4 — Jual Aset & Realized P/L):
 * - Validasi Q_jual <= Q_dimiliki.
 * - Realized P/L = Q_jual * (P_jual - avg_buy_price) - F_jual.
 * - Hasil bersih ke dompet = Q_jual * P_jual - F_jual.
 * - Pertahankan avg_buy_price bila Q_baru > 0, atau reset ke BigDecimal.ZERO bila Q_baru == 0.
 * - Eksekusi atomik: Insert Transactions(INVESTMENT_SELL) -> tambah Wallets.balance
 *   -> kurangi Portfolios.quantity -> insert InvestmentLogs.
 */
class SellInvestmentAssetUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
) {

    suspend operator fun invoke(
        portfolioId: Long,
        walletId: Long,
        quantity: BigDecimal,
        price: BigDecimal,
        fee: BigDecimal = BigDecimal.ZERO,
        now: Long = System.currentTimeMillis(),
    ): SellAssetResult {
        val request = SellInvestmentAssetRequest(
            portfolioId = portfolioId,
            walletId = walletId,
            quantity = quantity,
            price = price,
            fee = fee,
            now = now,
        )
        validateRequest(request)
        return portfolioRepository.sellAssetAtomically(request)
    }

    companion object {
        fun validateRequest(request: SellInvestmentAssetRequest) {
            if (request.portfolioId <= 0L) {
                throw DomainException.PortfolioAssetNotFoundException()
            }
            if (request.walletId <= 0L) {
                throw DomainException.InvalidInvestmentTransactionException("Dompet tujuan kas wajib dipilih.")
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
                throw DomainException.InvalidInvestmentTransactionException("Kuantitas penjualan harus lebih besar dari nol.")
            }
            if (price.signum() <= 0) {
                throw DomainException.InvalidInvestmentTransactionException("Harga jual per satuan harus lebih besar dari nol.")
            }
            if (fee.signum() < 0) {
                throw DomainException.InvalidInvestmentTransactionException("Biaya transaksi tidak boleh negatif.")
            }
            val netProceeds = quantity.multiply(price).subtract(fee)
            if (netProceeds.signum() <= 0) {
                throw DomainException.InvalidInvestmentTransactionException(
                    "Hasil bersih penjualan (nilai jual dikurangi biaya) harus lebih besar dari nol."
                )
            }
        }

        /**
         * Menghitung hasil bersih penjualan, Realized P/L, sisa kuantitas, dan avg_buy_price baru.
         */
        fun calculate(
            ownedQuantity: BigDecimal,
            avgBuyPrice: BigDecimal,
            sellQuantity: BigDecimal,
            sellPrice: BigDecimal,
            fee: BigDecimal = BigDecimal.ZERO,
        ): SellAssetCalculation {
            validateTradeInputs(quantity = sellQuantity, price = sellPrice, fee = fee)
            if (ownedQuantity.signum() < 0) {
                throw DomainException.InvalidInvestmentTransactionException("Kuantitas dimiliki tidak valid.")
            }
            if (sellQuantity > ownedQuantity) {
                throw DomainException.InsufficientPortfolioQuantityException()
            }

            val grossProceeds = sellQuantity.multiply(sellPrice)
            val netCashInflow = grossProceeds.subtract(fee)
            val realizedPl = sellQuantity.multiply(sellPrice.subtract(avgBuyPrice)).subtract(fee)

            val rawRemaining = ownedQuantity.subtract(sellQuantity)
            val remainingQuantity = if (rawRemaining.signum() == 0) BigDecimal.ZERO else rawRemaining
            val newAvgBuyPrice = if (remainingQuantity.signum() > 0) avgBuyPrice else BigDecimal.ZERO

            return SellAssetCalculation(
                quantity = sellQuantity,
                price = sellPrice,
                fee = fee,
                grossProceeds = grossProceeds,
                netCashInflow = netCashInflow,
                realizedPl = realizedPl,
                remainingQuantity = remainingQuantity,
                newAvgBuyPrice = newAvgBuyPrice,
            )
        }
    }
}
