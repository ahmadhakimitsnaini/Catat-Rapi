package com.example.catatrapi.data.remote.dto

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

/**
 * DTO respons CoinMarketCap Quotes Latest v2
 * (`GET https://pro-api.coinmarketcap.com/v2/cryptocurrency/quotes/latest?symbol=BTC,ETH&convert=IDR`).
 */
data class CoinMarketCapQuotesResponseDto(
    @SerializedName("status")
    val status: CoinMarketCapStatusDto? = null,
    @SerializedName("data")
    val data: Map<String, List<CoinMarketCapAssetDto>>? = null,
)

data class CoinMarketCapStatusDto(
    @SerializedName("error_code")
    val errorCode: Int? = null,
    @SerializedName("error_message")
    val errorMessage: String? = null,
)

data class CoinMarketCapAssetDto(
    @SerializedName("id")
    val id: Long? = null,
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("symbol")
    val symbol: String? = null,
    @SerializedName("cmc_rank")
    val cmcRank: Int? = null,
    @SerializedName("is_active")
    val isActive: Int? = null,
    @SerializedName("last_updated")
    val lastUpdated: String? = null,
    @SerializedName("quote")
    val quote: Map<String, CoinMarketCapQuoteDto>? = null,
)

data class CoinMarketCapQuoteDto(
    @SerializedName("price")
    val price: BigDecimal? = null,
    @SerializedName("last_updated")
    val lastUpdated: String? = null,
)
