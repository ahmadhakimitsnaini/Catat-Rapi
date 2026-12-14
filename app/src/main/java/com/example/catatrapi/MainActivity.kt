package com.example.catatrapi

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catatrapi.domain.repository.AuthRepository
import com.example.catatrapi.domain.repository.FinancialPreferencesRepository
import com.example.catatrapi.ui.auth.BiometricAuthManager
import com.example.catatrapi.ui.auth.LockScreen
import com.example.catatrapi.ui.navigation.CatatRapiAppRoot
import com.example.catatrapi.ui.splash.CatatRapiSplashScreen
import com.example.catatrapi.ui.theme.CatatRapiTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var financialPreferencesRepository: FinancialPreferencesRepository

    @Inject
    lateinit var authRepository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handlePasswordRecoveryDeepLink(intent)

        // Dark-only edge-to-edge system bars selaras dengan latar #0B0B0D Figma
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        // NFR-S4: Lindungi layar finansial dari screenshot dan tampilan recent apps
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )

        setContent {
            CatatRapiTheme {
                val settings by financialPreferencesRepository.observeSettings()
                    .collectAsStateWithLifecycle(initialValue = null)

                var isUnlocked by rememberSaveable { mutableStateOf(false) }
                var wasBiometricEnabled by rememberSaveable { mutableStateOf<Boolean?>(null) }
                var lastBackgroundAt by rememberSaveable { mutableStateOf<Long?>(null) }
                var authError by remember { mutableStateOf<String?>(null) }
                var hasSplashFinished by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    if (!hasSplashFinished) {
                        delay(900L)
                        hasSplashFinished = true
                    }
                }

                val currentSettings = settings

                LaunchedEffect(currentSettings?.biometricLockEnabled) {
                    val active = currentSettings ?: return@LaunchedEffect
                    if (!active.biometricLockEnabled) {
                        isUnlocked = true
                    } else if (wasBiometricEnabled == false) {
                        // Pengguna baru mengaktifkan kunci biometrik dari dalam sesi aktif; jangan kunci mendadak di tengah sesi.
                        isUnlocked = true
                    }
                    wasBiometricEnabled = active.biometricLockEnabled
                }

                val isLockRequired = currentSettings != null &&
                        currentSettings.biometricLockEnabled &&
                        !isUnlocked

                fun triggerPrompt() {
                    authError = null
                    BiometricAuthManager.authenticate(
                        activity = this@MainActivity,
                        onSuccess = {
                            isUnlocked = true
                            authError = null
                        },
                        onError = { message ->
                            authError = message
                        },
                    )
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, currentSettings?.biometricLockEnabled, currentSettings?.lockTimeoutSeconds) {
                    val observer = LifecycleEventObserver { _, event ->
                        val activeSettings = currentSettings ?: return@LifecycleEventObserver
                        when (event) {
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    lastBackgroundAt = System.currentTimeMillis()
                                }
                            }
                            Lifecycle.Event.ON_START -> {
                                val bgTime = lastBackgroundAt
                                if (bgTime != null && BiometricAuthManager.shouldLockAfterBackground(
                                        isEnabled = activeSettings.biometricLockEnabled,
                                        lastBackgroundMillis = bgTime,
                                        nowMillis = System.currentTimeMillis(),
                                        timeoutSeconds = activeSettings.lockTimeoutSeconds,
                                    )
                                ) {
                                    isUnlocked = false
                                }
                                lastBackgroundAt = null
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val showSplash = !hasSplashFinished || currentSettings == null

                LaunchedEffect(showSplash, isLockRequired) {
                    if (!showSplash && isLockRequired) {
                        triggerPrompt()
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val activeStage = when {
                        showSplash -> 0
                        isLockRequired -> 1
                        else -> 2
                    }
                    Crossfade(
                        targetState = activeStage,
                        animationSpec = tween(durationMillis = 260),
                        label = "app_root_stage",
                    ) { stage ->
                        when (stage) {
                            0 -> CatatRapiSplashScreen()
                            1 -> LockScreen(
                                errorMessage = authError,
                                onUnlockClick = { triggerPrompt() },
                            )
                            else -> CatatRapiAppRoot()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePasswordRecoveryDeepLink(intent)
    }

    /**
     * Menangkap deep link pemulihan password Supabase:
     * `catatrapi://reset-password#access_token=...&type=recovery`
     */
    private fun handlePasswordRecoveryDeepLink(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (!data.scheme.equals("catatrapi", ignoreCase = true) ||
            !data.host.equals("reset-password", ignoreCase = true)
        ) {
            return
        }
        val params = parseUriParams(data.fragment) + parseUriParams(data.encodedQuery)
        val accessToken = params["access_token"]
        if (!accessToken.isNullOrBlank()) {
            authRepository.acceptPasswordRecoveryToken(accessToken)
        }
    }

    private fun parseUriParams(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val key = Uri.decode(pair.substring(0, idx))
                val value = Uri.decode(pair.substring(idx + 1))
                key to value
            }
            .toMap()
    }
}
