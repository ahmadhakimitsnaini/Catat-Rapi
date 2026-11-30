package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * DB-04: Snapshot harian Net Worth untuk grafik tren historis (`NetWorthSnapshots`).
 * [dateEpochDay] adalah epoch day (`LocalDate.toEpochDay()`).
 */
data class NetWorthSnapshot(
    val dateEpochDay: Long,
    val cash: BigDecimal,
    val investment: BigDecimal,
    val netWorth: BigDecimal,
)
