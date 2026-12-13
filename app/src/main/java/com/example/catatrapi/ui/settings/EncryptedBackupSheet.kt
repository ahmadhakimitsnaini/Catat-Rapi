package com.example.catatrapi.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.catatrapi.data.local.db.DatabaseBackupManager
import com.example.catatrapi.data.local.security.EncryptedBackupEnvelope
import com.example.catatrapi.ui.components.CatatRapiFilledButton
import com.example.catatrapi.ui.components.CatatRapiOutlinedButton
import com.example.catatrapi.ui.theme.catatColors

/**
 * NFR-S5: ModalBottomSheet untuk ekspor & impor cadangan database terenkripsi SQLCipher
 * berbasis frasa sandi pengguna melalui Storage Access Framework (SAF).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncryptedBackupSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onExportBackup: (destinationUri: Uri, passphrase: String) -> Unit,
    onImportBackup: (sourceUri: Uri, passphrase: String) -> Unit,
) {
    val colors = MaterialTheme.catatColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Ekspor, 1 = Impor
    var exportPassphrase by remember { mutableStateOf("") }
    var exportConfirmPassphrase by remember { mutableStateOf("") }
    var importPassphrase by remember { mutableStateOf("") }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(DatabaseBackupManager.BACKUP_MIME_TYPE),
        onResult = { uri ->
            if (uri != null) {
                val pass = exportPassphrase
                exportPassphrase = ""
                exportConfirmPassphrase = ""
                onExportBackup(uri, pass)
            }
        },
    )

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                pendingImportUri = uri
                validationError = null
            }
        },
    )

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.card,
        contentColor = colors.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Cadangan Terenkripsi (NFR-S5)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
            )

            Text(
                text = "Berkas cadangan tetap dienkripsi SQLCipher + HMAC-SHA256 menggunakan frasa sandi pilihanmu. Simpan frasa sandi di tempat aman karena tidak dapat dipulihkan jika lupa.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedMode == 0,
                    onClick = {
                        selectedMode = 0
                        validationError = null
                    },
                    enabled = !isBusy,
                    label = { Text("Ekspor Cadangan") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = selectedMode == 1,
                    onClick = {
                        selectedMode = 1
                        validationError = null
                    },
                    enabled = !isBusy,
                    label = { Text("Impor / Pulihkan") },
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
                        text = if (selectedMode == 0) {
                            "Mengenkripsi dan menyimpan cadangan…"
                        } else {
                            "Memverifikasi dan memulihkan cadangan…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }

            if (selectedMode == 0) {
                OutlinedTextField(
                    value = exportPassphrase,
                    onValueChange = {
                        exportPassphrase = it
                        validationError = null
                    },
                    enabled = !isBusy,
                    singleLine = true,
                    label = { Text("Frasa sandi cadangan (min. ${EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH} karakter)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = exportConfirmPassphrase,
                    onValueChange = {
                        exportConfirmPassphrase = it
                        validationError = null
                    },
                    enabled = !isBusy,
                    singleLine = true,
                    label = { Text("Ulangi frasa sandi") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }

                CatatRapiFilledButton(
                    text = "Pilih Lokasi & Ekspor",
                    enabled = !isBusy,
                    onClick = {
                        when {
                            exportPassphrase.length < EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH -> {
                                validationError = "Frasa sandi minimal ${EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH} karakter."
                            }
                            exportPassphrase != exportConfirmPassphrase -> {
                                validationError = "Konfirmasi frasa sandi tidak sama."
                            }
                            else -> {
                                validationError = null
                                createBackupLauncher.launch(DatabaseBackupManager.suggestedBackupFileName())
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.warningBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Perhatian: Memulihkan cadangan akan menggantikan seluruh data lokal CatatRapi saat ini, lalu aplikasi perlu dimuat ulang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                CatatRapiOutlinedButton(
                    text = if (pendingImportUri != null) {
                        "Berkas Cadangan Dipilih (Ganti)"
                    } else {
                        "Pilih Berkas Cadangan (.catatrapi)"
                    },
                    enabled = !isBusy,
                    onClick = {
                        openBackupLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = importPassphrase,
                    onValueChange = {
                        importPassphrase = it
                        validationError = null
                    },
                    enabled = !isBusy,
                    singleLine = true,
                    label = { Text("Frasa sandi berkas cadangan") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }

                CatatRapiFilledButton(
                    text = "Pulihkan Database Sekarang",
                    enabled = !isBusy,
                    onClick = {
                        val selectedUri = pendingImportUri
                        when {
                            selectedUri == null -> {
                                validationError = "Pilih berkas cadangan terlebih dahulu."
                            }
                            importPassphrase.length < EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH -> {
                                validationError = "Frasa sandi minimal ${EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH} karakter."
                            }
                            else -> {
                                validationError = null
                                val pass = importPassphrase
                                importPassphrase = ""
                                onImportBackup(selectedUri, pass)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
