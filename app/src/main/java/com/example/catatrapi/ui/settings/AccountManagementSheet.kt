package com.example.catatrapi.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.UserProfile
import com.example.catatrapi.ui.auth.FigmaDarkInputField
import com.example.catatrapi.ui.auth.FigmaPillButton
import com.example.catatrapi.ui.components.CatatRapiOutlinedButton
import com.example.catatrapi.ui.theme.catatColors

/**
 * Sheet Kelola Akun di Pengaturan sesuai bahasa desain Figma gelap (#0B0B0D / #1C1C1F / #B2F45B):
 * - Tab Profil: Ubah Nama Lengkap & Email (sinkron ke Supabase Auth & cache sesi lokal)
 * - Tab Password: Ubah Password baru dengan indikator kecocokan
 * - Aksi bawah: pintasan Cadangan Lokal Terenkripsi & tombol Keluar (Logout)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountManagementSheet(
    profile: UserProfile?,
    isBusy: Boolean,
    passwordUpdatedSuccess: Boolean,
    onConsumePasswordUpdated: () -> Unit,
    onDismiss: () -> Unit,
    onUpdateProfile: (displayName: String, email: String) -> Unit,
    onChangePassword: (newPassword: String, confirmPassword: String) -> Unit,
    onOpenEncryptedBackup: () -> Unit,
    onLogout: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Profil, 1 = Password
    var displayName by remember(profile) { mutableStateOf(profile?.displayName.orEmpty()) }
    var email by remember(profile) { mutableStateOf(profile?.email.orEmpty()) }

    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(passwordUpdatedSuccess) {
        if (passwordUpdatedSuccess) {
            newPassword = ""
            confirmPassword = ""
            localError = null
            onConsumePasswordUpdated()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.background,
        contentColor = colors.text,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Kelola Akun",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.text,
            )

            Text(
                text = "Perubahan nama, email, atau password disinkronkan ke akun Supabase. Catatan keuangan tetap tersimpan lokal di perangkatmu.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        localError = null
                    },
                    enabled = !isBusy,
                    label = { Text("Edit Profil") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        localError = null
                    },
                    enabled = !isBusy,
                    label = { Text("Ubah Password") },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.lime,
                    )
                    Text(
                        text = "Menyimpan perubahan ke server…",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }

            if (selectedTab == 0) {
                FigmaDarkInputField(
                    label = "Nama lengkap",
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        localError = null
                    },
                    placeholder = "Nama tampilan",
                    enabled = !isBusy,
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
                        localError = null
                    },
                    placeholder = "nama@email.com",
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                )

                localError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }

                FigmaPillButton(
                    text = if (isBusy) "Menyimpan…" else "Simpan profil",
                    containerColor = colors.lime,
                    contentColor = colors.onAccent,
                    enabled = !isBusy && displayName.trim().length >= 2 && email.isNotBlank(),
                    onClick = {
                        localError = null
                        onUpdateProfile(displayName, email)
                    },
                )
            } else {
                FigmaDarkInputField(
                    label = "Password baru",
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localError = null
                    },
                    placeholder = "Minimal 6 karakter",
                    enabled = !isBusy,
                    isPassword = true,
                    passwordVisible = newPasswordVisible,
                    onTogglePasswordVisible = { newPasswordVisible = !newPasswordVisible },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                )

                FigmaDarkInputField(
                    label = "Konfirmasi password baru",
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                    },
                    placeholder = "Ulangi password baru",
                    enabled = !isBusy,
                    isPassword = true,
                    passwordVisible = confirmPasswordVisible,
                    onTogglePasswordVisible = { confirmPasswordVisible = !confirmPasswordVisible },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                )

                if (newPassword.isNotEmpty() && newPassword == confirmPassword) {
                    Text(
                        text = "✓ Kedua password sudah cocok.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.success,
                    )
                }

                localError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }

                FigmaPillButton(
                    text = if (isBusy) "Memperbarui…" else "Simpan password",
                    containerColor = colors.lime,
                    contentColor = colors.onAccent,
                    enabled = !isBusy && newPassword.length >= 6 && confirmPassword.isNotEmpty(),
                    onClick = {
                        if (newPassword != confirmPassword) {
                            localError = "Konfirmasi password baru tidak cocok."
                        } else {
                            localError = null
                            onChangePassword(newPassword, confirmPassword)
                        }
                    },
                )
            }

            HorizontalDivider(color = colors.outline)

            CatatRapiOutlinedButton(
                text = "Ekspor / Impor Cadangan Lokal",
                enabled = !isBusy,
                onClick = {
                    onDismiss()
                    onOpenEncryptedBackup()
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .clickable(enabled = !isBusy) { showLogoutConfirm = true },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Keluar dari akun",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.error,
                    )
                }
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Keluar dari akun?",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
            },
            text = {
                Text(
                    text = "Catatan keuangan lokalmu tetap tersimpan aman di perangkat. Kamu bisa masuk kembali kapan saja menggunakan email dan password akunmu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        onDismiss()
                        onLogout()
                    },
                ) {
                    Text("Keluar", color = colors.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Batal", color = colors.muted)
                }
            },
        )
    }
}
