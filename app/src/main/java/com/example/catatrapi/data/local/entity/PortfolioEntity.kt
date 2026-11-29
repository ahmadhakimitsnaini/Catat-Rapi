package com.example.catatrapi.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.PriceSource
import java.math.BigDecimal

/**
 * Modul 3 (IV-01, IV-06): Entitas posisi aset portofolio (`portfolios`).
 * Kombinasi `(asset_type, symbol)` dijamin unik oleh indeks database.
 */
@Entity(
    tableName = "portfolios",
    indices = [
        Index(value = ["asset_type", "symbol"], unique = true),
    ],
)
data class PortfolioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "asset_type") val assetType: AssetType,
    val symbol: String,
    val name: String,
    val unit: String,
    val quantity: BigDecimal = BigDecimal.ZERO,
    @ColumnInfo(name = "avg_buy_price") val avgBuyPrice: BigDecimal = BigDecimal.ZERO,
    @ColumnInfo(name = "last_price") val lastPrice: BigDecimal? = null,
    @ColumnInfo(name = "last_price_at") val lastPriceAt: Long? = null,
    @ColumnInfo(name = "price_source") val priceSource: PriceSource = PriceSource.MANUAL,
)
