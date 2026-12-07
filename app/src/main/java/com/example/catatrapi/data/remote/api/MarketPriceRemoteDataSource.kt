package com.example.catatrapi.data.remote.api

import com.example.catatrapi.data.remote.dto.MarketstackEodEntryDto
import com.example.catatrapi.domain.model.AssetType
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Permintaan harga pasar minimal yang hanya memuat identitas publik aset (NFR-S6 & NFR-S7).
 * Tidak ada nominal saldo, kuantitas kepemilikan, maupun harga beli rata-rata yang dikirim.
 */
data class MarketPriceFetchRequest(
    val portfolioId: Long,
    val assetType: AssetType,
    val symbol: String,
    val unit: String,
)

/**
 * Hasil pengambilan harga dari penyedia API eksternal untuk satu aset.
 */
sealed interface MarketPriceFetchResult {
    data class Success(
        val portfolioId: Long,
        val priceIdr: BigDecimal,
        val fetchedAtMillis: Long,
        val providerName: String,
    ) : MarketPriceFetchResult

    data class Unsupported(
        val portfolioId: Long,
        val reason: String,
    ) : MarketPriceFetchResult

    data class Failure(
        val portfolioId: Long,
        val reason: String,
    ) : MarketPriceFetchResult
}

interface MarketPriceRemoteDataSource {
    suspend fun fetchPrices(
        requests: List<MarketPriceFetchRequest>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Map<Long, MarketPriceFetchResult>
}

/**
 * Implementasi [MarketPriceRemoteDataSource] tanpa jaringan (untuk fallback test integrasi lokal).
 */
object NoOpMarketPriceRemoteDataSource : MarketPriceRemoteDataSource {
    override suspend fun fetchPrices(
        requests: List<MarketPriceFetchRequest>,
        nowMillis: Long,
    ): Map<Long, MarketPriceFetchResult> = requests.associate { req ->
        req.portfolioId to MarketPriceFetchResult.Failure(
            portfolioId = req.portfolioId,
            reason = "Penyedia harga jaringan tidak dikonfigurasi.",
        )
    }
}

/**
 * Orkestrator pengambilan harga pasar multi-provider untuk 4 kelas aset (IV-07):
 * - Saham (`STOCK`) -> [MarketstackApi] (IDX `*.XIDX` & global, konversi `lot` = 100 lembar),
 *   dengan fallback otomatis ke [TiingoApi] untuk saham AS (konversi USD -> IDR).
 * - Kripto (`CRYPTO`) -> [CoinMarketCapApi] (batch query `convert=IDR`).
 * - Emas (`GOLD`) -> [MetalPriceApi] (`XAU` & `IDR` -> USD/troy oz × kurs / 31.1034768 gram).
 * - Reksadana (`MUTUAL_FUND`) -> [TiingoApi] (NAB/NAV harian USD -> dikonversi ke IDR via kurs [MetalPriceApi]).
 *
 * Setiap kegagalan diisolasi per aset agar satu kegagalan jaringan/simbol tidak menggagalkan
 * sinkronisasi aset lain dan tidak pernah menghapus harga tersimpan di Room.
 */
@Singleton
class DefaultMarketPriceRemoteDataSource @Inject constructor(
    private val marketstackApi: MarketstackApi,
    private val tiingoApi: TiingoApi,
    private val coinMarketCapApi: CoinMarketCapApi,
    private val metalPriceApi: MetalPriceApi,
    private val apiKeys: MarketPriceApiKeys,
) : MarketPriceRemoteDataSource {

    private data class MetalPriceSnapshot(
        val usdIdrRate: BigDecimal,
        val goldUsdPerTroyOz: BigDecimal?,
        val fetchedAtMillis: Long,
    )

    override suspend fun fetchPrices(
        requests: List<MarketPriceFetchRequest>,
        nowMillis: Long,
    ): Map<Long, MarketPriceFetchResult> {
        if (requests.isEmpty()) return emptyMap()

        val results = LinkedHashMap<Long, MarketPriceFetchResult>(requests.size)
        var cachedMetalSnapshot: Result<MetalPriceSnapshot>? = null

        suspend fun getMetalPriceSnapshot(): Result<MetalPriceSnapshot> {
            cachedMetalSnapshot?.let { return it }
            val loaded = fetchMetalPriceSnapshot(nowMillis)
            cachedMetalSnapshot = loaded
            return loaded
        }

        // 1. Kripto: batch dalam 1 panggilan CoinMarketCap v2 agar hemat kredit & latensi
        val cryptoRequests = requests.filter { it.assetType == AssetType.CRYPTO }
        if (cryptoRequests.isNotEmpty()) {
            results.putAll(fetchCryptoPrices(cryptoRequests, nowMillis))
        }

        // 2. Saham: batch Marketstack v2 (IDX & global) + fallback Tiingo untuk saham AS
        val stockRequests = requests.filter { it.assetType == AssetType.STOCK }
        if (stockRequests.isNotEmpty()) {
            results.putAll(fetchStockPrices(stockRequests, nowMillis, ::getMetalPriceSnapshot))
        }

        // 3. Emas: MetalpriceAPI (XAU + IDR) sekali per batch untuk semua aset emas
        val goldRequests = requests.filter { it.assetType == AssetType.GOLD }
        if (goldRequests.isNotEmpty()) {
            results.putAll(fetchGoldPrices(goldRequests, ::getMetalPriceSnapshot))
        }

        // 4. Reksadana / Mutual Fund: Tiingo Daily NAV (USD) dikonversi ke IDR via MetalpriceAPI
        val mutualFundRequests = requests.filter { it.assetType == AssetType.MUTUAL_FUND }
        for (req in mutualFundRequests) {
            results[req.portfolioId] = fetchMutualFundPrice(req, nowMillis, ::getMetalPriceSnapshot)
        }

        return results
    }

    private suspend fun fetchCryptoPrices(
        requests: List<MarketPriceFetchRequest>,
        nowMillis: Long,
    ): Map<Long, MarketPriceFetchResult> {
        val mapped = requests.associateWith { MarketPriceSymbolMapper.toCoinMarketCapSymbol(it.symbol) }
        val validSymbols = mapped.values.filter { it.isNotBlank() }.distinct()
        if (validSymbols.isEmpty()) {
            return requests.associate {
                it.portfolioId to MarketPriceFetchResult.Unsupported(
                    portfolioId = it.portfolioId,
                    reason = "Simbol kripto tidak valid.",
                )
            }
        }

        val apiKey = apiKeys.coinMarketCapApiKey.trim()
        if (apiKey.isEmpty()) {
            return requests.associate {
                it.portfolioId to MarketPriceFetchResult.Failure(
                    portfolioId = it.portfolioId,
                    reason = "API key CoinMarketCap belum dikonfigurasi di local.properties.",
                )
            }
        }

        val response = runCatching {
            coinMarketCapApi.getLatestQuotesInIdr(
                apiKey = apiKey,
                symbolsCsv = validSymbols.joinToString(","),
                convert = CURRENCY_IDR,
            )
        }.getOrElse { err ->
            val msg = err.message ?: "Gagal menghubungi CoinMarketCap API."
            return requests.associate {
                it.portfolioId to MarketPriceFetchResult.Failure(
                    portfolioId = it.portfolioId,
                    reason = msg,
                )
            }
        }

        val errorCode = response.status?.errorCode ?: 0
        if (errorCode != 0) {
            val msg = response.status?.errorMessage ?: "CoinMarketCap error ($errorCode)."
            return requests.associate {
                it.portfolioId to MarketPriceFetchResult.Failure(
                    portfolioId = it.portfolioId,
                    reason = msg,
                )
            }
        }

        val dataBySymbol = response.data.orEmpty()
            .entries
            .associate { (key, value) -> key.trim().uppercase() to value }

        return requests.associate { req ->
            val cmcSymbol = mapped[req].orEmpty()
            val candidates = dataBySymbol[cmcSymbol].orEmpty()
            val bestAsset = candidates
                .filter { (it.isActive ?: 1) != 0 }
                .ifEmpty { candidates }
                .filter { asset ->
                    val price = asset.quote?.get(CURRENCY_IDR)?.price
                    price != null && price.signum() > 0
                }
                .minByOrNull { it.cmcRank ?: Int.MAX_VALUE }

            val idrQuote = bestAsset?.quote?.get(CURRENCY_IDR)
            val price = idrQuote?.price
            val result = if (price != null && price.signum() > 0) {
                val ts = MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis(
                    raw = idrQuote.lastUpdated ?: bestAsset.lastUpdated,
                    fallbackMillis = nowMillis,
                )
                MarketPriceFetchResult.Success(
                    portfolioId = req.portfolioId,
                    priceIdr = price,
                    fetchedAtMillis = ts,
                    providerName = MarketPriceSymbolMapper.PROVIDER_COINMARKETCAP,
                )
            } else {
                MarketPriceFetchResult.Failure(
                    portfolioId = req.portfolioId,
                    reason = "Harga IDR untuk kripto ${req.symbol} ($cmcSymbol) tidak ditemukan di CoinMarketCap.",
                )
            }
            req.portfolioId to result
        }
    }

    private suspend fun fetchStockPrices(
        requests: List<MarketPriceFetchRequest>,
        nowMillis: Long,
        getMetalPriceSnapshot: suspend () -> Result<MetalPriceSnapshot>,
    ): Map<Long, MarketPriceFetchResult> {
        val results = LinkedHashMap<Long, MarketPriceFetchResult>(requests.size)
        val validRequests = mutableListOf<Pair<MarketPriceFetchRequest, String>>()

        for (req in requests) {
            val marketstackSymbol = MarketPriceSymbolMapper.toMarketstackStockSymbol(req.symbol)
            if (marketstackSymbol.isBlank()) {
                results[req.portfolioId] = MarketPriceFetchResult.Unsupported(
                    portfolioId = req.portfolioId,
                    reason = "Simbol saham kosong.",
                )
            } else {
                validRequests.add(req to marketstackSymbol)
            }
        }
        if (validRequests.isEmpty()) return results

        val marketstackKey = apiKeys.marketstackApiKey.trim()
        var marketstackError: String? = null
        val entriesBySymbol: Map<String, MarketstackEodEntryDto> = if (marketstackKey.isEmpty()) {
            marketstackError = "API key Marketstack belum dikonfigurasi di local.properties."
            emptyMap()
        } else {
            val symbolsCsv = validRequests.map { it.second }.distinct().joinToString(",")
            runCatching {
                val dto = marketstackApi.getLatestEod(
                    accessKey = marketstackKey,
                    symbolsCsv = symbolsCsv,
                    limit = maxOf(validRequests.size * 2, 20),
                )
                if (dto.error != null) {
                    throw IllegalStateException(
                        dto.error.message ?: "Marketstack error (${dto.error.code}).",
                    )
                }
                dto.data.orEmpty()
                    .filter { !it.symbol.isNullOrBlank() }
                    .associateBy { it.symbol!!.trim().uppercase() }
            }.getOrElse { err ->
                marketstackError = err.message ?: "Gagal menghubungi Marketstack API."
                emptyMap()
            }
        }

        for ((req, marketstackSymbol) in validRequests) {
            val bareSymbol = req.symbol.trim().uppercase()
            val entry = entriesBySymbol[marketstackSymbol]
                ?: entriesBySymbol[bareSymbol]?.takeIf {
                    !MarketPriceSymbolMapper.isExplicitIdxSymbol(req.symbol)
                }
            val rawPrice = entry?.close ?: entry?.adjClose

            if (entry != null && rawPrice != null && rawPrice.signum() > 0) {
                val currency = entry.priceCurrency?.trim()?.uppercase().orEmpty()
                val entrySymbol = entry.symbol?.trim()?.uppercase().orEmpty()
                val isIdrPrice = when {
                    currency.isNotEmpty() -> currency == CURRENCY_IDR
                    else -> entry.exchange.equals(EXCHANGE_XIDX, ignoreCase = true) ||
                        entrySymbol.endsWith(".$EXCHANGE_XIDX")
                }

                val sharePriceIdrResult = if (isIdrPrice) {
                    Result.success(rawPrice)
                } else {
                    getMetalPriceSnapshot().map { snapshot ->
                        MarketPriceSymbolMapper.convertUsdToIdr(rawPrice, snapshot.usdIdrRate)
                    }
                }

                results[req.portfolioId] = sharePriceIdrResult.fold(
                    onSuccess = { sharePriceIdr ->
                        val unitPriceIdr = MarketPriceSymbolMapper.convertStockSharePriceToUnitPrice(
                            sharePriceIdr = sharePriceIdr,
                            unit = req.unit,
                        )
                        val ts = MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis(
                            raw = entry.date,
                            fallbackMillis = nowMillis,
                        )
                        MarketPriceFetchResult.Success(
                            portfolioId = req.portfolioId,
                            priceIdr = unitPriceIdr,
                            fetchedAtMillis = ts,
                            providerName = MarketPriceSymbolMapper.PROVIDER_MARKETSTACK,
                        )
                    },
                    onFailure = { err ->
                        MarketPriceFetchResult.Failure(
                            portfolioId = req.portfolioId,
                            reason = err.message ?: "Gagal mengonversi harga saham ${req.symbol} ke IDR.",
                        )
                    },
                )
            } else {
                // Fallback otomatis ke Tiingo untuk saham AS / non-IDX (mis. AAPL, MSFT, BRK-B)
                val tiingoTicker = MarketPriceSymbolMapper.toTiingoTicker(req.symbol)
                val canFallbackToTiingo = tiingoTicker.isNotBlank() &&
                    !MarketPriceSymbolMapper.isExplicitIdxSymbol(req.symbol)

                results[req.portfolioId] = if (canFallbackToTiingo) {
                    fetchStockViaTiingoFallback(
                        req = req,
                        tiingoTicker = tiingoTicker,
                        nowMillis = nowMillis,
                        getMetalPriceSnapshot = getMetalPriceSnapshot,
                        primaryError = marketstackError,
                    )
                } else {
                    MarketPriceFetchResult.Failure(
                        portfolioId = req.portfolioId,
                        reason = marketstackError
                            ?: "Harga saham $marketstackSymbol tidak ditemukan di Marketstack.",
                    )
                }
            }
        }

        return results
    }

    private suspend fun fetchStockViaTiingoFallback(
        req: MarketPriceFetchRequest,
        tiingoTicker: String,
        nowMillis: Long,
        getMetalPriceSnapshot: suspend () -> Result<MetalPriceSnapshot>,
        primaryError: String?,
    ): MarketPriceFetchResult {
        val tiingoKey = apiKeys.tiingoApiKey.trim()
        if (tiingoKey.isEmpty()) {
            return MarketPriceFetchResult.Failure(
                portfolioId = req.portfolioId,
                reason = primaryError ?: "API key Tiingo belum dikonfigurasi di local.properties.",
            )
        }

        return runCatching {
            val prices = tiingoApi.getLatestDailyPrices(
                ticker = tiingoTicker,
                token = tiingoKey,
            )
            val latest = prices.lastOrNull()
                ?: throw IllegalStateException("Respons harga saham AS $tiingoTicker dari Tiingo kosong.")
            val priceUsd = latest.close ?: latest.adjClose
                ?: throw IllegalStateException("Harga penutupan $tiingoTicker dari Tiingo kosong.")
            if (priceUsd.signum() <= 0) {
                throw IllegalStateException("Harga saham $tiingoTicker tidak valid: $priceUsd")
            }

            val fxSnapshot = getMetalPriceSnapshot().getOrThrow()
            val sharePriceIdr = MarketPriceSymbolMapper.convertUsdToIdr(
                amountUsd = priceUsd,
                usdIdrRate = fxSnapshot.usdIdrRate,
            )
            val unitPriceIdr = MarketPriceSymbolMapper.convertStockSharePriceToUnitPrice(
                sharePriceIdr = sharePriceIdr,
                unit = req.unit,
            )
            val ts = MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis(
                raw = latest.date,
                fallbackMillis = nowMillis,
            )
            MarketPriceFetchResult.Success(
                portfolioId = req.portfolioId,
                priceIdr = unitPriceIdr,
                fetchedAtMillis = ts,
                providerName = MarketPriceSymbolMapper.PROVIDER_TIINGO_STOCK,
            )
        }.getOrElse { err ->
            MarketPriceFetchResult.Failure(
                portfolioId = req.portfolioId,
                reason = err.message ?: primaryError ?: "Gagal mengambil harga saham ${req.symbol}.",
            )
        }
    }

    private suspend fun fetchGoldPrices(
        requests: List<MarketPriceFetchRequest>,
        getMetalPriceSnapshot: suspend () -> Result<MetalPriceSnapshot>,
    ): Map<Long, MarketPriceFetchResult> {
        val results = LinkedHashMap<Long, MarketPriceFetchResult>(requests.size)
        val supported = mutableListOf<MarketPriceFetchRequest>()
        for (req in requests) {
            if (MarketPriceSymbolMapper.isSupportedGoldSymbol(req.symbol)) {
                supported.add(req)
            } else {
                results[req.portfolioId] = MarketPriceFetchResult.Unsupported(
                    portfolioId = req.portfolioId,
                    reason = "Simbol emas ${req.symbol} tidak dikenali; gunakan XAU/GOLD/EMAS/ANTM.",
                )
            }
        }
        if (supported.isEmpty()) return results

        val goldQuoteResult = getMetalPriceSnapshot().mapCatching { snapshot ->
            val goldUsdPerOz = snapshot.goldUsdPerTroyOz
                ?: throw IllegalStateException("Harga emas spot (XAU) dari MetalpriceAPI kosong.")
            val idrPerGram = MarketPriceSymbolMapper.convertGoldUsdPerTroyOzToIdrPerGram(
                goldUsdPerTroyOz = goldUsdPerOz,
                usdIdrRate = snapshot.usdIdrRate,
            )
            idrPerGram to snapshot.fetchedAtMillis
        }

        goldQuoteResult.onSuccess { (idrPerGram, ts) ->
            for (req in supported) {
                results[req.portfolioId] = MarketPriceFetchResult.Success(
                    portfolioId = req.portfolioId,
                    priceIdr = idrPerGram,
                    fetchedAtMillis = ts,
                    providerName = MarketPriceSymbolMapper.PROVIDER_METALPRICE,
                )
            }
        }.onFailure { err ->
            val msg = err.message ?: "Gagal mengambil harga emas spot dari MetalpriceAPI."
            for (req in supported) {
                results[req.portfolioId] = MarketPriceFetchResult.Failure(
                    portfolioId = req.portfolioId,
                    reason = msg,
                )
            }
        }

        return results
    }

    private suspend fun fetchMutualFundPrice(
        req: MarketPriceFetchRequest,
        nowMillis: Long,
        getMetalPriceSnapshot: suspend () -> Result<MetalPriceSnapshot>,
    ): MarketPriceFetchResult {
        val ticker = MarketPriceSymbolMapper.toTiingoTicker(req.symbol)
        if (ticker.isBlank()) {
            return MarketPriceFetchResult.Unsupported(
                portfolioId = req.portfolioId,
                reason = "Kode reksadana tidak valid untuk Tiingo.",
            )
        }

        val tiingoKey = apiKeys.tiingoApiKey.trim()
        if (tiingoKey.isEmpty()) {
            return MarketPriceFetchResult.Failure(
                portfolioId = req.portfolioId,
                reason = "API key Tiingo belum dikonfigurasi di local.properties.",
            )
        }

        return runCatching {
            val prices = tiingoApi.getLatestDailyPrices(
                ticker = ticker,
                token = tiingoKey,
            )
            val latest = prices.lastOrNull()
                ?: throw IllegalStateException("Respons NAB reksadana $ticker dari Tiingo kosong.")
            val navUsd = latest.close ?: latest.adjClose
                ?: throw IllegalStateException("Nilai NAB reksadana $ticker dari Tiingo kosong.")
            if (navUsd.signum() <= 0) {
                throw IllegalStateException("Nilai NAB reksadana $ticker tidak valid: $navUsd")
            }

            val fxSnapshot = getMetalPriceSnapshot().getOrThrow()
            val navIdr = MarketPriceSymbolMapper.convertUsdToIdr(
                amountUsd = navUsd,
                usdIdrRate = fxSnapshot.usdIdrRate,
            )
            val ts = MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis(
                raw = latest.date,
                fallbackMillis = nowMillis,
            )
            MarketPriceFetchResult.Success(
                portfolioId = req.portfolioId,
                priceIdr = navIdr,
                fetchedAtMillis = ts,
                providerName = MarketPriceSymbolMapper.PROVIDER_TIINGO_MUTUAL_FUND,
            )
        }.getOrElse { err ->
            MarketPriceFetchResult.Failure(
                portfolioId = req.portfolioId,
                reason = err.message ?: "Gagal mengambil NAB reksadana $ticker dari Tiingo.",
            )
        }
    }

    private suspend fun fetchMetalPriceSnapshot(nowMillis: Long): Result<MetalPriceSnapshot> {
        val apiKey = apiKeys.metalPriceApiKey.trim()
        if (apiKey.isEmpty()) {
            return Result.failure(
                IllegalStateException("API key MetalpriceAPI belum dikonfigurasi di local.properties."),
            )
        }

        return runCatching {
            val dto = metalPriceApi.getLatestRates(
                apiKey = apiKey,
                base = CURRENCY_USD,
                currencies = "XAU,IDR",
            )
            if (dto.success == false) {
                throw IllegalStateException(
                    dto.error?.message ?: "MetalpriceAPI mengembalikan status gagal.",
                )
            }
            val rates = dto.rates.orEmpty()
            val usdIdrRate = rates[CURRENCY_IDR]
                ?.takeIf { it.signum() > 0 }
                ?: throw IllegalStateException("Kurs USD/IDR dari MetalpriceAPI kosong.")

            val goldUsdPerOz = MarketPriceSymbolMapper.extractGoldUsdPerTroyOz(rates)
            val ts = dto.timestamp?.takeIf { it > 0L }?.times(1_000L) ?: nowMillis

            MetalPriceSnapshot(
                usdIdrRate = usdIdrRate,
                goldUsdPerTroyOz = goldUsdPerOz,
                fetchedAtMillis = ts,
            )
        }
    }

    private companion object {
        const val CURRENCY_IDR = "IDR"
        const val CURRENCY_USD = "USD"
        const val EXCHANGE_XIDX = "XIDX"
    }
}
