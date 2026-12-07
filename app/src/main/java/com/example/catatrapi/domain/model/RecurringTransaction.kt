package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * Model domain jadwal transaksi berulang (FT-07).
 * Hanya mendukung tipe [TransactionType.INCOME] dan [TransactionType.EXPENSE].
 */
data class RecurringTransaction(
    val id: Long = 0,
    val walletId: Long,
    val type: TransactionType,
    val amount: BigDecimal,
    val category: TransactionCategory,
    val note: String? = null,
    val frequency: RecurringFrequency,
    val nextRunAt: Long,
    val lastRunAt: Long? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)
