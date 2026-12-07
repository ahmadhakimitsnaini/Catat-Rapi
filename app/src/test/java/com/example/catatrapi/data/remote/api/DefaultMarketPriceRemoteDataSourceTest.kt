package com.example.catatrapi.data.remote.api

import com.example.catatrapi.domain.model.AssetType
import com.google.gson.GsonBuilder
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class DefaultMarketPriceRemoteDataSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var dataSource: DefaultMarketPriceRemoteDataSource

    private val testKeys = MarketPriceApiKeys(
        marketstackApiKey = "ms-test-key",
        tiingoApiKey = "tiingo-test-key",
        coinMarketCapApiKey = "cmc-test-key",
        metalPriceApiKey = "metal-test-key",
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        val client = OkHttpClient.Builder()
            .addInterceptor(HttpsOnlyInterceptor(allowLoopbackHttpForTesting = true))
            .addNetworkInterceptor(MarketPriceCacheInterceptor())
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()

        dataSource = DefaultMarketPriceRemoteDataSource(
            marketstackApi = retrofit.create(MarketstackApi::class.java),
            tiingoApi = retrofit.create(TiingoApi::class.java),
            coinMarketCapApi = retrofit.create(CoinMarketCapApi::class.java),
            metalPriceApi = retrofit.create(MetalPriceApi::class.java),
            apiKeys = testKeys,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `fetches all 4 asset classes including Tiingo US stock fallback and reuses single FX call`() = runTest {
        val recordedPaths = mutableListOf<String>()
        var metalApiCalls = 0
        var cmcHeaderKey: String? = null

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedPaths.add(path)
                return when {
                    path.startsWith("/v2/eod/latest") -> {
                        assertTrue(path.contains("access_key=ms-test-key"))
                        MockResponse().setResponseCode(200).setBody(
                            """
                            {
                              "data": [
                                {
                                  "symbol": "BBCA.XIDX",
                                  "exchange": "XIDX",
                                  "close": 9850,
                                  "price_currency": "IDR",
                                  "date": "2026-12-04T00:00:00+0000"
                                }
                              ]
                            }
                            """.trimIndent(),
                        )
                    }
                    path.startsWith("/tiingo/daily/AAPL/prices") -> {
                        assertTrue(path.contains("token=tiingo-test-key"))
                        MockResponse().setResponseCode(200).setBody(
                            """[{"date":"2026-12-04T00:00:00.000Z","close":225.00,"adjClose":225.00}]""",
                        )
                    }
                    path.startsWith("/tiingo/daily/VFINX/prices") -> {
                        assertTrue(path.contains("token=tiingo-test-key"))
                        MockResponse().setResponseCode(200).setBody(
                            """[{"date":"2026-12-04T00:00:00.000Z","close":500.50,"adjClose":500.50}]""",
                        )
                    }
                    path.startsWith("/v2/cryptocurrency/quotes/latest") -> {
                        cmcHeaderKey = request.getHeader("X-CMC_PRO_API_KEY")
                        MockResponse().setResponseCode(200).setBody(
                            """
                            {
                              "status": { "error_code": 0, "error_message": null },
                              "data": {
                                "BTC": [
                                  {
                                    "id": 99999,
                                    "symbol": "BTC",
                                    "cmc_rank": 4500,
                                    "is_active": 1,
                                    "quote": { "IDR": { "price": 12345, "last_updated": "2026-12-07T03:20:00.000Z" } }
                                  },
                                  {
                                    "id": 1,
                                    "symbol": "BTC",
                                    "cmc_rank": 1,
                                    "is_active": 1,
                                    "quote": { "IDR": { "price": 1520000000, "last_updated": "2026-12-07T03:23:00.000Z" } }
                                  }
                                ],
                                "ETH": [
                                  {
                                    "id": 1027,
                                    "symbol": "ETH",
                                    "cmc_rank": 2,
                                    "is_active": 1,
                                    "quote": { "IDR": { "price": 42500000, "last_updated": "2026-12-07T03:23:00.000Z" } }
                                  }
                                ]
                              }
                            }
                            """.trimIndent(),
                        )
                    }
                    path.startsWith("/v1/latest") -> {
                        metalApiCalls++
                        assertTrue(path.contains("api_key=metal-test-key"))
                        MockResponse().setResponseCode(200).setBody(
                            """
                            {
                              "success": true,
                              "base": "USD",
                              "timestamp": 1760000200,
                              "rates": {
                                "IDR": 16000,
                                "XAU": 0.0003703704,
                                "USDXAU": 2700
                              }
                            }
                            """.trimIndent(),
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val results = dataSource.fetchPrices(
            requests = listOf(
                MarketPriceFetchRequest(1L, AssetType.STOCK, "BBCA", "lot"),
                MarketPriceFetchRequest(2L, AssetType.CRYPTO, "BTC", "koin"),
                MarketPriceFetchRequest(3L, AssetType.CRYPTO, "ETH", "koin"),
                MarketPriceFetchRequest(4L, AssetType.GOLD, "ANTM", "gram"),
                MarketPriceFetchRequest(5L, AssetType.MUTUAL_FUND, "VFINX", "unit"),
                MarketPriceFetchRequest(6L, AssetType.STOCK, "AAPL", "lembar"),
            ),
            nowMillis = 1_760_000_500_000L,
        )

        // 1. Saham IDX via Marketstack (9850 IDR * 100 lembar/lot)
        val bbca = results[1L] as MarketPriceFetchResult.Success
        assertEquals(0, BigDecimal("985000.00").compareTo(bbca.priceIdr))
        assertEquals(Instant.parse("2026-12-04T00:00:00Z").toEpochMilli(), bbca.fetchedAtMillis)
        assertEquals(MarketPriceSymbolMapper.PROVIDER_MARKETSTACK, bbca.providerName)

        // 2. Kripto via CoinMarketCap v2 (memilih cmc_rank tertinggi = 1)
        val btc = results[2L] as MarketPriceFetchResult.Success
        assertEquals(0, BigDecimal("1520000000").compareTo(btc.priceIdr))
        assertEquals(Instant.parse("2026-12-07T03:23:00Z").toEpochMilli(), btc.fetchedAtMillis)
        assertEquals("cmc-test-key", cmcHeaderKey)

        val eth = results[3L] as MarketPriceFetchResult.Success
        assertEquals(0, BigDecimal("42500000").compareTo(eth.priceIdr))

        // 3. Emas via MetalpriceAPI (2700 USD/oz * 16000 / 31.1034768 = 1,388,912.25 IDR/gram)
        val gold = results[4L] as MarketPriceFetchResult.Success
        assertEquals(0, BigDecimal("1388912.25").compareTo(gold.priceIdr))
        assertEquals(1_760_000_200_000L, gold.fetchedAtMillis)

        // 4. Reksadana via Tiingo + kurs MetalpriceAPI (500.50 USD * 16000 = 8,008,000.00 IDR)
        val mutualFund = results[5L] as MarketPriceFetchResult.Success
        assertEquals(0, BigDecimal("8008000.00").compareTo(mutualFund.priceIdr))
        assertEquals(MarketPriceSymbolMapper.PROVIDER_TIINGO_MUTUAL_FUND, mutualFund.providerName)

        // 5. Saham AS fallback ke Tiingo (225.00 USD * 16000 = 3,600,000.00 IDR)
        val aapl = results[6L] as MarketPriceFetchResult.Success
        assertEquals(0, BigDecimal("3600000.00").compareTo(aapl.priceIdr))
        assertEquals(MarketPriceSymbolMapper.PROVIDER_TIINGO_STOCK, aapl.providerName)

        // MetalpriceAPI hanya dipanggil 1x per batch untuk GOLD + US STOCK + MUTUAL_FUND
        assertEquals(1, metalApiCalls)

        // NFR-S7: Pastikan hanya simbol aset yang muncul di request path, tanpa data keuangan pribadi
        assertTrue(recordedPaths.isNotEmpty())
        recordedPaths.forEach { path ->
            assertFalse(path.contains("balance", ignoreCase = true))
            assertFalse(path.contains("wallet", ignoreCase = true))
            assertFalse(path.contains("quantity", ignoreCase = true))
        }
    }

    @Test
    fun `isolates failures per asset class so partial outages do not fail entire batch`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/v2/eod/latest") -> MockResponse().setResponseCode(200).setBody(
                        """{"data":[{"symbol":"BBCA.XIDX","exchange":"XIDX","close":10100,"price_currency":"IDR","date":"2026-12-04T00:00:00+0000"}]}""",
                    )
                    path.startsWith("/tiingo/daily/") -> MockResponse().setResponseCode(503)
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }

        val results = dataSource.fetchPrices(
            requests = listOf(
                MarketPriceFetchRequest(1L, AssetType.STOCK, "BBCA", "lot"),
                MarketPriceFetchRequest(2L, AssetType.MUTUAL_FUND, "VFINX", "unit"),
                MarketPriceFetchRequest(3L, AssetType.GOLD, "UNKNOWN-GOLD", "gram"),
            ),
            nowMillis = 1_760_000_999_000L,
        )

        assertTrue(results[1L] is MarketPriceFetchResult.Success)
        assertTrue(results[2L] is MarketPriceFetchResult.Failure)
        assertTrue(results[3L] is MarketPriceFetchResult.Unsupported)
    }

    @Test
    fun `fails cleanly when API key is missing without hitting network`() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor(HttpsOnlyInterceptor(allowLoopbackHttpForTesting = true))
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()

        val emptyKeyDataSource = DefaultMarketPriceRemoteDataSource(
            marketstackApi = retrofit.create(MarketstackApi::class.java),
            tiingoApi = retrofit.create(TiingoApi::class.java),
            coinMarketCapApi = retrofit.create(CoinMarketCapApi::class.java),
            metalPriceApi = retrofit.create(MetalPriceApi::class.java),
            apiKeys = MarketPriceApiKeys("", "", "", ""),
        )

        val results = emptyKeyDataSource.fetchPrices(
            requests = listOf(
                MarketPriceFetchRequest(1L, AssetType.CRYPTO, "BTC", "koin"),
                MarketPriceFetchRequest(2L, AssetType.GOLD, "XAU", "gram"),
            ),
        )

        assertTrue(results[1L] is MarketPriceFetchResult.Failure)
        assertTrue(results[2L] is MarketPriceFetchResult.Failure)
        assertEquals(0, server.requestCount)
    }
}
