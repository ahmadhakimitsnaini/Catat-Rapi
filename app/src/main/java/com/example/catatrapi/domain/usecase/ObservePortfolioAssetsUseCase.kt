package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.repository.PortfolioRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * IV-01: Mengamati seluruh daftar posisi aset portofolio secara reaktif dari Room.
 */
class ObservePortfolioAssetsUseCase @Inject constructor(
    private val portfolioRepository: PortfolioRepository,
) {
    operator fun invoke(): Flow<List<Portfolio>> = portfolioRepository.observePortfolios()
}
