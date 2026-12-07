package com.example.catatrapi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.TransactionType
import java.math.BigDecimal

/**
 * Tabel `recurring_transactions` (FT-07 & NFR-P6).
 * Terikat ke dompet aktif (`RESTRICT`); otomatis dijeda saat dompet diarsipkan.
 */
@Entity(
    tableName = "recurring_transactions",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["wallet_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["wallet_id"]),
        Index(value = ["next_run_at"]),
    ],
)
data class RecurringTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "wallet_id")
    val walletId: Long,
    val type: TransactionType,
    val amount: BigDecimal,
    val category: String,
    val note: String? = null,
    val frequency: RecurringFrequency,
    @ColumnInfo(name = "next_run_at")
    val nextRunAt: Long,
    @ColumnInfo(name = "last_run_at")
    val lastRunAt: Long? = null,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
)
