package com.example.catatrapi.data.remote.dto

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

/**
 * DTO respons Marketstack EOD v2 (`GET https://api.marketstack.com/v2/eod/latest`).
 */
data class MarketstackEodResponseDto(
    @SerializedName("data")
    val data: List<MarketstackEodEntryDto>? = null,
    @SerializedName("error")
    val error: MarketstackErrorDto? = null,
)

data class MarketstackEodEntryDto(
    @SerializedName("symbol")
    val symbol: String? = null,
    @SerializedName("exchange")
    val exchange: String? = null,
    @SerializedName("close")
    val close: BigDecimal? = null,
    @SerializedName("adj_close")
    val adjClose: BigDecimal? = null,
    @SerializedName("price_currency")
    val priceCurrency: String? = null,
    @SerializedName("date")
    val date: String? = null,
)

data class MarketstackErrorDto(
    @SerializedName("code")
    val code: String? = null,
    @SerializedName("message")
    val message: String? = null,
)
