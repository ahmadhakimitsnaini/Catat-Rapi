package com.example.catatrapi.data.remote.api

import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketPriceSymbolMapperTest {

    @Test
    fun `toMarketstackStockSymbol normalizes IDX and global tickers`() {
        assertEquals("BBCA.XIDX", MarketPriceSymbolMapper.toMarketstackStockSymbol("bbca"))
        assertEquals("TLKM.XIDX", MarketPriceSymbolMapper.toMarketstackStockSymbol(" TLKM "))
        assertEquals("BBCA.XIDX", MarketPriceSymbolMapper.toMarketstackStockSymbol("BBCA.JK"))
        assertEquals("BBCA.XIDX", MarketPriceSymbolMapper.toMarketstackStockSymbol("BBCA.XIDX"))
        assertEquals("AAPL", MarketPriceSymbolMapper.toMarketstackStockSymbol("aapl.us"))
        assertEquals("BRK-B", MarketPriceSymbolMapper.toMarketstackStockSymbol("brk-b"))
    }

    @Test
    fun `toTiingoTicker normalizes US and mutual fund tickers and rejects explicit IDX`() {
        assertEquals("VFINX", MarketPriceSymbolMapper.toTiingoTicker(" vfinx "))
        assertEquals("AAPL", MarketPriceSymbolMapper.toTiingoTicker("AAPL.US"))
        assertEquals("BRK-B", MarketPriceSymbolMapper.toTiingoTicker("BRK.B"))
        assertEquals("", MarketPriceSymbolMapper.toTiingoTicker("BBCA.JK"))
        assertEquals("", MarketPriceSymbolMapper.toTiingoTicker("BBCA.XIDX"))
    }

    @Test
    fun `convertStockSharePriceToUnitPrice multiplies by 100 for lot unit`() {
        val lotPrice = MarketPriceSymbolMapper.convertStockSharePriceToUnitPrice(
            sharePriceIdr = BigDecimal("9850"),
            unit = "lot",
        )
        assertEquals(BigDecimal("985000.00"), lotPrice)

        val sharePrice = MarketPriceSymbolMapper.convertStockSharePriceToUnitPrice(
            sharePriceIdr = BigDecimal("9850"),
            unit = "lembar",
        )
        assertEquals(BigDecimal("9850.00"), sharePrice)
    }

    @Test
    fun `toCoinMarketCapSymbol maps full names and normalizes tickers to uppercase`() {
        assertEquals("BTC", MarketPriceSymbolMapper.toCoinMarketCapSymbol("btc"))
        assertEquals("BTC", MarketPriceSymbolMapper.toCoinMarketCapSymbol("bitcoin"))
        assertEquals("ETH", MarketPriceSymbolMapper.toCoinMarketCapSymbol("ethereum"))
        assertEquals("SOL", MarketPriceSymbolMapper.toCoinMarketCapSymbol(" solana "))
        assertEquals("POL", MarketPriceSymbolMapper.toCoinMarketCapSymbol("polygon"))
        assertEquals("PEPE", MarketPriceSymbolMapper.toCoinMarketCapSymbol("pepe"))
    }

    @Test
    fun `gold symbol support, MetalpriceAPI rate extraction, and IDR per gram conversion`() {
        assertTrue(MarketPriceSymbolMapper.isSupportedGoldSymbol("XAU"))
        assertTrue(MarketPriceSymbolMapper.isSupportedGoldSymbol("antm"))
        assertTrue(MarketPriceSymbolMapper.isSupportedGoldSymbol("EMAS"))
        assertFalse(MarketPriceSymbolMapper.isSupportedGoldSymbol("SILVER"))

        val direct = MarketPriceSymbolMapper.extractGoldUsdPerTroyOz(
            mapOf("USDXAU" to BigDecimal("2700"), "XAU" to BigDecimal("0.00037037")),
        )
        assertEquals(BigDecimal("2700"), direct)

        val inverse = MarketPriceSymbolMapper.extractGoldUsdPerTroyOz(
            mapOf("XAU" to BigDecimal("0.0004")),
        )
        assertNotNull(inverse)
        assertEquals(0, BigDecimal("2500").compareTo(inverse))

        // 2700 USD/oz * 16000 IDR/USD / 31.1034768 = 1,388,912.25 IDR/gram
        val idrPerGram = MarketPriceSymbolMapper.convertGoldUsdPerTroyOzToIdrPerGram(
            goldUsdPerTroyOz = BigDecimal("2700"),
            usdIdrRate = BigDecimal("16000"),
        )
        assertEquals(BigDecimal("1388912.25"), idrPerGram)
    }

    @Test
    fun `convertUsdToIdr and parseIsoTimestampToEpochMillis handle provider formats`() {
        assertEquals(
            BigDecimal("8008000.00"),
            MarketPriceSymbolMapper.convertUsdToIdr(BigDecimal("500.50"), BigDecimal("16000")),
        )

        val fallback = 1_760_000_000_000L
        assertEquals(
            Instant.parse("2026-12-04T00:00:00Z").toEpochMilli(),
            MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis("2026-12-04T00:00:00+0000", fallback),
        )
        assertEquals(
            Instant.parse("2026-12-07T03:23:00Z").toEpochMilli(),
            MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis("2026-12-07T03:23:00.000Z", fallback),
        )
        assertEquals(
            fallback,
            MarketPriceSymbolMapper.parseIsoTimestampToEpochMillis("invalid-date", fallback),
        )
    }
}
