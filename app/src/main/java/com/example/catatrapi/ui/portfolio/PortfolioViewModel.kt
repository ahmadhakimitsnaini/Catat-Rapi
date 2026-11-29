package com.example.catatrapi.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.usecase.AddPortfolioAssetUseCase
import com.example.catatrapi.domain.usecase.ObservePortfolioAssetsUseCase
import com.example.catatrapi.domain.usecase.UpdateManualAssetPriceUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PortfolioUiState(
    val assets: List<Portfolio> = emptyList(),
    val totalMarketValue: BigDecimal = BigDecimal.ZERO,
    val hasEstimatedPrice: Boolean = false,
    val isLoading: Boolean = true,
    val userMessage: String? = null,
)

@HiltViewModel
class PortfolioViewModel @Inject constructor(
    observePortfolioAssetsUseCase: ObservePortfolioAssetsUseCase,
    private val addPortfolioAssetUseCase: AddPortfolioAssetUseCase,
    private val updateManualAssetPriceUseCase: UpdateManualAssetPriceUseCase,
) : ViewModel() {

    private val userMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PortfolioUiState> = combine(
        observePortfolioAssetsUseCase(),
        userMessageFlow,
    ) { assets, message ->
        buildPortfolioUiState(assets = assets, userMessage = message)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PortfolioUiState(),
    )

    fun addAsset(
        assetType: AssetType,
        symbol: String,
        name: String,
        unit: String?,
        quantity: BigDecimal,
        avgBuyPrice: BigDecimal,
        initialManualPrice: BigDecimal?,
    ) {
        viewModelScope.launch {
            runCatching {
                addPortfolioAssetUseCase(
                    assetType = assetType,
                    symbol = symbol,
                    name = name,
                    unit = unit,
                    quantity = quantity,
                    avgBuyPrice = avgBuyPrice,
                    initialManualPrice = initialManualPrice,
                )
            }
                .onSuccess {
                    userMessageFlow.value = "Aset \"${symbol.trim().uppercase()}\" berhasil ditambahkan ke portofolio."
                }
                .onFailure { err ->
                    userMessageFlow.value = err.message ?: "Aset tidak dapat ditambahkan."
                }
        }
    }

    fun updateManualPrice(portfolioId: Long, newPrice: BigDecimal) {
        viewModelScope.launch {
            runCatching {
                updateManualAssetPriceUseCase(
                    portfolioId = portfolioId,
                    newPrice = newPrice,
                )
            }
                .onSuccess { updated ->
                    userMessageFlow.value = "Harga manual ${updated.symbol} berhasil diperbarui."
                }
                .onFailure { err ->
                    userMessageFlow.value = err.message ?: "Harga aset gagal diperbarui."
                }
        }
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }
}

internal fun buildPortfolioUiState(
    assets: List<Portfolio>,
    userMessage: String? = null,
): PortfolioUiState {
    val totalValue = assets.fold(BigDecimal.ZERO) { acc, item -> acc + item.marketValue }
    return PortfolioUiState(
        assets = assets,
        totalMarketValue = totalValue,
        hasEstimatedPrice = assets.any { it.isEstimatedPrice },
        isLoading = false,
        userMessage = userMessage,
    )
}
