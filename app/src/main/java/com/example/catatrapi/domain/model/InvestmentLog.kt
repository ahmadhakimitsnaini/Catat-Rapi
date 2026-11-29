package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * Jejak transaksi pembelian/penjualan aset investasi yang terhubung 1:1 dengan [Transaction].
 */
data class InvestmentLog(
    val id: Long = 0,
    val portfolioId: Long,
    val walletId: Long,
    val transactionId: Long,
    val type: InvestmentLogType,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal = BigDecimal.ZERO,
    val realizedPl: BigDecimal? = null,
    val createdAt: Long,
)
