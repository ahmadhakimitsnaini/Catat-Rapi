package com.example.catatrapi.data.repository

import com.example.catatrapi.data.local.security.EncryptedAuthSessionStore
import com.example.catatrapi.data.local.security.StoredAuthSession
import com.example.catatrapi.data.remote.api.SupabaseAuthApi
import com.example.catatrapi.data.remote.api.SupabaseAuthConfig
import com.example.catatrapi.data.remote.dto.SupabaseAuthResponseDto
import com.example.catatrapi.data.remote.dto.SupabaseErrorDto
import com.example.catatrapi.data.remote.dto.SupabaseRecoverRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseRefreshTokenRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseResendOtpRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseSignInRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseSignUpRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseUpdateUserRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseUserDto
import com.example.catatrapi.data.remote.dto.SupabaseVerifyOtpRequestDto
import com.example.catatrapi.di.IoDispatcher
import com.example.catatrapi.domain.model.AuthSessionState
import com.example.catatrapi.domain.model.RegisterOutcome
import com.example.catatrapi.domain.model.UserProfile
import com.example.catatrapi.domain.repository.AuthRepository
import com.google.gson.Gson
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import retrofit2.Response

/**
 * Implementasi [AuthRepository] berbasis Supabase Auth (GoTrue REST API) dengan
 * cache sesi terenkripsi lokal ([EncryptedAuthSessionStore]) agar aplikasi tetap
 * berfungsi penuh secara offline setelah login berhasil.
 */
