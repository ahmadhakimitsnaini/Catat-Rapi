package com.example.catatrapi.data.remote.api

import java.util.concurrent.TimeUnit
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Lapisan cache HTTP tambahan di OkHttp (Bagian 2.5 PRD).
 * Catatan: Room tetap menjadi Single Source of Truth; cache HTTP ini hanya mengurangi
 * pemanggilan jaringan berulang dalam jendela waktu singkat.
 */
class MarketPriceCacheInterceptor(
    private val maxAgeMinutes: Int = DEFAULT_MAX_AGE_MINUTES,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful) {
            return response
        }

        val cacheControl = CacheControl.Builder()
            .maxAge(maxAgeMinutes, TimeUnit.MINUTES)
            .build()

        return response.newBuilder()
            .removeHeader("Pragma")
            .header("Cache-Control", cacheControl.toString())
            .build()
    }

    companion object {
        const val DEFAULT_MAX_AGE_MINUTES = 5
    }
}
