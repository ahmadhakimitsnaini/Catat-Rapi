package com.example.catatrapi.ui.portfolio

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.model.AssetSyncStatus
import com.example.catatrapi.domain.model.AssetValuation
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.InvestmentLogType
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.repository.PortfolioRepository
import com.example.catatrapi.domain.repository.WalletRepository
import com.example.catatrapi.domain.usecase.BuyInvestmentAssetUseCase
import com.example.catatrapi.domain.usecase.CalculatePortfolioValuationUseCase
import com.example.catatrapi.domain.usecase.CalculateSpendableBalanceUseCase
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

data class PortfolioDetailUiState(
    val isLoading: Boolean = true,
    val isSyncingPrice: Boolean = false,
    val valuation: AssetValuation? = null,
    val logs: List<InvestmentLog> = emptyList(),
    val totalRealizedPl: BigDecimal = BigDecimal.ZERO,
    val wallets: List<Wallet> = emptyList(),
    val spendable: SpendableBalance = SpendableBalance(totalWalletBalance = BigDecimal.ZERO),
    val userMessage: String? = null,
)

@HiltViewModel
class PortfolioDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    portfolioRepository: PortfolioRepository,
    walletRepository: WalletRepository,
    calculatePortfolioValuationUseCase: CalculatePortfolioValuationUseCase,
    calculateSpendableBalanceUseCase: CalculateSpendableBalanceUseCase,
    private val buyInvestmentAssetUseCase: BuyInvestmentAssetUseCase,
    private val sellInvestmentAssetUseCase: SellInvestmentAssetUseCase,
    private val updateManualAssetPriceUseCase: UpdateManualAssetPriceUseCase,
    private val syncPortfolioMarketPricesUseCase: SyncPortfolioMarketPricesUseCase,
) : ViewModel() {

    private val portfolioId: Long = checkNotNull(savedStateHandle.get<Long>(PortfolioRoutes.PORTFOLIO_ID_ARG)) {
        "Argumen portfolioId wajib ada."
    }

    private val isSyncingPriceFlow = MutableStateFlow(false)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    private val syncAndMessageFlow = combine(
        isSyncingPriceFlow,
        userMessageFlow,
    ) { isSyncing, message -> isSyncing to message }

    val uiState: StateFlow<PortfolioDetailUiState> = combine(
        calculatePortfolioValuationUseCase.observeAssetValuation(portfolioId),
        portfolioRepository.observeInvestmentLogs(portfolioId),
        walletRepository.observeActiveWallets(),
        calculateSpendableBalanceUseCase(),
        syncAndMessageFlow,
    ) { valuation, logs, wallets, spendable, (isSyncing, message) ->
        val totalRealizedPl = computeTotalRealizedPl(logs)
        PortfolioDetailUiState(
            isLoading = false,
            isSyncingPrice = isSyncing,
            valuation = valuation,
            logs = logs,
            totalRealizedPl = totalRealizedPl,
            wallets = wallets,
            spendable = spendable,
            userMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PortfolioDetailUiState(),
    )

    fun buyAsset(walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) {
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

    fun sellAsset(walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) {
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

    fun updateManualPrice(newPrice: BigDecimal) {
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

    fun syncMarketPrice() {
        if (isSyncingPriceFlow.value) return
        viewModelScope.launch {
            isSyncingPriceFlow.value = true
            try {
                runCatching {
                    syncPortfolioMarketPricesUseCase.syncSingleAsset(portfolioId = portfolioId)
                }
                    .onSuccess { outcome ->
                        userMessageFlow.value = when (outcome.status) {
                            AssetSyncStatus.UPDATED ->
                                "Harga pasar ${outcome.symbol} diperbarui dari ${outcome.providerName ?: "API"}."
                            AssetSyncStatus.SKIPPED_UNSUPPORTED ->
                                outcome.message ?: "Simbol ${outcome.symbol} belum didukung API; harga terakhir dipertahankan."
                            AssetSyncStatus.FAILED_PRESERVED_CACHE ->
                                "Gagal menyinkronkan ${outcome.symbol}; harga terakhir yang tersimpan tetap digunakan."
                        }
                    }
                    .onFailure { err ->
                        userMessageFlow.value = err.message
                            ?: "Gagal menyinkronkan harga; harga terakhir tetap digunakan."
                    }
            } finally {
                isSyncingPriceFlow.value = false
            }
        }
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }
}

internal fun computeTotalRealizedPl(logs: List<InvestmentLog>): BigDecimal =
    logs
        .filter { it.type == InvestmentLogType.SELL }
        .fold(BigDecimal.ZERO) { acc, log -> acc + (log.realizedPl ?: BigDecimal.ZERO) }
