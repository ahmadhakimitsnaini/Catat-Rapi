package com.example.catatrapi.ui.auth

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catatrapi.R
import com.example.catatrapi.ui.theme.catatColors
import kotlinx.coroutines.delay

/**
 * Rangkaian layar Autentikasi sesuai desain Figma:
 * Welcome -> Daftar / Masuk -> Verifikasi Email (OTP 6 digit) -> Lupa Password -> Tautan Reset Terkirim
 * -> Atur Ulang Password -> Password Diperbarui.
 */
@Composable
fun AuthScreen(
    viewModel: AuthViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.catatColors
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = colors.lime)
            }
            return@Box
        }

        when (uiState.step) {
            AuthScreenStep.WELCOME -> WelcomeAuthContent(
                onRegisterClick = { viewModel.navigateTo(AuthScreenStep.REGISTER) },
                onLoginClick = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
            )
            AuthScreenStep.LOGIN -> LoginAuthContent(
                isSubmitting = uiState.isSubmitting,
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage,
                onLogin = viewModel::login,
                onForgotPasswordClick = { viewModel.navigateTo(AuthScreenStep.FORGOT_PASSWORD) },
                onRegisterClick = { viewModel.navigateTo(AuthScreenStep.REGISTER) },
                onClearMessages = viewModel::clearMessages,
            )
            AuthScreenStep.REGISTER -> RegisterAuthContent(
                isSubmitting = uiState.isSubmitting,
                errorMessage = uiState.errorMessage,
                onRegister = viewModel::register,
                onOpenPrivacyPolicy = { showPrivacyPolicyDialog = true },
                onLoginClick = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
                onClearMessages = viewModel::clearMessages,
            )
            AuthScreenStep.VERIFY_EMAIL -> VerifyEmailOtpContent(
                email = uiState.pendingEmail,
                isSubmitting = uiState.isSubmitting,
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage,
                onBack = { viewModel.navigateTo(AuthScreenStep.REGISTER) },
                onVerify = viewModel::verifyEmailOtp,
                onResend = viewModel::resendSignupOtp,
                onClearMessages = viewModel::clearMessages,
            )
            AuthScreenStep.FORGOT_PASSWORD -> ForgotPasswordContent(
                initialEmail = uiState.pendingEmail,
                isSubmitting = uiState.isSubmitting,
                errorMessage = uiState.errorMessage,
                onBack = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
                onSendReset = viewModel::sendPasswordReset,
                onClearMessages = viewModel::clearMessages,
            )
            AuthScreenStep.RESET_LINK_SENT -> ResetLinkSentContent(
                email = uiState.pendingEmail,
                isSubmitting = uiState.isSubmitting,
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage,
                onBack = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
                onResend = viewModel::resendPasswordReset,
            )
            AuthScreenStep.RESET_PASSWORD -> ResetPasswordScreenContent(
                isSubmitting = uiState.isSubmitting,
                errorMessage = uiState.errorMessage,
                onBack = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
                onSavePassword = viewModel::submitNewPassword,
                onClearMessages = viewModel::clearMessages,
            )
            AuthScreenStep.PASSWORD_UPDATED -> PasswordUpdatedScreenContent(
                buttonLabel = "Kembali ke Masuk",
                onBack = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
                onDone = { viewModel.navigateTo(AuthScreenStep.LOGIN) },
            )
        }
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Kebijakan Privasi CatatRapi",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
            },
            text = {
                Text(
                    text = "Akun Supabase hanya digunakan untuk identitas profil (nama & email) serta autentikasi. Seluruh data dompet, transaksi, target tabungan, dan portofolio tetap disimpan secara lokal dan terenkripsi SQLCipher + Android Keystore di perangkatmu — tidak pernah dikirim ke server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyPolicyDialog = false }) {
                    Text("Mengerti", color = colors.lime, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun WelcomeAuthContent(
    onRegisterClick: () -> Unit,
    onLoginClick: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            CatatRapiBrandHeader()

            Image(
                painter = painterResource(id = R.drawable.img_welcome_wallet),
                contentDescription = "Ilustrasi CatatRapi",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp)),
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Setiap rupiah punya\ntujuan",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.text,
                )
                Text(
                    text = "Catat, rencanakan, dan rapikan keuangan dengan caramu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
                Text(
                    text = "Buat akun atau masuk untuk identitasmu. Setelah masuk, semua fitur tetap berjalan offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FigmaPillButton(
                    text = "Daftar",
                    containerColor = colors.lime,
                    contentColor = colors.onAccent,
                    onClick = onRegisterClick,
                )
                FigmaPillButton(
                    text = "Masuk",
                    containerColor = colors.lavender,
                    contentColor = colors.onAccent,
                    onClick = onLoginClick,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        AuthPrivacyFooter(text = "Data keuanganmu tetap tersimpan di perangkat.")
    }
}

@Composable
private fun LoginAuthContent(
    isSubmitting: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onLogin: (email: String, password: String) -> Unit,
    onForgotPasswordClick: () -> Unit,
    onRegisterClick: () -> Unit,
    onClearMessages: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CatatRapiBrandHeader()

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Selamat datang\nkembali",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
        )

        Text(
            text = "Masuk untuk identitas akunmu. Catatan keuangan tetap di perangkat.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )

        FigmaDarkInputField(
            label = "Email",
            value = email,
            onValueChange = {
                email = it
                onClearMessages()
            },
            placeholder = "nama@email.com",
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )

        FigmaDarkInputField(
            label = "Password",
            value = password,
            onValueChange = {
                password = it
                onClearMessages()
            },
            placeholder = "••••••••••",
            enabled = !isSubmitting,
            isPassword = true,
            passwordVisible = passwordVisible,
            onTogglePasswordVisible = { passwordVisible = !passwordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Lupa password?",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.lime,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isSubmitting, onClick = onForgotPasswordClick)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }

        AuthFeedbackBanners(infoMessage = infoMessage, errorMessage = errorMessage)

        FigmaPillButton(
            text = if (isSubmitting) "Memverifikasi…" else "Masuk",
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            enabled = !isSubmitting && email.isNotBlank() && password.isNotEmpty(),
            onClick = { onLogin(email, password) },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Belum punya akun? ",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Text(
                text = "Daftar",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.lime,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isSubmitting, onClick = onRegisterClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun RegisterAuthContent(
    isSubmitting: Boolean,
    errorMessage: String?,
    onRegister: (
        displayName: String,
        email: String,
        password: String,
        confirmPassword: String,
        acceptedPrivacyPolicy: Boolean,
    ) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onLoginClick: () -> Unit,
    onClearMessages: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    var displayName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var acceptedPolicy by rememberSaveable { mutableStateOf(true) }

    val strength = remember(password) { evaluatePasswordStrength(password) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CatatRapiBrandHeader()

        Text(
            text = "Buat akun",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
        )

        Text(
            text = "Untuk identitas akunmu. Catatan keuangan tetap tersimpan lokal.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )

        FigmaDarkInputField(
            label = "Nama lengkap",
            value = displayName,
            onValueChange = {
                displayName = it
                onClearMessages()
            },
            placeholder = "Anggun Sonya",
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )

        FigmaDarkInputField(
            label = "Email",
            value = email,
            onValueChange = {
                email = it
                onClearMessages()
            },
            placeholder = "nama@email.com",
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )

        FigmaDarkInputField(
            label = "Password",
            value = password,
            onValueChange = {
                password = it
                onClearMessages()
            },
            placeholder = "Minimal 6 karakter",
            enabled = !isSubmitting,
            isPassword = true,
            passwordVisible = passwordVisible,
            onTogglePasswordVisible = { passwordVisible = !passwordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next,
            ),
        )

        if (password.isNotEmpty()) {
            PasswordStrengthIndicator(strength = strength)
        }

        FigmaDarkInputField(
            label = "Konfirmasi password",
            value = confirmPassword,
            onValueChange = {
                confirmPassword = it
                onClearMessages()
            },
            placeholder = "Ulangi password",
            enabled = !isSubmitting,
            isPassword = true,
            passwordVisible = confirmPasswordVisible,
            onTogglePasswordVisible = { confirmPasswordVisible = !confirmPasswordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(
                checked = acceptedPolicy,
                onCheckedChange = {
                    acceptedPolicy = it
                    onClearMessages()
                },
                enabled = !isSubmitting,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.lime,
                    checkmarkColor = colors.onAccent,
                    uncheckedColor = colors.outline,
                ),
            )
            val annotated = buildAnnotatedString {
                withStyle(SpanStyle(color = colors.muted)) {
                    append("Saya menyetujui ")
                }
                withStyle(SpanStyle(color = colors.lime, fontWeight = FontWeight.Medium)) {
                    append("Kebijakan Privasi.")
                }
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenPrivacyPolicy)
                    .padding(vertical = 4.dp),
            )
        }

        AuthFeedbackBanners(infoMessage = null, errorMessage = errorMessage)

        FigmaPillButton(
            text = if (isSubmitting) "Mendaftarkan…" else "Daftar",
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            enabled = !isSubmitting &&
                displayName.isNotBlank() &&
                email.isNotBlank() &&
                password.isNotEmpty() &&
                confirmPassword.isNotEmpty() &&
                acceptedPolicy,
            onClick = {
                onRegister(displayName, email, password, confirmPassword, acceptedPolicy)
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sudah punya akun? ",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Text(
                text = "Masuk",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.lime,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isSubmitting, onClick = onLoginClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun VerifyEmailOtpContent(
    email: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onBack: () -> Unit,
    onVerify: (otpCode: String) -> Unit,
    onResend: () -> Unit,
    onClearMessages: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    var otpCode by rememberSaveable { mutableStateOf("") }
    var countdownSec by rememberSaveable { mutableIntStateOf(45) }

    LaunchedEffect(countdownSec) {
        if (countdownSec > 0) {
            delay(1_000L)
            countdownSec--
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        AuthSubTopBar(title = "Verifikasi email", onBack = onBack)

        LimeIconBadge(iconRes = R.drawable.ic_lucide_mail)

        Text(
            text = "Verifikasi email",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
        )

        Text(
            text = "Masukkan 6 digit kode yang dikirim ke emailmu.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )

        Text(
            text = email,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
        )

        // 6 kotak OTP sesuai Figma `Verifikasi Email.png`
        BasicTextField(
            value = otpCode,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(6)
                otpCode = digits
                onClearMessages()
            },
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            cursorBrush = SolidColor(colors.lime),
            decorationBox = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(6) { index ->
                        val ch = otpCode.getOrNull(index)
                        val isFocused = otpCode.length == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.92f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.card)
                                .border(
                                    width = if (isFocused) 1.5.dp else 1.dp,
                                    color = if (isFocused) colors.lime else colors.outline,
                                    shape = RoundedCornerShape(14.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ch?.toString() ?: "•",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (ch != null) colors.text else colors.muted,
                            )
                        }
                    }
                }
            },
        )

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (countdownSec > 0) {
                val formatted = "00:${countdownSec.toString().padStart(2, '0')}"
                Text(
                    text = "Kirim ulang dalam $formatted",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                Text(
                    text = "Kirim ulang kode",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.lime,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isSubmitting) {
                            countdownSec = 45
                            onResend()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        AuthFeedbackBanners(infoMessage = infoMessage, errorMessage = errorMessage)

        FigmaPillButton(
            text = if (isSubmitting) "Memverifikasi…" else "Verifikasi",
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            enabled = !isSubmitting && otpCode.length == 6,
            onClick = { onVerify(otpCode) },
        )

        AuthPrivacyFooter(text = "Verifikasi butuh internet. Setelah masuk, data keuanganmu tetap aman di perangkat.")
    }
}

@Composable
private fun ForgotPasswordContent(
    initialEmail: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSendReset: (email: String) -> Unit,
    onClearMessages: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    var email by rememberSaveable { mutableStateOf(initialEmail) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        AuthSubTopBar(title = "Lupa password", onBack = onBack)

        LimeIconBadge(iconRes = R.drawable.ic_lucide_key)

        Text(
            text = "Lupa password?",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
        )

        Text(
            text = "Masukkan email akunmu. Kami akan mengirim tautan untuk membuat password baru.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )

        FigmaDarkInputField(
            label = "Email",
            value = email,
            onValueChange = {
                email = it
                onClearMessages()
            },
            placeholder = "nama@email.com",
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
            ),
        )

        AuthFeedbackBanners(infoMessage = null, errorMessage = errorMessage)

        FigmaPillButton(
            text = if (isSubmitting) "Mengirim tautan…" else "Kirim tautan reset",
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            enabled = !isSubmitting && email.isNotBlank(),
            onClick = { onSendReset(email) },
        )

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = "Kembali ke Masuk",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.lime,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isSubmitting, onClick = onBack)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        AuthPrivacyFooter(text = "Reset hanya untuk identitas akun. Catatan keuangan tidak dikirim ke server.")
    }
}

@Composable
private fun ResetLinkSentContent(
    email: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onBack: () -> Unit,
    onResend: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AuthSubTopBar(title = "Pemulihan akun", onBack = onBack)

        Spacer(modifier = Modifier.height(12.dp))

        LimeIconBadge(iconRes = R.drawable.ic_lucide_mail_check)

        Text(
            text = "Tautan reset telah\ndikirim",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
            textAlign = TextAlign.Center,
        )

        Text(
            text = "Periksa kotak masuk atau folder spam pada email berikut.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )

        Text(
            text = email,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
            textAlign = TextAlign.Center,
        )

        Text(
            text = "Buka tautan di email untuk mengatur ulang password akunmu.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )

        AuthFeedbackBanners(infoMessage = infoMessage, errorMessage = errorMessage)

        FigmaPillButton(
            text = "Kembali ke Masuk",
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            onClick = onBack,
        )

        Text(
            text = "Belum menerima email?",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )

        Text(
            text = if (isSubmitting) "Mengirim ulang…" else "Kirim ulang tautan",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.lime,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !isSubmitting, onClick = onResend)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )

        Spacer(modifier = Modifier.height(8.dp))

        AuthPrivacyFooter(text = "Catatan keuangan tetap di perangkat selama pemulihan akun.")
    }
}

/**
 * Layar "Atur ulang password" sesuai Figma (`Atur Ulang Password.png`).
 * Dapat dipakai baik dari alur Auth maupun dari Pengaturan → Kelola Akun → Ubah Password.
 */
@Composable
fun ResetPasswordScreenContent(
    isSubmitting: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSavePassword: (newPassword: String, confirmPassword: String) -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    val strength = remember(newPassword) { evaluatePasswordStrength(newPassword) }
    val passwordsMatch = newPassword.isNotEmpty() && newPassword == confirmPassword

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AuthSubTopBar(title = "Atur ulang password", onBack = onBack)

        Text(
            text = "Buat password baru",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
        )

        Text(
            text = "Pilih password yang berbeda dari sebelumnya untuk identitas akunmu.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )

        FigmaDarkInputField(
            label = "Password baru",
            value = newPassword,
            onValueChange = {
                newPassword = it
                onClearMessages()
            },
            placeholder = "Minimal 8 karakter",
            enabled = !isSubmitting,
            isPassword = true,
            passwordVisible = newPasswordVisible,
            onTogglePasswordVisible = { newPasswordVisible = !newPasswordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next,
            ),
        )

        if (newPassword.isNotEmpty()) {
            PasswordStrengthIndicator(strength = strength)
        }

        Text(
            text = "Minimal 8 karakter. Gabungkan huruf besar, huruf kecil, dan angka.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )

        FigmaDarkInputField(
            label = "Konfirmasi password baru",
            value = confirmPassword,
            onValueChange = {
                confirmPassword = it
                onClearMessages()
            },
            placeholder = "Ulangi password baru",
            enabled = !isSubmitting,
            isPassword = true,
            passwordVisible = confirmPasswordVisible,
            onTogglePasswordVisible = { confirmPasswordVisible = !confirmPasswordVisible },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        )

        if (passwordsMatch) {
            Text(
                text = "✓ Kedua password sudah cocok.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.success,
            )
        }

        AuthFeedbackBanners(infoMessage = null, errorMessage = errorMessage)

        FigmaPillButton(
            text = if (isSubmitting) "Menyimpan…" else "Simpan password",
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            enabled = !isSubmitting && newPassword.length >= 6 && passwordsMatch,
            onClick = { onSavePassword(newPassword, confirmPassword) },
        )

        AuthPrivacyFooter(text = "Perubahan password tidak mengubah catatan keuangan di perangkat.")
    }
}

/**
 * Layar "Password diperbarui" sesuai Figma (`Password Diperbarui.png`).
 */
@Composable
fun PasswordUpdatedScreenContent(
    buttonLabel: String,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AuthSubTopBar(title = "Password diperbarui", onBack = onBack)

        Spacer(modifier = Modifier.weight(0.7f))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.successBg,
            modifier = Modifier.size(76.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_check_circle),
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Password berhasil\ndiperbarui",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.text,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Gunakan password barumu saat masuk kembali ke CatatRapi.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(28.dp))

        FigmaPillButton(
            text = buttonLabel,
            containerColor = colors.lime,
            contentColor = colors.onAccent,
            onClick = onDone,
        )

        Spacer(modifier = Modifier.height(20.dp))

        AuthPrivacyFooter(text = "Catatan keuangan di perangkat tetap seperti sebelumnya.")

        Spacer(modifier = Modifier.weight(1f))
    }
}

// ── Komponen Bersama Gaya Figma Auth ──────────────────────────────────────────────

@Composable
private fun CatatRapiBrandHeader() {
    val colors = MaterialTheme.catatColors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.lime,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_notebook_pen),
                    contentDescription = "CatatRapi",
                    tint = colors.onAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = "CatatRapi",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.text,
        )
    }
}

@Composable
private fun AuthSubTopBar(
    title: String,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_arrow_left),
                contentDescription = "Kembali",
                tint = colors.text,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
        )
    }
}

@Composable
private fun LimeIconBadge(@DrawableRes iconRes: Int) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.lime,
        modifier = Modifier.size(72.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
internal fun FigmaDarkInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisible: (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = if (isPassword) 8.dp else 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
                    cursorBrush = SolidColor(colors.lime),
                    visualTransformation = if (isPassword && !passwordVisible) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    keyboardOptions = keyboardOptions,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (value.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.muted.copy(alpha = 0.6f),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }

            if (isPassword && onTogglePasswordVisible != null) {
                IconButton(
                    onClick = onTogglePasswordVisible,
                    enabled = enabled,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (passwordVisible) R.drawable.ic_lucide_eye else R.drawable.ic_lucide_eye_off,
                        ),
                        contentDescription = if (passwordVisible) "Sembunyikan password" else "Tampilkan password",
                        tint = colors.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun FigmaPillButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(28.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun AuthFeedbackBanners(
    infoMessage: String?,
    errorMessage: String?,
) {
    val colors = MaterialTheme.catatColors
    infoMessage?.let { msg ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.successBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.success,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
    errorMessage?.let { err ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.errorBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
private fun AuthPrivacyFooter(text: String) {
    val colors = MaterialTheme.catatColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_lucide_shield_check),
            contentDescription = null,
            tint = colors.lime,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 17.sp),
            color = colors.muted,
        )
    }
}

private data class PasswordStrength(
    val progress: Float,
    val label: String,
    val isStrong: Boolean,
    val isMedium: Boolean,
)

private fun evaluatePasswordStrength(password: String): PasswordStrength {
    val hasUpper = password.any { it.isUpperCase() }
    val hasLower = password.any { it.isLowerCase() }
    val hasDigit = password.any { it.isDigit() }
    val hasSymbol = password.any { !it.isLetterOrDigit() }

    val score = listOf(
        password.length >= 6,
        password.length >= 8,
        hasUpper && hasLower,
        hasDigit,
        hasSymbol,
    ).count { it }

    return when {
        password.length < 6 -> PasswordStrength(
            progress = 0.25f,
            label = "Lemah · minimal 6 karakter.",
            isStrong = false,
            isMedium = false,
        )
        score >= 4 -> PasswordStrength(
            progress = 0.85f,
            label = "Kuat · kombinasi huruf besar, kecil, dan angka.",
            isStrong = true,
            isMedium = false,
        )
        else -> PasswordStrength(
            progress = 0.55f,
            label = "Sedang · tambahkan huruf besar & angka agar lebih kuat.",
            isStrong = false,
            isMedium = true,
        )
    }
}

@Composable
private fun PasswordStrengthIndicator(strength: PasswordStrength) {
    val colors = MaterialTheme.catatColors
    val barColor = when {
        strength.isStrong -> colors.success
        strength.isMedium -> colors.warning
        else -> colors.error
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            progress = { strength.progress },
            color = barColor,
            trackColor = colors.outline,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        Text(
            text = strength.label,
            style = MaterialTheme.typography.labelSmall,
            color = barColor,
        )
    }
}
