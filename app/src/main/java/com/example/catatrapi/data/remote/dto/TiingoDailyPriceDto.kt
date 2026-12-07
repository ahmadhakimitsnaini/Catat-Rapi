package com.example.catatrapi.data.remote.dto

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

/**
 * DTO respons Tiingo Daily EOD Prices (`GET https://api.tiingo.com/tiingo/daily/{ticker}/prices`).
 * Mendukung Mutual Fund (NAB/NAV), ETF, serta saham AS sebagai fallback (denominasi USD).
 */
data class TiingoDailyPriceDto(
    @SerializedName("date")
    val date: String? = null,
    @SerializedName("close")
    val close: BigDecimal? = null,
    @SerializedName("adjClose")
    val adjClose: BigDecimal? = null,
)
