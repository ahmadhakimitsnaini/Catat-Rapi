package com.example.catatrapi.ui.portfolio

import com.example.catatrapi.domain.model.AssetType
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioUiTest {

    @Test
    fun `formatAssetQuantity formats whole and decimal BigDecimal values in Indonesian locale`() {
        assertEquals("0", formatAssetQuantity(BigDecimal.ZERO))
        assertEquals("10", formatAssetQuantity(BigDecimal("10.0000")))
        assertEquals("1,5", formatAssetQuantity(BigDecimal("1.50")))
        assertEquals("0,00254321", formatAssetQuantity(BigDecimal("0.00254321")))
        assertEquals("1.250,75", formatAssetQuantity(BigDecimal("1250.7500")))
    }

    @Test
    fun `sanitizeDecimalInput and parseDecimalInput support dot and comma decimals safely`() {
        assertEquals("0,0025", sanitizeDecimalInput(",0025", maxFractionDigits = 8))
        assertEquals("12.34", sanitizeDecimalInput("12.34.56", maxFractionDigits = 2))
        assertEquals("100,25", sanitizeDecimalInput("abc100,259", maxFractionDigits = 2))

        assertEquals(BigDecimal("0.0025"), parseDecimalInput("0,0025"))
        assertEquals(BigDecimal("1250.5"), parseDecimalInput("1250.5"))
        assertNull(parseDecimalInput(""))
        assertNull(parseDecimalInput("."))
        assertNull(parseDecimalInput("abc"))
    }

    @Test
    fun `buildPortfolioUiState computes total market value and detects estimated price assets`() {
        val priced = Portfolio(
            id = 1L,
            assetType = AssetType.CRYPTO,
            symbol = "BTC",
            name = "Bitcoin",
            unit = "koin",
            quantity = BigDecimal("0.1"),
            avgBuyPrice = BigDecimal("1000000000"),
            lastPrice = BigDecimal("1500000000"),
            lastPriceAt = 1_760_000_000_000L,
            priceSource = PriceSource.MANUAL,
        )
        val estimated = Portfolio(
            id = 2L,
            assetType = AssetType.GOLD,
            symbol = "ANTM",
            name = "Emas Antam",
            unit = "gram",
            quantity = BigDecimal("2.5"),
            avgBuyPrice = BigDecimal("1200000"),
            lastPrice = null,
            lastPriceAt = null,
            priceSource = PriceSource.MANUAL,
        )

        val stateWithEstimate = buildPortfolioUiState(listOf(priced, estimated))
        assertFalse(stateWithEstimate.isLoading)
        assertTrue(stateWithEstimate.hasEstimatedPrice)
        // 0.1 * 1_500_000_000 + 2.5 * 1_200_000 = 150_000_000 + 3_000_000 = 153_000_000
        assertEquals(0, BigDecimal("153000000").compareTo(stateWithEstimate.totalMarketValue))

        assertEquals("MANUAL", priceSourceBadgeLabel(priced))
        assertEquals("ESTIMATE", priceSourceBadgeLabel(estimated))
        assertEquals("API", priceSourceBadgeLabel(priced.copy(priceSource = PriceSource.API)))
    }
}
