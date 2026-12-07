package com.example.catatrapi.data.remote.api

import com.example.catatrapi.data.remote.dto.MarketstackEodResponseDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit API untuk Marketstack v2 (`https://api.marketstack.com/`).
 * Digunakan untuk harga penutupan terbaru saham IDX (`*.XIDX`) dan saham global.
 * Hanya mengirim simbol ticker publik — tanpa data keuangan pribadi (NFR-S6/S7).
 */
interface MarketstackApi {

    @GET("v2/eod/latest")
    suspend fun getLatestEod(
        @Query("access_key") accessKey: String,
        @Query("symbols") symbolsCsv: String,
        @Query("limit") limit: Int = 100,
    ): MarketstackEodResponseDto

    companion object {
        const val BASE_URL = "https://api.marketstack.com/"
    }
}
