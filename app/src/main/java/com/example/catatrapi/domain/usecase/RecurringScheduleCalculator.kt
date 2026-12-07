package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.RecurringFrequency
import java.time.Instant
import java.time.ZoneId

/**
 * Utilitas perhitungan tanggal eksekusi berikutnya untuk transaksi berulang (FT-07).
 * Menggunakan kalender lokal (`ZonedDateTime`) agar frekuensi `MONTHLY` menangani panjang bulan
 * 28/29/30/31 hari secara akurat tanpa drift milidetik.
 */
object RecurringScheduleCalculator {

    /**
     * Memajukan [currentNextRunAt] sesuai [frequency] hingga berada setelah [nowMillis].
     * Menjamin jadwal yang terlewat (mis. perangkat mati beberapa hari) tidak memicu loop tak terbatas
     * maupun eksekusi ganda pada hari yang sama.
     */
    fun computeNextRunAt(
        currentNextRunAt: Long,
        frequency: RecurringFrequency,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        var candidate = Instant.ofEpochMilli(currentNextRunAt).atZone(zoneId)
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        do {
            candidate = when (frequency) {
                RecurringFrequency.DAILY -> candidate.plusDays(1)
                RecurringFrequency.WEEKLY -> candidate.plusWeeks(1)
                RecurringFrequency.MONTHLY -> candidate.plusMonths(1)
            }
        } while (!candidate.toInstant().isAfter(nowInstant))
        return candidate.toInstant().toEpochMilli()
    }
}
