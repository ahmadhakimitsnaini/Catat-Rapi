package com.example.catatrapi.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catatrapi.R
import com.example.catatrapi.domain.model.WalletType
import com.example.catatrapi.ui.auth.FigmaDarkInputField
import com.example.catatrapi.ui.auth.FigmaPillButton
import com.example.catatrapi.ui.components.CatatRapiOutlinedButton
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.theme.catatColors
import java.math.BigDecimal

/**
 * Onboarding sesuai Figma (`Buat Dompet Pertama.png`) bertema gelap (#0B0B0D + #B2F45B + #B3A3FF):
 * Langkah 1: Buat dompet pertama dengan 3 kartu pilihan (Kas, Bank, E-wallet)
 * Langkah 2: Opsional buat target tabungan pertama
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onOnboardingCompleted: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.catatColors

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted) {
            onOnboardingCompleted()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            when (state.step) {
                OnboardingStep.CREATE_FIRST_WALLET -> {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text(
                            text = "Dompet pertama",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.text,
                        )

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colors.lime,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_wallet),
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Buat dompet\npertama",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 30.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.text,
                            )
                            Text(
                                text = "Mulai dari dompet yang kamu pakai sehari-hari",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }

                        FigmaDarkInputField(
                            label = "Nama dompet",
                            value = state.walletName,
                            onValueChange = viewModel::onWalletNameChange,
                            placeholder = "Dompet harian",
                            enabled = !state.isSubmitting,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Jenis dompet",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val typeItems = listOf(
                                    Triple(WalletType.CASH, "Kas", R.drawable.ic_lucide_banknote),
                                    Triple(WalletType.BANK, "Bank", R.drawable.ic_lucide_landmark),
                                    Triple(WalletType.EWALLET, "E-wallet", R.drawable.ic_lucide_wallet),
                                )
                                typeItems.forEach { (type, shortLabel, iconRes) ->
                                    val selected = state.walletType == type
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selected) colors.lavender else colors.card,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) colors.lime else colors.outline,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(92.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable(enabled = !state.isSubmitting) {
                                                viewModel.onWalletTypeChange(type)
                                            },
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(id = iconRes),
                                                contentDescription = null,
                                                tint = if (selected) colors.onAccent else colors.lime,
                                                modifier = Modifier.size(24.dp),
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = shortLabel,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = if (selected) colors.onAccent else colors.text,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val parsedBalance = state.initialBalanceInput.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FigmaDarkInputField(
                                label = "Saldo awal",
                                value = state.initialBalanceInput,
                                onValueChange = viewModel::onInitialBalanceChange,
                                placeholder = "Rp0",
                                enabled = !state.isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                            Text(
                                text = if (parsedBalance > BigDecimal.ZERO) {
                                    "Pratinjau saldo: ${CurrencyFormatter.format(parsedBalance)}"
                                } else {
                                    "Isi sesuai uang yang ada saat ini. Bisa dimulai dari Rp0."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }

                        state.errorMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.errorBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = msg,
                                    color = colors.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(top = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        FigmaPillButton(
                            text = if (state.isSubmitting) "Menyimpan…" else "Buat dompet",
                            containerColor = colors.lime,
                            contentColor = colors.onAccent,
                            enabled = !state.isSubmitting && state.walletName.isNotBlank(),
                            onClick = viewModel::submitFirstWallet,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_shield_check),
                                contentDescription = null,
                                tint = colors.lime,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Catatan keuanganmu tersimpan aman & terenkripsi di perangkat.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                            )
                        }
                    }
                }

                OnboardingStep.OPTIONAL_FIRST_GOAL -> {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colors.lime,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lucide_piggy_bank),
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Target tabungan\npertama (opsional)",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 28.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.text,
                            )
                            Text(
                                text = "Dana yang disisihkan ke target otomatis mengurangi Bebas Pakai tanpa mengurangi Total Saldo dompetmu.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        }

                        FigmaDarkInputField(
                            label = "Nama target (opsional)",
                            value = state.goalNameInput,
                            onValueChange = viewModel::onGoalNameChange,
                            placeholder = "Contoh: Dana Darurat, DP Motor",
                            enabled = !state.isSubmitting,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                        )

                        val parsedGoal = state.goalTargetInput.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FigmaDarkInputField(
                                label = "Nominal target (Rp)",
                                value = state.goalTargetInput,
                                onValueChange = viewModel::onGoalTargetChange,
                                placeholder = "15000000",
                                enabled = !state.isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                            Text(
                                text = if (parsedGoal > BigDecimal.ZERO) {
                                    "Target: ${CurrencyFormatter.format(parsedGoal)}"
                                } else {
                                    "Kamu juga dapat menambahkan target kapan saja di tab Target & Aset."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Tenggat target",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3 to "3 Bulan", 6 to "6 Bulan", 12 to "12 Bulan").forEach { (months, label) ->
                                    FilterChip(
                                        selected = state.goalDurationMonths == months,
                                        onClick = { viewModel.onGoalDurationMonthsChange(months) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }

                        state.errorMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.errorBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = msg,
                                    color = colors.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    val hasGoalInput = state.goalNameInput.isNotBlank() || state.goalTargetInput.isNotBlank()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                    ) {
                        FigmaPillButton(
                            text = if (hasGoalInput) "Simpan target & masuk" else "Masuk ke Beranda",
                            containerColor = colors.lime,
                            contentColor = colors.onAccent,
                            enabled = !state.isSubmitting,
                            onClick = { viewModel.submitOptionalGoalAndFinish() },
                        )
                        CatatRapiOutlinedButton(
                            text = "Lewati untuk sekarang",
                            enabled = !state.isSubmitting,
                            onClick = viewModel::skipOptionalGoal,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

fun WalletType.toReadableLabel(): String = when (this) {
    WalletType.CASH -> "Kas Tunai"
    WalletType.BANK -> "Rekening Bank"
    WalletType.EWALLET -> "E-Wallet"
}
