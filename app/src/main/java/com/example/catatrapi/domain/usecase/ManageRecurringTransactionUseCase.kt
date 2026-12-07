package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.RecurringTransactionRepository
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * FT-07: Pengelolaan jadwal transaksi berulang (buat, amati, jeda/aktifkan, hapus).
 */
class ManageRecurringTransactionUseCase @Inject constructor(
    private val recurringTransactionRepository: RecurringTransactionRepository,
) {
    fun observeAll(): Flow<List<RecurringTransaction>> =
        recurringTransactionRepository.observeAll()

    suspend fun create(
        walletId: Long,
        type: TransactionType,
        amount: BigDecimal,
        category: TransactionCategory,
        note: String?,
        frequency: RecurringFrequency,
        nextRunAt: Long,
        now: Long = System.currentTimeMillis(),
    ): Long {
        if (type != TransactionType.INCOME && type != TransactionType.EXPENSE) {
            throw DomainException.InvalidRecurringTransactionException(
                "Transaksi berulang hanya mendukung Pemasukan atau Pengeluaran.",
            )
        }
        if (amount.signum() <= 0) {
            throw DomainException.InvalidRecurringTransactionException(
                "Nominal transaksi berulang harus lebih besar dari nol.",
            )
        }
        if (nextRunAt <= 0L) {
            throw DomainException.InvalidRecurringTransactionException(
                "Jadwal eksekusi berikutnya tidak valid.",
            )
        }
        return recurringTransactionRepository.createAtomically(
            RecurringTransaction(
                walletId = walletId,
                type = type,
                amount = amount,
                category = category,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                frequency = frequency,
                nextRunAt = nextRunAt,
                lastRunAt = null,
                isActive = true,
                createdAt = now,
            ),
        )
    }

    suspend fun setActive(id: Long, active: Boolean) {
        recurringTransactionRepository.setActiveAtomically(id, active)
    }

    suspend fun delete(id: Long) {
        recurringTransactionRepository.deleteById(id)
    }
}
