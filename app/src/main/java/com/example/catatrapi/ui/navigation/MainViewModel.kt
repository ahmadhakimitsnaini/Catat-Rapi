package com.example.catatrapi.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.repository.AuthRepository
import com.example.catatrapi.domain.repository.WalletRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

sealed interface AppEntryState {
    data object Loading : AppEntryState
    data object NeedsAuth : AppEntryState
    data object NeedsOnboarding : AppEntryState
    data object Ready : AppEntryState
}

@HiltViewModel
class MainViewModel @Inject constructor(
    authRepository: AuthRepository,
    walletRepository: WalletRepository,
) : ViewModel() {

    val entryState: StateFlow<AppEntryState> = combine(
        authRepository.observeAuthSession(),
        authRepository.observePendingPasswordRecovery(),
        walletRepository.observeHasAnyWallet(),
    ) { authSession, hasPendingRecovery, hasWallet ->
        when {
            hasPendingRecovery || !authSession.isLoggedIn -> AppEntryState.NeedsAuth
            !hasWallet -> AppEntryState.NeedsOnboarding
            else -> AppEntryState.Ready
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppEntryState.Loading,
    )
}
