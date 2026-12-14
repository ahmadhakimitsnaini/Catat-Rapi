package com.example.catatrapi.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.data.local.db.DatabaseBackupManager
import com.example.catatrapi.domain.model.FinancialSettings
import com.example.catatrapi.domain.model.UserProfile
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.repository.AuthRepository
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
    val accountProfile: UserProfile? = null,
    val isLoading: Boolean = true,
    val isBackupBusy: Boolean = false,
    val isAccountBusy: Boolean = false,
    val passwordUpdatedSuccess: Boolean = false,
    val requiresAppRestartAfterRestore: Boolean = false,
    val userMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val financialPreferencesRepository: FinancialPreferencesRepository,
    private val authRepository: AuthRepository,
    getActiveWalletsUseCase: GetActiveWalletsUseCase,
    private val createWalletUseCase: CreateWalletUseCase,
    private val updateWalletUseCase: UpdateWalletUseCase,
    private val archiveWalletUseCase: ArchiveWalletUseCase,
    private val databaseBackupManager: DatabaseBackupManager,
) : ViewModel() {

    private val userMessageFlow = MutableStateFlow<String?>(null)
    private val isBackupBusyFlow = MutableStateFlow(false)
    private val isAccountBusyFlow = MutableStateFlow(false)
    private val passwordUpdatedSuccessFlow = MutableStateFlow(false)
    private val requiresRestartFlow = MutableStateFlow(false)

    private val accountFlow = combine(
        authRepository.observeAuthSession(),
        isAccountBusyFlow,
        passwordUpdatedSuccessFlow,
    ) { session, isAccountBusy, pwUpdated ->
        Triple(session.activeProfile, isAccountBusy, pwUpdated)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        financialPreferencesRepository.observeSettings(),
        getActiveWalletsUseCase(),
        accountFlow,
        combine(isBackupBusyFlow, requiresRestartFlow) { busy, restart -> busy to restart },
        userMessageFlow,
    ) { settings, wallets, (profile, isAccountBusy, pwUpdated), (isBackupBusy, requiresRestart), message ->
        SettingsUiState(
            settings = settings,
            wallets = wallets,
            accountProfile = profile,
            isLoading = false,
            isBackupBusy = isBackupBusy,
            isAccountBusy = isAccountBusy,
            passwordUpdatedSuccess = pwUpdated,
            requiresAppRestartAfterRestore = requiresRestart,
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

    fun exportEncryptedBackup(destinationUri: Uri, passphrase: String) {
        if (isBackupBusyFlow.value) return
        viewModelScope.launch {
            isBackupBusyFlow.value = true
            runCatching {
                databaseBackupManager.exportEncryptedBackup(
                    destinationUri = destinationUri,
                    userPassphrase = passphrase,
                )
            }.onSuccess { outcome ->
                val sizeKb = (outcome.writtenBytes / 1024L).coerceAtLeast(1L)
                userMessageFlow.value =
                    "Cadangan terenkripsi berhasil diekspor ($sizeKb KB, skema v${outcome.schemaVersion})."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengekspor cadangan database."
            }
            isBackupBusyFlow.value = false
        }
    }

    fun importEncryptedBackup(sourceUri: Uri, passphrase: String) {
        if (isBackupBusyFlow.value) return
        viewModelScope.launch {
            isBackupBusyFlow.value = true
            runCatching {
                databaseBackupManager.importEncryptedBackup(
                    sourceUri = sourceUri,
                    userPassphrase = passphrase,
                )
            }.onSuccess { outcome ->
                requiresRestartFlow.value = outcome.requiresAppRestart
                userMessageFlow.value =
                    "Cadangan terenkripsi (v${outcome.schemaVersion}) berhasil dipulihkan."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal memulihkan cadangan database."
            }
            isBackupBusyFlow.value = false
        }
    }

    fun updateAccountProfile(displayName: String, email: String) {
        if (isAccountBusyFlow.value) return
        viewModelScope.launch {
            isAccountBusyFlow.value = true
            runCatching {
                authRepository.updateProfile(displayName = displayName, email = email)
            }.onSuccess { updated ->
                userMessageFlow.value = "Profil diperbarui: ${updated.displayName}."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal memperbarui profil akun."
            }
            isAccountBusyFlow.value = false
        }
    }

    fun changeAccountPassword(newPassword: String, confirmPassword: String) {
        if (isAccountBusyFlow.value) return
        if (newPassword != confirmPassword) {
            userMessageFlow.value = "Konfirmasi password baru tidak cocok."
            return
        }
        viewModelScope.launch {
            isAccountBusyFlow.value = true
            runCatching {
                authRepository.changePassword(newPassword)
            }.onSuccess {
                passwordUpdatedSuccessFlow.value = true
                userMessageFlow.value = "Password berhasil diperbarui."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal memperbarui password."
            }
            isAccountBusyFlow.value = false
        }
    }

    fun consumePasswordUpdated() {
        passwordUpdatedSuccessFlow.value = false
    }

    fun logout() {
        if (isAccountBusyFlow.value) return
        viewModelScope.launch {
            isAccountBusyFlow.value = true
            runCatching { authRepository.logout() }
            isAccountBusyFlow.value = false
        }
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }
}
