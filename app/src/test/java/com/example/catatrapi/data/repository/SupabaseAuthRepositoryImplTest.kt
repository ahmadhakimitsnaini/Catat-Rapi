package com.example.catatrapi.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.catatrapi.data.local.security.EncryptedAuthSessionStore
import com.example.catatrapi.data.local.security.KeystoreCryptoManager
import com.example.catatrapi.data.remote.api.SupabaseAuthApi
import com.example.catatrapi.data.remote.api.SupabaseAuthConfig
import com.example.catatrapi.domain.model.RegisterOutcome
import com.google.gson.GsonBuilder
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class SupabaseAuthRepositoryImplTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var sessionStore: EncryptedAuthSessionStore
    private lateinit var repository: SupabaseAuthRepositoryImpl

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val gson = GsonBuilder().create()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(SupabaseAuthApi::class.java)

        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.newFolder(), "auth_session.preferences_pb") },
        )
        sessionStore = EncryptedAuthSessionStore(
            dataStore = dataStore,
            cryptoCipher = KeystoreCryptoManager(),
        )
        repository = SupabaseAuthRepositoryImpl(
            authApi = api,
            config = SupabaseAuthConfig(
                projectUrl = server.url("/").toString().trimEnd('/'),
                anonKey = "test-anon-key-123",
            ),
            sessionStore = sessionStore,
            gson = gson,
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun register_withImmediateSession_savesEncryptedSessionAndLogsIn() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "access_token": "acc-token-1",
                      "refresh_token": "ref-token-1",
                      "expires_in": 3600,
                      "user": {
                        "id": "uid-101",
                        "email": "anggun@email.com",
                        "user_metadata": { "full_name": "Anggun Sonya" }
                      }
                    }
                    """.trimIndent()
                )
        )

        val outcome = repository.register("Anggun Sonya", "ANGGUN@Email.com ", "Rahasia123")
        assertTrue(outcome is RegisterOutcome.SignedIn)
        val profile = (outcome as RegisterOutcome.SignedIn).profile
        assertEquals("uid-101", profile.userId)
        assertEquals("Anggun Sonya", profile.displayName)
        assertEquals("anggun@email.com", profile.email)

        val session = repository.observeAuthSession().first()
        assertTrue(session.isLoggedIn)
        assertEquals("Anggun Sonya", session.activeProfile?.displayName)

        val recorded = server.takeRequest()
        assertEquals("/auth/v1/signup", recorded.path)
        assertEquals("test-anon-key-123", recorded.getHeader("apikey"))
    }

    @Test
    fun register_withEmailConfirmation_andVerifyOtp_completesSignIn() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"uid-202","email":"anggun@email.com"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "access_token": "acc-otp-1",
                      "refresh_token": "ref-otp-1",
                      "user": {
                        "id": "uid-202",
                        "email": "anggun@email.com",
                        "user_metadata": { "full_name": "Anggun Sonya" }
                      }
                    }
                    """.trimIndent()
                )
        )

        val outcome = repository.register("Anggun Sonya", "anggun@email.com", "Rahasia123")
        assertTrue(outcome is RegisterOutcome.EmailConfirmationRequired)
        assertFalse(repository.getAuthSession().isLoggedIn)

        val verified = repository.verifyEmailOtp("anggun@email.com", "123456", fallbackName = "Anggun Sonya")
        assertEquals("Anggun Sonya", verified.displayName)
        assertTrue(repository.getAuthSession().isLoggedIn)

        assertEquals("/auth/v1/signup", server.takeRequest().path)
        assertEquals("/auth/v1/verify", server.takeRequest().path)
    }

    @Test
    fun login_mapsInvalidCredentialsErrorToIndonesianMessage() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error":"invalid_grant","error_description":"Invalid login credentials"}""")
        )

        try {
            repository.login("anggun@email.com", "salah123")
            fail("Seharusnya melempar IllegalStateException untuk kredensial salah.")
        } catch (e: IllegalStateException) {
            assertEquals("Email atau kata sandi salah.", e.message)
        }
    }

    @Test
    fun updateProfile_refreshesExpiredTokenOn401AndUpdatesCachedSession() = runTest {
        // 1. Login awal
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "access_token": "expired-token",
                      "refresh_token": "valid-refresh",
                      "user": {
                        "id": "uid-303",
                        "email": "anggun@email.com",
                        "user_metadata": { "full_name": "Anggun" }
                      }
                    }
                    """.trimIndent()
                )
        )
        repository.login("anggun@email.com", "Rahasia123")

        // 2. PUT /auth/v1/user pertama -> 401
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"msg":"JWT expired"}"""))
        // 3. POST /auth/v1/token?grant_type=refresh_token -> token baru
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "access_token": "fresh-token",
                      "refresh_token": "fresh-refresh",
                      "user": {
                        "id": "uid-303",
                        "email": "anggun@email.com",
                        "user_metadata": { "full_name": "Anggun" }
                      }
                    }
                    """.trimIndent()
                )
        )
        // 4. PUT /auth/v1/user ulang -> 200 dengan nama baru
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": "uid-303",
                      "email": "anggun@email.com",
                      "user_metadata": { "full_name": "Anggun Sonya" }
                    }
                    """.trimIndent()
                )
        )

        val updated = repository.updateProfile("Anggun Sonya", "anggun@email.com")
        assertEquals("Anggun Sonya", updated.displayName)
        assertEquals("Anggun Sonya", repository.getAuthSession().activeProfile?.displayName)
        assertEquals("fresh-token", sessionStore.getStoredSession()?.accessToken)
    }

    @Test
    fun sendPasswordReset_andOfflineSafeLogout_workAsExpected() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "access_token": "acc-logout-1",
                      "refresh_token": "ref-logout-1",
                      "user": { "id": "uid-404", "email": "anggun@email.com", "user_metadata": { "full_name": "Anggun" } }
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))

        repository.login("anggun@email.com", "Rahasia123")
        repository.sendPasswordResetEmail("anggun@email.com")

        // Meski endpoint /logout gagal (atau perangkat offline), sesi lokal tetap bersih
        repository.logout()
        val afterLogout = repository.getAuthSession()
        assertFalse(afterLogout.isLoggedIn)
        assertNull(afterLogout.activeProfile)
    }

    @Test
    fun passwordRecoveryDeepLink_updatesPasswordAndClearsPendingRecovery() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"uid-505","email":"anggun@email.com"}""")
        )

        repository.acceptPasswordRecoveryToken("recovery-jwt-token")
        assertTrue(repository.observePendingPasswordRecovery().first())

        repository.completePasswordRecovery("PasswordBaru123")
        assertFalse(repository.observePendingPasswordRecovery().first())

        val req = server.takeRequest()
        assertEquals("/auth/v1/user", req.path)
        assertEquals("Bearer recovery-jwt-token", req.getHeader("Authorization"))
    }
}
