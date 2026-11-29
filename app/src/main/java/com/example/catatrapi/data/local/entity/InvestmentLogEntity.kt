package com.example.catatrapi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.catatrapi.domain.model.InvestmentLogType
import java.math.BigDecimal

/**
 * Modul 3: Entitas riwayat beli/jual aset investasi (`investment_logs`).
 * Setiap log memiliki pasangan 1:1 unik ke `transactions.id` dan indeks pada `portfolio_id` (NFR-P6).
 */
@Entity(
    tableName = "investment_logs",
    foreignKeys = [
        ForeignKey(
            entity = PortfolioEntity::class,
            parentColumns = ["id"],
            childColumns = ["portfolio_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["wallet_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transaction_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["portfolio_id"]),
        Index(value = ["wallet_id"]),
        Index(value = ["transaction_id"], unique = true),
    ],
)
data class InvestmentLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "portfolio_id") val portfolioId: Long,
    @ColumnInfo(name = "wallet_id") val walletId: Long,
    @ColumnInfo(name = "transaction_id") val transactionId: Long,
    val type: InvestmentLogType,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal = BigDecimal.ZERO,
    @ColumnInfo(name = "realized_pl") val realizedPl: BigDecimal? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
