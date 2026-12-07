package com.example.catatrapi.data.remote.api

import com.example.catatrapi.domain.model.AssetType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * Pemetaan simbol aset pengguna ke format penyedia API pasar serta konversi satuan ke IDR.
 *
 * Pemetaan penyedia per kelas aset:
 * - [AssetType.STOCK]: Marketstack v2 (`BBCA` / `BBCA.JK` -> `BBCA.XIDX`, dikalikan 100 bila satuan `lot`),
 *   dengan fallback otomatis ke Tiingo untuk saham AS (`AAPL`, `BRK-B`, dst., konversi USD -> IDR).
 * - [AssetType.CRYPTO]: CoinMarketCap v2 (`BTC`, `ETH`, `SOL`, dll., langsung dalam `IDR`).
 * - [AssetType.GOLD]: MetalpriceAPI (`XAU` & `IDR` dalam 1 request -> konversi USD/troy oz ke IDR/gram).
 * - [AssetType.MUTUAL_FUND]: Tiingo Daily EOD NAV (`VFINX`, `FXAIX`, ETF, dst., konversi USD -> IDR).
 */
object MarketPriceSymbolMapper {

    val IDX_SHARES_PER_LOT: BigDecimal = BigDecimal("100")
    val GRAMS_PER_TROY_OUNCE: BigDecimal = BigDecimal("31.1034768")
    const val PROVIDER_MARKETSTACK = "Marketstack"
    const val PROVIDER_TIINGO_STOCK = "Tiingo (US Stock)"
    const val PROVIDER_TIINGO_MUTUAL_FUND = "Tiingo (Mutual Fund)"
    const val PROVIDER_COINMARKETCAP = "CoinMarketCap"
    const val PROVIDER_METALPRICE = "MetalpriceAPI (XAU/IDR)"

    private const val PRICE_SCALE = 2
    private const val XAU_INVERSE_SCALE = 8
    private val COMPACT_OFFSET_ISO_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ")

    private val CRYPTO_NAME_TO_SYMBOL: Map<String, String> = mapOf(
        "BITCOIN" to "BTC",
        "ETHEREUM" to "ETH",
        "TETHER" to "USDT",
        "USD-COIN" to "USDC",
        "USDCOIN" to "USDC",
        "BINANCECOIN" to "BNB",
        "SOLANA" to "SOL",
        "RIPPLE" to "XRP",
        "CARDANO" to "ADA",
        "DOGECOIN" to "DOGE",
        "POLKADOT" to "DOT",
        "AVALANCHE" to "AVAX",
        "AVALANCHE-2" to "AVAX",
        "CHAINLINK" to "LINK",
        "LITECOIN" to "LTC",
        "TRON" to "TRX",
        "THE-OPEN-NETWORK" to "TON",
        "TONCOIN" to "TON",
        "SHIBA-INU" to "SHIB",
        "POLYGON" to "POL",
        "POLYGON-ECOSYSTEM-TOKEN" to "POL",
        "STELLAR" to "XLM",
        "UNISWAP" to "UNI",
        "COSMOS" to "ATOM",
    )

    private val SUPPORTED_GOLD_SYMBOLS: Set<String> = setOf(
        "XAU",
        "GOLD",
        "EMAS",
        "ANTM",
        "ANTAM",
        "LM",
        "XAUUSD",
        "XAUUSD=X",
        "GC=F",
    )

    /**
     * Memetakan simbol saham pengguna ke format ticker Marketstack.
     * - `BBCA` -> `BBCA.XIDX`
     * - `BBCA.JK` -> `BBCA.XIDX` (kompatibilitas konvensi IDX)
     * - `AAPL.US` -> `AAPL`
     * - `BRK-B` / `BBCA.XIDX` -> dipertahankan apa adanya
     */
    fun toMarketstackStockSymbol(symbol: String): String {
        val normalized = symbol.trim().uppercase()
        if (normalized.isEmpty()) return ""
        return when {
            normalized.endsWith(".JK") -> "${normalized.removeSuffix(".JK")}.XIDX"
            normalized.endsWith(".US") -> normalized.removeSuffix(".US")
            normalized.contains('.') || normalized.contains('-') -> normalized
            else -> "$normalized.XIDX"
        }
    }

    /**
     * Memetakan simbol reksadana/ETF atau saham AS ke format ticker Tiingo.
     * Mengembalikan string kosong jika simbol secara eksplisit menargetkan bursa IDX (`.JK` / `.XIDX`).
     */
    fun toTiingoTicker(symbol: String): String {
        val normalized = symbol.trim().uppercase()
        if (normalized.isEmpty()) return ""
        if (isExplicitIdxSymbol(normalized)) return ""
        val withoutUsSuffix = normalized.removeSuffix(".US")
        return withoutUsSuffix.replace('.', '-')
    }

