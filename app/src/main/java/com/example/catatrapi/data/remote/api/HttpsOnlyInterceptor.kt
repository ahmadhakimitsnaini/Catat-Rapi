package com.example.catatrapi.data.remote.api

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Interceptor keamanan jaringan (NFR-S6 & NFR-S7):
 * 1. Memastikan seluruh komunikasi jaringan menggunakan HTTPS (menolak HTTP plaintext).
 * 2. Hanya mengizinkan metode `GET` tanpa body agar tidak pernah ada data keuangan pribadi yang dikirim.
 * 3. Menghapus header autentikasi/cookie yang tidak relevan dan menambahkan User-Agent netral.
 */
class HttpsOnlyInterceptor(
    private val allowLoopbackHttpForTesting: Boolean = false,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val url = original.url

        if (!url.isHttps) {
            val isLoopback = url.host == "localhost" || url.host == "127.0.0.1"
            if (!(allowLoopbackHttpForTesting && isLoopback)) {
                throw IOException("Koneksi non-HTTPS ditolak oleh kebijakan keamanan NFR-S6: ${url.scheme}://${url.host}")
            }
        }

        if (!original.method.equals("GET", ignoreCase = true) || original.body != null) {
            throw IOException("Hanya permintaan GET simbol aset tanpa payload pribadi yang diizinkan (NFR-S7).")
        }

        val sanitizedRequest = original.newBuilder()
            .removeHeader("Authorization")
            .removeHeader("Cookie")
            .header("Accept", "application/json")
            .header("User-Agent", DEFAULT_USER_AGENT)
            .build()

        return chain.proceed(sanitizedRequest)
    }

    companion object {
        const val DEFAULT_USER_AGENT = "CatatRapi-MarketPriceClient/1.0 (Android)"
    }
}
