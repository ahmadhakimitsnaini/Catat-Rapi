package com.example.catatrapi.domain.model

/**
 * Profil akun pengguna Supabase yang disinkronkan saat online dan di-cache terenkripsi secara lokal
 * agar aplikasi tetap berfungsi penuh secara offline setelah login.
 */
data class UserProfile(
    val userId: String,
    val displayName: String,
    val email: String,
)

/**
 * Status sesi autentikasi pengguna CatatRapi.
 */
data class AuthSessionState(
    val profile: UserProfile? = null,
    val isLoggedIn: Boolean = false,
) {
    val activeProfile: UserProfile? get() = if (isLoggedIn) profile else null
}

/**
 * Hasil pendaftaran akun Supabase:
 * - [SignedIn]: Supabase langsung mengembalikan sesi aktif (email confirmation nonaktif).
 * - [EmailConfirmationRequired]: Supabase meminta verifikasi email terlebih dahulu sebelum login.
 */
sealed interface RegisterOutcome {
    data class SignedIn(val profile: UserProfile) : RegisterOutcome
    data class EmailConfirmationRequired(val email: String) : RegisterOutcome
}
