package com.example.catatrapi.ui.portfolio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.ui.components.CurrencyFormatter
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateManualPriceSheet(
    portfolio: Portfolio,
    onDismiss: () -> Unit,
    onConfirm: (portfolioId: Long, newPrice: BigDecimal) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var priceInput by remember(portfolio.id) {
        mutableStateOf(portfolio.lastPrice?.stripTrailingZeros()?.toPlainString() ?: "")
    }

    val parsedPrice = parseDecimalInput(priceInput)
    val inlineError: String? = when {
        priceInput.isBlank() -> "Masukkan harga pasar terbaru."
        parsedPrice == null -> "Format harga tidak valid."
        parsedPrice.signum() <= 0 -> "Harga pasar harus lebih besar dari nol."
        else -> null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Perbarui Harga Manual",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${portfolio.symbol} — ${portfolio.name} (${portfolio.assetType.label})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = priceInput,
                onValueChange = { raw -> priceInput = sanitizeDecimalInput(raw, maxFractionDigits = 2) },
                label = { Text("Harga per ${portfolio.unit} (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = {
                    Text(
                        parsedPrice?.let { "Terformat: ${CurrencyFormatter.format(it)} • Sumber: MANUAL" }
                            ?: "Harga akan disimpan dengan penanda MANUAL"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (priceInput.isNotEmpty() && inlineError != null) {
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
                        if (parsedPrice != null && parsedPrice.signum() > 0) {
                            onConfirm(portfolio.id, parsedPrice)
                        }
                    },
                    enabled = inlineError == null,
                ) {
                    Text("Simpan Harga")
                }
            }
        }
    }
}
