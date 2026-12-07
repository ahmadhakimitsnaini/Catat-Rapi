package com.example.catatrapi.data.repository

import androidx.room.withTransaction
import com.example.catatrapi.data.local.dao.RecurringTransactionDao
import com.example.catatrapi.data.local.dao.TransactionDao
import com.example.catatrapi.data.local.dao.WalletDao
import com.example.catatrapi.data.local.db.CatatRapiDatabase
import com.example.catatrapi.data.local.entity.TransactionEntity
import com.example.catatrapi.data.mapper.toDomain
import com.example.catatrapi.data.mapper.toEntity
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.ExecutedRecurringTransaction
import com.example.catatrapi.domain.model.RecurringExecutionSummary
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.SkippedRecurringTransaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.RecurringTransactionRepository
import com.example.catatrapi.domain.usecase.RecurringScheduleCalculator
import java.math.BigDecimal
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RecurringTransactionRepositoryImpl @Inject constructor(
    private val database: CatatRapiDatabase,
    private val recurringTransactionDao: RecurringTransactionDao,
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
) : RecurringTransactionRepository {

    override fun observeAll(): Flow<List<RecurringTransaction>> =
        recurringTransactionDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeActive(): Flow<List<RecurringTransaction>> =
        recurringTransactionDao.observeActive().map { list -> list.map { it.toDomain() } }

    override suspend fun getById(id: Long): RecurringTransaction? =
        recurringTransactionDao.getById(id)?.toDomain()

    override suspend fun createAtomically(schedule: RecurringTransaction): Long {
        return database.withTransaction {
            if (schedule.type != TransactionType.INCOME && schedule.type != TransactionType.EXPENSE) {
                throw DomainException.InvalidRecurringTransactionException(
                    "Transaksi berulang hanya mendukung tipe Pemasukan atau Pengeluaran.",
                )
            }
            if (schedule.amount.signum() <= 0) {
                throw DomainException.InvalidRecurringTransactionException(
                    "Nominal transaksi berulang harus lebih besar dari nol.",
                )
            }
            val wallet = walletDao.getById(schedule.walletId)
                ?: throw DomainException.InvalidRecurringTransactionException("Dompet tidak ditemukan.")
            if (wallet.isArchived) {
                throw DomainException.InvalidRecurringTransactionException(
                    "Dompet yang sudah diarsipkan tidak dapat digunakan untuk transaksi berulang.",
                )
            }
            recurringTransactionDao.insert(schedule.copy(id = 0).toEntity())
        }
    }

    override suspend fun setActiveAtomically(id: Long, active: Boolean) {
        database.withTransaction {
            val entity = recurringTransactionDao.getById(id)
                ?: throw DomainException.RecurringTransactionNotFoundException()
            if (active) {
                val wallet = walletDao.getById(entity.walletId)
                    ?: throw DomainException.InvalidRecurringTransactionException("Dompet terkait tidak ditemukan.")
                if (wallet.isArchived) {
                    throw DomainException.InvalidRecurringTransactionException(
                        "Jadwal tidak dapat diaktifkan karena dompet \"${wallet.name}\" telah diarsipkan.",
                    )
                }
            }
            recurringTransactionDao.setActive(id, active)
        }
    }

    override suspend fun deleteById(id: Long) {
        recurringTransactionDao.deleteById(id)
    }

    override suspend fun executeDueSchedulesAtomically(
        now: Long,
        zoneId: ZoneId,
    ): RecurringExecutionSummary {
        val dueEntities = recurringTransactionDao.getDueActive(now)
        if (dueEntities.isEmpty()) return RecurringExecutionSummary()

        val executed = mutableListOf<ExecutedRecurringTransaction>()
        val skipped = mutableListOf<SkippedRecurringTransaction>()

        // Setiap jadwal dieksekusi dalam transaksi Room terisolasi agar kegagalan satu jadwal
        // (mis. saldo tidak cukup) tidak membatalkan eksekusi jadwal lain yang valid.
        for (candidate in dueEntities) {
            database.withTransaction {
                val fresh = recurringTransactionDao.getById(candidate.id) ?: return@withTransaction
                if (!fresh.isActive || fresh.nextRunAt > now) {
                    return@withTransaction
                }

                val schedule = fresh.toDomain()
                val wallet = walletDao.getById(schedule.walletId)
                if (wallet == null || wallet.isArchived) {
                    recurringTransactionDao.setActive(schedule.id, false)
                    skipped.add(
                        SkippedRecurringTransaction(
                            schedule = schedule.copy(isActive = false),
                            walletName = wallet?.name,
                            reason = if (wallet == null) {
                                "Dompet terkait tidak ditemukan; jadwal dijeda."
                            } else {
                                "Dompet \"${wallet.name}\" telah diarsipkan; jadwal dijeda."
                            },
                        ),
                    )
                    return@withTransaction
                }

                if (schedule.type == TransactionType.EXPENSE && wallet.balance < schedule.amount) {
                    skipped.add(
                        SkippedRecurringTransaction(
                            schedule = schedule,
                            walletName = wallet.name,
                            reason = "Saldo dompet \"${wallet.name}\" tidak mencukupi untuk pengeluaran berulang.",
                        ),
                    )
                    return@withTransaction
                }

                val nextRunAt = RecurringScheduleCalculator.computeNextRunAt(
                    currentNextRunAt = schedule.nextRunAt,
                    frequency = schedule.frequency,
                    nowMillis = now,
                    zoneId = zoneId,
                )

                val txNote = schedule.note?.takeIf { it.isNotBlank() }
                    ?: "Transaksi berulang (${schedule.frequency.labelId})"

                val txId = transactionDao.insert(
                    TransactionEntity(
                        walletId = schedule.walletId,
                        toWalletId = null,
                        type = schedule.type,
                        amount = schedule.amount,
                        fee = BigDecimal.ZERO,
                        category = schedule.category.name,
                        note = txNote,
                        occurredAt = now,
                        createdAt = now,
                    ),
                )

                val updatedBalance = when (schedule.type) {
                    TransactionType.INCOME -> wallet.balance + schedule.amount
                    TransactionType.EXPENSE -> wallet.balance - schedule.amount
                    else -> wallet.balance
                }
                walletDao.updateBalance(wallet.id, updatedBalance)
                recurringTransactionDao.updateScheduleAfterRun(
                    id = schedule.id,
                    lastRunAt = now,
                    nextRunAt = nextRunAt,
                )

                executed.add(
                    ExecutedRecurringTransaction(
                        schedule = schedule.copy(lastRunAt = now, nextRunAt = nextRunAt),
                        createdTransactionId = txId,
                        walletName = wallet.name,
                        executedAt = now,
                        nextRunAt = nextRunAt,
                    ),
                )
            }
        }

        return RecurringExecutionSummary(
            executedItems = executed,
            skippedItems = skipped,
        )
    }
}