    fun isExplicitIdxSymbol(symbol: String): Boolean {
        val normalized = symbol.trim().uppercase()
        return normalized.endsWith(".JK") || normalized.endsWith(".XIDX")
    }

    fun convertStockSharePriceToUnitPrice(
        sharePriceIdr: BigDecimal,
        unit: String,
    ): BigDecimal {
        val normalizedUnit = unit.trim().lowercase()
        val raw = if (normalizedUnit == "lot") {
            sharePriceIdr.multiply(IDX_SHARES_PER_LOT)
        } else {
            sharePriceIdr
        }
        return raw.setScale(PRICE_SCALE, RoundingMode.HALF_UP)
    }

    fun convertUsdToIdr(
        amountUsd: BigDecimal,
        usdIdrRate: BigDecimal,
    ): BigDecimal {
        require(amountUsd.signum() > 0) { "Harga USD harus positif." }
        require(usdIdrRate.signum() > 0) { "Kurs USD/IDR harus positif." }
        return amountUsd
            .multiply(usdIdrRate)
            .setScale(PRICE_SCALE, RoundingMode.HALF_UP)
    }

    fun toCoinMarketCapSymbol(symbol: String): String {
        val normalized = symbol.trim().uppercase()
        if (normalized.isEmpty()) return ""
        return CRYPTO_NAME_TO_SYMBOL[normalized] ?: normalized
    }

    fun isSupportedGoldSymbol(symbol: String): Boolean {
        val normalized = symbol.trim().uppercase()
        return normalized in SUPPORTED_GOLD_SYMBOLS
    }

    /**
     * Mengekstrak harga emas spot (USD per troy ounce) dari map `rates` MetalpriceAPI (`base=USD`).
     * Mendukung field langsung `USDXAU` maupun nilai terbalik `1 / XAU`.
     */
    fun extractGoldUsdPerTroyOz(rates: Map<String, BigDecimal>): BigDecimal? {
        val directUsdPerOz = rates["USDXAU"]
        if (directUsdPerOz != null && directUsdPerOz.signum() > 0) {
            return directUsdPerOz
        }
        val ozPerUsd = rates["XAU"]
        if (ozPerUsd != null && ozPerUsd.signum() > 0) {
            return BigDecimal.ONE.divide(ozPerUsd, XAU_INVERSE_SCALE, RoundingMode.HALF_UP)
        }
        return null
    }

    /**
     * Konversi harga emas spot dunia (USD per troy ounce) ke IDR per gram.
     * Rumus: `(goldUsdPerTroyOz * usdIdrRate) / 31.1034768`
     */
    fun convertGoldUsdPerTroyOzToIdrPerGram(
        goldUsdPerTroyOz: BigDecimal,
        usdIdrRate: BigDecimal,
    ): BigDecimal {
        require(goldUsdPerTroyOz.signum() > 0) { "Harga emas USD/oz harus positif." }
        require(usdIdrRate.signum() > 0) { "Kurs USD/IDR harus positif." }
        return goldUsdPerTroyOz
            .multiply(usdIdrRate)
            .divide(GRAMS_PER_TROY_OUNCE, PRICE_SCALE, RoundingMode.HALF_UP)
    }

    /**
     * Mem-parse timestamp ISO-8601 dari Marketstack (`+0000`), Tiingo (`Z`), atau CoinMarketCap (`Z`)
     * menjadi epoch milidetik. Kembali ke [fallbackMillis] bila null/tidak valid.
     */
    fun parseIsoTimestampToEpochMillis(
        raw: String?,
        fallbackMillis: Long,
    ): Long {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallbackMillis

        return runCatching { Instant.parse(trimmed).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
            .recoverCatching {
                OffsetDateTime.parse(trimmed, COMPACT_OFFSET_ISO_FORMATTER).toInstant().toEpochMilli()
            }
            .getOrDefault(fallbackMillis)
            .takeIf { it > 0L }
            ?: fallbackMillis
    }

    fun providerNameFor(assetType: AssetType): String = when (assetType) {
        AssetType.STOCK -> PROVIDER_MARKETSTACK
        AssetType.CRYPTO -> PROVIDER_COINMARKETCAP
        AssetType.GOLD -> PROVIDER_METALPRICE
        AssetType.MUTUAL_FUND -> PROVIDER_TIINGO_MUTUAL_FUND
    }
}
