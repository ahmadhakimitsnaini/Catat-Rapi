package com.example.catatrapi.domain.model

/**
 * Frekuensi eksekusi jadwal transaksi berulang (FT-07).
 */
enum class RecurringFrequency(val labelId: String) {
    DAILY("Harian"),
    WEEKLY("Mingguan"),
    MONTHLY("Bulanan"),
}