@Singleton
class SupabaseAuthRepositoryImpl @Inject constructor(
    private val authApi: SupabaseAuthApi,
    private val config: SupabaseAuthConfig,
    private val sessionStore: EncryptedAuthSessionStore,
    private val gson: Gson,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AuthRepository {

    private val pendingRecoveryTokenFlow = MutableStateFlow<String?>(null)

    override fun observeAuthSession(): Flow<AuthSessionState> =
        sessionStore.observeAuthSession()

    override fun observePendingPasswordRecovery(): Flow<Boolean> =
        pendingRecoveryTokenFlow.map { !it.isNullOrBlank() }

    override fun acceptPasswordRecoveryToken(accessToken: String) {
        val cleaned = accessToken.trim()
        if (cleaned.isNotBlank()) {
            pendingRecoveryTokenFlow.value = cleaned
        }
    }

    override fun clearPendingPasswordRecovery() {
        pendingRecoveryTokenFlow.value = null
    }

    override suspend fun getAuthSession(): AuthSessionState =
        observeAuthSession().first()

    override suspend fun register(
        displayName: String,
        email: String,
        password: String,
    ): RegisterOutcome = withContext(ioDispatcher) {
        val cleanName = validateDisplayName(displayName)
        val cleanEmail = validateEmail(email)
        validatePassword(password)
        val cfg = requireConfigured()

        val response = executeNetworkCall {
            authApi.signUp(
                url = "${cfg.normalizedBaseUrl}/auth/v1/signup",
                apiKey = cfg.anonKey.trim(),
                body = SupabaseSignUpRequestDto(
                    email = cleanEmail,
                    password = password,
                    data = mapOf("full_name" to cleanName),
                ),
            )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(parseSupabaseError(response, fallback = "Pendaftaran akun gagal."))
        }

        val body = response.body()
            ?: throw IllegalStateException("Respons pendaftaran dari server kosong.")

        val accessToken = body.accessToken
        if (!accessToken.isNullOrBlank()) {
            val stored = body.toStoredSession(fallbackName = cleanName, fallbackEmail = cleanEmail)
            sessionStore.saveSession(stored)
            RegisterOutcome.SignedIn(
                UserProfile(
                    userId = stored.userId,
                    displayName = stored.displayName,
                    email = stored.email,
                )
            )
        } else {
            // Supabase mengaktifkan verifikasi email (Confirm email = ON)
            RegisterOutcome.EmailConfirmationRequired(email = body.user?.email ?: body.rootEmail ?: cleanEmail)
        }
    }

    override suspend fun verifyEmailOtp(
        email: String,
        otpCode: String,
        fallbackName: String,
    ): UserProfile = withContext(ioDispatcher) {
        val cleanEmail = validateEmail(email)
        val cleanCode = otpCode.trim()
        require(cleanCode.length == 6 && cleanCode.all { it.isDigit() }) {
            "Masukkan 6 digit kode verifikasi."
        }
        val cfg = requireConfigured()

        val response = executeNetworkCall {
            authApi.verifyOtp(
                url = "${cfg.normalizedBaseUrl}/auth/v1/verify",
                apiKey = cfg.anonKey.trim(),
                body = SupabaseVerifyOtpRequestDto(
                    type = "signup",
                    email = cleanEmail,
                    token = cleanCode,
                ),
            )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(
                parseSupabaseError(response, fallback = "Kode verifikasi tidak valid atau sudah kedaluwarsa."),
            )
        }

        val body = response.body()
            ?: throw IllegalStateException("Respons verifikasi dari server kosong.")
        val stored = body.toStoredSession(
            fallbackName = fallbackName.ifBlank { deriveNameFromEmail(cleanEmail) },
            fallbackEmail = cleanEmail,
        )
        sessionStore.saveSession(stored)

        UserProfile(
            userId = stored.userId,
            displayName = stored.displayName,
            email = stored.email,
        )
    }

    override suspend fun resendSignupOtp(email: String) = withContext(ioDispatcher) {
        val cleanEmail = validateEmail(email)
        val cfg = requireConfigured()

        val response = executeNetworkCall {
            authApi.resendOtp(
                url = "${cfg.normalizedBaseUrl}/auth/v1/resend",
                apiKey = cfg.anonKey.trim(),
                body = SupabaseResendOtpRequestDto(
                    type = "signup",
                    email = cleanEmail,
                ),
            )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(
                parseSupabaseError(response, fallback = "Gagal mengirim ulang kode verifikasi."),
            )
        }
    }

    override suspend fun sendPasswordResetEmail(email: String) = withContext(ioDispatcher) {
        val cleanEmail = validateEmail(email)
        val cfg = requireConfigured()
        val encodedRedirect = URLEncoder.encode(RESET_PASSWORD_REDIRECT_URI, "UTF-8")

        val response = executeNetworkCall {
            authApi.recoverPassword(
                url = "${cfg.normalizedBaseUrl}/auth/v1/recover?redirect_to=$encodedRedirect",
                apiKey = cfg.anonKey.trim(),
                body = SupabaseRecoverRequestDto(email = cleanEmail),
            )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(
                parseSupabaseError(response, fallback = "Gagal mengirim tautan reset password."),
            )
        }
    }

    override suspend fun completePasswordRecovery(newPassword: String) = withContext(ioDispatcher) {
        validatePassword(newPassword)
        val cfg = requireConfigured()
        val recoveryToken = pendingRecoveryTokenFlow.value?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Tautan pemulihan sudah tidak berlaku. Silakan minta tautan reset baru.")

        val response = executeNetworkCall {
            authApi.updateUser(
                url = "${cfg.normalizedBaseUrl}/auth/v1/user",
                apiKey = cfg.anonKey.trim(),
                bearerAccessToken = "Bearer $recoveryToken",
                body = SupabaseUpdateUserRequestDto(password = newPassword),
            )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(
                parseSupabaseError(response, fallback = "Gagal menyimpan password baru. Minta tautan reset baru."),
            )
        }

        pendingRecoveryTokenFlow.value = null
    }

    override suspend fun login(email: String, password: String): UserProfile = withContext(ioDispatcher) {
        val cleanEmail = validateEmail(email)
        require(password.isNotEmpty()) { "Kata sandi wajib diisi." }
        val cfg = requireConfigured()

        val response = executeNetworkCall {
            authApi.signInWithPassword(
                url = "${cfg.normalizedBaseUrl}/auth/v1/token?grant_type=password",
                apiKey = cfg.anonKey.trim(),
                body = SupabaseSignInRequestDto(
                    email = cleanEmail,
                    password = password,
                ),
            )
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(parseSupabaseError(response, fallback = "Email atau kata sandi salah."))
        }

        val body = response.body()
            ?: throw IllegalStateException("Respons login dari server kosong.")
        val stored = body.toStoredSession(fallbackName = deriveNameFromEmail(cleanEmail), fallbackEmail = cleanEmail)
        sessionStore.saveSession(stored)

        UserProfile(
            userId = stored.userId,
            displayName = stored.displayName,
            email = stored.email,
        )
    }

    override suspend fun updateProfile(displayName: String, email: String): UserProfile = withContext(ioDispatcher) {
        val cleanName = validateDisplayName(displayName)
        val cleanEmail = validateEmail(email)
        val cfg = requireConfigured()
        val currentSession = sessionStore.getStoredSession()
            ?: throw IllegalStateException("Sesi login tidak aktif. Silakan masuk kembali.")

        val emailChanged = !cleanEmail.equals(currentSession.email, ignoreCase = true)
        val requestBody = SupabaseUpdateUserRequestDto(
            email = if (emailChanged) cleanEmail else null,
            data = mapOf("full_name" to cleanName),
        )

        val updatedUser = executeAuthenticatedUpdate(cfg, currentSession, requestBody)
        val finalName = extractDisplayName(updatedUser.userMetadata) ?: cleanName
        val finalEmail = updatedUser.email?.takeIf { it.isNotBlank() } ?: cleanEmail

        sessionStore.updateProfile(displayName = finalName, email = finalEmail)
        UserProfile(
            userId = updatedUser.id?.takeIf { it.isNotBlank() } ?: currentSession.userId,
            displayName = finalName,
            email = finalEmail,
        )
    }

    override suspend fun changePassword(newPassword: String) = withContext(ioDispatcher) {
        validatePassword(newPassword)
        val cfg = requireConfigured()
        val currentSession = sessionStore.getStoredSession()
            ?: throw IllegalStateException("Sesi login tidak aktif. Silakan masuk kembali.")

        executeAuthenticatedUpdate(
            cfg = cfg,
            session = currentSession,
            requestBody = SupabaseUpdateUserRequestDto(password = newPassword),
        )
        Unit
    }

    override suspend fun logout() = withContext(ioDispatcher) {
        val currentSession = sessionStore.getStoredSession()
        if (currentSession != null && config.isConfigured) {
            // Best-effort revoke di server Supabase; tetap berhasil logout meski perangkat offline
            runCatching {
                authApi.logout(
                    url = "${config.normalizedBaseUrl}/auth/v1/logout",
                    apiKey = config.anonKey.trim(),
                    bearerAccessToken = "Bearer ${currentSession.accessToken}",
                )
            }
        }
        sessionStore.clearSession()
    }

    private suspend fun executeAuthenticatedUpdate(
        cfg: SupabaseAuthConfig,
        session: StoredAuthSession,
        requestBody: SupabaseUpdateUserRequestDto,
    ): SupabaseUserDto {
        val url = "${cfg.normalizedBaseUrl}/auth/v1/user"
        val apiKey = cfg.anonKey.trim()

        var response = executeNetworkCall {
            authApi.updateUser(
                url = url,
                apiKey = apiKey,
                bearerAccessToken = "Bearer ${session.accessToken}",
                body = requestBody,
            )
        }

        // Jika access token kedaluwarsa (401), segarkan token otomatis lalu ulangi sekali
        if (response.code() == 401 && session.refreshToken.isNotBlank()) {
            val refreshed = tryRefreshSession(cfg, session)
            if (refreshed != null) {
                response = executeNetworkCall {
                    authApi.updateUser(
                        url = url,
                        apiKey = apiKey,
                        bearerAccessToken = "Bearer ${refreshed.accessToken}",
                        body = requestBody,
                    )
                }
            }
        }

        if (!response.isSuccessful) {
            throw IllegalStateException(
                parseSupabaseError(response, fallback = "Gagal memperbarui data akun di server."),
            )
        }

        return response.body()
            ?: SupabaseUserDto(
                id = session.userId,
                email = session.email,
                userMetadata = mapOf("full_name" to session.displayName),
            )
    }

    private suspend fun tryRefreshSession(
        cfg: SupabaseAuthConfig,
        current: StoredAuthSession,
    ): StoredAuthSession? {
        val refreshResponse = runCatching {
            authApi.refreshSession(
                url = "${cfg.normalizedBaseUrl}/auth/v1/token?grant_type=refresh_token",
                apiKey = cfg.anonKey.trim(),
                body = SupabaseRefreshTokenRequestDto(refreshToken = current.refreshToken),
            )
        }.getOrNull() ?: return null

        if (!refreshResponse.isSuccessful) return null
        val body = refreshResponse.body() ?: return null
        if (body.accessToken.isNullOrBlank()) return null

        val refreshed = body.toStoredSession(
            fallbackName = current.displayName,
            fallbackEmail = current.email,
        )
        sessionStore.saveSession(refreshed)
        return refreshed
    }

    private fun requireConfigured(): SupabaseAuthConfig {
        require(config.isConfigured) {
            "Konfigurasi Supabase belum diisi. Tambahkan SUPABASE_URL dan SUPABASE_ANON_KEY di local.properties."
        }
        return config
    }

    private suspend fun <T> executeNetworkCall(block: suspend () -> Response<T>): Response<T> =
        try {
            block()
        } catch (_: IOException) {
            throw IllegalStateException(
                "Tidak dapat terhubung ke server Supabase. Pastikan koneksi internet aktif saat masuk atau mengubah akun.",
            )
        }

    private fun SupabaseAuthResponseDto.toStoredSession(
        fallbackName: String,
        fallbackEmail: String,
    ): StoredAuthSession {
        val token = accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Token autentikasi tidak diterima dari server.")
        val uid = user?.id ?: rootUserId ?: fallbackEmail
        val resolvedEmail = user?.email ?: rootEmail ?: fallbackEmail
        val resolvedName = extractDisplayName(user?.userMetadata)
            ?: extractDisplayName(rootUserMetadata)
            ?: fallbackName
        val nowSec = System.currentTimeMillis() / 1000L
        val resolvedExpiresAt = expiresAt ?: (nowSec + (expiresIn ?: 3600L))

        return StoredAuthSession(
            userId = uid,
            displayName = resolvedName,
            email = resolvedEmail,
            accessToken = token,
            refreshToken = refreshToken.orEmpty(),
            expiresAtEpochSec = resolvedExpiresAt,
        )
    }

    private fun extractDisplayName(metadata: Map<String, Any?>?): String? {
        if (metadata == null) return null
        val raw = metadata["full_name"] ?: metadata["name"] ?: metadata["display_name"]
        return raw?.toString()?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun deriveNameFromEmail(email: String): String =
        email.substringBefore('@')
            .replace('.', ' ')
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "Pengguna" }

    private fun parseSupabaseError(response: Response<*>, fallback: String): String {
        val rawError = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
        val parsed = runCatching { gson.fromJson(rawError, SupabaseErrorDto::class.java) }.getOrNull()
        val detail = listOfNotNull(
            parsed?.msg,
            parsed?.errorDescription,
            parsed?.message,
            parsed?.error,
        ).firstOrNull { it.isNotBlank() }?.trim()

        val lowered = (detail ?: rawError).lowercase()
        return when {
            lowered.contains("invalid login credentials") -> "Email atau kata sandi salah."
            lowered.contains("email not confirmed") -> "Email belum diverifikasi. Silakan cek kotak masuk emailmu terlebih dahulu."
            lowered.contains("user already registered") || lowered.contains("already been registered") ->
                "Email sudah terdaftar. Silakan pindah ke tab Masuk."
            lowered.contains("password should be at least") || lowered.contains("weak password") ->
                "Kata sandi terlalu lemah. Gunakan minimal $MIN_PASSWORD_LENGTH karakter."
            lowered.contains("rate limit") || response.code() == 429 ->
                "Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi."
            lowered.contains("invalid api key") || lowered.contains("apikey") ->
                "Kunci API Supabase (SUPABASE_ANON_KEY) tidak valid."
            !detail.isNullOrBlank() -> detail
            else -> "$fallback (HTTP ${response.code()})"
        }
    }

    companion object {
        const val MIN_PASSWORD_LENGTH: Int = 6
        const val RESET_PASSWORD_REDIRECT_URI: String = "catatrapi://reset-password"
        private val EMAIL_REGEX = Regex("""^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$""")

        fun validateDisplayName(rawName: String): String {
            val trimmed = rawName.trim()
            require(trimmed.length >= 2) { "Nama minimal 2 karakter." }
            require(trimmed.length <= 60) { "Nama maksimal 60 karakter." }
            return trimmed
        }

        fun validateEmail(rawEmail: String): String {
            val normalized = rawEmail.trim().lowercase()
            require(EMAIL_REGEX.matches(normalized)) { "Format email tidak valid." }
            return normalized
        }

        fun validatePassword(password: String) {
            require(password.length >= MIN_PASSWORD_LENGTH) {
                "Kata sandi minimal $MIN_PASSWORD_LENGTH karakter."
            }
        }
    }
}
