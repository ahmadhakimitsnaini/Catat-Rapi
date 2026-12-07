package com.example.catatrapi.data.remote.api

import com.example.catatrapi.data.remote.dto.CoinMarketCapQuotesResponseDto
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

/**
 * Retrofit API untuk CoinMarketCap Pro v2 (`https://pro-api.coinmarketcap.com/`).
 * Mengambil harga kripto terbaru secara batch langsung dalam mata uang `IDR`.
 * Hanya mengirim simbol kripto publik — tanpa data keuangan pribadi (NFR-S6/S7).
 */
interface CoinMarketCapApi {

    @GET("v2/cryptocurrency/quotes/latest")
    suspend fun getLatestQuotesInIdr(
        @Header("X-CMC_PRO_API_KEY") apiKey: String,
        @Query("symbol") symbolsCsv: String,
        @Query("convert") convert: String = "IDR",
    ): CoinMarketCapQuotesResponseDto

    companion object {
        const val BASE_URL = "https://pro-api.coinmarketcap.com/"
    }
}
