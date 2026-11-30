package com.example.catatrapi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.math.BigDecimal

/**
 * DB-04: Entitas snapshot harian Net Worth (`net_worth_snapshots`).
 * `date` adalah epoch day (`LocalDate.toEpochDay()`).
 */
@Entity(tableName = "net_worth_snapshots")
data class NetWorthSnapshotEntity(
    @PrimaryKey val date: Long,
    val cash: BigDecimal,
    val investment: BigDecimal,
    @ColumnInfo(name = "net_worth") val netWorth: BigDecimal,
)
