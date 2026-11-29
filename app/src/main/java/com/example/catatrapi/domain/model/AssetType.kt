package com.example.catatrapi.domain.model

enum class AssetType(
    val defaultUnit: String,
    val label: String,
) {
    STOCK(defaultUnit = "lot", label = "Saham"),
    MUTUAL_FUND(defaultUnit = "unit", label = "Reksadana"),
    GOLD(defaultUnit = "gram", label = "Emas"),
    CRYPTO(defaultUnit = "koin", label = "Kripto"),
}
