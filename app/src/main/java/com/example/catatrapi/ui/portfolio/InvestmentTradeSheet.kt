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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.SpendableBalance
import com.example.catatrapi.domain.model.Wallet
import com.example.catatrapi.domain.usecase.BuyInvestmentAssetUseCase
import com.example.catatrapi.domain.usecase.SellInvestmentAssetUseCase
import com.example.catatrapi.ui.components.CurrencyFormatter
import com.example.catatrapi.ui.theme.finance
import java.math.BigDecimal

enum class InvestmentTradeMode {
    BUY,
    SELL,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InvestmentTradeSheet(
    mode: InvestmentTradeMode,
    portfolio: Portfolio,
    wallets: List<Wallet>,
    spendable: SpendableBalance,
    onDismiss: () -> Unit,
    onConfirm: (walletId: Long, quantity: BigDecimal, price: BigDecimal, fee: BigDecimal) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedWalletId by remember(wallets) {
        mutableStateOf(wallets.firstOrNull()?.id)
    }
    var quantityInput by remember(portfolio.id, mode) { mutableStateOf("") }
    var priceInput by remember(portfolio.id, mode) {
        val suggestedPrice = portfolio.lastPrice
            ?: portfolio.avgBuyPrice.takeIf { it.signum() > 0 }
        mutableStateOf(suggestedPrice?.stripTrailingZeros()?.toPlainString() ?: "")
    }
    var feeInput by remember(portfolio.id, mode) { mutableStateOf("") }

    val selectedWallet = wallets.firstOrNull { it.id == selectedWalletId }
    val parsedQuantity = parseDecimalInput(quantityInput)
    val parsedPrice = parseDecimalInput(priceInput)
    val parsedFee = if (feeInput.isBlank()) BigDecimal.ZERO else parseDecimalInput(feeInput)

    val buyPreview = remember(portfolio.quantity, portfolio.avgBuyPrice, parsedQuantity, parsedPrice, parsedFee, mode) {
        if (mode == InvestmentTradeMode.BUY &&
            parsedQuantity != null && parsedQuantity.signum() > 0 &&
            parsedPrice != null && parsedPrice.signum() > 0 &&
            parsedFee != null && parsedFee.signum() >= 0
        ) {
            runCatching {
                BuyInvestmentAssetUseCase.calculate(
                    existingQuantity = portfolio.quantity,
                    existingAvgBuyPrice = portfolio.avgBuyPrice,
                    buyQuantity = parsedQuantity,
                    buyPrice = parsedPrice,
                    fee = parsedFee,
                )
            }.getOrNull()
        } else {
            null
        }
    }

    val sellPreview = remember(portfolio.quantity, portfolio.avgBuyPrice, parsedQuantity, parsedPrice, parsedFee, mode) {
        if (mode == InvestmentTradeMode.SELL &&
            parsedQuantity != null && parsedQuantity.signum() > 0 &&
            parsedPrice != null && parsedPrice.signum() > 0 &&
            parsedFee != null && parsedFee.signum() >= 0 &&
            parsedQuantity <= portfolio.quantity
        ) {
            runCatching {
                SellInvestmentAssetUseCase.calculate(
                    ownedQuantity = portfolio.quantity,
                    avgBuyPrice = portfolio.avgBuyPrice,
                    sellQuantity = parsedQuantity,
                    sellPrice = parsedPrice,
                    fee = parsedFee,
                )
            }.getOrNull()
        } else {
            null
        }
    }

    val inlineError: String? = when {
        selectedWallet == null -> "Buat dompet aktif terlebih dahulu."
        quantityInput.isBlank() -> "Masukkan kuantitas ${portfolio.unit}."
        parsedQuantity == null || parsedQuantity.signum() <= 0 -> "Kuantitas harus lebih besar dari nol."
        mode == InvestmentTradeMode.SELL && parsedQuantity > portfolio.quantity ->
            "Kuantitas jual melebihi posisi dimiliki (${formatAssetQuantity(portfolio.quantity)} ${portfolio.unit})."
        priceInput.isBlank() -> "Masukkan harga per ${portfolio.unit}."
        parsedPrice == null || parsedPrice.signum() <= 0 -> "Harga per satuan harus lebih besar dari nol."
        parsedFee == null || parsedFee.signum() < 0 -> "Biaya transaksi tidak boleh negatif."
        mode == InvestmentTradeMode.BUY && buyPreview != null && buyPreview.totalCashOutflow > spendable.spendableAmount ->
            "Total kas keluar (${CurrencyFormatter.format(buyPreview.totalCashOutflow)}) melebihi Saldo Spendable (${CurrencyFormatter.format(spendable.spendableAmount)})."
        mode == InvestmentTradeMode.BUY && buyPreview != null && buyPreview.totalCashOutflow > selectedWallet.balance ->
            "Saldo dompet ${selectedWallet.name} (${CurrencyFormatter.format(selectedWallet.balance)}) tidak mencukupi."
        mode == InvestmentTradeMode.SELL &&
            parsedQuantity.multiply(parsedPrice).subtract(parsedFee).signum() <= 0 ->
            "Hasil bersih penjualan (nilai jual dikurangi biaya) harus lebih besar dari nol."
        else -> null
    }

    val hasTouched = quantityInput.isNotEmpty() || feeInput.isNotEmpty() || selectedWallet == null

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
                text = if (mode == InvestmentTradeMode.BUY) {
                    "Beli Aset — ${portfolio.symbol}"
                } else {
                    "Jual Aset — ${portfolio.symbol}"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${portfolio.name} • Dimiliki: ${formatAssetQuantity(portfolio.quantity)} ${portfolio.unit} • Rata-rata: ${CurrencyFormatter.format(portfolio.avgBuyPrice)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = if (mode == InvestmentTradeMode.BUY) "Dompet Sumber Kas" else "Dompet Tujuan Kas",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (wallets.isEmpty()) {
                Text(
                    text = "Belum ada dompet aktif.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    wallets.forEach { wallet ->
                        FilterChip(
                            selected = selectedWalletId == wallet.id,
                            onClick = { selectedWalletId = wallet.id },
                            label = {
                                Text("${wallet.name} (${CurrencyFormatter.format(wallet.balance)})")
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = quantityInput,
                onValueChange = { raw -> quantityInput = sanitizeDecimalInput(raw, maxFractionDigits = 8) },
                label = { Text("Kuantitas (${portfolio.unit})") },
                placeholder = { Text("Contoh: 0,5 atau 10") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                trailingIcon = if (mode == InvestmentTradeMode.SELL && portfolio.quantity.signum() > 0) {
                    {
                        TextButton(
                            onClick = {
                                quantityInput = portfolio.quantity.stripTrailingZeros().toPlainString()
                            }
                        ) {
                            Text("Semua")
                        }
                    }
                } else {
                    null
                },
                supportingText = {
                    val qty = parsedQuantity ?: BigDecimal.ZERO
                    Text("Terbaca: ${formatAssetQuantity(qty)} ${portfolio.unit}")
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = priceInput,
                onValueChange = { raw -> priceInput = sanitizeDecimalInput(raw, maxFractionDigits = 2) },
                label = {
                    Text(
                        if (mode == InvestmentTradeMode.BUY) {
                            "Harga Beli per ${portfolio.unit} (Rp)"
                        } else {
                            "Harga Jual per ${portfolio.unit} (Rp)"
                        }
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = {
                    Text(
                        parsedPrice?.let { "Terformat: ${CurrencyFormatter.format(it)}" }
                            ?: "Masukkan harga transaksi per ${portfolio.unit}"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = feeInput,
                onValueChange = { raw -> feeInput = sanitizeDecimalInput(raw, maxFractionDigits = 2) },
                label = { Text("Biaya Transaksi / Fee (opsional, Rp)") },
                placeholder = { Text("0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                supportingText = {
                    val feeText = CurrencyFormatter.format(parsedFee ?: BigDecimal.ZERO)
                    Text(
                        if (mode == InvestmentTradeMode.BUY) {
                            "Biaya dimasukkan ke harga beli rata-rata (DCA): $feeText"
                        } else {
                            "Biaya mengurangi hasil bersih & Realized P/L: $feeText"
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // Pratinjau kalkulasi & Spendable sebelum tombol konfirmasi ditekan
            if (mode == InvestmentTradeMode.BUY && buyPreview != null) {
                val spendableAfter = spendable.spendableAmount.subtract(buyPreview.totalCashOutflow)
                val exceedsSpendable = spendableAfter.signum() < 0
                TradePreviewCard(
                    title = "Pratinjau Pembelian & DCA",
                    isErrorHighlight = exceedsSpendable,
                ) {
                    PreviewMetricRow("Total Kas Keluar", CurrencyFormatter.format(buyPreview.totalCashOutflow), bold = true)
                    PreviewMetricRow(
                        "Posisi Baru",
                        "${formatAssetQuantity(buyPreview.newQuantity)} ${portfolio.unit}",
                    )
                    PreviewMetricRow(
                        "Average Buy Price Baru",
                        CurrencyFormatter.format(buyPreview.newAvgBuyPrice),
                        bold = true,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PreviewMetricRow(
                        "Spendable Saat Ini",
                        CurrencyFormatter.format(spendable.spendableAmount),
                    )
                    PreviewMetricRow(
                        "Spendable Setelah Beli",
                        CurrencyFormatter.format(spendableAfter),
                        valueColor = if (exceedsSpendable) MaterialTheme.colorScheme.error else MaterialTheme.finance.income,
                        bold = true,
                    )
                }
            } else if (mode == InvestmentTradeMode.SELL && sellPreview != null) {
                val spendableAfter = spendable.spendableAmount.add(sellPreview.netCashInflow)
                val plColor = if (sellPreview.realizedPl.signum() >= 0) {
                    MaterialTheme.finance.income
                } else {
                    MaterialTheme.finance.expense
                }
                TradePreviewCard(
                    title = "Pratinjau Penjualan & Realized P/L",
                    isErrorHighlight = false,
                ) {
                    PreviewMetricRow("Hasil Bersih ke Dompet", CurrencyFormatter.format(sellPreview.netCashInflow), bold = true)
                    PreviewMetricRow(
                        "Realized P/L",
                        formatSignedCurrency(sellPreview.realizedPl),
                        valueColor = plColor,
                        bold = true,
                    )
                    PreviewMetricRow(
                        "Sisa Posisi",
                        "${formatAssetQuantity(sellPreview.remainingQuantity)} ${portfolio.unit}",
                    )
                    PreviewMetricRow(
                        "Average Buy Price Setelah Jual",
                        if (sellPreview.remainingQuantity.signum() == 0) {
                            "Rp0 (posisi habis)"
                        } else {
                            CurrencyFormatter.format(sellPreview.newAvgBuyPrice)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PreviewMetricRow(
                        "Spendable Setelah Jual",
                        CurrencyFormatter.format(spendableAfter),
                        valueColor = MaterialTheme.finance.income,
                        bold = true,
                    )
                }
            }

            if (hasTouched && inlineError != null) {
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
                        if (selectedWallet != null && parsedQuantity != null && parsedPrice != null && parsedFee != null) {
                            onConfirm(selectedWallet.id, parsedQuantity, parsedPrice, parsedFee)
                        }
                    },
                    enabled = inlineError == null,
                ) {
                    Text(if (mode == InvestmentTradeMode.BUY) "Konfirmasi Beli" else "Konfirmasi Jual")
                }
            }
        }
    }
}

@Composable
private fun TradePreviewCard(
    title: String,
    isErrorHighlight: Boolean,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isErrorHighlight) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun PreviewMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = valueColor,
        )
    }
}
