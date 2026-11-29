package com.example.catatrapi.ui.portfolio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.usecase.AddPortfolioAssetUseCase
import com.example.catatrapi.ui.components.CurrencyFormatter
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddPortfolioAssetSheet(
    onDismiss: () -> Unit,
    onSave: (
        assetType: AssetType,
        symbol: String,
        name: String,
        unit: String?,
        quantity: BigDecimal,
        avgBuyPrice: BigDecimal,
        initialManualPrice: BigDecimal?,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedType by remember { mutableStateOf(AssetType.STOCK) }
    var symbol by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(AssetType.STOCK.defaultUnit) }
    var unitManuallyEdited by remember { mutableStateOf(false) }
    var quantityInput by remember { mutableStateOf("") }
    var avgBuyPriceInput by remember { mutableStateOf("") }
    var manualPriceInput by remember { mutableStateOf("") }

    val parsedQuantity = if (quantityInput.isBlank()) BigDecimal.ZERO else parseDecimalInput(quantityInput)
    val parsedAvgPrice = if (avgBuyPriceInput.isBlank()) BigDecimal.ZERO else parseDecimalInput(avgBuyPriceInput)
    val parsedManualPrice = if (manualPriceInput.isBlank()) null else parseDecimalInput(manualPriceInput)

    val inlineError: String? = when {
        symbol.trim().isEmpty() -> "Kode/simbol aset wajib diisi."
        symbol.trim().length > AddPortfolioAssetUseCase.MAX_SYMBOL_LENGTH ->
            "Kode/simbol maksimal ${AddPortfolioAssetUseCase.MAX_SYMBOL_LENGTH} karakter."
        name.trim().isEmpty() -> "Nama aset wajib diisi."
        unit.trim().isEmpty() -> "Satuan aset wajib diisi."
        parsedQuantity == null -> "Format kuantitas tidak valid."
        parsedQuantity.signum() < 0 -> "Kuantitas tidak boleh negatif."
        parsedAvgPrice == null -> "Format harga beli rata-rata tidak valid."
        parsedAvgPrice.signum() < 0 -> "Harga beli rata-rata tidak boleh negatif."
        manualPriceInput.isNotBlank() && (parsedManualPrice == null || parsedManualPrice.signum() <= 0) ->
            "Harga pasar manual harus lebih besar dari nol."
        else -> null
    }
    val showError = symbol.isNotEmpty() || name.isNotEmpty() || quantityInput.isNotEmpty() ||
        avgBuyPriceInput.isNotEmpty() || manualPriceInput.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Tambah Aset Portofolio",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = "Tipe Aset",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssetType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = {
                            selectedType = type
                            if (!unitManuallyEdited) {
                                unit = type.defaultUnit
                            }
                        },
                        label = { Text(type.label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = symbol,
                    onValueChange = { raw ->
                        symbol = raw.uppercase().take(AddPortfolioAssetUseCase.MAX_SYMBOL_LENGTH)
                    },
                    label = { Text("Kode / Simbol") },
                    placeholder = { Text(placeholderSymbolFor(selectedType)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { raw ->
                        unitManuallyEdited = true
                        unit = raw.take(AddPortfolioAssetUseCase.MAX_UNIT_LENGTH)
                    },
                    label = { Text("Satuan") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(AddPortfolioAssetUseCase.MAX_NAME_LENGTH) },
                label = { Text("Nama Aset") },
                placeholder = { Text(placeholderNameFor(selectedType)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = quantityInput,
                onValueChange = { raw -> quantityInput = sanitizeDecimalInput(raw, maxFractionDigits = 8) },
                label = { Text("Kuantitas Awal (opsional, mendukung desimal)") },
                placeholder = { Text("Contoh: 0,0025 atau 10") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = {
                    val qty = parsedQuantity ?: BigDecimal.ZERO
                    Text("Terbaca: ${formatAssetQuantity(qty)} ${unit.trim().ifEmpty { selectedType.defaultUnit }}")
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = avgBuyPriceInput,
                onValueChange = { raw -> avgBuyPriceInput = sanitizeDecimalInput(raw, maxFractionDigits = 2) },
                label = { Text("Harga Beli Rata-rata per ${unit.trim().ifEmpty { selectedType.defaultUnit }} (opsional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = {
                    Text("Terformat: ${CurrencyFormatter.format(parsedAvgPrice ?: BigDecimal.ZERO)}")
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = manualPriceInput,
                onValueChange = { raw -> manualPriceInput = sanitizeDecimalInput(raw, maxFractionDigits = 2) },
                label = { Text("Harga Pasar Manual Saat Ini (opsional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = {
                    Text(
                        parsedManualPrice?.let { "Ditandai MANUAL: ${CurrencyFormatter.format(it)}" }
                            ?: "Kosongkan bila belum ada harga pasar (ditandai ESTIMATE)"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (showError && inlineError != null) {
                Text(
                    text = inlineError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss) { Text("Batal") }
                Button(
                    onClick = {
                        if (parsedQuantity != null && parsedAvgPrice != null) {
                            onSave(
                                selectedType,
                                symbol.trim(),
                                name.trim(),
                                unit.trim(),
                                parsedQuantity,
                                parsedAvgPrice,
                                parsedManualPrice,
                            )
                        }
                    },
                    enabled = inlineError == null,
                ) {
                    Text("Simpan")
                }
            }
        }
    }
}

private fun placeholderSymbolFor(assetType: AssetType): String = when (assetType) {
    AssetType.STOCK -> "BBCA"
    AssetType.MUTUAL_FUND -> "RDPU-SUCOR"
    AssetType.GOLD -> "ANTM"
    AssetType.CRYPTO -> "BTC"
}

private fun placeholderNameFor(assetType: AssetType): String = when (assetType) {
    AssetType.STOCK -> "Bank Central Asia Tbk"
    AssetType.MUTUAL_FUND -> "Sucorinvest Money Market Fund"
    AssetType.GOLD -> "Emas Antam"
    AssetType.CRYPTO -> "Bitcoin"
}
