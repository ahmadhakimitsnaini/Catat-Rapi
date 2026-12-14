package com.example.catatrapi.domain.repository

import com.example.catatrapi.domain.model.AuthSessionState
import com.example.catatrapi.domain.model.RegisterOutcome
import com.example.catatrapi.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    fun observeAuthSession(): Flow<AuthSessionState>
    fun observePendingPasswordRecovery(): Flow<Boolean>
    suspend fun getAuthSession(): AuthSessionState
    suspend fun register(displayName: String, email: String, password: String): RegisterOutcome
    suspend fun verifyEmailOtp(email: String, otpCode: String, fallbackName: String = ""): UserProfile
    suspend fun resendSignupOtp(email: String)
    suspend fun sendPasswordResetEmail(email: String)
    fun acceptPasswordRecoveryToken(accessToken: String)
    fun clearPendingPasswordRecovery()
    suspend fun completePasswordRecovery(newPassword: String)
    suspend fun login(email: String, password: String): UserProfile
    suspend fun updateProfile(displayName: String, email: String): UserProfile
    suspend fun changePassword(newPassword: String)
    suspend fun logout()
}
