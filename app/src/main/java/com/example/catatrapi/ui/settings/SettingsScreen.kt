package com.example.catatrapi.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.catatrapi.BuildConfig
import com.example.catatrapi.R
import com.example.catatrapi.data.local.export.EncryptedDatabaseBackupManager
import com.example.catatrapi.data.local.security.BackupEnvelopeCipher
import com.example.catatrapi.domain.model.FinancialSettings
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.ui.cashflow.WalletFormDialog
import com.example.catatrapi.ui.components.CatatRapiFilledButton
import com.example.catatrapi.ui.components.CatatRapiOutlinedButton
import com.example.catatrapi.ui.components.CatatRapiTopAppBar
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.onboarding.toReadableLabel
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal

/**
 * Layar Pengaturan penuh sesuai Figma (3:39166):
 * - Kartu atas #B2F45B (Akun opsional — placeholder sementara)
 * - Pengaturan aktif: Biometrik & PIN, Perlindungan layar, Buffer B_min, Buffer B_sweep, Kelola dompet
 * - Grup bawah: Ekspor / impor terenkripsi (placeholder sementara) & Privasi
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSaveBiometric: (enabled: Boolean, timeoutSeconds: Long) -> Unit,
    onSaveBuffers: (
        minimumBuffer: BigDecimal,
        sweepBufferOverride: BigDecimal?,
        dailyExpenseLimitOverride: BigDecimal?,
    ) -> Unit,
    onCreateWallet: (String, WalletType, BigDecimal) -> Unit,
    onUpdateWallet: (Long, String, WalletType) -> Unit,
    onArchiveWallet: (Long) -> Unit,
    onExportEncryptedBackup: (Uri, String) -> Unit = { _, _ -> },
    onImportEncryptedBackup: (Uri, String) -> Unit = { _, _ -> },
    onConsumeMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.catatColors
    var showBiometricSheet by remember { mutableStateOf(false) }
    var showBufferSheet by remember { mutableStateOf(false) }
    var showWalletsSheet by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingImportPassphrase by remember { mutableStateOf<String?>(null) }
    var editingWallet by remember { mutableStateOf<Wallet?>(null) }
    var showWalletFormDialog by remember { mutableStateOf(false) }
    var archivingWallet by remember { mutableStateOf<Wallet?>(null) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { uri ->
            val passphrase = pendingExportPassphrase
            pendingExportPassphrase = null
            if (uri != null && passphrase != null) {
                onExportEncryptedBackup(uri, passphrase)
            }
        },
    )

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            val passphrase = pendingImportPassphrase
            pendingImportPassphrase = null
            if (uri != null && passphrase != null) {
                onImportEncryptedBackup(uri, passphrase)
            }
        },
    )

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMessage()
        }
    }

    val settings = uiState.settings

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding(),
    ) {
        Box {
            CatatRapiTopAppBar(
                title = "Pengaturan",
                onBackClick = onBack,
                trailingIconRes = R.drawable.ic_lucide_ellipsis_vertical,
                trailingContentDescription = "Opsi lainnya",
                onTrailingClick = { showOverflowMenu = true },
                showProtectionStrip = true,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp, end = 12.dp),
            ) {
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Atur batas harian & buffer") },
                        onClick = {
                            showOverflowMenu = false
                            showBufferSheet = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Tentang CatatRapi") },
                        onClick = {
                            showOverflowMenu = false
                            infoDialog = "Tentang CatatRapi" to
                                "CatatRapi ${BuildConfig.VERSION_NAME} menyimpan seluruh catatan keuangan secara lokal di perangkat dengan enkripsi SQLCipher & Android Keystore."
                        },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Kartu Lime: Akun opsional (placeholder sementara sesuai keputusan user)
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.lime,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                infoDialog = "Akun Opsional (Segera Hadir)" to
                                    "Saat ini CatatRapi beroperasi 100% lokal tanpa akun agar privasi penuh tetap di perangkatmu. Fitur akun opsional dan cadangan terenkripsi akan hadir pada pembaruan berikutnya."
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_wallet),
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "CatatRapi",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = colors.onAccent,
                                    )
                                    Text(
                                        text = "Akun opsional · data lokal terenkripsi",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = colors.onAccent,
                                    )
                                }
                            }
                            Text(
                                text = "Kelola akun & cadangan lokal.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onAccent,
                            )
                        }
                    }
                }

                // 2. Kartu Utama: Keamanan, Buffer Finansial & Dompet
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_fingerprint,
                                title = "Biometrik & PIN",
                                subtitle = if (settings.biometricLockEnabled) {
                                    "Kunci ulang setelah ${formatTimeoutLabel(settings.lockTimeoutSeconds)}"
                                } else {
                                    "Ketuk untuk mengaktifkan kunci perangkat"
                                },
                                trailingValue = if (settings.biometricLockEnabled) "Aktif" else "Nonaktif",
                                onClick = { showBiometricSheet = true },
                            )
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_shield_check,
                                title = "Perlindungan layar",
                                subtitle = "Tidak tampil di recent apps",
                                trailingValue = "Aktif",
                                onClick = {
                                    infoDialog = "Perlindungan Layar Aktif" to
                                        "FLAG_SECURE aktif di seluruh layar keuangan CatatRapi untuk mencegah tangkapan layar dan menyembunyikan pratinjau di recent apps."
                                },
                            )
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_piggy_bank,
                                title = "Buffer minimum",
                                subtitle = "Mengurangi bebas pakai · B_min",
                                trailingValue = CurrencyFormatter.format(settings.minimumBuffer),
                                onClick = { showBufferSheet = true },
                            )
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_sliders_horizontal,
                                title = "Buffer Auto-Sweep",
                                subtitle = "Sisa aman setelah sweep · B_sweep",
                                trailingValue = settings.sweepBufferOverride?.let {
                                    CurrencyFormatter.format(it)
                                } ?: "Otomatis",
                                onClick = { showBufferSheet = true },
                            )
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_wallet,
                                title = "Kelola dompet",
                                subtitle = null,
                                trailingValue = "${uiState.wallets.size} aktif",
                                onClick = { showWalletsSheet = true },
                            )
                        }
                    }
                }

                // 3. Kartu Bawah: Ekspor/Impor Terenkripsi (NFR-S5) & Privasi
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_lock_keyhole,
                                title = "Ekspor / impor terenkripsi",
                                subtitle = "Cadangan lokal AES-256 dengan frasa sandi",
                                trailingValue = if (uiState.isBackupBusy) "Proses..." else null,
                                onClick = { showBackupSheet = true },
                            )
                            SettingsInfoRow(
                                iconRes = R.drawable.ic_lucide_shield_check,
                                title = "Privasi",
                                subtitle = "Kendali data tetap di tanganmu",
                                trailingValue = null,
                                onClick = {
                                    infoDialog = "Privasi Data Lokal" to
                                        "Seluruh transaksi, saldo dompet, target tabungan, dan portofolio dienkripsi lokal menggunakan SQLCipher dan Android Keystore. Tidak ada data finansial yang dikirim ke server mana pun."
                                },
                            )
                        }
                    }
                }

                // Footer versi
                item {
                    Text(
                        text = "CatatRapi ${BuildConfig.VERSION_NAME} · tersimpan lokal terenkripsi",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                }
            }
        }
    }

    if (showBiometricSheet) {
        BiometricSettingsSheet(
            currentSettings = settings,
            onDismiss = { showBiometricSheet = false },
            onSave = { enabled, timeoutSec ->
                showBiometricSheet = false
                onSaveBiometric(enabled, timeoutSec)
            },
        )
    }

    if (showBufferSheet) {
        BufferSettingsSheet(
            currentSettings = settings,
            onDismiss = { showBufferSheet = false },
            onSave = { minBuf, sweepBuf, dailyLimit ->
                showBufferSheet = false
                onSaveBuffers(minBuf, sweepBuf, dailyLimit)
            },
        )
    }

    if (showWalletsSheet) {
        ManageWalletsSheet(
            wallets = uiState.wallets,
            onDismiss = { showWalletsSheet = false },
            onAddWallet = {
                editingWallet = null
                showWalletFormDialog = true
            },
            onEditWallet = { wallet ->
                editingWallet = wallet
                showWalletFormDialog = true
            },
            onArchiveWallet = { wallet ->
                archivingWallet = wallet
            },
        )
    }

    if (showBackupSheet) {
        EncryptedBackupSheet(
            isBusy = uiState.isBackupBusy,
            onDismiss = { showBackupSheet = false },
            onRequestExport = { passphrase ->
                showBackupSheet = false
                pendingExportPassphrase = passphrase
                exportBackupLauncher.launch(EncryptedDatabaseBackupManager.suggestedBackupFileName())
            },
            onRequestImport = { passphrase ->
                showBackupSheet = false
                pendingImportPassphrase = passphrase
                importBackupLauncher.launch(arrayOf("*/*"))
            },
        )
    }

    if (showWalletFormDialog) {
        WalletFormDialog(
            editingWallet = editingWallet,
            onDismiss = { showWalletFormDialog = false },
            onConfirmCreate = { name, type, balance ->
                showWalletFormDialog = false
                onCreateWallet(name, type, balance)
            },
            onConfirmUpdate = { id, name, type ->
                showWalletFormDialog = false
                onUpdateWallet(id, name, type)
            },
        )
    }

    archivingWallet?.let { wallet ->
        AlertDialog(
            onDismissRequest = { archivingWallet = null },
            containerColor = colors.card,
            title = { Text("Arsipkan Dompet \"${wallet.name}\"?") },
            text = {
                Text("Dompet yang diarsipkan tidak dihitung dalam Total Saldo, namun riwayat transaksinya tetap tersimpan.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = wallet.id
                        archivingWallet = null
                        onArchiveWallet(id)
                    },
                ) {
                    Text("Arsipkan", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { archivingWallet = null }) {
                    Text("Batal", color = colors.muted)
                }
            },
        )
    }

    infoDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            containerColor = colors.card,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
            },
            text = {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) {
                    Text("Mengerti", color = colors.lime, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun SettingsInfoRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String?,
    trailingValue: String?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.catatColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BiometricSettingsSheet(
    currentSettings: FinancialSettings,
    onDismiss: () -> Unit,
    onSave: (enabled: Boolean, timeoutSeconds: Long) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var biometricEnabled by remember(currentSettings) { mutableStateOf(currentSettings.biometricLockEnabled) }
    var timeoutSeconds by remember(currentSettings) { mutableLongStateOf(currentSettings.lockTimeoutSeconds) }

    val timeoutOptions = listOf(
        0L to "Segera",
        30L to "30 Detik",
        60L to "1 Menit",
        300L to "5 Menit",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Biometrik & PIN",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kunci aplikasi dengan perangkat",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.text,
                    )
                    Text(
                        text = "Minta sidik jari, wajah, atau PIN saat membuka CatatRapi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                Switch(
                    checked = biometricEnabled,
                    onCheckedChange = { biometricEnabled = it },
                )
            }

            if (biometricEnabled) {
                Text(
                    text = "Kunci ulang otomatis di latar belakang",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    timeoutOptions.forEach { (sec, label) ->
                        FilterChip(
                            selected = timeoutSeconds == sec,
                            onClick = { timeoutSeconds = sec },
                            label = { Text(label) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CatatRapiOutlinedButton(
                    text = "Batal",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                CatatRapiFilledButton(
                    text = "Simpan",
                    onClick = { onSave(biometricEnabled, timeoutSeconds) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BufferSettingsSheet(
    currentSettings: FinancialSettings,
    onDismiss: () -> Unit,
    onSave: (
        minimumBuffer: BigDecimal,
        sweepBufferOverride: BigDecimal?,
        dailyExpenseLimitOverride: BigDecimal?,
    ) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var minBufferText by remember(currentSettings) {
        mutableStateOf(
            currentSettings.minimumBuffer.takeIf { it > BigDecimal.ZERO }?.toPlainString() ?: "",
        )
    }
    var sweepBufferText by remember(currentSettings) {
        mutableStateOf(currentSettings.sweepBufferOverride?.toPlainString() ?: "")
    }
    var dailyLimitText by remember(currentSettings) {
        mutableStateOf(currentSettings.dailyExpenseLimitOverride?.toPlainString() ?: "")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Pengaturan Buffer Finansial",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )

            OutlinedTextField(
                value = minBufferText,
                onValueChange = { raw -> minBufferText = raw.filter { it.isDigit() } },
                label = { Text("Buffer Minimum / B_min (Rp)") },
                supportingText = { Text("Dana cadangan minimum yang mengurangi Bebas Pakai.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = sweepBufferText,
                onValueChange = { raw -> sweepBufferText = raw.filter { it.isDigit() } },
                label = { Text("Buffer Auto-Sweep / B_sweep Opsional (Rp)") },
                supportingText = { Text("Kosongkan untuk otomatis menggunakan rata-rata 3 hari pengeluaran.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = dailyLimitText,
                onValueChange = { raw -> dailyLimitText = raw.filter { it.isDigit() } },
                label = { Text("Batas Pengeluaran Harian Opsional (Rp)") },
                supportingText = { Text("Kosongkan untuk otomatis memakai rata-rata harian 30 hari.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CatatRapiOutlinedButton(
                    text = "Batal",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                CatatRapiFilledButton(
                    text = "Simpan",
                    onClick = {
                        val minBuffer = minBufferText.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        val sweepOverride = sweepBufferText.takeIf { it.isNotBlank() }?.toBigDecimalOrNull()
                        val dailyOverride = dailyLimitText.takeIf { it.isNotBlank() }?.toBigDecimalOrNull()
                        onSave(minBuffer, sweepOverride, dailyOverride)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageWalletsSheet(
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onAddWallet: () -> Unit,
    onEditWallet: (Wallet) -> Unit,
    onArchiveWallet: (Wallet) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Kelola Dompet (${wallets.size} aktif)",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )

            if (wallets.isEmpty()) {
                Text(
                    text = "Belum ada dompet aktif.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            } else {
                wallets.forEachIndexed { index, wallet ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${wallet.name} · ${wallet.type.toReadableLabel()}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = CurrencyFormatter.format(wallet.balance),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.lime,
                            )
                        }
                        TextButton(onClick = { onEditWallet(wallet) }) {
                            Text("Edit", color = colors.lime)
                        }
                        TextButton(onClick = { onArchiveWallet(wallet) }) {
                            Text("Arsip", color = colors.error)
                        }
                    }
                    if (index < wallets.lastIndex) {
                        HorizontalDivider(color = colors.outline)
                    }
                }
            }

            CatatRapiFilledButton(
                text = "Tambah dompet",
                onClick = onAddWallet,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EncryptedBackupSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onRequestExport: (passphrase: String) -> Unit,
    onRequestImport: (passphrase: String) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isImportMode by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Cadangan Terenkripsi (AES-256)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
            )
            Text(
                text = "Ekspor seluruh database ke berkas .crbak terenkripsi atau pulihkan dari cadangan lokal. Simpan frasa sandimu dengan aman karena tidak dapat dipulihkan jika lupa.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !isImportMode,
                    onClick = {
                        isImportMode = false
                        validationError = null
                    },
                    label = { Text("Ekspor Cadangan") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = isImportMode,
                    onClick = {
                        isImportMode = true
                        validationError = null
                    },
                    label = { Text("Impor & Pulihkan") },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isImportMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.error.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Perhatian: Impor akan menggantikan seluruh data lokal saat ini secara atomik dengan isi berkas cadangan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            OutlinedTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    validationError = null
                },
                label = { Text("Frasa sandi cadangan") },
                supportingText = {
                    Text("Minimal ${BackupEnvelopeCipher.MIN_PASSPHRASE_LENGTH} karakter")
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!isImportMode) {
                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = {
                        confirmPassphrase = it
                        validationError = null
                    },
                    label = { Text("Ulangi frasa sandi") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CatatRapiOutlinedButton(
                    text = "Batal",
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                )
                CatatRapiFilledButton(
                    text = if (isImportMode) "Pilih Berkas" else "Simpan Cadangan",
                    enabled = !isBusy,
                    onClick = {
                        if (!isImportMode) {
                            when {
                                passphrase.length < BackupEnvelopeCipher.MIN_PASSPHRASE_LENGTH ->
                                    validationError = "Frasa sandi minimal ${BackupEnvelopeCipher.MIN_PASSPHRASE_LENGTH} karakter."
                                passphrase != confirmPassphrase ->
                                    validationError = "Konfirmasi frasa sandi tidak cocok."
                                else -> onRequestExport(passphrase)
                            }
                        } else {
                            if (passphrase.isEmpty()) {
                                validationError = "Masukkan frasa sandi untuk membuka cadangan."
                            } else {
                                onRequestImport(passphrase)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun formatTimeoutLabel(seconds: Long): String = when (seconds) {
    0L -> "segera"
    30L -> "30 detik"
    60L -> "1 menit"
    300L -> "5 menit"
    else -> "$seconds detik"
}
