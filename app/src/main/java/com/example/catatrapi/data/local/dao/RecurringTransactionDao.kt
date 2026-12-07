package com.example.catatrapi.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.catatrapi.data.local.entity.RecurringTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringTransactionDao {

    @Insert
    suspend fun insert(entity: RecurringTransactionEntity): Long

    @Update
    suspend fun update(entity: RecurringTransactionEntity)

    @Query("DELETE FROM recurring_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM recurring_transactions ORDER BY is_active DESC, next_run_at ASC, id DESC")
    fun observeAll(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions WHERE is_active = 1 ORDER BY next_run_at ASC, id DESC")
    fun observeActive(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions WHERE id = :id")
    suspend fun getById(id: Long): RecurringTransactionEntity?

    @Query(
        "SELECT * FROM recurring_transactions " +
            "WHERE is_active = 1 AND next_run_at <= :now " +
            "ORDER BY next_run_at ASC, id ASC"
    )
    suspend fun getDueActive(now: Long): List<RecurringTransactionEntity>

    @Query("UPDATE recurring_transactions SET is_active = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean)

    @Query("UPDATE recurring_transactions SET is_active = 0 WHERE wallet_id = :walletId AND is_active = 1")
    suspend fun pauseByWalletId(walletId: Long): Int

    @Query(
        "UPDATE recurring_transactions " +
            "SET last_run_at = :lastRunAt, next_run_at = :nextRunAt " +
            "WHERE id = :id"
    )
    suspend fun updateScheduleAfterRun(id: Long, lastRunAt: Long, nextRunAt: Long)
}
