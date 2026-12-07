package com.example.catatrapi.ui.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.components.DateFormatterId
import com.example.catatrapi.ui.theme.finance
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

private enum class RecurringStartOption(val label: String) {
    TODAY("Hari Ini"),
    TOMORROW("Besok"),
    NEXT_WEEK("+7 Hari"),
    FIRST_NEXT_MONTH("Tgl 1 Bln Depan"),
}

/**
 * FT-07: Sheet pengelolaan jadwal transaksi berulang (`DAILY`, `WEEKLY`, `MONTHLY`, jeda/aktifkan, hapus).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringTransactionSheet(
    wallets: List<Wallet>,
    schedules: List<RecurringTransaction>,
    onDismiss: () -> Unit,
    onCreateSchedule: (
        walletId: Long,
        type: TransactionType,
        amount: BigDecimal,
        category: TransactionCategory,
        note: String?,
        frequency: RecurringFrequency,
        nextRunAt: Long,
    ) -> Unit,
    onToggleScheduleActive: (id: Long, active: Boolean) -> Unit,
    onDeleteSchedule: (id: Long) -> Unit,
    onRunDueNow: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val walletMap = remember(wallets) { wallets.associateBy { it.id } }

    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var selectedWalletId by remember(wallets) { mutableStateOf(wallets.firstOrNull()?.id) }
    val categoriesForType = remember(selectedType) { TransactionCategory.forType(selectedType) }
    var selectedCategory by remember(selectedType) {
        mutableStateOf(categoriesForType.first())
    }
    var selectedFrequency by remember { mutableStateOf(RecurringFrequency.MONTHLY) }
    var selectedStart by remember { mutableStateOf(RecurringStartOption.TOMORROW) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    val parsedAmount = amountText.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val canSubmit = selectedWalletId != null && parsedAmount.signum() > 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                text = "Transaksi Berulang",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = "Atur jadwal pemasukan/pengeluaran rutin (gaji, tagihan, langganan). WorkManager akan mencatatnya otomatis sesuai jadwal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Tipe transaksi (Pengeluaran / Pemasukan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedType == TransactionType.EXPENSE,
                    onClick = { selectedType = TransactionType.EXPENSE },
                    label = { Text("Pengeluaran") },
                )
                FilterChip(
                    selected = selectedType == TransactionType.INCOME,
                    onClick = { selectedType = TransactionType.INCOME },
                    label = { Text("Pemasukan") },
                )
            }

            // Dompet sumber/tujuan
            if (wallets.isEmpty()) {
                Text(
                    text = "Belum ada dompet aktif. Tambahkan dompet terlebih dahulu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Dompet",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        wallets.forEach { wallet ->
                            FilterChip(
                                selected = selectedWalletId == wallet.id,
                                onClick = { selectedWalletId = wallet.id },
                                label = { Text(wallet.name) },
                            )
                        }
                    }
                }
            }

            // Kategori
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Kategori",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categoriesForType.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.labelId) },
                        )
                    }
                }
            }

            // Nominal & Catatan
            OutlinedTextField(
                value = amountText,
                onValueChange = { raw -> amountText = raw.filter { it.isDigit() } },
                label = { Text("Nominal (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Nama / Catatan (mis. Gaji, Spotify, Kos)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Frekuensi (DAILY / WEEKLY / MONTHLY)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Frekuensi",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecurringFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = selectedFrequency == freq,
                            onClick = { selectedFrequency = freq },
                            label = { Text(freq.labelId) },
                        )
                    }
                }
            }

            // Jadwal eksekusi pertama
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Mulai Eksekusi",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecurringStartOption.entries.forEach { option ->
                        FilterChip(
                            selected = selectedStart == option,
                            onClick = { selectedStart = option },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val targetWalletId = selectedWalletId ?: return@Button
                    val nextRunAt = resolveStartOptionEpochMillis(selectedStart)
                    onCreateSchedule(
                        targetWalletId,
                        selectedType,
                        parsedAmount,
                        selectedCategory,
                        noteText.trim().takeIf { it.isNotEmpty() },
                        selectedFrequency,
                        nextRunAt,
                    )
                    amountText = ""
                    noteText = ""
                },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Simpan Jadwal Berulang")
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Daftar Jadwal (${schedules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (schedules.any { it.isActive }) {
                    TextButton(onClick = onRunDueNow) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Jalankan Jadwal Jatuh Tempo",
                        )
                        Text("Cek Jatuh Tempo")
                    }
                }
            }

            if (schedules.isEmpty()) {
                Text(
                    text = "Belum ada jadwal transaksi berulang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val financeColors = MaterialTheme.finance
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    schedules.forEach { schedule ->
                        val walletName = walletMap[schedule.walletId]?.name ?: "Dompet #${schedule.walletId}"
                        val title = schedule.note?.takeIf { it.isNotBlank() } ?: schedule.category.labelId
                        val amountColor = if (schedule.type == TransactionType.INCOME) {
                            financeColors.income
                        } else {
                            financeColors.expense
                        }
                        val amountPrefix = if (schedule.type == TransactionType.INCOME) "+" else "-"

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "$amountPrefix${CurrencyFormatter.format(schedule.amount)} • ${schedule.frequency.labelId}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = amountColor,
                                    )
                                    Text(
                                        text = "$walletName • ${schedule.category.labelId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (schedule.isActive) {
                                            "Berikutnya: ${DateFormatterId.full(schedule.nextRunAt)}"
                                        } else {
                                            "Dijeda • Jadwal: ${DateFormatterId.full(schedule.nextRunAt)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = schedule.isActive,
                                        onCheckedChange = { active ->
                                            onToggleScheduleActive(schedule.id, active)
                                        },
                                    )
                                    IconButton(onClick = { onDeleteSchedule(schedule.id) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Hapus Jadwal",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun resolveStartOptionEpochMillis(option: RecurringStartOption): Long {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    return when (option) {
        RecurringStartOption.TODAY -> System.currentTimeMillis()
        RecurringStartOption.TOMORROW -> today.plusDays(1).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        RecurringStartOption.NEXT_WEEK -> today.plusWeeks(1).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        RecurringStartOption.FIRST_NEXT_MONTH ->
            today.plusMonths(1).withDayOfMonth(1).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
    }
}
