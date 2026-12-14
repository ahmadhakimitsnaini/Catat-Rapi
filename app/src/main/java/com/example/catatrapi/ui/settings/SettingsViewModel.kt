package com.example.catatrapi.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.data.local.export.EncryptedDatabaseBackupManager
import com.example.catatrapi.domain.model.FinancialSettings
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.FinancialPreferencesRepository
import com.example.catatrapi.domain.usecase.ArchiveWalletUseCase
import com.example.catatrapi.domain.usecase.CreateWalletUseCase
import com.example.catatrapi.domain.usecase.GetActiveWalletsUseCase
import com.example.catatrapi.domain.usecase.UpdateWalletUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: FinancialSettings = FinancialSettings(),
    val wallets: List<Wallet> = emptyList(),
    val isLoading: Boolean = true,
    val isBackupBusy: Boolean = false,
    val userMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val financialPreferencesRepository: FinancialPreferencesRepository,
    getActiveWalletsUseCase: GetActiveWalletsUseCase,
    private val createWalletUseCase: CreateWalletUseCase,
    private val updateWalletUseCase: UpdateWalletUseCase,
    private val archiveWalletUseCase: ArchiveWalletUseCase,
    private val encryptedDatabaseBackupManager: EncryptedDatabaseBackupManager,
) : ViewModel() {

    private val isBackupBusyFlow = MutableStateFlow(false)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        financialPreferencesRepository.observeSettings(),
        getActiveWalletsUseCase(),
        isBackupBusyFlow,
        userMessageFlow,
    ) { settings, wallets, isBackupBusy, message ->
        SettingsUiState(
            settings = settings,
            wallets = wallets,
            isLoading = false,
            isBackupBusy = isBackupBusy,
            userMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun saveBiometricSettings(enabled: Boolean, timeoutSeconds: Long) {
        viewModelScope.launch {
            runCatching {
                financialPreferencesRepository.updateBiometricLock(enabled, timeoutSeconds)
            }.onSuccess {
                userMessageFlow.value = if (enabled) {
                    "Kunci biometrik & PIN diaktifkan."
                } else {
                    "Kunci biometrik & PIN dinonaktifkan."
                }
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menyimpan pengaturan keamanan."
            }
        }
    }

    fun saveBufferSettings(
        minimumBuffer: BigDecimal,
        sweepBufferOverride: BigDecimal?,
        dailyExpenseLimitOverride: BigDecimal?,
    ) {
        viewModelScope.launch {
            runCatching {
                financialPreferencesRepository.updateMinimumBuffer(minimumBuffer)
                financialPreferencesRepository.updateSweepBufferOverride(sweepBufferOverride)
                financialPreferencesRepository.updateDailyExpenseLimitOverride(dailyExpenseLimitOverride)
            }.onSuccess {
                userMessageFlow.value = "Pengaturan buffer finansial berhasil disimpan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menyimpan pengaturan buffer."
            }
        }
    }

    fun createWallet(name: String, type: WalletType, initialBalance: BigDecimal) {
        viewModelScope.launch {
            runCatching {
                createWalletUseCase(name = name, type = type, initialBalance = initialBalance)
            }.onSuccess {
                userMessageFlow.value = "Dompet \"$name\" berhasil ditambahkan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal menambahkan dompet."
            }
        }
    }

    fun updateWallet(walletId: Long, name: String, type: WalletType) {
        viewModelScope.launch {
            runCatching {
                updateWalletUseCase(walletId = walletId, name = name, type = type)
            }.onSuccess {
                userMessageFlow.value = "Dompet \"$name\" berhasil diperbarui."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal memperbarui dompet."
            }
        }
    }

    fun archiveWallet(walletId: Long) {
        viewModelScope.launch {
            runCatching {
                archiveWalletUseCase(walletId)
            }.onSuccess {
                userMessageFlow.value = "Dompet berhasil diarsipkan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengarsipkan dompet."
            }
        }
    }

    fun exportEncryptedBackup(uri: Uri, passphrase: String) {
        if (isBackupBusyFlow.value) return
        viewModelScope.launch {
            isBackupBusyFlow.value = true
            runCatching {
                encryptedDatabaseBackupManager.exportEncryptedBackup(uri, passphrase)
            }.onSuccess { summary ->
                userMessageFlow.value =
                    "Cadangan terenkripsi berhasil disimpan (${summary.totalRows} baris dari ${summary.tableCount} tabel)."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengekspor cadangan terenkripsi."
            }
            isBackupBusyFlow.value = false
        }
    }

    fun importEncryptedBackup(uri: Uri, passphrase: String) {
        if (isBackupBusyFlow.value) return
        viewModelScope.launch {
            isBackupBusyFlow.value = true
            runCatching {
                encryptedDatabaseBackupManager.importEncryptedBackup(uri, passphrase)
            }.onSuccess { summary ->
                userMessageFlow.value =
                    "Cadangan terenkripsi berhasil dipulihkan (${summary.totalRows} baris)."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengimpor cadangan terenkripsi."
            }
            isBackupBusyFlow.value = false
        }
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }
}
