package com.example.catatrapi.data.local.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.catatrapi.domain.model.AuthSessionState
import com.example.catatrapi.domain.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class StoredAuthSession(
    val userId: String,
    val displayName: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
)

/**
 * Penyimpanan sesi & token Supabase Auth terenkripsi (NFR-S3) berbasis Android Keystore.
 * Setelah pengguna berhasil login secara online, sesi ini memungkinkan aplikasi tetap
 * berfungsi penuh secara offline tanpa perlu login ulang.
 */
@Singleton
class EncryptedAuthSessionStore(
    private val dataStore: DataStore<Preferences>,
    private val cryptoCipher: CryptoCipher,
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        cryptoManager: KeystoreCryptoManager,
    ) : this(
        dataStore = PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(DATASTORE_FILE_NAME) },
        ),
        cryptoCipher = cryptoManager,
    )

    fun observeAuthSession(): Flow<AuthSessionState> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs -> prefs.toStoredSessionOrNull() }
            .map { stored ->
                if (stored == null) {
                    AuthSessionState(profile = null, isLoggedIn = false)
                } else {
                    AuthSessionState(
                        profile = UserProfile(
                            userId = stored.userId,
                            displayName = stored.displayName,
                            email = stored.email,
                        ),
                        isLoggedIn = true,
                    )
                }
            }
            .distinctUntilChanged()

    suspend fun getStoredSession(): StoredAuthSession? =
        dataStore.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .first()
            .toStoredSessionOrNull()

    suspend fun saveSession(session: StoredAuthSession) {
        dataStore.edit { prefs ->
            prefs[KEY_USER_ID] = cryptoCipher.encryptString(session.userId)
            prefs[KEY_DISPLAY_NAME] = cryptoCipher.encryptString(session.displayName)
            prefs[KEY_EMAIL] = cryptoCipher.encryptString(session.email)
            prefs[KEY_ACCESS_TOKEN] = cryptoCipher.encryptString(session.accessToken)
            prefs[KEY_REFRESH_TOKEN] = cryptoCipher.encryptString(session.refreshToken)
            prefs[KEY_EXPIRES_AT] = cryptoCipher.encryptString(session.expiresAtEpochSec.toString())
        }
    }

    suspend fun updateProfile(displayName: String, email: String) {
        dataStore.edit { prefs ->
            prefs[KEY_DISPLAY_NAME] = cryptoCipher.encryptString(displayName)
            prefs[KEY_EMAIL] = cryptoCipher.encryptString(email)
        }
    }

    suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_DISPLAY_NAME)
            prefs.remove(KEY_EMAIL)
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_REFRESH_TOKEN)
            prefs.remove(KEY_EXPIRES_AT)
        }
    }

    private fun Preferences.toStoredSessionOrNull(): StoredAuthSession? {
        val userId = this[KEY_USER_ID]?.let { cryptoCipher.decryptStringOrNull(it) } ?: return null
        val displayName = this[KEY_DISPLAY_NAME]?.let { cryptoCipher.decryptStringOrNull(it) } ?: return null
        val email = this[KEY_EMAIL]?.let { cryptoCipher.decryptStringOrNull(it) } ?: return null
        val accessToken = this[KEY_ACCESS_TOKEN]?.let { cryptoCipher.decryptStringOrNull(it) } ?: return null
        val refreshToken = this[KEY_REFRESH_TOKEN]?.let { cryptoCipher.decryptStringOrNull(it) } ?: ""
        val expiresAt = this[KEY_EXPIRES_AT]?.let { cryptoCipher.decryptStringOrNull(it)?.toLongOrNull() } ?: 0L

        if (userId.isBlank() || email.isBlank() || accessToken.isBlank()) return null

        return StoredAuthSession(
            userId = userId,
            displayName = displayName,
            email = email,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
        )
    }

    companion object {
        const val DATASTORE_FILE_NAME = "catatrapi_auth_session"
        private val KEY_USER_ID = stringPreferencesKey("auth_user_id")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("auth_display_name")
        private val KEY_EMAIL = stringPreferencesKey("auth_email")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("auth_access_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("auth_refresh_token")
        private val KEY_EXPIRES_AT = stringPreferencesKey("auth_expires_at")
    }
}
