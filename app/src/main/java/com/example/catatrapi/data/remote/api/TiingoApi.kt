package com.example.catatrapi.data.remote.api

import com.example.catatrapi.data.remote.dto.TiingoDailyPriceDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit API untuk Tiingo Daily EOD (`https://api.tiingo.com/`).
 * Digunakan untuk NAB Reksadana/ETF (Mutual Fund) serta fallback saham AS (denominasi USD).
 * Autentikasi menggunakan query `token` sehingga tetap mematuhi kebijakan tanpa header `Authorization` (NFR-S7).
 */
interface TiingoApi {

    @GET("tiingo/daily/{ticker}/prices")
    suspend fun getLatestDailyPrices(
        @Path("ticker") ticker: String,
        @Query("token") token: String,
    ): List<TiingoDailyPriceDto>

    companion object {
        const val BASE_URL = "https://api.tiingo.com/"
    }
}
