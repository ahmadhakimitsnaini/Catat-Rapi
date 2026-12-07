package com.example.catatrapi.domain.model

import java.math.BigDecimal

/**
 * Status hasil sinkronisasi harga pasar untuk satu aset portofolio (IV-07).
 */
enum class AssetSyncStatus {
    /** Harga baru berhasil diperoleh dari API dan disimpan ke Room dengan `PriceSource.API`. */
    UPDATED,

    /** Simbol atau jenis aset belum didukung feed API; harga lama di Room tetap dipertahankan. */
    SKIPPED_UNSUPPORTED,

    /** Pengambilan harga gagal (jaringan/timeout/HTTP); harga terakhir di Room tidak dihapus/dinolkan. */
    FAILED_PRESERVED_CACHE,
}

/**
 * Hasil sinkronisasi harga pasar untuk satu aset portofolio.
 */
data class AssetPriceSyncOutcome(
    val portfolioId: Long,
    val symbol: String,
    val status: AssetSyncStatus,
    val updatedPrice: BigDecimal? = null,
    val updatedAt: Long? = null,
    val providerName: String? = null,
    val message: String? = null,
)

/**
 * Ringkasan hasil sinkronisasi harga pasar seluruh portofolio (IV-07).
 */
data class MarketPriceSyncSummary(
    val totalRequested: Int = 0,
    val updatedCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val outcomes: List<AssetPriceSyncOutcome> = emptyList(),
    val syncedAtMillis: Long = 0L,
) {
    val hasAnyUpdate: Boolean
        get() = updatedCount > 0

    val hasAnyFailure: Boolean
        get() = failedCount > 0

    val isAllSucceeded: Boolean
        get() = totalRequested > 0 && failedCount == 0 && skippedCount == 0
}
