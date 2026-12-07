package com.example.catatrapi.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.AssetValuation
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.repository.WalletRepository
import com.example.catatrapi.domain.usecase.AddPortfolioAssetUseCase
import com.example.catatrapi.domain.usecase.BuyInvestmentAssetUseCase
import com.example.catatrapi.domain.usecase.CalculatePortfolioValuationUseCase
import com.example.catatrapi.domain.usecase.CalculateSpendableBalanceUseCase
import com.example.catatrapi.domain.usecase.ObservePortfolioAssetsUseCase
import com.example.catatrapi.domain.usecase.SellInvestmentAssetUseCase
import com.example.catatrapi.domain.usecase.SyncPortfolioMarketPricesUseCase
import com.example.catatrapi.domain.usecase.UpdateManualAssetPriceUseCase
import com.example.catatrapi.ui.components.CurrencyFormatter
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
    val valuations: List<AssetValuation> = emptyList(),
    val totalMarketValue: BigDecimal = BigDecimal.ZERO,
    val totalCostBasis: BigDecimal = BigDecimal.ZERO,
    val totalFloatingPl: BigDecimal = BigDecimal.ZERO,
    val totalRoiPercent: BigDecimal? = null,
    val hasEstimatedPrice: Boolean = false,
    val hasStalePrice: Boolean = false,
    val wallets: List<Wallet> = emptyList(),
    val spendable: SpendableBalance = SpendableBalance(totalWalletBalance = BigDecimal.ZERO),
    val isLoading: Boolean = true,
    val isSyncingPrices: Boolean = false,
    val userMessage: String? = null,
)

@HiltViewModel
class PortfolioViewModel @Inject constructor(
    observePortfolioAssetsUseCase: ObservePortfolioAssetsUseCase,
    walletRepository: WalletRepository,
    calculateSpendableBalanceUseCase: CalculateSpendableBalanceUseCase,
    private val addPortfolioAssetUseCase: AddPortfolioAssetUseCase,
    private val updateManualAssetPriceUseCase: UpdateManualAssetPriceUseCase,
    private val buyInvestmentAssetUseCase: BuyInvestmentAssetUseCase,
    private val sellInvestmentAssetUseCase: SellInvestmentAssetUseCase,
    private val syncPortfolioMarketPricesUseCase: SyncPortfolioMarketPricesUseCase,
) : ViewModel() {

    private val isSyncingPricesFlow = MutableStateFlow(false)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PortfolioUiState> = combine(
        observePortfolioAssetsUseCase(),
        walletRepository.observeActiveWallets(),
        calculateSpendableBalanceUseCase(),
        isSyncingPricesFlow,
        userMessageFlow,
    ) { assets, wallets, spendable, isSyncing, message ->
        buildPortfolioUiState(
            assets = assets,
            wallets = wallets,
            spendable = spendable,
            isSyncingPrices = isSyncing,
            userMessage = message,
        )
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

    fun buyAsset(
        portfolioId: Long,
        walletId: Long,
        quantity: BigDecimal,
        price: BigDecimal,
        fee: BigDecimal,
    ) {
        viewModelScope.launch {
            runCatching {
                buyInvestmentAssetUseCase(
                    portfolioId = portfolioId,
                    walletId = walletId,
                    quantity = quantity,
                    price = price,
                    fee = fee,
                )
            }
                .onSuccess { result ->
                    userMessageFlow.value =
                        "Pembelian ${result.portfolio.symbol} berhasil. Kas keluar ${CurrencyFormatter.format(result.totalCashOutflow)}."
                }
                .onFailure { err ->
                    userMessageFlow.value = err.message ?: "Pembelian aset gagal diproses."
                }
        }
    }

    fun sellAsset(
        portfolioId: Long,
        walletId: Long,
        quantity: BigDecimal,
        price: BigDecimal,
        fee: BigDecimal,
    ) {
        viewModelScope.launch {
            runCatching {
                sellInvestmentAssetUseCase(
                    portfolioId = portfolioId,
                    walletId = walletId,
                    quantity = quantity,
                    price = price,
                    fee = fee,
                )
            }
                .onSuccess { result ->
                    userMessageFlow.value =
                        "Penjualan ${result.portfolio.symbol} berhasil. Realized P/L ${formatSignedCurrency(result.realizedPl)}."
                }
                .onFailure { err ->
                    userMessageFlow.value = err.message ?: "Penjualan aset gagal diproses."
                }
        }
    }

    fun syncMarketPrices() {
        if (isSyncingPricesFlow.value) return
        viewModelScope.launch {
            isSyncingPricesFlow.value = true
            try {
                runCatching {
                    syncPortfolioMarketPricesUseCase()
                }
                    .onSuccess { summary ->
                        userMessageFlow.value = when {
                            summary.totalRequested == 0 ->
                                "Belum ada aset untuk disinkronkan."
                            summary.isAllSucceeded ->
                                "Harga pasar ${summary.updatedCount} aset berhasil diperbarui dari API."
                            summary.hasAnyUpdate ->
                                "${summary.updatedCount} aset diperbarui, ${summary.failedCount + summary.skippedCount} aset tetap memakai harga terakhir."
                            else ->
                                "Sinkronisasi harga gagal; harga terakhir yang tersimpan tetap digunakan."
                        }
                    }
                    .onFailure { err ->
                        userMessageFlow.value = err.message
                            ?: "Sinkronisasi harga gagal; harga terakhir yang tersimpan tetap digunakan."
                    }
            } finally {
                isSyncingPricesFlow.value = false
            }
        }
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }
}

internal fun buildPortfolioUiState(
    assets: List<Portfolio>,
    wallets: List<Wallet> = emptyList(),
    spendable: SpendableBalance = SpendableBalance(totalWalletBalance = BigDecimal.ZERO),
    isSyncingPrices: Boolean = false,
    userMessage: String? = null,
    now: Long = System.currentTimeMillis(),
): PortfolioUiState {
    val summary = CalculatePortfolioValuationUseCase.calculateSummary(
        portfolios = assets,
        now = now,
    )
    return PortfolioUiState(
        assets = assets,
        valuations = summary.assets,
        totalMarketValue = summary.totalMarketValue,
        totalCostBasis = summary.totalCostBasis,
        totalFloatingPl = summary.totalFloatingPl,
        totalRoiPercent = summary.totalRoiPercent,
        hasEstimatedPrice = summary.hasEstimatedPrice,
        hasStalePrice = summary.hasStalePrice,
        wallets = wallets,
        spendable = spendable,
        isLoading = false,
        isSyncingPrices = isSyncingPrices,
        userMessage = userMessage,
    )
}
