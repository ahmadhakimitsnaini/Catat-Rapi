package com.example.catatrapi.data.remote.api

/**
 * Kumpulan API key penyedia harga pasar yang disuntikkan dari `BuildConfig` (bersumber dari `local.properties`).
 */
data class MarketPriceApiKeys(
    val marketstackApiKey: String,
    val tiingoApiKey: String,
    val coinMarketCapApiKey: String,
    val metalPriceApiKey: String,
)
