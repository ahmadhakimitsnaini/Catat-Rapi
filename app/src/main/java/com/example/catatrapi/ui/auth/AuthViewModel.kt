package com.example.catatrapi.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.model.AuthSessionState
import com.example.catatrapi.domain.model.RegisterOutcome
import com.example.catatrapi.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AuthScreenStep {
    WELCOME,
    LOGIN,
    REGISTER,
    VERIFY_EMAIL,
    FORGOT_PASSWORD,
    RESET_LINK_SENT,
    RESET_PASSWORD,
    PASSWORD_UPDATED,
}

data class AuthUiState(
    val isLoading: Boolean = true,
    val session: AuthSessionState = AuthSessionState(),
    val step: AuthScreenStep = AuthScreenStep.WELCOME,
    val pendingEmail: String = "",
    val pendingDisplayName: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val stepFlow = MutableStateFlow(AuthScreenStep.WELCOME)
    private val pendingEmailFlow = MutableStateFlow("")
    private val pendingDisplayNameFlow = MutableStateFlow("")
    private val isSubmittingFlow = MutableStateFlow(false)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val infoMessageFlow = MutableStateFlow<String?>(null)

    private val formStateFlow = combine(
        stepFlow,
        pendingEmailFlow,
        pendingDisplayNameFlow,
        isSubmittingFlow,
        errorMessageFlow,
    ) { step, pendingEmail, pendingName, isSubmitting, errorMessage ->
        AuthFormSnapshot(step, pendingEmail, pendingName, isSubmitting, errorMessage)
    }

    val uiState: StateFlow<AuthUiState> = combine(
        authRepository.observeAuthSession(),
        formStateFlow,
        infoMessageFlow,
    ) { session, form, infoMessage ->
        AuthUiState(
            isLoading = false,
            session = session,
            step = form.step,
            pendingEmail = form.pendingEmail,
            pendingDisplayName = form.pendingName,
            isSubmitting = form.isSubmitting,
            errorMessage = form.errorMessage,
            infoMessage = infoMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AuthUiState(),
    )

    init {
        viewModelScope.launch {
            authRepository.observePendingPasswordRecovery().collect { hasPendingRecovery ->
                if (hasPendingRecovery && stepFlow.value != AuthScreenStep.RESET_PASSWORD) {
                    clearMessages()
                    stepFlow.value = AuthScreenStep.RESET_PASSWORD
                }
            }
        }
    }

    fun navigateTo(step: AuthScreenStep) {
        if (step != AuthScreenStep.RESET_PASSWORD) {
            authRepository.clearPendingPasswordRecovery()
        }
        clearMessages()
        stepFlow.value = step
    }

    fun register(
        displayName: String,
        email: String,
        password: String,
        confirmPassword: String,
        acceptedPrivacyPolicy: Boolean,
    ) {
        if (isSubmittingFlow.value) return
        if (!acceptedPrivacyPolicy) {
            errorMessageFlow.value = "Setujui Kebijakan Privasi terlebih dahulu untuk melanjutkan."
            return
        }
        if (password != confirmPassword) {
            errorMessageFlow.value = "Konfirmasi password tidak cocok."
            return
        }
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.register(
                    displayName = displayName,
                    email = email,
                    password = password,
                )
            }.onSuccess { outcome ->
                if (outcome is RegisterOutcome.EmailConfirmationRequired) {
                    pendingEmailFlow.value = outcome.email
                    pendingDisplayNameFlow.value = displayName.trim()
                    stepFlow.value = AuthScreenStep.VERIFY_EMAIL
                }
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Gagal membuat akun."
            }
            isSubmittingFlow.value = false
        }
    }

    fun verifyEmailOtp(otpCode: String) {
        if (isSubmittingFlow.value) return
        val email = pendingEmailFlow.value
        val name = pendingDisplayNameFlow.value
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.verifyEmailOtp(
                    email = email,
                    otpCode = otpCode,
                    fallbackName = name,
                )
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Kode verifikasi tidak valid."
            }
            isSubmittingFlow.value = false
        }
    }

    fun resendSignupOtp() {
        if (isSubmittingFlow.value) return
        val email = pendingEmailFlow.value
        if (email.isBlank()) return
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.resendSignupOtp(email)
            }.onSuccess {
                infoMessageFlow.value = "Kode verifikasi baru telah dikirim ke $email."
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Gagal mengirim ulang kode."
            }
            isSubmittingFlow.value = false
        }
    }

    fun login(email: String, password: String) {
        if (isSubmittingFlow.value) return
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.login(email = email, password = password)
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Gagal masuk ke akun."
            }
            isSubmittingFlow.value = false
        }
    }

    fun sendPasswordReset(email: String) {
        if (isSubmittingFlow.value) return
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.sendPasswordResetEmail(email)
            }.onSuccess {
                pendingEmailFlow.value = email.trim().lowercase()
                stepFlow.value = AuthScreenStep.RESET_LINK_SENT
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Gagal mengirim tautan reset password."
            }
            isSubmittingFlow.value = false
        }
    }

    fun resendPasswordReset() {
        val email = pendingEmailFlow.value
        if (email.isBlank() || isSubmittingFlow.value) return
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.sendPasswordResetEmail(email)
            }.onSuccess {
                infoMessageFlow.value = "Tautan reset telah dikirim ulang ke $email."
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Gagal mengirim ulang tautan reset."
            }
            isSubmittingFlow.value = false
        }
    }

    fun submitNewPassword(newPassword: String, confirmPassword: String) {
        if (isSubmittingFlow.value) return
        if (newPassword != confirmPassword) {
            errorMessageFlow.value = "Konfirmasi password baru tidak cocok."
            return
        }
        viewModelScope.launch {
            isSubmittingFlow.value = true
            clearMessages()
            runCatching {
                authRepository.completePasswordRecovery(newPassword)
            }.onSuccess {
                stepFlow.value = AuthScreenStep.PASSWORD_UPDATED
            }.onFailure { err ->
                errorMessageFlow.value = err.message ?: "Gagal memperbarui password."
            }
            isSubmittingFlow.value = false
        }
    }

    fun clearMessages() {
        errorMessageFlow.value = null
        infoMessageFlow.value = null
    }

    private data class AuthFormSnapshot(
        val step: AuthScreenStep,
        val pendingEmail: String,
        val pendingName: String,
        val isSubmitting: Boolean,
        val errorMessage: String?,
    )
}
