package com.example.catatrapi.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.domain.usecase.CreateSavingGoalUseCase
import com.example.catatrapi.domain.usecase.CreateWalletUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnboardingStep {
    CREATE_FIRST_WALLET,
    OPTIONAL_FIRST_GOAL,
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.CREATE_FIRST_WALLET,
    val walletName: String = "Dompet Utama",
    val walletType: WalletType = WalletType.BANK,
    val initialBalanceInput: String = "",
    val goalNameInput: String = "",
    val goalTargetInput: String = "",
    val goalDurationMonths: Int = DEFAULT_GOAL_DURATION_MONTHS,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val isCompleted: Boolean = false,
) {
    companion object {
        const val DEFAULT_GOAL_DURATION_MONTHS = 6
    }
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val createWalletUseCase: CreateWalletUseCase,
    private val createSavingGoalUseCase: CreateSavingGoalUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onWalletNameChange(name: String) {
        _uiState.update { it.copy(walletName = name, errorMessage = null) }
    }

    fun onWalletTypeChange(type: WalletType) {
        _uiState.update { it.copy(walletType = type, errorMessage = null) }
    }

    fun onInitialBalanceChange(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }
        _uiState.update { it.copy(initialBalanceInput = digitsOnly, errorMessage = null) }
    }

    fun onGoalNameChange(name: String) {
        _uiState.update { it.copy(goalNameInput = name, errorMessage = null) }
    }

    fun onGoalTargetChange(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }
        _uiState.update { it.copy(goalTargetInput = digitsOnly, errorMessage = null) }
    }

    fun onGoalDurationMonthsChange(months: Int) {
        _uiState.update {
            it.copy(
                goalDurationMonths = months.coerceAtLeast(1),
                errorMessage = null,
            )
        }
    }

    fun submitFirstWallet() {
        val current = _uiState.value
        val trimmedName = current.walletName.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Nama dompet pertama wajib diisi.") }
            return
        }

        val balance = current.initialBalanceInput.takeIf { it.isNotEmpty() }
            ?.toBigDecimalOrNull() ?: BigDecimal.ZERO

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                createWalletUseCase(
                    name = trimmedName,
                    type = current.walletType,
                    initialBalance = balance,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        step = OnboardingStep.OPTIONAL_FIRST_GOAL,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.message ?: "Gagal membuat dompet pertama.",
                    )
                }
            }
        }
    }

    fun submitOptionalGoalAndFinish(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) {
        val current = _uiState.value
        val trimmedGoalName = current.goalNameInput.trim()
        val rawTarget = current.goalTargetInput.trim()

        if (trimmedGoalName.isEmpty() && rawTarget.isEmpty()) {
            _uiState.update { it.copy(isCompleted = true, errorMessage = null) }
            return
        }
        if (trimmedGoalName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Nama Target Tabungan wajib diisi.") }
            return
        }
        val targetAmount = rawTarget.toBigDecimalOrNull() ?: BigDecimal.ZERO
        if (targetAmount.signum() <= 0) {
            _uiState.update { it.copy(errorMessage = "Nominal Target Tabungan harus lebih dari Rp0.") }
            return
        }

        val deadlineMillis = Instant.ofEpochMilli(nowMillis)
            .atZone(zoneId)
            .toLocalDate()
            .plusMonths(current.goalDurationMonths.toLong().coerceAtLeast(1L))
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                createSavingGoalUseCase(
                    name = trimmedGoalName,
                    targetAmount = targetAmount,
                    deadline = deadlineMillis,
                    now = nowMillis,
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isCompleted = true,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.message ?: "Gagal membuat Target Tabungan pertama.",
                    )
                }
            }
        }
    }

    fun skipOptionalGoal() {
        _uiState.update { it.copy(isCompleted = true, errorMessage = null) }
    }

    fun finishOnboarding() {
        submitOptionalGoalAndFinish()
    }
}
