package com.example.catatrapi.data.remote.api

import com.example.catatrapi.data.remote.dto.MetalPriceLatestResponseDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit API untuk MetalpriceAPI (`https://api.metalpriceapi.com/`).
 * Mengambil harga emas spot (`XAU`) sekaligus kurs `USD/IDR` dalam satu permintaan.
 * Hanya mengirim kode logam & mata uang publik — tanpa data keuangan pribadi (NFR-S6/S7).
 */
interface MetalPriceApi {

    @GET("v1/latest")
    suspend fun getLatestRates(
        @Query("api_key") apiKey: String,
        @Query("base") base: String = "USD",
        @Query("currencies") currencies: String = "XAU,IDR",
    ): MetalPriceLatestResponseDto

    companion object {
        const val BASE_URL = "https://api.metalpriceapi.com/"
    }
}
