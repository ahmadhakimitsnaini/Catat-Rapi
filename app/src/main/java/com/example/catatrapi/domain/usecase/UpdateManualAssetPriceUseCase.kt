package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import javax.inject.Inject

/**
 * IV-06: Memperbarui harga aset secara manual (`last_price`, `last_price_at`,
 * dan menandai `price_source = PriceSource.MANUAL`).
 */
class UpdateManualAssetPriceUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
) {
    suspend operator fun invoke(
        portfolioId: Long,
        newPrice: BigDecimal,
        now: Long = System.currentTimeMillis(),
    ): Portfolio {
        validate(portfolioId = portfolioId, newPrice = newPrice)
        return portfolioRepository.updateManualAssetPriceAtomically(
            portfolioId = portfolioId,
            newPrice = newPrice,
            updatedAt = now,
        )
    }

    companion object {
        fun validate(
            portfolioId: Long,
            newPrice: BigDecimal,
        ) {
            if (portfolioId <= 0L) {
                throw DomainException.PortfolioAssetNotFoundException()
            }
            if (newPrice.signum() <= 0) {
                throw DomainException.InvalidAssetPriceException("Harga manual harus lebih besar dari nol.")
            }
        }
    }
}
