package com.example.catatrapi.data.remote.api

import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class HttpsOnlyInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `NFR-S6 rejects plaintext HTTP requests in production configuration`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(HttpsOnlyInterceptor(allowLoopbackHttpForTesting = false))
            .build()

        val request = Request.Builder()
            .url(server.url("/v8/finance/chart/BBCA.JK"))
            .get()
            .build()

        try {
            client.newCall(request).execute()
            fail("Seharusnya menolak koneksi HTTP plaintext (NFR-S6).")
        } catch (err: IOException) {
            assertTrue(err.message.orEmpty().contains("non-HTTPS", ignoreCase = true))
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `NFR-S7 rejects non-GET requests with payload body`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(HttpsOnlyInterceptor(allowLoopbackHttpForTesting = true))
            .build()

        val request = Request.Builder()
            .url(server.url("/upload"))
            .post("""{"balance": 5000000}""".toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute()
            fail("Seharusnya menolak metode POST / payload pribadi (NFR-S7).")
        } catch (err: IOException) {
            assertTrue(err.message.orEmpty().contains("GET", ignoreCase = true))
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `NFR-S7 strips auth headers and MarketPriceCacheInterceptor applies max-age on success`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":true}""")
        )

        val client = OkHttpClient.Builder()
            .addInterceptor(HttpsOnlyInterceptor(allowLoopbackHttpForTesting = true))
            .addNetworkInterceptor(MarketPriceCacheInterceptor(maxAgeMinutes = 5))
            .build()

        val request = Request.Builder()
            .url(server.url("/v2/cryptocurrency/quotes/latest?symbol=BTC&convert=IDR"))
            .header("Authorization", "Bearer secret-token")
            .header("Cookie", "session=private")
            .header("X-CMC_PRO_API_KEY", "public-market-key")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            assertEquals(200, response.code)
            assertEquals("max-age=300", response.header("Cache-Control"))
        }

        val recorded = server.takeRequest()
        assertNull(recorded.getHeader("Authorization"))
        assertNull(recorded.getHeader("Cookie"))
        assertEquals("public-market-key", recorded.getHeader("X-CMC_PRO_API_KEY"))
        assertEquals("application/json", recorded.getHeader("Accept"))
        assertNotNull(recorded.getHeader("User-Agent"))
    }

    @Test
    fun `MarketPriceCacheInterceptor does not cache failed server responses`() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))

        val client = OkHttpClient.Builder()
            .addInterceptor(HttpsOnlyInterceptor(allowLoopbackHttpForTesting = true))
            .addNetworkInterceptor(MarketPriceCacheInterceptor(maxAgeMinutes = 5))
            .build()

        val request = Request.Builder()
            .url(server.url("/v1/mutual-funds/RDPU"))
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            assertEquals(503, response.code)
            assertNull(response.header("Cache-Control"))
        }
    }
}
