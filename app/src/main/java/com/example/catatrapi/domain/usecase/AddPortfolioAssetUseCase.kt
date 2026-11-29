package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.domain.repository.PortfolioRepository
import java.math.BigDecimal
import java.util.Locale
import javax.inject.Inject

/**
 * IV-01: Menambahkan aset baru (saham, reksadana, emas, kripto) ke portofolio
 * dengan dukungan kuantitas desimal (`BigDecimal`).
 */
class AddPortfolioAssetUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
) {
    suspend operator fun invoke(
        assetType: AssetType,
        symbol: String,
        name: String,
        unit: String? = null,
        quantity: BigDecimal = BigDecimal.ZERO,
        avgBuyPrice: BigDecimal = BigDecimal.ZERO,
        initialManualPrice: BigDecimal? = null,
        now: Long = System.currentTimeMillis(),
    ): Long {
        val normalized = validateAndBuild(
            assetType = assetType,
            symbol = symbol,
            name = name,
            unit = unit,
            quantity = quantity,
            avgBuyPrice = avgBuyPrice,
            initialManualPrice = initialManualPrice,
            now = now,
        )
        return portfolioRepository.addPortfolioAssetAtomically(normalized)
    }

    companion object {
        const val MAX_SYMBOL_LENGTH = 20
        const val MAX_NAME_LENGTH = 80
        const val MAX_UNIT_LENGTH = 20

        fun validateAndBuild(
            assetType: AssetType,
            symbol: String,
            name: String,
            unit: String? = null,
            quantity: BigDecimal = BigDecimal.ZERO,
            avgBuyPrice: BigDecimal = BigDecimal.ZERO,
            initialManualPrice: BigDecimal? = null,
            now: Long = System.currentTimeMillis(),
        ): Portfolio {
            val normalizedSymbol = symbol.trim().uppercase(Locale.ROOT)
            if (normalizedSymbol.isEmpty()) {
                throw DomainException.InvalidPortfolioAssetException("Kode/simbol aset tidak boleh kosong.")
            }
            if (normalizedSymbol.length > MAX_SYMBOL_LENGTH) {
                throw DomainException.InvalidPortfolioAssetException("Kode/simbol aset maksimal $MAX_SYMBOL_LENGTH karakter.")
            }

            val normalizedName = name.trim()
            if (normalizedName.isEmpty()) {
                throw DomainException.InvalidPortfolioAssetException("Nama aset tidak boleh kosong.")
            }
            if (normalizedName.length > MAX_NAME_LENGTH) {
                throw DomainException.InvalidPortfolioAssetException("Nama aset maksimal $MAX_NAME_LENGTH karakter.")
            }

            val normalizedUnit = unit?.trim()?.lowercase(Locale.ROOT)
                ?.takeIf { it.isNotEmpty() }
                ?: assetType.defaultUnit
            if (normalizedUnit.length > MAX_UNIT_LENGTH) {
                throw DomainException.InvalidPortfolioAssetException("Satuan aset maksimal $MAX_UNIT_LENGTH karakter.")
            }

            if (quantity.signum() < 0) {
                throw DomainException.InvalidPortfolioAssetException("Kuantitas aset tidak boleh negatif.")
            }
            if (avgBuyPrice.signum() < 0) {
                throw DomainException.InvalidPortfolioAssetException("Harga beli rata-rata tidak boleh negatif.")
            }
            if (initialManualPrice != null && initialManualPrice.signum() <= 0) {
                throw DomainException.InvalidAssetPriceException("Harga pasar awal harus lebih besar dari nol.")
            }

            val cleanQuantity = if (quantity.signum() == 0) BigDecimal.ZERO else quantity
            val cleanAvgPrice = if (avgBuyPrice.signum() == 0) BigDecimal.ZERO else avgBuyPrice

            return Portfolio(
                id = 0,
                assetType = assetType,
                symbol = normalizedSymbol,
                name = normalizedName,
                unit = normalizedUnit,
                quantity = cleanQuantity,
                avgBuyPrice = cleanAvgPrice,
                lastPrice = initialManualPrice,
                lastPriceAt = if (initialManualPrice != null) now else null,
                priceSource = PriceSource.MANUAL,
            )
        }
    }
}
