package com.example.catatrapi.domain.repository

import com.example.catatrapi.domain.model.RecurringExecutionSummary
import com.example.catatrapi.domain.model.RecurringTransaction
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

interface RecurringTransactionRepository {
    fun observeAll(): Flow<List<RecurringTransaction>>
    fun observeActive(): Flow<List<RecurringTransaction>>
    suspend fun getById(id: Long): RecurringTransaction?

    /** FT-07: Validasi nominal > 0, tipe INCOME/EXPENSE, dompet aktif, lalu simpan jadwal baru. */
    suspend fun createAtomically(schedule: RecurringTransaction): Long

    /** FT-07: Jeda atau aktifkan kembali jadwal (menolak re-aktivasi bila dompet sudah diarsipkan). */
    suspend fun setActiveAtomically(id: Long, active: Boolean)

    /** FT-07: Hapus jadwal transaksi berulang. */
    suspend fun deleteById(id: Long)

    /**
     * FT-07: Eksekusi seluruh jadwal aktif yang sudah jatuh tempo (`next_run_at <= now`) secara atomik
     * per jadwal: insert `Transactions`, update `Wallets.balance`, dan majukan `next_run_at`.
     */
    suspend fun executeDueSchedulesAtomically(
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): RecurringExecutionSummary
}
